package com.deathdimension.power;

import com.deathdimension.Net;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

public final class CamelDash extends Power {
   private final Map<UUID, CamelDash.S> states = new HashMap<>();

   public CamelDash() {
      super("camel_dash");
   }

   @Override
   public void tick(ServerPlayer p, long now) {
      CamelDash.S s = this.states.get(p.getUUID());
      if (s != null) {
         VisualState.set(
            p, "charge", s.chargeStart >= 0L ? (int)Math.min(10.0, (now - s.chargeStart) * 10L / Math.max(1.0, this.num("max_charge_ticks"))) * 10 : 0
         );
         if (s.chargeStart >= 0L && now - s.chargeStart > 200L) {
            s.chargeStart = -1L;
         }

         if (now < s.noSprintUntil && p.isSprinting()) {
            p.setSprinting(false);
         }
      }
   }

   @Override
   public boolean onKey(ServerPlayer p, int key, boolean down) {
      if (key != 0) {
         return false;
      } else {
         long now = p.level().getGameTime();
         CamelDash.S s = this.states.computeIfAbsent(p.getUUID(), u -> new CamelDash.S());
         if (down) {
            if (now >= s.ready && !p.isInWater() && !p.isPassenger()) {
               s.chargeStart = now;
               return true;
            } else {
               return false;
            }
         } else if (s.chargeStart < 0L) {
            return false;
         } else {
            double charge = Math.min(1.0, (now - s.chargeStart) / this.num("max_charge_ticks"));
            s.chargeStart = -1L;
            if (!(charge < 0.1) && now >= s.ready) {
               s.ready = now + (long)this.num("cooldown_ticks");
               VisualState.bump(p, "lunge");
               s.noSprintUntil = now + (long)this.num("no_sprint_ticks");
               Vec3 look = p.getLookAngle();
               Vec3 flat = new Vec3(look.x, 0.0, look.z);
               flat = flat.lengthSqr() < 1.0E-4 ? Vec3.ZERO : flat.normalize();
               double speed = this.num("min_speed") + (this.num("max_speed") - this.num("min_speed")) * charge;
               p.setDeltaMovement(flat.x * speed, this.num("lift") * (0.5 + 0.5 * charge), flat.z * speed);
               p.hurtMarked = true;
               p.setSprinting(false);
               ServerPlayNetworking.send(p, new Net.SprintBlock((int)this.num("no_sprint_ticks")));
               p.level().playSound(null, p.blockPosition(), SoundEvents.CAMEL_DASH, SoundSource.PLAYERS, 1.0F, 1.0F);
               return true;
            } else {
               return true;
            }
         }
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
      long chargeStart = -1L;
      long ready;
      long noSprintUntil;
   }
}
