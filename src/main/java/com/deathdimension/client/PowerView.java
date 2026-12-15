package com.deathdimension.client;

import com.deathdimension.Net;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.function.BiConsumer;
import net.minecraft.client.Minecraft;

public final class PowerView {
   private static final Map<UUID, Net.PowerSync> SEEN = new HashMap<>();
   private static final Map<String, Long> CHANGED = new HashMap<>();
   private static final Map<UUID, Integer> PREV = new HashMap<>();
   static final List<BiConsumer<Net.PowerSync, Net.PowerSync>> LISTENERS = new ArrayList<>();

   private PowerView() {
   }

   private static long now() {
      Minecraft mc = Minecraft.getInstance();
      return mc.level == null ? 0L : mc.level.getGameTime();
   }

   static void receive(Net.PowerSync sync) {
      UUID id = sync.player();
      Net.PowerSync old = SEEN.get(id);
      boolean empty = sync.ids().isEmpty() && sync.state().isEmpty();
      if (empty) {
         SEEN.remove(id);
      } else {
         SEEN.put(id, sync);
      }

      long t = now();
      int newStage = sync.state().getOrDefault("corruption", 0);
      int oldStage = old == null ? newStage : old.state().getOrDefault("corruption", 0);
      if (newStage != oldStage) {
         PREV.put(id, newStage > oldStage ? oldStage : newStage);
      } else if (old == null) {
         PREV.put(id, newStage);
      }

      Map<String, Integer> o = old == null ? Map.of() : old.state();

      for (Entry<String, Integer> e : sync.state().entrySet()) {
         if (!e.getValue().equals(o.get(e.getKey()))) {
            CHANGED.put(id + "|" + e.getKey(), t);
         }
      }

      for (String k : o.keySet()) {
         if (!sync.state().containsKey(k)) {
            CHANGED.put(id + "|" + k, t);
         }
      }

      List<String> oldIds = old == null ? List.of() : old.ids();

      for (String pid : sync.ids()) {
         if (!oldIds.contains(pid)) {
            CHANGED.put(id + "|power:" + pid, t);
         }
      }

      for (String pidx : oldIds) {
         if (!sync.ids().contains(pidx)) {
            CHANGED.put(id + "|power:" + pidx, t);
         }
      }

      if (old == null) {
         CHANGED.put(id + "|corruption", t - 1000L);
      }

      for (BiConsumer<Net.PowerSync, Net.PowerSync> l : LISTENERS) {
         l.accept(old, sync);
      }
   }

   static void mark(UUID id, String key) {
      CHANGED.put(id + "|" + key, now());
   }

   static void clear() {
      SEEN.clear();
      CHANGED.clear();
      PREV.clear();
   }

   public static int stage(UUID id) {
      return state(id, "corruption");
   }

   public static int prevStage(UUID id) {
      return PREV.getOrDefault(id, stage(id));
   }

   public static Net.PowerSync get(UUID id) {
      return SEEN.get(id);
   }

   public static Iterable<UUID> players() {
      return SEEN.keySet();
   }

   public static int level(UUID id, String power) {
      Net.PowerSync s = SEEN.get(id);
      if (s == null) {
         return 0;
      } else {
         int i = s.ids().indexOf(power);
         return i < 0 ? 0 : s.levels().get(i);
      }
   }

   public static int state(UUID id, String key) {
      Net.PowerSync s = SEEN.get(id);
      return s == null ? 0 : s.state().getOrDefault(key, 0);
   }

   public static float since(UUID id, String key, float partial) {
      Long t = CHANGED.get(id + "|" + key);
      return t == null ? 10000.0F : (float)(now() - t) + partial;
   }

   public static UUID partner(UUID id) {
      return partner(SEEN.get(id));
   }

   public static UUID partner(Net.PowerSync s) {
      if (s != null && s.state().containsKey("t0")) {
         long hi = (long)s.state().get("t0").intValue() << 32 | s.state().get("t1").intValue() & 4294967295L;
         long lo = (long)s.state().get("t2").intValue() << 32 | s.state().get("t3").intValue() & 4294967295L;
         return new UUID(hi, lo);
      } else {
         return null;
      }
   }
}
