package com.deathdimension.client;

import com.deathdimension.DeathDimension;
import com.deathdimension.Net;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;

/**
 * Winner crowns: a permanent cosmetic floating above a past season winner's head.
 * Type 1 = trapped / denied (cracked dark crying obsidian wrapped in glass chains),
 * type 2 = freed (whole golden sandstone with a soft white glow).
 */
public final class CrownView {
   private static final Map<UUID, Integer> CROWNS = new HashMap<>();
   private static final Random RNG = new Random();

   private static final Identifier TEX_FREED = DeathDimension.id("textures/entity/crown/freed.png");
   private static final Identifier TEX_GLOW = DeathDimension.id("textures/entity/crown/freed_glow.png");
   private static final Identifier TEX_TRAPPED = DeathDimension.id("textures/entity/crown/trapped.png");
   private static final Identifier TEX_CHAIN = DeathDimension.id("textures/entity/crown/chain.png");

   private static final ModelPart WHOLE = mk(0.0F,
      -4, -2, -4, 8, 2, 1, -4, -2, 3, 8, 2, 1, -4, -2, -3, 1, 2, 6, 3, -2, -3, 1, 2, 6,
      -4, -5, -4, 1, 3, 1, 3, -5, -4, 1, 3, 1, -4, -5, 3, 1, 3, 1, 3, -5, 3, 1, 3, 1,
      -1, -6, -4, 2, 4, 1, -1, -6, 3, 2, 4, 1);
   private static final ModelPart WHOLE_GLOW = mk(0.5F,
      -4, -2, -4, 8, 2, 1, -4, -2, 3, 8, 2, 1, -4, -2, -3, 1, 2, 6, 3, -2, -3, 1, 2, 6,
      -4, -5, -4, 1, 3, 1, 3, -5, -4, 1, 3, 1, -4, -5, 3, 1, 3, 1, 3, -5, 3, 1, 3, 1,
      -1, -6, -4, 2, 4, 1, -1, -6, 3, 2, 4, 1);
   // cracked: gaps in the ring, broken spikes
   private static final ModelPart CRACKED = mk(0.0F,
      -4, -2, -4, 5, 2, 1, -1, -2, 3, 5, 2, 1, -4, -2, -3, 1, 2, 6, 3, -2, -3, 1, 2, 3,
      -4, -5, -4, 1, 3, 1, 3, -5, 3, 1, 3, 1, -1, -3, 3, 2, 1, 1, 3, -4, -3, 1, 2, 1);
   private static final ModelPart CHAINS = mk(0.0F,
      -3, 0, -4, 1, 5, 1, 2, 0, 3, 1, 4, 1, -4, 0, 1, 1, 6, 1, 3, 0, -1, 1, 3, 1,
      -4, -1, -4, 8, 1, 1, -4, -1, 3, 8, 1, 1);

   private CrownView() {
   }

   private static ModelPart mk(float grow, float... boxes) {
      MeshDefinition mesh = new MeshDefinition();
      CubeListBuilder b = CubeListBuilder.create().texOffs(0, 0);
      for (int i = 0; i + 5 < boxes.length; i += 6) {
         b.addBox(boxes[i], boxes[i + 1], boxes[i + 2], boxes[i + 3], boxes[i + 4], boxes[i + 5], new CubeDeformation(grow));
      }
      mesh.getRoot().addOrReplaceChild("c", b, PartPose.ZERO);
      return mesh.getRoot().bake(64, 64);
   }

   public static int type(UUID id) {
      return id == null ? 0 : CROWNS.getOrDefault(id, 0);
   }

   public static void register() {
      ClientPlayNetworking.registerGlobalReceiver(Net.CrownSync.TYPE, (payload, ctx) -> {
         CROWNS.clear();
         CROWNS.putAll(payload.crowns());
      });
      ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> CROWNS.clear());
      // slow purple drips from the trapped crowns
      ClientTickEvents.END_CLIENT_TICK.register(client -> {
         if (client.level == null || CROWNS.isEmpty() || client.level.getGameTime() % 12 != 0) {
            return;
         }
         for (Player p : client.level.players()) {
            if (type(p.getUUID()) == 1 && !p.isInvisible() && RNG.nextInt(3) == 0) {
               client.level.addParticle(
                  ParticleTypes.DRIPPING_OBSIDIAN_TEAR,
                  p.getX() + (RNG.nextDouble() - 0.5) * 0.5,
                  p.getY() + p.getBbHeight() + 0.45,
                  p.getZ() + (RNG.nextDouble() - 0.5) * 0.5,
                  0.0, 0.0, 0.0
               );
            }
         }
      });
   }

   private static void draw(SubmitNodeCollector c, PoseStack ps, ModelPart part, RenderType rt, int light, int tint) {
      c.submitModelPart(part, ps, rt, light, OverlayTexture.NO_OVERLAY, null, tint, null);
   }

   /**
    * Draws the crown. {@code y} is the model-space height of the crown's base (negative is up), {@code scale} its size.
    */
   public static void render(SubmitNodeCollector c, PoseStack ps, int type, float age, int light, float y, float scale, boolean floating) {
      if (type == 0) {
         return;
      }
      float bob = floating ? (float)Math.sin(age * 0.1F) * 0.8F * scale : 0.0F;
      float spin = floating ? age * 0.04F : 0.0F;
      // Parts are shared and drawn later, so their own pose must never change: all transforms go on the PoseStack.
      ps.pushPose();
      ps.translate(0.0F, (y + bob) / 16.0F, 0.0F);
      if (spin != 0.0F) {
         ps.mulPose(Axis.YP.rotation(spin));
      }
      ps.scale(scale, scale, scale);
      if (type == 2) {
         draw(c, ps, WHOLE, RenderTypes.entityCutout(TEX_FREED), light, -1);
         float pulse = 0.55F + 0.25F * (float)Math.sin(age * 0.12F);
         draw(c, ps, WHOLE_GLOW, RenderTypes.entityTranslucentEmissive(TEX_GLOW), 15728880, ((int)(pulse * 255.0F) << 24) | 0xFFFFFF);
      } else {
         draw(c, ps, CRACKED, RenderTypes.entityCutout(TEX_TRAPPED), light, -1);
         draw(c, ps, CHAINS, RenderTypes.entityTranslucent(TEX_CHAIN), light, -1);
      }
      ps.popPose();
   }
}
