package com.deathdimension;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.EndTick;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;

public final class Portals {
   public static Block INBETWEEN;
   public static Block FAILED;
   private static final Map<UUID, Long> COOLDOWN = new HashMap<>();

   private Portals() {
   }

   private static Block make(String name) {
      ResourceKey<Block> bk = ResourceKey.create(Registries.BLOCK, DeathDimension.id(name));
      Block block = (Block)Registry.register(
         BuiltInRegistries.BLOCK,
         bk,
         new Block(Properties.of().setId(bk).strength(-1.0F, 3600000.0F).noCollision().noOcclusion().noLootTable().lightLevel(s -> 12))
      );
      ResourceKey<Item> ik = ResourceKey.create(Registries.ITEM, DeathDimension.id(name));
      Registry.register(BuiltInRegistries.ITEM, ik, new BlockItem(block, new net.minecraft.world.item.Item.Properties().setId(ik).useBlockDescriptionPrefix()));
      return block;
   }

   public static void register() {
      INBETWEEN = make("inbetween_portal");
      FAILED = make("failed_portal");
      ServerTickEvents.END_SERVER_TICK.register((EndTick)server -> {
         long t = server.getTickCount();

         for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (p.isAlive() && COOLDOWN.getOrDefault(p.getUUID(), 0L) <= t) {
               ServerLevel level = p.level();
               BlockPos feet = p.blockPosition();
               boolean inb = level.getBlockState(feet).is(INBETWEEN) || level.getBlockState(feet.above()).is(INBETWEEN);
               boolean fail = level.getBlockState(feet).is(FAILED) || level.getBlockState(feet.above()).is(FAILED);
               if (inb && level.dimension() != DeathDimension.REALM) {
                  COOLDOWN.put(p.getUUID(), t + 100L);
                  DeathDimension.visitRealm(p);
               } else if (fail && level.dimension() != FailRealm.KEY) {
                  COOLDOWN.put(p.getUUID(), t + 100L);
                  FailRealm.send(p);
               }
            }
         }
      });
   }
}
