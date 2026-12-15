package com.deathdimension.client;

import com.deathdimension.DeathDimension;
import com.deathdimension.Net;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import javax.imageio.ImageIO;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.Join;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

/**
 * Watches config/pecolife/snail_skin.png (per docs/tasks/wildcard-snails.md) and uploads it
 * on join / whenever it changes, polling every ~10s. No file picker or command on purpose.
 */
final class SnailSkinClient {
   private static final int MAX_BYTES = 64 * 1024;
   private static final long RATE_LIMIT_MS = 5 * 60 * 1000L;
   private static final Path DIR = FabricLoader.getInstance().getConfigDir().resolve("pecolife");
   private static final Path SKIN_FILE = DIR.resolve("snail_skin.png");
   private static final Path TEMPLATE_FILE = DIR.resolve("snail_template.png");
   private static final Path CLIENT_CONFIG = DIR.resolve("client.json");

   private static long lastSeenModified = -1;
   private static long lastUploadMs = -1;
   private static int pollTicks;
   private static int uploadIdCounter;
   private static boolean uploadEnabled = true;

   private SnailSkinClient() {
   }

   static void register() {
      loadConfig();
      writeTemplateIfMissing();
      ClientPlayConnectionEvents.JOIN.register((Join) (handler, sender, client) -> tryUpload(true));
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         pollTicks++;
         if (pollTicks >= 200) {
            pollTicks = 0;
            if (mc.player != null) {
               tryUpload(false);
            }
         }
      });
   }

   private static void loadConfig() {
      try {
         if (!Files.exists(CLIENT_CONFIG)) {
            Files.createDirectories(DIR);
            Files.writeString(CLIENT_CONFIG, "{\n  \"uploadSnailSkin\": true\n}\n");
         } else {
            JsonObject o = new Gson().fromJson(Files.readString(CLIENT_CONFIG), JsonObject.class);
            if (o != null && o.has("uploadSnailSkin")) {
               uploadEnabled = o.get("uploadSnailSkin").getAsBoolean();
            }
         }
      } catch (Exception e) {
         DeathDimension.LOGGER.warn("Could not read config/pecolife/client.json", e);
      }
   }

   private static void writeTemplateIfMissing() {
      try {
         if (!Files.exists(TEMPLATE_FILE)) {
            Files.createDirectories(DIR);
            try (InputStream in = SnailSkinClient.class.getResourceAsStream("/assets/pecolife/textures/entity/snail/default.png")) {
               if (in != null) {
                  Files.copy(in, TEMPLATE_FILE);
               }
            }
         }
      } catch (IOException e) {
         DeathDimension.LOGGER.warn("Could not write config/pecolife/snail_template.png", e);
      }
   }

   private static void tryUpload(boolean onJoin) {
      if (!uploadEnabled || !Files.exists(SKIN_FILE)) {
         return;
      }

      try {
         long mtime = Files.getLastModifiedTime(SKIN_FILE).toMillis();
         if (!onJoin && mtime == lastSeenModified) {
            return;
         }

         long now = System.currentTimeMillis();
         if (lastUploadMs > 0 && now - lastUploadMs < RATE_LIMIT_MS) {
            return;
         }

         byte[] data = Files.readAllBytes(SKIN_FILE);
         if (data.length > MAX_BYTES) {
            warn("Your snail_skin.png is too large (max 64KB) — not uploaded.");
            lastSeenModified = mtime;
            return;
         }

         if (ImageIO.read(new ByteArrayInputStream(data)) == null) {
            warn("Your snail_skin.png isn't a valid PNG — not uploaded.");
            lastSeenModified = mtime;
            return;
         }

         lastSeenModified = mtime;
         lastUploadMs = now;
         sendChunked(data);
      } catch (IOException e) {
         DeathDimension.LOGGER.warn("Could not read config/pecolife/snail_skin.png", e);
      }
   }

   private static void sendChunked(byte[] data) {
      int uploadId = uploadIdCounter++;
      int chunkSize = Net.SnailSkinChunk.CHUNK_BYTES;
      int total = Math.max(1, (data.length + chunkSize - 1) / chunkSize);

      for (int i = 0; i < total; i++) {
         int start = i * chunkSize;
         int end = Math.min(data.length, start + chunkSize);
         byte[] part = Arrays.copyOfRange(data, start, end);
         ClientPlayNetworking.send(new Net.SnailSkinChunk(uploadId, i, total, part));
      }
   }

   private static void warn(String text) {
      net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
      if (mc.player != null) {
         mc.player.sendSystemMessage(Component.literal(text).withStyle(ChatFormatting.RED));
      }
   }
}
