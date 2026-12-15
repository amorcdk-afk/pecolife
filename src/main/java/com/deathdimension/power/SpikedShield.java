package com.deathdimension.power;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public final class SpikedShield extends Power {
   private static final Map<UUID, Long> LAST = new HashMap<>();

   public SpikedShield() {
      super("spiked_shield");
   }

   @Override
   public int maxLevel() {
      return 2;
   }

   private double pick(String key, int lvl) {
      double[] a = PowerConfig.array(this.id, key);
      return a.length == 0 ? 0.0 : a[Math.min(lvl, a.length) - 1];
   }

   @Override
   public float modifyDamage(ServerPlayer p, DamageSource source, float amount) {
      int lvl = this.level(p);
      if (lvl > 0 && !source.is(DamageTypes.THORNS) && source.isDirect()) {
         if (source.getDirectEntity() instanceof LivingEntity attacker && attacker != p) {
            ServerLevel now = p.level();
            if (now instanceof ServerLevel) {
               long var21 = now.getGameTime();
               Long last = LAST.get(p.getUUID());
               if (last != null && var21 - last < (long)this.num("cooldown_ticks")) {
                  return amount;
               } else {
                  Vec3 moved = attacker.position().subtract(attacker.oldPosition());
                  double speed = moved.length();
                  double need = this.pick("min_speed", lvl);
                  if (speed < need) {
                     return amount;
                  } else {
                     LAST.put(p.getUUID(), var21);
                     float damage = (float)Math.min(this.pick("max_damage", lvl), this.pick("damage", lvl) + (speed - need) * this.num("damage_per_speed"));
                     attacker.hurtServer(now, now.damageSources().thorns(p), damage);
                     Vec3 away = new Vec3(attacker.getX() - p.getX(), 0.0, attacker.getZ() - p.getZ());
                     away = away.lengthSqr() < 1.0E-6
                        ? new Vec3(-Math.sin(Math.toRadians(p.getYRot())), 0.0, Math.cos(Math.toRadians(p.getYRot())))
                        : away.normalize();
                     double push = this.pick("knockback", lvl) + speed * this.num("knockback_per_speed");
                     Vec3 v = attacker.getDeltaMovement();
                     attacker.setDeltaMovement(v.x * 0.2 + away.x * push, Math.max(v.y, 0.0) + this.num("knockback_up"), v.z * 0.2 + away.z * push);
                     attacker.hurtMarked = true;
                     now.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 1.0F, 0.7F);
                     VisualState.bump(p, this.id);
                     return amount * (float)(1.0 - this.num("soften_percent") / 100.0);
                  }
               }
            } else {
               return amount;
            }
         } else {
            return amount;
         }
      } else {
         return amount;
      }
   }

   @Override
   public void forget(UUID id) {
      LAST.remove(id);
   }
}
