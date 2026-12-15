package com.deathdimension;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;

final class HerdWildcard {
   static final String TAG = "pecolife_herd";
   private static final Random RNG = new Random();
   private static final String[] KINDS = new String[]{"cow", "sheep", "pig"};
   private static final String[] PLURAL = new String[]{"cows", "sheep", "pigs"};
   private static final List<HerdWildcard.Group> GROUPS = new ArrayList<>();
   private static int kind;
   private static long nextSpawn;

   private HerdWildcard() {
   }

   private static double num(String key, double def) {
      return WcConfig.num("the_herd", key, def);
   }

   static String subtitle() {
      return WcConfig.str("the_herd", "subtitle", "Tonight: the {animal}.").replace("{animal}", PLURAL[kind]);
   }

   static void start(MinecraftServer s) {
      kind = RNG.nextInt(KINDS.length);
      GROUPS.clear();
      nextSpawn = s.getTickCount() + (long)(num("first_delay_minutes", 1.0) * 1200.0);
   }

   private static Mob create(ServerLevel level) {
      return (Mob)(switch (kind) {
         case 0 -> (Cow)EntityTypes.COW.create(level, EntitySpawnReason.EVENT);
         case 1 -> (Sheep)EntityTypes.SHEEP.create(level, EntitySpawnReason.EVENT);
         default -> (Pig)EntityTypes.PIG.create(level, EntitySpawnReason.EVENT);
      });
   }

   private static List<Mob> herdAnimals(ServerLevel level) {
      List<Mob> out = new ArrayList<>();

      for (Mob m : level.getEntities(EntityTypeTest.forClass(Mob.class), e -> e.entityTags().contains("pecolife_herd"))) {
         out.add(m);
      }

      return out;
   }

   static void tick(MinecraftServer s) {
      long now = s.getTickCount();
      ServerLevel overworld = s.overworld();
      if (now >= nextSpawn) {
         nextSpawn = now + (long)((num("min_minutes", 8.0) + RNG.nextDouble() * (num("max_minutes", 12.0) - num("min_minutes", 8.0))) * 1200.0);
         int room = (int)num("max_animals", 150.0) - herdAnimals(overworld).size();

         for (ServerPlayer p : s.getPlayerList().getPlayers()) {
            if (room <= 0) {
               break;
            }

            if (p.isAlive() && !p.isSpectator() && p.level() == overworld) {
               room -= spawnHerd(overworld, p, room);
            }
         }
      }

      if (now % 100L == 0L) {
         drift(overworld, now);
      }
   }

   private static int spawnHerd(ServerLevel level, ServerPlayer p, int room) {
      int size = (int)Math.min((double)room, num("min_size", 15.0) + RNG.nextInt((int)(num("max_size", 25.0) - num("min_size", 15.0)) + 1));
      BlockPos spawn = level.getRespawnData().pos();
      double noSpawn = num("spawn_safe_radius", 32.0);
      Vec3 look = p.getLookAngle();
      Vec3 centre = null;
      Vec3 fallback = null;

      for (int tries = 0; tries < 24 && centre == null; tries++) {
         double a = RNG.nextDouble() * Math.PI * 2.0;
         double d = num("min_distance", 24.0) + RNG.nextDouble() * (num("max_distance", 40.0) - num("min_distance", 24.0));
         double x = p.getX() + Math.cos(a) * d;
         double z = p.getZ() + Math.sin(a) * d;
         if (!(Math.hypot(x - spawn.getX(), z - spawn.getZ()) < noSpawn)) {
            BlockPos top = level.getHeightmapPos(Types.MOTION_BLOCKING, BlockPos.containing(x, 0.0, z));
            if (ground(level, top)) {
               Vec3 c = Vec3.atBottomCenterOf(top);
               Vec3 to = c.subtract(p.position()).normalize();
               if (look.dot(to) < 0.2) {
                  centre = c;
               } else if (fallback == null) {
                  fallback = c;
               }
            }
         }
      }

      if (centre == null) {
         centre = fallback;
      }

      if (centre == null) {
         return 0;
      } else {
         HerdWildcard.Group g = new HerdWildcard.Group();
         int placed = 0;

         for (int i = 0; i < size; i++) {
            double x = centre.x + (RNG.nextDouble() - 0.5) * 8.0;
            double z = centre.z + (RNG.nextDouble() - 0.5) * 8.0;
            BlockPos top = level.getHeightmapPos(Types.MOTION_BLOCKING, BlockPos.containing(x, 0.0, z));
            if (ground(level, top) && !(Math.abs(top.getY() - centre.y) > 4.0)) {
               Mob m = create(level);
               if (m != null) {
                  m.setPos(x, top.getY(), z);
                  m.setYRot(RNG.nextFloat() * 360.0F);
                  m.addTag("pecolife_herd");
                  level.addFreshEntity(m);
                  g.members.add(m.getUUID());
                  placed++;
               }
            }
         }

         if (placed > 0) {
            double ang = RNG.nextDouble() * Math.PI * 2.0;
            g.drift = new Vec3(Math.cos(ang), 0.0, Math.sin(ang)).scale(num("drift_blocks", 8.0));
            g.target = centre;
            g.until = level.getServer().getTickCount() + 24000;
            GROUPS.add(g);
         }

         return placed;
      }
   }

   private static boolean ground(ServerLevel level, BlockPos pos) {
      BlockState below = level.getBlockState(pos.below());
      return below.is(BlockTags.ANIMALS_SPAWNABLE_ON) && level.getFluidState(pos).isEmpty() && level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
   }

   private static void drift(ServerLevel level, long now) {
      GROUPS.removeIf(gx -> now > gx.until);

      for (HerdWildcard.Group g : GROUPS) {
         g.target = g.target.add(g.drift.scale(0.1));

         for (UUID id : g.members) {
            if (level.getEntity(id) instanceof Mob m && m.isAlive() && RNG.nextInt(3) == 0) {
               double x = g.target.x + (RNG.nextDouble() - 0.5) * 6.0;
               double z = g.target.z + (RNG.nextDouble() - 0.5) * 6.0;
               m.getNavigation().moveTo(x, g.target.y, z, 0.8);
            }
         }
      }
   }

   static void stop(MinecraftServer s) {
      GROUPS.clear();
      ServerLevel level = s.overworld();

      for (Mob m : herdAnimals(level)) {
         boolean touched = m.hasCustomName() || m.isLeashed() || m instanceof AgeableMob a && a.getAge() != 0 || m instanceof Animal an && an.isInLove();
         if (touched) {
            m.removeTag("pecolife_herd");
         } else {
            level.sendParticles(ParticleTypes.POOF, m.getX(), m.getY() + 0.5, m.getZ(), 8, 0.3, 0.3, 0.3, 0.02);
            m.discard();
         }
      }
   }

   private static final class Group {
      final List<UUID> members = new ArrayList<>();
      Vec3 target;
      Vec3 drift;
      long until;
   }
}
