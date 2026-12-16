package com.deathdimension;

import java.util.Optional;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.TeamColor;

public final class Lives {
   public static final int MAX = 6;
   private static final String PREFIX = "dd_lives_";
   private static final TeamColor[] COLORS = new TeamColor[]{
      null, TeamColor.DARK_RED, TeamColor.RED, TeamColor.GOLD, TeamColor.YELLOW, TeamColor.GREEN, TeamColor.DARK_GREEN
   };
   private static final ChatFormatting[] CHAT = new ChatFormatting[]{
      null, ChatFormatting.DARK_RED, ChatFormatting.RED, ChatFormatting.GOLD, ChatFormatting.YELLOW, ChatFormatting.GREEN, ChatFormatting.DARK_GREEN
   };

   private Lives() {
   }

   public static int get(Player p) {
      for (String t : p.entityTags()) {
         if (t.startsWith("dd_lives_")) {
            try {
               return Integer.parseInt(t.substring("dd_lives_".length()));
            } catch (NumberFormatException var4) {
            }
         }
      }

      return Seasons.startingLives();
   }

   public static void set(Player p, int lives) {
      p.entityTags().removeIf(t -> t.startsWith("dd_lives_"));
      p.addTag("dd_lives_" + Math.max(0, Math.min(6, lives)));
   }

   public static void copy(Player from, Player to) {
      set(to, get(from));
   }

   public static void rewardKill(ServerPlayer killer, int victimLivesBefore) {
      int k = get(killer);
      boolean reward = (k == 4 || k == 3) && victimLivesBefore == 6 || (k == 2 || k == 1) && victimLivesBefore >= 5;
      if (reward && k < 6) {
         set(killer, k + 1);
         killer.sendSystemMessage(Component.literal("Bonus life! Lives left: " + (k + 1) + "/6").withStyle(CHAT[k + 1]));
         updateColor(killer);
      }
   }

   public static void onDeath(ServerPlayer p) {
      if (Wildcards.mercy(p)) {
         p.sendSystemMessage(
            Component.literal("Peco's Mercy: this death cost no life.").withStyle(new ChatFormatting[]{ChatFormatting.GOLD, ChatFormatting.ITALIC})
         );
      } else {
         int left = Math.max(0, get(p) - 1);
         set(p, left);
         sync(p, left);
         if (left == 0) {
            p.level()
               .getServer()
               .getPlayerList()
               .broadcastSystemMessage(
                  Component.literal(p.getScoreboardName() + " has run out of lives!")
                     .withStyle(new ChatFormatting[]{ChatFormatting.DARK_RED, ChatFormatting.BOLD}),
                  false
               );
            Finale.onEliminated(p.level().getServer(), p);
            ServerLevel level = p.level();
            LightningBolt bolt = (LightningBolt)EntityTypes.LIGHTNING_BOLT.create(level, EntitySpawnReason.TRIGGERED);
            if (bolt != null) {
               bolt.setPos(p.getX(), p.getY(), p.getZ());
               bolt.setVisualOnly(true);
               level.addFreshEntity(bolt);
            }
         } else {
            p.sendSystemMessage(Component.literal("Lives left: " + left + "/6").withStyle(CHAT[left]));
            Watchers.lifeLost(p, left);
         }
      }
   }

   static void sync(ServerPlayer p, int lives) {
      if (ServerPlayNetworking.canSend(p, Net.LivesSync.TYPE)) {
         ServerPlayNetworking.send(p, new Net.LivesSync(lives));
      }
   }

   public static void updateColor(ServerPlayer p) {
      int lives = get(p);
      sync(p, lives);
      if (lives > 0) {
         Scoreboard sb = p.level().getServer().getScoreboard();
         String teamName = "dd_lives_" + lives;
         PlayerTeam team = sb.getPlayerTeam(teamName);
         if (team == null) {
            team = sb.addPlayerTeam(teamName);
            team.setColor(Optional.of(COLORS[lives]));
         }

         String name = p.getScoreboardName();
         if (sb.getPlayersTeam(name) != team) {
            sb.addPlayerToTeam(name, team);
         }
      }
   }

   public static void enforce(ServerPlayer p) {
      if (p.isAlive()) {
         int lives = get(p);
         boolean spectator = p.gameMode.getGameModeForPlayer() == GameType.SPECTATOR;
         if (lives <= 0 && !spectator) {
            set(p, Seasons.startingLives());
         }
      }
   }

   public static void eliminate(ServerPlayer p) {
      p.setGameMode(GameType.SPECTATOR);
      Gallery.enter(p);
   }
}
