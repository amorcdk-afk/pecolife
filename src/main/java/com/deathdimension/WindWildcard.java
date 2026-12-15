package com.deathdimension;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;

final class WindWildcard {
   private static final Random RNG = new Random();
   private static final Identifier MOD = DeathDimension.id("wc_wind");
   private static final String[] NAMES = new String[]{"north", "north-east", "east", "south-east", "south", "south-west", "west", "north-west"};
   private static final Map<UUID, double[]> LAST = new HashMap<>();
   private static boolean on;
   private static float angle;
   private static long lastDay = Long.MIN_VALUE;

   private WindWildcard() {
   }

   private static double num(String key, double def) {
      return WcConfig.num("the_wind", key, def);
   }

   private static long day(MinecraftServer s) {
      return Math.floorDiv(s.overworld().getOverworldClockTime(), 24000L);
   }

   static void start(MinecraftServer s) {
      on = true;
      lastDay = day(s);
      turn(s);
   }

   static void stop(MinecraftServer s) {
      on = false;
      lastDay = Long.MIN_VALUE;
      LAST.clear();

      for (ServerPlayer p : s.getPlayerList().getPlayers()) {
         AttributeInstance a = p.getAttribute(Attributes.MOVEMENT_SPEED);
         if (a != null && a.hasModifier(MOD)) {
            a.removeModifier(MOD);
         }

         ServerPlayNetworking.send(p, new Net.WindSync(angle, false));
      }
   }

   private static void turn(MinecraftServer s) {
      angle = (float)(RNG.nextDouble() * Math.PI * 2.0);
      int idx = (int)Math.round(Math.toDegrees(angle) / 45.0) % 8;
      String msg = WcConfig.str("the_wind", "turn_message", "The wind turns {direction}.").replace("{direction}", NAMES[idx]);

      for (ServerPlayer p : s.getPlayerList().getPlayers()) {
         sync(p);
         Watchers.whisper(p, msg);
      }
   }

   static void sync(ServerPlayer p) {
      ServerPlayNetworking.send(p, new Net.WindSync(angle, on));
   }

   static void tick(MinecraftServer s) {
      if (on) {
         long d = day(s);
         if (d != lastDay) {
            lastDay = d;
            turn(s);
         }

         int every = (int)Math.max(1.0, num("update_ticks", 5.0));
         if (s.getTickCount() % every == 0) {
            double strength = num("strength", 0.3);
            double minSky = num("min_sky_light", 13.0);
            double wx = Math.sin(angle);
            double wz = -Math.cos(angle);

            for (ServerPlayer p : s.getPlayerList().getPlayers()) {
               double[] last = LAST.put(p.getUUID(), new double[]{p.getX(), p.getZ()});
               AttributeInstance inst = p.getAttribute(Attributes.MOVEMENT_SPEED);
               if (inst != null) {
                  double amount = 0.0;
                  if (last != null && p.level().dimension() == Level.OVERWORLD && !p.isSpectator()) {
                     ServerLevel dx = p.level();
                     if (dx instanceof ServerLevel && dx.getBrightness(LightLayer.SKY, p.blockPosition()) >= minSky) {
                        double dxx = p.getX() - last[0];
                        double dz = p.getZ() - last[1];
                        double dist = Math.hypot(dxx, dz);
                        if (dist > 0.05 && dist < 3.0) {
                           amount = strength * (dxx * wx + dz * wz) / dist;
                        }
                     }
                  }

                  AttributeModifier cur = inst.getModifier(MOD);
                  if (Math.abs(amount) < 0.01) {
                     if (cur != null) {
                        inst.removeModifier(MOD);
                     }
                  } else if (cur == null || Math.abs(cur.amount() - amount) > 0.005) {
                     inst.addOrUpdateTransientModifier(new AttributeModifier(MOD, amount, Operation.ADD_MULTIPLIED_TOTAL));
                  }
               }
            }
         }
      }
   }
}
