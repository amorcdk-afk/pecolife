package com.deathdimension;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

/**
 * Freezes a player in place without teleporting them: they can still look around, but walking speed, jumping
 * and (for spectators) flying speed are zero. Uses transient modifiers, so nothing is saved to the player.
 */
public final class Freeze {
   private static final net.minecraft.resources.Identifier ID = DeathDimension.id("freeze");
   private static final float DEFAULT_FLY_SPEED = 0.05F;

   private Freeze() {
   }

   private static void put(AttributeInstance a) {
      if (a != null) {
         a.addOrUpdateTransientModifier(new AttributeModifier(ID, -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
      }
   }

   private static void drop(AttributeInstance a) {
      if (a != null) {
         a.removeModifier(ID);
      }
   }

   public static boolean isFrozen(ServerPlayer p) {
      AttributeInstance a = p.getAttribute(Attributes.MOVEMENT_SPEED);
      return a != null && a.hasModifier(ID);
   }

   /** Idempotent: safe to call every tick. */
   public static void apply(ServerPlayer p) {
      if (!isFrozen(p)) {
         put(p.getAttribute(Attributes.MOVEMENT_SPEED));
         put(p.getAttribute(Attributes.JUMP_STRENGTH));
      }
      if (p.getAbilities().getFlyingSpeed() != 0.0F) {
         p.getAbilities().setFlyingSpeed(0.0F);
         p.onUpdateAbilities();
      }
   }

   public static void release(ServerPlayer p) {
      drop(p.getAttribute(Attributes.MOVEMENT_SPEED));
      drop(p.getAttribute(Attributes.JUMP_STRENGTH));
      if (p.getAbilities().getFlyingSpeed() == 0.0F) {
         p.getAbilities().setFlyingSpeed(DEFAULT_FLY_SPEED);
         p.onUpdateAbilities();
      }
   }
}
