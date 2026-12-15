package com.deathdimension.mixin.client;

import com.deathdimension.client.CartoonClient;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(value = {Camera.class}, remap = false)
public abstract class CameraMixin {
   @ModifyVariable(
      method = {"setRotation"},
      at = {@At("HEAD")},
      argsOnly = true,
      ordinal = 0
   )
   private float pecolife$yaw(float yRot) {
      return yRot + CartoonClient.yawOffset(0.0F);
   }

   @ModifyVariable(
      method = {"setRotation"},
      at = {@At("HEAD")},
      argsOnly = true,
      ordinal = 1
   )
   private float pecolife$pitch(float xRot) {
      return xRot + CartoonClient.pitchOffset(0.0F);
   }
}
