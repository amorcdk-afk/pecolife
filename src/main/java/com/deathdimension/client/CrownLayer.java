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
      if (state.isInvisible || !SeasonsClient.isEnabled("winner_ceremony")) {
         return;
      }
      Minecraft mc = Minecraft.getInstance();
      if (mc.level != null && mc.level.getEntity(state.id) instanceof Player p) {
         UUID id = p.getUUID();
         int type = CrownView.type(id);
         if (type != 0) {
            ps.pushPose();
            // Highest of all visuals: above the head (head spans y -8..0 in model space).
            CrownView.render(c, ps, type, state.ageInTicks, light, -15.0F, 0.75F);
            ps.popPose();
         }
      }
   }
}
