package com.deathdimension.client;

import com.deathdimension.DeathDimension;
import com.deathdimension.Snail;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;

public class SnailRenderer extends MobRenderer<Snail, SnailRenderState, SnailModel> {
   private static final Identifier DEFAULT_TEXTURE = DeathDimension.id("textures/entity/snail/default.png");

   public SnailRenderer(EntityRendererProvider.Context ctx) {
      super(ctx, new SnailModel(ctx.bakeLayer(SnailClient.SNAIL_LAYER)), 0.3F);
      this.addLayer(new SnailCustomModel.Layer(this));
      this.addLayer(new SnailCrownLayer(this));
   }

   @Override
   public SnailRenderState createRenderState() {
      return new SnailRenderState();
   }

   @Override
   public void extractRenderState(Snail entity, SnailRenderState state, float partialTick) {
      super.extractRenderState(entity, state, partialTick);
      state.visualState = entity.visualState();
      state.snailName = entity.snailName();
      state.ticksInState = entity.ticksInVisualState();
      state.distanceToOwner = entity.distanceToOwnerClient();
      state.skinTexture = SnailClient.resolveSkin(entity.owner(), state.snailName);
      state.crown = CrownView.type(entity.owner());
      state.customModel = SnailCustomModel.get(entity.owner());
   }

   @Override
   public Identifier getTextureLocation(SnailRenderState state) {
      return state.skinTexture != null ? state.skinTexture : DEFAULT_TEXTURE;
   }
}
