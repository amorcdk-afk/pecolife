package com.deathdimension.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;

/** The winner's snail wears the same crown as its owner. */
public final class SnailCrownLayer extends RenderLayer<SnailRenderState, SnailModel> {
   public SnailCrownLayer(RenderLayerParent<SnailRenderState, SnailModel> parent) {
      super(parent);
   }

   @Override
   public void submit(PoseStack ps, SubmitNodeCollector c, int light, SnailRenderState state, float yRot, float xRot) {
      if (state.crown != 0) {
         ps.pushPose();
         CrownView.render(c, ps, state.crown, state.ageInTicks, light, 14.5F, 0.5F, false);
         ps.popPose();
      }
   }
}
