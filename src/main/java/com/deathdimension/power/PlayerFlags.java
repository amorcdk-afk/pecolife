package com.deathdimension.power;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.world.entity.Entity;

public final class PlayerFlags {
   public static final int CRAWL = 1;
   public static final int CLIMB = 2;
   public static final int WOOL = 4;
   public static final int GLIDE = 8;
   public static final int STUCK = 16;
   public static final int COYOTE = 32;
   public static final int ASH = 64;
   public static final Map<UUID, Integer> SERVER = new ConcurrentHashMap<>();
   public static final Map<UUID, Integer> CLIENT = new ConcurrentHashMap<>();

   private PlayerFlags() {
   }

   public static int get(Entity e) {
      Map<UUID, Integer> m = e.level().isClientSide() ? CLIENT : SERVER;
      return m.getOrDefault(e.getUUID(), 0);
   }

   public static boolean has(Entity e, int flag) {
      return (get(e) & flag) != 0;
   }
}
