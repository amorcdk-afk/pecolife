package com.deathdimension;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.ints.IntList;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.function.LongConsumer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.item.component.Fireworks;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The season winner ceremony. See docs/tasks/winner.md.
 *
 * Flow: one player left with lives -> 3 s settle -> hidden Final Watch timer -> either
 * Ending A (survived: trapped) or Ending B (died: freed; Peco: denied).
 */
public final class Winner {
   public static final String FEATURE = "winner_ceremony";
   private static final int IDLE = 0;
   private static final int PENDING = 1;
   private static final int WATCH = 2;
   private static final int CEREMONY = 3;
   private static final Random RNG = new Random();
   private static final double RING_RADIUS = 8.0;

   public record HallEntry(int season, String seasonName, String winnerName, UUID uuid, String date, String ending, boolean peco) {
      static final Codec<HallEntry> CODEC = RecordCodecBuilder.create(
         i -> i.group(
               Codec.INT.fieldOf("season").forGetter(HallEntry::season),
               Codec.STRING.optionalFieldOf("season_name", "").forGetter(HallEntry::seasonName),
               Codec.STRING.optionalFieldOf("winner_name", "").forGetter(HallEntry::winnerName),
               UUIDUtil.CODEC.fieldOf("uuid").forGetter(HallEntry::uuid),
               Codec.STRING.optionalFieldOf("date", "").forGetter(HallEntry::date),
               Codec.STRING.optionalFieldOf("ending", "trapped").forGetter(HallEntry::ending),
               Codec.BOOL.optionalFieldOf("peco", false).forGetter(HallEntry::peco)
            )
            .apply(i, HallEntry::new)
      );
   }

   public static final class Data extends SavedData {
      UUID seasonWinner;
      boolean ceremonyDone;
      int ceremonySeason;
      boolean ceremonyRunning;
      long watchLeft;
      final List<HallEntry> hall = new ArrayList<>();
   }

   private static final Codec<Data> CODEC = RecordCodecBuilder.create(
      i -> i.group(
            UUIDUtil.CODEC.optionalFieldOf("season_winner").forGetter(d -> Optional.ofNullable(d.seasonWinner)),
            Codec.BOOL.optionalFieldOf("ceremony_done", false).forGetter(d -> d.ceremonyDone),
            Codec.INT.optionalFieldOf("ceremony_season", 0).forGetter(d -> d.ceremonySeason),
            Codec.BOOL.optionalFieldOf("ceremony_running", false).forGetter(d -> d.ceremonyRunning),
            Codec.LONG.optionalFieldOf("watch_left", 0L).forGetter(d -> d.watchLeft),
            HallEntry.CODEC.listOf().optionalFieldOf("hall", List.of()).forGetter(d -> d.hall)
         )
         .apply(i, (w, done, cs, run, wl, hall) -> {
            Data d = new Data();
            d.seasonWinner = w.orElse(null);
            d.ceremonyDone = done;
            d.ceremonySeason = cs;
            d.ceremonyRunning = run;
            d.watchLeft = wl;
            d.hall.addAll(hall);
            return d;
         })
   );
   private static final SavedDataType<Data> TYPE = new SavedDataType(DeathDimension.id("winner"), Data::new, CODEC, null);

   // ---- runtime state (reset on server start)
   private static int phase;
   private static long gt;
   private static long pendingEnd;
   private static boolean pendingNone;
   private static boolean sawAlive;
   private static boolean testMode;
   private static UUID winnerId;
   private static String winnerName = "";
   private static long watchLeft;
   private static boolean endingB;
   private static Vec3 center = Vec3.ZERO;
   private static ServerLevel centerLevel;
   private static final Map<UUID, Vec3> ANCHOR = new HashMap<>();
   private static final List<Sched> SCHED = new ArrayList<>();
   private static final List<Cont> CONTS = new ArrayList<>();
   private static final List<UUID> RINGED = new ArrayList<>();
   private static Map<UUID, Boolean> offlineAlive = new HashMap<>();
   private static long offlineAt = -100000L;

   private record Sched(long at, Runnable run) {
   }

   private static final class Cont {
      final long from;
      final long to;
      final LongConsumer fn;

      Cont(long from, long to, LongConsumer fn) {
         this.from = from;
         this.to = to;
         this.fn = fn;
      }
   }

   private Winner() {
   }

   static Data data(MinecraftServer server) {
      return (Data)server.overworld().getDataStorage().computeIfAbsent(TYPE);
   }

   private static int season(MinecraftServer server) {
      return SeasonStart.data(server).number;
   }

   private static boolean isDone(MinecraftServer server) {
      Data d = data(server);
      return d.ceremonyDone && d.ceremonySeason == season(server);
   }

   public static boolean inCeremony() {
      return phase == CEREMONY;
   }

   // ------------------------------------------------------------------ text

   private static String line(String key, String fallback) {
      List<String> l = Watchers.lines().get(key);
      String s = l == null || l.isEmpty() ? fallback : l.get(RNG.nextInt(l.size()));
      return s;
   }

   private static String fill(MinecraftServer server, String s) {
      return s.replace("{winner}", winnerName).replace("{number}", String.valueOf(season(server)));
   }

   private static void say(MinecraftServer server, String key, String fallback) {
      server.getPlayerList().broadcastSystemMessage(Watchers.chat(fill(server, line(key, fallback))), false);
   }

   private static void pecoSay(MinecraftServer server, String key, String fallback) {
      MutableComponent c = Watchers.peco(fill(server, line(key, fallback)));
      server.getPlayerList().broadcastSystemMessage(c, false);
   }

   private static double[] timing(String key, double[] def) {
      List<String> t = Watchers.lines().get(key);
      if (t == null || t.size() < def.length) {
         return def;
      }
      try {
         double[] out = new double[def.length];
         for (int i = 0; i < out.length; i++) {
            out[i] = Double.parseDouble(t.get(i));
         }
         return out;
      } catch (NumberFormatException e) {
         return def;
      }
   }

   private static void ops(MinecraftServer server, String msg) {
      DeathDimension.LOGGER.info("[Winner] {}", msg);
      for (ServerPlayer p : server.getPlayerList().getPlayers()) {
         if (Commands.hasPermission(Commands.LEVEL_GAMEMASTERS).test(p.createCommandSourceStack())) {
            p.sendSystemMessage(Component.literal("[Winner] " + msg).withStyle(ChatFormatting.DARK_GRAY));
         }
      }
   }

   private static void title(ServerPlayer p, String text, ChatFormatting colour, String sub) {
      p.connection.send(new ClientboundSetTitlesAnimationPacket(10, 70, 20));
      p.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal(sub).withStyle(ChatFormatting.GRAY)));
      p.connection.send(new ClientboundSetTitleTextPacket(Component.literal(text).withStyle(new ChatFormatting[]{colour, ChatFormatting.BOLD})));
   }

   private static void sound(MinecraftServer server, SoundEvent ev, float pitch) {
      for (ServerPlayer p : server.getPlayerList().getPlayers()) {
         p.connection.send(new ClientboundSoundPacket(Holder.direct(ev), SoundSource.MASTER, p.getX(), p.getY(), p.getZ(), 1.0F, pitch, RNG.nextLong()));
      }
   }

   // ------------------------------------------------------------------ counting players with lives

   private static boolean aliveOnline(ServerPlayer p) {
      return Lives.get(p) > 0 && p.gameMode.getGameModeForPlayer() != GameType.SPECTATOR && !Gallery.isInside(p);
   }

   private static void refreshOffline(MinecraftServer server) {
      if (gt - offlineAt < 200) {
         return;
      }
      offlineAt = gt;
      Map<UUID, Boolean> out = new HashMap<>();
      Path dir = server.getWorldPath(LevelResource.PLAYER_DATA_DIR);
      if (Files.isDirectory(dir)) {
         try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir, "*.dat")) {
            for (Path f : ds) {
               String n = f.getFileName().toString();
               try {
                  UUID id = UUID.fromString(n.substring(0, n.length() - 4));
                  out.put(id, offlineHasLives(server, id, f));
               } catch (IllegalArgumentException | IOException e) {
                  // not a player file or unreadable: ignore
               }
            }
         } catch (IOException e) {
            DeathDimension.LOGGER.warn("Could not scan playerdata", e);
         }
      }
      offlineAlive = out;
   }

   private static boolean offlineHasLives(MinecraftServer server, UUID id, Path file) throws IOException {
      CompoundTag tag = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());
      int lives = Seasons.startingLives();
      ListTag tags = tag.getListOrEmpty("Tags");
      for (int i = 0; i < tags.size(); i++) {
         String t = tags.getStringOr(i, "");
         if (t.startsWith("dd_lives_")) {
            try {
               lives = Integer.parseInt(t.substring("dd_lives_".length()));
            } catch (NumberFormatException e) {
               // keep previous
            }
         }
      }
      boolean spectator = tag.getIntOr("playerGameType", 0) == GameType.SPECTATOR.getId();
      Gallery.Entry ge = Gallery.data(server).players.get(id);
      boolean inGallery = ge != null && ge.inside;
      return lives > 0 && !spectator && !inGallery;
   }

   private record Tally(List<UUID> alive, int known) {
   }

   /** Everyone with lives left, offline players included (cached playerdata for the offline ones). */
   static List<UUID> aliveList(MinecraftServer server) {
      List<UUID> alive = new ArrayList<>();
      Set<UUID> seen = new HashSet<>();
      for (ServerPlayer p : server.getPlayerList().getPlayers()) {
         seen.add(p.getUUID());
         if (aliveOnline(p)) {
            alive.add(p.getUUID());
         }
      }
      refreshOffline(server);
      for (Map.Entry<UUID, Boolean> e : offlineAlive.entrySet()) {
         if (seen.add(e.getKey()) && e.getValue()) {
            alive.add(e.getKey());
         }
      }
      return alive;
   }

   static boolean ceremonyBusy() {
      return phase != IDLE;
   }

   private static Tally tally(MinecraftServer server) {
      Set<UUID> seen = new HashSet<>();
      List<UUID> alive = new ArrayList<>();
      for (ServerPlayer p : server.getPlayerList().getPlayers()) {
         seen.add(p.getUUID());
         if (aliveOnline(p)) {
            alive.add(p.getUUID());
         }
      }
      if (alive.size() <= 1) {
         refreshOffline(server);
         for (Map.Entry<UUID, Boolean> e : offlineAlive.entrySet()) {
            if (seen.add(e.getKey()) && e.getValue()) {
               alive.add(e.getKey());
            }
         }
      }
      return new Tally(alive, seen.size());
   }

   // ------------------------------------------------------------------ detection + Final Watch

   private static void tick(MinecraftServer server) {
      gt++;
      runConts();
      if (!Seasons.isEnabled(FEATURE)) {
         if (phase == PENDING || phase == WATCH) {
            phase = IDLE;
         }
         return;
      }
      switch (phase) {
         case IDLE -> {
            if (gt % 20 == 0 && !isDone(server)) {
               Tally t = tally(server);
               if (t.known >= 2) {
                  if (t.alive.size() == 1) {
                     sawAlive = true;
                     phase = PENDING;
                     pendingNone = false;
                     pendingEnd = gt + 60;
                  } else if (t.alive.isEmpty() && sawAlive) {
                     phase = PENDING;
                     pendingNone = true;
                     pendingEnd = gt + 60;
                  } else if (!t.alive.isEmpty()) {
                     sawAlive = true;
                  }
               }
            }
         }
         case PENDING -> {
            if (gt >= pendingEnd) {
               offlineAt = -100000L;
               Tally t = tally(server);
               if (t.alive.size() == 1) {
                  declare(server, t.alive.get(0), false);
               } else if (t.alive.isEmpty() && pendingNone) {
                  noWinner(server);
               } else {
                  phase = IDLE;
               }
            }
         }
         case WATCH -> watchTick(server);
         case CEREMONY -> ceremonyTick(server);
         default -> {
         }
      }
   }

   private static void noWinner(MinecraftServer server) {
      phase = IDLE;
      server.getPlayerList().broadcastSystemMessage(Watchers.chat(line("winner_none", "No one. How fitting.")), false);
      Data d = data(server);
      d.ceremonyDone = true;
      d.ceremonySeason = season(server);
      d.seasonWinner = null;
      d.watchLeft = 0;
      d.setDirty();
      ops(server, "Everyone died together: no winner this season.");
      Finale.onCeremonyDone(server);
   }

   /** Starts the hidden Final Watch for the given winner. */
   private static void declare(MinecraftServer server, UUID id, boolean manual) {
      ServerPlayer p = server.getPlayerList().getPlayer(id);
      winnerId = id;
      winnerName = p != null ? p.getGameProfile().name() : "Unknown";
      testMode = false;
      Data d = data(server);
      d.seasonWinner = id;
      d.ceremonyDone = false;
      d.ceremonySeason = season(server);
      int secs = 180;
      try {
         secs = Integer.parseInt(line("winner_watch_seconds", "180").trim());
      } catch (NumberFormatException e) {
         // default
      }
      watchLeft = secs * 20L;
      d.watchLeft = watchLeft;
      d.setDirty();
      phase = WATCH;
      ops(server, "Final Watch started for " + winnerName + " (" + secs + " s). Nobody else has been told.");
   }

   private static ServerPlayer winner(MinecraftServer server) {
      return winnerId == null ? null : server.getPlayerList().getPlayer(winnerId);
   }

   private static void watchTick(MinecraftServer server) {
      if (watchLeft > 0) {
         watchLeft--;
         if (watchLeft % 200 == 0) {
            Data d = data(server);
            d.watchLeft = watchLeft;
            d.setDirty();
         }
      }
      if (watchLeft <= 0) {
         ServerPlayer w = winner(server);
         if (w != null && w.isAlive()) {
            ops(server, "Final Watch ended: " + winnerName + " survived.");
            startEnding(server, false, false);
         }
      }
   }

   private static boolean isPeco(MinecraftServer server) {
      return winnerId != null && winnerId.equals(Watchers.data(server).owner);
   }

   // ------------------------------------------------------------------ ceremony

   private static void startEnding(MinecraftServer server, boolean b, boolean test) {
      ServerPlayer w = winner(server);
      if (w == null) {
         return;
      }
      winnerName = w.getGameProfile().name();
      testMode = test;
      endingB = b;
      phase = CEREMONY;
      SCHED.clear();
      ANCHOR.clear();
      RINGED.clear();
      boolean peco = isPeco(server);
      String ending = b ? (peco ? "denied" : "freed") : "trapped";
      if (!test) {
         Data d = data(server);
         d.ceremonyRunning = true;
         d.ceremonyDone = true;
         d.ceremonySeason = season(server);
         d.watchLeft = 0;
         d.seasonWinner = winnerId;
         d.hall.add(new HallEntry(season(server), SeasonStart.data(server).name, winnerName, winnerId, LocalDate.now().toString(), ending, peco));
         d.setDirty();
         ops(server, "Ceremony started: ending " + ending + ".");
         Finale.onCeremonyStart(server, w);
         Wildcards.endNow(server);
         if (Snails.data(server).active) {
            Snails.stop(server);
         }
         EndFight.onSessionEnd(server);
      }

      w.setHealth(w.getMaxHealth());
      w.clearFire();
      w.resetFallDistance();
      if (w.getY() < w.level().getMinY() + 2) {
         DeathDimension.returnToSpawn(w);
      }
      centerLevel = w.level();
      center = w.position();

      // Open the Gallery: everyone inside is released as a spectator near the winner.
      if (!test) {
         say(server, "winner_witness", "Come. All of you. Witness.");
         for (ServerPlayer p : new ArrayList<>(server.getPlayerList().getPlayers())) {
            if (Gallery.isInside(p)) {
               Gallery.release(p, 0, true);
               p.setGameMode(GameType.SPECTATOR);
               RINGED.add(p.getUUID());
            }
         }
      }
      for (ServerPlayer p : server.getPlayerList().getPlayers()) {
         if (p != w) {
            if (RINGED.contains(p.getUUID())) {
               placeInRing(p);
            } else {
               ANCHOR.put(p.getUUID(), p.position());
            }
         }
      }
      ANCHOR.put(w.getUUID(), w.position());

      if (b) {
         buildB(server, peco);
      } else {
         buildA(server, peco);
      }
   }

   private static void placeInRing(ServerPlayer p) {
      int n = Math.max(1, RINGED.size());
      int idx = Math.max(0, RINGED.indexOf(p.getUUID()));
      double ang = (Math.PI * 2.0 * idx) / n + RNG.nextDouble() * 0.05;
      Vec3 pos = new Vec3(center.x + Math.cos(ang) * RING_RADIUS, center.y + 0.5, center.z + Math.sin(ang) * RING_RADIUS);
      double dx = center.x - pos.x;
      double dz = center.z - pos.z;
      float yaw = (float)(Mth.atan2(dz, dx) * 180.0 / Math.PI) - 90.0F;
      p.teleport(new net.minecraft.world.level.portal.TeleportTransition(centerLevel, pos, Vec3.ZERO, yaw, 20.0F, net.minecraft.world.level.portal.TeleportTransition.DO_NOTHING));
      ANCHOR.put(p.getUUID(), pos);
   }

   private static void at(long tick, Runnable r) {
      SCHED.add(new Sched(tick, r));
   }

   private static void during(long from, long to, LongConsumer fn) {
      CONTS.add(new Cont(from, to, fn));
   }

   private static void runConts() {
      if (CONTS.isEmpty()) {
         return;
      }
      Iterator<Cont> it = CONTS.iterator();
      while (it.hasNext()) {
         Cont c = it.next();
         if (gt >= c.to) {
            it.remove();
         } else if (gt >= c.from) {
            try {
               c.fn.accept(gt - c.from);
            } catch (RuntimeException e) {
               DeathDimension.LOGGER.warn("Winner effect failed", e);
               it.remove();
            }
         }
      }
   }

   private static void buildA(MinecraftServer server, boolean peco) {
      double[] tm = timing("winner_a_timing", new double[]{0, 4, 4, 4, 4, 4, 4, 3, 4, 4});
      long[] t = new long[tm.length];
      long acc = gt + 1;
      for (int i = 0; i < tm.length; i++) {
         acc += Math.round(tm[i] * 20);
         t[i] = acc;
      }
      at(t[0], () -> {
         for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 80, 0, false, false));
         }
         sound(server, SoundEvents.END_PORTAL_SPAWN, 0.5F);
      });
      at(t[1], () -> say(server, "winner_a_lasted", "You lasted. We were watching every second."));
      at(t[2], () -> say(server, "winner_a_lives", "Six lives each. Spent. Wasted. Lost. Except one."));
      at(t[3], () -> {
         if (peco) {
            say(server, "winner_a_held_peco", "{winner}. Of course. You never could let go.");
         } else {
            say(server, "winner_a_held", "{winner}. You held on so tightly.");
         }
      });
      at(t[4], () -> {
         if (peco) {
            Skins.showWatcher(server);
         }
         during(gt, gt + 80, i -> binding(server, i));
         during(gt + 80, gt + 81, i -> sound(server, SoundEvents.GLASS_PLACE, 0.5F));
      });
      at(t[5], () -> {
         if (peco) {
            say(server, "winner_a_forever_peco", "Twice bound, traitor. You will never leave now.");
         } else {
            say(server, "winner_a_forever", "Now you will hold on forever. This world is yours. You will never leave it.");
         }
      });
      at(t[6], () -> {
         for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            title(p, winnerName.toUpperCase(), ChatFormatting.DARK_PURPLE, "Bound to the world");
         }
         sound(server, SoundEvents.WARDEN_EMERGE, 0.5F);
      });
      at(t[7], () -> {
         if (!peco) {
            pecoSay(server, "winner_a_peco", "I know how that feels. …I'm sorry.");
         }
      });
      at(t[8], () -> {
         ServerPlayer w = winner(server);
         if (w != null) {
            w.level().sendParticles(ParticleTypes.WITCH, w.getX(), w.getY() + 1.0, w.getZ(), 60, 0.4, 0.8, 0.4, 0.05);
         }
      });
      at(t[9], () -> {
         say(server, "winner_a_over", "Season {number} is over. We will be watching. Especially you.");
         finish(server);
      });
   }

   private static void binding(MinecraftServer server, long i) {
      ServerPlayer w = winner(server);
      if (w == null) {
         return;
      }
      ServerLevel l = w.level();
      double h = (i / 80.0) * 2.0;
      ParticleOptions glass = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.GLASS.defaultBlockState());
      ParticleOptions chain = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.CRYING_OBSIDIAN.defaultBlockState());
      for (int k = 0; k < 6; k++) {
         double a = (i * 0.5) + k * Math.PI / 3.0;
         double r = 0.75;
         l.sendParticles((k & 1) == 0 ? glass : chain, w.getX() + Math.cos(a) * r, w.getY() + h, w.getZ() + Math.sin(a) * r, 1, 0.0, 0.0, 0.0, 0.0);
      }
      if (i % 8 == 0) {
         sound(server, SoundEvents.CHAIN_PLACE, 0.7F);
      }
   }

   private static void buildB(MinecraftServer server, boolean peco) {
      double[] tm = timing("winner_b_timing", new double[]{0, 3, 4, 4, 3, 4, 2, 3, 6});
      long[] t = new long[tm.length];
      long acc = gt + 1;
      for (int i = 0; i < tm.length; i++) {
         acc += Math.round(tm[i] * 20);
         t[i] = acc;
      }
      at(t[0], () -> {
         ServerPlayer w = winner(server);
         if (w != null) {
            ParticleOptions flash = ColorParticleOption.create(ParticleTypes.FLASH, 0xFFFFFFFF);
            w.level().sendParticles(flash, w.getX(), w.getY() + 1.0, w.getZ(), 1, 0.0, 0.0, 0.0, 0.0);
            w.level().sendParticles(ParticleTypes.END_ROD, w.getX(), w.getY() + 1.0, w.getZ(), 40, 0.5, 0.8, 0.5, 0.05);
         }
         sound(server, SoundEvents.AMETHYST_BLOCK_CHIME, 1.0F);
      });
      at(t[1], () -> say(server, "winner_b_heart", "The last heart stops."));
      at(t[2], () -> say(server, "winner_b_stayed", "{winner}. You could have stayed. You did not hold on."));
      at(t[3], () -> {
         if (peco) {
            say(server, "winner_b_denied", "No. Not you. You do not get to leave.");
         } else {
            say(server, "winner_b_release", "Then go. We release you.");
         }
      });
      at(t[4], () -> {
         if (!peco) {
            ServerPlayer w = winner(server);
            if (w != null) {
               w.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 80, 2, false, false));
               w.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 600, 0, false, false));
            }
            during(gt, gt + 80, i -> drift(server));
         }
      });
      at(t[5], () -> {
         for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (peco) {
               title(p, winnerName.toUpperCase(), ChatFormatting.DARK_RED, "Denied");
            } else {
               title(p, winnerName.toUpperCase(), ChatFormatting.GOLD, "Free");
            }
         }
         if (!peco) {
            sound(server, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.0F);
         }
      });
      at(t[6], () -> {
         if (!peco) {
            pecoSay(server, "winner_b_peco", "Go. Don't look back. …I wish I could.");
         }
      });
      at(t[7], () -> {
         if (!peco) {
            during(gt, gt + 200, i -> {
               if (i % 10 == 0) {
                  fireworkRing(server, i);
               }
            });
         }
      });
      at(t[8], () -> {
         say(server, "winner_b_over", "Season {number} is over. We will be watching. Not them.");
         ServerPlayer w = winner(server);
         if (w != null && !peco) {
            w.removeEffect(MobEffects.LEVITATION);
            w.setGameMode(GameType.SPECTATOR);
         }
         finish(server);
      });
   }

   private static void drift(MinecraftServer server) {
      ServerPlayer w = winner(server);
      if (w != null) {
         ServerLevel l = w.level();
         l.sendParticles(ParticleTypes.END_ROD, w.getX(), w.getY(), w.getZ(), 3, 0.4, 0.2, 0.4, 0.02);
         l.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.GLASS.defaultBlockState()), w.getX(), w.getY() + 0.3, w.getZ(), 2, 0.4, 0.2, 0.4, 0.05);
      }
   }

   private static int[] colourOf(int lives) {
      int[] cols = {0xAA0000, 0xAA0000, 0xFF5555, 0xFFAA00, 0xFFFF55, 0x55FF55, 0x00AA00};
      return new int[]{cols[Mth.clamp(lives, 0, 6)]};
   }

   private static void fireworkRing(MinecraftServer server, long i) {
      ServerPlayer w = winner(server);
      if (w == null) {
         return;
      }
      ServerLevel l = w.level();
      int colour = colourOf(Lives.get(w))[0];
      for (int k = 0; k < 6; k++) {
         double a = (i / 10.0) * 0.4 + k * Math.PI / 3.0;
         double x = w.getX() + Math.cos(a) * 5.0;
         double z = w.getZ() + Math.sin(a) * 5.0;
         ItemStack st = new ItemStack(Items.FIREWORK_ROCKET);
         FireworkExplosion ex = new FireworkExplosion(FireworkExplosion.Shape.BURST, IntList.of(colour), IntList.of(0xFFFFFF), false, true);
         st.set(DataComponents.FIREWORKS, new Fireworks(0, List.of(ex)));
         FireworkRocketEntity r = new FireworkRocketEntity(l, x, w.getY() + 2.0, z, st);
         l.addFreshEntity(r);
         l.broadcastEntityEvent(r, (byte)17);
         r.discard();
      }
   }

   private static void ceremonyTick(MinecraftServer server) {
      Iterator<Sched> it = SCHED.iterator();
      List<Runnable> due = new ArrayList<>();
      while (it.hasNext()) {
         Sched s = it.next();
         if (gt >= s.at) {
            due.add(s.run);
            it.remove();
         }
      }
      for (Runnable r : due) {
         r.run();
      }
      // everyone can look around, nobody can move (no teleporting: speed and jump are zeroed).
      for (ServerPlayer p : server.getPlayerList().getPlayers()) {
         if (ANCHOR.containsKey(p.getUUID())) {
            Freeze.apply(p);
         }
      }
   }

   private static void finish(MinecraftServer server) {
      phase = IDLE;
      ANCHOR.clear();
      for (ServerPlayer p : server.getPlayerList().getPlayers()) {
         Freeze.release(p);
      }
      SCHED.clear();
      if (!testMode) {
         Data d = data(server);
         d.ceremonyRunning = false;
         d.setDirty();
         syncCrowns(server);
         ops(server, "Ceremony finished.");
         Finale.onCeremonyDone(server);
      }
      testMode = false;
   }

   private static boolean frozen(Object entity) {
      return phase == CEREMONY && entity instanceof ServerPlayer;
   }

   // ------------------------------------------------------------------ hall of fame + crowns

   static Map<UUID, Integer> crowns(MinecraftServer server) {
      Map<UUID, Integer> out = new HashMap<>();
      for (HallEntry e : data(server).hall) {
         // 1 cracked obsidian, 2 freed gold, 3 Peco bound thorns, 4 Peco denied thorns
         out.put(e.uuid(), e.ending().equals("freed") ? 2 : (e.peco() ? (e.ending().equals("denied") ? 4 : 3) : 1));
      }
      return out;
   }

   private static void syncCrowns(MinecraftServer server) {
      Net.CrownSync pkt = new Net.CrownSync(crowns(server));
      for (ServerPlayer p : server.getPlayerList().getPlayers()) {
         if (ServerPlayNetworking.canSend(p, Net.CrownSync.TYPE)) {
            ServerPlayNetworking.send(p, pkt);
         }
      }
   }

   private static String endingText(String ending) {
      return switch (ending) {
         case "freed" -> "freed";
         case "denied" -> "denied";
         default -> "bound to the world";
      };
   }

   private static int showHall(CommandSourceStack src) {
      List<HallEntry> hall = data(src.getServer()).hall;
      if (hall.isEmpty()) {
         src.sendSuccess(() -> Component.literal("No season has been won yet."), false);
         return 1;
      }
      src.sendSuccess(() -> Component.literal("Hall of fame").withStyle(new ChatFormatting[]{ChatFormatting.GOLD, ChatFormatting.BOLD}), false);
      for (HallEntry e : hall) {
         src.sendSuccess(
            () -> Component.literal(
               "Season " + e.season() + (e.seasonName().isEmpty() ? "" : " (" + e.seasonName() + ")") + ": " + e.winnerName() + " - " + endingText(e.ending()) + " (" + e.date() + ")"
            ),
            false
         );
      }
      return hall.size();
   }

   private static int plaque(CommandSourceStack src) {
      ServerPlayer p = src.getPlayer();
      List<HallEntry> hall = data(src.getServer()).hall;
      if (p == null || hall.isEmpty()) {
         src.sendFailure(Component.literal(hall.isEmpty() ? "Nobody has won yet." : "Players only."));
         return 0;
      }
      HitResult hit = p.pick(6.0, 1.0F, false);
      if (!(hit instanceof BlockHitResult bhr) || hit.getType() != HitResult.Type.BLOCK) {
         src.sendFailure(Component.literal("Look at a block."));
         return 0;
      }
      HallEntry e = hall.get(hall.size() - 1);
      BlockPos pos = bhr.getBlockPos().relative(bhr.getDirection());
      ServerLevel level = p.level();
      Direction face = p.getDirection().getOpposite();
      level.setBlock(pos, Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.FACING, face).setValue(LecternBlock.HAS_BOOK, true), 3);
      ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
      String text = "Season " + e.season() + ": " + e.seasonName() + ". Won by " + e.winnerName() + ".";
      book.set(
         DataComponents.WRITTEN_BOOK_CONTENT,
         new WrittenBookContent(Filterable.passThrough("Season " + e.season()), "The Watchers", 0, List.of(Filterable.passThrough(Component.literal(text))), true)
      );
      if (level.getBlockEntity(pos) instanceof LecternBlockEntity lbe) {
         lbe.setBook(book);
      }
      src.sendSuccess(() -> Component.literal("Placed the plaque."), true);
      return 1;
   }

   private static int manual(CommandSourceStack src, ServerPlayer target, boolean test, String ending) {
      MinecraftServer server = src.getServer();
      if (!Seasons.isEnabled(FEATURE)) {
         src.sendFailure(Component.literal("The winner_ceremony feature is off in this season."));
         return 0;
      }
      if (phase == CEREMONY || (phase == WATCH && !test)) {
         src.sendFailure(Component.literal("A ceremony is already running."));
         return 0;
      }
      phase = IDLE;
      winnerId = target.getUUID();
      winnerName = target.getGameProfile().name();
      if (test) {
         startEnding(server, ending.equals("b"), true);
         src.sendSuccess(() -> Component.literal("Rehearsing ending " + ending.toUpperCase() + " for " + winnerName + " (nothing is saved)."), true);
      } else {
         declare(server, target.getUUID(), true);
         src.sendSuccess(() -> Component.literal("Final Watch started for " + winnerName + " (hidden)."), true);
      }
      return 1;
   }

   // ------------------------------------------------------------------ registration

   public static void register() {
      ServerLifecycleEvents.SERVER_STARTED.register(server -> {
         phase = IDLE;
         gt = 0;
         sawAlive = false;
         testMode = false;
         winnerId = null;
         SCHED.clear();
         CONTS.clear();
         ANCHOR.clear();
         RINGED.clear();
         offlineAt = -100000L;
         Data d = data(server);
         if (d.ceremonyRunning) {
            // Interrupted mid-ceremony: never replay it.
            d.ceremonyRunning = false;
            d.ceremonyDone = true;
            d.watchLeft = 0;
            d.setDirty();
            DeathDimension.LOGGER.info("[Winner] Ceremony was interrupted by a restart; marked done.");
         } else if (!isDone(server) && d.seasonWinner != null && d.watchLeft > 0) {
            winnerId = d.seasonWinner;
            watchLeft = d.watchLeft;
            phase = WATCH;
            DeathDimension.LOGGER.info("[Winner] Resuming Final Watch ({} ticks left).", watchLeft);
         }
      });
      ServerTickEvents.END_SERVER_TICK.register(Winner::tick);
      ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> {
         if (phase == WATCH && entity instanceof ServerPlayer p && p.getUUID().equals(winnerId) && Seasons.isEnabled(FEATURE)) {
            MinecraftServer server = p.level().getServer();
            ops(server, winnerName + " died during the Final Watch. Ending B.");
            p.setHealth(p.getMaxHealth());
            p.removeAllEffects();
            p.clearFire();
            p.resetFallDistance();
            startEnding(server, true, false);
            return false;
         }
         return true;
      });
      ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> !frozen(entity));
      PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, be) -> !frozen(player));
      AttackBlockCallback.EVENT.register((player, level, hand, pos, dir) -> frozen(player) ? InteractionResult.FAIL : InteractionResult.PASS);
      AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> frozen(player) ? InteractionResult.FAIL : InteractionResult.PASS);
      UseBlockCallback.EVENT.register((player, level, hand, hit) -> frozen(player) ? InteractionResult.FAIL : InteractionResult.PASS);
      UseItemCallback.EVENT.register((player, level, hand) -> frozen(player) ? InteractionResult.FAIL : InteractionResult.PASS);
      UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> frozen(player) ? InteractionResult.FAIL : InteractionResult.PASS);
      ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
         ServerPlayer p = handler.getPlayer();
         if (phase != CEREMONY && !Finale.openingRunning()) {
            Freeze.release(p);
         }
         if (ServerPlayNetworking.canSend(p, Net.CrownSync.TYPE)) {
            ServerPlayNetworking.send(p, new Net.CrownSync(crowns(server)));
         }
         if (phase == CEREMONY && centerLevel != null) {
            boolean eliminated = Lives.get(p) <= 0 || p.gameMode.getGameModeForPlayer() == GameType.SPECTATOR;
            if (eliminated && !p.getUUID().equals(winnerId)) {
               RINGED.add(p.getUUID());
               placeInRing(p);
            } else {
               ANCHOR.put(p.getUUID(), p.position());
            }
         }
      });
      ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
         ANCHOR.remove(handler.getPlayer().getUUID());
         Freeze.release(handler.getPlayer());
      });
      CommandRegistrationCallback.EVENT.register((dispatcher, ctx, sel) -> {
         dispatcher.register(
            Commands.literal("peco")
               .then(Commands.literal("halloffame").executes(c -> showHall(c.getSource())))
               .then(
                  Commands.literal("winner")
                     .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                     .then(
                        Commands.literal("declare")
                           .then(Commands.argument("player", EntityArgument.player()).executes(c -> manual(c.getSource(), EntityArgument.getPlayer(c, "player"), false, "a")))
                     )
                     .then(
                        Commands.literal("test")
                           .then(
                              Commands.argument("player", EntityArgument.player())
                                 .executes(c -> manual(c.getSource(), EntityArgument.getPlayer(c, "player"), true, "a"))
                                 .then(
                                    Commands.argument("ending", StringArgumentType.word())
                                       .suggests((c, b) -> {
                                          b.suggest("a");
                                          b.suggest("b");
                                          return b.buildFuture();
                                       })
                                       .executes(
                                          c -> manual(
                                             c.getSource(),
                                             EntityArgument.getPlayer(c, "player"),
                                             true,
                                             StringArgumentType.getString(c, "ending").equalsIgnoreCase("b") ? "b" : "a"
                                          )
                                       )
                                 )
                           )
                     )
                     .then(Commands.literal("plaque").executes(c -> plaque(c.getSource())))
               )
         );
      });
      // Ending A's faint purple glow: never goes away.
      ServerTickEvents.END_SERVER_TICK.register(server -> {
         if (gt % 10 != 0 || !Seasons.isEnabled(FEATURE)) {
            return;
         }
         List<HallEntry> hall = data(server).hall;
         if (hall.isEmpty()) {
            return;
         }
         // Only each player's newest win counts (a later "freed" ends the old glow).
         Map<UUID, HallEntry> newest = new HashMap<>();
         for (HallEntry h : hall) {
            newest.put(h.uuid(), h);
         }
         for (HallEntry e : newest.values()) {
            if (e.ending().equals("trapped") && !(phase == CEREMONY && e.uuid().equals(winnerId))) {
               ServerPlayer p = server.getPlayerList().getPlayer(e.uuid());
               if (p != null && p.gameMode.getGameModeForPlayer() != GameType.SPECTATOR) {
                  p.level().sendParticles(ParticleTypes.WITCH, p.getX(), p.getY() + 1.0, p.getZ(), 1, 0.35, 0.7, 0.35, 0.0);
               }
            }
         }
      });
   }
}
