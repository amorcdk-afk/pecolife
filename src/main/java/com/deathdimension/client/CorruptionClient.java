package com.deathdimension.client;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.Disconnect;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

public final class CorruptionClient {
   private static final Map<UUID, Float> HOVER = new HashMap<>();
   private static long lastNanos = System.nanoTime();

   private CorruptionClient() {
   }

   public static void register() {
      ClientTickEvents.END_CLIENT_TICK.register(CorruptionClient::tick);
      ClientPlayConnectionEvents.DISCONNECT.register((Disconnect)(handler, client) -> HOVER.clear());
   }

   public static float hover(int entityId, float age) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level != null && SeasonsClient.isEnabled("watcher_corruption") && ClientConfig.showCorruption()) {
         if (!(mc.level.getEntity(entityId) instanceof AbstractClientPlayer p && !p.isInvisible() && !p.isSpectator())) {
            return 0.0F;
         } else if (p == mc.player && !ClientConfig.showOwnPowerVisuals()) {
            return 0.0F;
         } else {
            UUID id = p.getUUID();
            long now = System.nanoTime();
            float dt = Math.min(0.1F, (float)(now - lastNanos) / 1.0E9F);
            float cur = HOVER.getOrDefault(id, 0.0F);
            boolean still = PowerView.stage(id) >= 5 && p.onGround() && p.getDeltaMovement().horizontalDistanceSqr() < 4.0E-4 && !p.isCrouching();
            cur += ((still ? 1.0F : 0.0F) - cur) * Math.min(1.0F, dt * 5.0F);
            if (cur < 0.002F) {
               HOVER.remove(id);
               return 0.0F;
            } else {
               HOVER.put(id, cur);
               return cur * (0.14F + 0.04F * (float)Math.sin(age * 0.12F));
            }
         }
      } else {
         return 0.0F;
      }
   }

   private static void tick(Minecraft mc) {
      lastNanos = System.nanoTime();
      if (mc.level != null && mc.player != null && SeasonsClient.isEnabled("watcher_corruption") && ClientConfig.showCorruption()) {
         long time = mc.level.getGameTime();

         for (AbstractClientPlayer p : mc.level.players()) {
            if (p != mc.player
               && !p.isInvisible()
               && !p.isSpectator()
               && PowerView.stage(p.getUUID()) >= 5
               && !(p.distanceToSqr(mc.player) > 64.0)
               && (time + p.getId() * 7L) % 70L == 0L) {
               mc.level.playLocalSound(p.getX(), p.getY() + 1.0, p.getZ(), SoundEvents.BEACON_AMBIENT, SoundSource.PLAYERS, 0.1F, 0.5F, false);
            }
         }
      }
   }
}
