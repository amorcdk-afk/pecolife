package com.deathdimension;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents.Load;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.EndTick;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

public final class NoHelmets {
   private NoHelmets() {
   }

   public static boolean isHelmet(ItemStack s) {
      return !s.isEmpty() && BuiltInRegistries.ITEM.getKey(s.getItem()).getPath().endsWith("_helmet");
   }

   public static void register() {
      ServerEntityEvents.ENTITY_LOAD.register((Load)(entity, level) -> {
         if (entity instanceof ItemEntity item && isHelmet(item.getItem())) {
            item.discard();
         } else if (entity instanceof Mob mob && isHelmet(mob.getItemBySlot(EquipmentSlot.HEAD))) {
            mob.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
         }
      });
      ServerTickEvents.END_SERVER_TICK.register((EndTick)server -> {
         if (server.getTickCount() % 5 == 0) {
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
               Inventory inv = p.getInventory();

               for (int i = 0; i < inv.getContainerSize(); i++) {
                  if (isHelmet(inv.getItem(i))) {
                     inv.setItem(i, ItemStack.EMPTY);
                  }
               }

               if (isHelmet(p.getItemBySlot(EquipmentSlot.HEAD))) {
                  p.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
               }
            }
         }
      });
   }
}
