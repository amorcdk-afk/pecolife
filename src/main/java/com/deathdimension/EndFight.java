package com.deathdimension;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.AfterDeath;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.AllowDamage;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents.AfterRespawn;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.EndTick;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents.Before;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ClickEvent.RunCommand;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.level.levelgen.structure.templatesystem.BlockIgnoreProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class EndFight {
   public static final ResourceKey<Level> KEY = ResourceKey.create(Registries.DIMENSION, DeathDimension.id("ascension"));
   private static final Random RNG = new Random();
   private static final int FIGHT = 0;
   private static final int DRAGON = 1;
   private static final int SCENE = 2;
   private static final int RETRY = 3;
   private static final int DEAL = 4;
   private static final int OUTRO = 5;
   private static final int LINE_GAP = 100;
   private static final int RETRY_TICKS = 200;
   private static final int OFFER_GAP = 80;
   private static final int DEAL_TICKS = 1200;
   private static final int LEASH = 30;
   private static long outroStart;
   private static boolean outroAccept;
   private static final Codec<EndFight.Data> CODEC = RecordCodecBuilder.create(
      i -> i.group(
            Codec.BOOL.optionalFieldOf("active", false).forGetter(d -> d.active),
            Codec.INT.optionalFieldOf("attempt", 1).forGetter(d -> d.attempt),
            Codec.INT.optionalFieldOf("phase", 0).forGetter(d -> d.phase),
            Codec.INT.optionalFieldOf("timer", 0).forGetter(d -> d.timer),
            Codec.INT.optionalFieldOf("step", 0).forGetter(d -> d.step),
            Codec.STRING.listOf().optionalFieldOf("companions", List.of()).forGetter(d -> d.companions),
            Codec.STRING.listOf().optionalFieldOf("used", List.of()).forGetter(d -> d.used),
            Codec.STRING.listOf().optionalFieldOf("dead", List.of()).forGetter(d -> d.dead),
            Codec.STRING.listOf().optionalFieldOf("deaths", List.of()).forGetter(d -> d.deaths),
            Codec.STRING.listOf().optionalFieldOf("script", List.of()).forGetter(d -> d.script),
            Codec.STRING.listOf().optionalFieldOf("pending", List.of()).forGetter(d -> d.pending),
            Codec.DOUBLE.optionalFieldOf("lx", 0.0).forGetter(d -> d.lx),
            Codec.DOUBLE.optionalFieldOf("ly", 70.0).forGetter(d -> d.ly),
            Codec.DOUBLE.optionalFieldOf("lz", 0.0).forGetter(d -> d.lz)
         )
         .apply(i, (a, at, ph, ti, st, co, us, de, dt, sc, pe, x, y, z) -> {
            EndFight.Data d = new EndFight.Data();
            d.active = a;
            d.attempt = at;
            d.phase = ph;
            d.timer = ti;
            d.step = st;
            d.companions.addAll(co);
            d.used.addAll(us);
            d.dead.addAll(de);
            d.deaths.addAll(dt);
            d.script.addAll(sc);
            d.pending.addAll(pe);
            d.lx = x;
            d.ly = y;
            d.lz = z;
            return d;
         })
   );
   private static final SavedDataType<EndFight.Data> TYPE = new SavedDataType(DeathDimension.id("endfight"), EndFight.Data::new, CODEC, null);
   private static final Codec<EndFight.Spot> SPOT_CODEC = RecordCodecBuilder.create(
      i -> i.group(
            Codec.BOOL.optionalFieldOf("set", false).forGetter(d -> d.set),
            Codec.STRING.optionalFieldOf("dim", "").forGetter(d -> d.dim),
            Codec.DOUBLE.optionalFieldOf("x", 0.0).forGetter(d -> d.x),
            Codec.DOUBLE.optionalFieldOf("y", 0.0).forGetter(d -> d.y),
            Codec.DOUBLE.optionalFieldOf("z", 0.0).forGetter(d -> d.z),
            Codec.FLOAT.optionalFieldOf("yaw", 0.0F).forGetter(d -> d.yaw),
            Codec.FLOAT.optionalFieldOf("pitch", 0.0F).forGetter(d -> d.pitch)
         )
         .apply(i, (s, dm, x, y, z, yw, pt) -> {
            EndFight.Spot d = new EndFight.Spot();
            d.set = s;
            d.dim = dm;
            d.x = x;
            d.y = y;
            d.z = z;
            d.yaw = yw;
            d.pitch = pt;
            return d;
         })
   );
   private static final SavedDataType<EndFight.Spot> SPOT_TYPE = new SavedDataType(DeathDimension.id("ascension_spot"), EndFight.Spot::new, SPOT_CODEC, null);
   private static final Set<UUID> RESPAWN_IN_END = new HashSet<>();
   private static String chamberProblem = "";

   static EndFight.Data data(MinecraftServer server) {
      return (EndFight.Data)server.overworld().getDataStorage().computeIfAbsent(TYPE);
   }

   static EndFight.Spot spot(MinecraftServer server) {
      return (EndFight.Spot)server.overworld().getDataStorage().computeIfAbsent(SPOT_TYPE);
   }

   private EndFight() {
   }

   private static List<String> L(String key) {
      List<String> l = Watchers.lines().get(key);
      return l == null ? List.of() : l;
   }

   private static String one(String key, String fallback) {
      List<String> l = L(key);
      return l.isEmpty() ? fallback : l.get(RNG.nextInt(l.size()));
   }

   private static ServerPlayer peco(MinecraftServer server) {
      UUID id = Watchers.data(server).owner;
      return id == null ? null : server.getPlayerList().getPlayer(id);
   }

   private static boolean isPeco(MinecraftServer server, UUID id) {
      return id.equals(Watchers.data(server).owner);
   }

   private static boolean usable(ServerPlayer p) {
      return p != null && p.isAlive() && p.gameMode.getGameModeForPlayer() != GameType.SPECTATOR;
   }

   private static ServerPlayer player(MinecraftServer server, String uuid) {
      try {
         return server.getPlayerList().getPlayer(UUID.fromString(uuid));
      } catch (IllegalArgumentException var3) {
         return null;
      }
   }

   private static void warnOps(MinecraftServer server, String msg) {
      DeathDimension.LOGGER.warn(msg);

      for (ServerPlayer p : server.getPlayerList().getPlayers()) {
         if (Commands.hasPermission(Commands.LEVEL_GAMEMASTERS).test(p.createCommandSourceStack())) {
            p.sendSystemMessage(Component.literal(msg).withStyle(ChatFormatting.RED));
         }
      }
   }

   private static void say(MinecraftServer server, String line) {
      server.getPlayerList().broadcastSystemMessage(Watchers.chat(line), false);
   }

   private static void toSpawn(MinecraftServer server, ServerPlayer p) {
      if (p != null) {
         ServerLevel o = server.overworld();
         BlockPos sp = o.getRespawnData().pos();
         o.getChunk(sp.getX() >> 4, sp.getZ() >> 4);
         BlockPos top = o.getHeightmapPos(Types.MOTION_BLOCKING, sp);
         p.resetFallDistance();
         p.teleport(new TeleportTransition(o, Vec3.atBottomCenterOf(top), Vec3.ZERO, p.getYRot(), 0.0F, TeleportTransition.DO_NOTHING));
      }
   }

   private static Vec3 builtChamber(MinecraftServer server, ServerLevel level) {
      int BASE = 64;
      level.getChunk(0, 0);
      boolean built = false;

      for (int y = 64; y < 97 && !built; y++) {
         built = !level.getBlockState(new BlockPos(0, y, 0)).isAir();
      }

      if (!built) {
         BlockPos origin = new BlockPos(-16, 64, -16);
         boolean ok = server.getStructureManager().get(DeathDimension.id("ascension")).map(t -> {
            t.placeInWorld(level, origin, origin, new StructurePlaceSettings().addProcessor(BlockIgnoreProcessor.STRUCTURE_BLOCK), level.getRandom(), 2);
            return true;
         }).orElse(false);
         if (!ok) {
            DeathDimension.LOGGER.error("ascension.nbt missing");
            return null;
         }
      }

      for (int y = 64; y < 104; y++) {
         BlockPos feet = new BlockPos(0, y, 0);
         if (level.getBlockState(feet.below()).isSolid() && level.getBlockState(feet).isAir() && level.getBlockState(feet.above()).isAir()) {
            return new Vec3(0.5, y, 0.5);
         }
      }

      return new Vec3(0.5, 65.0, 0.5);
   }

   private static boolean toChamber(MinecraftServer server, ServerPlayer p) {
      chamberProblem = "";
      EndFight.Spot s = spot(server);
      ServerLevel saved = null;
      if (s.set) {
         try {
            saved = server.getLevel(ResourceKey.create(Registries.DIMENSION, Identifier.parse(s.dim)));
         } catch (Exception var8) {
            saved = null;
         }

         if (saved == null) {
            DeathDimension.LOGGER.warn("The saved chamber spot is in an unknown dimension ({}); using the built chamber", s.dim);
         }
      }

      if (s.set && saved != null) {
         ServerLevel level = server.getLevel(ResourceKey.create(Registries.DIMENSION, Identifier.parse(s.dim)));
         if (level == null) {
            return false;
         } else {
            p.resetFallDistance();
            p.teleport(new TeleportTransition(level, new Vec3(s.x, s.y, s.z), Vec3.ZERO, s.yaw, s.pitch, TeleportTransition.DO_NOTHING));
            return true;
         }
      } else {
         ServerLevel own = server.getLevel(KEY);
         if (own == null) {
            chamberProblem = "The dimension pecolife:ascension is not loaded in this world.";
            DeathDimension.LOGGER.error(chamberProblem);
            return false;
         } else {
            Vec3 at;
            try {
               at = builtChamber(server, own);
            } catch (Exception var7) {
               DeathDimension.LOGGER.error("Could not build the Ascension Chamber", var7);
               chamberProblem = "Building the chamber failed: " + var7;
               return false;
            }

            if (at == null) {
               chamberProblem = "ascension.nbt could not be found in the mod.";
               return false;
            } else {
               p.resetFallDistance();
               p.teleport(new TeleportTransition(own, at, Vec3.ZERO, 0.0F, 0.0F, TeleportTransition.DO_NOTHING));
               return true;
            }
         }
      }
   }

   private static void sendToEnd(MinecraftServer server, List<ServerPlayer> players) {
      ServerLevel end = server.getLevel(Level.END);
      if (end != null) {
         end.getChunk(0, 0);
         int y = end.getHeight(Types.MOTION_BLOCKING, 0, 8) + 1;
         if (end.getEntities(EntityTypeTest.forClass(EnderDragon.class), new AABB(-300.0, 0.0, -300.0, 300.0, 256.0, 300.0), e -> true).isEmpty()) {
            EnderDragon dragon = (EnderDragon)EntityTypes.ENDER_DRAGON.create(end, EntitySpawnReason.EVENT);
            if (dragon != null) {
               dragon.setPos(0.0, 128.0, 0.0);
               end.addFreshEntity(dragon);
            }
         }

         double[] dx = new double[]{0.5, -1.5, 2.5};

         for (int i = 0; i < players.size(); i++) {
            ServerPlayer p = players.get(i);
            Wildcards.forgetVisitor(p.getUUID());
            p.resetFallDistance();
            p.teleport(new TeleportTransition(end, new Vec3(dx[i % dx.length], y, 8.5), Vec3.ZERO, 0.0F, 0.0F, TeleportTransition.DO_NOTHING));
         }
      }
   }

   static void begin(MinecraftServer server, ServerPlayer peco, List<ServerPlayer> others) {
      if (!Seasons.isEnabled("end_fight")) {
         return;
      }
      EndFight.Data d = data(server);
      AscensionDeal.clearWatcher(server);
      d.reset();
      d.active = true;

      for (ServerPlayer p : others) {
         d.companions.add(p.getUUID().toString());
         d.used.add(p.getUUID().toString());
      }

      d.setDirty();
   }

   private static int startSolo(CommandSourceStack src) {
      if (!Seasons.isEnabled("end_fight")) {
         src.sendFailure(Component.literal("Not active this season."));
         return 0;
      }
      MinecraftServer server = src.getServer();
      ServerPlayer peco = peco(server);
      if (!usable(peco)) {
         src.sendFailure(Component.literal("Peco is not set (/peco owner set <name>), offline or dead."));
         return 0;
      } else {
         sendToEnd(server, List.of(peco));
         begin(server, peco, List.of());
         src.sendSuccess(() -> Component.literal("End fight started: Peco alone."), true);
         return 1;
      }
   }

   private static int startByHand(CommandSourceStack src, ServerPlayer a, ServerPlayer b) {
      if (!Seasons.isEnabled("end_fight")) {
         src.sendFailure(Component.literal("Not active this season."));
         return 0;
      }
      MinecraftServer server = src.getServer();
      ServerPlayer peco = peco(server);
      if (!usable(peco)) {
         src.sendFailure(Component.literal("Peco is not set (/peco owner set <name>), offline or dead."));
         return 0;
      } else if (a == b || a == peco || b == peco) {
         src.sendFailure(Component.literal("Pick two different players who are not Peco."));
         return 0;
      } else if (usable(a) && usable(b)) {
         sendToEnd(server, List.of(peco, a, b));
         begin(server, peco, List.of(a, b));
         src.sendSuccess(() -> Component.literal("End fight started."), true);
         return 1;
      } else {
         src.sendFailure(Component.literal("Both companions must be alive and online."));
         return 0;
      }
   }

   private static void onDeath(LivingEntity entity) {
      if (entity.level() instanceof ServerLevel level) {
         MinecraftServer server = level.getServer();
         EndFight.Data d = data(server);
         if (d.active && d.phase == 0) {
            if (entity.getType() != EntityTypes.ENDER_DRAGON) {
               if (entity instanceof ServerPlayer pc && level.dimension() == Level.END && isPeco(server, pc.getUUID())) {
                  RESPAWN_IN_END.add(pc.getUUID());
               } else if (entity instanceof ServerPlayer p && level.dimension() == Level.END) {
                  String id = p.getUUID().toString();
                  boolean known = false;

                  for (String e : d.deaths) {
                     if (e.startsWith(id + ";")) {
                        known = true;
                     }
                  }

                  if (!known) {
                     d.deaths.add(id + ";" + p.getGameProfile().name());
                  }

                  if (d.companions.contains(id) && !d.dead.contains(id)) {
                     d.dead.add(id);
                  }

                  d.setDirty();
                  if (!d.companions.isEmpty() && d.dead.containsAll(d.companions)) {
                     startRetry(server, d);
                  }
               }
            } else {
               ServerPlayer peco = peco(server);
               Vec3 at = peco != null && peco.level().dimension() == Level.END ? peco.position() : entity.position();
               d.lx = at.x;
               d.ly = at.y;
               d.lz = at.z;
               d.phase = 1;
               d.timer = 20;
               d.setDirty();
            }
         }
      }
   }

   private static void startRetry(MinecraftServer server, EndFight.Data d) {
      d.phase = 3;
      d.timer = 200;
      d.pending.clear();
      List<ServerPlayer> pool = eligible(server, d);
      Collections.shuffle(pool, RNG);

      for (int i = 0; i < 2 && i < pool.size(); i++) {
         d.pending.add(pool.get(i).getUUID().toString());
      }

      d.setDirty();
      if (d.pending.size() < 2) {
         noOneLeft(server, d);
      } else {
         say(server, one("endfight_retry", "Again."));
         ServerPlayer peco = peco(server);
         if (usable(peco)) {
            hold(server, peco);
         }
      }
   }

   private static void hold(MinecraftServer server, ServerPlayer peco) {
      Wildcards.forgetVisitor(peco.getUUID());
      FailRealm.visitBriefly(peco);
   }

   private static List<ServerPlayer> eligible(MinecraftServer server, EndFight.Data d) {
      List<ServerPlayer> out = new ArrayList<>();

      for (ServerPlayer p : server.getPlayerList().getPlayers()) {
         if (usable(p) && !isPeco(server, p.getUUID()) && Lives.get(p) >= 2 && !d.used.contains(p.getUUID().toString()) && Wildcards.canBeSent(p)) {
            out.add(p);
         }
      }

      return out;
   }

   private static void noOneLeft(MinecraftServer server, EndFight.Data d) {
      say(server, one("endfight_no_one_left", "There is no one left to spend."));
      ServerPlayer peco = peco(server);
      finish(server, d, peco, false);
   }

   private static void resume(MinecraftServer server, EndFight.Data d) {
      ServerPlayer peco = peco(server);
      if (usable(peco)) {
         List<ServerPlayer> next = new ArrayList<>();

         for (String id : d.pending) {
            ServerPlayer p = player(server, id);
            if (usable(p) && Lives.get(p) >= 2 && Wildcards.canBeSent(p)) {
               next.add(p);
            }
         }

         if (next.size() < 2) {
            List<ServerPlayer> pool = eligible(server, d);
            pool.removeAll(next);
            Collections.shuffle(pool, RNG);

            for (ServerPlayer p : pool) {
               if (next.size() >= 2) {
                  break;
               }

               next.add(p);
            }
         }

         if (next.size() < 2) {
            noOneLeft(server, d);
         } else {
            d.companions.clear();
            d.dead.clear();
            d.pending.clear();

            for (ServerPlayer p : next) {
               d.companions.add(p.getUUID().toString());
               d.used.add(p.getUUID().toString());
            }

            d.attempt++;
            d.phase = 0;
            d.timer = 0;
            d.setDirty();
            List<ServerPlayer> three = new ArrayList<>();
            three.add(peco);
            three.addAll(next);
            peco.removeEffect(MobEffects.DARKNESS);
            sendToEnd(server, three);
         }
      }
   }

   private static void vanish(MinecraftServer server, EndFight.Data d, ServerPlayer peco) {
      ServerLevel end = server.getLevel(Level.END);
      if (end != null) {
         end.playSound(null, d.lx, d.ly, d.lz, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0F, 1.0F);
         String gone = one("endfight_vanish", "He's gone.");

         for (ServerPlayer p : end.players()) {
            if (p != peco) {
               Watchers.whisper(p, gone);
            }
         }
      }

      Wildcards.forgetVisitor(peco.getUUID());
      d.script.clear();
      EndFight.Spot s = spot(server);
      boolean here = toChamber(server, peco);
      if (!here) {
         warnOps(server, "The Ascension Chamber is not set (/peco ascension set). Peco was sent to spawn without the scene.");
         Watchers.whisper(peco, one("endfight_ascension_close", "Go back to your game. We will call you when it is time."));
         finish(server, d, peco, true);
      } else {
         d.script.add(one("endfight_ascension_open", "Again. Just like before."));
         if (d.deaths.isEmpty()) {
            d.script.add(one("endfight_no_deaths", "Everyone survived. How sentimental. It changes nothing."));
         } else {
            List<String> names = new ArrayList<>();

            for (String e : d.deaths) {
               names.add(e.substring(e.indexOf(59) + 1));
            }

            Collections.shuffle(names, RNG);
            List<String> taunts = new ArrayList<>(L("endfight_taunt"));
            Collections.shuffle(taunts, RNG);

            for (int i = 0; i < 3 && i < taunts.size(); i++) {
               d.script.add(taunts.get(i).replace("{player}", names.get(i % names.size())));
            }
         }

         d.phase = 2;
         d.step = 0;
         d.timer = 40;
         d.setDirty();
      }
   }

   private static String chamberDim(MinecraftServer server) {
      EndFight.Spot s = spot(server);
      return s.set ? s.dim : KEY.identifier().toString();
   }

   private static Vec3 appear(MinecraftServer server) {
      EndFight.Spot s = spot(server);
      if (s.set) {
         return new Vec3(s.x, s.y, s.z);
      } else {
         ServerLevel own = server.getLevel(KEY);
         Vec3 at = own == null ? null : builtChamber(server, own);
         return at != null ? at : new Vec3(0.5, 65.0, 0.5);
      }
   }

   private static boolean frozen(MinecraftServer server, Object entity) {
      if (!(entity instanceof ServerPlayer p)) {
         return false;
      } else {
         EndFight.Data d = data(server);
         return d.active
            && (d.phase == 2 || d.phase == 4 || d.phase == 5)
            && isPeco(server, p.getUUID())
            && p.level().dimension().identifier().toString().equals(chamberDim(server));
      }
   }

   private static List<String> lines(String key, String... fallback) {
      List<String> l = L(key);
      return l.isEmpty() ? List.of(fallback) : l;
   }

   private static void startDeal(MinecraftServer server, EndFight.Data d) {
      if (!Seasons.isEnabled("ascension_deal")) {
         finish(server, d, peco(server), false);
         return;
      }
      d.script.clear();
      d.script
         .addAll(
            lines(
               "deal_offer",
               "Enough.",
               "You have stood here twice now, Peco.",
               "Come back to us. Take your place again.",
               "Or stay with them, and see what that costs."
            )
         );
      d.phase = 4;
      d.step = 0;
      d.timer = 40;
      d.setDirty();
      if (!AscensionDeal.portalSet(server, true) || !AscensionDeal.portalSet(server, false)) {
         warnOps(server, "The Watcher portals are not both set (/peco ascension portal join|stay pos1|pos2). Peco gets chat buttons instead.");
      }
   }

   private static void dealTick(MinecraftServer server, EndFight.Data d) {
      ServerPlayer peco = peco(server);
      if (usable(peco)) {
         ServerLevel level = server.getLevel(KEY);
         String dim = chamberDim(server);
         if (!peco.level().dimension().identifier().toString().equals(dim)) {
            toChamber(server, peco);
         } else {
            level = peco.level();
            Vec3 at = appear(server);
            long now = server.getTickCount();
            AscensionDeal.light(server, level, now);
            boolean offering = d.step < d.script.size();
            if (peco.position().distanceTo(at) > leash(server)) {
               peco.connection.teleport(new PositionMoveRotation(at, Vec3.ZERO, 0.0F, 0.0F), Set.of(Relative.Y_ROT, Relative.X_ROT));
            }

            if (offering) {
               if (d.timer > 0) {
                  d.timer--;
                  d.setDirty();
               } else {
                  Watchers.whisper(peco, d.script.get(d.step++));
                  d.timer = 80;
                  if (d.step >= d.script.size()) {
                     d.timer = 1200;
                     peco.sendOverlayMessage(Component.literal("Forward: join them  ·  Back: stay with them").withStyle(ChatFormatting.LIGHT_PURPLE));
                     if (!AscensionDeal.portalSet(server, true) || !AscensionDeal.portalSet(server, false)) {
                        sendButtons(peco);
                     }
                  }

                  d.setDirty();
               }
            } else if (AscensionDeal.inPortal(server, true, peco.getX(), peco.getY(), peco.getZ())) {
               choose(server, d, peco, true, false);
            } else if (AscensionDeal.inPortal(server, false, peco.getX(), peco.getY(), peco.getZ())) {
               choose(server, d, peco, false, false);
            } else if (d.timer > 0) {
               d.timer--;
               if (d.timer % 20 == 0 && d.timer < 1100) {
                  peco.sendOverlayMessage(Component.literal("Choose: " + d.timer / 20 + " s").withStyle(ChatFormatting.LIGHT_PURPLE));
               }

               d.setDirty();
            } else {
               choose(server, d, peco, false, true);
            }
         }
      }
   }

   private static double leash(MinecraftServer server) {
      Vec3 at = appear(server);
      double r = 30.0;

      for (boolean join : new boolean[]{true, false}) {
         r = Math.max(r, AscensionDeal.reach(server, join, at) + 4.0);
      }

      return r;
   }

   private static void sendButtons(ServerPlayer peco) {
      Component join = Component.literal("[Join them]")
         .withStyle(s -> s.withColor(ChatFormatting.LIGHT_PURPLE).withBold(true).withClickEvent(new RunCommand("/peco dealchoice join")));
      Component stay = Component.literal("[Stay with them]")
         .withStyle(s -> s.withColor(ChatFormatting.GOLD).withBold(true).withClickEvent(new RunCommand("/peco dealchoice stay")));
      peco.sendSystemMessage(Component.literal("").append(join).append(Component.literal("   ")).append(stay));
   }

   private static void choose(MinecraftServer server, EndFight.Data d, ServerPlayer peco, boolean accept, boolean timeout) {
      if (timeout) {
         Watchers.whisper(peco, one("deal_timeout", "Silence is an answer."));
      }

      AscensionDeal.set(server, accept ? "accepted" : "declined");
      AscensionDeal.setFate(server, accept ? "accepted" : "declined");
      d.script.clear();
      d.script
         .addAll(
            accept
               ? lines("deal_accept", "Welcome home.", "Your friends will pay for your return.")
               : lines("deal_decline", "Then you are nothing to us.", "We will remember this.")
         );
      d.step = 0;
      d.timer = timeout ? 60 : 20;
      d.phase = 5;
      outroStart = server.getTickCount();
      outroAccept = accept;
      ServerLevel level = peco.level();
      if (accept) {
         AscensionDeal.burst(level, peco.position(), true);
      } else {
         AscensionDeal.shatter(server, level);
      }

      d.setDirty();
   }

   private static void outroTick(MinecraftServer server, EndFight.Data d) {
      ServerPlayer peco = peco(server);
      if (usable(peco)) {
         long t = server.getTickCount() - outroStart;
         if (outroAccept && t < 60L && t % 4L == 0L) {
            AscensionDeal.burst(peco.level(), peco.position(), false);
         }

         if (!outroAccept && t < 60L && t % 3L == 0L) {
            AscensionDeal.carry(peco.level(), peco.position());
         }

         if (d.timer > 0) {
            d.timer--;
            d.setDirty();
         } else {
            if (d.step < d.script.size()) {
               Watchers.whisper(peco, d.script.get(d.step++));
               d.timer = 70;
               d.setDirty();
            } else if (t >= 60L) {
               if (outroAccept) {
                  AscensionDeal.becomeWatcher(server);
               }

               finish(server, d, peco, true);
            }
         }
      }
   }

   private static void finish(MinecraftServer server, EndFight.Data d, ServerPlayer peco, boolean unusedMarker) {
      if (peco != null) {
         peco.removeEffect(MobEffects.DARKNESS);
         toSpawn(server, peco);
      }

      d.reset();
      d.setDirty();
   }

   static void onSessionEnd(MinecraftServer server) {
      EndFight.Data d = data(server);
      if (d.active) {
         List<ServerPlayer> back = new ArrayList<>();
         ServerPlayer peco = peco(server);
         if (peco != null) {
            back.add(peco);
         }

         for (String id : d.companions) {
            ServerPlayer p = player(server, id);
            if (p != null && p.isAlive() && p.level().dimension() == Level.END) {
               back.add(p);
            }
         }

         d.reset();
         d.setDirty();

         for (ServerPlayer p : back) {
            p.removeEffect(MobEffects.DARKNESS);
            toSpawn(server, p);
         }
      }
   }

   private static int info(CommandSourceStack src) {
      if (!Seasons.isEnabled("end_fight")) {
         src.sendFailure(Component.literal("Not active this season."));
         return 0;
      }
      MinecraftServer server = src.getServer();
      EndFight.Data d = data(server);
      if (!d.active) {
         src.sendSuccess(() -> Component.literal("No end fight is running."), false);
         return 1;
      } else {
         List<String> names = new ArrayList<>();

         for (String id : d.companions) {
            ServerPlayer p = player(server, id);
            names.add((p != null ? p.getGameProfile().name() : id) + (d.dead.contains(id) ? " (dead)" : ""));
         }

         List<String> died = new ArrayList<>();

         for (String e : d.deaths) {
            died.add(e.substring(e.indexOf(59) + 1));
         }
         String phase = switch (d.phase) {
            case 1 -> "dragon fell";
            case 2 -> "scene";
            case 3 -> "waiting to retry";
            default -> "fighting";
         };
         src.sendSuccess(
            () -> Component.literal(
               "End fight, attempt "
                  + d.attempt
                  + " ("
                  + phase
                  + ")\nCompanions: "
                  + (names.isEmpty() ? "none" : String.join(", ", names))
                  + "\nDied in the End: "
                  + (died.isEmpty() ? "nobody" : String.join(", ", died))
            ),
            false
         );
         return 1;
      }
   }

   public static void register() {
      CommandRegistrationCallback.EVENT
         .register(
            (CommandRegistrationCallback)(dispatcher, ctx, selection) -> dispatcher.register(
               (LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal("peco")
                        .then(
                           ((LiteralArgumentBuilder)Commands.literal("dealchoice")
                                 .then(Commands.literal("join").executes(c -> dealChoice((CommandSourceStack)c.getSource(), true))))
                              .then(Commands.literal("stay").executes(c -> dealChoice((CommandSourceStack)c.getSource(), false)))
                        ))
                     .then(
                        ((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal("endfight")
                                       .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)))
                                    .then(Commands.literal("solo").executes(c -> startSolo((CommandSourceStack)c.getSource()))))
                                 .then(
                                    ((LiteralArgumentBuilder)Commands.literal("start").executes(c -> startSolo((CommandSourceStack)c.getSource())))
                                       .then(
                                          Commands.argument("p1", EntityArgument.player())
                                             .then(
                                                Commands.argument("p2", EntityArgument.player())
                                                   .executes(
                                                      c -> startByHand(
                                                         (CommandSourceStack)c.getSource(),
                                                         EntityArgument.getPlayer(c, "p1"),
                                                         EntityArgument.getPlayer(c, "p2")
                                                      )
                                                   )
                                             )
                                       )
                                 ))
                              .then(Commands.literal("stop").executes(c -> {
                                 if (!Seasons.isEnabled("end_fight")) {
                                    ((CommandSourceStack)c.getSource()).sendFailure(Component.literal("Not active this season."));
                                    return 0;
                                 }
                                 MinecraftServer server = ((CommandSourceStack)c.getSource()).getServer();
                                 if (!data(server).active) {
                                    ((CommandSourceStack)c.getSource()).sendFailure(Component.literal("No end fight is running."));
                                    return 0;
                                 } else {
                                    onSessionEnd(server);
                                    ((CommandSourceStack)c.getSource()).sendSuccess(() -> Component.literal("End fight stopped."), true);
                                    return 1;
                                 }
                              })))
                           .then(Commands.literal("info").executes(c -> info((CommandSourceStack)c.getSource())))
                     ))
                  .then(
                     ((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal("ascension")
                              .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)))
                           .then(Commands.literal("set").executes(c -> {
                              if (!Seasons.isEnabled("end_fight")) {
                                 ((CommandSourceStack)c.getSource()).sendFailure(Component.literal("Not active this season."));
                                 return 0;
                              }
                              ServerPlayer p = ((CommandSourceStack)c.getSource()).getPlayerOrException();
                              EndFight.Spot s = spot(((CommandSourceStack)c.getSource()).getServer());
                              s.set = true;
                              s.dim = p.level().dimension().identifier().toString();
                              s.x = p.getX();
                              s.y = p.getY();
                              s.z = p.getZ();
                              s.yaw = p.getYRot();
                              s.pitch = p.getXRot();
                              s.setDirty();
                              ((CommandSourceStack)c.getSource()).sendSuccess(() -> Component.literal("Ascension Chamber spot saved in " + s.dim + "."), true);
                              return 1;
                           })))
                        .then(Commands.literal("tp").executes(c -> {
                           if (!Seasons.isEnabled("end_fight")) {
                              ((CommandSourceStack)c.getSource()).sendFailure(Component.literal("Not active this season."));
                              return 0;
                           }
                           ServerPlayer p = ((CommandSourceStack)c.getSource()).getPlayerOrException();
                           if (!toChamber(((CommandSourceStack)c.getSource()).getServer(), p)) {
                              ((CommandSourceStack)c.getSource()).sendFailure(Component.literal("Could not go to the chamber. " + chamberProblem));
                              return 0;
                           } else {
                              return 1;
                           }
                        }))
                  )
            )
         );
      ServerLivingEntityEvents.AFTER_DEATH.register((AfterDeath)(entity, source) -> onDeath(entity));
      ServerPlayerEvents.AFTER_RESPAWN.register((AfterRespawn)(oldPlayer, newPlayer, alive) -> {
         if (RESPAWN_IN_END.remove(newPlayer.getUUID())) {
            MinecraftServer server = newPlayer.level().getServer();
            EndFight.Data d = data(server);
            if (d.active && d.phase == 0) {
               sendToEnd(server, List.of(newPlayer));
            }
         }
      });
      ServerTickEvents.END_SERVER_TICK.register((EndTick)server -> {
         EndFight.Data d = data(server);
         if (d.active) {
            if (d.phase == 1) {
               if (d.timer > 0) {
                  d.timer--;
                  d.setDirty();
                  return;
               }

               ServerPlayer peco = peco(server);
               if (usable(peco)) {
                  vanish(server, d, peco);
               }
            } else if (d.phase == 3) {
               if (d.timer > 0) {
                  d.timer--;
                  d.setDirty();
                  return;
               }

               resume(server, d);
            } else if (d.phase == 2) {
               ServerPlayer peco = peco(server);
               if (peco == null) {
                  return;
               }

               if (frozen(server, peco)) {
                  Vec3 at = appear(server);
                  if (peco.position().distanceTo(at) > leash(server)) {
                     peco.connection.teleport(new PositionMoveRotation(at, Vec3.ZERO, 0.0F, 0.0F), Set.of(Relative.Y_ROT, Relative.X_ROT));
                  }
               }

               if (d.timer > 0) {
                  d.timer--;
                  d.setDirty();
                  return;
               }

               if (d.step < d.script.size()) {
                  Watchers.whisper(peco, d.script.get(d.step++));
                  d.timer = 100;
                  d.setDirty();
               } else {
                  startDeal(server, d);
               }
            } else if (d.phase == 4) {
               dealTick(server, d);
            } else if (d.phase == 5) {
               outroTick(server, d);
            }
         }
      });
      PlayerBlockBreakEvents.BEFORE.register((Before)(level, player, pos, state, be) -> !frozenSide(level, player));
      AttackBlockCallback.EVENT
         .register(
            (AttackBlockCallback)(player, level, hand, pos, dir) -> (InteractionResult)(frozenSide(level, player)
               ? InteractionResult.FAIL
               : InteractionResult.PASS)
         );
      AttackEntityCallback.EVENT
         .register(
            (AttackEntityCallback)(player, level, hand, entity, hit) -> (InteractionResult)(frozenSide(level, player)
               ? InteractionResult.FAIL
               : InteractionResult.PASS)
         );
      UseBlockCallback.EVENT
         .register(
            (UseBlockCallback)(player, level, hand, hit) -> (InteractionResult)(frozenSide(level, player) ? InteractionResult.FAIL : InteractionResult.PASS)
         );
      UseItemCallback.EVENT
         .register((UseItemCallback)(player, level, hand) -> (InteractionResult)(frozenSide(level, player) ? InteractionResult.FAIL : InteractionResult.PASS));
      UseEntityCallback.EVENT
         .register(
            (UseEntityCallback)(player, level, hand, entity, hit) -> (InteractionResult)(frozenSide(level, player)
               ? InteractionResult.FAIL
               : InteractionResult.PASS)
         );
      ServerLivingEntityEvents.ALLOW_DAMAGE
         .register((AllowDamage)(entity, source, amount) -> !(entity.level() instanceof ServerLevel sl && frozen(sl.getServer(), entity)));
   }

   private static int dealChoice(CommandSourceStack src, boolean accept) {
      MinecraftServer server = src.getServer();
      EndFight.Data d = data(server);
      ServerPlayer p = src.getPlayer();
      if (p != null && d.active && d.phase == 4 && d.step >= d.script.size() && isPeco(server, p.getUUID())) {
         choose(server, d, p, accept, false);
         return 1;
      } else {
         src.sendFailure(Component.literal("There is no offer."));
         return 0;
      }
   }

   private static boolean frozenSide(Level level, Object player) {
      return level instanceof ServerLevel sl && frozen(sl.getServer(), player);
   }

   public static final class Data extends SavedData {
      boolean active;
      int attempt = 1;
      int phase;
      int timer;
      int step;
      final List<String> companions = new ArrayList<>();
      final List<String> used = new ArrayList<>();
      final List<String> dead = new ArrayList<>();
      final List<String> deaths = new ArrayList<>();
      final List<String> script = new ArrayList<>();
      final List<String> pending = new ArrayList<>();
      double lx;
      double ly;
      double lz;

      void reset() {
         this.active = false;
         this.attempt = 1;
         this.phase = 0;
         this.timer = 0;
         this.step = 0;
         this.companions.clear();
         this.used.clear();
         this.dead.clear();
         this.deaths.clear();
         this.script.clear();
         this.pending.clear();
      }
   }

   public static final class Spot extends SavedData {
      boolean set;
      String dim = "";
      double x;
      double y;
      double z;
      float yaw;
      float pitch;
   }
}
