package com.deathdimension;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ClientboundStopSoundPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.Vec3;

/**
 * The season finale: one command turns the current session into the last one. A dramatic opening, a few rule changes
 * (statue closed, Boogeyman off, everyone's task becomes "Win {season}."), and then the winner ceremony takes over.
 * See docs/tasks/finale.md.
 */
public final class Finale {
   public static final String FEATURE = "finale";
   private static final Random RNG = new Random();
   private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

   /** Settings from config/pecolife/finale.json, overridable with /finale start key:value. */
   public static final class Settings {
      public boolean statueClosed = true;
      public boolean boogeymanOff = true;
      /** Sound event to loop quietly; "none" turns it off. */
      public String music = "pecolife:music.inbetween";
      /** How often the track is restarted (its length, roughly). */
      public int musicSeconds = 180;

      Settings copy() {
         Settings s = new Settings();
         s.statueClosed = statueClosed;
         s.boogeymanOff = boogeymanOff;
         s.music = music;
         s.musicSeconds = musicSeconds;
         return s;
      }
   }

   public static final class Data extends SavedData {
      boolean active;
      boolean openingDone;
      long startedAt;
      int initial;
      Settings settings = new Settings();
   }

   private static final Codec<Data> CODEC = RecordCodecBuilder.create(
      i -> i.group(
            Codec.BOOL.optionalFieldOf("active", false).forGetter(d -> d.active),
            Codec.BOOL.optionalFieldOf("opening_done", false).forGetter(d -> d.openingDone),
            Codec.LONG.optionalFieldOf("started_at", 0L).forGetter(d -> d.startedAt),
            Codec.INT.optionalFieldOf("initial", 0).forGetter(d -> d.initial),
            Codec.BOOL.optionalFieldOf("statue_closed", true).forGetter(d -> d.settings.statueClosed),
            Codec.BOOL.optionalFieldOf("boogeyman_off", true).forGetter(d -> d.settings.boogeymanOff),
            Codec.STRING.optionalFieldOf("music", "pecolife:music.inbetween").forGetter(d -> d.settings.music),
            Codec.INT.optionalFieldOf("music_seconds", 180).forGetter(d -> d.settings.musicSeconds)
         )
         .apply(i, (a, od, st, in, sc, bo, mu, ms) -> {
            Data d = new Data();
            d.active = a;
            d.openingDone = od;
            d.startedAt = st;
            d.initial = in;
            d.settings.statueClosed = sc;
            d.settings.boogeymanOff = bo;
            d.settings.music = mu;
            d.settings.musicSeconds = ms;
            return d;
         })
   );
   private static final SavedDataType<Data> TYPE = new SavedDataType(DeathDimension.id("finale"), Data::new, CODEC, null);

   // ---- runtime
   private static boolean on;
   private static Settings live = new Settings();
   private static boolean opening;
   private static long gt;
   private static long musicNext;
   private static final List<Object[]> SCHED = new ArrayList<>();
   private static final Map<UUID, Vec3> ANCHOR = new HashMap<>();
   private static ServerBossEvent bar;

   private Finale() {
   }

   static Data data(MinecraftServer server) {
      return (Data)server.overworld().getDataStorage().computeIfAbsent(TYPE);
   }

   public static boolean active() {
      return on;
   }

   static boolean openingRunning() {
      return opening;
   }

   public static boolean statueClosed() {
      return on && live.statueClosed;
   }

   public static boolean boogeymanOff() {
      return on && live.boogeymanOff;
   }

   // ------------------------------------------------------------------ config

   private static Path configFile() {
      return FabricLoader.getInstance().getConfigDir().resolve("pecolife").resolve("finale.json");
   }

   private static Settings loadConfig() {
      Path f = configFile();
      try {
         if (Files.exists(f)) {
            Settings s = GSON.fromJson(Files.readString(f), Settings.class);
            if (s != null) {
               if (s.music == null) {
                  s.music = "none";
               }
               return s;
            }
         } else {
            Files.createDirectories(f.getParent());
            Files.writeString(f, GSON.toJson(new Settings()));
         }
      } catch (IOException | RuntimeException e) {
         DeathDimension.LOGGER.warn("Could not read {}: {}", f, e.toString());
      }
      return new Settings();
   }

   /** Applies "key:value" options on top of the config. Returns an error message or null. */
   private static String applyOptions(Settings s, String options) {
      if (options == null || options.isBlank()) {
         return null;
      }
      for (String tok : options.trim().split("\\s+")) {
         int c = tok.indexOf(':');
         if (c <= 0 || c == tok.length() - 1) {
            return "Options look like key:value (got '" + tok + "').";
         }
         String k = tok.substring(0, c);
         String v = tok.substring(c + 1);
         switch (k) {
            case "statueClosed" -> s.statueClosed = Boolean.parseBoolean(v);
            case "boogeymanOff" -> s.boogeymanOff = Boolean.parseBoolean(v);
            case "music" -> s.music = v;
            case "musicSeconds" -> {
               try {
                  s.musicSeconds = Math.max(10, Integer.parseInt(v));
               } catch (NumberFormatException e) {
                  return "musicSeconds must be a number.";
               }
            }
            default -> {
               return "Unknown option '" + k + "'. Known: statueClosed, boogeymanOff, music, musicSeconds.";
            }
         }
      }
      return null;
   }

   private static String describe(Settings s) {
      return "statueClosed:" + s.statueClosed + " boogeymanOff:" + s.boogeymanOff + " music:" + s.music + " musicSeconds:" + s.musicSeconds;
   }

   // ------------------------------------------------------------------ text helpers

   private static String line(String key, String fallback) {
      List<String> l = Watchers.lines().get(key);
      return l == null || l.isEmpty() ? fallback : l.get(RNG.nextInt(l.size()));
   }

   private static String fill(MinecraftServer server, String s, int alive, String player) {
      SeasonStart.Data sd = SeasonStart.data(server);
      return s.replace("{alive}", String.valueOf(alive)).replace("{number}", String.valueOf(sd.number)).replace("{name}", sd.name).replace("{player}", player);
   }

   private static void say(MinecraftServer server, String key, String fallback, int alive) {
      server.getPlayerList().broadcastSystemMessage(Watchers.chat(fill(server, line(key, fallback), alive, "")), false);
   }

   private static void ops(MinecraftServer server, String msg) {
      DeathDimension.LOGGER.info("[Finale] {}", msg);
      for (ServerPlayer p : server.getPlayerList().getPlayers()) {
         if (Commands.hasPermission(Commands.LEVEL_GAMEMASTERS).test(p.createCommandSourceStack())) {
            p.sendSystemMessage(Component.literal("[Finale] " + msg).withStyle(ChatFormatting.DARK_GRAY));
         }
      }
   }

   private static void sound(MinecraftServer server, SoundEvent ev, float vol, float pitch) {
      for (ServerPlayer p : server.getPlayerList().getPlayers()) {
         p.connection.send(new ClientboundSoundPacket(Holder.direct(ev), SoundSource.MASTER, p.getX(), p.getY(), p.getZ(), vol, pitch, RNG.nextLong()));
      }
   }

   // ------------------------------------------------------------------ start / stop

   private static String canStart(MinecraftServer server) {
      if (!Seasons.isEnabled(FEATURE)) {
         return "Not active this season";
      }
      if (on) {
         return "The finale is already running.";
      }
      if (!Session.running()) {
         return "The finale can only start while a session is running.";
      }
      if (Winner.ceremonyBusy()) {
         return "The winner ceremony is already underway.";
      }
      if (Winner.aliveList(server).size() < 2) {
         return "At least 2 players need lives left.";
      }
      return null;
   }

   private static int askStart(CommandSourceStack src, String options) {
      MinecraftServer server = src.getServer();
      String err = canStart(server);
      if (err == null) {
         Settings s = loadConfig();
         err = applyOptions(s, options);
         if (err == null) {
            String cmd = "/peco finale confirm" + (options == null || options.isBlank() ? "" : " " + options.trim());
            MutableComponent msg = Component.literal("Start the season finale? Settings: " + describe(s) + "  ").withStyle(ChatFormatting.GOLD);
            msg.append(
               Component.literal("[Begin the finale]")
                  .withStyle(st -> st.withColor(ChatFormatting.DARK_RED).withBold(true).withClickEvent(new ClickEvent.RunCommand(cmd)))
            );
            src.sendSuccess(() -> msg, false);
            return 1;
         }
      }
      src.sendFailure(Component.literal(err));
      return 0;
   }

   private static int confirmStart(CommandSourceStack src, String options) {
      MinecraftServer server = src.getServer();
      String err = canStart(server);
      Settings s = loadConfig();
      if (err == null) {
         err = applyOptions(s, options);
      }
      if (err != null) {
         src.sendFailure(Component.literal(err));
         return 0;
      }
      begin(server, s);
      return 1;
   }

   private static void makeBar(MinecraftServer server) {
      if (bar != null) {
         bar.removeAllPlayers();
      }
      bar = new ServerBossEvent(UUID.randomUUID(), Component.literal("THE FINALE"), BossEvent.BossBarColor.YELLOW, BossEvent.BossBarOverlay.PROGRESS);
      for (ServerPlayer p : server.getPlayerList().getPlayers()) {
         bar.addPlayer(p);
      }
      updateBar(server);
   }

   private static void updateBar(MinecraftServer server) {
      if (bar == null) {
         return;
      }
      int alive = Winner.aliveList(server).size();
      int initial = Math.max(data(server).initial, alive);
      float ratio = initial <= 0 ? 0.0F : Math.min(1.0F, alive / (float)initial);
      bar.setName(Component.literal("THE FINALE · " + alive + (alive == 1 ? " heart remains" : " hearts remain")).withStyle(ChatFormatting.BOLD));
      bar.setProgress(ratio);
      bar.setColor(ratio > 0.75F ? BossEvent.BossBarColor.YELLOW : (ratio > 0.4F ? BossEvent.BossBarColor.PINK : BossEvent.BossBarColor.RED));
      for (ServerPlayer p : server.getPlayerList().getPlayers()) {
         bar.addPlayer(p);
      }
   }

   private static void begin(MinecraftServer server, Settings s) {
      Data d = data(server);
      d.active = true;
      d.openingDone = false;
      d.startedAt = System.currentTimeMillis();
      d.settings = s.copy();
      d.initial = Winner.aliveList(server).size();
      d.setDirty();
      on = true;
      live = s.copy();
      TaskSystem.finaleSeasonName = SeasonStart.data(server).name;

      // Boogeyman off: any current one is quietly cured, no penalty. Anyone in the Judgement (or at the statue) is let out now.
      if (live.boogeymanOff) {
         Boogey.cancel(server);
      }
      for (ServerPlayer p : server.getPlayerList().getPlayers()) {
         if (p.level().dimension() == FailRealm.KEY) {
            Watchers.leave(p);
            DeathDimension.returnToSpawn(p);
         } else if (live.statueClosed && p.level().dimension() == DeathDimension.REALM) {
            DeathDimension.returnToSpawn(p);
         }
      }
      makeBar(server);
      ops(server, "Finale started (" + describe(live) + ").");
      startOpening(server, d.initial);
   }

   private static void startOpening(MinecraftServer server, int alive) {
      opening = true;
      SCHED.clear();
      ANCHOR.clear();
      for (ServerPlayer p : server.getPlayerList().getPlayers()) {
         ANCHOR.put(p.getUUID(), p.position());
      }
      double[] def = {0, 3, 3, 4, 4, 4, 3, 3, 2};
      double[] tm = def;
      List<String> t = Watchers.lines().get("finale_timing");
      if (t != null && t.size() >= def.length) {
         try {
            tm = new double[def.length];
            for (int i = 0; i < tm.length; i++) {
               tm[i] = Double.parseDouble(t.get(i));
            }
         } catch (NumberFormatException e) {
            tm = def;
         }
      }
      long[] at = new long[tm.length];
      long acc = gt + 1;
      for (int i = 0; i < tm.length; i++) {
         acc += Math.round(tm[i] * 20);
         at[i] = acc;
      }
      sched(at[0], () -> {
         for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 100, 0, false, false));
         }
         sound(server, SoundEvents.END_PORTAL_SPAWN, 1.0F, 0.5F);
      });
      sched(at[1], () -> say(server, "finale_dots", "…", alive));
      sched(at[2], () -> say(server, "finale_gather", "This is the last time we will gather you.", alive));
      sched(at[3], () -> say(server, "finale_hearts", "{alive} hearts still beat. Soon there will be one.", Winner.aliveList(server).size()));
      sched(at[4], () -> say(server, "finale_nogifts", "No more gifts. No more mercy.", alive));
      sched(at[5], () -> say(server, "finale_run", "Run, or fight. We will be watching.", alive));
      sched(at[6], () -> {
         SeasonStart.Data sd = SeasonStart.data(server);
         for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            p.connection.send(new ClientboundSetTitlesAnimationPacket(10, 80, 20));
            p.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal("Season " + sd.number + ": " + sd.name).withStyle(ChatFormatting.GRAY)));
            p.connection.send(new ClientboundSetTitleTextPacket(Component.literal("THE FINALE").withStyle(new ChatFormatting[]{ChatFormatting.DARK_RED, ChatFormatting.BOLD})));
         }
         sound(server, SoundEvents.WITHER_SPAWN, 0.3F, 0.7F);
      });
      sched(at[7], () -> {
         UUID peco = Watchers.data(server).owner;
         if (peco != null && Winner.aliveList(server).contains(peco)) {
            server.getPlayerList().broadcastSystemMessage(Watchers.peco(line("finale_peco", "Whatever happens… it was good playing with you.")), false);
         }
      });
      sched(at[8], () -> {
         opening = false;
         ANCHOR.clear();
         for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            Freeze.release(p);
         }
         Data d = data(server);
         d.openingDone = true;
         d.setDirty();
         for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            giveTaskIfAlive(server, p);
         }
         musicNext = gt;
      });
   }

   private static void sched(long at, Runnable r) {
      SCHED.add(new Object[]{at, r});
   }

   private static void giveTaskIfAlive(MinecraftServer server, ServerPlayer p) {
      if (p.isAlive() && Lives.get(p) > 0 && p.gameMode.getGameModeForPlayer() != GameType.SPECTATOR && !Gallery.isInside(p)
         && !TaskSystem.hasFinaleTask(server, p.getUUID())) {
         TaskSystem.giveFinaleTask(server, p);
      }
   }

   /** Ends the finale: statue reopens, Boogeyman is allowed again, music and bossbar go. */
   private static void end(MinecraftServer server, boolean cancelled) {
      Data d = data(server);
      d.active = false;
      d.openingDone = false;
      d.setDirty();
      on = false;
      opening = false;
      SCHED.clear();
      ANCHOR.clear();
      for (ServerPlayer p : server.getPlayerList().getPlayers()) {
         Freeze.release(p);
      }
      stopMusic(server);
      if (bar != null) {
         bar.removeAllPlayers();
         bar = null;
      }
      TaskSystem.removeFinaleTasks(server);
      ops(server, cancelled ? "Finale cancelled. Normal rules restored." : "Finale over. Statue and Boogeyman restored.");
   }

   // ------------------------------------------------------------------ Winner / Lives hooks

   static void onEliminated(MinecraftServer server, ServerPlayer p) {
      if (!on) {
         return;
      }
      TaskSystem.finishFinaleTask(server, p, null);
      int alive = Winner.aliveList(server).size();
      server.getPlayerList().broadcastSystemMessage(Watchers.chat(fill(server, line("finale_fallen", "{player} has fallen. {alive} remain."), alive, p.getGameProfile().name())), false);
      updateBar(server);
   }

   static void onCeremonyStart(MinecraftServer server, ServerPlayer winner) {
      if (on) {
         TaskSystem.finishFinaleTask(server, winner, line("finale_reveal", "You did what we asked. Now see what it costs."));
      }
   }

   static void onCeremonyDone(MinecraftServer server) {
      if (on) {
         end(server, false);
      }
   }

   // ------------------------------------------------------------------ music

   private static Identifier musicId() {
      String m = live.music;
      if (m == null || m.isBlank() || m.equalsIgnoreCase("none")) {
         return null;
      }
      try {
         return Identifier.parse(m);
      } catch (RuntimeException e) {
         return null;
      }
   }

   private static void playMusic(MinecraftServer server) {
      Identifier id = musicId();
      if (id == null) {
         return;
      }
      SoundEvent ev = SoundEvent.createVariableRangeEvent(id);
      for (ServerPlayer p : server.getPlayerList().getPlayers()) {
         p.connection.send(new ClientboundStopSoundPacket(id, SoundSource.MUSIC));
         p.connection.send(new ClientboundSoundPacket(Holder.direct(ev), SoundSource.MUSIC, p.getX(), p.getY(), p.getZ(), 0.35F, 1.0F, RNG.nextLong()));
      }
   }

   private static void stopMusic(MinecraftServer server) {
      Identifier id = musicId();
      if (id != null) {
         for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            p.connection.send(new ClientboundStopSoundPacket(id, SoundSource.MUSIC));
         }
      }
   }

   // ------------------------------------------------------------------ tick

   private static boolean frozen(Object e) {
      return opening && e instanceof ServerPlayer;
   }

   private static void tick(MinecraftServer server) {
      gt++;
      if (!on) {
         return;
      }
      if (!Seasons.isEnabled(FEATURE)) {
         return;
      }
      if (opening) {
         List<Runnable> due = new ArrayList<>();
         Iterator<Object[]> it = SCHED.iterator();
         while (it.hasNext()) {
            Object[] s = it.next();
            if (gt >= (Long)s[0]) {
               due.add((Runnable)s[1]);
               it.remove();
            }
         }
         for (Runnable r : due) {
            r.run();
         }
         for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (ANCHOR.containsKey(p.getUUID())) {
               Freeze.apply(p);
            }
         }
      }
      if (gt % 20 == 0) {
         updateBar(server);
      }
      if (data(server).openingDone && musicId() != null && gt >= musicNext) {
         musicNext = gt + Math.max(10, live.musicSeconds) * 20L;
         playMusic(server);
      }
   }

   // ------------------------------------------------------------------ commands

   private static boolean gate(CommandSourceStack src) {
      if (!Seasons.isEnabled(FEATURE)) {
         src.sendFailure(Component.literal("Not active this season"));
         return false;
      }
      return true;
   }

   private static int stop(CommandSourceStack src) {
      if (!gate(src)) {
         return 0;
      }
      if (!on) {
         src.sendFailure(Component.literal("No finale is running."));
         return 0;
      }
      end(src.getServer(), true);
      src.sendSuccess(() -> Component.literal("Finale cancelled."), true);
      return 1;
   }

   private static int status(CommandSourceStack src) {
      if (!gate(src)) {
         return 0;
      }
      MinecraftServer server = src.getServer();
      if (!on) {
         src.sendSuccess(() -> Component.literal("No finale is running."), false);
         return 1;
      }
      List<UUID> alive = Winner.aliveList(server);
      List<String> names = new ArrayList<>();
      for (UUID id : alive) {
         ServerPlayer p = server.getPlayerList().getPlayer(id);
         names.add(p != null ? p.getGameProfile().name() : id + " (offline)");
      }
      long secs = Math.max(0, (System.currentTimeMillis() - data(server).startedAt) / 1000L);
      src.sendSuccess(() -> Component.literal("Finale: " + alive.size() + " alive: " + String.join(", ", names)), false);
      src.sendSuccess(() -> Component.literal("Running for " + Session.format((int)secs) + (opening ? " (opening sequence playing)" : "")), false);
      src.sendSuccess(
         () -> Component.literal(
            "Rules: statue " + (live.statueClosed ? "closed" : "open") + ", Boogeyman " + (live.boogeymanOff ? "off" : "on")
               + ", border unchanged, wildcards/snails running, music " + live.music
         ),
         false
      );
      return 1;
   }

   private static int settings(CommandSourceStack src) {
      if (!gate(src)) {
         return 0;
      }
      Settings s = on ? live : loadConfig();
      src.sendSuccess(() -> Component.literal((on ? "Finale settings in use: " : "Finale settings (config/pecolife/finale.json): ") + describe(s)), false);
      return 1;
   }

   // ------------------------------------------------------------------ registration

   public static void register() {
      ServerLifecycleEvents.SERVER_STARTED.register(server -> {
         gt = 0;
         opening = false;
         SCHED.clear();
         ANCHOR.clear();
         bar = null;
         Data d = data(server);
         on = d.active;
         live = d.settings.copy();
         if (on) {
            // Resume without replaying the opening.
            d.openingDone = true;
            d.setDirty();
            TaskSystem.finaleSeasonName = SeasonStart.data(server).name;
            makeBar(server);
            musicNext = 0;
            DeathDimension.LOGGER.info("[Finale] Resumed after restart.");
         }
      });
      ServerTickEvents.END_SERVER_TICK.register(Finale::tick);
      ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
         ServerPlayer p = handler.getPlayer();
         if (on) {
            if (bar != null) {
               bar.addPlayer(p);
            }
            if (opening) {
               ANCHOR.put(p.getUUID(), p.position());
            } else {
               giveTaskIfAlive(server, p);
            }
         }
      });
      ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
         ANCHOR.remove(handler.getPlayer().getUUID());
         Freeze.release(handler.getPlayer());
         if (bar != null) {
            bar.removePlayer(handler.getPlayer());
         }
      });
      ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> !frozen(entity));
      PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, be) -> !frozen(player));
      AttackBlockCallback.EVENT.register((player, level, hand, pos, dir) -> frozen(player) ? InteractionResult.FAIL : InteractionResult.PASS);
      AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> frozen(player) ? InteractionResult.FAIL : InteractionResult.PASS);
      UseBlockCallback.EVENT.register((player, level, hand, hit) -> frozen(player) ? InteractionResult.FAIL : InteractionResult.PASS);
      UseItemCallback.EVENT.register((player, level, hand) -> frozen(player) ? InteractionResult.FAIL : InteractionResult.PASS);
      UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> frozen(player) ? InteractionResult.FAIL : InteractionResult.PASS);
      CommandRegistrationCallback.EVENT.register((dispatcher, ctx, sel) -> dispatcher.register(
         Commands.literal("peco").then(
            Commands.literal("finale")
               .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
               .then(
                  Commands.literal("start")
                     .executes(c -> gate(c.getSource()) ? askStart(c.getSource(), "") : 0)
                     .then(Commands.argument("options", StringArgumentType.greedyString()).executes(c -> gate(c.getSource()) ? askStart(c.getSource(), StringArgumentType.getString(c, "options")) : 0))
               )
               .then(
                  Commands.literal("confirm")
                     .executes(c -> gate(c.getSource()) ? confirmStart(c.getSource(), "") : 0)
                     .then(Commands.argument("options", StringArgumentType.greedyString()).executes(c -> gate(c.getSource()) ? confirmStart(c.getSource(), StringArgumentType.getString(c, "options")) : 0))
               )
               .then(Commands.literal("stop").executes(c -> stop(c.getSource())))
               .then(Commands.literal("status").executes(c -> status(c.getSource())))
               .then(Commands.literal("settings").executes(c -> settings(c.getSource())))
         )
      ));
   }
}
