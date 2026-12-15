package com.deathdimension.mixin.client;

import com.deathdimension.power.PlayerFlags;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = {Player.class}, remap = false)
public abstract class PlayerMixin {
   @Inject(
      method = {"getDesiredPose"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void pecolife$crawl(CallbackInfoReturnable<Pose> cir) {
      Player self = (Player)(Object)this;
      if (PlayerFlags.has(self, 1) && !self.isSleeping() && !self.isPassenger() && !self.isFallFlying()) {
         cir.setReturnValue(Pose.SWIMMING);
      }
   }
}
