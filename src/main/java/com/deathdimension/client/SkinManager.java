package com.deathdimension.client;

import com.deathdimension.DeathDimension;
import com.deathdimension.Net;
import com.mojang.blaze3d.platform.NativeImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.Disconnect;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.ClientAsset.ResourceTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerSkin;

public final class SkinManager {
   private static final Map<UUID, ResourceTexture> SHOWN = new HashMap<>();
   private static final String[] CHOICE = new String[7];
   private static int lives = 6;
   private static int counter = 0;
   private static boolean loaded = false;
   private static boolean locked = false;

   private SkinManager() {
   }

   public static Path folder() {
      return FabricLoader.getInstance().getConfigDir().resolve("pecolife-skins");
   }

   private static Path settings() {
      return FabricLoader.getInstance().getConfigDir().resolve("pecolife-skins.txt");
   }

   public static void register() {
      try {
         Files.createDirectories(folder());
      } catch (Exception var1) {
      }

      ClientPlayConnectionEvents.DISCONNECT.register((Disconnect)(handler, client) -> {
         locked = false;
         client.execute(() -> {
            for (ResourceTexture t : SHOWN.values()) {
               client.getTextureManager().release(t.texturePath());
            }

            SHOWN.clear();
         });
      });
      ClientPlayNetworking.registerGlobalReceiver(Net.SkinShow.TYPE, (payload, ctx) -> {
         Minecraft mc = Minecraft.getInstance();
         if (mc.player != null && payload.player().equals(mc.player.getUUID())) {
            locked = payload.png().length > 0;
         }

         show(payload.player(), payload.png());
      });
   }

   public static List<String> available() {
      List<String> out = new ArrayList<>();

      try (Stream<Path> s = Files.list(folder())) {
         s.<String>map(p -> p.getFileName().toString()).filter(n -> n.toLowerCase().endsWith(".png")).sorted().forEach(out::add);
      } catch (Exception var6) {
      }

      return out;
   }

   private static void load() {
      if (!loaded) {
         loaded = true;

         try {
            if (!Files.exists(settings())) {
               return;
            }

            for (String line : Files.readAllLines(settings())) {
               int eq = line.indexOf(61);
               if (eq >= 1) {
                  int l = Integer.parseInt(line.substring(0, eq).trim());
                  String name = line.substring(eq + 1).trim();
                  if (l >= 1 && l <= 6 && !name.isEmpty()) {
                     CHOICE[l] = name;
                  }
               }
            }
         } catch (Exception var5) {
            DeathDimension.LOGGER.warn("Could not read skin settings: {}", var5.toString());
         }
      }
   }

   public static String choice(int l) {
      load();
      return CHOICE[l];
   }

   public static void setChoice(int l, String file) {
      load();
      CHOICE[l] = file;
      StringBuilder sb = new StringBuilder();

      for (int i = 6; i >= 1; i--) {
         if (CHOICE[i] != null) {
            sb.append(i).append('=').append(CHOICE[i]).append('\n');
         }
      }

      try {
         Files.writeString(settings(), sb.toString());
      } catch (Exception var4) {
         DeathDimension.LOGGER.warn("Could not save skin settings: {}", var4.toString());
      }

      push();
   }

   public static void onLives(int l) {
      lives = Math.max(1, Math.min(6, l));
      push();
   }

   public static void resend() {
      push();
   }

   private static void push() {
      load();
      if (!locked && SeasonsClient.isEnabled("snail_skin_uploads")) {
         byte[] png = new byte[0];
         String name = CHOICE[lives];
         if (name != null) {
            try {
               Path f = folder().resolve(name).normalize();
               if (f.getParent().equals(folder().normalize()) && Files.exists(f)) {
                  png = Files.readAllBytes(f);
               }
            } catch (Exception var3) {
               DeathDimension.LOGGER.warn("Could not read skin {}: {}", name, var3.toString());
            }
         }

         if (png.length > 30000) {
            DeathDimension.LOGGER.warn("Skin {} is too big ({} bytes, max {}). Use a plain 64x64 PNG.", new Object[]{name, png.length, 30000});
            png = new byte[0];
         }

         Minecraft mc = Minecraft.getInstance();
         if (mc.player != null) {
            show(mc.player.getUUID(), png);
         }

         if (mc.getConnection() != null && ClientPlayNetworking.canSend(Net.SkinUpload.TYPE)) {
            ClientPlayNetworking.send(new Net.SkinUpload(png));
         }
      }
   }

   private static void show(UUID id, byte[] png) {
      Minecraft mc = Minecraft.getInstance();
      mc.execute(() -> {
         ResourceTexture old = SHOWN.remove(id);
         if (old != null) {
            mc.getTextureManager().release(old.texturePath());
         }

         if (png.length != 0) {
            try {
               NativeImage img = NativeImage.read(png);
               if (img.getWidth() != 64 || img.getHeight() != 64 && img.getHeight() != 32) {
                  img.close();
                  return;
               }

               Identifier tex = DeathDimension.id("skin/" + id.toString().replace("-", "") + "_" + counter++);
               mc.getTextureManager().register(tex, new DynamicTexture(() -> "pecolife skin", img));
               SHOWN.put(id, new ResourceTexture(tex, tex));
            } catch (Exception var6) {
               DeathDimension.LOGGER.warn("Bad skin picture: {}", var6.toString());
            }
         }
      });
   }

   public static PlayerSkin override(UUID id, PlayerSkin original) {
      ResourceTexture t = SHOWN.get(id);
      return t == null ? null : new PlayerSkin(t, original.cape(), original.elytra(), original.model(), original.secure());
   }
}
