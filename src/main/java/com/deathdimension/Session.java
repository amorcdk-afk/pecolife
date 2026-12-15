package com.deathdimension;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.EndTick;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.Join;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

public final class Session {
   private static long ticksLeft = 0L;
   private static boolean running = false;
   private static int lastSent = -2;
   private static int id = 0;
   private static long elapsed = 0L;

   public static long elapsedTicks() {
      return elapsed;
   }

   public static long ticksLeft() {
      return ticksLeft;
   }

   public static boolean running() {
      return running;
   }

   public static int id() {
      return id;
   }

   private Session() {
   }

   public static void register() {
      CommandRegistrationCallback.EVENT
         .register(
            (CommandRegistrationCallback)(dispatcher, ctx, selection) -> dispatcher.register(
               (LiteralArgumentBuilder)Commands.literal("peco")
                  .then(
                     ((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal("session")
                              .executes(
                                 c -> {
                                    ((CommandSourceStack)c.getSource())
                                       .sendSuccess(
                                          () -> Component.literal(
                                             running
                                                ? "Session time left: " + format(seconds())
                                                : "No session timer is running. Use /peco session <time>, for example /peco session 90m."
                                          ),
                                          false
                                       );
                                    return 1;
                                 }
                              ))
                           .then(
                              ((LiteralArgumentBuilder)Commands.literal("stop").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))).executes(c -> {
                                 running = false;
                                 Boogey.cancel(((CommandSourceStack)c.getSource()).getServer());
                                 Wildcards.sessionEnd(((CommandSourceStack)c.getSource()).getServer());
                                 broadcast(((CommandSourceStack)c.getSource()).getServer());
                                 ((CommandSourceStack)c.getSource()).sendSuccess(() -> Component.literal("Session timer stopped."), true);
                                 return 1;
                              })
                           ))
                        .then(
                           ((RequiredArgumentBuilder)Commands.argument("time", StringArgumentType.word())
                                 .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)))
                              .executes(c -> {
                                 long secs = parse(StringArgumentType.getString(c, "time"));
                                 if (secs <= 0L) {
                                    ((CommandSourceStack)c.getSource()).sendFailure(Component.literal("Use a time like 90m, 1h30m or 45s."));
                                    return 0;
                                 } else {
                                    ticksLeft = secs * 20L;
                                    running = true;
                                    id++;
                                    elapsed = 0L;
                                    lastSent = -2;
                                    broadcast(((CommandSourceStack)c.getSource()).getServer());
                                    Watchers.sessionStart(((CommandSourceStack)c.getSource()).getServer());
                                    Wildcards.sessionStart(((CommandSourceStack)c.getSource()).getServer());
                                    TaskSystem.sessionStart(((CommandSourceStack)c.getSource()).getServer());
                                    ((CommandSourceStack)c.getSource())
                                       .sendSuccess(() -> Component.literal("Session timer set to " + format((int)secs) + "."), true);
                                    return 1;
                                 }
                              })
                        )
                  )
            )
         );
      ServerTickEvents.END_SERVER_TICK
         .register(
            (EndTick)server -> {
               if (running) {
                  elapsed++;
                  if (--ticksLeft <= 0L) {
                     running = false;
                     ticksLeft = 0L;
                     server.getPlayerList()
                        .broadcastSystemMessage(
                           Component.literal("Session time is up!").withStyle(new ChatFormatting[]{ChatFormatting.RED, ChatFormatting.BOLD}), false
                        );
                     Boogey.onSessionEnd(server);
                     Wildcards.sessionEnd(server);
                  }

                  broadcast(server);
               }
            }
         );
      ServerPlayConnectionEvents.JOIN.register((Join)(handler, sender, server) -> send(handler.getPlayer(), running ? seconds() : -1));
   }

   private static int seconds() {
      return (int)((ticksLeft + 19L) / 20L);
   }

   private static void broadcast(MinecraftServer server) {
      int now = running ? seconds() : -1;
      if (now != lastSent) {
         lastSent = now;

         for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            send(p, now);
         }
      }
   }

   private static void send(ServerPlayer p, int seconds) {
      if (ServerPlayNetworking.canSend(p, Net.SessionTime.TYPE)) {
         ServerPlayNetworking.send(p, new Net.SessionTime(seconds));
      }
   }

   private static long parse(String s) {
      s = s.toLowerCase();
      if (s.matches("\\d+")) {
         return Long.parseLong(s) * 60L;
      } else {
         Matcher m = Pattern.compile("(\\d+)([hms])").matcher(s);
         long total = 0L;

         int end;
         for (end = 0; m.find(); end = m.end()) {
            if (m.start() != end) {
               return -1L;
            }

            long n = Long.parseLong(m.group(1));
            String var7 = m.group(2);

            total += switch (var7) {
               case "h" -> n * 3600L;
               case "m" -> n * 60L;
               default -> n;
            };
         }

         return end == s.length() ? total : -1L;
      }
   }

   public static String format(int s) {
      return s >= 3600 ? String.format("%d:%02d:%02d", s / 3600, s % 3600 / 60, s % 60) : String.format("%d:%02d", s / 60, s % 60);
   }
}
