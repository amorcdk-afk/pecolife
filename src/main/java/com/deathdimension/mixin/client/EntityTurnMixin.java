package com.deathdimension.mixin.client;

import com.deathdimension.client.GalleryLock;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = {Entity.class}, remap = false)
public abstract class EntityTurnMixin {
   @Inject(
      method = {"turn"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void pecolife$lock(double xo, double yo, CallbackInfo ci) {
      if (GalleryLock.locked() && (Object)this == Minecraft.getInstance().player) {
         ci.cancel();
      }
   }
}
