package com.deathdimension.client;

import com.deathdimension.DeathDimension;
import com.deathdimension.power.Climb;
import com.deathdimension.power.PlayerFlags;
import com.deathdimension.power.PowerConfig;
import com.deathdimension.power.PowerTree;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.Map.Entry;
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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

public final class PowerLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
   private static final float U = 0.8F;
   private static final ModelPart CLIMB_R = mk(0.25F, -3.0F, 4.0F, -2.0F, 4.0F, 6.0F, 4.0F);
   private static final ModelPart CLIMB_L = mk(0.25F, -1.0F, 4.0F, -2.0F, 4.0F, 6.0F, 4.0F);
   private static final ModelPart CLIMB_R2 = mk(0.6F, -3.0F, 4.0F, -2.0F, 4.0F, 6.0F, 4.0F);
   private static final ModelPart CLIMB_L2 = mk(0.6F, -1.0F, 4.0F, -2.0F, 4.0F, 6.0F, 4.0F);
   private static final ModelPart BOOT = mk(0.25F, -2.0F, 5.5F, -2.0F, 4.0F, 6.5F, 4.0F);
   private static final ModelPart GLAZE_BODY = mk(0.5F, -4.0F, 0.0F, -2.0F, 8.0F, 12.0F, 4.0F);
   private static final ModelPart GLAZE_ARM_R = mk(0.5F, -3.0F, -2.0F, -2.0F, 4.0F, 12.0F, 4.0F);
   private static final ModelPart GLAZE_ARM_L = mk(0.5F, -1.0F, -2.0F, -2.0F, 4.0F, 12.0F, 4.0F);
   private static final ModelPart GLAZE_LEG = mk(0.5F, -2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F);
   private static final ModelPart WING_HEAD_P = mk(0.0F, 0.0F, 0.0F, -2.0F, 9.0F, 0.9F, 4.5F);
   private static final ModelPart WING_HEAD_N = mk(0.0F, -9.0F, 0.0F, -2.0F, 9.0F, 0.9F, 4.5F);
   private static final ModelPart FEATHER = mk(0.0F, -0.3F, -1.0F, 0.0F, 0.6F, 2.0F, 4.5F);
   private static final ModelPart WING_L = mk(0.0F, 0.0F, 0.0F, 0.0F, 9.0F, 1.2F, 0.6F, 0.0F, 1.2F, 0.0F, 7.0F, 1.2F, 0.6F, 0.0F, 2.4F, 0.0F, 5.0F, 1.2F, 0.6F);
   private static final ModelPart WING_R = mk(
      0.0F, -9.0F, 0.0F, 0.0F, 9.0F, 1.2F, 0.6F, -7.0F, 1.2F, 0.0F, 7.0F, 1.2F, 0.6F, -5.0F, 2.4F, 0.0F, 5.0F, 1.2F, 0.6F
   );
   private static final ModelPart SOLE = mk(0.3F, -2.0F, 10.6F, -2.0F, 4.0F, 1.4F, 4.0F);
   private static final ModelPart SCARF = mk(0.0F, -4.4F, -0.4F, -2.4F, 8.8F, 2.0F, 4.8F);
   private static final ModelPart SCARF_END = mk(0.0F, -0.8F, 0.0F, 0.0F, 1.6F, 7.0F, 0.6F);
   private static final ModelPart HEART = mk(
      0.0F,
      -2.0F,
      2.0F,
      -2.15F,
      1.6F,
      0.8F,
      0.2F,
      0.4F,
      2.0F,
      -2.15F,
      1.6F,
      0.8F,
      0.2F,
      -2.0F,
      2.8F,
      -2.15F,
      4.0F,
      0.8F,
      0.2F,
      -1.2F,
      3.6F,
      -2.15F,
      2.4F,
      0.8F,
      0.2F,
      -0.4F,
      4.4F,
      -2.15F,
      0.8F,
      0.8F,
      0.2F
   );
   private static final ModelPart HEART_CRACKED = mk(
      0.0F,
      -2.0F,
      2.0F,
      -2.15F,
      1.6F,
      0.8F,
      0.2F,
      0.4F,
      2.0F,
      -2.15F,
      1.6F,
      0.8F,
      0.2F,
      -2.0F,
      2.8F,
      -2.15F,
      1.6F,
      0.8F,
      0.2F,
      0.4F,
      2.8F,
      -2.15F,
      1.6F,
      0.8F,
      0.2F,
      -1.2F,
      3.6F,
      -2.15F,
      0.8F,
      0.8F,
      0.2F,
      0.4F,
      3.6F,
      -2.15F,
      0.8F,
      0.8F,
      0.2F,
      -0.4F,
      4.4F,
      -2.15F,
      0.8F,
      0.8F,
      0.2F
   );
   private static final ModelPart BAND = mk(0.35F, -2.0F, 9.0F, -2.0F, 4.0F, 1.0F, 4.0F);
   private static final ModelPart PAD_ARM_R = mk(0.3F, -3.0F, 3.5F, -2.0F, 4.0F, 2.0F, 4.0F);
   private static final ModelPart PAD_ARM_L = mk(0.3F, -1.0F, 3.5F, -2.0F, 4.0F, 2.0F, 4.0F);
   private static final ModelPart PAD_LEG = mk(0.3F, -2.0F, 4.0F, -2.0F, 4.0F, 2.2F, 4.0F);
   private static final ModelPart COAT1 = mk(0.4F, -4.0F, 0.0F, -2.0F, 8.0F, 12.0F, 4.0F);
   private static final ModelPart COAT2 = mk(0.8F, -4.0F, 0.0F, -2.0F, 8.0F, 12.0F, 4.0F);
   private static final ModelPart COAT3 = mk(1.2F, -4.0F, 0.0F, -2.0F, 8.0F, 12.0F, 4.0F);
   private static final ModelPart SHARD = mk(0.0F, -1.0F, -1.5F, -0.5F, 2.0F, 3.0F, 1.0F);
   private static final ModelPart EYES = mk(0.0F, -3.0F, -4.2F, -4.12F, 2.0F, 1.3F, 0.15F, 1.0F, -4.2F, -4.12F, 2.0F, 1.3F, 0.15F);
   private static final ModelPart SHIELD = mk(0.1F, -3.5F, 1.5F, 2.2F, 7.0F, 9.0F, 1.2F);
   private static final ModelPart SHIELD_BOSS = mk(0.0F, -1.0F, 4.5F, 3.4F, 2.0F, 2.0F, 1.0F);
   private static final ModelPart FLAME = mk(0.0F, 1.8F, 1.6F, -2.2F, 1.4F, 2.2F, 0.2F);
   private static final ModelPart ANKLE = mk(0.3F, -2.0F, 9.0F, -2.0F, 4.0F, 1.5F, 4.0F);
   private static final ModelPart HEEL = mk(0.0F, -1.0F, 9.5F, 2.0F, 2.0F, 2.5F, 1.5F);
   private static final ModelPart PLATE = mk(0.35F, -4.0F, 0.0F, -2.0F, 8.0F, 6.0F, 4.0F);
   private static final ModelPart PLATE2 = mk(0.55F, -4.0F, 0.0F, -2.0F, 8.0F, 12.0F, 4.0F);
   private static final ModelPart TANK = mk(0.0F, -2.5F, 1.0F, 2.2F, 5.0F, 7.0F, 3.0F);
   private static final ModelPart HEAVY = mk(0.4F, -2.0F, 6.0F, -2.0F, 4.0F, 6.0F, 4.0F);
   private static final ModelPart KNEE = mk(0.3F, -2.0F, 4.5F, -2.0F, 4.0F, 1.2F, 4.0F);
   private static final ModelPart CUFF_R = mk(0.3F, -3.0F, 7.0F, -2.0F, 4.0F, 2.0F, 4.0F);
   private static final ModelPart CUFF_L = mk(0.3F, -1.0F, 7.0F, -2.0F, 4.0F, 2.0F, 4.0F);
   private static final ModelPart BAND_R = mk(0.35F, -3.0F, 4.5F, -2.0F, 4.0F, 1.2F, 4.0F);
   private static final ModelPart BAND_L = mk(0.35F, -1.0F, 4.5F, -2.0F, 4.0F, 1.2F, 4.0F);
   private static final ModelPart GLOVE_R = mk(0.5F, -3.0F, 9.5F, -2.0F, 4.0F, 2.5F, 4.0F);
   private static final ModelPart GLOVE_L = mk(0.5F, -1.0F, 9.5F, -2.0F, 4.0F, 2.5F, 4.0F);
   private static final ModelPart BLADE_R = mk(0.0F, -3.9F, 1.0F, -0.5F, 0.7F, 9.0F, 1.0F);
   private static final ModelPart BLADE_L = mk(0.0F, 3.2F, 1.0F, -0.5F, 0.7F, 9.0F, 1.0F);
   private static final ModelPart GEM = mk(0.0F, -1.0F, -1.0F, -1.0F, 2.0F, 2.0F, 2.0F);
   private static final List<PowerLayer.Deco> DECOS = new ArrayList<>();
   private static final String[] WARDS = new String[]{"ward_protection", "ward_fire", "ward_blast", "ward_projectile", "ward_fall"};

   private static ModelPart mk(float grow, float... boxes) {
      MeshDefinition mesh = new MeshDefinition();
      CubeListBuilder b = CubeListBuilder.create().texOffs(0, 0);

      for (int i = 0; i + 5 < boxes.length; i += 6) {
         b.addBox(boxes[i], boxes[i + 1], boxes[i + 2], boxes[i + 3], boxes[i + 4], boxes[i + 5], new CubeDeformation(grow));
      }

      mesh.getRoot().addOrReplaceChild("c", b, PartPose.ZERO);
      return mesh.getRoot().bake(64, 64);
   }

   private static void deco(int slot, String id, boolean glow, float... boxes) {
      float[] m = (float[])boxes.clone();
      if (slot == 2) {
         for (int i = 0; i + 5 < m.length; i += 6) {
            m[i] = -m[i] - m[i + 3];
         }
      }

      DECOS.add(new PowerLayer.Deco(id, slot, glow, mk(0.0F, boxes), mk(0.0F, m)));
   }

   private static void decos(SubmitNodeCollector c, PoseStack ps, UUID id, int slot, boolean right, int light, float age) {
      for (PowerLayer.Deco d : DECOS) {
         if (d.slot == slot) {
            int lv = PowerView.level(id, d.id);
            if (lv > 0) {
               ModelPart part = right ? d.a : d.b;
               float sc = lv > 1 ? 1.15F : 1.0F;
               float pulse = d.glow ? 0.75F + 0.25F * (float)Math.sin(age * 0.15F) : 1.0F;
               pose(part, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, sc, sc, sc);
               draw(c, ps, part, "deco_" + d.id, d.glow ? 2 : 0, light, d.glow ? argb(255, scaleRgb(16777215, pulse)) : -1);
            }
         }
      }
   }

   private static int scaleRgb(int rgb, float k) {
      return Math.min(255, (int)((rgb >> 16 & 0xFF) * k)) << 16 | Math.min(255, (int)((rgb >> 8 & 0xFF) * k)) << 8 | Math.min(255, (int)((rgb & 0xFF) * k));
   }

   private static Identifier tex(String name) {
      return DeathDimension.id("textures/entity/powers/" + name + ".png");
   }

   public PowerLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
      super(parent);
   }

   private static void draw(SubmitNodeCollector c, PoseStack ps, ModelPart part, String texture, int mode, int light, int tint) {
      RenderType rt = mode == 2
         ? RenderTypes.entityTranslucentEmissive(tex(texture))
         : (mode == 1 ? RenderTypes.entityTranslucent(tex(texture)) : RenderTypes.entityCutout(tex(texture)));
      c.submitModelPart(part, ps, rt, light, OverlayTexture.NO_OVERLAY, null, tint, null);
   }

   private static void pose(ModelPart p, float x, float y, float z, float rx, float ry, float rz, float sx, float sy, float sz) {
      p.setPos(x, y, z);
      p.setRotation(rx, ry, rz);
      p.xScale = sx;
      p.yScale = sy;
      p.zScale = sz;
   }

   private static void pose(ModelPart p, float x, float y, float z, float rx, float ry, float rz) {
      pose(p, x, y, z, rx, ry, rz, 1.0F, 1.0F, 1.0F);
   }

   private static int argb(int a, int rgb) {
      return a << 24 | rgb & 16777215;
   }

   private static int woolColour() {
      String var0 = PowerConfig.str("woolly", "color", "white");

      return switch (var0) {
         case "red" -> 11546150;
         case "orange" -> 16351261;
         case "yellow" -> 16701501;
         case "lime" -> 8439583;
         case "green" -> 6192150;
         case "cyan" -> 1481884;
         case "light_blue" -> 3847130;
         case "blue" -> 3949738;
         case "purple" -> 8991416;
         case "magenta" -> 13061821;
         case "pink" -> 15961002;
         case "brown" -> 8606770;
         case "black" -> 1908001;
         case "gray" -> 4673362;
         case "light_gray" -> 10329495;
         default -> 16383998;
      };
   }

   private static void armExtras(SubmitNodeCollector c, PoseStack ps, UUID id, boolean right, int light, float age) {
      decos(c, ps, id, 2, right, light, age);
      int reach = PowerView.level(id, "long_reach");
      int quick = PowerView.level(id, "quick_hands");
      int grip = PowerView.level(id, "miners_grip");
      int edge = PowerView.level(id, "keen_edge");
      if (reach > 0) {
         ModelPart cuff = right ? CUFF_R : CUFF_L;
         pose(cuff, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 1.0F, reach > 1 ? 1.6F : 1.0F, 1.0F);
         draw(c, ps, cuff, "long_reach", 0, light, -1);
      }

      if (quick > 0) {
         ModelPart b = right ? BAND_R : BAND_L;
         boolean glow = (int)(age / 3.0F) % 2 == 0 && quick > 1;
         pose(b, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
         draw(c, ps, b, "quick_hands", glow ? 2 : 0, light, -1);
      }

      if (grip > 0) {
         ModelPart g = right ? GLOVE_R : GLOVE_L;
         pose(g, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 1.0F, grip > 1 ? 1.15F : 1.0F, 1.0F);
         draw(c, ps, g, "miners_grip", 0, light, -1);
      }

      if (edge > 0) {
         ModelPart bl = right ? BLADE_R : BLADE_L;
         pose(bl, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 1.0F, edge > 1 ? 1.3F : 1.0F, 1.0F);
         draw(c, ps, bl, "keen_edge", edge > 1 ? 2 : 0, light, -1);
      }
   }

   public void submit(PoseStack ps, SubmitNodeCollector c, int light, AvatarRenderState state, float yRot, float xRot) {
      if (SeasonsClient.isEnabled("power_visuals") && ClientConfig.showPowerVisuals() && !state.isInvisible && !state.isSpectator) {
         Minecraft mc = Minecraft.getInstance();
         if (mc.level != null && mc.level.getEntity(state.id) instanceof Player p) {
            if (p != mc.player || ClientConfig.showOwnPowerVisuals()) {
               UUID id = p.getUUID();
               if (PowerView.get(id) != null) {
                  PlayerModel m = (PlayerModel)this.getParentModel();
                  m.setupAnim(state);
                  float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
                  float age = state.ageInTicks;
                  boolean flying = state.isFallFlying;
                  boolean grounded = p.onGround();
                  ps.pushPose();
                  m.head.translateAndRotate(ps);
                  int dashLvl = PowerView.level(id, "air_dash");
                  if (dashLvl > 0) {
                     int used = PowerView.state(id, "dashes_used");
                     float flick = PowerView.since(id, "dash", partial);
                     float beat = flick < 16.0F ? Math.max(0.0F, (float)Math.sin(Math.PI * flick / 4.0)) : 0.0F;
                     float idle = (float)Math.sin(age * 0.12F) * 0.04F;

                     for (int side = -1; side <= 1; side += 2) {
                        for (int i = 0; i < 3; i++) {
                           boolean spent = i < used;
                           float len = 1.0F - i * 0.2F;
                           float rz = 0.35F + i * 0.2F + idle - beat * (1.35F + i * 0.1F);
                           pose(
                              side > 0 ? WING_HEAD_P : WING_HEAD_N,
                              side * 4.0F,
                              -4.6F + i * 1.1F,
                              0.5F - i * 0.6F,
                              0.0F,
                              side * (0.15F + beat * 0.2F),
                              side * rz,
                              len,
                              1.0F,
                              1.0F
                           );
                           draw(c, ps, side > 0 ? WING_HEAD_P : WING_HEAD_N, spent ? "air_dash_feather_used" : "air_dash_feather", 0, light, -1);
                        }
                     }
                  }

                  if (PowerView.level(id, "watchers_eyes") > 0) {
                     float b = PowerView.since(id, "eyes", partial);
                     int alpha = b < 8.0F ? 255 : 170;
                     draw(c, ps, EYES, "watchers_eyes", 2, light, argb(alpha, 16777215));
                  }

                  decos(c, ps, id, 0, true, light, age);
                  ps.popPose();
                  ps.pushPose();
                  m.body.translateAndRotate(ps);
                  int layers = PowerView.level(id, "woolly") > 0 ? PowerView.state(id, "wool") : 0;
                  if (layers > 0) {
                     boolean wet = PowerView.state(id, "wet") == 1;
                     int col = woolColour();
                     if (wet) {
                        col = (col >> 16 & 0xFF) * 6 / 10 << 16 | (col >> 8 & 0xFF) * 6 / 10 << 8 | (col & 0xFF) * 6 / 10;
                     }

                     ModelPart coat = layers >= 3 ? COAT3 : (layers == 2 ? COAT2 : COAT1);
                     pose(coat, 0.0F, wet ? 0.5F : 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 1.0F, wet ? 1.05F : 1.0F, 1.0F);
                     draw(c, ps, coat, "woolly", 0, light, argb(255, col));
                  }

                  if (PowerView.level(id, "sticky") > 0 && PlayerFlags.has(p, 16)) {
                     pose(GLAZE_BODY, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
                     draw(c, ps, GLAZE_BODY, "sticky_glaze", 1, light, argb(150, 16777215));
                  }

                  if (PowerView.level(id, "camel_dash") > 0) {
                     float charge = PowerView.state(id, "charge") / 100.0F;
                     float flutter = (float)Math.sin(age * 0.5F) * (0.12F + 0.25F * charge);
                     float lift = 0.12F + charge * 1.0F + flutter;
                     pose(SCARF, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
                     draw(c, ps, SCARF, "camel_scarf", 0, light, -1);
                     pose(SCARF_END, -1.4F, 1.4F, 2.5F, lift, 0.0F, 0.0F);
                     draw(c, ps, SCARF_END, "camel_scarf", 0, light, -1);
                     pose(SCARF_END, 1.2F, 1.4F, 2.6F, lift * 0.85F + flutter, 0.0F, 0.0F, 1.0F, 0.8F, 1.0F);
                     draw(c, ps, SCARF_END, "camel_scarf", 0, light, -1);
                  }

                  if (PowerView.level(id, "night_heart") > 0) {
                     boolean night = isNight(p);
                     float pulse = PowerView.since(id, "night_pulse", partial);
                     float s = pulse < 10.0F ? 1.0F + 0.3F * (float)Math.sin(Math.PI * pulse / 10.0) : 1.0F;
                     ModelPart h = night ? HEART : HEART_CRACKED;
                     pose(h, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, s, s, 1.0F);
                     draw(c, ps, h, night ? "night_heart_red" : "night_heart_dark", night ? 2 : 0, light, -1);
                  }

                  if (PowerView.level(id, "soul_tether") > 0 && PowerView.partner(id) != null) {
                     float f = 1.0F + 0.12F * (float)Math.sin(age * 0.4F);
                     pose(FLAME, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 1.0F, f, 1.0F);
                     draw(c, ps, FLAME, "soul_flame", 2, light, -1);
                  }

                  if (PowerView.level(id, "spiked_shield") > 0) {
                     float hit = PowerView.since(id, "spiked_shield", partial);
                     float k = hit < 8.0F ? 1.0F + 0.25F * (float)Math.sin(Math.PI * hit / 8.0) : 1.0F;
                     pose(SHIELD, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, k, k, k);
                     draw(c, ps, SHIELD, "spiked_shield", hit < 4.0F ? 2 : 0, light, -1);
                     pose(SHIELD_BOSS, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, k, k, k);
                     draw(c, ps, SHIELD_BOSS, "spiked_shield", 0, light, -1);
                  }

                  int iron = PowerView.level(id, "iron_skin");
                  if (iron > 0) {
                     ModelPart pl = iron > 1 ? PLATE2 : PLATE;
                     pose(pl, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
                     draw(c, ps, pl, "iron_skin", 0, light, -1);
                  }

                  if (PowerView.level(id, "deep_breath") > 0) {
                     float bub = p.isUnderWater() ? 1.0F + 0.05F * (float)Math.sin(age * 0.4F) : 1.0F;
                     pose(TANK, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, bub, bub, bub);
                     draw(c, ps, TANK, "deep_breath", 0, light, -1);
                  }

                  if (PowerView.level(id, "air_launch") > 0) {
                     float since = PowerView.since(id, "launch", partial);
                     boolean launching = PowerView.state(id, "launching") == 1;
                     float open;
                     if (since < 14.0F) {
                        open = 0.5F + 0.5F * (float)Math.sin(since * 1.3F);
                     } else if (!flying && (!launching || grounded)) {
                        open = 0.0F;
                     } else {
                        open = 1.0F;
                     }

                     float rz = 1.35F - open * 1.55F;
                     float beat = since < 14.0F ? (float)Math.cos(since * 1.3F) * 0.35F : 0.0F;
                     pose(WING_L, 1.5F, 1.5F, 2.4F, 0.0F, -0.15F, rz + beat, 2.2F, 2.2F, 2.2F);
                     draw(c, ps, WING_L, "air_launch_wing", 0, light, -1);
                     pose(WING_R, -1.5F, 1.5F, 2.4F, 0.0F, 0.15F, -(rz + beat), 2.2F, 2.2F, 2.2F);
                     draw(c, ps, WING_R, "air_launch_wing", 0, light, -1);
                  }

                  int shards = 0;

                  for (String w : WARDS) {
                     shards += PowerView.level(id, w);
                  }

                  if (shards > 0) {
                     int n = 0;

                     for (String w : WARDS) {
                        int lv = PowerView.level(id, w);

                        for (int k = 0; k < lv; n++) {
                           float ang = age * 0.05F + (float)((Math.PI * 2) * n / shards);
                           float flash = PowerView.since(id, w, partial);
                           boolean on = flash < 6.0F;
                           float sc = on ? 1.5F : 1.0F;
                           pose(SHARD, (float)Math.cos(ang) * 6.8F, 7.0F, (float)Math.sin(ang) * 6.8F, 0.0F, -ang + 1.5708F, 0.2F, sc, sc, sc);
                           draw(c, ps, SHARD, w, on ? 2 : 0, light, on ? argb(255, 16777215) : -1);
                           k++;
                        }
                     }
                  }

                  decos(c, ps, id, 1, true, light, age);
                  int gems = 0;

                  for (String g : PowerTree.GEM.keySet()) {
                     if (PowerView.level(id, g) > 0) {
                        gems++;
                     }
                  }

                  if (gems > 0) {
                     int n = 0;

                     for (Entry<String, Integer> e : PowerTree.GEM.entrySet()) {
                        int lv = PowerView.level(id, e.getKey());
                        if (lv > 0) {
                           float ang = -age * 0.04F + (float)((Math.PI * 2) * n / gems);
                           float rad = 9.0F + n % 3 * 0.8F;
                           float y = 3.0F + n % 5 * 1.6F + (float)Math.sin(age * 0.08F + n) * 0.8F;
                           float sc = lv > 1 ? 1.4F : 1.0F;
                           pose(GEM, (float)Math.cos(ang) * rad, y, (float)Math.sin(ang) * rad, age * 0.05F + n, ang, 0.5F, sc, sc, sc);
                           draw(c, ps, GEM, "gem", 2, light, argb(255, e.getValue()));
                           n++;
                        }
                     }
                  }

                  ps.popPose();
                  boolean climbing = PowerView.level(id, "climb") > 0 && Climb.clinging(p);
                  if (PowerView.level(id, "crawl") > 0 && PlayerFlags.has(p, 1)) {
                     boolean var90 = true;
                  } else {
                     boolean var10000 = false;
                  }

                  for (int side = 0; side < 2; side++) {
                     ModelPart arm = side == 0 ? m.rightArm : m.leftArm;
                     ps.pushPose();
                     arm.translateAndRotate(ps);
                     if (PowerView.level(id, "climb") > 0) {
                        ModelPart cp = climbing ? (side == 0 ? CLIMB_R2 : CLIMB_L2) : (side == 0 ? CLIMB_R : CLIMB_L);
                        pose(cp, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
                        draw(c, ps, cp, climbing ? "climb_thick" : "climb", 1, light, argb(climbing ? 215 : 160, 16777215));
                     }

                     if (PowerView.level(id, "crawl") > 0) {
                        ModelPart pad = side == 0 ? PAD_ARM_R : PAD_ARM_L;
                        pose(pad, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
                        draw(c, ps, pad, "crawl_pads", 0, light, -1);
                     }

                     if (PowerView.level(id, "sticky") > 0 && PlayerFlags.has(p, 16)) {
                        ModelPart gx = side == 0 ? GLAZE_ARM_R : GLAZE_ARM_L;
                        pose(gx, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
                        draw(c, ps, gx, "sticky_glaze", 1, light, argb(150, 16777215));
                     }

                     armExtras(c, ps, id, side == 0, light, age);
                     ps.popPose();
                  }

                  float bounce = PowerView.since(id, "bounce", partial);
                  float bsx = 1.0F;
                  float bsy = 1.0F;
                  if (bounce < 6.0F) {
                     float u = bounce / 6.0F;
                     if (u < 0.5F) {
                        bsy = 1.0F - 0.5F * (u / 0.5F);
                        bsx = 1.0F + 0.25F * (u / 0.5F);
                     } else {
                        bsy = 0.5F + 0.65F * ((u - 0.5F) / 0.5F);
                        bsx = 1.25F - 0.3F * ((u - 0.5F) / 0.5F);
                     }
                  }

                  boolean blink = PowerView.since(id, "momentum_full", partial) < 10.0F && (int)(PowerView.since(id, "momentum_full", partial) / 2.0F) % 2 == 0;

                  for (int side = 0; side < 2; side++) {
                     ModelPart leg = side == 0 ? m.rightLeg : m.leftLeg;
                     ps.pushPose();
                     leg.translateAndRotate(ps);
                     if (PowerView.level(id, "sticky") > 0) {
                        pose(BOOT, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
                        draw(c, ps, BOOT, "sticky_boots", 1, light, argb(220, 16777215));
                        if (PlayerFlags.has(p, 16)) {
                           pose(GLAZE_LEG, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
                           draw(c, ps, GLAZE_LEG, "sticky_glaze", 1, light, argb(150, 16777215));
                        }
                     }

                     if (PowerView.level(id, "bouncy") > 0) {
                        pose(SOLE, 0.0F, 12.0F * (1.0F - bsy), 0.0F, 0.0F, 0.0F, 0.0F, bsx, bsy, bsx);
                        draw(c, ps, SOLE, "bouncy_sole", 0, light, -1);
                     }

                     if (PowerView.level(id, "momentum") > 0) {
                        pose(BAND, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
                        draw(c, ps, BAND, "momentum_band", blink ? 2 : 0, light, blink ? argb(255, 16777215) : -1);
                     }

                     if (PowerView.level(id, "crawl") > 0) {
                        pose(PAD_LEG, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
                        draw(c, ps, PAD_LEG, "crawl_pads", 0, light, -1);
                     }

                     decos(c, ps, id, 3, true, light, age);
                     if (PowerView.level(id, "fleet_foot") > 0) {
                        pose(ANKLE, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
                        draw(c, ps, ANKLE, "fleet_foot", p.isSprinting() ? 2 : 0, light, -1);
                        pose(HEEL, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
                        draw(c, ps, HEEL, "fleet_foot", p.isSprinting() ? 2 : 0, light, -1);
                     }

                     if (PowerView.level(id, "unmovable") > 0) {
                        pose(HEAVY, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 1.0F, PowerView.level(id, "unmovable") > 1 ? 1.15F : 1.0F, 1.0F);
                        draw(c, ps, HEAVY, "unmovable", 0, light, -1);
                     }

                     if (PowerView.level(id, "light_step") > 0) {
                        pose(KNEE, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
                        draw(c, ps, KNEE, "light_step", 0, light, -1);
                     }

                     if (PowerView.level(id, "high_jump") > 0) {
                        pose(HEEL, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 1.0F, grounded ? 1.0F : 1.5F, grounded ? 1.0F : 1.5F);
                        draw(c, ps, HEEL, "high_jump", grounded ? 0 : 2, light, -1);
                     }

                     ps.popPose();
                  }
               }
            }
         }
      }
   }

   public static void firstPerson(PoseStack ps, SubmitNodeCollector c, int light, ModelPart arm, boolean right) {
      if (ClientConfig.showPowerVisuals() && ClientConfig.showOwnPowerVisuals()) {
         Minecraft mc = Minecraft.getInstance();
         Player p = mc.player;
         if (p != null && !p.isInvisible() && !p.isSpectator()) {
            UUID id = p.getUUID();
            if (PowerView.get(id) != null) {
               ps.pushPose();
               arm.translateAndRotate(ps);
               if (PowerView.level(id, "climb") > 0) {
                  boolean climbing = Climb.clinging(p);
                  ModelPart cp = climbing ? (right ? CLIMB_R2 : CLIMB_L2) : (right ? CLIMB_R : CLIMB_L);
                  pose(cp, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
                  draw(c, ps, cp, climbing ? "climb_thick" : "climb", 1, light, argb(climbing ? 215 : 160, 16777215));
               }

               if (PowerView.level(id, "crawl") > 0) {
                  ModelPart pad = right ? PAD_ARM_R : PAD_ARM_L;
                  pose(pad, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
                  draw(c, ps, pad, "crawl_pads", 0, light, -1);
               }

               if (PowerView.level(id, "sticky") > 0 && PlayerFlags.has(p, 16)) {
                  ModelPart g = right ? GLAZE_ARM_R : GLAZE_ARM_L;
                  pose(g, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
                  draw(c, ps, g, "sticky_glaze", 1, light, argb(150, 16777215));
               }

               armExtras(c, ps, id, right, light, mc.player.tickCount);
               ps.popPose();
            }
         }
      }
   }

   private static boolean isNight(Player p) {
      if (p.level().dimension() != Level.OVERWORLD) {
         return false;
      } else {
         long t = Math.floorMod(p.level().getOverworldClockTime(), 24000L);
         return t >= (long)PowerConfig.num("night_heart", "night_start", 13000.0) && t < (long)PowerConfig.num("night_heart", "night_end", 23000.0);
      }
   }

   public static boolean night(Player p) {
      return isNight(p);
   }

   static {
      deco(
         0,
         "second_wind",
         true,
         -3.0F,
         -10.0F,
         -3.0F,
         6.0F,
         0.6F,
         0.6F,
         -3.0F,
         -10.0F,
         2.4F,
         6.0F,
         0.6F,
         0.6F,
         -3.0F,
         -10.0F,
         -3.0F,
         0.6F,
         0.6F,
         6.0F,
         2.4F,
         -10.0F,
         -3.0F,
         0.6F,
         0.6F,
         6.0F
      );
      deco(0, "lucky_charm", false, -1.0F, -9.6F, -1.0F, 2.0F, 1.6F, 2.0F, -0.5F, -10.6F, -0.5F, 1.0F, 1.0F, 1.0F);
      deco(0, "soul_vigor", true, -1.0F, -12.0F, -1.0F, 2.0F, 3.5F, 2.0F);
      deco(0, "diver", false, -4.4F, -5.2F, -4.5F, 8.8F, 1.8F, 0.7F, -4.4F, -5.0F, -4.0F, 0.7F, 1.4F, 8.0F);
      deco(
         0,
         "stampede",
         false,
         -5.0F,
         -9.0F,
         -1.0F,
         1.2F,
         3.5F,
         1.2F,
         3.8F,
         -9.0F,
         -1.0F,
         1.2F,
         3.5F,
         1.2F,
         -5.3F,
         -6.0F,
         -1.0F,
         1.2F,
         1.2F,
         1.2F,
         4.1F,
         -6.0F,
         -1.0F,
         1.2F,
         1.2F,
         1.2F
      );
      deco(0, "lancer", false, -0.6F, -13.0F, -0.6F, 1.2F, 5.0F, 1.2F);
      deco(1, "rubber_bones", false, -3.0F, 2.0F, -2.5F, 6.0F, 0.8F, 0.5F, -0.4F, 1.0F, -2.5F, 0.8F, 6.0F, 0.5F);
      deco(1, "silent_step", false, -4.0F, 0.5F, 2.1F, 8.0F, 12.0F, 0.6F);
      deco(1, "desert_hide", false, -3.5F, 1.0F, 2.2F, 1.0F, 6.0F, 1.0F, -0.5F, 0.0F, 2.2F, 1.0F, 8.0F, 1.0F, 2.5F, 1.0F, 2.2F, 1.0F, 6.0F, 1.0F);
      deco(1, "barnacle_shell", false, -3.5F, 2.0F, 2.0F, 7.0F, 7.0F, 2.5F);
      deco(1, "shockproof", false, -4.5F, 9.5F, -2.5F, 9.0F, 1.5F, 5.0F, -3.0F, 8.0F, -3.0F, 1.5F, 1.5F, 1.5F, 0.0F, 8.0F, -3.0F, 1.5F, 1.5F, 1.5F);
      deco(1, "bomb_hardened", false, 3.5F, 8.5F, -1.5F, 2.5F, 3.5F, 3.0F, 4.2F, 7.5F, -0.4F, 0.6F, 1.0F, 0.6F);
      deco(1, "cosy_fleece", false, -4.8F, -0.8F, -2.8F, 9.6F, 2.0F, 5.6F);
      deco(
         1,
         "thick_hide",
         false,
         -4.4F,
         -0.2F,
         -2.4F,
         2.0F,
         12.4F,
         0.6F,
         2.4F,
         -0.2F,
         -2.4F,
         2.0F,
         12.4F,
         0.6F,
         -4.4F,
         -0.2F,
         1.8F,
         2.0F,
         12.4F,
         0.6F,
         2.4F,
         -0.2F,
         1.8F,
         2.0F,
         12.4F,
         0.6F
      );
      deco(1, "arrow_catcher", false, -1.0F, -1.0F, 2.1F, 3.0F, 10.0F, 2.0F, -0.5F, -3.0F, 2.4F, 0.6F, 2.0F, 0.6F, 0.8F, -2.5F, 2.4F, 0.6F, 1.5F, 0.6F);
      deco(
         1,
         "thorn_hide",
         false,
         -3.0F,
         1.5F,
         -3.0F,
         1.0F,
         1.0F,
         1.0F,
         2.0F,
         1.5F,
         -3.0F,
         1.0F,
         1.0F,
         1.0F,
         -0.5F,
         4.0F,
         -3.0F,
         1.0F,
         1.0F,
         1.0F,
         -2.5F,
         6.5F,
         -3.0F,
         1.0F,
         1.0F,
         1.0F,
         1.5F,
         6.5F,
         -3.0F,
         1.0F,
         1.0F,
         1.0F
      );
      deco(1, "bulwark", false, -4.8F, 0.0F, -2.8F, 9.6F, 7.0F, 5.6F);
      deco(1, "digger_back", false, -0.5F, -1.5F, 2.2F, 1.0F, 13.0F, 0.9F, -3.0F, -1.5F, 2.2F, 6.0F, 1.2F, 0.9F);
      deco(1, "gem_cutter", true, -1.0F, 3.0F, -2.5F, 2.0F, 2.0F, 0.5F, -3.5F, 9.0F, -2.5F, 1.2F, 1.2F, 0.5F, 2.3F, 9.0F, -2.5F, 1.2F, 1.2F, 0.5F);
      deco(1, "light_weight", false, -3.5F, 0.0F, 2.2F, 7.0F, 1.5F, 1.5F, -2.5F, 1.5F, 2.2F, 5.0F, 1.5F, 1.2F);
      deco(2, "far_hands", false, -2.5F, 12.0F, -1.0F, 2.0F, 4.0F, 2.0F);
      deco(2, "giant_grasp", false, -3.7F, 10.0F, -2.7F, 5.4F, 3.5F, 5.4F);
      deco(2, "stone_fist", false, -3.6F, 9.5F, -2.6F, 5.2F, 3.5F, 5.2F);
      deco(2, "whirlwind", false, -4.2F, 4.0F, -0.5F, 1.2F, 4.0F, 1.0F, -4.2F, 4.0F, -2.0F, 1.2F, 1.0F, 4.0F);
      deco(2, "flurry", true, -3.4F, 1.5F, -2.4F, 4.8F, 1.0F, 4.8F);
      deco(2, "bedrock", false, -4.0F, -2.8F, -2.8F, 5.2F, 3.2F, 5.6F);
      deco(3, "springy_legs", false, -2.4F, 6.0F, -2.4F, 4.8F, 0.8F, 4.8F, -2.4F, 8.0F, -2.4F, 4.8F, 0.8F, 4.8F, -2.4F, 10.0F, -2.4F, 4.8F, 0.8F, 4.8F);
      deco(3, "swimmer", false, -2.5F, 11.0F, -5.5F, 5.0F, 0.7F, 3.6F);
      deco(3, "sure_foot", false, -2.6F, 11.2F, -2.6F, 5.2F, 1.0F, 5.2F);
      deco(3, "featherfall", false, -0.5F, 5.0F, 2.1F, 1.0F, 5.0F, 2.5F);
      deco(3, "spirit_step", true, -2.4F, 8.5F, -2.4F, 4.8F, 0.8F, 4.8F);
      deco(3, "nimble", false, -3.2F, 8.5F, -0.5F, 1.0F, 2.5F, 2.5F, 2.2F, 8.5F, -0.5F, 1.0F, 2.5F, 2.5F);
   }

   private record Deco(String id, int slot, boolean glow, ModelPart a, ModelPart b) {
   }
}
