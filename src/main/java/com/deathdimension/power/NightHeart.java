package com.deathdimension.power;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.level.Level;

public final class NightHeart extends Power {
   public NightHeart() {
      super("night_heart");
   }

   private boolean night(ServerPlayer p) {
      if (p.level().dimension() != Level.OVERWORLD) {
         return false;
      } else {
         long t = Math.floorMod(p.level().getOverworldClockTime(), 24000L);
         return t >= (long)this.num("night_start") && t < (long)this.num("night_end");
      }
   }

   @Override
   public void tick(ServerPlayer p, long now) {
      if (now % 10L == 0L) {
         double amount;
         if (this.night(p)) {
            amount = this.num("night_bonus");
         } else {
            AttributeInstance inst = p.getAttribute(Attributes.MAX_HEALTH);
            AttributeModifier cur = inst == null ? null : inst.getModifier(modId("power_night_heart"));
            double base = p.getMaxHealth() - (cur == null ? 0.0 : cur.amount());
            amount = -Math.min(this.num("day_penalty"), Math.max(0.0, base - this.num("min_max_health")));
         }

         setMod(p, Attributes.MAX_HEALTH, "power_night_heart", amount, Operation.ADD_VALUE);
         if (p.getHealth() > p.getMaxHealth()) {
            p.setHealth(p.getMaxHealth());
         }
      }
   }

   @Override
   public void onRemove(ServerPlayer p) {
      clearMod(p, Attributes.MAX_HEALTH, "power_night_heart");
      if (p.getHealth() > p.getMaxHealth()) {
         p.setHealth(p.getMaxHealth());
      }
   }
}
