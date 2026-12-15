package com.deathdimension.power;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;

public final class Momentum extends Power {
   private final Map<UUID, Momentum.S> states = new HashMap<>();

   public Momentum() {
      super("momentum");
   }

   @Override
   public void tick(ServerPlayer p, long now) {
      Momentum.S s = this.states.computeIfAbsent(p.getUUID(), u -> new Momentum.S());
      double max = this.num("boost");
      if (s.boost < 0.0) {
         s.boost = max;
      }

      VisualState.set(p, "momentum", (int)Math.round(s.boost / Math.max(1.0E-6, max) * 10.0) * 10);
      if (p.isSprinting()) {
         s.idle = 0;
         s.boost = Math.max(0.0, s.boost - max / this.num("decay_ticks"));
         setMod(p, Attributes.MOVEMENT_SPEED, "power_momentum", s.boost, Operation.ADD_MULTIPLIED_TOTAL);
      } else {
         if (++s.idle >= (int)this.num("refill_after_ticks")) {
            if (s.boost < max - 1.0E-9) {
               VisualState.bump(p, "momentum_full");
            }

            s.boost = max;
         }

         clearMod(p, Attributes.MOVEMENT_SPEED, "power_momentum");
      }
   }

   @Override
   public void onRemove(ServerPlayer p) {
      clearMod(p, Attributes.MOVEMENT_SPEED, "power_momentum");
      this.states.remove(p.getUUID());
   }

   @Override
   public void forget(UUID id) {
      this.states.remove(id);
   }

   private static final class S {
      double boost = -1.0;
      int idle;
   }
}
