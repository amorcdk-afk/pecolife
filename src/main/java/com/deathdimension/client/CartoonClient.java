package com.deathdimension.client;

import com.deathdimension.Net;
import com.deathdimension.WcConfig;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.EndTick;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.Disconnect;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

public final class CartoonClient {
   private static boolean on;
   private static int ticks;
   private static float peakFall;
   private static int shake;
   private static boolean wasAir;
   private static final Map<UUID, long[]> SQUASH = new HashMap<>();

   private CartoonClient() {
   }

   public static void register() {
      ClientPlayNetworking.registerGlobalReceiver(Net.CartoonSync.TYPE, (payload, ctx) -> {
         on = payload.on();
         if (!on) {
            SQUASH.clear();
         }
      });
      ClientPlayNetworking.registerGlobalReceiver(Net.Squash.TYPE, (payload, ctx) -> {
         Minecraft mc = Minecraft.getInstance();
         if (mc.level != null) {
            SQUASH.put(payload.player(), new long[]{payload.kind(), mc.level.getGameTime(), payload.ticks()});
         }
      });
      ClientPlayConnectionEvents.DISCONNECT.register((Disconnect)(handler, client) -> {
         on = false;
         SQUASH.clear();
         shake = 0;
         peakFall = 0.0F;
      });
      ClientTickEvents.END_CLIENT_TICK.register((EndTick)client -> {
         ticks++;
         LocalPlayer p = client.player;
         if (on && p != null) {
            if (shake > 0) {
               shake--;
            }

            if (!p.onGround()) {
               wasAir = true;
               peakFall = Math.max(peakFall, (float)p.fallDistance);
            } else {
               if (wasAir && peakFall > WcConfig.num("cartoon", "land_shake_min_fall", 6.0)) {
                  shake = (int)WcConfig.num("cartoon", "land_shake_ticks", 8.0);
               }

               wasAir = false;
               peakFall = 0.0F;
            }
         } else {
            shake = 0;
            peakFall = 0.0F;
         }
      });
   }

   private static float motion() {
      return ClientConfig.reduceMotion() ? 0.25F : 1.0F;
   }

   public static float yawOffset(float partial) {
      LocalPlayer p = Minecraft.getInstance().player;
      if (on && p != null) {
         float off = 0.0F;
         double dy = p.getDeltaMovement().y;
         if (!p.onGround() && p.fallDistance > WcConfig.num("cartoon", "jiggle_min_fall", 3.0) && dy < -0.1) {
            float amp = (float)Math.min(WcConfig.num("cartoon", "jiggle_degrees", 3.0), 0.6 + -dy * 2.0);
            off += amp * (float)Math.sin((ticks + partial) * 0.9);
         }

         if (shake > 0) {
            off += 4.0F * (shake / 8.0F) * (float)Math.sin((ticks + partial) * 3.1);
         }

         return off * motion();
      } else {
         return 0.0F;
      }
   }

   public static float pitchOffset(float partial) {
      return on && shake > 0 ? 3.0F * (shake / 8.0F) * (float)Math.cos((ticks + partial) * 2.7) * motion() : 0.0F;
   }

   public static float[] squash(UUID id, float partial) {
      long[] e = SQUASH.get(id);
      Minecraft mc = Minecraft.getInstance();
      if (e != null && mc.level != null) {
         float t = (float)mc.level.getGameTime() + partial - (float)e[1];
         float dur = (float)e[2];
         float h;
         float w;
         if (e[0] == 0L) {
            if (t < dur) {
               h = 0.6F;
            } else {
               float u = (t - dur) / 10.0F;
               if (u >= 1.0F) {
                  SQUASH.remove(id);
                  return null;
               }

               if (u < 0.4F) {
                  h = lerp(0.6F, 1.15F, u / 0.4F);
               } else if (u < 0.75F) {
                  h = lerp(1.15F, 0.95F, (u - 0.4F) / 0.35F);
               } else {
                  h = lerp(0.95F, 1.0F, (u - 0.75F) / 0.25F);
               }
            }

            w = 1.0F + (1.0F - h) * 0.5F;
         } else {
            float ux = t / Math.max(1.0F, dur);
            if (ux >= 1.0F) {
               SQUASH.remove(id);
               return null;
            }

            if (ux < 0.5F) {
               h = lerp(1.0F, 0.75F, ux / 0.5F);
               w = lerp(1.0F, 1.2F, ux / 0.5F);
            } else {
               h = lerp(1.15F, 1.0F, (ux - 0.5F) / 0.5F);
               w = lerp(0.9F, 1.0F, (ux - 0.5F) / 0.5F);
            }
         }

         return new float[]{w, h};
      } else {
         return null;
      }
   }

   private static float lerp(float a, float b, float t) {
      return a + (b - a) * Math.max(0.0F, Math.min(1.0F, t));
   }
}
