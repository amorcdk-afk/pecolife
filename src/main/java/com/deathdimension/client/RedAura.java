package com.deathdimension.client;

import com.deathdimension.DeathDimension;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.Random;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.scores.PlayerTeam;

public final class RedAura {
   private static final Random RNG = new Random();
   private static final Identifier TEX = DeathDimension.id("textures/entity/red_aura.png");

   private RedAura() {
   }

   public static boolean isRed(Player p) {
      PlayerTeam team = p.getTeam();
      if (team == null) {
         return false;
      } else {
         String n = team.getName();
         return n.equals("dd_lives_1") || n.equals("dd_lives_2");
      }
   }

   public static void register() {
      ClientTickEvents.END_CLIENT_TICK.register(RedAura::tick);
   }

   private static void tick(Minecraft mc) {
      if (mc.level != null && mc.player != null && SeasonsClient.isEnabled("power_visuals") && ClientConfig.showPowerVisuals()) {
         String mode = ClientConfig.powerParticles();
         if (!mode.equals("off")) {
            for (AbstractClientPlayer p : mc.level.players()) {
               if (!p.isInvisible()
                  && !p.isSpectator()
                  && isRed(p)
                  && !(p.distanceToSqr(mc.player) > 2304.0)
                  && (p != mc.player || ClientConfig.showOwnPowerVisuals() || !mc.options.getCameraType().isFirstPerson())) {
                  int per = mode.equals("reduced") ? 1 : 2;
                  double cx = p.getX();
                  double cy = p.getY() + 0.9;
                  double cz = p.getZ();

                  for (int i = 0; i < per; i++) {
                     double a = RNG.nextDouble() * Math.PI * 2.0;
                     double r = 2.2 + RNG.nextDouble() * 1.2;
                     double h = (RNG.nextDouble() - 0.4) * 1.8;
                     double sx = cx + Math.cos(a) * r;
                     double sz = cz + Math.sin(a) * r;
                     double sy = cy + h;
                     mc.level.addParticle(ParticleTypes.SMOKE, sx, sy, sz, (cx - sx) * 0.07, (cy - sy) * 0.07, (cz - sz) * 0.07);
                     mc.level
                        .addParticle(
                           new DustParticleOptions(16715792, 1.3F),
                           cx + (RNG.nextDouble() - 0.5) * 0.6,
                           cy + (RNG.nextDouble() - 0.5) * 1.4,
                           cz + (RNG.nextDouble() - 0.5) * 0.6,
                           Math.cos(a) * 0.05,
                           (RNG.nextDouble() - 0.3) * 0.04,
                           Math.sin(a) * 0.05
                        );
                  }
               }
            }
         }
      }
   }

   public static final class Layer extends RenderLayer<AvatarRenderState, PlayerModel> {
      public Layer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
         super(parent);
      }

      public void submit(PoseStack ps, SubmitNodeCollector c, int light, AvatarRenderState state, float yRot, float xRot) {
         if (SeasonsClient.isEnabled("power_visuals") && ClientConfig.showPowerVisuals() && !state.isInvisible && !state.isSpectator) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level != null && mc.level.getEntity(state.id) instanceof Player p && RedAura.isRed(p)) {
               if (p != mc.player || ClientConfig.showOwnPowerVisuals()) {
                  PlayerModel m = (PlayerModel)this.getParentModel();
                  m.setupAnim(state);
                  float pulse = 0.5F + 0.5F * (float)Math.sin(state.ageInTicks * 0.12F);
                  ModelPart[] parts = new ModelPart[]{m.head, m.body, m.rightArm, m.leftArm, m.rightLeg, m.leftLeg};

                  for (int shell = 0; shell < 2; shell++) {
                     float s = shell == 0 ? 1.06F : 1.16F + 0.04F * pulse;
                     float a = shell == 0 ? 0.35F + 0.2F * pulse : 0.12F + 0.1F * pulse;
                     ps.pushPose();
                     ps.scale(s, s * 0.99F, s);
                     int tint = (int)(a * 255.0F) << 24 | 16777215;

                     for (ModelPart part : parts) {
                        c.submitModelPart(part, ps, RenderTypes.entityTranslucentEmissive(RedAura.TEX), 15728880, OverlayTexture.NO_OVERLAY, null, tint, null);
                     }

                     ps.popPose();
                  }
               }
            }
         }
      }
   }
}
