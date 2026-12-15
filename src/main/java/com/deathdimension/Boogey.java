package com.deathdimension;

import com.deathdimension.power.Powers;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents.CopyFrom;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.EndTick;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.Join;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.level.GameType;

public final class Boogey {
   private static final long DELAY_TICKS = 6000L;
   private static final String TAG = "dd_boogeyman";
   private static boolean enabled = false;
   private static int assignedForSession = -1;
   private static final Set<UUID> boogeymen = new HashSet<>();
   private static final Set<UUID> chosen = new HashSet<>();

   private Boogey() {
   }

   public static boolean isBoogeyman(ServerPlayer p) {
      return boogeymen.contains(p.getUUID());
   }

   private static boolean aboveOrange(ServerPlayer p) {
      return Lives.get(p) >= 4 && p.gameMode.getGameModeForPlayer() != GameType.SPECTATOR;
   }

   public static void register() {
      CommandRegistrationCallback.EVENT
         .register(
            (CommandRegistrationCallback)(dispatcher, ctx, selection) -> dispatcher.register(
               (LiteralArgumentBuilder)Commands.literal("peco")
                  .then(
                     ((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal("boogy").executes(c -> {
                              if (!Seasons.isEnabled("boogeyman_rules")) {
                                 ((CommandSourceStack)c.getSource()).sendFailure(Component.literal("Not active this season."));
                                 return 0;
                              }
                              ((CommandSourceStack)c.getSource()).sendSuccess(() -> Component.literal("Boogeyman is " + (enabled ? "on" : "off") + "."), false);
                              return 1;
                           }))
                           .then(
                              ((LiteralArgumentBuilder)Commands.literal("on").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)))
                                 .executes(
                                    c -> {
                                       if (!Seasons.isEnabled("boogeyman_rules")) {
                                          ((CommandSourceStack)c.getSource()).sendFailure(Component.literal("Not active this season."));
                                          return 0;
                                       }
                                       enabled = true;
                                       ((CommandSourceStack)c.getSource())
                                          .sendSuccess(
                                             () -> Component.literal("Boogeyman is on. One is picked per session once 3 or more players are above orange."),
                                             true
                                          );
                                       return 1;
                                    }
                                 )
                           ))
                        .then(((LiteralArgumentBuilder)Commands.literal("off").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))).executes(c -> {
                           if (!Seasons.isEnabled("boogeyman_rules")) {
                              ((CommandSourceStack)c.getSource()).sendFailure(Component.literal("Not active this season."));
                              return 0;
                           }
                           enabled = false;
                           boogeymen.clear();
                           ((CommandSourceStack)c.getSource()).sendSuccess(() -> Component.literal("Boogeyman is off."), true);
                           return 1;
                        }))
                  )
            )
         );
      ServerPlayerEvents.COPY_FROM.register((CopyFrom)(oldPlayer, newPlayer, alive) -> {
         if (oldPlayer.entityTags().contains("dd_boogeyman")) {
            newPlayer.addTag("dd_boogeyman");
         }
      });
      ServerPlayConnectionEvents.JOIN.register((Join)(handler, sender, server) -> {
         ServerPlayer p = handler.getPlayer();
         if (p.entityTags().contains("dd_boogeyman") && !isBoogeyman(p)) {
            fail(p, server);
         }
      });
      ServerTickEvents.END_SERVER_TICK.register((EndTick)server -> {
         if (Seasons.isEnabled("boogeyman_rules") && enabled && Session.running() && assignedForSession != Session.id()) {
            if (Session.elapsedTicks() >= 6000L) {
               if (server.getTickCount() % 20 == 0) {
                  List<ServerPlayer> greens = new ArrayList<>();

                  for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                     if (aboveOrange(p)) {
                        greens.add(p);
                     }
                  }

                  if (greens.size() >= 3) {
                     assignedForSession = Session.id();
                     int count = Wildcards.doubleBoogey() ? 2 : 1;
                     List<ServerPlayer> pool = greens;
                     if (count > 1) {
                        pool = new ArrayList<>();

                        for (ServerPlayer px : server.getPlayerList().getPlayers()) {
                           if (Lives.get(px) >= 2 && px.gameMode.getGameModeForPlayer() != GameType.SPECTATOR) {
                              pool.add(px);
                           }
                        }
                     }

                     Collections.shuffle(pool, new Random());
                     chosen.clear();

                     for (ServerPlayer pick : pool.subList(0, Math.min(count, pool.size()))) {
                        makeBoogeyman(pick);
                     }

                     announceAll(server);
                  }
               }
            }
         }
      });
   }

   private static void makeBoogeyman(ServerPlayer pick) {
      boogeymen.add(pick.getUUID());
      chosen.add(pick.getUUID());
      pick.addTag("dd_boogeyman");
      pick.sendSystemMessage(Component.literal("You are the Boogeyman.").withStyle(new ChatFormatting[]{ChatFormatting.DARK_RED, ChatFormatting.BOLD}));
      pick.sendSystemMessage(
         Component.literal("Kill another player before the session ends, or you drop to red and lose every powerup.").withStyle(ChatFormatting.RED)
      );
      Watchers.boogeymanChosen(pick);
      DeathDimension.LOGGER.info("Boogeyman for session {}: {}", Session.id(), pick.getScoreboardName());
   }

   private static void announceAll(MinecraftServer server) {
      for (ServerPlayer p : server.getPlayerList().getPlayers()) {
         if (boogeymen.contains(p.getUUID())) {
            Lore.send(p, Component.literal("YOU ARE THE BOOGEYMAN").withStyle(new ChatFormatting[]{ChatFormatting.DARK_RED, ChatFormatting.BOLD}));
         } else {
            Lore.send(p, Component.literal("You are NOT the Boogeyman").withStyle(new ChatFormatting[]{ChatFormatting.GREEN, ChatFormatting.BOLD}));
         }
      }
   }

   public static boolean chooseAnother(MinecraftServer server) {
      if (!Seasons.isEnabled("boogeyman_rules")) {
         return false;
      }
      List<ServerPlayer> pool = new ArrayList<>();

      for (ServerPlayer p : server.getPlayerList().getPlayers()) {
         if (Lives.get(p) >= 2 && p.gameMode.getGameModeForPlayer() != GameType.SPECTATOR && !chosen.contains(p.getUUID())) {
            pool.add(p);
         }
      }

      if (pool.isEmpty()) {
         return false;
      } else {
         makeBoogeyman(pool.get(new Random().nextInt(pool.size())));
         announceAll(server);
         return true;
      }
   }

   public static void onKill(ServerPlayer killer) {
      if (!Seasons.isEnabled("boogeyman_rules")) {
         return;
      }
      if (boogeymen.remove(killer.getUUID())) {
         killer.entityTags().remove("dd_boogeyman");
         killer.sendSystemMessage(Component.literal("You got your kill. You are no longer the Boogeyman.").withStyle(ChatFormatting.GREEN));
         Wildcards.onBoogeyCured(killer.level().getServer());
      }
   }

   public static void onSessionEnd(MinecraftServer server) {
      List<UUID> all = new ArrayList<>(boogeymen);
      boogeymen.clear();

      for (UUID id : all) {
         ServerPlayer p = server.getPlayerList().getPlayer(id);
         if (p != null) {
            fail(p, server);
         }
      }
   }

   public static void cancel(MinecraftServer server) {
      for (UUID id : boogeymen) {
         ServerPlayer p = server.getPlayerList().getPlayer(id);
         if (p != null) {
            p.entityTags().remove("dd_boogeyman");
         }
      }

      boogeymen.clear();
   }

   public static void fail(ServerPlayer p, MinecraftServer server) {
      if (!Seasons.isEnabled("boogeyman_rules")) {
         return;
      }
      p.entityTags().remove("dd_boogeyman");
      Lives.set(p, Math.min(Lives.get(p), 2));
      Lives.updateColor(p);
      Wildcards.onBoogeyFail(p);
      if (!Wildcards.secondChance()) {
         for (Upgrade u : Upgrade.ALL) {
            AttributeInstance inst = p.getAttribute(u.attribute());
            if (inst != null) {
               inst.removeModifier(DeathDimension.id("upgrade_" + u.key()));
            }
         }

         Powers.clearAll(p);
         p.entityTags().removeIf(t -> t.startsWith("dd_buff_"));

         for (Buff b : Buff.ALL) {
            p.removeEffect(b.effect());
         }
      }

      p.setHealth(Math.min(p.getHealth(), p.getMaxHealth()));
      Watchers.failBroadcast(server, p);
      server.execute(() -> FailRealm.send(p));
   }
}
