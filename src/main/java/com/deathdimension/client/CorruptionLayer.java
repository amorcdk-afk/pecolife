package com.deathdimension.client;

import com.deathdimension.DeathDimension;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;

public final class CorruptionLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
   public static final float BLEND_TICKS = 60.0F;
   private static final ModelPart SHARD;
   private static final boolean[] MASK = new boolean[]{true, true, true, true, true, true};

   private static Identifier tex(String name) {
      return DeathDimension.id("textures/entity/corruption/" + name + ".png");
   }

   public CorruptionLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
      super(parent);
   }

   private static int argb(float a, int rgb) {
      return Math.max(0, Math.min(255, (int)(a * 255.0F))) << 24 | rgb & 16777215;
   }

   private static int shards(int stage) {
      return stage < 3 ? 0 : (stage == 3 ? 2 : 5);
   }

   public void submit(PoseStack ps, SubmitNodeCollector c, int light, AvatarRenderState state, float yRot, float xRot) {
      if (SeasonsClient.isEnabled("watcher_corruption") && ClientConfig.showCorruption() && !state.isInvisible && !state.isSpectator) {
         Minecraft mc = Minecraft.getInstance();
         if (mc.level != null && mc.level.getEntity(state.id) instanceof Player p) {
            if (p != mc.player || ClientConfig.showOwnPowerVisuals()) {
               UUID id = p.getUUID();
               int stage = PowerView.stage(id);
               int prev = PowerView.prevStage(id);
               if (stage != 0 || prev != 0) {
                  float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
                  float b = Math.max(0.0F, Math.min(1.0F, PowerView.since(id, "corruption", partial) / 60.0F));
                  PlayerModel m = (PlayerModel)this.getParentModel();
                  m.setupAnim(state);
                  boolean skip = ClientConfig.corruptionSkipArmor();
                  MASK[0] = ClientConfig.corruptionHead() && (!skip || p.getItemBySlot(EquipmentSlot.HEAD).isEmpty());
                  boolean chest = skip && !p.getItemBySlot(EquipmentSlot.CHEST).isEmpty();
                  MASK[1] = ClientConfig.corruptionBody() && !chest;
                  MASK[2] = MASK[3] = ClientConfig.corruptionArms() && !chest;
                  MASK[4] = MASK[5] = ClientConfig.corruptionLegs()
                     && (!skip || p.getItemBySlot(EquipmentSlot.LEGS).isEmpty() && p.getItemBySlot(EquipmentSlot.FEET).isEmpty());
                  float age = state.ageInTicks;
                  if (prev != stage) {
                     if (prev > 0) {
                        this.skin(ps, c, m, prev, 1.0F - b, light);
                     }

                     if (stage > 0) {
                        this.skin(ps, c, m, stage, b, light);
                     }
                  } else {
                     this.skin(ps, c, m, stage, 1.0F, light);
                  }

                  if (stage >= 5 || prev >= 5) {
                     float a = (stage >= 5 ? (prev >= 5 ? 1.0F : b) : 1.0F - b) * (0.55F + 0.45F * (float)Math.sin(age * 0.07F));
                     ps.pushPose();
                     ps.scale(1.07F, 1.04F, 1.07F);
                     parts(c, ps, m, RenderTypes.entityTranslucentEmissive(tex("shimmer")), 15728880, argb(a * 0.6F, 16777215));
                     ps.popPose();
                  }

                  int n = shards(stage);
                  int old = shards(prev);
                  if (n > 0 || old > 0) {
                     int count = Math.max(n, old);
                     ps.pushPose();
                     m.head.translateAndRotate(ps);

                     for (int i = 0; i < count; i++) {
                        float grow = i >= old && prev != stage ? b : 1.0F;
                        float shrink = i < n ? 1.0F : 1.0F - b;
                        float s = grow * shrink;
                        if (!(s <= 0.01F)) {
                           float ang = age * (count > 2 ? 0.025F : 0.018F) + (float)((Math.PI * 2) * i / count);
                           float rad = count > 2 ? 7.5F : 6.5F;
                           float bob = (float)Math.sin(age * 0.05F + i * 1.7F) * 1.2F;
                           SHARD.setPos((float)Math.cos(ang) * rad, -5.0F + bob, (float)Math.sin(ang) * rad);
                           SHARD.setRotation(age * 0.02F + i, ang, 0.4F * i);
                           SHARD.xScale = s;
                           SHARD.yScale = s;
                           SHARD.zScale = s;
                           c.submitModelPart(
                              SHARD,
                              ps,
                              RenderTypes.entityTranslucentEmissive(tex("shard")),
                              15728880,
                              OverlayTexture.NO_OVERLAY,
                              null,
                              argb(0.85F, 16777215),
                              null
                           );
                        }
                     }

                     ps.popPose();
                  }
               }
            }
         }
      }
   }

   public static void firstPerson(PoseStack ps, SubmitNodeCollector c, int light, ModelPart arm) {
      if (SeasonsClient.isEnabled("watcher_corruption") && ClientConfig.showCorruption() && ClientConfig.corruptionArms()) {
         Minecraft mc = Minecraft.getInstance();
         if (mc.player != null) {
            UUID id = mc.player.getUUID();
            int stage = PowerView.stage(id);
            int prev = PowerView.prevStage(id);
            if (stage != 0 || prev != 0) {
               float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
               float b = Math.max(0.0F, Math.min(1.0F, PowerView.since(id, "corruption", partial) / 60.0F));
               float ox = arm.xScale;
               float oy = arm.yScale;
               float oz = arm.zScale;
               arm.xScale = 1.05F;
               arm.yScale = 1.02F;
               arm.zScale = 1.05F;
               if (prev != stage) {
                  if (prev > 0) {
                     hand(ps, c, light, arm, prev, 1.0F - b);
                  }

                  if (stage > 0) {
                     hand(ps, c, light, arm, stage, b);
                  }
               } else {
                  hand(ps, c, light, arm, stage, 1.0F);
               }

               arm.xScale = ox;
               arm.yScale = oy;
               arm.zScale = oz;
            }
         }
      }
   }

   private static void hand(PoseStack ps, SubmitNodeCollector c, int light, ModelPart arm, int stage, float alpha) {
      if (!(alpha <= 0.01F)) {
         c.submitModelPart(arm, ps, RenderTypes.entityTranslucent(tex("stage_" + stage)), light, OverlayTexture.NO_OVERLAY, null, argb(alpha, 16777215), null);
         if (stage >= 4) {
            c.submitModelPart(
               arm,
               ps,
               RenderTypes.entityTranslucentEmissive(tex("stage_" + stage + "_glow")),
               15728880,
               OverlayTexture.NO_OVERLAY,
               null,
               argb(alpha, 16777215),
               null
            );
         }
      }
   }

   private void skin(PoseStack ps, SubmitNodeCollector c, PlayerModel m, int stage, float alpha, int light) {
      if (!(alpha <= 0.01F)) {
         ps.pushPose();
         ps.scale(1.012F, 1.008F, 1.012F);
         parts(c, ps, m, RenderTypes.entityTranslucent(tex("stage_" + stage)), light, argb(alpha, 16777215));
         if (stage >= 4) {
            parts(c, ps, m, RenderTypes.entityTranslucentEmissive(tex("stage_" + stage + "_glow")), 15728880, argb(alpha, 16777215));
         }

         ps.popPose();
      }
   }

   private static void parts(SubmitNodeCollector c, PoseStack ps, PlayerModel m, RenderType rt, int light, int tint) {
      ModelPart[] all = new ModelPart[]{m.head, m.body, m.rightArm, m.leftArm, m.rightLeg, m.leftLeg};

      for (int i = 0; i < all.length; i++) {
         if (MASK[i]) {
            c.submitModelPart(all[i], ps, rt, light, OverlayTexture.NO_OVERLAY, null, tint, null);
         }
      }
   }

   static {
      MeshDefinition mesh = new MeshDefinition();
      mesh.getRoot()
         .addOrReplaceChild("c", CubeListBuilder.create().texOffs(0, 0).addBox(-1.0F, -1.5F, -0.5F, 2.0F, 3.0F, 1.0F, CubeDeformation.NONE), PartPose.ZERO);
      SHARD = mesh.getRoot().bake(16, 16);
   }
}
