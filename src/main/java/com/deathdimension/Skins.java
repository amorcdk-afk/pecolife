package com.deathdimension;

import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.Map.Entry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.Join;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

public final class Skins {
   public static final int MAX_BYTES = 30000;
   private static final Map<UUID, byte[]> CURRENT = new HashMap<>();
   private static byte[] forced;

   private Skins() {
   }

   private static byte[] watcherPng() {
      if (forced == null) {
         try (InputStream in = Skins.class.getResourceAsStream("/assets/pecolife/textures/skins/peco_watcher.png")) {
            forced = in == null ? new byte[0] : in.readAllBytes();
         } catch (Exception var5) {
            DeathDimension.LOGGER.error("Could not read peco_watcher.png", var5);
            forced = new byte[0];
         }
      }

      return forced;
   }

   public static void refreshOwner(MinecraftServer server) {
      UUID owner = Watchers.data(server).owner;
      if (owner != null) {
         byte[] png = AscensionDeal.skin(server) ? watcherPng() : new byte[0];
         if (png.length > 0) {
            CURRENT.put(owner, png);
         } else {
            CURRENT.remove(owner);
         }

         Net.SkinShow show = new Net.SkinShow(owner, png);

         for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (ServerPlayNetworking.canSend(p, Net.SkinShow.TYPE)) {
               ServerPlayNetworking.send(p, show);
            }
         }
      }
   }

   /** Shows the Watcher skin on the owner for everyone (used while Peco is bound). */
   public static void showWatcher(MinecraftServer server) {
      UUID owner = Watchers.data(server).owner;
      byte[] png = watcherPng();
      if (owner != null && png.length > 0) {
         CURRENT.put(owner, png);
         Net.SkinShow show = new Net.SkinShow(owner, png);
         for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (ServerPlayNetworking.canSend(p, Net.SkinShow.TYPE)) {
               ServerPlayNetworking.send(p, show);
            }
         }
      }
   }

   public static void register() {
      ServerPlayNetworking.registerGlobalReceiver(Net.SkinUpload.TYPE, (payload, ctx) -> {
         byte[] png = payload.png();
         if (png.length <= 30000) {
            if (png.length <= 0 || png.length > 8 && (png[0] & 255) == 137 && png[1] == 80 && png[2] == 78 && png[3] == 71) {
               ServerPlayer from = ctx.player();
               if (AscensionDeal.skin(ctx.server()) && Watchers.isOwner(from)) {
                  byte[] w = watcherPng();
                  if (w.length > 0) {
                     ServerPlayNetworking.send(from, new Net.SkinShow(from.getUUID(), w));
                  }
               } else if (Seasons.isEnabled("snail_skin_uploads") || !ctx.server().usesAuthentication()) {
                  // Offline-mode servers have no Mojang skins, so players share their real skin through the mod.
                  if (png.length == 0) {
                     CURRENT.remove(from.getUUID());
                  } else {
                     CURRENT.put(from.getUUID(), png);
                  }

                  Net.SkinShow show = new Net.SkinShow(from.getUUID(), png);

                  for (ServerPlayer p : ctx.server().getPlayerList().getPlayers()) {
                     if (p != from && ServerPlayNetworking.canSend(p, Net.SkinShow.TYPE)) {
                        ServerPlayNetworking.send(p, show);
                     }
                  }
               }
            }
         }
      });
      ServerPlayConnectionEvents.JOIN.register((Join)(handler, sender, server) -> {
         UUID owner = Watchers.data(server).owner;
         boolean watcherSkinActive = owner != null && AscensionDeal.skin(server) && watcherPng().length > 0;
         if (watcherSkinActive) {
            CURRENT.put(owner, watcherPng());
            if (ServerPlayNetworking.canSend(handler.getPlayer(), Net.SkinShow.TYPE)) {
               ServerPlayNetworking.send(handler.getPlayer(), new Net.SkinShow(owner, watcherPng()));
            }
         }

         if (Seasons.isEnabled("snail_skin_uploads") || !server.usesAuthentication()) {
            for (Entry<UUID, byte[]> e : CURRENT.entrySet()) {
               if ((!watcherSkinActive || !e.getKey().equals(owner)) && ServerPlayNetworking.canSend(handler.getPlayer(), Net.SkinShow.TYPE)) {
                  ServerPlayNetworking.send(handler.getPlayer(), new Net.SkinShow(e.getKey(), e.getValue()));
               }
            }
         }
      });
   }
}
