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
   /** The player's real Mojang skin (PNG), fetched once; shared through the mod on offline-mode servers. */
   private static volatile byte[] realPng = new byte[0];
   private static boolean realTried = false;
   private static byte[] lastSent;
   private static final java.util.Set<UUID> SLIM = new java.util.HashSet<>();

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
         lastSent = null;
         client.execute(() -> {
            for (ResourceTexture t : SHOWN.values()) {
               client.getTextureManager().release(t.texturePath());
            }

            SHOWN.clear();
         });
      });
      ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> fetchReal());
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
      Minecraft mcNow = Minecraft.getInstance();
      boolean feature = SeasonsClient.isEnabled("snail_skin_uploads");
      // On an offline-mode server the game gives everyone a default skin (it is not "secure"): share the real one.
      boolean offlineServer = mcNow.player != null && !mcNow.player.getSkin().secure();
      if (!locked && (feature || offlineServer)) {
         byte[] png = new byte[0];
         String name = feature ? CHOICE[lives] : null;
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

         if (png.length == 0 && offlineServer) {
            png = realPng;
         }

         // Nothing changed since the last upload: don't re-send (and re-create textures) every second.
         if (java.util.Arrays.equals(png, lastSent)) {
            return;
         }

         lastSent = png;

         Minecraft mc = Minecraft.getInstance();
         if (mc.player != null && png.length > 0) {
            show(mc.player.getUUID(), png);
         } else if (mc.player != null && !offlineServer) {
            show(mc.player.getUUID(), png);
         }

         if (mc.getConnection() != null && ClientPlayNetworking.canSend(Net.SkinUpload.TYPE)) {
            ClientPlayNetworking.send(new Net.SkinUpload(png));
         }
      }
   }

   /** Downloads the logged-in account's skin once (its URL is in the session profile) so it can be shared. */
   private static void fetchReal() {
      Minecraft mc = Minecraft.getInstance();
      if (realTried) {
         push();
         return;
      }
      realTried = true;
      String url = skinUrl(mc.getGameProfile());
      if (url == null && mc.getProfileResult() != null) {
         url = skinUrl(mc.getProfileResult().profile());
      }
      if (url == null) {
         DeathDimension.LOGGER.info("No skin URL on the session profile; offline-mode servers will show the default skin.");
         return;
      }
      String fetch = url;
      java.util.concurrent.CompletableFuture.runAsync(() -> {
         try {
            java.net.URI uri = java.net.URI.create(fetch);
            if (!"https".equals(uri.getScheme()) || uri.getHost() == null || !uri.getHost().endsWith(".minecraft.net")) {
               return;
            }
            java.net.http.HttpResponse<byte[]> r = java.net.http.HttpClient.newHttpClient().send(
               java.net.http.HttpRequest.newBuilder(uri).timeout(java.time.Duration.ofSeconds(10)).build(),
               java.net.http.HttpResponse.BodyHandlers.ofByteArray()
            );
            byte[] b = r.body();
            if (r.statusCode() == 200 && b.length > 8 && b.length <= 30000 && (b[0] & 255) == 137 && b[1] == 80 && b[2] == 78 && b[3] == 71) {
               realPng = b;
               mc.execute(SkinManager::push);
            }
         } catch (Exception e) {
            DeathDimension.LOGGER.warn("Could not download own skin: {}", e.toString());
         }
      });
   }

   private static String skinUrl(com.mojang.authlib.GameProfile gp) {
      try {
         if (gp == null) {
            return null;
         }
         for (com.mojang.authlib.properties.Property p : gp.properties().get("textures")) {
            String json = new String(java.util.Base64.getDecoder().decode(p.value()), java.nio.charset.StandardCharsets.UTF_8);
            com.google.gson.JsonObject skin = com.google.gson.JsonParser.parseString(json).getAsJsonObject().getAsJsonObject("textures").getAsJsonObject("SKIN");
            return skin.get("url").getAsString();
         }
      } catch (RuntimeException e) {
         // no usable textures property
      }
      return null;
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

               boolean slim = img.getHeight() == 64 && ((img.getPixel(55, 20) >>> 24) & 255) == 0;
               if (slim) {
                  SLIM.add(id);
               } else {
                  SLIM.remove(id);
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
      if (t == null) {
         return null;
      }
      net.minecraft.world.entity.player.PlayerModelType model = SLIM.contains(id)
         ? net.minecraft.world.entity.player.PlayerModelType.SLIM
         : net.minecraft.world.entity.player.PlayerModelType.WIDE;
      return new PlayerSkin(t, original.cape(), original.elytra(), model, original.secure());
   }
}
