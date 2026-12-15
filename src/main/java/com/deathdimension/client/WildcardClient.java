package com.deathdimension.client;

import com.deathdimension.DeathDimension;
import com.deathdimension.Net;
import java.util.Random;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.EndTick;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.Disconnect;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;

public final class WildcardClient {
   private static final String[] LABELS = new String[]{"Jumps", "Sprint", "Walk", "Breaks", "Places"};
   private static int[] left = new int[0];
   private static int[] max = new int[0];
   private static boolean fogOn;
   private static float fogY;
   private static boolean windOn;
   private static float windAngle;
   private static final Random RNG = new Random();

   private WildcardClient() {
   }

   private static String time(int seconds) {
      return seconds / 60 + ":" + String.format("%02d", seconds % 60);
   }

   public static void register() {
      ClientPlayNetworking.registerGlobalReceiver(Net.Capped.TYPE, (payload, ctx) -> {
         left = payload.left();
         max = payload.max();
      });
      ClientPlayNetworking.registerGlobalReceiver(Net.FogSync.TYPE, (payload, ctx) -> {
         fogOn = payload.on();
         fogY = payload.y();
      });
      ClientPlayNetworking.registerGlobalReceiver(Net.WindSync.TYPE, (payload, ctx) -> {
         windOn = payload.on();
         windAngle = payload.angle();
      });
      ClientPlayConnectionEvents.DISCONNECT.register((Disconnect)(handler, client) -> {
         left = new int[0];
         max = new int[0];
         fogOn = false;
         windOn = false;
      });
      ClientTickEvents.END_CLIENT_TICK.register((EndTick)client -> {
         if (windOn && client.level != null && client.player != null && client.level.dimension() == Level.OVERWORLD && !client.player.isSpectator()) {
            if (client.level.canSeeSky(client.player.blockPosition())) {
               double wx = Math.sin(windAngle);
               double wz = -Math.cos(windAngle);

               for (int i = 0; i < 3; i++) {
                  double x = client.player.getX() + (RNG.nextDouble() - 0.5) * 24.0 - wx * 8.0;
                  double z = client.player.getZ() + (RNG.nextDouble() - 0.5) * 24.0 - wz * 8.0;
                  double y = client.player.getY() + RNG.nextDouble() * 6.0 - 1.0;
                  client.level.addParticle(ParticleTypes.CLOUD, x, y, z, wx * 0.3, 0.0, wz * 0.3);
               }
            }
         }
      });
      ClientTickEvents.END_CLIENT_TICK
         .register(
            (EndTick)client -> {
               if (fogOn && client.level != null && client.player != null && client.level.dimension() == Level.OVERWORLD) {
                  double cy = client.player.getEyeY();
                  if (!(Math.abs(cy - fogY) > 24.0)) {
                     for (int i = 0; i < 10; i++) {
                        double x = client.player.getX() + (RNG.nextDouble() - 0.5) * 32.0;
                        double z = client.player.getZ() + (RNG.nextDouble() - 0.5) * 32.0;
                        client.level
                           .addParticle(
                              RNG.nextBoolean() ? ParticleTypes.WITCH : ParticleTypes.SPORE_BLOSSOM_AIR, x, fogY + RNG.nextDouble() * 0.6, z, 0.0, 0.01, 0.0
                           );
                     }
                  }
               }
            }
         );
      HudElementRegistry.addFirst(DeathDimension.id("fog_overlay"), (g, tracker) -> {
         Minecraft mc = Minecraft.getInstance();
         if (fogOn && mc.level != null && mc.player != null && mc.level.dimension() == Level.OVERWORLD) {
            double depth = fogY - mc.gameRenderer.mainCamera().position().y;
            if (!(depth <= 0.0)) {
               float k = (float)Math.min(1.0, depth / 12.0);
               int a1 = (int)(112.0F + 80.0F * k);
               int a2 = (int)(48.0F + 80.0F * k);
               g.fill(0, 0, g.guiWidth(), g.guiHeight(), a1 << 24 | 3963434);
               g.fill(0, 0, g.guiWidth(), g.guiHeight(), a2 << 24 | 5909112);
            }
         }
      });
      HudElementRegistry.addLast(DeathDimension.id("capped_panel"), (g, tracker) -> {
         Minecraft mc = Minecraft.getInstance();
         if (left.length >= 5 && max.length >= 5 && mc.player != null) {
            int x = g.guiWidth() - 92;
            int y = g.guiHeight() / 2 - 32;
            g.fill(x - 4, y - 4, g.guiWidth() - 4, y + 55 + 14, -2013265920);
            g.text(mc.font, Component.literal("CAPPED"), x, y, -3703297);

            for (int i = 0; i < 5; i++) {
               boolean clock = i == 1 || i == 2;
               String value = clock ? time(Math.max(0, left[i])) : String.valueOf(Math.max(0, left[i]));
               double frac = max[i] <= 0 ? 0.0 : (double)left[i] / max[i];
               int color = left[i] <= 0 ? -43691 : (frac <= 0.1 ? -30635 : (frac <= 0.25 ? -8875 : -1));
               g.text(mc.font, Component.literal(LABELS[i] + " " + value), x, y + 12 + i * 11, color);
            }
         }
      });
   }
}
