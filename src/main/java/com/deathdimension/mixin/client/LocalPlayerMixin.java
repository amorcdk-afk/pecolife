package com.deathdimension.mixin.client;

import com.deathdimension.client.PowerClient;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = {LocalPlayer.class}, remap = false)
public abstract class LocalPlayerMixin {
   @Inject(
      method = {"canStartSprinting"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void pecolife$noSprint(CallbackInfoReturnable<Boolean> cir) {
      if (PowerClient.sprintBlocked()) {
         cir.setReturnValue(false);
      }
   }
}
