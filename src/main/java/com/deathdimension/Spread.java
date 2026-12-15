package com.deathdimension;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.world.level.GameType;

public final class Spread {
   private static final String TAG = "dd_spread";

   private Spread() {
   }

   public static void register() {
      CommandRegistrationCallback.EVENT
         .register(
            (CommandRegistrationCallback)(dispatcher, ctx, selection) -> dispatcher.register(
               (LiteralArgumentBuilder)Commands.literal("peco")
                  .then(
                     ((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal("spread").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)))
                           .executes(c -> run((CommandSourceStack)c.getSource(), 100)))
                        .then(
                           Commands.argument("distance", IntegerArgumentType.integer(1, 400))
                              .executes(c -> run((CommandSourceStack)c.getSource(), IntegerArgumentType.getInteger(c, "distance")))
                        )
                  )
            )
         );
   }

   private static int run(CommandSourceStack source, int distance) {
      MinecraftServer server = source.getServer();
      ServerLevel overworld = server.overworld();
      List<ServerPlayer> who = new ArrayList<>();

      for (ServerPlayer p : server.getPlayerList().getPlayers()) {
         if (p.level() == overworld && p.gameMode.getGameModeForPlayer() != GameType.SPECTATOR) {
            who.add(p);
         }
      }

      if (who.isEmpty()) {
         source.sendFailure(Component.literal("No players in the overworld to spread."));
         return 0;
      } else {
         for (ServerPlayer px : who) {
            px.addTag("dd_spread");
         }

         try {
            CommandSourceStack src = server.createCommandSourceStack()
               .withLevel(overworld)
               .withPermission(PermissionSet.ALL_PERMISSIONS)
               .withSuppressedOutput();
            server.getCommands().performPrefixedCommand(src, "spreadplayers 0 0 " + distance + " 240 false @a[tag=dd_spread]");
         } finally {
            for (ServerPlayer px : who) {
               px.removeTag("dd_spread");
            }
         }

         source.sendSuccess(() -> Component.literal("Spread " + who.size() + " player(s) across the border, at least " + distance + " blocks apart."), true);
         return who.size();
      }
   }
}
