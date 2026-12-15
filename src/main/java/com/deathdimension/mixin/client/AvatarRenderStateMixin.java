package com.deathdimension.mixin.client;

import com.deathdimension.client.SquashHolder;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(value = {AvatarRenderState.class}, remap = false)
public abstract class AvatarRenderStateMixin implements SquashHolder {
   @Unique
   private float[] pecolife$squash;

   @Override
   public float[] pecolife$getSquash() {
      return this.pecolife$squash;
   }

   @Override
   public void pecolife$setSquash(float[] squash) {
      this.pecolife$squash = squash;
   }
}
