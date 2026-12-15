package com.deathdimension;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.ServerStarted;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

public final class Watchers {
   public static final int LOCK_TICKS = 2400;
   private static final int[] ARRIVAL_TICKS = new int[]{40, 100, 180};
   private static final Codec<Watchers.Data> CODEC = RecordCodecBuilder.create(
      i -> i.group(
            UUIDUtil.CODEC.listOf().optionalFieldOf("friends", List.of()).forGetter(d -> new ArrayList<>(d.friends)),
            Codec.INT.optionalFieldOf("interrupt_percent", 5).forGetter(d -> d.interruptPercent),
            UUIDUtil.CODEC.optionalFieldOf("owner").forGetter(d -> Optional.ofNullable(d.owner)),
            Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.INT).optionalFieldOf("slots", Map.of()).forGetter(d -> d.slots),
            Codec.STRING.optionalFieldOf("wc_active", "").forGetter(d -> d.wcActive),
            Codec.STRING.optionalFieldOf("wc_prev", "").forGetter(d -> d.wcPrev),
            Codec.BOOL.optionalFieldOf("wc_revenge", false).forGetter(d -> d.revenge)
         )
         .apply(i, (f, n, o, sl, wa, wp, rv) -> {
            Watchers.Data d = new Watchers.Data();
            d.friends.addAll(f);
            d.interruptPercent = n;
            d.owner = (UUID)o.orElse(null);
            d.slots.putAll(sl);
            d.wcActive = wa;
            d.wcPrev = wp;
            d.revenge = rv;
            return d;
         })
   );
   private static final SavedDataType<Watchers.Data> TYPE = new SavedDataType(DeathDimension.id("watchers"), Watchers.Data::new, CODEC, null);
   private static Map<String, List<String>> lines;
   private static final List<Object[]> LATER = new ArrayList<>();
   private static final Map<UUID, String> PENDING_LIFE = new HashMap<>();
   private static final Map<UUID, Watchers.State> STATES = new HashMap<>();
   private static final Random RNG = new Random();
   private static List<BlockPos> crying;

   static Watchers.Data data(MinecraftServer server) {
      return (Watchers.Data)server.overworld().getDataStorage().computeIfAbsent(TYPE);
   }

   public static boolean isFriend(ServerPlayer p) {
      return data(p.level().getServer()).friends.contains(p.getUUID());
   }

   public static int roomSlot(MinecraftServer server, UUID id) {
      Watchers.Data d = data(server);
      Integer slot = d.slots.get(id);
      if (slot == null) {
         slot = d.slots.size();
         d.slots.put(id, slot);
         d.setDirty();
      }

      return slot;
   }

   public static boolean isOwner(ServerPlayer p) {
      return p.getUUID().equals(data(p.level().getServer()).owner);
   }

   static Map<String, List<String>> lines() {
      if (lines == null) {
         try (Reader r = new InputStreamReader(Watchers.class.getResourceAsStream("/data/pecolife/watchers/lines.json"), StandardCharsets.UTF_8)) {
            lines = (Map<String, List<String>>)new Gson().fromJson(r, (new TypeToken<Map<String, List<String>>>() {}).getType());
         } catch (Exception var5) {
            DeathDimension.LOGGER.error("Could not load watchers/lines.json", var5);
            lines = new HashMap<>();
         }
      }

      return lines;
   }

   static MutableComponent chat(String line) {
      return Component.literal("The Watchers: ")
         .withStyle(new ChatFormatting[]{ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD})
         .append(Component.literal(line).withStyle(new ChatFormatting[]{ChatFormatting.LIGHT_PURPLE, ChatFormatting.ITALIC}));
   }

   static MutableComponent chatless(String line) {
      return Component.literal(line).withStyle(new ChatFormatting[]{ChatFormatting.LIGHT_PURPLE, ChatFormatting.ITALIC});
   }

   static void whisper(ServerPlayer p, String line) {
      Lore.send(p, Component.literal(line).withStyle(new ChatFormatting[]{ChatFormatting.LIGHT_PURPLE, ChatFormatting.ITALIC}));
   }

   static MutableComponent peco(String line) {
      return Component.literal("— P: " + line).withStyle(new ChatFormatting[]{ChatFormatting.GOLD, ChatFormatting.ITALIC});
   }

   static void sound(ServerPlayer p, Holder<SoundEvent> ev) {
      p.connection.send(new ClientboundSoundPacket(ev, SoundSource.AMBIENT, p.getX(), p.getY(), p.getZ(), 1.0F, 0.5F, RNG.nextLong()));
   }

   private static void title(ServerPlayer p, String title) {
      title(p, title, ChatFormatting.LIGHT_PURPLE);
   }

   static void title(ServerPlayer p, String title, ChatFormatting color) {
      p.connection.send(new ClientboundSetTitlesAnimationPacket(10, 60, 20));
      p.connection.send(new ClientboundSetTitleTextPacket(Component.literal(title).withStyle(new ChatFormatting[]{color, ChatFormatting.ITALIC})));
   }

   private static void later(MinecraftServer server, long ticks, UUID id, Consumer<ServerPlayer> action) {
      LATER.add(new Object[]{server.getTickCount() + ticks, id, action});
   }

   private static void pecoSay(ServerPlayer p, String category, boolean inChat) {
      if (!isOwner(p)) {
         if (isFriend(p) && RNG.nextInt(100) < 10) {
            category = "peco_friend";
         }

         List<String> all = lines().getOrDefault(category, List.of());
         if (!all.isEmpty()) {
            MutableComponent c = peco(all.get(RNG.nextInt(all.size())));
            if (inChat) {
               p.sendSystemMessage(c);
            } else {
               Lore.send(p, c);
            }
         }
      }
   }

   public static void lifeLost(ServerPlayer p, int left) {
      if (!Seasons.isEnabled("watcher_messages")) {
         return;
      }
      if (left == 1) {
         PENDING_LIFE.put(p.getUUID(), "peco_last_life");
      } else if (RNG.nextInt(100) < 20) {
         PENDING_LIFE.put(p.getUUID(), "peco_life_lost");
      }
   }

   public static void onRespawn(ServerPlayer p) {
      String cat = PENDING_LIFE.remove(p.getUUID());
      if (cat != null && Seasons.isEnabled("watcher_messages")) {
         later(p.level().getServer(), 100L, p.getUUID(), pl -> pecoSay(pl, cat, false));
      }
   }

   public static void sessionStart(MinecraftServer server) {
      if (!Seasons.isEnabled("watcher_messages")) {
         return;
      }
      for (ServerPlayer p : server.getPlayerList().getPlayers()) {
         pecoSay(p, "peco_session_start", true);
      }
   }

   public static void boogeymanChosen(ServerPlayer p) {
      if (!Seasons.isEnabled("watcher_messages")) {
         return;
      }
      later(p.level().getServer(), 100L, p.getUUID(), pl -> pecoSay(pl, "peco_boogeyman", false));
   }

   private static long now(ServerPlayer p) {
      return p.level().getServer().getTickCount();
   }

   private static void at(Watchers.State s, long tick, Runnable r) {
      s.scheduled.add(new Object[]{tick, r});
   }

   private static long waitDelay() {
      return 200 + RNG.nextInt(201);
   }

   private static String pick(Watchers.State s, String category) {
      List<String> all = lines().getOrDefault(category, List.of());
      if (all.isEmpty()) {
         return null;
      } else {
         Set<Integer> used = s.used.computeIfAbsent(category, k -> new HashSet<>());
         if (used.size() >= all.size()) {
            used.clear();
         }

         int i;
         do {
            i = RNG.nextInt(all.size());
         } while (used.contains(i));

         used.add(i);
         return all.get(i);
      }
   }

   public static void arrive(ServerPlayer p) {
      Watchers.State s = new Watchers.State();
      long t = now(p);
      s.arrived = t;
      s.traitor = isOwner(p);
      s.nextWait = t + ARRIVAL_TICKS[ARRIVAL_TICKS.length - 1] + waitDelay();
      STATES.put(p.getUUID(), s);
      if (!Seasons.isEnabled("watcher_messages")) {
         return;
      }
      List<String> arrival = lines().getOrDefault(s.traitor ? "peco_fail_arrival" : "arrival", List.of());

      for (int i = 0; i < arrival.size() && i < ARRIVAL_TICKS.length; i++) {
         String line = arrival.get(i);
         boolean first = i == 0;
         at(s, t + ARRIVAL_TICKS[i], () -> {
            whisper(p, line);
            if (first) {
               sound(p, SoundEvents.AMBIENT_CAVE);
            }
         });
      }
   }

   public static boolean released(ServerPlayer p) {
      Watchers.State s = STATES.get(p.getUUID());
      return s != null && s.released;
   }

   private static void release(ServerPlayer p, Watchers.State s) {
      s.released = true;
      if (!Seasons.isEnabled("watcher_messages")) {
         return;
      }
      String line = pick(s, s.traitor ? "peco_fail_release" : "release");
      if (line != null) {
         whisper(p, line);
      }

      title(p, "The way is open");
      sound(p, Holder.direct(SoundEvents.BEACON_ACTIVATE));
      if (!s.traitor) {
         later(p.level().getServer(), 60L, p.getUUID(), pl -> pecoSay(pl, "peco_release", false));
      }
   }

   private static void waiting(ServerPlayer p, Watchers.State s) {
      if (!Seasons.isEnabled("watcher_messages")) {
         return;
      }
      Watchers.Data d = data(p.level().getServer());
      if (s.traitor) {
         if (RNG.nextInt(4) != 0) {
            String l = pick(s, "peco_fail_waiting");
            if (l != null) {
               whisper(p, l);
            }
         }
      } else if (RNG.nextInt(100) < d.interruptPercent) {
         whisper(p, "We know what you are, Pec—");
         at(
            s,
            now(p) + 20L,
            () -> Lore.send(
               p, Component.literal("abcdef").withStyle(new ChatFormatting[]{ChatFormatting.LIGHT_PURPLE, ChatFormatting.ITALIC, ChatFormatting.OBFUSCATED})
            )
         );
      } else if (RNG.nextInt(4) != 0) {
         if (RNG.nextInt(100) < 10) {
            pecoSay(p, "peco_judgement", false);
         } else {
            boolean friend = d.friends.contains(p.getUUID()) && RNG.nextInt(100) < 40;
            String line = pick(s, friend ? "waiting_friend" : "waiting");
            if (line != null) {
               whisper(p, line);
            }
         }
      }
   }

   private static void cryingParticles(ServerLevel level, ServerPlayer viewer) {
      BlockPos o = FailRealm.originOf(level.getServer(), viewer.getUUID());
      if (crying == null) {
         crying = new ArrayList<>();

         for (int x = -1; x <= 12; x++) {
            for (int y = -1; y <= 8; y++) {
               for (int z = -1; z <= 7; z++) {
                  if (level.getBlockState(o.offset(x, y, z)).is(Blocks.CRYING_OBSIDIAN)) {
                     crying.add(new BlockPos(x, y, z));
                  }
               }
            }
         }
      }

      DustParticleOptions yellow = new DustParticleOptions(16768256, 1.0F);

      for (BlockPos bp : crying) {
         level.sendParticles(
            viewer, yellow, false, false, o.getX() + bp.getX() + 0.5, o.getY() + bp.getY() + 0.5, o.getZ() + bp.getZ() + 0.5, 3, 0.35, 0.35, 0.35, 0.0
         );
      }
   }

   private static void tick(MinecraftServer server) {
      long t = server.getTickCount();
      ServerLevel level = server.getLevel(FailRealm.KEY);
      if (level != null) {
         for (ServerPlayer p : level.players()) {
            if (p.isAlive() && !STATES.containsKey(p.getUUID()) && !Wildcards.isVisitor(p.getUUID())) {
               Watchers.State s = new Watchers.State();
               s.arrived = t;
               s.nextWait = t + waitDelay();
               STATES.put(p.getUUID(), s);
            }
         }
      }

      if (level != null && t % 4L == 0L) {
         for (Entry<UUID, Watchers.State> en : STATES.entrySet()) {
            if (en.getValue().released) {
               ServerPlayer vp = server.getPlayerList().getPlayer(en.getKey());
               if (vp != null && vp.level().dimension() == FailRealm.KEY) {
                  cryingParticles(level, vp);
               }
            }
         }
      }

      Iterator<Object[]> li = LATER.iterator();

      while (li.hasNext()) {
         Object[] a = li.next();
         if (t >= (Long)a[0]) {
            li.remove();
            ServerPlayer lp = server.getPlayerList().getPlayer((UUID)a[1]);
            if (lp != null) {
               Consumer<ServerPlayer> action = (Consumer<ServerPlayer>)a[2];
               action.accept(lp);
            }
         }
      }

      Iterator<Entry<UUID, Watchers.State>> si2 = STATES.entrySet().iterator();

      while (si2.hasNext()) {
         Entry<UUID, Watchers.State> e = si2.next();
         Watchers.State s = e.getValue();
         ServerPlayer px = server.getPlayerList().getPlayer(e.getKey());
         boolean gone = px == null || !px.isAlive() || px.level().dimension() != FailRealm.KEY && t - s.arrived > 40L;
         if (gone) {
            si2.remove();
         } else if (px.level().dimension() == FailRealm.KEY) {
            Iterator<Object[]> si = s.scheduled.iterator();

            while (si.hasNext()) {
               Object[] a = si.next();
               if (t >= (Long)a[0]) {
                  si.remove();
                  ((Runnable)a[1]).run();
               }
            }

            if (!s.released && t - s.arrived >= 2400L) {
               release(px, s);
            }

            if (t >= s.nextWait) {
               s.nextWait = t + waitDelay();
               waiting(px, s);
            }
         }
      }
   }

   public static void leave(ServerPlayer p) {
      STATES.remove(p.getUUID());
   }

   public static void failBroadcast(MinecraftServer server, ServerPlayer failed) {
      if (!Seasons.isEnabled("watcher_messages")) {
         return;
      }
      boolean traitor = isOwner(failed);
      List<String> all = lines().getOrDefault(traitor ? "peco_fail_broadcast" : "fail_broadcast", List.of());
      if (!all.isEmpty()) {
         String line = all.get(RNG.nextInt(all.size())).replace("{player}", failed.getScoreboardName());

         for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            whisper(p, line);
            if (traitor) {
               title(p, "THE TRAITOR RETURNS", ChatFormatting.DARK_RED);
               sound(p, Holder.direct(SoundEvents.WARDEN_EMERGE));
            }
         }
      }
   }

   public static void statue(ServerPlayer p) {
      if (!Seasons.isEnabled("watcher_messages")) {
         return;
      }
      if (!Wildcards.noGifts() && (p.level().getServer() == null || !AscensionDeal.noGiftsFor(p.level().getServer(), p))) {
         List<String> all = lines().getOrDefault(isFriend(p) ? "statue_friend" : "statue_normal", List.of());
         if (!all.isEmpty()) {
            Lore.send(p, peco(all.get(RNG.nextInt(all.size()))));
         }
      } else {
         Lore.send(p, peco(Wildcards.text("no_gifts_peco", "I'm sorry. They took them.")));
      }
   }

   public static void register() {
      ServerLifecycleEvents.SERVER_STARTED.register((ServerStarted)server -> {
         lines = null;
         lines();
         STATES.clear();
         crying = null;
         LATER.clear();
         PENDING_LIFE.clear();
      });
      ServerTickEvents.END_SERVER_TICK.register(Watchers::tick);
      CommandRegistrationCallback.EVENT
         .register(
            (CommandRegistrationCallback)(dispatcher, ctx, selection) -> dispatcher.register(
               (LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal(
                                 "peco"
                              )
                              .then(
                                 ((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal("friend")
                                             .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)))
                                          .then(Commands.literal("add").then(Commands.argument("player", EntityArgument.player()).executes(c -> {
                                             if (!Seasons.isEnabled("watcher_messages")) {
                                                ((CommandSourceStack)c.getSource()).sendFailure(Component.literal("Not active this season."));
                                                return 0;
                                             }
                                             ServerPlayer p = EntityArgument.getPlayer(c, "player");
                                             Watchers.Data d = data(((CommandSourceStack)c.getSource()).getServer());
                                             if (d.friends.add(p.getUUID())) {
                                                d.setDirty();
                                             }

                                             ((CommandSourceStack)c.getSource())
                                                .sendSuccess(() -> Component.literal("Added " + p.getScoreboardName() + " to the friend list."), true);
                                             return 1;
                                          }))))
                                       .then(
                                          Commands.literal("remove")
                                             .then(
                                                Commands.argument("player", EntityArgument.player())
                                                   .executes(
                                                      c -> {
                                                         if (!Seasons.isEnabled("watcher_messages")) {
                                                            ((CommandSourceStack)c.getSource()).sendFailure(Component.literal("Not active this season."));
                                                            return 0;
                                                         }
                                                         ServerPlayer p = EntityArgument.getPlayer(c, "player");
                                                         Watchers.Data d = data(((CommandSourceStack)c.getSource()).getServer());
                                                         if (d.friends.remove(p.getUUID())) {
                                                            d.setDirty();
                                                         }

                                                         ((CommandSourceStack)c.getSource())
                                                            .sendSuccess(
                                                               () -> Component.literal("Removed " + p.getScoreboardName() + " from the friend list."), true
                                                            );
                                                         return 1;
                                                      }
                                                   )
                                             )
                                       ))
                                    .then(
                                       Commands.literal("list")
                                          .executes(
                                             c -> {
                                                if (!Seasons.isEnabled("watcher_messages")) {
                                                   ((CommandSourceStack)c.getSource()).sendFailure(Component.literal("Not active this season."));
                                                   return 0;
                                                }
                                                MinecraftServer server = ((CommandSourceStack)c.getSource()).getServer();
                                                List<String> names = new ArrayList<>();

                                                for (UUID id : data(server).friends) {
                                                   ServerPlayer online = server.getPlayerList().getPlayer(id);
                                                   names.add(online != null ? online.getScoreboardName() : id.toString());
                                                }

                                                ((CommandSourceStack)c.getSource())
                                                   .sendSuccess(
                                                      () -> Component.literal(
                                                         names.isEmpty() ? "The friend list is empty." : "Friends: " + String.join(", ", names)
                                                      ),
                                                      false
                                                   );
                                                return names.size();
                                             }
                                          )
                                    )
                              ))
                           .then(
                              ((LiteralArgumentBuilder)Commands.literal("say").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)))
                                 .then(
                                    Commands.argument("targets", EntityArgument.players())
                                       .then(Commands.argument("text", StringArgumentType.greedyString()).executes(c -> {
                                          if (!Seasons.isEnabled("watcher_messages")) {
                                             ((CommandSourceStack)c.getSource()).sendFailure(Component.literal("Not active this season."));
                                             return 0;
                                          }
                                          String text = StringArgumentType.getString(c, "text");
                                          Collection<ServerPlayer> targets = EntityArgument.getPlayers(c, "targets");

                                          for (ServerPlayer p : targets) {
                                             p.sendSystemMessage(peco(text));
                                          }

                                          return targets.size();
                                       }))
                                 )
                           ))
                        .then(
                           ((LiteralArgumentBuilder)Commands.literal("whisper").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)))
                              .then(
                                 Commands.argument("targets", EntityArgument.players())
                                    .then(Commands.argument("text", StringArgumentType.greedyString()).executes(c -> {
                                       if (!Seasons.isEnabled("watcher_messages")) {
                                          ((CommandSourceStack)c.getSource()).sendFailure(Component.literal("Not active this season."));
                                          return 0;
                                       }
                                       String text = StringArgumentType.getString(c, "text");
                                       Collection<ServerPlayer> targets = EntityArgument.getPlayers(c, "targets");

                                       for (ServerPlayer p : targets) {
                                          Lore.send(p, peco(text));
                                       }

                                       return targets.size();
                                    }))
                              )
                        ))
                     .then(
                        ((LiteralArgumentBuilder)Commands.literal("owner").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)))
                           .then(Commands.literal("set").then(Commands.argument("player", EntityArgument.player()).executes(c -> {
                              if (!Seasons.isEnabled("watcher_messages")) {
                                 ((CommandSourceStack)c.getSource()).sendFailure(Component.literal("Not active this season."));
                                 return 0;
                              }
                              ServerPlayer p = EntityArgument.getPlayer(c, "player");
                              Watchers.Data d = data(((CommandSourceStack)c.getSource()).getServer());
                              d.owner = p.getUUID();
                              d.setDirty();
                              ((CommandSourceStack)c.getSource()).sendSuccess(() -> Component.literal(p.getScoreboardName() + " is now Peco."), true);
                              return 1;
                           })))
                     ))
                  .then(
                     ((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal("watchers")
                              .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)))
                           .then(
                              Commands.literal("say")
                                 .then(
                                    Commands.argument("targets", EntityArgument.players())
                                       .then(Commands.argument("text", StringArgumentType.greedyString()).executes(c -> {
                                          if (!Seasons.isEnabled("watcher_messages")) {
                                             ((CommandSourceStack)c.getSource()).sendFailure(Component.literal("Not active this season."));
                                             return 0;
                                          }
                                          String text = StringArgumentType.getString(c, "text");
                                          Collection<ServerPlayer> targets = EntityArgument.getPlayers(c, "targets");

                                          for (ServerPlayer p : targets) {
                                             whisper(p, text);
                                          }

                                          return targets.size();
                                       }))
                                 )
                           ))
                        .then(Commands.literal("interrupt").then(Commands.argument("percent", IntegerArgumentType.integer(0, 100)).executes(c -> {
                           if (!Seasons.isEnabled("watcher_messages")) {
                              ((CommandSourceStack)c.getSource()).sendFailure(Component.literal("Not active this season."));
                              return 0;
                           }
                           Watchers.Data d = data(((CommandSourceStack)c.getSource()).getServer());
                           d.interruptPercent = IntegerArgumentType.getInteger(c, "percent");
                           d.setDirty();
                           ((CommandSourceStack)c.getSource())
                              .sendSuccess(() -> Component.literal("Interrupted-message chance set to " + d.interruptPercent + "%."), true);
                           return 1;
                        })))
                  )
            )
         );
   }

   public static final class Data extends SavedData {
      final Set<UUID> friends = new LinkedHashSet<>();
      int interruptPercent = 5;
      UUID owner;
      String wcActive = "";
      String wcPrev = "";
      boolean revenge;
      final Map<UUID, Integer> slots = new HashMap<>();
   }

   private static final class State {
      long arrived;
      long nextWait;
      boolean released;
      boolean traitor;
      final Map<String, Set<Integer>> used = new HashMap<>();
      final List<Object[]> scheduled = new ArrayList<>();
   }
}
