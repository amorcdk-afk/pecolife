package com.deathdimension;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

public final class Sounds {
   public static SoundEvent SNAIL_WALK;
   public static SoundEvent SNAIL_ATTACK;
   public static SoundEvent SNAIL_FALL;
   public static SoundEvent SNAIL_FLY;
   public static SoundEvent SNAIL_PROPELLER;
   public static SoundEvent SNAIL_DROWN;
   public static SoundEvent SNAIL_BURN;
   public static SoundEvent SNAIL_LAVA;

   private Sounds() {
   }

   private static SoundEvent reg(String key) {
      Identifier id = DeathDimension.id(key);
      return Registry.register(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id));
   }

   public static void register() {
      Identifier id = DeathDimension.id("music.inbetween");
      Registry.register(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id));
      SNAIL_WALK = reg("entity.snail.walk");
      SNAIL_ATTACK = reg("entity.snail.attack");
      SNAIL_FALL = reg("entity.snail.fall");
      SNAIL_FLY = reg("entity.snail.fly");
      SNAIL_PROPELLER = reg("entity.snail.propeller");
      SNAIL_DROWN = reg("entity.snail.drown");
      SNAIL_BURN = reg("entity.snail.burn");
      SNAIL_LAVA = reg("entity.snail.lava");
   }
}
