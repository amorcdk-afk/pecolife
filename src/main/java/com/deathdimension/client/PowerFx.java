package com.deathdimension.client;

import com.deathdimension.Net;
import com.deathdimension.power.Climb;
import com.deathdimension.power.PlayerFlags;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.Disconnect;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

public final class PowerFx {
   private static final Random RNG = new Random();
   private static final Map<UUID, Boolean> NIGHT = new HashMap<>();
   private static final Map<UUID, Integer> WOOL = new HashMap<>();
   private static final Map<UUID, UUID> TETHER = new HashMap<>();
   private static final Map<String, Boolean> LAST = new HashMap<>();

   private PowerFx() {
   }

   public static void register() {
      LivingEntityRenderLayerRegistrationCallback.EVENT.register((LivingEntityRenderLayerRegistrationCallback)(type, renderer, helper, ctx) -> {
         if (renderer instanceof AvatarRenderer ar) {
            helper.register(new CorruptionLayer(ar));
            helper.register(new PowerLayer(ar));
            helper.register(new RedAura.Layer(ar));
            helper.register(new CrownLayer(ar));
         }
      });
      PowerView.LISTENERS.add(PowerFx::onSync);
      ClientPlayConnectionEvents.DISCONNECT.register((Disconnect)(handler, client) -> {
         PowerView.clear();
         NIGHT.clear();
         WOOL.clear();
         TETHER.clear();
      });
      ClientTickEvents.END_CLIENT_TICK.register(PowerFx::tick);
   }

   private static void add(ClientLevel lv, ParticleOptions o, double x, double y, double z, double dx, double dy, double dz) {
      String mode = ClientConfig.powerParticles();
      if (!mode.equals("off")) {
         if (!mode.equals("reduced") || RNG.nextInt(3) == 0) {
            lv.addParticle(o, x, y, z, dx, dy, dz);
         }
      }
   }

   private static void burst(ClientLevel lv, ParticleOptions o, double x, double y, double z, int n, double spread) {
      for (int i = 0; i < n; i++) {
         add(
            lv,
            o,
            x + (RNG.nextDouble() - 0.5) * spread,
            y + RNG.nextDouble() * 0.4,
            z + (RNG.nextDouble() - 0.5) * spread,
            (RNG.nextDouble() - 0.5) * 0.15,
            0.05 + RNG.nextDouble() * 0.1,
            (RNG.nextDouble() - 0.5) * 0.15
         );
      }
   }

   private static void onSync(Net.PowerSync old, Net.PowerSync now) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level != null && mc.player != null && ClientConfig.showPowerVisuals()) {
         Player p = mc.level.getPlayerByUUID(now.player());
         if (p != null && !(p.distanceToSqr(mc.player) > 1024.0)) {
            UUID before = PowerView.partner(old);
            UUID after = PowerView.partner(now);
            if (before != null && after == null) {
               Player partner = mc.level.getPlayerByUUID(before);
               Vec3 mid = partner == null ? p.position().add(0.0, 1.0, 0.0) : p.position().add(partner.position()).scale(0.5).add(0.0, 1.0, 0.0);
               burst(mc.level, ParticleTypes.SOUL, mid.x, mid.y, mid.z, 25, 1.2);
               burst(mc.level, ParticleTypes.SOUL_FIRE_FLAME, mid.x, mid.y, mid.z, 12, 0.8);
               mc.level.playLocalSound(mid.x, mid.y, mid.z, (SoundEvent)SoundEvents.SOUL_ESCAPE.value(), SoundSource.PLAYERS, 1.0F, 0.7F, false);
            }

            if (now.state().getOrDefault("corruption", 0) < (old == null ? 0 : old.state().getOrDefault("corruption", 0))) {
               BlockParticleOption glass = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.GLASS.defaultBlockState());

               for (int i = 0; i < 4; i++) {
                  burst(mc.level, glass, p.getX(), p.getY() + 0.3 + i * 0.4, p.getZ(), 12, 1.0);
               }

               mc.level.playLocalSound(p.getX(), p.getY() + 1.0, p.getZ(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 1.0F, 0.8F, false);
            }

            int oldWool = old == null ? 0 : old.state().getOrDefault("wool", 0);
            int newWool = now.state().getOrDefault("wool", 0);
            if (newWool < oldWool) {
               BlockParticleOption wool = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SNOW_BLOCK.defaultBlockState());
               burst(mc.level, wool, p.getX(), p.getY() + 0.5, p.getZ(), 30, 1.0);
            }
         }
      }
   }

   private static Vec3 side(AbstractClientPlayer p, double right, double up, double back) {
      double yaw = Math.toRadians(p.yBodyRot);
      double fx = -Math.sin(yaw);
      double fz = Math.cos(yaw);
      double rx = -fz;
      return new Vec3(p.getX() + rx * right - fx * back, p.getY() + up, p.getZ() + fx * right - fz * back);
   }

   private static void tick(Minecraft mc) {
      ClientLevel lv = mc.level;
      if (lv != null && mc.player != null && SeasonsClient.isEnabled("power_visuals") && ClientConfig.showPowerVisuals() && !ClientConfig.powerParticles().equals("off")) {
         float partial = 0.0F;
         long time = lv.getGameTime();

         for (AbstractClientPlayer p : lv.players()) {
            if (!p.isInvisible() && !p.isSpectator() && !(p.distanceToSqr(mc.player) > 1024.0) && (p != mc.player || ClientConfig.showOwnPowerVisuals())) {
               UUID id = p.getUUID();
               if (PowerView.get(id) != null) {
                  double x = p.getX();
                  double y = p.getY();
                  double z = p.getZ();
                  Vec3 look = p.getLookAngle();
                  if (PowerView.level(id, "climb") > 0 && Climb.clinging(p) && time % 6L == 0L) {
                     Vec3 h = side(p, RNG.nextBoolean() ? 0.4 : -0.4, 1.0, 0.0);
                     add(lv, ParticleTypes.ITEM_SLIME, h.x, h.y, h.z, 0.0, -0.02, 0.0);
                  }

                  if (PowerView.level(id, "sticky") > 0) {
                     boolean stuck = PlayerFlags.has(p, 16);
                     if (stuck && time % 8L == 0L) {
                        add(
                           lv,
                           ParticleTypes.DRIPPING_HONEY,
                           x + (RNG.nextDouble() - 0.5) * 0.6,
                           y + 1.2 + RNG.nextDouble() * 0.5,
                           z + (RNG.nextDouble() - 0.5) * 0.6,
                           0.0,
                           0.0,
                           0.0
                        );
                     }

                     if (stuck && wasJust(p, "stuck_on", true, time)) {
                        Vec3 wall = wallDirection(p);
                        if (wall != null) {
                           burst(lv, ParticleTypes.FALLING_HONEY, x + wall.x * 0.45, y + 1.2, z + wall.z * 0.45, 8, 0.4);
                        }
                     }

                     if (!stuck && wasJust(p, "stuck_on", false, time)) {
                        burst(lv, ParticleTypes.SPLASH, x, y + 1.0, z, 12, 0.7);
                     }
                  }

                  if (PowerView.level(id, "spiked_shield") > 0 && PowerView.since(id, "spiked_shield", partial) < 1.5F) {
                     burst(lv, ParticleTypes.CRIT, x, y + 0.6, z, 14, 1.0);
                     burst(lv, ParticleTypes.ELECTRIC_SPARK, x, y + 0.8, z, 8, 0.8);
                  }

                  if (PowerView.level(id, "air_dash") > 0 && PowerView.since(id, "dash", partial) < 1.5F) {
                     for (int i = 0; i < 12; i++) {
                        add(lv, ParticleTypes.CLOUD, x - look.x * i * 0.35, y + 1.0 - look.y * i * 0.2, z - look.z * i * 0.35, 0.0, 0.0, 0.0);
                     }
                  }

                  if (PowerView.level(id, "air_launch") > 0) {
                     if (PowerView.since(id, "launch", partial) < 1.5F) {
                        burst(lv, ParticleTypes.CLOUD, x, y + 0.2, z, 20, 0.8);
                        burst(lv, ParticleTypes.POOF, x, y + 1.0, z, 10, 0.6);
                     }

                     if ((p.isFallFlying() || PowerView.state(id, "launching") == 1) && !p.onGround() && time % 2L == 0L) {
                        Vec3 l = side(p, 1.2, 1.4, 0.4);
                        Vec3 r = side(p, -1.2, 1.4, 0.4);
                        add(lv, ParticleTypes.WHITE_SMOKE, l.x, l.y, l.z, 0.0, 0.0, 0.0);
                        add(lv, ParticleTypes.WHITE_SMOKE, r.x, r.y, r.z, 0.0, 0.0, 0.0);
                     }
                  }

                  if (PowerView.level(id, "bouncy") > 0 && PowerView.since(id, "bounce", partial) < 1.5F) {
                     burst(lv, ParticleTypes.ITEM_SLIME, x, y + 0.1, z, 14, 0.9);
                  }

                  if (PowerView.level(id, "camel_dash") > 0 && PowerView.since(id, "lunge", partial) < 1.5F) {
                     burst(lv, new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SAND.defaultBlockState()), x, y + 0.2, z, 24, 1.2);
                  }

                  if (PowerView.level(id, "night_heart") > 0) {
                     boolean night = PowerLayer.night(p);
                     Boolean was = NIGHT.put(id, night);
                     if (was != null && was != night) {
                        PowerView.mark(id, "night_pulse");
                        burst(lv, new DustParticleOptions(night ? 16724016 : 8421504, 1.0F), x, y + 1.2, z, 16, 0.8);
                     }
                  }

                  if (PowerView.level(id, "momentum") > 0 && p.isSprinting()) {
                     int boost = PowerView.state(id, "momentum");
                     if (boost > 0 && RNG.nextInt(100) < boost) {
                        Vec3 b = side(p, (RNG.nextDouble() - 0.5) * 0.4, 0.3, 0.5);
                        add(lv, new DustParticleOptions(4231423, 0.8F), b.x, b.y, b.z, 0.0, 0.0, 0.0);
                     }
                  }

                  if (PowerView.level(id, "crawl") > 0 && PlayerFlags.has(p, 1) && p.getDeltaMovement().horizontalDistanceSqr() > 1.0E-4 && time % 4L == 0L) {
                     add(lv, new BlockParticleOption(ParticleTypes.BLOCK, Blocks.DIRT.defaultBlockState()), x, y + 0.1, z, 0.0, 0.02, 0.0);
                  }

                  if (PowerView.level(id, "woolly") > 0 && PowerView.state(id, "wet") == 1 && time % 4L == 0L) {
                     add(
                        lv,
                        ParticleTypes.FALLING_WATER,
                        x + (RNG.nextDouble() - 0.5) * 0.7,
                        y + 0.5 + RNG.nextDouble() * 1.0,
                        z + (RNG.nextDouble() - 0.5) * 0.7,
                        0.0,
                        0.0,
                        0.0
                     );
                  }

                  UUID partnerId = PowerView.partner(id);
                  if (partnerId != null && id.compareTo(partnerId) < 0 && time % 2L == 0L) {
                     Player partner = lv.getPlayerByUUID(partnerId);
                     if (partner != null && partner.distanceToSqr(p) < 1024.0) {
                        Vec3 a = p.position().add(0.0, 1.0, 0.0);
                        Vec3 b = partner.position().add(0.0, 1.0, 0.0);
                        Vec3 d = b.subtract(a);
                        Vec3 perp = new Vec3(-d.z, 0.0, d.x).normalize();
                        int n = Math.max(4, (int)(d.length() * 2.0));

                        for (int i = 0; i <= n; i++) {
                           double f = (double)i / n;
                           double wave = Math.sin(f * 12.0 + time * 0.3) * 0.15;
                           add(
                              lv,
                              ParticleTypes.SOUL_FIRE_FLAME,
                              a.x + d.x * f + perp.x * wave,
                              a.y + d.y * f + Math.cos(f * 9.0 + time * 0.2) * 0.1,
                              a.z + d.z * f + perp.z * wave,
                              0.0,
                              0.0,
                              0.0
                           );
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private static boolean wasJust(AbstractClientPlayer p, String key, boolean now, long time) {
      String k = p.getUUID() + key;
      Boolean prev = LAST.put(k, now);
      return prev != null && prev != now;
   }

   private static Vec3 wallDirection(AbstractClientPlayer p) {
      int[][] dirs = new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

      for (int[] d : dirs) {
         BlockPos pos = p.blockPosition().offset(d[0], 0, d[1]);
         if (!p.level().getBlockState(pos).getCollisionShape(p.level(), pos).isEmpty()) {
            return new Vec3(d[0], 0.0, d[1]);
         }
      }

      return null;
   }
}
