package com.deathdimension.client;

import com.deathdimension.DeathDimension;
import com.deathdimension.Net;
import com.deathdimension.Snail;
import java.io.IOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.Disconnect;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Player;

/** Client-side registration hub for the_patient_ones: model layer, renderer, skin cache, warning overlay. */
public final class SnailClient {
   public static final ModelLayerLocation SNAIL_LAYER = new ModelLayerLocation(DeathDimension.id("snail"), "main");

   private static final Map<UUID, Identifier> SKIN_TEXTURES = new HashMap<>();
   private static final Map<UUID, String> SKIN_HASHES = new HashMap<>();
   private static final Set<UUID> REQUESTED = new HashSet<>();
   private static boolean vignetteOn;

   private SnailClient() {
   }

   public static void register() {
      ModelLayerRegistry.registerModelLayer(SNAIL_LAYER, SnailModel::createBodyLayer);
      EntityRendererRegistry.register(Snail.TYPE, SnailRenderer::new);

      ClientPlayNetworking.registerGlobalReceiver(Net.SnailSkinData.TYPE, (payload, ctx) -> onSkinData(payload));
      ClientPlayNetworking.registerGlobalReceiver(Net.SnailWarn.TYPE, (payload, ctx) -> onWarn(payload));

      ClientPlayConnectionEvents.DISCONNECT.register((Disconnect) (handler, client) -> {
         SKIN_TEXTURES.clear();
         SKIN_HASHES.clear();
         REQUESTED.clear();
         vignetteOn = false;
      });

      HudElementRegistry.addLast(DeathDimension.id("snail_vignette"), (g, tracker) -> {
         if (vignetteOn) {
            int w = g.guiWidth();
            int h = g.guiHeight();
            int edge = Math.max(w, h) / 3;
            int color = 0x66200033;
            g.fill(0, 0, w, edge, color);
            g.fill(0, h - edge, w, h, color);
            g.fill(0, 0, edge, h, color);
            g.fill(w - edge, 0, w, h, color);
         }
      });

      SnailSkinClient.register();
      SnailCustomModel.register();
   }

   /** Admin-supplied per-username textures, then the uploaded/approved skin, then the default. */
   static Identifier resolveSkin(UUID owner, String fallbackUsername) {
      if (owner == null) {
         return null;
      }

      Identifier cached = SKIN_TEXTURES.get(owner);
      if (cached != null) {
         return cached;
      }

      if (REQUESTED.add(owner)) {
         ClientPlayNetworking.send(new Net.SnailSkinRequest(owner));
      }

      Player p = Minecraft.getInstance().level != null ? Minecraft.getInstance().level.getPlayerByUUID(owner) : null;
      if (p != null) {
         Identifier perUser = DeathDimension.id("textures/entity/snail/" + p.getGameProfile().name().toLowerCase() + ".png");
         if (Minecraft.getInstance().getResourceManager().getResource(perUser).isPresent()) {
            return perUser;
         }
      }

      return null;
   }

   private static void onSkinData(Net.SnailSkinData payload) {
      if (payload.hash().isEmpty()) {
         SKIN_TEXTURES.remove(payload.player());
         SKIN_HASHES.remove(payload.player());
         return;
      }

      if (payload.hash().equals(SKIN_HASHES.get(payload.player()))) {
         return;
      }

      try {
         com.mojang.blaze3d.platform.NativeImage img = com.mojang.blaze3d.platform.NativeImage.read(
            new java.io.ByteArrayInputStream(payload.png())
         );
         DynamicTexture tex = new DynamicTexture(() -> "snail_skin", img);
         Identifier id = DeathDimension.id("dynamic_snail_skin_" + payload.player().toString().replace("-", ""));
         Minecraft.getInstance().getTextureManager().register(id, tex);
         SKIN_TEXTURES.put(payload.player(), id);
         SKIN_HASHES.put(payload.player(), payload.hash());
      } catch (IOException e) {
         DeathDimension.LOGGER.warn("Could not decode a received snail skin", e);
      }
   }

   private static void onWarn(Net.SnailWarn payload) {
      vignetteOn = payload.vignette();
      if (payload.heartbeat()) {
         Minecraft mc = Minecraft.getInstance();
         if (mc.player != null) {
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.WARDEN_HEARTBEAT, 1.0F, 0.6F));
         }
      }
   }
}
