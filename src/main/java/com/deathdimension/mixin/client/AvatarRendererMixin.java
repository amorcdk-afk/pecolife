package com.deathdimension.mixin.client;

import com.deathdimension.client.CartoonClient;
import com.deathdimension.client.CorruptionClient;
import com.deathdimension.client.CorruptionLayer;
import com.deathdimension.client.PowerLayer;
import com.deathdimension.client.SquashHolder;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Avatar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = {AvatarRenderer.class}, remap = false)
public abstract class AvatarRendererMixin {
   @Inject(
      method = {"extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V"},
      at = {@At("TAIL")}
   )
   private void pecolife$extract(Avatar entity, AvatarRenderState state, float partial, CallbackInfo ci) {
      ((SquashHolder)state).pecolife$setSquash(CartoonClient.squash(entity.getUUID(), partial));
   }

   @Inject(
      method = {"scale"},
      at = {@At("TAIL")}
   )
   private void pecolife$squash(AvatarRenderState state, PoseStack poseStack, CallbackInfo ci) {
      float[] s = ((SquashHolder)state).pecolife$getSquash();
      if (s != null) {
         poseStack.scale(s[0], s[1], s[0]);
      }

      float lift = CorruptionClient.hover(state.id, state.ageInTicks);
      if (lift != 0.0F) {
         poseStack.translate(0.0F, lift, 0.0F);
      }
   }

   @Inject(
      method = {"renderHand"},
      at = {@At("TAIL")}
   )
   private void pecolife$hand(PoseStack ps, SubmitNodeCollector c, int light, Identifier skin, ModelPart arm, boolean sleeve, CallbackInfo ci) {
      CorruptionLayer.firstPerson(ps, c, light, arm);
      PowerLayer.firstPerson(ps, c, light, arm, arm == ((PlayerModel)((AvatarRenderer)(Object)this).getModel()).rightArm);
   }
}
