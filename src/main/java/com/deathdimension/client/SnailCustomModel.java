package com.deathdimension.client;

import com.deathdimension.DeathDimension;
import com.deathdimension.Net;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

/**
 * A player's own snail shape, sent by the server from a Blockbench "Bedrock Entity" (.geo.json) file.
 * Only the cubes are used (origin, size, uv, inflate); bone pivots, rotations and animations are ignored.
 */
public final class SnailCustomModel {
   private static final Map<UUID, ModelPart> MODELS = new HashMap<>();
   private static final Map<UUID, String> HASHES = new HashMap<>();
   private static final int MAX_CUBES = 256;
   private static final Identifier FALLBACK_TEXTURE = DeathDimension.id("textures/entity/snail/default.png");

   private SnailCustomModel() {
   }

   public static void register() {
      ClientPlayNetworking.registerGlobalReceiver(Net.SnailModelData.TYPE, (payload, ctx) -> onData(payload));
      ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
         MODELS.clear();
         HASHES.clear();
      });
   }

   public static ModelPart get(UUID owner) {
      return owner == null ? null : MODELS.get(owner);
   }

   private static void onData(Net.SnailModelData payload) {
      if (payload.hash().isEmpty() || payload.json().isEmpty()) {
         MODELS.remove(payload.player());
         HASHES.remove(payload.player());
         return;
      }
      if (payload.hash().equals(HASHES.get(payload.player()))) {
         return;
      }
      try {
         MODELS.put(payload.player(), parse(payload.json()));
         HASHES.put(payload.player(), payload.hash());
      } catch (Exception e) {
         DeathDimension.LOGGER.warn("Could not read a custom snail model: {}", e.toString());
         MODELS.remove(payload.player());
         HASHES.remove(payload.player());
      }
   }

   private static JsonObject geometry(JsonObject root) {
      if (root.has("minecraft:geometry") && root.get("minecraft:geometry").isJsonArray()) {
         return root.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
      }
      for (Map.Entry<String, JsonElement> e : root.entrySet()) {
         if (e.getKey().startsWith("geometry.") && e.getValue().isJsonObject()) {
            return e.getValue().getAsJsonObject();
         }
      }
      throw new IllegalArgumentException("not a Bedrock entity model (.geo.json)");
   }

   private static float f(JsonArray a, int i) {
      return a.get(i).getAsFloat();
   }

   static ModelPart parse(String json) {
      JsonObject geo = geometry(JsonParser.parseString(json).getAsJsonObject());
      int texW = 64;
      int texH = 64;
      if (geo.has("description")) {
         JsonObject d = geo.getAsJsonObject("description");
         texW = d.has("texture_width") ? d.get("texture_width").getAsInt() : texW;
         texH = d.has("texture_height") ? d.get("texture_height").getAsInt() : texH;
      } else {
         texW = geo.has("texturewidth") ? geo.get("texturewidth").getAsInt() : texW;
         texH = geo.has("textureheight") ? geo.get("textureheight").getAsInt() : texH;
      }

      MeshDefinition mesh = new MeshDefinition();
      int count = 0;
      for (JsonElement boneEl : geo.getAsJsonArray("bones")) {
         JsonObject bone = boneEl.getAsJsonObject();
         if (!bone.has("cubes")) {
            continue;
         }
         for (JsonElement cubeEl : bone.getAsJsonArray("cubes")) {
            if (count >= MAX_CUBES) {
               break;
            }
            JsonObject cube = cubeEl.getAsJsonObject();
            JsonArray o = cube.getAsJsonArray("origin");
            JsonArray s = cube.getAsJsonArray("size");
            float u = 0.0F;
            float v = 0.0F;
            if (cube.has("uv")) {
               JsonElement uv = cube.get("uv");
               if (uv.isJsonArray()) {
                  u = f(uv.getAsJsonArray(), 0);
                  v = f(uv.getAsJsonArray(), 1);
               } else if (uv.isJsonObject()) {
                  // per-face UVs: approximate with the first face found
                  for (Map.Entry<String, JsonElement> face : uv.getAsJsonObject().entrySet()) {
                     JsonElement fuv = face.getValue().isJsonObject() ? face.getValue().getAsJsonObject().get("uv") : null;
                     if (fuv != null && fuv.isJsonArray()) {
                        u = f(fuv.getAsJsonArray(), 0);
                        v = f(fuv.getAsJsonArray(), 1);
                        break;
                     }
                  }
               }
            }
            float inflate = cube.has("inflate") ? cube.get("inflate").getAsFloat() : 0.0F;
            // Bedrock is y-up with x mirrored; the model root sits at y=24 (the ground) and y points down.
            float x = -(f(o, 0) + f(s, 0));
            float y = 24.0F - (f(o, 1) + f(s, 1));
            float z = f(o, 2);
            CubeListBuilder b = CubeListBuilder.create().texOffs((int) u, (int) v);
            if (cube.has("mirror") && cube.get("mirror").getAsBoolean()) {
               b.mirror();
            }
            b.addBox(x, y, z, f(s, 0), f(s, 1), f(s, 2), new CubeDeformation(inflate));
            mesh.getRoot().addOrReplaceChild("c" + count, b, PartPose.ZERO);
            count++;
         }
      }
      if (count == 0) {
         throw new IllegalArgumentException("model has no cubes");
      }
      return mesh.getRoot().bake(texW, texH);
   }

   /** Draws the owner's custom shape in place of the built-in snail (which SnailModel hides). */
   public static final class Layer extends RenderLayer<SnailRenderState, SnailModel> {
      public Layer(RenderLayerParent<SnailRenderState, SnailModel> parent) {
         super(parent);
      }

      @Override
      public void submit(PoseStack ps, SubmitNodeCollector c, int light, SnailRenderState state, float yRot, float xRot) {
         if (state.customModel != null) {
            Identifier tex = state.skinTexture != null ? state.skinTexture : FALLBACK_TEXTURE;
            c.submitModelPart(state.customModel, ps, RenderTypes.entityCutout(tex), light, OverlayTexture.NO_OVERLAY, null, -1, null);
         }
      }
   }
}
