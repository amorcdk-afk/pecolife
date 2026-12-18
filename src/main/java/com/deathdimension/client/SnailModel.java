package com.deathdimension.client;

import com.deathdimension.WcConfig;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * Geometry from the real Blockbench "Modded Entity" export (snail_defult 2.java),
 * adapted to this Minecraft version's real Model/EntityModel API (no legacy
 * setupAnim/renderToBuffer overrides - the base class renders every part rooted at
 * the ModelPart passed to super() on its own, including the unused "bb_main" accent
 * box). Bone names match the export exactly; animation math below is unchanged from
 * the placeholder version.
 */
public class SnailModel extends EntityModel<SnailRenderState> {
   private static final float ROOT_REST_X = 0.0F;
   private static final float ROOT_REST_Y = 24.0F;
   private static final float ROOT_REST_Z = -3.0F;

   private final ModelPart rootBone;
   private final ModelPart body;
   private final ModelPart shell;
   private final ModelPart head;
   private final ModelPart eyeLeft;
   private final ModelPart eyeRight;
   private final ModelPart gear;
   private final ModelPart propeller;

   public SnailModel(ModelPart treeRoot) {
      super(treeRoot);
      this.rootBone = part(treeRoot, "root");
      this.body = part(this.rootBone, "body");
      this.shell = part(this.body, "shell");
      this.head = part(this.body, "head");
      this.eyeLeft = part(this.head, "eye_left");
      this.eyeRight = part(this.head, "eye_right");
      this.gear = part(this.head, "propeller_hat");
      this.propeller = part(this.gear, "propeller");
   }

   private static ModelPart part(ModelPart parent, String name) {
      if (parent == null) {
         return null;
      }
      try {
         return parent.getChild(name);
      } catch (Exception e) {
         return null;
      }
   }

   public static LayerDefinition createBodyLayer() {
      MeshDefinition mesh = new MeshDefinition();
      PartDefinition top = mesh.getRoot();

      PartDefinition root = top.addOrReplaceChild(
         "root", CubeListBuilder.create(), PartPose.offset(ROOT_REST_X, ROOT_REST_Y, ROOT_REST_Z)
      );

      PartDefinition body = root.addOrReplaceChild(
         "body",
         CubeListBuilder.create()
            .texOffs(26, 16)
            .addBox(-2.0F, -2.0F, -3.0F, 4.0F, 2.0F, 2.0F, CubeDeformation.NONE)
            .texOffs(0, 16)
            .addBox(-2.0F, -1.0F, -1.0F, 4.0F, 1.0F, 9.0F, CubeDeformation.NONE),
         PartPose.offset(0.0F, 0.0F, 0.0F)
      );

      body.addOrReplaceChild(
         "shell",
         CubeListBuilder.create().texOffs(0, 0).addBox(-4.0F, -9.0F, -1.0F, 8.0F, 8.0F, 8.0F, CubeDeformation.NONE),
         PartPose.offset(0.0F, 0.0F, 0.0F)
      );

      PartDefinition head = body.addOrReplaceChild(
         "head",
         CubeListBuilder.create().texOffs(16, 26).addBox(-2.0F, -4.0F, -5.0F, 4.0F, 5.0F, 2.0F, CubeDeformation.NONE),
         PartPose.offset(0.0F, -1.0F, 0.0F)
      );

      head.addOrReplaceChild(
         "eye_left",
         CubeListBuilder.create().texOffs(0, 31).addBox(-1.0F, -4.0F, -1.0F, 1.0F, 3.0F, 1.0F, CubeDeformation.NONE),
         PartPose.offset(-1.0F, -3.0F, -4.0F)
      );

      head.addOrReplaceChild(
         "eye_right",
         CubeListBuilder.create().texOffs(4, 31).addBox(1.0F, -7.0F, -5.0F, 1.0F, 3.0F, 1.0F, CubeDeformation.NONE),
         PartPose.offset(0.0F, 0.0F, 0.0F)
      );

      PartDefinition hat = head.addOrReplaceChild(
         "propeller_hat",
         CubeListBuilder.create().texOffs(0, 26).addBox(-2.0F, -9.0F, 2.0F, 4.0F, 1.0F, 4.0F, CubeDeformation.NONE),
         PartPose.offset(0.0F, 0.0F, -1.0F)
      );

      // The exported pivot sat at the hat's origin while the blade cross actually sits at z=4,
      // so spinning it around Y swung the whole assembly in a wide circle instead of in place.
      // Pivot moved to the blades' real center (z=4) and every box shifted by -4z to compensate,
      // so the rendered geometry is unchanged but now rotates around its own hub.
      hat.addOrReplaceChild(
         "propeller",
         CubeListBuilder.create()
            .texOffs(8, 31)
            .addBox(-0.5F, -11.0F, -0.5F, 1.0F, 2.0F, 1.0F, CubeDeformation.NONE)
            .texOffs(26, 22)
            .addBox(-1.0F, -11.0F, -1.0F, 2.0F, 0.0F, 2.0F, CubeDeformation.NONE)
            .texOffs(26, 24)
            .addBox(-1.0F, -11.0F, -3.0F, 2.0F, 0.0F, 2.0F, CubeDeformation.NONE)
            .texOffs(28, 26)
            .addBox(-1.0F, -11.0F, 1.0F, 2.0F, 0.0F, 2.0F, CubeDeformation.NONE)
            .texOffs(28, 28)
            .addBox(-3.0F, -11.0F, -1.0F, 2.0F, 0.0F, 2.0F, CubeDeformation.NONE)
            .texOffs(28, 30)
            .addBox(1.0F, -11.0F, -1.0F, 2.0F, 0.0F, 2.0F, CubeDeformation.NONE),
         PartPose.offset(0.0F, 0.0F, 4.0F)
      );

      top.addOrReplaceChild(
         "bb_main",
         CubeListBuilder.create().texOffs(26, 20).addBox(-2.0F, -2.0F, 4.0F, 4.0F, 1.0F, 1.0F, CubeDeformation.NONE),
         PartPose.offset(0.0F, ROOT_REST_Y, 0.0F)
      );

      return LayerDefinition.create(mesh, 64, 64);
   }

   @Override
   public void setupAnim(SnailRenderState state) {
      float age = state.ageInTicks;
      String vs = state.visualState;
      boolean near = state.distanceToOwner < 16.0F;

      if (this.gear != null) {
         scale(this.gear, 0.0F);
      }
      if (this.propeller != null) {
         this.propeller.setRotation(0.0F, 0.0F, 0.0F);
      }
      if (this.body != null) {
         scale(this.body, 1.0F);
         this.body.setRotation(0.0F, 0.0F, 0.0F);
      }
      if (this.shell != null) {
         this.shell.setRotation(0.0F, 0.0F, 0.0F);
      }

      double breathePeriod = num("anim_idle_breathe_period_ticks", 60.0);
      double breatheScale = num("anim_idle_breathe_scale", 0.03);
      float breathe = 1.0F + (float) (breatheScale * Math.sin(age / breathePeriod * Math.PI * 2.0));
      if (this.body != null) {
         scale(this.body, breathe);
      }

      double eyePeriod = num("anim_eye_wobble_period_ticks", 34.0);
      double eyeRad = num("anim_eye_wobble_radians", 0.15) * (near ? num("anim_eye_wobble_near_multiplier", 1.8) : 1.0);
      float eyeWobble = (float) (eyeRad * Math.sin(age / eyePeriod * Math.PI * 2.0));
      if (this.eyeLeft != null) {
         this.eyeLeft.setRotation(0.0F, 0.0F, eyeWobble);
      }
      if (this.eyeRight != null) {
         this.eyeRight.setRotation(0.0F, 0.0F, -eyeWobble + 0.3F * (float) Math.sin(age / eyePeriod * Math.PI * 2.0 + 0.6));
      }

      float rootY = ROOT_REST_Y;
      float rootScale = 1.0F;
      boolean wantGear = false;
      double gearSpeed = num("anim_propeller_spin_speed_flying", 25.0);

      switch (vs) {
         case "walking" -> {
            double squish = num("anim_walk_squish_scale", 0.05);
            float s = 1.0F + (float) (squish * Math.sin(age * 0.6));
            if (this.body != null) {
               scale(this.body, breathe * s);
            }
            if (this.shell != null) {
               this.shell.setRotation(0.0F, 0.0F, (float) (Math.sin(age * 0.6) * 0.05));
            }
         }
         case "climbing" -> {
            double climbPeriod = num("anim_climb_wobble_period_ticks", 14.0);
            if (this.body != null) {
               this.body.setRotation((float) (Math.sin(age / climbPeriod * Math.PI * 2.0) * 0.08), 0.0F, 0.0F);
            }
         }
         case "underwater" -> {
            double swimPeriod = num("anim_swim_sway_period_ticks", 70.0);
            if (this.body != null) {
               this.body.setRotation(0.0F, (float) (Math.sin(age / swimPeriod * Math.PI * 2.0) * 0.12), 0.0F);
            }
         }
         case "floating" -> {
            double bobPeriod = num("anim_float_bob_period_ticks", 40.0);
            double bobPx = num("anim_float_bob_pixels", 1.5);
            rootY += (float) (bobPx * Math.sin(age / bobPeriod * Math.PI * 2.0));
            wantGear = true;
         }
         case "falling" -> {
            gearSpeed = num("anim_propeller_spin_speed_fast", 55.0);
            wantGear = true;
         }
         case "teleporting" -> {
            float fadeTicks = (float) Math.max(1.0, num("anim_teleport_fade_ticks", 10.0));
            float t = Math.min(1.0F, state.ticksInState / fadeTicks);
            rootScale = t < 0.5F ? 1.0F - t * 2.0F : (t - 0.5F) * 2.0F;
            wantGear = true;
         }
         case "despawning" -> {
            float sinkTicks = (float) Math.max(1.0, num("anim_despawn_sink_ticks", 20.0));
            float t = Math.min(1.0F, state.ticksInState / sinkTicks);
            rootY += t * 8.0F;
            rootScale = 1.0F - t;
         }
         default -> {
         }
      }

      if (this.rootBone != null) {
         this.rootBone.setPos(ROOT_REST_X, rootY, ROOT_REST_Z);
         scale(this.rootBone, rootScale);
      }

      if (state.customModel != null && this.rootBone != null) {
         // the owner's own shape is drawn by SnailCustomModel.Layer instead
         scale(this.rootBone, 0.0F);
      }

      if (this.gear != null) {
         float gearScale = wantGear ? gearPop(state) : 0.0F;
         scale(this.gear, gearScale);
      }

      if (this.propeller != null && wantGear) {
         this.propeller.setRotation(0.0F, (float) Math.toRadians(age * gearSpeed), 0.0F);
      }
   }

   private float gearPop(SnailRenderState state) {
      int inTicks = (int) Math.max(1.0, num("anim_gear_pop_in_ticks", 5.0));
      double overshoot = num("anim_gear_pop_overshoot", 1.15);
      float t = Math.min(1.0F, state.ticksInState / (float) inTicks);
      if (t >= 1.0F) {
         return 1.0F;
      }
      return (float) (t * overshoot);
   }

   private static double num(String key, double def) {
      return WcConfig.num("snails", key, def);
   }

   private static void scale(ModelPart part, float s) {
      part.xScale = s;
      part.yScale = s;
      part.zScale = s;
   }
}
