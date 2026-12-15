package com.deathdimension;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class Abilities {
   private static final Map<UUID, Long> BASH_READY = new HashMap<>();

   private Abilities() {
   }

   public static void tick(ServerPlayer p, long now) {
   }

   public static boolean activate(ServerPlayer p) {
      if (p.level().dimension() != DeathDimension.REALM && !p.isSpectator() && Ability.has(p, "shield_bash")) {
         long now = p.level().getGameTime();
         if (now < BASH_READY.getOrDefault(p.getUUID(), 0L)) {
            return false;
         } else if (!p.getMainHandItem().is(Items.SHIELD) && !p.getOffhandItem().is(Items.SHIELD)) {
            return false;
         } else {
            ServerLevel lv = p.level();
            Vec3 look = p.getLookAngle();
            Vec3 flat = new Vec3(look.x, 0.0, look.z).normalize();
            AABB box = p.getBoundingBox().expandTowards(flat.scale(3.0)).inflate(1.0, 0.5, 1.0);

            for (LivingEntity e : lv.getEntitiesOfClass(LivingEntity.class, box, ex -> ex != p && ex.isAlive())) {
               e.hurtServer(lv, p.damageSources().playerAttack(p), 5.0F);
               e.setDeltaMovement(flat.x * 1.3, 0.4, flat.z * 1.3);
               e.hurtMarked = true;
            }

            lv.sendParticles(ParticleTypes.CRIT, p.getX() + flat.x * 1.5, p.getY() + 1.0, p.getZ() + flat.z * 1.5, 25, 0.5, 0.5, 0.5, 0.2);
            BASH_READY.put(p.getUUID(), now + 60L);
            return true;
         }
      } else {
         return false;
      }
   }

   public static void refresh(ServerPlayer p) {
      if (Buff.level(p, "flight") > 0 && !p.isCreative() && !p.isSpectator() && p.getAbilities().mayfly) {
         p.getAbilities().mayfly = false;
         p.getAbilities().flying = false;
         p.onUpdateAbilities();
      }
   }
}
