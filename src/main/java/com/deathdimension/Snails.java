package com.deathdimension;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.Vec3;

/** Controller for the_patient_ones wildcard: who hunts whom, spawn/respawn/teleport, saved state, commands. */
public final class Snails {
   private static final Random RNG = new Random();
   private static final Map<UUID, Snail> LIVE = new HashMap<>();
   private static final Map<UUID, Integer> HEARTBEAT_COOLDOWN = new HashMap<>();
   private static final Map<Snail, Integer> SINKING = new HashMap<>();
   // Keeps a paused snail's chunk loaded/ticking while its owner is away (e.g. in the Gallery/
   // in-between after dying) - without this, the chunk can unload with nobody nearby, and the
   // snail never resumes on its own once the owner comes back, since the level simply stops
   // ticking it at all regardless of our own paused flag.
   private static final Map<UUID, ServerLevel> FORCED_LEVEL = new HashMap<>();
   private static final Map<UUID, ChunkPos> FORCED_POS = new HashMap<>();
   private static int saveCounter;

   private static final Codec<Snails.Record> RECORD_CODEC = RecordCodecBuilder.create(
      i -> i.group(
            Codec.STRING.fieldOf("name").forGetter(r -> r.name),
            Codec.STRING.optionalFieldOf("dimension", "minecraft:overworld").forGetter(r -> r.dimension),
            Codec.DOUBLE.optionalFieldOf("x", 0.0).forGetter(r -> r.x),
            Codec.DOUBLE.optionalFieldOf("y", 64.0).forGetter(r -> r.y),
            Codec.DOUBLE.optionalFieldOf("z", 0.0).forGetter(r -> r.z)
         )
         .apply(i, Snails.Record::new)
   );
   private static final Codec<Snails.Data> CODEC = RecordCodecBuilder.create(
      i -> i.group(
            Codec.unboundedMap(UUIDUtil.STRING_CODEC, RECORD_CODEC).optionalFieldOf("snails", Map.of()).forGetter(d -> d.records),
            Codec.BOOL.optionalFieldOf("active", false).forGetter(d -> d.active),
            Codec.BOOL.optionalFieldOf("paused", false).forGetter(d -> d.globallyPaused),
            Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.STRING).optionalFieldOf("presetNames", Map.of()).forGetter(d -> d.presetNames)
         )
         .apply(i, (records, active, paused, presetNames) -> {
            Snails.Data d = new Snails.Data();
            d.records.putAll(records);
            d.active = active;
            d.globallyPaused = paused;
            d.presetNames.putAll(presetNames);
            return d;
         })
   );
   private static final SavedDataType<Snails.Data> TYPE = new SavedDataType(DeathDimension.id("snails"), Snails.Data::new, CODEC, null);

   private Snails() {
   }

   static Snails.Data data(MinecraftServer server) {
      return (Snails.Data) server.overworld().getDataStorage().computeIfAbsent(TYPE);
   }

   private static double num(String key, double def) {
      return WcConfig.num("snails", key, def);
   }

   private static List<ServerPlayer> aliveNonSpectator(MinecraftServer server) {
      List<ServerPlayer> out = new ArrayList<>();
      for (ServerPlayer p : server.getPlayerList().getPlayers()) {
         if (p.isAlive() && p.gameMode.getGameModeForPlayer() != GameType.SPECTATOR) {
            out.add(p);
         }
      }
      return out;
   }

   private static boolean isPausedDimension(ServerPlayer p) {
      ResourceKey<Level> dim = p.level().dimension();
      return dim == Gallery.KEY || dim == FailRealm.KEY || dim == EndFight.KEY || dim == DeathDimension.REALM;
   }

   private static void unforceChunk(UUID owner) {
      ServerLevel level = FORCED_LEVEL.remove(owner);
      ChunkPos pos = FORCED_POS.remove(owner);
      if (level != null && pos != null) {
         level.setChunkForced(pos.x(), pos.z(), false);
      }
   }

   // ---------------------------------------------------------------- lifecycle

   static void start(MinecraftServer server) {
      Snails.Data d = data(server);
      d.active = true;
      d.setDirty();
      for (ServerPlayer p : aliveNonSpectator(server)) {
         spawnNear(server, p, num("spawn_min_distance", 40), num("spawn_max_distance", 60), null);
         Watchers.whisper(p, Wildcards.text("snail_start_whisper", "Yours is coming. It has all the time in the world."));
      }
   }

   static void onJoin(ServerPlayer p) {
      MinecraftServer server = p.level().getServer();
      Snails.Data d = data(server);
      if (d.active && !LIVE.containsKey(p.getUUID()) && p.gameMode.getGameModeForPlayer() != GameType.SPECTATOR) {
         spawnNear(server, p, num("spawn_min_distance", 40), num("spawn_max_distance", 60), null);
         Watchers.whisper(p, Wildcards.text("snail_start_whisper", "Yours is coming. It has all the time in the world."));
      }
   }

   static void stop(MinecraftServer server) {
      Snails.Data d = data(server);
      d.active = false;
      d.setDirty();
      server.getPlayerList().broadcastSystemMessage(Watchers.chat(Wildcards.text("snail_end", "They will remember your scent.")), false);
      for (Snail snail : new ArrayList<>(LIVE.values())) {
         sink(snail);
      }
      LIVE.clear();
      HEARTBEAT_COOLDOWN.clear();
      for (UUID owner : new ArrayList<>(FORCED_LEVEL.keySet())) {
         unforceChunk(owner);
      }
   }

   static void tick(MinecraftServer server) {
      // Sink timers run even if the wildcard just ended, so a late-ticking removal doesn't get stuck forever.
      Iterator<Map.Entry<Snail, Integer>> sinkIt = SINKING.entrySet().iterator();
      while (sinkIt.hasNext()) {
         Map.Entry<Snail, Integer> e = sinkIt.next();
         int left = e.getValue() - 1;
         if (left <= 0) {
            sinkIt.remove();
            e.getKey().discard();
         } else {
            e.setValue(left);
         }
      }

      Snails.Data d = data(server);
      if (!d.active) {
         return;
      }

      saveCounter++;
      for (ServerPlayer p : server.getPlayerList().getPlayers()) {
         Snail snail = LIVE.get(p.getUUID());
         if (snail == null) {
            continue;
         }
         if (snail.isRemoved() || !snail.isAlive()) {
            // The snail entity is gone (chunk unloaded while its owner was away, or it was removed): bring a
            // new one back, otherwise this stale entry would leave the owner un-hunted for good.
            if (!d.globallyPaused && !isPausedDimension(p) && p.isAlive() && p.gameMode.getGameModeForPlayer() != GameType.SPECTATOR) {
               unforceChunk(p.getUUID());
               spawnNear(server, p, num("teleport_min_distance", 50), num("teleport_max_distance", 70), Snail.STATE_TELEPORTING);
               Watchers.whisper(p, Wildcards.text("snail_found_you", "It found you again."));
            }
            continue;
         }

         if (d.globallyPaused || isPausedDimension(p)) {
            if (!snail.isPaused()) {
               snail.setPaused(true);
               ServerLevel snailLevel = (ServerLevel) snail.level();
               ChunkPos cp = ChunkPos.containing(snail.blockPosition());
               snailLevel.setChunkForced(cp.x(), cp.z(), true);
               FORCED_LEVEL.put(p.getUUID(), snailLevel);
               FORCED_POS.put(p.getUUID(), cp);
            }
            continue;
         }

         if (snail.isPaused()) {
            snail.setPaused(false);
            unforceChunk(p.getUUID());
         }

         maintainDistance(server, p, snail);
         warnOwner(p, snail);

         if (saveCounter % 20 == 0) {
            saveRecordPosition(d, p.getUUID(), snail);
         }
      }

      if (saveCounter % 20 == 0) {
         d.setDirty();
      }
   }

   private static void maintainDistance(MinecraftServer server, ServerPlayer p, Snail snail) {
      boolean differentLevel = snail.level() != p.level();
      double dist = differentLevel ? Double.MAX_VALUE : snail.distanceTo(p);
      if (differentLevel || dist > num("teleport_trigger_distance", 120)) {
         spawnNear(server, p, num("teleport_min_distance", 50), num("teleport_max_distance", 70), Snail.STATE_TELEPORTING);
         Watchers.whisper(p, Wildcards.text("snail_found_you", "It found you again."));
      }
   }

   private static void warnOwner(ServerPlayer p, Snail snail) {
      if (snail.level() != p.level()) {
         return;
      }

      double dist = snail.distanceTo(p);
      double heartbeatRange = num("heartbeat_range", 16);
      double vignetteRange = num("vignette_range", 6);
      boolean vignette = dist <= vignetteRange;

      boolean playHeartbeat = false;
      if (dist <= heartbeatRange) {
         int cooldown = HEARTBEAT_COOLDOWN.getOrDefault(p.getUUID(), 0) - 1;
         if (cooldown <= 0) {
            playHeartbeat = true;
            double t = Math.max(0.0, Math.min(1.0, dist / heartbeatRange));
            double min = num("heartbeat_min_interval_ticks", 40);
            double max = num("heartbeat_max_interval_ticks", 10);
            cooldown = (int) Math.round(max + t * (min - max));
         }
         HEARTBEAT_COOLDOWN.put(p.getUUID(), cooldown);
      } else {
         HEARTBEAT_COOLDOWN.remove(p.getUUID());
      }

      ServerPlayNetworking.send(p, new Net.SnailWarn(playHeartbeat, vignette, snail.snailName()));
      if (vignette) {
         p.sendOverlayMessage(Component.literal(snail.snailName() + " is close…"));
      }
   }

   // ---------------------------------------------------------------- spawning

   private static Vec3 findSpawnPos(ServerLevel level, ServerPlayer p, double minDist, double maxDist) {
      Vec3 look = p.getLookAngle();
      Vec3 best = null;
      Vec3 fallback = null;

      for (int tries = 0; tries < 24 && best == null; tries++) {
         double a = RNG.nextDouble() * Math.PI * 2.0;
         double dist = minDist + RNG.nextDouble() * (maxDist - minDist);
         double x = p.getX() + Math.cos(a) * dist;
         double z = p.getZ() + Math.sin(a) * dist;
         BlockPos top = level.getHeightmapPos(Types.MOTION_BLOCKING, BlockPos.containing(x, 0.0, z));
         Vec3 c = Vec3.atBottomCenterOf(top);
         Vec3 to = c.subtract(p.position()).normalize();
         if (look.dot(to) < 0.2) {
            best = c;
         } else if (fallback == null) {
            fallback = c;
         }
      }

      if (best == null) {
         best = fallback != null ? fallback : p.position().add(minDist, 0, 0);
      }

      return best;
   }

   private static Snail spawnNear(MinecraftServer server, ServerPlayer p, double minDist, double maxDist, String onSpawnState) {
      Snail old = LIVE.remove(p.getUUID());
      if (old != null) {
         old.discard();
      }

      ServerLevel level = (ServerLevel) p.level();
      Vec3 pos = findSpawnPos(level, p, minDist, maxDist);
      return spawnAt(server, p, level, pos, onSpawnState);
   }

   private static Snail spawnAt(MinecraftServer server, ServerPlayer p, ServerLevel level, Vec3 pos, String onSpawnState) {
      Snail snail = Snail.TYPE.create(level, EntitySpawnReason.TRIGGERED);
      if (snail == null) {
         return null;
      }

      snail.snapTo(pos.x, pos.y, pos.z, RNG.nextFloat() * 360.0F, 0.0F);
      snail.setOwner(p.getUUID());

      Snails.Data d = data(server);
      Snails.Record rec = d.records.computeIfAbsent(p.getUUID(), k -> newRecord(d, p));
      snail.setSnailName(rec.name);
      if (Snail.STATE_TELEPORTING.equals(onSpawnState)) {
         snail.beginTeleport();
      }

      level.addFreshEntity(snail);
      LIVE.put(p.getUUID(), snail);
      saveRecordPosition(d, p.getUUID(), snail);
      d.setDirty();
      return snail;
   }

   // Built-in default snail names by username, applied automatically the first time that
   // player's snail would spawn - unlike presetNames (set per-UUID via the /peco snail preset
   // command, which needs the player online), this works for anyone on the list whether or not
   // they've ever joined yet. An explicit /peco snail preset still takes priority over this.
   private static final Map<String, String> BUILT_IN_PRESET_NAMES_BY_USERNAME = new HashMap<>();

   static {
      BUILT_IN_PRESET_NAMES_BY_USERNAME.put("cjpressplay", "CjShellPlay");
      BUILT_IN_PRESET_NAMES_BY_USERNAME.put("delects", "Snailects");
      BUILT_IN_PRESET_NAMES_BY_USERNAME.put("lofi_liam", "lofi_slime");
      BUILT_IN_PRESET_NAMES_BY_USERNAME.put("eliroks123", "elishells123");
      BUILT_IN_PRESET_NAMES_BY_USERNAME.put("geyzor", "Snailzor");
      BUILT_IN_PRESET_NAMES_BY_USERNAME.put("itsjustlucca", "itsjustmollusca");
      BUILT_IN_PRESET_NAMES_BY_USERNAME.put("starburst__", "Snailburst__");
      BUILT_IN_PRESET_NAMES_BY_USERNAME.put("foivenss", "foivenSnail");
      BUILT_IN_PRESET_NAMES_BY_USERNAME.put("evansnight", "Evansnail");
      BUILT_IN_PRESET_NAMES_BY_USERNAME.put("premiumboot6130", "PremiumShell6130");
      BUILT_IN_PRESET_NAMES_BY_USERNAME.put("ynsmango", "YNSnailgo");
      BUILT_IN_PRESET_NAMES_BY_USERNAME.put("viddiram3", "ViddiSnail3");
      BUILT_IN_PRESET_NAMES_BY_USERNAME.put("toomuchmemory", "TooMuchMollusk");
      BUILT_IN_PRESET_NAMES_BY_USERNAME.put("junebugcraft", "JuneslugCraft");
      BUILT_IN_PRESET_NAMES_BY_USERNAME.put("ikade0_0", "Snailkade0_0");
      BUILT_IN_PRESET_NAMES_BY_USERNAME.put("pookadooks1", "pookaslugs1");
      BUILT_IN_PRESET_NAMES_BY_USERNAME.put("geuftreup", "Gastreup");
      BUILT_IN_PRESET_NAMES_BY_USERNAME.put("snotfaceduck", "SnotFaceSlug");
      BUILT_IN_PRESET_NAMES_BY_USERNAME.put("mr_quakin", "Mr_Snailin");
      BUILT_IN_PRESET_NAMES_BY_USERNAME.put("justtpython", "justtsnailthon");
      BUILT_IN_PRESET_NAMES_BY_USERNAME.put("rooser", "Roosnail");
      BUILT_IN_PRESET_NAMES_BY_USERNAME.put("meshon8566", "Meshell8566");
      BUILT_IN_PRESET_NAMES_BY_USERNAME.put("itsshinseiki", "itsshellseiki");
      BUILT_IN_PRESET_NAMES_BY_USERNAME.put("itzaxis", "itzsnaxis");
      BUILT_IN_PRESET_NAMES_BY_USERNAME.put("pythonyt", "Slimethonyt");
      BUILT_IN_PRESET_NAMES_BY_USERNAME.put("tangocal", "Tangastrocal");
      BUILT_IN_PRESET_NAMES_BY_USERNAME.put("mastercrafter_30", "MasterSnailer_30");
      BUILT_IN_PRESET_NAMES_BY_USERNAME.put("julakapoela", "JulaSnailula");
      BUILT_IN_PRESET_NAMES_BY_USERNAME.put("pecopark78965432", "Garry");
   }

   private static String builtInPresetName(ServerPlayer p) {
      return BUILT_IN_PRESET_NAMES_BY_USERNAME.get(p.getName().getString().toLowerCase(Locale.ROOT));
   }

   private static Snails.Record newRecord(Snails.Data d, ServerPlayer p) {
      Snails.Record rec = new Snails.Record();
      String preset = d.presetNames.get(p.getUUID());
      if (preset == null) {
         preset = builtInPresetName(p);
      }
      rec.name = preset != null ? preset : randomDefaultName();
      rec.dimension = p.level().dimension().identifier().toString();
      rec.x = p.getX();
      rec.y = p.getY();
      rec.z = p.getZ();
      return rec;
   }

   private static String randomDefaultName() {
      List<String> names = WcConfig.list("snails", "default_names");
      if (names.isEmpty()) {
         return "Gary";
      }
      return names.get(RNG.nextInt(names.size()));
   }

   private static void saveRecordPosition(Snails.Data d, UUID owner, Snail snail) {
      Snails.Record rec = d.records.get(owner);
      if (rec != null) {
         rec.dimension = snail.level().dimension().identifier().toString();
         rec.x = snail.getX();
         rec.y = snail.getY();
         rec.z = snail.getZ();
      }
   }

   static void restoreOnStart(MinecraftServer server) {
      Snails.Data d = data(server);
      if (!d.active) {
         return;
      }

      for (Map.Entry<UUID, Snails.Record> e : d.records.entrySet()) {
         ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
         if (p == null) {
            continue;
         }

         Snails.Record rec = e.getValue();
         ResourceKey<Level> key = ResourceKey.create(Registries.DIMENSION, Identifier.parse(rec.dimension));
         ServerLevel level = server.getLevel(key);
         if (level == null) {
            level = (ServerLevel) p.level();
         }

         spawnAt(server, p, level, new Vec3(rec.x, rec.y, rec.z), null);
      }
   }

   // ---------------------------------------------------------------- catching

   static void onCaught(ServerPlayer sp, Snail snail) {
      if (!LIVE.containsKey(sp.getUUID()) || LIVE.get(sp.getUUID()) != snail) {
         return;
      }

      ServerLevel level = (ServerLevel) sp.level();
      DamageSource source = snailDamageSource(level, snail);
      sp.hurtServer(level, source, Float.MAX_VALUE);
      level.sendParticles(
         new BlockParticleOption(ParticleTypes.BLOCK, Blocks.TINTED_GLASS.defaultBlockState()),
         snail.getX(),
         snail.getY() + 0.3,
         snail.getZ(),
         24,
         0.3,
         0.3,
         0.3,
         0.0
      );
      level.playSound(null, snail.getX(), snail.getY(), snail.getZ(), SoundEvents.GLASS_BREAK, SoundSource.HOSTILE, 0.6F, 1.4F);
   }

   private static DamageSource snailDamageSource(ServerLevel level, Snail snail) {
      Holder<DamageType> type = level.registryAccess()
         .lookupOrThrow(Registries.DAMAGE_TYPE)
         .getOrThrow(ResourceKey.create(Registries.DAMAGE_TYPE, DeathDimension.id("snail_catch")));
      return new DamageSource(type, snail);
   }

   private static void sink(Snail snail) {
      snail.beginDespawn();
      ServerLevel level = (ServerLevel) snail.level();
      level.sendParticles(
         new BlockParticleOption(ParticleTypes.BLOCK, Blocks.TINTED_GLASS.defaultBlockState()),
         snail.getX(),
         snail.getY() + 0.3,
         snail.getZ(),
         24,
         0.3,
         0.3,
         0.3,
         0.0
      );
      level.playSound(null, snail.getX(), snail.getY(), snail.getZ(), SoundEvents.GLASS_BREAK, SoundSource.HOSTILE, 0.6F, 1.4F);
      SINKING.put(snail, (int) num("anim_despawn_sink_ticks", 20));
   }

   // ---------------------------------------------------------------- admin / player commands

   private static boolean validName(String name) {
      if (name.isBlank() || name.length() > 20) {
         return false;
      }
      String lower = name.toLowerCase(java.util.Locale.ROOT);
      for (String banned : WcConfig.list("snails", "name_deny_list")) {
         if (!banned.isBlank() && lower.contains(banned.toLowerCase(java.util.Locale.ROOT))) {
            return false;
         }
      }
      return true;
   }

   private static void renameSnail(MinecraftServer server, ServerPlayer owner, String name) {
      Snails.Data d = data(server);
      Snails.Record rec = d.records.computeIfAbsent(owner.getUUID(), k -> newRecord(d, owner));
      rec.name = name;
      d.setDirty();
      Snail snail = LIVE.get(owner.getUUID());
      if (snail != null) {
         snail.setSnailName(name);
      }
   }

   public static void register() {
      ServerLifecycleEvents.SERVER_STARTED.register(Snails::restoreOnStart);
      CommandRegistrationCallback.EVENT
         .register(
            (dispatcher, ctx, selection) -> dispatcher.register(
               Commands.literal("peco")
                  .then(
                     Commands.literal("snail")
                        .then(
                           Commands.literal("name")
                              .then(
                                 Commands.argument("name", StringArgumentType.greedyString())
                                    .executes(c -> {
                                       CommandSourceStack src = c.getSource();
                                       ServerPlayer self = src.getPlayerOrException();
                                       String name = StringArgumentType.getString(c, "name");
                                       if (!validName(name)) {
                                          src.sendFailure(Component.literal("That name isn't allowed."));
                                          return 0;
                                       }
                                       renameSnail(src.getServer(), self, name);
                                       src.sendSuccess(() -> Component.literal("Your snail is now named " + name + "."), false);
                                       return 1;
                                    })
                              )
                        )
                        .then(
                           Commands.literal("spawn")
                              .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                              .then(
                                 Commands.argument("player", EntityArgument.player())
                                    .executes(c -> {
                                       CommandSourceStack src = c.getSource();
                                       ServerPlayer target = EntityArgument.getPlayer(c, "player");
                                       spawnNear(src.getServer(), target, num("spawn_min_distance", 40), num("spawn_max_distance", 60), null);
                                       src.sendSuccess(() -> Component.literal("Spawned a snail for " + target.getName().getString() + "."), true);
                                       return 1;
                                    })
                              )
                        )
                        .then(
                           Commands.literal("despawn")
                              .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                              .then(
                                 Commands.argument("player", EntityArgument.player())
                                    .executes(c -> {
                                       CommandSourceStack src = c.getSource();
                                       ServerPlayer target = EntityArgument.getPlayer(c, "player");
                                       Snail snail = LIVE.remove(target.getUUID());
                                       if (snail != null) {
                                          snail.discard();
                                       }
                                       src.sendSuccess(() -> Component.literal("Despawned " + target.getName().getString() + "'s snail."), true);
                                       return 1;
                                    })
                              )
                        )
                        .then(
                           Commands.literal("tp")
                              .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                              .then(
                                 Commands.argument("player", EntityArgument.player())
                                    .executes(c -> {
                                       CommandSourceStack src = c.getSource();
                                       ServerPlayer target = EntityArgument.getPlayer(c, "player");
                                       ServerPlayer self = src.getPlayerOrException();
                                       Snail snail = LIVE.get(target.getUUID());
                                       if (snail == null) {
                                          src.sendFailure(Component.literal(target.getName().getString() + " has no active snail."));
                                          return 0;
                                       }
                                       snail.teleportTo((ServerLevel) self.level(), self.getX(), self.getY(), self.getZ(), java.util.Set.of(), self.getYRot(), self.getXRot(), false);
                                       src.sendSuccess(() -> Component.literal("Brought " + target.getName().getString() + "'s snail to you."), true);
                                       return 1;
                                    })
                              )
                        )
                        .then(
                           Commands.literal("debug")
                              .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                              .then(
                                 Commands.argument("player", EntityArgument.player())
                                    .executes(c -> {
                                       CommandSourceStack src = c.getSource();
                                       ServerPlayer target = EntityArgument.getPlayer(c, "player");
                                       Snail snail = LIVE.get(target.getUUID());
                                       if (snail == null) {
                                          src.sendFailure(Component.literal(target.getName().getString() + " has no active snail."));
                                          return 0;
                                       }
                                       double dist = snail.distanceTo(target);
                                       src.sendSuccess(
                                          () -> Component.literal(
                                                snail.debugInfo() + " distToOwner=" + String.format("%.1f", dist)
                                             ),
                                          false
                                       );
                                       return 1;
                                    })
                              )
                        )
                        .then(
                           Commands.literal("clear")
                              .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                              .executes(c -> {
                                 CommandSourceStack src = c.getSource();
                                 for (Snail snail : new ArrayList<>(LIVE.values())) {
                                    snail.discard();
                                 }
                                 LIVE.clear();
                                 src.sendSuccess(() -> Component.literal("Removed every snail."), true);
                                 return 1;
                              })
                        )
                        .then(
                           Commands.literal("pause")
                              .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                              .executes(c -> {
                                 CommandSourceStack src = c.getSource();
                                 data(src.getServer()).globallyPaused = true;
                                 data(src.getServer()).setDirty();
                                 src.sendSuccess(() -> Component.literal("All snails paused."), true);
                                 return 1;
                              })
                        )
                        .then(
                           Commands.literal("resume")
                              .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                              .executes(c -> {
                                 CommandSourceStack src = c.getSource();
                                 data(src.getServer()).globallyPaused = false;
                                 data(src.getServer()).setDirty();
                                 src.sendSuccess(() -> Component.literal("All snails resumed."), true);
                                 return 1;
                              })
                        )
                        .then(
                           Commands.literal("setname")
                              .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                              .then(
                                 Commands.argument("player", EntityArgument.player())
                                    .then(
                                       Commands.argument("name", StringArgumentType.greedyString())
                                          .executes(c -> {
                                             CommandSourceStack src = c.getSource();
                                             ServerPlayer target = EntityArgument.getPlayer(c, "player");
                                             String name = StringArgumentType.getString(c, "name");
                                             if (!validName(name)) {
                                                src.sendFailure(Component.literal("That name isn't allowed."));
                                                return 0;
                                             }
                                             renameSnail(src.getServer(), target, name);
                                             src.sendSuccess(() -> Component.literal(target.getName().getString() + "'s snail is now named " + name + "."), true);
                                             return 1;
                                          })
                                    )
                              )
                        )
                        .then(
                           Commands.literal("preset")
                              .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                              .then(
                                 Commands.argument("player", EntityArgument.player())
                                    .then(
                                       Commands.argument("name", StringArgumentType.greedyString())
                                          .executes(c -> {
                                             CommandSourceStack src = c.getSource();
                                             ServerPlayer target = EntityArgument.getPlayer(c, "player");
                                             String name = StringArgumentType.getString(c, "name");
                                             if (!validName(name)) {
                                                src.sendFailure(Component.literal("That name isn't allowed."));
                                                return 0;
                                             }

                                             Snails.Data d = data(src.getServer());
                                             d.presetNames.put(target.getUUID(), name);
                                             d.setDirty();
                                             if (d.records.containsKey(target.getUUID())) {
                                                renameSnail(src.getServer(), target, name);
                                             }

                                             src.sendSuccess(
                                                () -> Component.literal(
                                                      target.getName().getString() + "'s snail will be named " + name + " when it spawns."
                                                   ),
                                                true
                                             );
                                             return 1;
                                          })
                                    )
                              )
                        )
                        .then(SnailSkins.commands())
                  )
            )
         );
   }

   static final class Record {
      String name = "Gary";
      String dimension = "minecraft:overworld";
      double x;
      double y;
      double z;

      Record() {
      }

      Record(String name, String dimension, double x, double y, double z) {
         this.name = name;
         this.dimension = dimension;
         this.x = x;
         this.y = y;
         this.z = z;
      }
   }

   public static final class Data extends SavedData {
      final Map<UUID, Snails.Record> records = new HashMap<>();
      final Map<UUID, String> presetNames = new HashMap<>();
      boolean active;
      boolean globallyPaused;
   }
}
