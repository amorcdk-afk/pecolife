package com.deathdimension;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.AllowDamage;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.EndTick;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents.Before;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.Join;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.ClickEvent.RunCommand;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.Vec3;

public final class SeasonStart {
   private static final Random RNG = new Random();
   private static final int DARKNESS_TICKS = 120;
   private static final Codec<SeasonStart.Data> CODEC = RecordCodecBuilder.create(
      i -> i.group(Codec.INT.optionalFieldOf("number", 0).forGetter(d -> d.number), Codec.STRING.optionalFieldOf("name", "").forGetter(d -> d.name))
         .apply(i, (n, nm) -> {
            SeasonStart.Data d = new SeasonStart.Data();
            d.number = n;
            d.name = nm;
            return d;
         })
   );
   private static final SavedDataType<SeasonStart.Data> TYPE = new SavedDataType(DeathDimension.id("season"), SeasonStart.Data::new, CODEC, null);
   private static boolean running;
   private static long startTick;
   private static int number;
   private static String name = "";
   private static int nextStep;
   private static long[] stepTicks = new long[0];
   private static final Map<UUID, Vec3> FROZEN = new HashMap<>();

   static SeasonStart.Data data(MinecraftServer server) {
      return (SeasonStart.Data)server.overworld().getDataStorage().computeIfAbsent(TYPE);
   }

   private SeasonStart() {
   }

   private static boolean frozen(Object entity) {
      return running && entity instanceof ServerPlayer p && FROZEN.containsKey(p.getUUID());
   }

   private static List<String> lines(String key, List<String> fallback) {
      List<String> l = Watchers.lines().get(key);
      return l != null && !l.isEmpty() ? l : fallback;
   }

   private static double[] timing() {
      double[] def = new double[]{0.0, 2.0, 5.0, 5.0, 6.0, 7.0, 5.0, 6.0, 2.0, 4.0, 2.0};
      List<String> t = Watchers.lines().get("season_start_timing");
      if (t != null && t.size() >= def.length) {
         double[] out = new double[def.length];

         try {
            for (int i = 0; i < out.length; i++) {
               out[i] = Double.parseDouble(t.get(i));
            }

            return out;
         } catch (NumberFormatException var4) {
            return def;
         }
      } else {
         return def;
      }
   }

   private static String fill(String line, MinecraftServer server) {
      int count = 0;

      for (ServerPlayer p : server.getPlayerList().getPlayers()) {
         if (!p.isSpectator()) {
            count++;
         }
      }

      return line.replace("{count}", String.valueOf(count)).replace("{seasonNumber}", String.valueOf(number)).replace("{seasonName}", name);
   }

   private static void play(MinecraftServer server, int step) {
      List<String> script = lines(
         "season_start",
         List.of(
            "…",
            "So. You came.",
            "{count} of you. {count} worlds of foolishness, gathered in one place.",
            "We are the Watchers. We have watched more worlds than you have stars.",
            "One among you already knows how this works.",
            "He has broken our rules before.",
            "Season {seasonNumber} begins."
         )
      );
      if (step == 0) {
         for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            Watchers.sound(p, SoundEvents.AMBIENT_CAVE);
         }
      } else if (step >= 1 && step <= 7) {
         if (step - 1 < script.size()) {
            server.getPlayerList().broadcastSystemMessage(Watchers.chat(fill(script.get(step - 1), server)), false);
         }
      } else if (step == 8) {
         String subtitle = lines("season_start_subtitle", List.of("We are watching.")).get(0);

         for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            p.connection.send(new ClientboundSetTitlesAnimationPacket(10, 70, 20));
            p.connection
               .send(
                  new ClientboundSetTitleTextPacket(
                     Component.literal(name.toUpperCase()).withStyle(new ChatFormatting[]{ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD})
                  )
               );
            p.connection
               .send(
                  new ClientboundSetSubtitleTextPacket(
                     Component.literal(subtitle).withStyle(new ChatFormatting[]{ChatFormatting.LIGHT_PURPLE, ChatFormatting.ITALIC})
                  )
               );
            p.connection
               .send(
                  new ClientboundSoundPacket(
                     Holder.direct(SoundEvents.END_PORTAL_SPAWN), SoundSource.AMBIENT, p.getX(), p.getY(), p.getZ(), 1.0F, 1.0F, RNG.nextLong()
                  )
               );
         }
      } else if (step == 9) {
         String peco = lines("season_start_peco", List.of("Ignore them. Mostly. Good luck. You'll need it.")).get(0);
         server.getPlayerList().broadcastSystemMessage(Watchers.peco(fill(peco, server)), false);
      } else {
         finish(server, false);
      }
   }

   private static void freeze(ServerPlayer p) {
      FROZEN.put(p.getUUID(), p.position());
   }

   private static void darkness(ServerPlayer p, int ticks) {
      if (ticks > 0) {
         p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, ticks, 0, false, false, true));
      }
   }

   private static int start(CommandSourceStack src, int seasonNumber, String seasonName) {
      if (!Seasons.isEnabled("season_intro")) {
         src.sendFailure(Component.literal("Not active this season."));
         return 0;
      }
      MinecraftServer server = src.getServer();
      if (running) {
         src.sendFailure(Component.literal("A season start is already running. Use /peco season start cancel."));
         return 0;
      } else {
         running = true;
         number = seasonNumber;
         name = seasonName;
         SeasonStart.Data d = data(server);
         d.number = seasonNumber;
         d.name = seasonName;
         d.setDirty();
         startTick = server.getTickCount();
         double[] delays = timing();
         stepTicks = new long[delays.length];
         long t = startTick;

         for (int i = 0; i < delays.length; i++) {
            t += Math.round(delays[i] * 20.0);
            stepTicks[i] = t;
         }

         nextStep = 0;
         FROZEN.clear();

         for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            freeze(p);
            darkness(p, 120);
         }

         src.sendSuccess(() -> Component.literal("Season " + seasonNumber + " \"" + seasonName + "\": the Watchers begin."), true);
         return 1;
      }
   }

   private static void finish(MinecraftServer server, boolean cancelled) {
      if (running) {
         running = false;
         FROZEN.clear();
         if (!cancelled) {
            Meteor.drop(server, null);
         }

         if (cancelled) {
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
               p.removeEffect(MobEffects.DARKNESS);
            }
         }
      }
   }

   private static int list(CommandSourceStack src) {
      String active = Seasons.activeId();
      for (Seasons.Preset p : Seasons.allPresets().values()) {
         boolean isActive = p.id().equals(active);
         src.sendSuccess(
            () -> Component.literal((isActive ? "* " : "  ") + p.id() + " - " + p.name())
               .withStyle(isActive ? ChatFormatting.GREEN : ChatFormatting.GRAY),
            false
         );
      }
      return Seasons.allPresets().size();
   }

   private static int preview(CommandSourceStack src, String id) {
      Seasons.Preset target = Seasons.allPresets().get(id);
      if (target == null) {
         src.sendFailure(Component.literal("No season preset named '" + id + "'. Use /peco season list."));
         return 0;
      }
      Seasons.Preset active = Seasons.active();
      src.sendSuccess(() -> Component.literal("Preview of '" + target.name() + "' vs active ('" + active.name() + "'):"), false);

      Set<String> turningOn = new java.util.LinkedHashSet<>(target.features());
      turningOn.removeAll(active.features());
      Set<String> turningOff = new java.util.LinkedHashSet<>(active.features());
      turningOff.removeAll(target.features());
      src.sendSuccess(() -> Component.literal("  Turning on: " + (turningOn.isEmpty() ? "(none)" : String.join(", ", turningOn))).withStyle(ChatFormatting.GREEN), false);
      src.sendSuccess(() -> Component.literal("  Turning off: " + (turningOff.isEmpty() ? "(none)" : String.join(", ", turningOff))).withStyle(ChatFormatting.RED), false);
      src.sendSuccess(() -> Component.literal("  Powers: " + String.join(", ", target.powers())), false);
      src.sendSuccess(() -> Component.literal("  Tasks: " + String.join(", ", target.tasks())), false);
      src.sendSuccess(() -> Component.literal("  Lives: " + target.lives()), false);
      return 1;
   }

   private static int select(CommandSourceStack src, String id) {
      Seasons.Preset p = Seasons.allPresets().get(id);
      if (p == null) {
         src.sendFailure(Component.literal("No season preset named '" + id + "'. Use /peco season list."));
         return 0;
      }
      String err = Seasons.validate(p);
      if (err != null) {
         src.sendFailure(Component.literal("Can't select '" + id + "': " + err));
         return 0;
      }
      if (Session.running()) {
         src.sendFailure(Component.literal("A session is running. Seasons can only be switched between sessions."));
         return 0;
      }
      src.sendSuccess(
         () -> Component.literal("Switch active season to '" + p.name() + "'? ")
            .append(
               Component.literal("[Confirm]")
                  .withStyle(s -> s.withColor(ChatFormatting.GREEN).withBold(true).withClickEvent(new RunCommand("/peco season __confirm " + id)))
            ),
         false
      );
      return 1;
   }

   private static int confirm(CommandSourceStack src, String id) {
      return Seasons.select(src, id);
   }

   private static int reload(CommandSourceStack src) {
      Seasons.reload(src);
      return 1;
   }

   private static int startWithPreset(CommandSourceStack src, int seasonNumber, String seasonName, String presetArg) {
      String id = presetArg.startsWith("preset:") ? presetArg.substring("preset:".length()) : null;
      if (id == null || id.isEmpty()) {
         src.sendFailure(Component.literal("Expected an argument like preset:season2, got '" + presetArg + "'."));
         return 0;
      }
      if (Seasons.select(src, id) == 0) {
         return 0;
      }
      return start(src, seasonNumber, seasonName);
   }

   public static void register() {
      CommandRegistrationCallback.EVENT
         .register(
            (CommandRegistrationCallback)(dispatcher, ctx, selection) -> dispatcher.register(
               (LiteralArgumentBuilder)Commands.literal("peco")
                  .then(
                     ((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal("season").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)))
                           .then(
                              ((LiteralArgumentBuilder)Commands.literal("start").then(Commands.literal("cancel").executes(c -> {
                                    if (!running) {
                                       ((CommandSourceStack)c.getSource()).sendFailure(Component.literal("No season start is running."));
                                       return 0;
                                    } else {
                                       finish(((CommandSourceStack)c.getSource()).getServer(), true);
                                       ((CommandSourceStack)c.getSource()).sendSuccess(() -> Component.literal("Season start cancelled."), true);
                                       return 1;
                                    }
                                 })))
                                 .then(
                                    Commands.argument("seasonNumber", IntegerArgumentType.integer(1))
                                       .then(
                                          ((RequiredArgumentBuilder)Commands.argument("seasonName", StringArgumentType.string()))
                                             .executes(
                                                c -> start(
                                                   (CommandSourceStack)c.getSource(),
                                                   IntegerArgumentType.getInteger(c, "seasonNumber"),
                                                   StringArgumentType.getString(c, "seasonName")
                                                )
                                             )
                                             .then(
                                                Commands.argument("presetArg", StringArgumentType.string())
                                                   .executes(
                                                      c -> startWithPreset(
                                                         (CommandSourceStack)c.getSource(),
                                                         IntegerArgumentType.getInteger(c, "seasonNumber"),
                                                         StringArgumentType.getString(c, "seasonName"),
                                                         StringArgumentType.getString(c, "presetArg")
                                                      )
                                                   )
                                             )
                                       )
                                 )
                           ))
                        .then(
                           Commands.literal("info")
                              .executes(
                                 c -> {
                                    SeasonStart.Data d = data(((CommandSourceStack)c.getSource()).getServer());
                                    ((CommandSourceStack)c.getSource())
                                       .sendSuccess(
                                          () -> Component.literal(d.number <= 0 ? "No season has been started yet." : "Season " + d.number + ": " + d.name),
                                          false
                                       );
                                    Seasons.Preset active = Seasons.active();
                                    ((CommandSourceStack)c.getSource())
                                       .sendSuccess(
                                          () -> Component.literal(
                                             "Active preset: " + active.id() + " (" + active.name() + ") - features: " + String.join(", ", active.features())
                                          ),
                                          false
                                       );
                                    return 1;
                                 }
                              )
                        )
                        .then(Commands.literal("list").executes(c -> list((CommandSourceStack)c.getSource())))
                        .then(
                           Commands.literal("preview")
                              .then(
                                 Commands.argument("id", StringArgumentType.word())
                                    .suggests((c, b) -> SharedSuggestionProvider.suggest(Seasons.allPresets().keySet(), b))
                                    .executes(c -> preview((CommandSourceStack)c.getSource(), StringArgumentType.getString(c, "id")))
                              )
                        )
                        .then(
                           Commands.literal("select")
                              .then(
                                 Commands.argument("id", StringArgumentType.word())
                                    .suggests((c, b) -> SharedSuggestionProvider.suggest(Seasons.allPresets().keySet(), b))
                                    .executes(c -> select((CommandSourceStack)c.getSource(), StringArgumentType.getString(c, "id")))
                              )
                        )
                        .then(
                           Commands.literal("__confirm")
                              .then(
                                 Commands.argument("id", StringArgumentType.word())
                                    .executes(c -> confirm((CommandSourceStack)c.getSource(), StringArgumentType.getString(c, "id")))
                              )
                        )
                        .then(Commands.literal("reload").executes(c -> reload((CommandSourceStack)c.getSource())))
                  )
            )
         );
      ServerTickEvents.END_SERVER_TICK.register((EndTick)server -> {
         if (running) {
            long now = server.getTickCount();

            while (running && nextStep < stepTicks.length && now >= stepTicks[nextStep]) {
               play(server, nextStep++);
            }

            if (running) {
               for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                  Vec3 at = FROZEN.get(p.getUUID());
                  if (at == null) {
                     freeze(p);
                  } else if (p.position().distanceToSqr(at) > 4.0E-4) {
                     p.connection.teleport(new PositionMoveRotation(at, Vec3.ZERO, 0.0F, 0.0F), Set.of(Relative.Y_ROT, Relative.X_ROT));
                  }
               }
            }
         }
      });
      ServerPlayConnectionEvents.JOIN.register((Join)(handler, sender, server) -> {
         if (running) {
            ServerPlayer p = handler.getPlayer();
            freeze(p);
            long left = startTick + 120L - server.getTickCount();
            if (left > 0L) {
               darkness(p, (int)left);
            }
         }
      });
      PlayerBlockBreakEvents.BEFORE.register((Before)(level, player, pos, state, be) -> !frozen(player));
      AttackBlockCallback.EVENT
         .register(
            (AttackBlockCallback)(player, level, hand, pos, dir) -> (InteractionResult)(frozen(player) ? InteractionResult.FAIL : InteractionResult.PASS)
         );
      AttackEntityCallback.EVENT
         .register(
            (AttackEntityCallback)(player, level, hand, entity, hit) -> (InteractionResult)(frozen(player) ? InteractionResult.FAIL : InteractionResult.PASS)
         );
      UseBlockCallback.EVENT
         .register((UseBlockCallback)(player, level, hand, hit) -> (InteractionResult)(frozen(player) ? InteractionResult.FAIL : InteractionResult.PASS));
      UseItemCallback.EVENT
         .register((UseItemCallback)(player, level, hand) -> (InteractionResult)(frozen(player) ? InteractionResult.FAIL : InteractionResult.PASS));
      UseEntityCallback.EVENT
         .register(
            (UseEntityCallback)(player, level, hand, entity, hit) -> (InteractionResult)(frozen(player) ? InteractionResult.FAIL : InteractionResult.PASS)
         );
      ServerLivingEntityEvents.ALLOW_DAMAGE.register((AllowDamage)(entity, source, amount) -> !frozen(entity));
   }

   public static final class Data extends SavedData {
      int number;
      String name = "";
   }
}
