package com.deathdimension;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.util.Random;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;

public final class Meteor {
   private static final Random RNG = new Random();
   private static final int FALL_TICKS = 160;
   private static final Vec3 OFFSET = new Vec3(90.0, 170.0, 50.0);
   private static boolean falling;
   private static long startTick;
   private static BlockPos impact;
   private static MinecraftServer fallingServer;

   private Meteor() {
   }

   public static boolean drop(MinecraftServer server, BlockPos around) {
      if (falling) {
         return false;
      } else {
         ServerLevel level = server.overworld();
         BlockPos spot = around != null ? surface(level, around) : find(level);
         if (spot == null) {
            return false;
         } else {
            impact = spot.above(2);
            startTick = server.getTickCount();
            fallingServer = server;
            falling = true;

            for (ServerPlayer p : level.players()) {
               ping(p, (SoundEvent)SoundEvents.AMBIENT_CAVE.value(), 1.0F, 0.5F);
            }

            server.getPlayerList().broadcastSystemMessage(Watchers.chat("Look up."), false);
            return true;
         }
      }
   }

   private static void ping(ServerPlayer p, SoundEvent e, float vol, float pitch) {
      p.connection.send(new ClientboundSoundPacket(Holder.direct(e), SoundSource.AMBIENT, p.getX(), p.getY(), p.getZ(), vol, pitch, RNG.nextLong()));
   }

   private static BlockPos surface(ServerLevel level, BlockPos p) {
      level.getChunk(p.getX() >> 4, p.getZ() >> 4);
      BlockPos top = level.getHeightmapPos(Types.MOTION_BLOCKING, p);
      return top.below();
   }

   private static BlockPos find(ServerLevel level) {
      WorldBorder border = level.getWorldBorder();
      BlockPos centre = BlockPos.containing(border.getCenterX(), 0.0, border.getCenterZ());
      double reach = Math.max(60.0, Math.min(border.getSize() / 2.0 - 40.0, 220.0));

      for (int i = 0; i < 40; i++) {
         int x = centre.getX() + (int)((RNG.nextDouble() * 2.0 - 1.0) * reach);
         int z = centre.getZ() + (int)((RNG.nextDouble() * 2.0 - 1.0) * reach);
         BlockPos g = surface(level, new BlockPos(x, 64, z));
         if (border.isWithinBounds(g)) {
            BlockState s = level.getBlockState(g);
            if (level.getFluidState(g).isEmpty() && level.getFluidState(g.above()).isEmpty() && !s.isAir() && !s.is(BlockTags.LEAVES) && !s.is(BlockTags.LOGS)) {
               return g;
            }
         }
      }

      return null;
   }

   private static void streak(ServerLevel level, Vec3 at, int count) {
      for (ServerPlayer p : level.players()) {
         level.sendParticles(p, ParticleTypes.FLAME, true, true, at.x, at.y, at.z, count, 1.4, 1.4, 1.4, 0.05);
         level.sendParticles(p, ParticleTypes.LARGE_SMOKE, true, true, at.x, at.y, at.z, count / 2, 1.8, 1.8, 1.8, 0.02);
      }
   }

   private static void tick(MinecraftServer server) {
      if (falling && fallingServer == server) {
         ServerLevel level = server.overworld();
         long t = server.getTickCount() - startTick;
         double f = Math.min(1.0, t / 160.0);
         Vec3 end = Vec3.atCenterOf(impact);
         Vec3 at = end.add(OFFSET.scale(1.0 - f * f));
         streak(level, at, 30);
         streak(level, at.add(OFFSET.normalize().scale(4.0)), 14);
         if (t % 15L == 0L) {
            for (ServerPlayer p : level.players()) {
               ping(p, SoundEvents.FIRECHARGE_USE, 1.0F, 0.5F);
            }
         }

         if (t >= 160L) {
            falling = false;
            land(server, level);
         }
      }
   }

   private static void land(MinecraftServer server, ServerLevel level) {
      BlockPos c = impact;
      level.getChunk(c.getX() >> 4, c.getZ() >> 4);

      for (int dx = -5; dx <= 5; dx++) {
         for (int dy = -2; dy <= 6; dy++) {
            for (int dz = -5; dz <= 5; dz++) {
               double d = Math.sqrt(dx * dx + (dy + 2) * (dy + 2) * 0.6 + dz * dz);
               if (d <= 5.2) {
                  level.setBlock(c.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), 2);
               }
            }
         }
      }

      for (int dx = -7; dx <= 7; dx++) {
         for (int dzx = -7; dzx <= 7; dzx++) {
            double d = Math.sqrt(dx * dx + dzx * dzx);
            if (!(d < 4.8) && !(d > 7.2) && RNG.nextInt(3) == 0) {
               BlockPos g = surface(level, c.offset(dx, 0, dzx));
               if (level.getFluidState(g).isEmpty() && !level.getBlockState(g).isAir()) {
                  level.setBlock(g, RNG.nextBoolean() ? Blocks.COARSE_DIRT.defaultBlockState() : Blocks.BLACKSTONE.defaultBlockState(), 2);
               }

               if (RNG.nextInt(3) == 0 && level.getBlockState(g.above()).isAir()) {
                  level.setBlock(g.above(), Blocks.FIRE.defaultBlockState(), 2);
               }
            }
         }
      }

      for (int dx = -3; dx <= 3; dx++) {
         for (int dy = -3; dy <= 3; dy++) {
            for (int dzxx = -3; dzxx <= 3; dzxx++) {
               double d = Math.sqrt(dx * dx + dy * dy + dzxx * dzxx);
               if (!(d > 2.7 + (RNG.nextInt(3) == 0 ? 0.4 : 0.0))) {
                  BlockPos b = c.offset(dx, dy, dzxx);
                  int r = RNG.nextInt(10);
                  BlockState s = r < 3
                     ? Blocks.MAGMA_BLOCK.defaultBlockState()
                     : (
                        r < 7
                           ? Blocks.BLACKSTONE.defaultBlockState()
                           : (r < 9 ? Blocks.OBSIDIAN.defaultBlockState() : Blocks.CRYING_OBSIDIAN.defaultBlockState())
                     );
                  level.setBlock(b, s, 2);
               }
            }
         }
      }

      level.setBlock(c, Blocks.ENCHANTING_TABLE.defaultBlockState(), 3);
      Vec3 at = Vec3.atCenterOf(c);
      level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, at.x, at.y, at.z, 3, 2.0, 1.0, 2.0, 0.0);
      level.sendParticles(ParticleTypes.LAVA, at.x, at.y + 2.0, at.z, 60, 3.0, 2.0, 3.0, 0.0);
      level.playSound(null, c, (SoundEvent)SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 8.0F, 0.7F);

      for (ServerPlayer p : level.players()) {
         ping(p, (SoundEvent)SoundEvents.GENERIC_EXPLODE.value(), 1.5F, 0.6F);
      }

      server.getPlayerList()
         .broadcastSystemMessage(
            Watchers.chat(
               "Something has fallen near " + Math.round(c.getX() / 10.0) * 10L + ", " + Math.round(c.getZ() / 10.0) * 10L + ". It is not meant to be crafted."
            ),
            false
         );
   }

   public static void register() {
      ServerTickEvents.END_SERVER_TICK.register(Meteor::tick);
      CommandRegistrationCallback.EVENT
         .register(
            (CommandRegistrationCallback)(dispatcher, ctx, selection) -> dispatcher.register(
               (LiteralArgumentBuilder)Commands.literal("peco")
                  .then(
                     ((LiteralArgumentBuilder)Commands.literal("meteor").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)))
                        .then(((LiteralArgumentBuilder)Commands.literal("drop").executes(c -> {
                           if (!drop(((CommandSourceStack)c.getSource()).getServer(), null)) {
                              ((CommandSourceStack)c.getSource()).sendFailure(Component.literal("A meteor is already falling, or no dry land was found."));
                              return 0;
                           } else {
                              return 1;
                           }
                        })).then(Commands.literal("here").executes(c -> {
                           ServerPlayer p = ((CommandSourceStack)c.getSource()).getPlayerOrException();
                           if (p.level() != p.level().getServer().overworld()) {
                              ((CommandSourceStack)c.getSource()).sendFailure(Component.literal("Use this in the overworld."));
                              return 0;
                           } else if (!drop(((CommandSourceStack)c.getSource()).getServer(), p.blockPosition())) {
                              ((CommandSourceStack)c.getSource()).sendFailure(Component.literal("A meteor is already falling."));
                              return 0;
                           } else {
                              return 1;
                           }
                        })))
                  )
            )
         );
   }
}
