package com.deathdimension.power;

import com.deathdimension.Net;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;

public final class WatchersEyes extends Power {
   private final Map<UUID, Map<UUID, Float>> sent = new HashMap<>();

   public WatchersEyes() {
      super("watchers_eyes");
   }

   @Override
   public void tick(ServerPlayer p, long now) {
      if (now % (long)this.num("update_ticks") == 0L) {
         double range = this.num("range_blocks");
         Map<UUID, Float> last = this.sent.computeIfAbsent(p.getUUID(), u -> new HashMap<>());
         List<Net.Health> changed = new ArrayList<>();

         for (ServerPlayer other : p.level().getServer().getPlayerList().getPlayers()) {
            if (other != p && other.level() == p.level() && !other.isSpectator() && !(other.distanceToSqr(p) > range * range)) {
               float key = other.getHealth() * 1000.0F + other.getMaxHealth();
               Float prev = last.get(other.getUUID());
               if (prev == null || prev != key) {
                  last.put(other.getUUID(), key);
                  changed.add(new Net.Health(other.getUUID(), other.getHealth(), other.getMaxHealth()));
               }
            } else {
               last.remove(other.getUUID());
            }
         }

         if (!changed.isEmpty()) {
            if (now % 20L < (long)this.num("update_ticks")) {
               VisualState.bump(p, "eyes");
            }

            ServerPlayNetworking.send(p, new Net.Healths(changed));
         }
      }
   }

   @Override
   public void onRemove(ServerPlayer p) {
      this.sent.remove(p.getUUID());
   }

   @Override
   public void forget(UUID id) {
      this.sent.remove(id);
   }
}
