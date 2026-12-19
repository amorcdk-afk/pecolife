package com.deathdimension.client;

import com.deathdimension.DeathDimension;
import com.deathdimension.Net;
import com.deathdimension.Tapo;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.EndTick;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.Join;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.fabricmc.fabric.api.resource.v1.pack.PackActivationType;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.KeyMapping.Category;

public class DeathDimensionClient implements ClientModInitializer {
   private static Category CATEGORY;
   public static KeyMapping OPEN_KEY;
   public static KeyMapping SKIN_KEY;
   public static KeyMapping VISUALS_KEY;
   public static KeyMapping POWER_KEY;
   public static KeyMapping CRAWL_KEY;
   public static KeyMapping CLIMB_KEY;
   public static KeyMapping STICKY_KEY;
   public static KeyMapping TETHER_KEY;
   public static KeyMapping ADMIN_KEY;
   public static KeyMapping AIR_LAUNCH_KEY;
   public static KeyMapping AIR_DASH_KEY;
   public static KeyMapping SHIELD_BASH_KEY;

   public void onInitializeClient() {
      ResourceLoader.registerBuiltinPack(
         DeathDimension.id("minimal_armor"),
         FabricLoader.getInstance().getModContainer("pecolife").orElseThrow(),
         PackActivationType.ALWAYS_ENABLED
      );
      CATEGORY = Category.register(DeathDimension.id("main"));
      SeasonsClient.register();
      SessionHud.register();
      SkinManager.register();
      LoreHud.register();
      VoicePlayer.register();
      POWER_KEY = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.pecolife.use_power", 82, CATEGORY));
      CRAWL_KEY = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.pecolife.crawl", 67, CATEGORY));
      CLIMB_KEY = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.pecolife.climb", 86, CATEGORY));
      STICKY_KEY = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.pecolife.sticky", 66, CATEGORY));
      AIR_LAUNCH_KEY = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.pecolife.air_launch", 71, CATEGORY));
      AIR_DASH_KEY = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.pecolife.air_dash", 88, CATEGORY));
      SHIELD_BASH_KEY = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.pecolife.shield_bash", 90, CATEGORY));
      PowerClient.register(POWER_KEY, CRAWL_KEY, CLIMB_KEY, STICKY_KEY, AIR_LAUNCH_KEY, AIR_DASH_KEY, SHIELD_BASH_KEY);
      WildcardClient.register();
      ClientConfig.load();
      CartoonClient.register();
      PowerFx.register();
      CorruptionClient.register();
      GalleryLock.register();
      RedAura.register();
      SnailClient.register();
      CrownView.register();
      TETHER_KEY = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.pecolife.tether", 89, CATEGORY));
      SKIN_KEY = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.pecolife.skins", 74, CATEGORY));
      ClientPlayConnectionEvents.JOIN.register((Join)(handler, sender, client) -> SkinManager.resend());
      ClientPlayNetworking.registerGlobalReceiver(Net.LivesSync.TYPE, (payload, ctx) -> {
         Tapo.update(payload.lives());
         SkinManager.onLives(payload.lives());
      });
      VISUALS_KEY = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.pecolife.visuals", 72, CATEGORY));
      OPEN_KEY = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.pecolife.powerups", 75, CATEGORY));
      ADMIN_KEY = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.pecolife.admin", InputConstants.UNKNOWN.getValue(), CATEGORY));
      ClientTickEvents.END_CLIENT_TICK.register((EndTick)client -> {
         while (SKIN_KEY.consumeClick()) {
            if (client.player != null && client.gui.screen() == null && SeasonsClient.isEnabled("snail_skin_uploads")) {
               client.setScreenAndShow(new SkinScreen());
            }
         }

         while (VISUALS_KEY.consumeClick()) {
            if (client.player != null && client.gui.screen() == null) {
               client.setScreenAndShow(new VisualsScreen());
            }
         }

         while (TETHER_KEY.consumeClick()) {
            if (client.player != null && client.gui.screen() == null && PowerClient.owns("soul_tether")) {
               ClientPlayNetworking.send(new Net.TetherOpen());
            }
         }

         while (OPEN_KEY.consumeClick()) {
            if (client.player != null && client.gui.screen() == null) {
               ClientPlayNetworking.send(new Net.OpenMenu());
            }
         }

         while (ADMIN_KEY.consumeClick()) {
            if (client.player != null && client.gui.screen() == null) {
               ClientPlayNetworking.send(new Net.AdminOpen());
            }
         }
      });
      ClientPlayNetworking.registerGlobalReceiver(Net.TetherList.TYPE, (payload, ctx) -> ctx.client().setScreenAndShow(new TetherScreen(payload.list())));
      ClientPlayNetworking.registerGlobalReceiver(Net.PerkList.TYPE, (payload, ctx) -> ctx.client().setScreenAndShow(new PerkScreen(payload)));
      ClientPlayNetworking.registerGlobalReceiver(
         Net.TaskRewardOptions.TYPE, (payload, ctx) -> ctx.client().setScreenAndShow(new TaskRewardScreen(payload.options()))
      );
      ClientPlayNetworking.registerGlobalReceiver(Net.AdminSnapshot.TYPE, (payload, ctx) -> AdminScreen.receiveSnapshot(payload));
      ClientPlayNetworking.registerGlobalReceiver(Net.AdminPresetBody.TYPE, (payload, ctx) -> AdminScreen.receivePresetBody(payload));
      ClientPlayNetworking.registerGlobalReceiver(Net.AdminPlayerState.TYPE, (payload, ctx) -> AdminScreen.receivePlayerState(payload));
      ClientPlayNetworking.registerGlobalReceiver(Net.AdminResult.TYPE, (payload, ctx) -> AdminScreen.receiveResult(payload));
   }
}
