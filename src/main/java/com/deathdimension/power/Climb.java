package com.deathdimension.power;

import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;

public final class Climb extends Power {
   public Climb() {
      super("climb");
   }

   @Override
   public boolean onKey(ServerPlayer p, int key, boolean down) {
      if (key == 2 && down) {
         boolean on = !PlayerFlags.has(p, 2);
         Powers.setFlag(p, 2, on);
         p.sendOverlayMessage(Component.literal("Climb: " + (on ? "on" : "off")));
         return true;
      } else {
         return false;
      }
   }

   @Override
   public void onRemove(ServerPlayer p) {
      Powers.setFlag(p, 2, false);
   }

   @Override
   public void forget(UUID id) {
      PlayerFlags.SERVER.computeIfPresent(id, (k, v) -> v & -3);
   }

   public static boolean clinging(LivingEntity e) {
      if (!(e instanceof Player p && !p.isSpectator() && !p.onGround() && !p.isInWater() && !p.isPassenger())) {
         return false;
      } else if (!PlayerFlags.has(p, 2)) {
         return false;
      } else {
         AABB box = p.getBoundingBox();
         return !p.level().noCollision(p, box.inflate(0.06, 0.0, 0.06)) && p.level().noCollision(p, box);
      }
   }
}
