package com.deathdimension.power;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

public final class AirDash extends Power {
   private final Map<UUID, AirDash.S> states = new HashMap<>();

   public AirDash() {
      super("air_dash");
   }

   @Override
   public void tick(ServerPlayer p, long now) {
      AirDash.S s = this.states.get(p.getUUID());
      if (s != null && (p.onGround() || p.isInWater())) {
         s.dashes = 0;
         VisualState.set(p, "dashes_used", 0);
      }
   }

   @Override
   public boolean onKey(ServerPlayer p, int key, boolean down) {
      if (key != 0 || !down) {
         return false;
      } else if (!p.onGround() && !p.isInWater() && !p.getAbilities().flying && !p.isFallFlying() && !p.isPassenger()) {
         long now = p.level().getGameTime();
         AirDash.S s = this.states.computeIfAbsent(p.getUUID(), u -> new AirDash.S());
         int food = p.getFoodData().getFoodLevel();
         if (now >= s.ready && s.dashes < (int)this.num("max_dashes") && food > (int)this.num("min_hunger_exclusive")) {
            s.dashes++;
            VisualState.set(p, "dashes_used", s.dashes);
            VisualState.bump(p, "dash");
            s.ready = now + (long)this.num("cooldown_ticks");
            p.getFoodData().setFoodLevel(food - (int)this.num("hunger_cost"));
            Vec3 look = p.getLookAngle();
            Vec3 flat = new Vec3(look.x, 0.0, look.z);
            flat = flat.lengthSqr() < 1.0E-4 ? Vec3.ZERO : flat.normalize();
            double v = this.num("distance_blocks") * 0.09;
            p.setDeltaMovement(flat.x * v, Math.max(look.y * v, 0.0) + 0.08, flat.z * v);
            p.hurtMarked = true;
            p.resetFallDistance();
            p.level().sendParticles(ParticleTypes.CLOUD, p.getX(), p.getY() + 0.5, p.getZ(), 15, 0.3, 0.3, 0.3, 0.05);
            return true;
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   @Override
   public void onRemove(ServerPlayer p) {
      this.states.remove(p.getUUID());
   }

   @Override
   public void forget(UUID id) {
      this.states.remove(id);
   }

   private static final class S {
      int dashes;
      long ready;
   }
}
