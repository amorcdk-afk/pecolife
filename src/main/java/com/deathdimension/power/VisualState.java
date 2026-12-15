package com.deathdimension.power;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.server.level.ServerPlayer;

public final class VisualState {
   private static final Map<UUID, Map<String, Integer>> VALUES = new ConcurrentHashMap<>();

   private VisualState() {
   }

   public static void set(ServerPlayer p, String key, int value) {
      Map<String, Integer> m = VALUES.computeIfAbsent(p.getUUID(), u -> new ConcurrentHashMap<>());
      if (value == 0) {
         m.remove(key);
      } else {
         m.put(key, value);
      }
   }

   public static void bump(ServerPlayer p, String key) {
      VALUES.computeIfAbsent(p.getUUID(), u -> new ConcurrentHashMap<>()).merge(key, 1, (a, b) -> (a + b) % 1000 + 1);
   }

   public static Map<String, Integer> get(UUID id) {
      Map<String, Integer> m = VALUES.get(id);
      return (Map<String, Integer>)(m == null ? Map.of() : new HashMap<>(m));
   }

   public static void clear(UUID id) {
      VALUES.remove(id);
   }
}
