package com.deathdimension.power;

import com.deathdimension.Lore;
import com.deathdimension.Watchers;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

public final class Corruption {
   public static final String KEY = "corruption";
   private static final Map<UUID, Integer> LAST = new HashMap<>();

   private Corruption() {
   }

   public static int stageOf(int stacks) {
      if (stacks <= 0) {
         return 0;
      } else if (stacks <= 2) {
         return 1;
      } else if (stacks <= 4) {
         return 2;
      } else if (stacks <= 6) {
         return 3;
      } else {
         return stacks <= 8 ? 4 : 5;
      }
   }

   public static boolean pecoAlwaysWatcher() {
      return PowerConfig.of("corruption").has("peco_always_watcher") ? PowerConfig.of("corruption").get("peco_always_watcher").getAsBoolean() : true;
   }

   public static int stage(ServerPlayer p, int stacks) {
      return Watchers.isOwner(p) ? 0 : stageOf(stacks);
   }

   public static void changed(ServerPlayer p, int stage) {
      Integer old = LAST.put(p.getUUID(), stage);
      if (old != null && old != stage) {
         if (stage > old) {
            Lore.send(p, Component.literal("You are becoming one of us.").withStyle(new ChatFormatting[]{ChatFormatting.LIGHT_PURPLE, ChatFormatting.ITALIC}));
         } else {
            Lore.send(p, Component.literal("We take back what we gave.").withStyle(new ChatFormatting[]{ChatFormatting.LIGHT_PURPLE, ChatFormatting.ITALIC}));
         }
      }
   }

   public static void forget(UUID id) {
      LAST.remove(id);
   }
}
