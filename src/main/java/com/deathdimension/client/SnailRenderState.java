package com.deathdimension.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;

/** Per-frame copy of a Snail's server-synced state, extracted in SnailRenderer.extractRenderState. */
public class SnailRenderState extends LivingEntityRenderState {
   public String visualState = "walking";
   public String snailName = "";
   public int ticksInState;
   public float distanceToOwner = 1000.0F;
   public Identifier skinTexture;
   public int crown;
   public net.minecraft.client.model.geom.ModelPart customModel;
}
