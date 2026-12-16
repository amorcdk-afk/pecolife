package com.deathdimension;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.util.ArrayList;
import java.util.UUID;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.EndTick;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents.Before;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.BlockIgnoreProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;

public final class FailRealm {
   public static final ResourceKey<Level> KEY = ResourceKey.create(Registries.DIMENSION, DeathDimension.id("failed"));

   public static BlockPos originOf(MinecraftServer server, UUID id) {
      int slot = Watchers.roomSlot(server, id);
      int col = slot % 7;
      int row = slot / 7 % 10;
      return new BlockPos(-216 + 64 * col, 60, -232 + 48 * row);
   }

   private FailRealm() {
   }

   private static final java.util.Set<UUID> LEAVING = new java.util.LinkedHashSet<>();

   public static void register() {
      CommandRegistrationCallback.EVENT
         .register(
            (CommandRegistrationCallback)(dispatcher, ctx, selection) -> dispatcher.register(
               (LiteralArgumentBuilder)Commands.literal("peco")
                  .then(
                     ((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal("fail").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)))
                           .executes(c -> {
                              if (!Seasons.isEnabled("judgement")) {
                                 ((CommandSourceStack)c.getSource()).sendFailure(Component.literal("Not active this season."));
                                 return 0;
                              }
                              ServerPlayer p = ((CommandSourceStack)c.getSource()).getPlayerOrException();
                              Boogey.fail(p, ((CommandSourceStack)c.getSource()).getServer());
                              return 1;
                           }))
                        .then(Commands.literal("visit").executes(c -> {
                           if (!Seasons.isEnabled("judgement")) {
                              ((CommandSourceStack)c.getSource()).sendFailure(Component.literal("Not active this season."));
                              return 0;
                           }
                           send(((CommandSourceStack)c.getSource()).getPlayerOrException());
                           return 1;
                        }))
                  )
            )
         );
      PlayerBlockBreakEvents.BEFORE.register((Before)(level, player, pos, state, be) -> level.dimension() != KEY);
      ServerTickEvents.END_SERVER_TICK.register((EndTick)server -> {
         ServerLevel level = Seasons.isEnabled("judgement") ? server.getLevel(KEY) : null;
         if (level != null) {
            for (ServerPlayer p : new ArrayList<>(level.players())) {
               BlockPos origin = originOf(server, p.getUUID());
               double x = p.getX() - origin.getX();
               double y = p.getY() - origin.getY();
               double z = p.getZ() - origin.getZ();
               if (x < 1.6 && x > -1.0 && z >= 1.7 && z < 4.3 && y >= 0.9 && y < 5.5 && Watchers.released(p)) {
                  // Don't change dimension inside the end-of-tick event: do it at the start of the next tick.
                  LEAVING.add(p.getUUID());
               }
            }
         }
      });
      ServerTickEvents.START_SERVER_TICK.register(server -> {
         if (LEAVING.isEmpty()) {
            return;
         }
         for (UUID id : new ArrayList<>(LEAVING)) {
            LEAVING.remove(id);
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p != null && p.isAlive() && !p.isRemoved() && p.level().dimension() == KEY) {
               try {
                  Watchers.leave(p);
                  DeathDimension.returnToSpawn(p);
               } catch (RuntimeException e) {
                  DeathDimension.LOGGER.error("Could not return {} from the Judgement", p.getScoreboardName(), e);
               }
            }
         }
      });
   }

   private static void ensureStructure(ServerLevel level, BlockPos ORIGIN) {
      if (level.getBlockState(ORIGIN).isAir()) {
         level.getServer()
            .getStructureManager()
            .get(DeathDimension.id("failed"))
            .ifPresentOrElse(
               t -> t.placeInWorld(level, ORIGIN, ORIGIN, new StructurePlaceSettings().addProcessor(BlockIgnoreProcessor.STRUCTURE_BLOCK), level.getRandom(), 2),
               () -> DeathDimension.LOGGER.error("failed.nbt missing")
            );
      }
   }

   private static void mirrorSpawn(ServerLevel dest, BlockPos origin, ServerLevel src, Vec3 pos) {
      int R = 12;
      int DOWN = 8;
      int UP = 16;
      int sx = (int)Math.floor(pos.x);
      int sy = (int)Math.floor(pos.y);
      int sz = (int)Math.floor(pos.z);
      int destX = origin.getX() - 14;
      int destY = origin.getY();
      int destZ = origin.getZ() + 3;
      MutableBlockPos from = new MutableBlockPos();
      MutableBlockPos to = new MutableBlockPos();

      for (int dx = -12; dx <= 12; dx++) {
         for (int dz = -12; dz <= 12; dz++) {
            for (int dy = -8; dy <= 17; dy++) {
               int y = sy + dy;
               BlockState state = dy <= 16 && y >= -64 && y <= 319 ? src.getBlockState(from.set(sx + dx, y, sz + dz)) : Blocks.AIR.defaultBlockState();
               to.set(destX + dx, destY + dy, destZ + dz);
               if (dest.getBlockState(to) != state) {
                  dest.setBlock(to, state, 18);
               }
            }
         }
      }
   }

   public static void send(ServerPlayer p) {
      enter(p, true);
   }

   public static void visitBriefly(ServerPlayer p) {
      enter(p, false);
   }

   private static void enter(ServerPlayer p, boolean real) {
      if (!Seasons.isEnabled("judgement")) {
         return;
      }
      MinecraftServer server = p.level().getServer();
      ServerLevel level = server.getLevel(KEY);
      if (level != null) {
         BlockPos ORIGIN = originOf(server, p.getUUID());
         ensureStructure(level, ORIGIN);
         TeleportTransition spawn = p.findRespawnPositionAndUseSpawnBlock(false, TeleportTransition.DO_NOTHING);
         mirrorSpawn(level, ORIGIN, spawn.newLevel(), spawn.position());
         p.clearFire();
         p.resetFallDistance();
         if (real) {
            p.setHealth(p.getMaxHealth());
            p.getFoodData().setFoodLevel(20);
         }

         p.teleport(
            new TeleportTransition(
               level, new Vec3(ORIGIN.getX() + 9.5, ORIGIN.getY() + 2, ORIGIN.getZ() + 3.0), Vec3.ZERO, 90.0F, 0.0F, TeleportTransition.DO_NOTHING
            )
         );
         if (real) {
            Watchers.arrive(p);
         }
      }
   }
}
