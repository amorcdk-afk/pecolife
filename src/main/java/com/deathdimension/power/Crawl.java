package com.deathdimension.power;

import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;

public final class Crawl extends Power {
   public Crawl() {
      super("crawl");
   }

   private static boolean canStand(ServerPlayer p) {
      return p.level().noCollision(p, p.getDimensions(Pose.STANDING).makeBoundingBox(p.position()).deflate(1.0E-7));
   }

   @Override
   public boolean onKey(ServerPlayer p, int key, boolean down) {
      if (key == 1 && down) {
         if (PlayerFlags.has(p, 1)) {
            if (!canStand(p)) {
               p.sendOverlayMessage(Component.literal("No room to stand up"));
               return true;
            }

            Powers.setFlag(p, 1, false);
            setMod(p, Attributes.MOVEMENT_SPEED, "power_crawl", 0.0, Operation.ADD_MULTIPLIED_TOTAL);
         } else {
            Powers.setFlag(p, 1, true);
         }

         return true;
      } else {
         return false;
      }
   }

   @Override
   public void tick(ServerPlayer p, long now) {
      boolean on = PlayerFlags.has(p, 1);
      setMod(p, Attributes.MOVEMENT_SPEED, "power_crawl", on ? -this.num("speed_penalty") : 0.0, Operation.ADD_MULTIPLIED_TOTAL);
      if (on && (p.isInWater() || p.getAbilities().flying) && canStand(p)) {
         Powers.setFlag(p, 1, false);
      }
   }

   @Override
   public void onRemove(ServerPlayer p) {
      Powers.setFlag(p, 1, false);
      clearMod(p, Attributes.MOVEMENT_SPEED, "power_crawl");
   }

   @Override
   public void forget(UUID id) {
      PlayerFlags.SERVER.computeIfPresent(id, (k, v) -> v & -2);
   }
}
