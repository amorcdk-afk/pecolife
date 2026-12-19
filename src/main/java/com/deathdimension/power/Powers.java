package com.deathdimension.power;

import com.deathdimension.Abilities;
import com.deathdimension.Buff;
import com.deathdimension.CartoonLogic;
import com.deathdimension.DeathDimension;
import com.deathdimension.Net;
import com.deathdimension.Seasons;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents.AfterRespawn;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.EndTick;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents.StartTracking;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.Disconnect;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.Join;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.storage.LevelResource;

public final class Powers {
   public static final Woolly WOOLLY = new Woolly();
   public static final List<Power> ALL = new ArrayList<>();
   private static final Power AIR_LAUNCH = new AirLaunch();
   private static final Power AIR_DASH = new AirDash();
   private static final Power CAMEL_DASH = new CamelDash();
   private static final Power CRAWL = new Crawl();
   private static final Power CLIMB = new Climb();
   private static final Power STICKY = new Sticky();
   private static final SoulTether SOUL_TETHER = new SoulTether();
   private static final Map<UUID, String> LAST_OWNED = new HashMap<>();
   private static final Codec<Powers.Migration> MIGRATION_CODEC = RecordCodecBuilder.create(
      i -> i.group(
            Codec.BOOL.optionalFieldOf("climb_migrated", false).forGetter(d -> d.climbMigrated),
            Codec.STRING.listOf().optionalFieldOf("pending", List.of()).forGetter(d -> d.pending)
         )
         .apply(i, (m, pe) -> {
            Powers.Migration d = new Powers.Migration();
            d.climbMigrated = m;
            d.pending.addAll(pe);
            return d;
         })
   );
   private static final SavedDataType<Powers.Migration> MIGRATION_TYPE = new SavedDataType(
      DeathDimension.id("power_migration"), Powers.Migration::new, MIGRATION_CODEC, null
   );
   private static final Map<UUID, Net.PowerSync> SYNCED = new HashMap<>();

   private Powers() {
   }

   public static Power byKey(String key) {
      for (Power p : ALL) {
         if (p.key().equals(key)) {
            return p;
         }
      }

      return null;
   }

   public static void register() {
      Woolly.registerShearing();
      PowerTree.register();
      ServerLifecycleEvents.SERVER_STARTED.register(Powers::startClimbMigration);
      EntityTrackingEvents.START_TRACKING.register((StartTracking)(entity, player) -> {
         if (entity instanceof ServerPlayer tp) {
            Net.PowerSync known = SYNCED.get(tp.getUUID());
            if (known != null) {
               ServerPlayNetworking.send(player, known);
            }
         }
      });
      SoulTether.registerCommand(SOUL_TETHER);
      ServerPlayNetworking.registerGlobalReceiver(Net.PowerKey.TYPE, (payload, ctx) -> onKey(ctx.player(), payload.key(), payload.down()));
      ServerTickEvents.END_SERVER_TICK.register((EndTick)server -> {
         long now = server.getTickCount();

         for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (!p.isSpectator() && p.level().dimension() != DeathDimension.REALM) {
               for (Power power : ALL) {
                  if (power.has(p) && Seasons.isPowerAllowed(power.key())) {
                     power.tick(p, now);
                  }
               }
            }
         }

         if (now % 20L == 0L) {
            for (ServerPlayer px : server.getPlayerList().getPlayers()) {
               migrate(px);
               syncOwned(px);
            }
         }

         if (now % 5L == 0L) {
            for (ServerPlayer px : server.getPlayerList().getPlayers()) {
               syncTracked(px);
            }
         }
      });
      ServerPlayConnectionEvents.JOIN.register((Join)(handler, sender, server) -> {
         ServerPlayer joined = handler.getPlayer();
         migrateClimb(server, joined);

         for (Entry<UUID, Integer> e : PlayerFlags.SERVER.entrySet()) {
            ServerPlayNetworking.send(joined, new Net.FlagSync(e.getKey(), e.getValue()));
         }

         migrate(joined);
         LAST_OWNED.remove(joined.getUUID());
         syncOwned(joined);
         SYNCED.remove(joined.getUUID());
         syncTracked(joined);

         for (ServerPlayer o : server.getPlayerList().getPlayers()) {
            Net.PowerSync known = SYNCED.get(o.getUUID());
            if (known != null && o != joined) {
               ServerPlayNetworking.send(joined, known);
            }
         }

         boolean wool = Woolly.layers(joined) > 0 && WOOLLY.has(joined);
         if (wool) {
            setFlag(joined, 4, true);
         }
      });
      ServerPlayConnectionEvents.DISCONNECT.register((Disconnect)(handler, server) -> {
         UUID id = handler.getPlayer().getUUID();

         for (Power power : ALL) {
            power.forget(id);
         }

         LAST_OWNED.remove(id);
         PlayerFlags.SERVER.remove(id);
         SYNCED.remove(id);
         Corruption.forget(id);
         VisualState.clear(id);

         for (ServerPlayer o : server.getPlayerList().getPlayers()) {
            ServerPlayNetworking.send(o, new Net.PowerSync(id, List.of(), List.of(), Map.of()));
         }

         for (ServerPlayer o : server.getPlayerList().getPlayers()) {
            ServerPlayNetworking.send(o, new Net.FlagSync(id, 0));
         }
      });
      ServerPlayerEvents.AFTER_RESPAWN.register((AfterRespawn)(oldPlayer, newPlayer, alive) -> {
         if (!alive) {
            for (Power power : ALL) {
               power.forget(newPlayer.getUUID());
            }

            int keep = Woolly.layers(newPlayer) > 0 ? 4 : 0;
            setFlags(newPlayer, keep);
         }
      });
      CommandRegistrationCallback.EVENT
         .register(
            (CommandRegistrationCallback)(dispatcher, ctx, selection) -> dispatcher.register(
               (LiteralArgumentBuilder)Commands.literal("peco")
                  .then(
                     ((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal("power")
                                    .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)))
                                 .then(
                                    Commands.literal("list")
                                       .executes(
                                          c -> {
                                             ((CommandSourceStack)c.getSource())
                                                .sendSuccess(
                                                   () -> Component.literal("Powers: " + String.join(", ", ALL.stream().map(Power::key).toList())), false
                                                );
                                             return ALL.size();
                                          }
                                       )
                                 ))
                              .then(
                                 Commands.literal("give")
                                    .then(
                                       Commands.argument("player", EntityArgument.player())
                                          .then(
                                             Commands.argument("id", StringArgumentType.word())
                                                .suggests((c, b) -> SharedSuggestionProvider.suggest(ALL.stream().map(Power::key).toList(), b))
                                                .executes(
                                                   c -> {
                                                      ServerPlayer target = EntityArgument.getPlayer(c, "player");
                                                      Power power = byKey(StringArgumentType.getString(c, "id"));
                                                      if (power == null) {
                                                         ((CommandSourceStack)c.getSource())
                                                            .sendFailure(Component.literal("Unknown power. Use /peco power list."));
                                                         return 0;
                                                      } else if (power.level(target) >= power.maxLevel()) {
                                                         ((CommandSourceStack)c.getSource())
                                                            .sendFailure(
                                                               Component.literal(
                                                                  target.getGameProfile().name() + " already has " + power.name() + " at its top level."
                                                               )
                                                            );
                                                         return 0;
                                                      } else {
                                                         power.apply(target);
                                                         ((CommandSourceStack)c.getSource())
                                                            .sendSuccess(
                                                               () -> Component.literal("Gave " + power.name() + " to " + target.getGameProfile().name() + "."),
                                                               true
                                                            );
                                                         return 1;
                                                      }
                                                   }
                                                )
                                          )
                                    )
                              ))
                           .then(
                              Commands.literal("all")
                                 .then(
                                    Commands.argument("player", EntityArgument.player())
                                       .executes(
                                          c -> {
                                             ServerPlayer target = EntityArgument.getPlayer(c, "player");
                                             int n = 0;
                                             Iterator i$ = ALL.iterator();

                                             while (i$.hasNext()) {
                                                for (Power pw = (Power)i$.next(); pw.level(target) < pw.maxLevel(); n++) {
                                                   pw.apply(target);
                                                }
                                             }

                                             int total = n;
                                             ((CommandSourceStack)c.getSource())
                                                .sendSuccess(
                                                   () -> Component.literal(
                                                      "Gave "
                                                         + target.getGameProfile().name()
                                                         + " every power at top level ("
                                                         + total
                                                         + " upgrades). /peco power clear removes them."
                                                   ),
                                                   true
                                                );
                                             return n;
                                          }
                                       )
                                 )
                           ))
                        .then(
                           Commands.literal("clear")
                              .then(
                                 Commands.argument("player", EntityArgument.player())
                                    .executes(
                                       c -> {
                                          ServerPlayer target = EntityArgument.getPlayer(c, "player");
                                          clearAll(target);
                                          ((CommandSourceStack)c.getSource())
                                             .sendSuccess(() -> Component.literal("Cleared every power from " + target.getGameProfile().name() + "."), true);
                                          return 1;
                                       }
                                    )
                              )
                        )
                  )
            )
         );
   }

   private static void migrate(ServerPlayer p) {
      if (Buff.level(p, "flight") > 0) {
         Buff.setLevel(p, "flight", 0);
         if (!AIR_LAUNCH.has(p)) {
            AIR_LAUNCH.apply(p);
         }
      }
   }

   private static void syncOwned(ServerPlayer p) {
      List<String> ids = new ArrayList<>();

      for (Power power : ALL) {
         if (power.has(p) && Seasons.isPowerAllowed(power.key())) {
            ids.add(power.key());
         }
      }

      String joined = String.join(",", ids);
      if (!joined.equals(LAST_OWNED.get(p.getUUID()))) {
         LAST_OWNED.put(p.getUUID(), joined);
         ServerPlayNetworking.send(p, new Net.OwnedPowers(ids));
      }
   }

   private static void onKey(ServerPlayer p, int key, boolean down) {
      if (!CartoonLogic.blocked(p)) {
         if (!p.isSpectator() && p.level().dimension() != DeathDimension.REALM && p.isAlive()) {
            // Every ability has its own key: 0 Camel Dash, 1 Crawl, 2 Climb, 3 Sticky, 4 Air Launch, 5 Air Dash, 6 Shield Bash.
            if (key == 0) {
               if (CAMEL_DASH.has(p) && Seasons.isPowerAllowed(CAMEL_DASH.key())) {
                  CAMEL_DASH.onKey(p, 0, down);
               }
            } else if (key == 4) {
               if (down && AIR_LAUNCH.has(p) && Seasons.isPowerAllowed(AIR_LAUNCH.key())) {
                  AIR_LAUNCH.onKey(p, 4, true);
               }
            } else if (key == 5) {
               if (down && AIR_DASH.has(p) && Seasons.isPowerAllowed(AIR_DASH.key())) {
                  AIR_DASH.onKey(p, 5, true);
               }
            } else if (key == 6) {
               if (down) {
                  Abilities.activate(p);
               }
            } else if (key == 1 && CRAWL.has(p) && Seasons.isPowerAllowed(CRAWL.key())) {
               CRAWL.onKey(p, 1, down);
            } else if (key == 2 && CLIMB.has(p) && Seasons.isPowerAllowed(CLIMB.key())) {
               CLIMB.onKey(p, 2, down);
            } else if (key == 3 && STICKY.has(p) && Seasons.isPowerAllowed(STICKY.key())) {
               STICKY.onKey(p, 3, down);
            }
         }
      }
   }

   public static float modifyDamage(LivingEntity entity, DamageSource source, float amount) {
      if (entity instanceof ServerPlayer p && !(amount <= 0.0F)) {
         for (Power power : ALL) {
            if (power.has(p)) {
               amount = power.modifyDamage(p, source, amount);
            }
         }

         return amount;
      } else {
         return amount;
      }
   }

   public static void clearAll(ServerPlayer p) {
      for (Power power : ALL) {
         power.onRemove(p);
         Buff.setLevel(p, power.key(), 0);
      }

      Buff.setLevel(p, "flight", 0);
      setFlags(p, 0);
      LAST_OWNED.remove(p.getUUID());
      VisualState.clear(p.getUUID());
      syncOwned(p);
      syncTracked(p);
   }

   public static void setFlag(ServerPlayer p, int flag, boolean on) {
      int cur = PlayerFlags.SERVER.getOrDefault(p.getUUID(), 0);
      setFlags(p, on ? cur | flag : cur & ~flag);
   }

   private static void setFlags(ServerPlayer p, int flags) {
      int cur = PlayerFlags.SERVER.getOrDefault(p.getUUID(), 0);
      if (cur != flags) {
         if (flags == 0) {
            PlayerFlags.SERVER.remove(p.getUUID());
         } else {
            PlayerFlags.SERVER.put(p.getUUID(), flags);
         }

         Net.FlagSync packet = new Net.FlagSync(p.getUUID(), flags);

         for (ServerPlayer o : p.level().getServer().getPlayerList().getPlayers()) {
            ServerPlayNetworking.send(o, packet);
         }
      }
   }

   private static void startClimbMigration(MinecraftServer server) {
      Powers.Migration m = (Powers.Migration)server.overworld().getDataStorage().computeIfAbsent(MIGRATION_TYPE);
      if (!m.climbMigrated) {
         m.climbMigrated = true;

         try (Stream<Path> files = Files.list(server.getWorldPath(LevelResource.PLAYER_DATA_DIR))) {
            files.<String>map(f -> f.getFileName().toString()).filter(n -> n.endsWith(".dat")).forEach(n -> m.pending.add(n.substring(0, n.length() - 4)));
         } catch (Exception var7) {
            DeathDimension.LOGGER.warn("Could not list player data for the Climb migration", var7);
         }

         m.setDirty();
      }
   }

   private static void migrateClimb(MinecraftServer server, ServerPlayer p) {
      Powers.Migration m = (Powers.Migration)server.overworld().getDataStorage().computeIfAbsent(MIGRATION_TYPE);
      if (m.pending.remove(p.getUUID().toString())) {
         m.setDirty();
         int old = Buff.level(p, "sticky");
         if (old > 0) {
            Buff.setLevel(p, "climb", Math.max(old, Buff.level(p, "climb")));
            Buff.setLevel(p, "sticky", 0);
         }
      }
   }

   private static void syncTracked(ServerPlayer p) {
      List<String> ids = new ArrayList<>();
      List<Integer> levels = new ArrayList<>();

      boolean visualsOn = Seasons.isEnabled("power_visuals");
      int stacks = 0;

      for (Power power : ALL) {
         int l = power.level(p);
         if (l > 0) {
            stacks += l;
            if (visualsOn && Seasons.isPowerAllowed(power.key())) {
               ids.add(power.key());
               levels.add(l);
            }
         }
      }

      Map<String, Integer> state = new TreeMap<>(VisualState.get(p.getUUID()));

      int stage = Seasons.isEnabled("watcher_corruption") ? Corruption.stage(p, stacks) : 0;
      Corruption.changed(p, stage);
      if (stage > 0) {
         state.put("corruption", stage);
      }

      int wool = WOOLLY.has(p) ? Woolly.layers(p) : 0;
      if (wool > 0) {
         state.put("wool", wool);
      }

      if (SOUL_TETHER.has(p)) {
         UUID partner = SOUL_TETHER.partner(p);
         if (partner != null) {
            state.put("t0", (int)(partner.getMostSignificantBits() >>> 32));
            state.put("t1", (int)partner.getMostSignificantBits());
            state.put("t2", (int)(partner.getLeastSignificantBits() >>> 32));
            state.put("t3", (int)partner.getLeastSignificantBits());
         }
      }

      Net.PowerSync now = new Net.PowerSync(p.getUUID(), ids, levels, state);
      if (!now.equals(SYNCED.get(p.getUUID()))) {
         SYNCED.put(p.getUUID(), now);
         ServerPlayNetworking.send(p, now);

         for (ServerPlayer o : PlayerLookup.tracking(p)) {
            ServerPlayNetworking.send(o, now);
         }
      }
   }

   static {
      ALL.add(CLIMB);
      ALL.add(STICKY);
      ALL.add(AIR_DASH);
      ALL.add(AIR_LAUNCH);
      ALL.add(new Bouncy());
      ALL.add(CAMEL_DASH);
      ALL.add(new NightHeart());
      ALL.add(new Momentum());
      ALL.add(CRAWL);
      ALL.add(WOOLLY);
      ALL.addAll(Ward.all());
      ALL.add(new WatchersEyes());
      ALL.add(new SpikedShield());
      ALL.addAll(AttrPower.all());
      ALL.addAll(TreePowers.all());
      ALL.add(SOUL_TETHER);
      PowerTree.sortAndCheck(ALL);
   }

   public static final class Migration extends SavedData {
      boolean climbMigrated;
      final List<String> pending = new ArrayList<>();
   }
}
