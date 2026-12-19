package com.deathdimension.power;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.phys.Vec3;

public final class AirLaunch extends Power {
   private final Map<UUID, AirLaunch.S> states = new HashMap<>();

   public AirLaunch() {
      super("air_launch");
   }

   @Override
   public void tick(ServerPlayer p, long now) {
      double max = p.getMaxHealth();
      double hp = p.getHealth();
      double lost = max <= 2.0 ? 0.0 : Math.max(0.0, Math.min(1.0, (max - hp) / (max - 2.0)));
      setMod(p, Attributes.MOVEMENT_SPEED, "power_launch_health", -this.num("min_health_speed_penalty") * lost, Operation.ADD_MULTIPLIED_TOTAL);
      AirLaunch.S s = this.states.get(p.getUUID());
      if (s != null && s.launching) {
         if (!p.onGround()) {
            s.wasAir = true;
         }

         if ((!s.wasAir || !p.onGround()) && !p.isInWater() && now - s.since <= 400L) {
            if (s.wasAir && !p.isFallFlying() && p.getDeltaMovement().y <= 0.0 && !p.getAbilities().flying) {
               p.startFallFlying();
            }
         } else {
            s.launching = false;
         }
      }

      boolean glide = s != null && s.launching;
      VisualState.set(p, "launching", glide ? 1 : 0);
      if (PlayerFlags.has(p, 8) != glide) {
         Powers.setFlag(p, 8, glide);
      }
   }

   @Override
   public boolean onKey(ServerPlayer p, int key, boolean down) {
      if (key != 4 || !down) {
         return false;
      } else if (p.onGround() && !p.isInWater() && !p.isPassenger() && !p.getAbilities().flying) {
         long now = p.level().getGameTime();
         AirLaunch.S s = this.states.computeIfAbsent(p.getUUID(), u -> new AirLaunch.S());
         if (now < s.ready) {
            return false;
         } else {
            s.ready = now + (long)this.num("cooldown_ticks");
            s.launching = true;
            s.wasAir = false;
            s.since = now;
            VisualState.bump(p, "launch");
            Vec3 cur = p.getDeltaMovement();
            p.setDeltaMovement(cur.x * 0.3, launchSpeed(this.num("height_blocks")), cur.z * 0.3);
            p.hurtMarked = true;
            ServerLevel lv = p.level();
            lv.playSound(null, p.blockPosition(), SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.PLAYERS, 1.0F, 1.0F);
            lv.sendParticles(ParticleTypes.FIREWORK, p.getX(), p.getY(), p.getZ(), 30, 0.3, 0.1, 0.3, 0.15);
            return true;
         }
      } else {
         return false;
      }
   }

   @Override
   public float modifyDamage(ServerPlayer p, DamageSource source, float amount) {
      AirLaunch.S s = this.states.get(p.getUUID());
      return s != null && s.launching && source.is(DamageTypeTags.IS_FALL) ? 0.0F : amount;
   }

   @Override
   public void onRemove(ServerPlayer p) {
      clearMod(p, Attributes.MOVEMENT_SPEED, "power_launch_health");
      Powers.setFlag(p, 8, false);
      this.states.remove(p.getUUID());
   }

   @Override
   public void forget(UUID id) {
      this.states.remove(id);
   }

   private static final class S {
      long ready;
      long since;
      boolean launching;
      boolean wasAir;
   }
}
