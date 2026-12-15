package com.deathdimension;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

public final class Lore {
   private Lore() {
   }

   public static int ticksFor(Component text) {
      return Math.max(120, Math.min(300, 80 + 3 * text.getString().length()));
   }

   public static void send(ServerPlayer p, Component text) {
      if (ServerPlayNetworking.canSend(p, Net.LoreMessage.TYPE)) {
         ServerPlayNetworking.send(p, new Net.LoreMessage(text, ticksFor(text)));
      } else {
         p.sendOverlayMessage(text);
      }
   }
}
