package com.deathdimension.client;

import com.deathdimension.DeathDimension;
import com.deathdimension.Net;
import com.deathdimension.power.PlayerFlags;
import com.deathdimension.power.PowerConfig;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.EndTick;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.StartTick;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.Disconnect;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Camera;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

public final class PowerClient {
   private static final Set<String> OWNED = new HashSet<>();
   private static final Map<UUID, float[]> HEALTH = new HashMap<>();
   private static int sprintBlockTicks;
   private static long chargeStart = -1L;
   private static final boolean[] DOWN = new boolean[4];

   private PowerClient() {
   }

   public static boolean sprintBlocked() {
      return sprintBlockTicks > 0;
   }

   public static boolean owns(String id) {
      return OWNED.contains(id);
   }

   public static void register(KeyMapping r, KeyMapping c, KeyMapping v, KeyMapping b) {
      KeyMapping[] keys = new KeyMapping[]{r, c, v, b};
      ClientPlayNetworking.registerGlobalReceiver(Net.FlagSync.TYPE, (payload, ctx) -> {
         if (payload.flags() == 0) {
            PlayerFlags.CLIENT.remove(payload.player());
         } else {
            PlayerFlags.CLIENT.put(payload.player(), payload.flags());
         }
      });
      ClientPlayNetworking.registerGlobalReceiver(Net.OwnedPowers.TYPE, (payload, ctx) -> {
         OWNED.clear();
         OWNED.addAll(payload.ids());
      });
      ClientPlayNetworking.registerGlobalReceiver(Net.PowerSync.TYPE, (payload, ctx) -> PowerView.receive(payload));
      ClientPlayNetworking.registerGlobalReceiver(Net.SprintBlock.TYPE, (payload, ctx) -> sprintBlockTicks = payload.ticks());
      ClientPlayNetworking.registerGlobalReceiver(Net.Healths.TYPE, (payload, ctx) -> {
         for (Net.Health h : payload.list()) {
            HEALTH.put(h.player(), new float[]{h.health(), h.max()});
         }
      });
      ClientPlayConnectionEvents.DISCONNECT.register((Disconnect)(handler, client) -> {
         OWNED.clear();
         HEALTH.clear();
         PlayerFlags.CLIENT.clear();
         sprintBlockTicks = 0;
         chargeStart = -1L;
      });
      ClientTickEvents.START_CLIENT_TICK.register((StartTick)client -> {
         if (sprintBlockTicks > 0) {
            sprintBlockTicks--;
            if (client.player != null) {
               client.player.setSprinting(false);
            }
         }
      });
      ClientTickEvents.END_CLIENT_TICK.register((EndTick)client -> {
         for (int i = 0; i < keys.length; i++) {
            boolean down = client.player != null && client.gui.screen() == null && keys[i].isDown();

            while (keys[i].consumeClick()) {
            }

            if (down != DOWN[i]) {
               DOWN[i] = down;
               if (client.player != null) {
                  ClientPlayNetworking.send(new Net.PowerKey(i, down));
               }

               if (i == 0) {
                  chargeStart = down ? (client.level == null ? -1L : client.level.getGameTime()) : -1L;
               }
            }
         }
      });
      HudElementRegistry.addLast(
         DeathDimension.id("power_hud"),
         (g, tracker) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null && mc.level != null) {
               if (OWNED.contains("camel_dash")
                  && DOWN[0]
                  && chargeStart >= 0L
                  && (!OWNED.contains("air_launch") || !mc.player.onGround())
                  && (!OWNED.contains("air_dash") || mc.player.onGround())) {
                  double max = PowerConfig.num("camel_dash", "max_charge_ticks", 20.0);
                  float frac = (float)Math.min(1.0, (mc.level.getGameTime() - chargeStart) / max);
                  int w = 182;
                  int x = g.guiWidth() / 2 - 91;
                  int y = g.guiHeight() - 32 - 8;
                  g.fill(x, y, x + w, y + 5, -1442840576);
                  g.fill(x + 1, y + 1, x + 1 + (int)((w - 2) * frac), y + 4, frac >= 1.0F ? -11443 : -8586240);
               }

               if (OWNED.contains("watchers_eyes") && !HEALTH.isEmpty()) {
                  Camera camera = mc.gameRenderer.mainCamera();
                  Matrix4f m = camera.getViewRotationProjectionMatrix(new Matrix4f());
                  Vec3 cam = camera.position();
                  float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
                  double range = PowerConfig.num("watchers_eyes", "range_blocks", 64.0);

                  for (Player other : mc.level.players()) {
                     float[] h = HEALTH.get(other.getUUID());
                     if (h != null && other != mc.player && !other.isSpectator() && !(other.distanceToSqr(mc.player) > range * range)) {
                        Vec3 pos = other.getPosition(partial).add(0.0, other.getBbHeight() + 0.9, 0.0).subtract(cam);
                        Vector4f clip = new Vector4f((float)pos.x, (float)pos.y, (float)pos.z, 1.0F).mul(m);
                        if (!(clip.w <= 0.05F)) {
                           float sx = (clip.x / clip.w * 0.5F + 0.5F) * g.guiWidth();
                           float sy = (1.0F - (clip.y / clip.w * 0.5F + 0.5F)) * g.guiHeight();
                           float frac = Math.max(0.0F, Math.min(1.0F, h[0] / Math.max(1.0F, h[1])));
                           int red = (int)(255.0F * Math.min(1.0F, 2.0F * (1.0F - frac)));
                           int gr = (int)(255.0F * Math.min(1.0F, 2.0F * frac));
                           int color = 0xFF000000 | red << 16 | gr << 8 | 48;
                           g.centeredText(mc.font, Component.literal((int)Math.ceil(h[0]) + "/" + (int)Math.ceil(h[1])), (int)sx, (int)sy, color);
                        }
                     }
                  }
               }
            }
         }
      );
   }
}
