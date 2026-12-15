package com.deathdimension.client;

import com.deathdimension.DeathDimension;
import com.deathdimension.Net;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

public final class LoreHud {
   private static Component text;
   private static long endMillis = 0L;

   private LoreHud() {
   }

   public static boolean active() {
      return text != null && System.currentTimeMillis() < endMillis;
   }

   public static void register() {
      ClientPlayNetworking.registerGlobalReceiver(Net.LoreMessage.TYPE, (payload, ctx) -> {
         text = payload.text();
         VoicePlayer.hear(text);
         endMillis = System.currentTimeMillis() + payload.ticks() * 50L;
      });
      HudElementRegistry.addLast(DeathDimension.id("lore"), (g, tracker) -> {
         if (active()) {
            Minecraft mc = Minecraft.getInstance();
            int w = mc.font.width(text);
            if (w > 0) {
               float scale = Math.min(2.5F, g.guiWidth() * 0.9F / w);
               g.pose().pushMatrix();
               g.pose().translate(g.guiWidth() / 2.0F, g.guiHeight() * 0.3F);
               g.pose().scale(scale, scale);
               g.centeredText(mc.font, text, 0, 0, -1);
               g.pose().popMatrix();
            }
         }
      });
   }
}
