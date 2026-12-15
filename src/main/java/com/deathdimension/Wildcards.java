package com.deathdimension;

import com.deathdimension.power.Power;
import com.deathdimension.power.Powers;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.Map.Entry;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.AfterDeath;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents.CopyFrom;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.ServerStarted;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.EndTick;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents.After;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents.Before;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.Join;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.stats.Stats;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class Wildcards {
   private static final String ALL_ID = "all_wildcards";
   private static final String PECO_ALL_ID = "peco_wildcards";
   private static final Random RNG = new Random();
   private static final List<Wildcards.Card> ALL = new ArrayList<>();
   private static Wildcards.Card active;
   private static boolean pickPending;
   private static boolean allDarkRedDone;
   private static final long PICK_DELAY = 1200L;
   private static final long RETURN_TICKS = 18000L;
   private static JsonObject lines;
   private static final List<Object[]> LATER = new ArrayList<>();
   private static final Set<UUID> mercyUsed = new HashSet<>();
   private static final Map<UUID, Wildcards.Return> VISITORS = new HashMap<>();
   private static final Map<UUID, Wildcards.Req> REQUESTS = new HashMap<>();
   private static final List<Wildcards.Deal> DEALS = new ArrayList<>();
   private static final Set<UUID> TRADED = new HashSet<>();
   private static List<String> plannedNext = new ArrayList<>();

   private Wildcards() {
   }

   private static JsonObject lines() {
      if (lines == null) {
         try (Reader r = new InputStreamReader(Wildcards.class.getResourceAsStream("/data/pecolife/wildcards/lines.json"), StandardCharsets.UTF_8)) {
            lines = (JsonObject)new Gson().fromJson(r, JsonObject.class);
         } catch (Exception var5) {
            DeathDimension.LOGGER.error("Could not load wildcards/lines.json", var5);
            lines = new JsonObject();
         }
      }

      return lines;
   }

   static String text(String key, String fallback) {
      return lines().has(key) ? lines().get(key).getAsString() : fallback;
   }

   private static String name(Wildcards.Card c) {
      return cardText(c, "name", c.id);
   }

   private static String flavour(Wildcards.Card c) {
      String o = c.flavourOverride();
      return o != null ? o : cardText(c, "flavour", "");
   }

   private static String cardText(Wildcards.Card c, String field, String fallback) {
      JsonObject cards = lines().has("cards") ? lines().getAsJsonObject("cards") : null;
      return cards != null && cards.has(c.id) ? cards.getAsJsonObject(c.id).get(field).getAsString() : fallback;
   }

   private static void after(MinecraftServer server, long ticks, Runnable r) {
      LATER.add(new Object[]{server.getTickCount() + ticks, r});
   }

   private static boolean is(String id) {
      if (active == null) {
         return false;
      } else if (active.id.equals("all_wildcards")) {
         return !id.equals("all_wildcards");
      } else if (!active.id.equals("peco_wildcards")) {
         return active.id.equals(id);
      } else {
         Wildcards.Card c = byId(id);
         return c != null && c.pool == Wildcards.Pool.PECO && !id.equals("peco_wildcards");
      }
   }

   static boolean noGifts() {
      return is("no_gifts");
   }

   static boolean openHands() {
      return is("open_hands");
   }

   static boolean doubleBoogey() {
      return is("double_boogeyman");
   }

   static boolean secondChance() {
      return is("second_chance");
   }

   static void onBoogeyCured(MinecraftServer server) {
      if (active != null) {
         active.onBoogeyCured(server);
      }
   }

   static double cfg(String card, String key, double def) {
      JsonObject all = lines().has("settings") ? lines().getAsJsonObject("settings") : null;
      if (all != null && all.has(card)) {
         JsonObject o = all.getAsJsonObject(card);
         return o.has(key) ? o.get(key).getAsDouble() : def;
      } else {
         return def;
      }
   }

   static boolean mercy(ServerPlayer p) {
      return is("peco_mercy") && mercyUsed.add(p.getUUID());
   }

   static void onDeath(ServerPlayer victim, ServerPlayer killer) {
      VISITORS.remove(victim.getUUID());
      if (active != null) {
         active.onDeath(victim, killer);
      }
   }

   static void onBoogeyFail(ServerPlayer p) {
      if (Watchers.isOwner(p)) {
         Watchers.Data d = Watchers.data(p.level().getServer());
         d.revenge = true;
         d.setDirty();
      }
   }

   static boolean allowDamage(LivingEntity e, DamageSource src, float amount) {
      return !CartoonLogic.allowDamage(e, src, amount)
         ? false
         : !is("blood_hunger") || !(e instanceof ServerPlayer) || !src.is(DamageTypes.STARVE) || !(e.getHealth() - amount < 2.0F);
   }

   static boolean isVisitor(UUID id) {
      return VISITORS.containsKey(id);
   }

   static void forgetVisitor(UUID id) {
      VISITORS.remove(id);
   }

   static void addMod(ServerPlayer p, Holder<Attribute> attr, String name, double value, Operation op) {
      AttributeInstance inst = p.getAttribute(attr);
      if (inst != null) {
         inst.addOrReplacePermanentModifier(new AttributeModifier(DeathDimension.id(name), value, op));
      }
   }

   static void delMod(ServerPlayer p, Holder<Attribute> attr, String name) {
      AttributeInstance inst = p.getAttribute(attr);
      if (inst != null) {
         inst.removeModifier(DeathDimension.id(name));
      }
   }

   static void toggleMod(ServerPlayer p, Holder<Attribute> attr, String name, double value, Operation op, boolean on) {
      AttributeInstance inst = p.getAttribute(attr);
      if (inst != null) {
         Identifier id = DeathDimension.id(name);
         if (on) {
            if (!inst.hasModifier(id)) {
               inst.addPermanentModifier(new AttributeModifier(id, value, op));
            }
         } else {
            inst.removeModifier(id);
         }
      }
   }

   static void cleanse(ServerPlayer p) {
      delMod(p, Attributes.MAX_HEALTH, "wc_borrowed");
      delMod(p, Attributes.SCALE, "wc_size");
      delMod(p, Attributes.GRAVITY, "wc_gravity");
      delMod(p, Attributes.SAFE_FALL_DISTANCE, "wc_fall");
      delMod(p, Attributes.JUMP_STRENGTH, "wc_nojump");
      delMod(p, Attributes.MOVEMENT_SPEED, "wc_nowalk");
      if (p.entityTags().remove("dd_wc_fog")) {
         p.removeEffect(MobEffects.POISON);
      }

      if (p.entityTags().remove("dd_wc_marked")) {
         p.removeEffect(MobEffects.GLOWING);
      }

      if (p.entityTags().remove("dd_wc_dark")) {
         p.removeEffect(MobEffects.DARKNESS);
      }

      if (p.getHealth() > p.getMaxHealth()) {
         p.setHealth(p.getMaxHealth());
      }
   }

   static boolean canBeSent(ServerPlayer p) {
      ResourceKey<Level> d = p.level().dimension();
      return d != EndFight.KEY && d != FailRealm.KEY && d != DeathDimension.REALM && d != Level.END && !VISITORS.containsKey(p.getUUID());
   }

   private static ServerPlayer ownerPlayer(MinecraftServer server) {
      UUID id = Watchers.data(server).owner;
      ServerPlayer p = id == null ? null : server.getPlayerList().getPlayer(id);
      return p != null && p.isAlive() && p.gameMode.getGameModeForPlayer() != GameType.SPECTATOR && canBeSent(p) ? p : null;
   }

   private static void whisperLater(MinecraftServer server, UUID id, long ticks, Component text) {
      after(server, ticks, () -> {
         ServerPlayer p = server.getPlayerList().getPlayer(id);
         if (p != null) {
            Lore.send(p, text);
         }
      });
   }

   private static List<ServerPlayer> alive(MinecraftServer server) {
      List<ServerPlayer> out = new ArrayList<>();

      for (ServerPlayer p : server.getPlayerList().getPlayers()) {
         if (p.isAlive() && p.gameMode.getGameModeForPlayer() != GameType.SPECTATOR) {
            out.add(p);
         }
      }

      return out;
   }

   private static void defineCards() {
      ALL.clear();
      ALL.add(new Wildcards.Card("blind_hour", Wildcards.Pool.WATCHER) {
         long triggerAt;
         boolean fired;

         @Override
         void start(MinecraftServer s) {
            this.fired = false;
            long room = Math.max(1L, Session.ticksLeft() - 12000L);
            this.triggerAt = Session.elapsedTicks() + (long)(Wildcards.RNG.nextDouble() * room);
         }

         @Override
         void tick(MinecraftServer s) {
            if (!this.fired && Session.running() && Session.elapsedTicks() >= this.triggerAt) {
               this.fired = true;

               for (ServerPlayer p : Wildcards.alive(s)) {
                  p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 12000, 0, false, false, true));
                  p.addTag("dd_wc_dark");
               }
            }
         }
      });
      ALL.add(new Wildcards.Card("borrowed_hearts", Wildcards.Pool.WATCHER) {
         private void apply(ServerPlayer p) {
            Wildcards.addMod(p, Attributes.MAX_HEALTH, "wc_borrowed", -10.0, Operation.ADD_VALUE);
            if (p.getHealth() > p.getMaxHealth()) {
               p.setHealth(p.getMaxHealth());
            }
         }

         @Override
         void start(MinecraftServer s) {
            for (ServerPlayer p : s.getPlayerList().getPlayers()) {
               this.apply(p);
            }
         }

         @Override
         void tick(MinecraftServer s) {
            if (s.getTickCount() % 20 == 0) {
               for (ServerPlayer p : s.getPlayerList().getPlayers()) {
                  this.apply(p);
               }
            }
         }

         @Override
         void onJoin(ServerPlayer p) {
            this.apply(p);
         }
      });
      ALL.add(new Wildcards.Card("the_mark", Wildcards.Pool.WATCHER) {
         UUID marked;

         @Override
         void start(MinecraftServer s) {
            this.marked = null;
         }

         @Override
         void tick(MinecraftServer s) {
            if (s.getTickCount() % 20 == 0) {
               ServerPlayer m = this.marked == null ? null : s.getPlayerList().getPlayer(this.marked);
               if (m == null || !m.isAlive() || m.gameMode.getGameModeForPlayer() == GameType.SPECTATOR) {
                  List<ServerPlayer> pool = Wildcards.alive(s);
                  if (pool.isEmpty()) {
                     return;
                  }

                  m = pool.get(Wildcards.RNG.nextInt(pool.size()));
                  this.marked = m.getUUID();
               }

               m.addTag("dd_wc_marked");
               m.addEffect(new MobEffectInstance(MobEffects.GLOWING, 100, 0, false, false, true));
            }
         }

         @Override
         void onDeath(ServerPlayer victim, ServerPlayer killer) {
            if (victim.getUUID().equals(this.marked)) {
               if (killer != null) {
                  TaskSystem.offerRewardChoice(killer, 1);
               }

               this.marked = null;
            }
         }

         @Override
         void stop(MinecraftServer s) {
            this.marked = null;
         }
      });
      ALL.add(new Wildcards.Card("glass_rain", Wildcards.Pool.WATCHER) {
         long nextAt;

         @Override
         void start(MinecraftServer s) {
            this.nextAt = s.getTickCount() + 12000 + Wildcards.RNG.nextInt(6001);
         }

         @Override
         void tick(MinecraftServer s) {
            long t = s.getTickCount();
            if (t >= this.nextAt) {
               this.nextAt = t + 12000L + Wildcards.RNG.nextInt(6001);
               List<ServerPlayer> pool = new ArrayList<>();

               for (ServerPlayer p : Wildcards.alive(s)) {
                  boolean inRooms = p.level().dimension() == FailRealm.KEY || p.level().dimension() == DeathDimension.REALM;
                  boolean inCombat = p.tickCount - p.getLastHurtByMobTimestamp() < 200 || p.tickCount - p.getLastHurtMobTimestamp() < 200;
                  if (!inRooms && !inCombat && !Wildcards.VISITORS.containsKey(p.getUUID())) {
                     pool.add(p);
                  }
               }

               if (!pool.isEmpty()) {
                  ServerPlayer px = pool.get(Wildcards.RNG.nextInt(pool.size()));
                  Wildcards.VISITORS.put(px.getUUID(), new Wildcards.Return(px.level().dimension(), px.position(), px.getYRot(), px.getXRot(), t + 1200L));
                  FailRealm.visitBriefly(px);
                  List<String> arrival = Watchers.lines().getOrDefault("arrival", List.of());
                  if (!arrival.isEmpty()) {
                     Watchers.whisper(px, arrival.get(Wildcards.RNG.nextInt(arrival.size())));
                  }
               }
            }
         }
      });
      ALL.add(
         new Wildcards.Card("return_to_end", Wildcards.Pool.WATCHER) {
            long triggerAt;
            boolean fired;
            int waitHint;
            final Set<UUID> sent = new HashSet<>();

            void hint(MinecraftServer s, String msg) {
               if (this.waitHint++ % 600 == 0) {
                  DeathDimension.LOGGER.info(msg);

                  for (ServerPlayer p : s.getPlayerList().getPlayers()) {
                     if (Commands.hasPermission(Commands.LEVEL_GAMEMASTERS).test(p.createCommandSourceStack())) {
                        p.sendSystemMessage(Component.literal(msg).withStyle(ChatFormatting.GRAY));
                     }
                  }
               }
            }

            @Override
            void start(MinecraftServer s) {
               this.fired = false;
               this.sent.clear();
               long room = Math.max(1L, Session.ticksLeft() - 18000L);
               this.triggerAt = Session.running() ? Session.elapsedTicks() + (long)(Wildcards.RNG.nextDouble() * room) : 0L;
            }

            @Override
            void tick(MinecraftServer s) {
               if (!this.fired && (!Session.running() || Session.elapsedTicks() >= this.triggerAt)) {
                  ServerLevel end = s.getLevel(Level.END);
                  ServerPlayer peco = Wildcards.ownerPlayer(s);
                  if (end != null && peco != null) {
                     List<ServerPlayer> others = new ArrayList<>();

                     for (ServerPlayer p : Wildcards.alive(s)) {
                        if (p != peco && Lives.get(p) >= 2 && Wildcards.canBeSent(p)) {
                           others.add(p);
                        }
                     }

                     if (others.isEmpty()) {
                        for (ServerPlayer px : Wildcards.alive(s)) {
                           if (px != peco && Wildcards.canBeSent(px)) {
                              others.add(px);
                           }
                        }
                     }

                     this.waitHint = 0;
                     this.fired = true;
                     Collections.shuffle(others, Wildcards.RNG);
                     others = new ArrayList<>(others.subList(0, Math.min(2, others.size())));
                     end.getChunk(0, 0);
                     int y = end.getHeight(Types.MOTION_BLOCKING, 0, 8) + 1;
                     if (end.getEntities(EntityTypeTest.forClass(EnderDragon.class), new AABB(-300.0, 0.0, -300.0, 300.0, 256.0, 300.0), e -> true).isEmpty()) {
                        EnderDragon dragon = (EnderDragon)EntityTypes.ENDER_DRAGON.create(end, EntitySpawnReason.EVENT);
                        if (dragon != null) {
                           dragon.setPos(0.0, 128.0, 0.0);
                           end.addFreshEntity(dragon);
                        }
                     }

                     List<ServerPlayer> three = new ArrayList<>();
                     three.add(peco);
                     three.addAll(others);
                     long back = s.getTickCount() + 18000L;
                     double[] dx = new double[]{0.5, -1.5, 2.5};

                     for (int i = 0; i < three.size(); i++) {
                        ServerPlayer pxx = three.get(i);
                        Wildcards.VISITORS
                           .put(pxx.getUUID(), new Wildcards.Return(pxx.level().dimension(), pxx.position(), pxx.getYRot(), pxx.getXRot(), back));
                        this.sent.add(pxx.getUUID());
                        pxx.resetFallDistance();
                        pxx.teleport(new TeleportTransition(end, new Vec3(dx[i], y, 8.5), Vec3.ZERO, 0.0F, 0.0F, TeleportTransition.DO_NOTHING));
                     }

                     EndFight.begin(s, peco, others);
                     JsonArray arrival = Wildcards.lines().has("return_arrival") ? Wildcards.lines().getAsJsonArray("return_arrival") : new JsonArray();
                     int[] when = new int[]{40, 100, 180};

                     for (int i = 0; i < arrival.size() && i < when.length; i++) {
                        String line = arrival.get(i).getAsString();

                        for (ServerPlayer pxx : three) {
                           Wildcards.whisperLater(s, pxx.getUUID(), (long)when[i], Watchers.chatless(line));
                        }
                     }

                     for (ServerPlayer pxx : others) {
                        Wildcards.whisperLater(s, pxx.getUUID(), 240L, Watchers.peco(Wildcards.text("return_peco", "Stay close to me. I've done this before.")));
                     }

                     for (ServerPlayer pxx : others) {
                        if (Watchers.isFriend(pxx)) {
                           Wildcards.whisperLater(
                              s, peco.getUUID(), 300L, Watchers.chatless(Wildcards.text("return_friend", "Careful, Peco. Some things should stay forgotten."))
                           );
                           break;
                        }
                     }
                  } else {
                     this.hint(s, "Return to the End is waiting: Peco is not set (/peco owner set <name>), offline, dead or busy.");
                  }
               }
            }

            @Override
            void onDragonDeath(MinecraftServer s) {
               for (ServerPlayer p : s.getPlayerList().getPlayers()) {
                  Watchers.whisper(p, Wildcards.text("return_dragon", "Again. Just like before. Interesting…"));
               }

               long now = s.getTickCount();

               for (UUID id : this.sent) {
                  ServerPlayer p = s.getPlayerList().getPlayer(id);
                  if (p != null) {
                     p.addTag("dd_wc_extra");
                  }

                  Wildcards.VISITORS
                     .computeIfPresent(id, (k, r) -> new Wildcards.Return(r.level(), r.pos(), r.yRot(), r.xRot(), Math.min(r.due(), now + 600L)));
               }
            }

            @Override
            void stop(MinecraftServer s) {
               this.sent.clear();
            }
         }
      );
      ALL.add(new Wildcards.Card("no_gifts", Wildcards.Pool.WATCHER) {});
      ALL.add(new Wildcards.Card("double_boogeyman", Wildcards.Pool.WATCHER) {});
      ALL.add(new Wildcards.Card("peco_mercy", Wildcards.Pool.PECO) {
         @Override
         void start(MinecraftServer s) {
            if (Session.elapsedTicks() < 1240L) {
               Wildcards.mercyUsed.clear();
            }
         }

         @Override
         void stop(MinecraftServer s) {
            Wildcards.mercyUsed.clear();
         }
      });
      ALL.add(new Wildcards.Card("open_hands", Wildcards.Pool.PECO) {});
      ALL.add(new Wildcards.Card("second_chance", Wildcards.Pool.PECO) {});
      ALL.add(new Wildcards.Card("peco_trade", Wildcards.Pool.PECO) {
         @Override
         void stop(MinecraftServer s) {
            Wildcards.REQUESTS.clear();
            Wildcards.DEALS.clear();
            Wildcards.TRADED.clear();
         }
      });
      ALL.add(new Wildcards.Card("size_shift", Wildcards.Pool.CHAOS) {
         private void apply(ServerPlayer p) {
            AttributeInstance inst = p.getAttribute(Attributes.SCALE);
            if (inst != null && inst.getModifier(DeathDimension.id("wc_size")) == null) {
               Wildcards.addMod(p, Attributes.SCALE, "wc_size", -0.4 + Wildcards.RNG.nextDouble() * 0.8, Operation.ADD_MULTIPLIED_BASE);
            }
         }

         @Override
         void start(MinecraftServer s) {
            for (ServerPlayer p : s.getPlayerList().getPlayers()) {
               this.apply(p);
            }
         }

         @Override
         void tick(MinecraftServer s) {
            if (s.getTickCount() % 40 == 0) {
               for (ServerPlayer p : s.getPlayerList().getPlayers()) {
                  this.apply(p);
               }
            }
         }

         @Override
         void onJoin(ServerPlayer p) {
            this.apply(p);
         }
      });
      ALL.add(new Wildcards.Card("low_gravity", Wildcards.Pool.CHAOS) {
         private void apply(ServerPlayer p) {
            Wildcards.addMod(p, Attributes.GRAVITY, "wc_gravity", -0.6, Operation.ADD_MULTIPLIED_BASE);
            Wildcards.addMod(p, Attributes.SAFE_FALL_DISTANCE, "wc_fall", 20.0, Operation.ADD_VALUE);
         }

         @Override
         void start(MinecraftServer s) {
            for (ServerPlayer p : s.getPlayerList().getPlayers()) {
               this.apply(p);
            }
         }

         @Override
         void tick(MinecraftServer s) {
            if (s.getTickCount() % 40 == 0) {
               for (ServerPlayer p : s.getPlayerList().getPlayers()) {
                  this.apply(p);
               }
            }
         }

         @Override
         void onJoin(ServerPlayer p) {
            this.apply(p);
         }
      });
      ALL.add(
         new Wildcards.Card("swap", Wildcards.Pool.CHAOS) {
            long swapAt;
            ServerPlayer a;
            ServerPlayer b;

            @Override
            void start(MinecraftServer s) {
               this.swapAt = s.getTickCount() + 18000;
               this.a = null;
               this.b = null;
            }

            @Override
            void tick(MinecraftServer s) {
               long t = s.getTickCount();
               if (this.a == null && t >= this.swapAt - 100L) {
                  Map<ResourceKey<Level>, List<ServerPlayer>> byDim = new HashMap<>();

                  for (ServerPlayer p : Wildcards.alive(s)) {
                     ResourceKey<Level> d = p.level().dimension();
                     if (d != FailRealm.KEY && d != DeathDimension.REALM) {
                        byDim.computeIfAbsent(d, k -> new ArrayList<>()).add(p);
                     }
                  }

                  List<List<ServerPlayer>> groups = new ArrayList<>();

                  for (List<ServerPlayer> g : byDim.values()) {
                     if (g.size() >= 2) {
                        groups.add(g);
                     }
                  }

                  if (groups.isEmpty()) {
                     this.swapAt = t + 1200L;
                  } else {
                     List<ServerPlayer> gx = groups.get(Wildcards.RNG.nextInt(groups.size()));
                     Collections.shuffle(gx, Wildcards.RNG);
                     this.a = gx.get(0);
                     this.b = gx.get(1);
                     Watchers.whisper(this.a, "The ground shifts…");
                     Watchers.whisper(this.b, "The ground shifts…");
                     this.swapAt = Math.max(this.swapAt, t + 100L);
                  }
               } else {
                  if (this.a != null && t >= this.swapAt) {
                     if (this.a.isAlive()
                        && this.b.isAlive()
                        && !this.a.hasDisconnected()
                        && !this.b.hasDisconnected()
                        && this.a.level().dimension() == this.b.level().dimension()) {
                        Vec3 pa = this.a.position();
                        Vec3 pb = this.b.position();
                        float ya = this.a.getYRot();
                        float xa = this.a.getXRot();
                        float yb = this.b.getYRot();
                        float xb = this.b.getXRot();
                        ServerLevel la = this.a.level();
                        ServerLevel lb = this.b.level();
                        this.a.teleport(new TeleportTransition(lb, pb, Vec3.ZERO, yb, xb, TeleportTransition.DO_NOTHING));
                        this.b.teleport(new TeleportTransition(la, pa, Vec3.ZERO, ya, xa, TeleportTransition.DO_NOTHING));
                     }

                     this.a = null;
                     this.b = null;
                     this.swapAt = t + 18000L;
                  }
               }
            }

            @Override
            void stop(MinecraftServer s) {
               this.a = null;
               this.b = null;
            }
         }
      );
      ALL.add(new Wildcards.Card("blood_hunger", Wildcards.Pool.CHAOS) {
         final Map<UUID, Integer> food = new HashMap<>();
         final Map<UUID, Float> sat = new HashMap<>();

         @Override
         void tick(MinecraftServer s) {
            for (ServerPlayer p : s.getPlayerList().getPlayers()) {
               UUID id = p.getUUID();
               if (p.isAlive() && p.tickCount >= 5) {
                  int f = p.getFoodData().getFoodLevel();
                  float sa = p.getFoodData().getSaturationLevel();
                  Integer lastF = this.food.get(id);
                  Float lastS = this.sat.get(id);
                  if (lastF != null && f > lastF) {
                     p.getFoodData().setFoodLevel(lastF);
                     f = lastF;
                  }

                  if (lastS != null && sa > lastS) {
                     p.getFoodData().setSaturation(lastS);
                     sa = lastS;
                  }

                  this.food.put(id, f);
                  this.sat.put(id, sa);
               } else {
                  this.food.remove(id);
                  this.sat.remove(id);
               }
            }
         }

         @Override
         void onDeath(ServerPlayer victim, ServerPlayer killer) {
            if (killer != null) {
               killer.getFoodData().setFoodLevel(20);
               killer.getFoodData().setSaturation(20.0F);
               this.food.put(killer.getUUID(), 20);
               this.sat.put(killer.getUUID(), 20.0F);
            }
         }

         @Override
         void stop(MinecraftServer s) {
            this.food.clear();
            this.sat.clear();
         }
      });
      ALL.add(new Wildcards.Card("mob_surge", Wildcards.Pool.CHAOS) {
         final List<EntityType<? extends Mob>> TYPES = List.of(EntityTypes.ZOMBIE, EntityTypes.SKELETON, EntityTypes.SPIDER);

         @Override
         void tick(MinecraftServer s) {
            if (s.getTickCount() % 400 == 0) {
               for (ServerPlayer p : Wildcards.alive(s)) {
                  ServerLevel level = p.level();
                  if (level.dimension() == Level.OVERWORLD) {
                     AABB near = p.getBoundingBox().inflate(40.0);
                     if (level.getEntitiesOfClass(Monster.class, near).size() < 12) {
                        for (int i = 0; i < 2; i++) {
                           double ang = Wildcards.RNG.nextDouble() * Math.PI * 2.0;
                           double dist = 20.0 + Wildcards.RNG.nextDouble() * 8.0;
                           int x = (int)Math.floor(p.getX() + Math.cos(ang) * dist);
                           int z = (int)Math.floor(p.getZ() + Math.sin(ang) * dist);
                           if (level.hasChunkAt(new BlockPos(x, 64, z))) {
                              int y = level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                              BlockPos pos = new BlockPos(x, y, z);
                              if (level.getBlockState(pos).isAir() && level.getBlockState(pos.below()).isSolid()) {
                                 Mob mob = (Mob)this.TYPES.get(Wildcards.RNG.nextInt(this.TYPES.size())).create(level, EntitySpawnReason.EVENT);
                                 if (mob != null) {
                                    mob.setPos(x + 0.5, y, z + 0.5);
                                    level.addFreshEntity(mob);
                                 }
                              }
                           }
                        }
                     }
                  }
               }
            }
         }
      });
      ALL.add(
         new Wildcards.Card("capped", Wildcards.Pool.WATCHER) {
            static final String[] NAMES = new String[]{"jumps", "sprinting", "walking", "block breaks", "block placements"};
            final Map<UUID, int[]> used = new HashMap<>();
            final Map<UUID, int[]> warned = new HashMap<>();
            final Map<UUID, Integer> lastJumps = new HashMap<>();
            final Map<UUID, Vec3> lastPos = new HashMap<>();

            int[] max() {
               return new int[]{
                  (int)Wildcards.cfg("capped", "jumps", 300.0),
                  (int)(Wildcards.cfg("capped", "sprint_minutes", 8.0) * 1200.0),
                  (int)(Wildcards.cfg("capped", "walk_minutes", 25.0) * 1200.0),
                  (int)Wildcards.cfg("capped", "breaks", 400.0),
                  (int)Wildcards.cfg("capped", "places", 400.0)
               };
            }

            int[] u(UUID id) {
               return this.used.computeIfAbsent(id, k -> new int[5]);
            }

            void check(ServerPlayer p, int i) {
               int[] max = this.max();
               int left = max[i] - this.u(p.getUUID())[i];
               double frac = max[i] <= 0 ? 0.0 : (double)left / max[i];
               JsonArray w = Wildcards.lines().has("settings")
                     && Wildcards.lines().getAsJsonObject("settings").has("capped")
                     && Wildcards.lines().getAsJsonObject("settings").getAsJsonObject("capped").has("warn_percents")
                  ? Wildcards.lines().getAsJsonObject("settings").getAsJsonObject("capped").getAsJsonArray("warn_percents")
                  : null;
               double p1 = w != null && w.size() > 0 ? w.get(0).getAsDouble() / 100.0 : 0.25;
               double p2 = w != null && w.size() > 1 ? w.get(1).getAsDouble() / 100.0 : 0.1;
               int stage = left <= 0 ? 3 : (frac <= p2 ? 2 : (frac <= p1 ? 1 : 0));
               int[] wn = this.warned.computeIfAbsent(p.getUUID(), k -> new int[5]);
               if (stage > wn[i]) {
                  wn[i] = stage;
                  if (stage == 3) {
                     p.sendOverlayMessage(
                        Component.literal("Capped: no more " + NAMES[i] + " this session.")
                           .withStyle(new ChatFormatting[]{ChatFormatting.RED, ChatFormatting.BOLD})
                     );
                  } else {
                     p.sendOverlayMessage(
                        Component.literal("Capped: " + (int)Math.round(frac * 100.0) + "% of your " + NAMES[i] + " left.").withStyle(ChatFormatting.YELLOW)
                     );
                  }
               }
            }

            @Override
            void tick(MinecraftServer s) {
               long t = s.getTickCount();
               int[] max = this.max();

               for (ServerPlayer p : Wildcards.alive(s)) {
                  UUID id = p.getUUID();
                  int[] u = this.u(id);
                  int jumps = p.getStats().getValue(Stats.CUSTOM.get(Stats.JUMP));
                  Integer lj = this.lastJumps.put(id, jumps);
                  if (lj != null && jumps > lj && u[0] < max[0]) {
                     u[0] = Math.min(max[0], u[0] + jumps - lj);
                     this.check(p, 0);
                  }

                  if (p.isSprinting() && u[1] < max[1]) {
                     u[1]++;
                     if (u[1] % 20 == 0 || u[1] >= max[1]) {
                        this.check(p, 1);
                     }
                  }

                  Vec3 last = this.lastPos.put(id, p.position());
                  if (last != null && p.onGround() && !p.isSprinting() && p.getVehicle() == null && u[2] < max[2]) {
                     double dx = p.getX() - last.x;
                     double dz = p.getZ() - last.z;
                     if (dx * dx + dz * dz > 1.0E-4) {
                        u[2]++;
                        if (u[2] % 20 == 0 || u[2] >= max[2]) {
                           this.check(p, 2);
                        }
                     }
                  }

                  Wildcards.toggleMod(p, Attributes.JUMP_STRENGTH, "wc_nojump", -1.0, Operation.ADD_VALUE, u[0] >= max[0]);
                  boolean sprintOk = u[1] < max[1];
                  Wildcards.toggleMod(
                     p, Attributes.MOVEMENT_SPEED, "wc_nowalk", -1.0, Operation.ADD_MULTIPLIED_TOTAL, u[2] >= max[2] && (!sprintOk || !p.isSprinting())
                  );
                  if (!sprintOk) {
                     if (p.isSprinting()) {
                        p.setSprinting(false);
                     }

                     if (t % 10L == 0L) {
                        ServerPlayNetworking.send(p, new Net.SprintBlock(20));
                     }
                  }

                  if (t % 10L == 0L) {
                     int[] left = new int[]{max[0] - u[0], (max[1] - u[1] + 19) / 20, (max[2] - u[2] + 19) / 20, max[3] - u[3], max[4] - u[4]};
                     int[] total = new int[]{max[0], max[1] / 20, max[2] / 20, max[3], max[4]};
                     ServerPlayNetworking.send(p, new Net.Capped(left, total));
                  }
               }
            }

            @Override
            boolean allowBreak(ServerPlayer p) {
               if (this.u(p.getUUID())[3] < this.max()[3]) {
                  return true;
               } else {
                  this.check(p, 3);
                  return false;
               }
            }

            @Override
            void afterBreak(ServerPlayer p, ServerLevel level, BlockPos pos, BlockState state) {
               this.u(p.getUUID())[3]++;
               this.check(p, 3);
            }

            @Override
            boolean tryPlace(ServerPlayer p) {
               int[] u = this.u(p.getUUID());
               if (u[4] >= this.max()[4]) {
                  this.check(p, 4);
                  return false;
               } else {
                  u[4]++;
                  this.check(p, 4);
                  return true;
               }
            }

            @Override
            void stop(MinecraftServer s) {
               this.used.clear();
               this.warned.clear();
               this.lastJumps.clear();
               this.lastPos.clear();

               for (ServerPlayer p : s.getPlayerList().getPlayers()) {
                  ServerPlayNetworking.send(p, new Net.Capped(new int[0], new int[0]));
                  ServerPlayNetworking.send(p, new Net.SprintBlock(0));
               }
            }
         }
      );
      ALL.add(new Wildcards.Card("watchers_hand", Wildcards.Pool.WATCHER) {
         @Override
         void onBoogeyCured(MinecraftServer s) {
            if (Boogey.chooseAnother(s)) {
               s.getPlayerList().broadcastSystemMessage(Watchers.chat(Wildcards.text("watchers_hand_another", "Another.")), false);
            }
         }
      });
      ALL.add(new Wildcards.Card("the_fog", Wildcards.Pool.WATCHER) {
         long startTick;

         float height(MinecraftServer s) {
            double el;
            double total;
            if (Session.running()) {
               el = Session.elapsedTicks();
               total = el + Session.ticksLeft();
            } else {
               el = s.getTickCount() - this.startTick;
               total = Wildcards.cfg("the_fog", "fallback_session_minutes", 120.0) * 1200.0;
            }

            double p = total <= 0.0 ? 0.0 : Math.max(0.0, Math.min(1.0, el / total));
            double y0 = Wildcards.cfg("the_fog", "start_y", 0.0);
            double top = Wildcards.cfg("the_fog", "max_y", 80.0);
            double gone = Wildcards.cfg("the_fog", "gone_y", -64.0);
            double peak = Wildcards.cfg("the_fog", "peak_at", 0.5);
            double hold = Wildcards.cfg("the_fog", "hold_until", 0.75);
            if (p < peak) {
               return (float)(y0 + (top - y0) * (p / peak));
            } else {
               return p < hold ? (float)top : (float)(top + (gone - top) * ((p - hold) / (1.0 - hold)));
            }
         }

         @Override
         void start(MinecraftServer s) {
            this.startTick = s.getTickCount();
            float y = this.height(s);

            for (ServerPlayer p : s.getPlayerList().getPlayers()) {
               ServerPlayNetworking.send(p, new Net.FogSync(y, true));
            }
         }

         @Override
         void onJoin(ServerPlayer p) {
            MinecraftServer s = p.level().getServer();
            if (s != null) {
               ServerPlayNetworking.send(p, new Net.FogSync(this.height(s), true));
            }
         }

         @Override
         void tick(MinecraftServer s) {
            long t = s.getTickCount();
            float y = this.height(s);
            if (t % 20L == 0L) {
               for (ServerPlayer p : s.getPlayerList().getPlayers()) {
                  ServerPlayNetworking.send(p, new Net.FogSync(y, true));
               }
            }

            if (t % Math.max(1L, (long)Wildcards.cfg("the_fog", "poison_every_ticks", 40.0)) == 0L) {
               int dur = (int)Wildcards.cfg("the_fog", "poison_duration_ticks", 80.0);

               for (ServerPlayer p : Wildcards.alive(s)) {
                  if (p.level().dimension() == Level.OVERWORLD && p.getY() < y) {
                     p.addEffect(new MobEffectInstance(MobEffects.POISON, dur, 0, false, true, true));
                     p.addTag("dd_wc_fog");
                  }
               }
            }
         }

         @Override
         void stop(MinecraftServer s) {
            for (ServerPlayer p : s.getPlayerList().getPlayers()) {
               ServerPlayNetworking.send(p, new Net.FogSync(0.0F, false));
            }
         }
      });
      ALL.add(
         new Wildcards.Card("infection", Wildcards.Pool.CHAOS) {
            @Override
            void afterBreak(ServerPlayer p, ServerLevel level, BlockPos pos, BlockState state) {
               boolean stone = state.is(BlockTags.BASE_STONE_OVERWORLD)
                  || state.is(Blocks.COBBLESTONE)
                  || state.is(Blocks.COBBLED_DEEPSLATE)
                  || state.is(Blocks.DEEPSLATE);
               if (stone && !(Wildcards.RNG.nextDouble() * 100.0 >= Wildcards.cfg("infection", "chance_percent", 4.0))) {
                  Mob fish = (Mob)EntityTypes.SILVERFISH.create(level, EntitySpawnReason.EVENT);
                  if (fish != null) {
                     fish.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
                     level.addFreshEntity(fish);
                  }
               }
            }
         }
      );
      ALL.add(new Wildcards.Card("cartoon_logic", Wildcards.Pool.CHAOS) {
         @Override
         void start(MinecraftServer s) {
            CartoonLogic.start(s);
         }

         @Override
         void tick(MinecraftServer s) {
            CartoonLogic.tick(s);
         }

         @Override
         void onJoin(ServerPlayer p) {
            CartoonLogic.sync(p);
         }

         @Override
         void stop(MinecraftServer s) {
            CartoonLogic.stop(s);
         }
      });
      ALL.add(new Wildcards.Card("the_wind", Wildcards.Pool.CHAOS) {
         @Override
         void start(MinecraftServer s) {
            WindWildcard.start(s);
         }

         @Override
         void tick(MinecraftServer s) {
            WindWildcard.tick(s);
         }

         @Override
         void onJoin(ServerPlayer p) {
            WindWildcard.sync(p);
         }

         @Override
         void stop(MinecraftServer s) {
            WindWildcard.stop(s);
         }
      });
      ALL.add(new Wildcards.Card("the_herd", Wildcards.Pool.CHAOS) {
         @Override
         void start(MinecraftServer s) {
            HerdWildcard.start(s);
         }

         @Override
         void tick(MinecraftServer s) {
            HerdWildcard.tick(s);
         }

         @Override
         void stop(MinecraftServer s) {
            HerdWildcard.stop(s);
         }

         @Override
         String flavourOverride() {
            return HerdWildcard.subtitle();
         }
      });
      ALL.add(new Wildcards.Card("the_patient_ones", Wildcards.Pool.WATCHER) {
         @Override
         void start(MinecraftServer s) {
            Snails.start(s);
         }

         @Override
         void tick(MinecraftServer s) {
            Snails.tick(s);
         }

         @Override
         void onJoin(ServerPlayer p) {
            Snails.onJoin(p);
         }

         @Override
         void stop(MinecraftServer s) {
            Snails.stop(s);
         }
      });
      ALL.add(new Wildcards.Combo("all_wildcards", Wildcards.Pool.CHAOS) {
         @Override
         List<Wildcards.Card> parts() {
            return Wildcards.ALL.stream()
               .filter(c -> !c.id.equals("all_wildcards") && !c.id.equals("peco_wildcards") && Seasons.isWildcardAllowed(c.pool, c.id))
               .toList();
         }
      });
      ALL.add(new Wildcards.Combo("peco_wildcards", Wildcards.Pool.PECO) {
         @Override
         List<Wildcards.Card> parts() {
            return Wildcards.ALL.stream()
               .filter(c -> c.pool == Wildcards.Pool.PECO && !c.id.equals("peco_wildcards") && Seasons.isWildcardAllowed(c.pool, c.id))
               .toList();
         }
      });
   }

   private static boolean everyoneDarkRed(MinecraftServer server) {
      List<ServerPlayer> alive = alive(server);
      if (alive.size() < 2) {
         return false;
      } else {
         for (ServerPlayer p : alive) {
            if (Lives.get(p) != 1) {
               return false;
            }
         }

         return true;
      }
   }

   private static Wildcards.Card byId(String id) {
      for (Wildcards.Card c : ALL) {
         if (c.id.equals(id)) {
            return c;
         }
      }

      return null;
   }

   private static List<Wildcards.Card> byPool(Wildcards.Pool pool) {
      List<Wildcards.Card> out = new ArrayList<>();

      for (Wildcards.Card c : ALL) {
         if (c.pool == pool) {
            out.add(c);
         }
      }

      return out;
   }

   // --------------------------------------------------------------- admin GUI

   public static List<Wildcards.Card> allCards() {
      return new ArrayList<>(ALL);
   }

   public static String displayName(Wildcards.Card c) {
      return name(c);
   }

   public static String flavourText(Wildcards.Card c) {
      return flavour(c);
   }

   public static String activeId() {
      return active != null ? active.id : "";
   }

   public static boolean startNow(MinecraftServer server, String id) {
      Wildcards.Card c = byId(id);
      if (c == null || !Seasons.isWildcardAllowed(c.pool, c.id)) {
         return false;
      }

      activate(server, c, true);
      return true;
   }

   public static void endNow(MinecraftServer server) {
      endActive(server);
   }

   public static void setPlannedNext(List<String> ids) {
      plannedNext = new ArrayList<>(ids);
   }

   public static List<String> plannedNext() {
      return new ArrayList<>(plannedNext);
   }

   static void sessionStart(MinecraftServer server) {
      endActive(server);
      mercyUsed.clear();
      allDarkRedDone = false;
      pickPending = true;
   }

   static void sessionEnd(MinecraftServer server) {
      EndFight.onSessionEnd(server);
      TaskSystem.sessionEnd(server);
      pickPending = false;
      endActive(server);
   }

   private static void endActive(MinecraftServer server) {
      if (active != null) {
         active.stop(server);
         active = null;
      }

      Watchers.Data d = Watchers.data(server);
      if (!d.wcActive.isEmpty()) {
         d.wcActive = "";
         d.setDirty();
      }

      for (ServerPlayer p : server.getPlayerList().getPlayers()) {
         cleanse(p);
      }

      mercyUsed.clear();
   }

   private static void pick(MinecraftServer server) {
      if (!Seasons.isEnabled("wildcards")) {
         return;
      }
      Watchers.Data d = Watchers.data(server);
      String deal = AscensionDeal.take(server);
      if (!deal.equals("none")) {
         boolean accepted = deal.equals("accepted");
         Wildcards.Card c = byId(accepted ? "no_gifts" : "peco_wildcards");
         if (c != null) {
            activate(server, c, true);
            after(
               server,
               130L,
               () -> server.getPlayerList()
                  .broadcastSystemMessage(
                     accepted
                        ? Watchers.chat(text("deal_next_accepted", "He chose us. You will feel it."))
                        : Watchers.peco(text("deal_next_declined_peco", "I said no to them. This one's on me.")),
                     false
                  )
            );
            return;
         }
      }

      if (!plannedNext.isEmpty()) {
         List<Wildcards.Card> forced = new ArrayList<>();

         for (String pid : plannedNext) {
            Wildcards.Card c = byId(pid);
            if (c != null && Seasons.isWildcardAllowed(c.pool, c.id)) {
               forced.add(c);
            }
         }

         plannedNext = new ArrayList<>();
         if (!forced.isEmpty()) {
            activate(server, forced.get(RNG.nextInt(forced.size())), true);
            return;
         }
      }

      boolean revenge = d.revenge;
      d.revenge = false;
      List<Wildcards.Card> pool = new ArrayList<>();
      if (revenge) {
         pool.addAll(byPool(Wildcards.Pool.WATCHER));
      } else if (RNG.nextInt(100) < 20) {
         pool.addAll(byPool(Wildcards.Pool.PECO));
      } else {
         pool.addAll(byPool(Wildcards.Pool.WATCHER));
         pool.addAll(byPool(Wildcards.Pool.CHAOS));
      }

      pool.removeIf(c -> c.id.equals(d.wcPrev) || c.id.equals("all_wildcards") || c.id.equals("peco_wildcards"));
      if (ownerPlayer(server) == null || !Seasons.isEnabled("end_fight")) {
         pool.removeIf(c -> c.id.equals("return_to_end"));
      }

      pool.removeIf(c -> !Seasons.isWildcardAllowed(c.pool, c.id));
      if (pool.isEmpty()) {
         pool.addAll(ALL);
         pool.removeIf(c -> !Seasons.isWildcardAllowed(c.pool, c.id));
      }

      if (pool.isEmpty()) {
         return;
      }

      activate(server, pool.get(RNG.nextInt(pool.size())), true);
   }

   private static void activate(MinecraftServer server, Wildcards.Card card, boolean announce) {
      if (!Seasons.isEnabled("wildcards")) {
         endActive(server);
         return;
      }
      endActive(server);
      active = card;
      Watchers.Data d = Watchers.data(server);
      d.wcActive = card.id;
      d.wcPrev = card.id;
      d.setDirty();
      card.start(server);

      for (ServerPlayer p : server.getPlayerList().getPlayers()) {
         card.onJoin(p);
      }

      if (announce) {
         announce(server, card);
      }

      DeathDimension.LOGGER.info("Wildcard: {}", card.id);
   }

   private static void showTitle(ServerPlayer p, String title, String subtitle, ChatFormatting color) {
      p.connection.send(new ClientboundSetTitlesAnimationPacket(10, 80, 20));
      p.connection.send(new ClientboundSetTitleTextPacket(Component.literal(title).withStyle(new ChatFormatting[]{color, ChatFormatting.BOLD})));
      p.connection
         .send(new ClientboundSetSubtitleTextPacket(Component.literal(subtitle).withStyle(new ChatFormatting[]{ChatFormatting.GRAY, ChatFormatting.ITALIC})));
   }

   private static void announce(MinecraftServer server, Wildcards.Card c) {
      boolean peco = c.pool == Wildcards.Pool.PECO;
      server.getPlayerList().broadcastSystemMessage(Watchers.chat(text("announce_watcher", "Tonight, we test you with…")), false);
      if (!peco) {
         after(server, 40L, () -> {
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
               showTitle(p, name(c), flavour(c), ChatFormatting.DARK_PURPLE);
               if (!c.id.equals("cartoon_logic")) {
                  Watchers.sound(p, Holder.direct(SoundEvents.ELDER_GUARDIAN_CURSE));
               }
            }

            if (c.id.equals("cartoon_logic")) {
               CartoonLogic.intro(server);
            }
         });
      } else {
         after(server, 30L, () -> server.getPlayerList().broadcastSystemMessage(Watchers.peco(text("announce_peco", "No. Not tonight. Mine instead.")), false));
         after(server, 60L, () -> {
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
               showTitle(p, name(c), flavour(c), ChatFormatting.GOLD);
               Watchers.sound(p, Holder.direct(SoundEvents.BEACON_POWER_SELECT));
            }
         });
      }
   }

   private static boolean owns(ServerPlayer p, String key) {
      Perk perk = Perk.byKey(key);
      if (perk instanceof Upgrade u) {
         return Math.abs(u.current(p)) >= Math.abs(u.amount()) * 0.99;
      } else if (perk instanceof Buff b) {
         return Buff.level(p, b.key()) > 0;
      } else if (perk instanceof Ability a) {
         return Ability.has(p, a.key());
      } else {
         return perk instanceof Power pw ? pw.has(p) : false;
      }
   }

   private static boolean canReceive(ServerPlayer p, String key) {
      Perk perk = Perk.byKey(key);
      if (perk instanceof Buff b) {
         return Buff.level(p, b.key()) < b.maxLevel();
      } else if (perk instanceof Ability a) {
         return !Ability.has(p, a.key());
      } else {
         return perk instanceof Power pw ? pw.level(p) < pw.maxLevel() : perk != null;
      }
   }

   private static void removeOne(ServerPlayer p, String key) {
      Perk perk = Perk.byKey(key);
      if (perk instanceof Upgrade u) {
         u.set(p, u.current(p) - u.amount());
      } else if (perk instanceof Buff b) {
         Buff.setLevel(p, b.key(), Buff.level(p, b.key()) - 1);
      } else if (perk instanceof Ability a) {
         Buff.setLevel(p, a.key(), 0);
      } else if (perk instanceof Power pw) {
         if (pw.level(p) <= 1) {
            pw.remove(p);
         } else {
            Buff.setLevel(p, pw.key(), pw.level(p) - 1);
         }
      }
   }

   private static List<String> ownedKeys(ServerPlayer p) {
      List<String> keys = new ArrayList<>();

      for (Upgrade u : Upgrade.ALL) {
         if (owns(p, u.key())) {
            keys.add(u.key());
         }
      }

      for (Buff b : Buff.ALL) {
         if (owns(p, b.key())) {
            keys.add(b.key());
         }
      }

      for (Ability a : Ability.ALL) {
         if (owns(p, a.key())) {
            keys.add(a.key());
         }
      }

      for (Power pw : Powers.ALL) {
         if (owns(p, pw.key())) {
            keys.add(pw.key());
         }
      }

      return keys;
   }

   private static int trade(CommandSourceStack src, ServerPlayer target) throws CommandSyntaxException {
      ServerPlayer me = src.getPlayerOrException();
      MinecraftServer server = src.getServer();
      long now = server.getTickCount();
      if (!is("peco_trade")) {
         src.sendFailure(Component.literal("Peco's Trade is not active."));
         return 0;
      } else if (me == target) {
         src.sendFailure(Component.literal("You cannot trade with yourself."));
         return 0;
      } else if (!TRADED.contains(me.getUUID()) && !TRADED.contains(target.getUUID())) {
         Wildcards.Req back = REQUESTS.get(target.getUUID());
         if (back != null && back.to().equals(me.getUUID()) && now < back.expires()) {
            REQUESTS.remove(target.getUUID());
            DEALS.add(new Wildcards.Deal(me.getUUID(), target.getUUID(), now + 600L));
            Component msg = Watchers.peco("Agreed. Each of you: /peco trade offer <perk>. You have 30 seconds.");
            me.sendSystemMessage(msg);
            target.sendSystemMessage(msg);
            return 1;
         } else {
            REQUESTS.put(me.getUUID(), new Wildcards.Req(target.getUUID(), now + 600L));
            me.sendSystemMessage(Watchers.peco("Request sent to " + target.getScoreboardName() + "."));
            target.sendSystemMessage(
               Watchers.peco(me.getScoreboardName() + " wants to trade. Accept within 30 seconds with /peco trade " + me.getScoreboardName())
            );
            return 1;
         }
      } else {
         src.sendFailure(Component.literal("You can only trade once per session."));
         return 0;
      }
   }

   private static int offer(CommandSourceStack src, String key) throws CommandSyntaxException {
      ServerPlayer me = src.getPlayerOrException();
      MinecraftServer server = src.getServer();
      long now = server.getTickCount();
      Wildcards.Deal deal = null;

      for (Wildcards.Deal d : DEALS) {
         if (now < d.expires && (d.a.equals(me.getUUID()) || d.b.equals(me.getUUID()))) {
            deal = d;
         }
      }

      if (deal == null) {
         src.sendFailure(Component.literal("You have no trade in progress."));
         return 0;
      } else if (!owns(me, key)) {
         src.sendFailure(Component.literal("You do not have that perk."));
         return 0;
      } else {
         boolean isA = deal.a.equals(me.getUUID());
         if (isA) {
            deal.offerA = key;
         } else {
            deal.offerB = key;
         }

         if (deal.offerA != null && deal.offerB != null) {
            ServerPlayer pa = server.getPlayerList().getPlayer(deal.a);
            ServerPlayer pb = server.getPlayerList().getPlayer(deal.b);
            DEALS.remove(deal);
            if (pa != null && pb != null && owns(pa, deal.offerA) && owns(pb, deal.offerB) && canReceive(pb, deal.offerA) && canReceive(pa, deal.offerB)) {
               Perk fromA = Perk.byKey(deal.offerA);
               Perk fromB = Perk.byKey(deal.offerB);
               removeOne(pa, deal.offerA);
               removeOne(pb, deal.offerB);
               fromA.apply(pb);
               fromB.apply(pa);
               TRADED.add(pa.getUUID());
               TRADED.add(pb.getUUID());
               pa.sendSystemMessage(Watchers.peco("You gave " + fromA.name() + " and received " + fromB.name() + "."));
               pb.sendSystemMessage(Watchers.peco("You gave " + fromB.name() + " and received " + fromA.name() + "."));
               return 1;
            } else {
               Component fail = Watchers.peco("The trade fell through.");
               if (pa != null) {
                  pa.sendSystemMessage(fail);
               }

               if (pb != null) {
                  pb.sendSystemMessage(fail);
               }

               return 0;
            }
         } else {
            me.sendSystemMessage(Watchers.peco("Offer noted. Waiting for the other player."));
            return 1;
         }
      }
   }

   public static void register() {
      defineCards();
      ServerLifecycleEvents.SERVER_STARTED.register((ServerStarted)server -> {
         lines = null;
         VISITORS.clear();
         Watchers.Data d = Watchers.data(server);
         Wildcards.Card resumed = !Seasons.isEnabled("wildcards") || d.wcActive.isEmpty() ? null : byId(d.wcActive);
         if (resumed != null) {
            active = resumed;
            resumed.start(server);
         } else {
            active = null;
         }

         pickPending = false;
      });
      ServerLivingEntityEvents.AFTER_DEATH.register((AfterDeath)(entity, source) -> {
         if (active != null && entity.getType() == EntityTypes.ENDER_DRAGON) {
            active.onDragonDeath(entity.level().getServer());
         }
      });
      PlayerBlockBreakEvents.BEFORE
         .register((Before)(level, player, pos, state, be) -> !(active != null && player instanceof ServerPlayer sp) || active.allowBreak(sp));
      PlayerBlockBreakEvents.AFTER.register((After)(level, player, pos, state, be) -> {
         if (active != null && player instanceof ServerPlayer sp && level instanceof ServerLevel sl) {
            active.afterBreak(sp, sl, pos, state);
         }
      });
      UseBlockCallback.EVENT.register((UseBlockCallback)(player, level, hand, hit) -> {
         if (active != null && !level.isClientSide() && player instanceof ServerPlayer sp) {
            ItemStack held = sp.getItemInHand(hand);
            if (!(held.getItem() instanceof BlockItem)) {
               return InteractionResult.PASS;
            } else {
               BlockPos clicked = hit.getBlockPos();
               boolean placeable = level.getBlockState(clicked.relative(hit.getDirection())).canBeReplaced() || level.getBlockState(clicked).canBeReplaced();
               if (!placeable) {
                  return InteractionResult.PASS;
               } else {
                  return (InteractionResult)(active.tryPlace(sp) ? InteractionResult.PASS : InteractionResult.FAIL);
               }
            }
         } else {
            return InteractionResult.PASS;
         }
      });
      ServerPlayerEvents.COPY_FROM.register((CopyFrom)(oldPlayer, newPlayer, alive) -> {
         if (oldPlayer.entityTags().contains("dd_wc_extra")) {
            newPlayer.addTag("dd_wc_extra");
         }

         if (oldPlayer.entityTags().contains("dd_wc_marked")) {
            newPlayer.addTag("dd_wc_marked");
         }
      });
      ServerPlayConnectionEvents.JOIN
         .register(
            (Join)(handler, sender, server) -> {
               ServerPlayer p = handler.getPlayer();
               cleanse(p);
               if (active != null) {
                  active.onJoin(p);
                  Wildcards.Card c = active;
                  UUID id = p.getUUID();

                  for (int k = 0; k < 5; k++) {
                     after(
                        server,
                        k * 20L,
                        () -> {
                           ServerPlayer pl = server.getPlayerList().getPlayer(id);
                           if (pl != null && active == c) {
                              pl.sendOverlayMessage(
                                 Component.literal("Wildcard: " + name(c) + " — " + flavour(c))
                                    .withStyle(c.pool == Wildcards.Pool.PECO ? ChatFormatting.GOLD : ChatFormatting.LIGHT_PURPLE)
                              );
                           }
                        }
                     );
                  }

                  for (int k = 0; k < 1; k++) {
                     after(
                        server,
                        k * 20L,
                        () -> {
                           ServerPlayer pl = server.getPlayerList().getPlayer(id);
                           if (pl != null && active == c) {
                              Lore.send(
                                 pl,
                                 Component.literal("Wildcard: " + name(c) + " — " + flavour(c))
                                    .withStyle(
                                       new ChatFormatting[]{
                                          c.pool == Wildcards.Pool.PECO ? ChatFormatting.GOLD : ChatFormatting.LIGHT_PURPLE, ChatFormatting.ITALIC
                                       }
                                    )
                              );
                           }
                        }
                     );
                  }
               }
            }
         );
      ServerTickEvents.END_SERVER_TICK.register((EndTick)server -> {
         long t = server.getTickCount();
         Iterator<Object[]> it = LATER.iterator();

         while (it.hasNext()) {
            Object[] a = it.next();
            if (t >= (Long)a[0]) {
               it.remove();
               ((Runnable)a[1]).run();
            }
         }

         if (pickPending && Session.running() && Session.elapsedTicks() >= 1200L) {
            pickPending = false;
            pick(server);
         }

         if (!allDarkRedDone && Session.running() && t % 20L == 0L && everyoneDarkRed(server)) {
            allDarkRedDone = true;
            pickPending = false;
            Wildcards.Card all = byId("all_wildcards");
            if (all != null && active != all) {
               activate(server, all, true);
            }
         }

         if (active != null) {
            active.tick(server);
         }

         Iterator<Entry<UUID, Wildcards.Return>> vit = VISITORS.entrySet().iterator();

         while (vit.hasNext()) {
            Entry<UUID, Wildcards.Return> e = vit.next();
            Wildcards.Return r = e.getValue();
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
            if (p != null && t >= r.due()) {
               vit.remove();
               ServerLevel back = server.getLevel(r.level());
               if (back != null && p.isAlive()) {
                  p.teleport(new TeleportTransition(back, r.pos(), Vec3.ZERO, r.yRot(), r.xRot(), TeleportTransition.DO_NOTHING));
               }
            }
         }
      });
      CommandRegistrationCallback.EVENT
         .register(
            (CommandRegistrationCallback)(dispatcher, ctx, selection) -> dispatcher.register(
               (LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal("peco")
                     .then(
                        ((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal(
                                             "wildcard"
                                          )
                                          .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)))
                                       .executes(
                                          c -> {
                                             if (!Seasons.isEnabled("wildcards")) {
                                                ((CommandSourceStack)c.getSource()).sendFailure(Component.literal("Not active this season."));
                                                return 0;
                                             }
                                             ((CommandSourceStack)c.getSource())
                                                .sendSuccess(
                                                   () -> Component.literal(
                                                      active == null
                                                         ? "No wildcard is active."
                                                         : "Wildcard: " + name(active) + " (" + active.id + ") — " + flavour(active)
                                                   ),
                                                   false
                                                );
                                             return 1;
                                          }
                                       ))
                                    .then(
                                       Commands.literal("set")
                                          .then(
                                             Commands.argument("id", StringArgumentType.word())
                                                .suggests((c, b) -> SharedSuggestionProvider.suggest(ALL.stream().map(x -> x.id).toList(), b))
                                                .executes(c -> {
                                                   if (!Seasons.isEnabled("wildcards")) {
                                                      ((CommandSourceStack)c.getSource()).sendFailure(Component.literal("Not active this season."));
                                                      return 0;
                                                   }
                                                   Wildcards.Card card = byId(StringArgumentType.getString(c, "id"));
                                                   if (card == null) {
                                                      ((CommandSourceStack)c.getSource())
                                                         .sendFailure(Component.literal("Unknown wildcard. Use /peco wildcard list."));
                                                      return 0;
                                                   } else {
                                                      pickPending = false;
                                                      activate(((CommandSourceStack)c.getSource()).getServer(), card, true);
                                                      return 1;
                                                   }
                                                })
                                          )
                                    ))
                                 .then(Commands.literal("clear").executes(c -> {
                                    if (!Seasons.isEnabled("wildcards")) {
                                       ((CommandSourceStack)c.getSource()).sendFailure(Component.literal("Not active this season."));
                                       return 0;
                                    }
                                    pickPending = false;
                                    endActive(((CommandSourceStack)c.getSource()).getServer());
                                    ((CommandSourceStack)c.getSource()).sendSuccess(() -> Component.literal("Wildcard cleared."), true);
                                    return 1;
                                 })))
                              .then(Commands.literal("reroll").executes(c -> {
                                 if (!Seasons.isEnabled("wildcards")) {
                                    ((CommandSourceStack)c.getSource()).sendFailure(Component.literal("Not active this season."));
                                    return 0;
                                 }
                                 pickPending = false;
                                 pick(((CommandSourceStack)c.getSource()).getServer());
                                 return 1;
                              })))
                           .then(
                              Commands.literal("list")
                                 .executes(
                                    c -> {
                                       if (!Seasons.isEnabled("wildcards")) {
                                          ((CommandSourceStack)c.getSource()).sendFailure(Component.literal("Not active this season."));
                                          return 0;
                                       }
                                       ((CommandSourceStack)c.getSource())
                                          .sendSuccess(() -> Component.literal("Wildcards: " + String.join(", ", ALL.stream().map(x -> x.id).toList())), false);
                                       return ALL.size();
                                    }
                                 )
                           )
                     ))
                  .then(
                     ((LiteralArgumentBuilder)Commands.literal("trade")
                           .then(Commands.literal("offer").then(Commands.argument("perk", StringArgumentType.word()).suggests((c, b) -> {
                              ServerPlayer me = ((CommandSourceStack)c.getSource()).getPlayer();
                              return SharedSuggestionProvider.suggest(me == null ? List.of() : ownedKeys(me), b);
                           }).executes(c -> offer((CommandSourceStack)c.getSource(), StringArgumentType.getString(c, "perk"))))))
                        .then(
                           Commands.argument("player", EntityArgument.player())
                              .executes(c -> trade((CommandSourceStack)c.getSource(), EntityArgument.getPlayer(c, "player")))
                        )
                  )
            )
         );
   }

   abstract static class Card {
      final String id;
      final Wildcards.Pool pool;

      Card(String id, Wildcards.Pool pool) {
         this.id = id;
         this.pool = pool;
      }

      void start(MinecraftServer server) {
      }

      void tick(MinecraftServer server) {
      }

      void onDeath(ServerPlayer victim, ServerPlayer killer) {
      }

      void onJoin(ServerPlayer p) {
      }

      void onDragonDeath(MinecraftServer server) {
      }

      boolean allowBreak(ServerPlayer p) {
         return true;
      }

      void afterBreak(ServerPlayer p, ServerLevel level, BlockPos pos, BlockState state) {
      }

      boolean tryPlace(ServerPlayer p) {
         return true;
      }

      void onBoogeyCured(MinecraftServer server) {
      }

      void stop(MinecraftServer server) {
      }

      String flavourOverride() {
         return null;
      }
   }

   abstract static class Combo extends Wildcards.Card {
      Combo(String id, Wildcards.Pool pool) {
         super(id, pool);
      }

      abstract List<Wildcards.Card> parts();

      @Override
      void start(MinecraftServer s) {
         for (Wildcards.Card c : this.parts()) {
            c.start(s);
         }
      }

      @Override
      void tick(MinecraftServer s) {
         for (Wildcards.Card c : this.parts()) {
            c.tick(s);
         }
      }

      @Override
      void onDeath(ServerPlayer v, ServerPlayer k) {
         for (Wildcards.Card c : this.parts()) {
            c.onDeath(v, k);
         }
      }

      @Override
      void onJoin(ServerPlayer p) {
         for (Wildcards.Card c : this.parts()) {
            c.onJoin(p);
         }
      }

      @Override
      void onDragonDeath(MinecraftServer s) {
         for (Wildcards.Card c : this.parts()) {
            c.onDragonDeath(s);
         }
      }

      @Override
      boolean allowBreak(ServerPlayer p) {
         for (Wildcards.Card c : this.parts()) {
            if (!c.allowBreak(p)) {
               return false;
            }
         }

         return true;
      }

      @Override
      void afterBreak(ServerPlayer p, ServerLevel l, BlockPos pos, BlockState st) {
         for (Wildcards.Card c : this.parts()) {
            c.afterBreak(p, l, pos, st);
         }
      }

      @Override
      boolean tryPlace(ServerPlayer p) {
         for (Wildcards.Card c : this.parts()) {
            if (!c.tryPlace(p)) {
               return false;
            }
         }

         return true;
      }

      @Override
      void onBoogeyCured(MinecraftServer s) {
         for (Wildcards.Card c : this.parts()) {
            c.onBoogeyCured(s);
         }
      }

      @Override
      void stop(MinecraftServer s) {
         for (Wildcards.Card c : this.parts()) {
            c.stop(s);
         }
      }
   }

   private static final class Deal {
      final UUID a;
      final UUID b;
      final long expires;
      String offerA;
      String offerB;

      Deal(UUID a, UUID b, long expires) {
         this.a = a;
         this.b = b;
         this.expires = expires;
      }
   }

   static enum Pool {
      WATCHER,
      PECO,
      CHAOS;
   }

   private record Req(UUID to, long expires) {
   }

   private record Return(ResourceKey<Level> level, Vec3 pos, float yRot, float xRot, long due) {
   }
}
