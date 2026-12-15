package com.deathdimension.client;

import com.deathdimension.DeathDimension;
import com.deathdimension.Net;
import com.deathdimension.Session;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;

public final class SessionHud {
   private static long endMillis = -1L;

   private SessionHud() {
   }

   public static void register() {
      ClientPlayNetworking.registerGlobalReceiver(
         Net.SessionTime.TYPE, (payload, ctx) -> endMillis = payload.seconds() < 0 ? -1L : System.currentTimeMillis() + payload.seconds() * 1000L
      );
      HudElementRegistry.addLast(DeathDimension.id("session_timer"), (g, tracker) -> {
         if (endMillis >= 0L) {
            Minecraft mc = Minecraft.getInstance();
            int left = (int)Math.max(0L, (endMillis - System.currentTimeMillis() + 999L) / 1000L);
            String text = "Session " + Session.format(left);
            int color = left <= 300 ? -43691 : -1;
            g.text(mc.font, text, 4, g.guiHeight() - 12, color);
         }
      });
   }
}
