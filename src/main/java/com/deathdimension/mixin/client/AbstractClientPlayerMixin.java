package com.deathdimension.mixin.client;

import com.deathdimension.client.SkinManager;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.player.PlayerSkin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = {AbstractClientPlayer.class}, remap = false)
public abstract class AbstractClientPlayerMixin {
   @Inject(
      method = {"getSkin"},
      at = {@At("RETURN")},
      cancellable = true
   )
   private void pecolife$lifeSkin(CallbackInfoReturnable<PlayerSkin> cir) {
      PlayerSkin custom = SkinManager.override(((AbstractClientPlayer)(Object)this).getUUID(), (PlayerSkin)cir.getReturnValue());
      if (custom != null) {
         cir.setReturnValue(custom);
      }
   }
}
