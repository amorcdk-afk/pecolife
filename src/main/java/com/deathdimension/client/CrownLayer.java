package com.deathdimension.client;

import com.deathdimension.Seasons;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.player.Player;

/** Draws a past season winner's crown above their head, for everyone to see. */
public final class CrownLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
   public CrownLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
      super(parent);
   }

   @Override
   public void submit(PoseStack ps, SubmitNodeCollector c, int light, AvatarRenderState state, float yRot, float xRot) {
      if (state.isInvisible) {
         return;
      }
      Minecraft mc = Minecraft.getInstance();
      if (mc.level != null && mc.level.getEntity(state.id) instanceof Player p) {
         UUID id = p.getUUID();
         int type = CrownView.type(id);
         if (type != 0) {
            PlayerModel m = (PlayerModel)this.getParentModel();
            m.setupAnim(state);
            ps.pushPose();
            // Sits on the head and follows its rotation (head spans y -8..0 in head space).
            m.head.translateAndRotate(ps);
            CrownView.render(c, ps, type, state.ageInTicks, light, -8.4F, 1.05F, false);
            ps.popPose();
         }
      }
   }
}
