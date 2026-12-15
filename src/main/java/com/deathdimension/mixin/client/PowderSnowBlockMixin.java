package com.deathdimension.mixin.client;

import com.deathdimension.power.PlayerFlags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.PowderSnowBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = {PowderSnowBlock.class}, remap = false)
public abstract class PowderSnowBlockMixin {
   @Inject(
      method = {"canEntityWalkOnPowderSnow"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private static void pecolife$wool(Entity entity, CallbackInfoReturnable<Boolean> cir) {
      if (entity instanceof Player && PlayerFlags.has(entity, 4)) {
         cir.setReturnValue(true);
      }
   }
}
