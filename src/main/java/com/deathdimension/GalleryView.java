package com.deathdimension;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.level.material.MapColor;

final class GalleryView {
   static final int SCALE = 4;
   static final int X0 = -40;
   static final int X1 = 40;
   static final int Y0 = 56;
   static final int Y1 = 90;
   static final int LIGHT_Z = 8;
   static final int WALL_Z = 9;
   private static final int MID_Y = 73;
   private static final String[] COLOURS = new String[]{
      "white", "orange", "magenta", "light_blue", "yellow", "lime", "pink", "gray", "light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black"
   };
   private static final String[] EXTRA = new String[]{
      "stone",
      "deepslate",
      "dirt",
      "sand",
      "red_sand",
      "snow_block",
      "gravel",
      "oak_planks",
      "spruce_planks",
      "birch_planks",
      "netherrack",
      "coal_block",
      "iron_block",
      "packed_ice",
      "moss_block",
      "mud",
      "obsidian",
      "blackstone",
      "podzol",
      "mycelium"
   };
   private static List<BlockState> palette;
   private static int[] paletteRgb;

   private GalleryView() {
   }

   private static void buildPalette() {
      palette = new ArrayList<>();
      List<Integer> rgb = new ArrayList<>();
      List<String> names = new ArrayList<>();

      for (String c : COLOURS) {
         names.add(c + "_concrete");
         names.add(c + "_terracotta");
      }

      for (String e : EXTRA) {
         names.add(e);
      }

      for (String n : names) {
         Block b = (Block)BuiltInRegistries.BLOCK.getValue(Identifier.parse("minecraft:" + n));
         if (b != null && b != Blocks.AIR) {
            palette.add(b.defaultBlockState());
            rgb.add(b.defaultMapColor().col);
         }
      }

      paletteRgb = rgb.stream().mapToInt(Integer::intValue).toArray();
      DeathDimension.LOGGER.info("Gallery view palette: {} of {} blocks", palette.size(), names.size());
   }

   private static BlockState nearest(int col) {
      int r = col >> 16 & 0xFF;
      int g = col >> 8 & 0xFF;
      int b = col & 0xFF;
      int best = 0;
      long bestD = Long.MAX_VALUE;

      for (int i = 0; i < paletteRgb.length; i++) {
         int pr = paletteRgb[i] >> 16 & 0xFF;
         int pg = paletteRgb[i] >> 8 & 0xFF;
         int pb = paletteRgb[i] & 0xFF;
         long d = (long)(pr - r) * (pr - r) * 3L + (long)(pg - g) * (pg - g) * 4L + (long)(pb - b) * (pb - b) * 2L;
         if (d < bestD) {
            bestD = d;
            best = i;
         }
      }

      return palette.get(best);
   }

   private static void put(ServerLevel g, BlockPos pos, BlockState s) {
      if (g.isLoaded(pos)) {
         if (g.getBlockState(pos) != s) {
            g.setBlock(pos, s, 2);
         }
      }
   }

   static void refresh(MinecraftServer server) {
      ServerLevel g = server.getLevel(Gallery.KEY);
      ServerLevel ow = server.overworld();
      if (g != null && ow != null) {
         if (palette == null) {
            buildPalette();
         }

         for (int cxk = -3; cxk <= 2; cxk++) {
            g.setChunkForced(cxk, 0, true);
            g.getChunk(cxk, 0);
         }

         List<ServerPlayer> living = new ArrayList<>();

         for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (p.isAlive() && p.level() == ow && p.gameMode.getGameModeForPlayer() != GameType.SPECTATOR) {
               living.add(p);
            }
         }

         int cx = 0;
         int cz = 0;
         if (!living.isEmpty()) {
            for (ServerPlayer px : living) {
               cx += (int)px.getX();
               cz += (int)px.getZ();
            }

            cx /= living.size();
            cz /= living.size();
            cx = Math.floorDiv(cx, 4) * 4;
            cz = Math.floorDiv(cz, 4) * 4;
         }

         BlockState dark = Blocks.BLACKSTONE.defaultBlockState();
         BlockState[] colour = new BlockState[1];

         for (int gx = -40; gx <= 40; gx++) {
            for (int y = 56; y <= 90; y++) {
               int wx = cx + -gx * 4;
               int wz = cz - (y - 73) * 4;
               colour[0] = dark;
               LevelChunk chunk = ow.getChunkSource().getChunkNow(wx >> 4, wz >> 4);
               if (chunk != null) {
                  int top = chunk.getHeight(Types.WORLD_SURFACE, wx & 15, wz & 15) - 1;
                  if (top >= ow.getMinY()) {
                     BlockPos pos = new BlockPos(wx, top, wz);
                     MapColor mc = chunk.getBlockState(pos).getMapColor(ow, pos);
                     if (mc != MapColor.NONE) {
                        colour[0] = nearest(mc.col);
                     }
                  }
               }

               put(g, new BlockPos(gx, y, 9), colour[0]);
            }
         }

         for (ServerPlayer px : living) {
            int gx = -Math.round((float)(px.getX() - cx) / 4.0F);
            int y = 73 - Math.round((float)(px.getZ() - cz) / 4.0F);
            if (gx >= -40 && gx <= 40 && y >= 56 && y <= 90) {
               put(g, new BlockPos(gx, y, 9), Blocks.SEA_LANTERN.defaultBlockState());
            }
         }

         BlockState light = Blocks.LIGHT.defaultBlockState();

         for (int gx = -40; gx <= 40; gx += 4) {
            for (int y = 56; y <= 90; y += 4) {
               put(g, new BlockPos(gx, y, 8), light);
            }
         }
      }
   }
}
