package com.deathdimension;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.Join;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.Vec3;

public final class Gallery {
   public static final ResourceKey<Level> KEY = ResourceKey.create(Registries.DIMENSION, DeathDimension.id("gallery"));
   private static final int ARRIVAL_TICKS = 200;
   private static final int SWITCH_TICKS = 900;
   private static final int KEY_COOLDOWN_TICKS = 200;
   private static final int CRACK_TICKS = 12000;
   private static final int MAX_CRACKS = 6;
   private static final float YAW_LIMIT = 0.05F;
   private static final float PITCH_LIMIT = 0.05F;
   private static final Vec3 ARRIVAL_POS = new Vec3(0.5, 61.0, 0.5);
   private static final Random RNG = new Random();
   private static final Codec<Gallery.Data> CODEC = RecordCodecBuilder.create(
      i -> i.group(
            Gallery.Window.CODEC.listOf().optionalFieldOf("windows", List.of()).forGetter(d -> d.windows),
            Codec.unboundedMap(UUIDUtil.STRING_CODEC, Gallery.Entry.CODEC).optionalFieldOf("players", Map.of()).forGetter(d -> d.players),
            Codec.INT.optionalFieldOf("season", 1).forGetter(d -> d.season)
         )
         .apply(i, (w, p, se) -> {
            Gallery.Data d = new Gallery.Data();
            d.windows.addAll(w);
            d.players.putAll(p);
            d.season = se;
            return d;
         })
   );
   private static final SavedDataType<Gallery.Data> TYPE = new SavedDataType(DeathDimension.id("gallery"), Gallery.Data::new, CODEC, null);
   private static final Map<UUID, Gallery.Rt> RT = new HashMap<>();
   private static final Set<UUID> LOCKED = new HashSet<>();

   static Gallery.Data data(MinecraftServer server) {
      return (Gallery.Data)server.overworld().getDataStorage().computeIfAbsent(TYPE);
   }

   private Gallery() {
   }

   public static boolean isInside(ServerPlayer p) {
      Gallery.Entry e = data(p.level().getServer()).players.get(p.getUUID());
      return e != null && e.inside;
   }

   public static int cracks(MinecraftServer server, UUID id) {
      Gallery.Entry e = data(server).players.get(id);
      return e == null ? 0 : e.cracks;
   }

   public static void enter(ServerPlayer p) {
      if (!Seasons.isEnabled("gallery")) {
         return;
      }
      MinecraftServer server = p.level().getServer();
      Gallery.Data d = data(server);
      Gallery.Entry e = d.players.computeIfAbsent(p.getUUID(), k -> new Gallery.Entry());
      e.inside = true;
      e.view = "";
      e.season = d.season;
      d.setDirty();
      p.setGameMode(GameType.SPECTATOR);
      server.getPlayerList().broadcastSystemMessage(Watchers.chat(p.getScoreboardName() + " has joined the Gallery."), false);

      for (ServerPlayer o : server.getPlayerList().getPlayers()) {
         Watchers.sound(o, Holder.direct(SoundEvents.GLASS_BREAK));
      }

      Gallery.Rt rt = new Gallery.Rt();
      rt.arrivalStart = server.getTickCount();
      rt.nextLine = server.getTickCount() + 200 + lineGap();
      RT.put(p.getUUID(), rt);
      ServerLevel gallery = server.getLevel(KEY);
      if (gallery == null) {
         rt.arrivalStart = -1L;
         toView(p, server, e, rt);
      } else {
         ensureScene(gallery);
         GalleryView.refresh(server);
         p.teleport(new TeleportTransition(gallery, ARRIVAL_POS, Vec3.ZERO, 0.0F, 0.0F, TeleportTransition.DO_NOTHING));
      }
   }

   private static int lineGap() {
      return (180 + RNG.nextInt(121)) * 20;
   }

   private static void ensureScene(ServerLevel level) {
      BlockPos floor = new BlockPos(0, 60, 0);
      if (!level.getBlockState(floor).is(Blocks.BLACKSTONE)) {
         for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) {
               level.setBlock(floor.offset(x, 0, z), Blocks.BLACKSTONE.defaultBlockState(), 2);
            }
         }

         for (int x = -40; x <= 40; x++) {
            for (int y = 56; y <= 90; y++) {
               level.setBlock(new BlockPos(x, y, 6), Blocks.GLASS_PANE.defaultBlockState(), 3);
            }
         }
      }
   }

   public static boolean release(ServerPlayer p, int lives) {
      return release(p, lives, false);
   }

   public static boolean release(ServerPlayer p, int lives, boolean force) {
      MinecraftServer server = p.level().getServer();
      Gallery.Data d = data(server);
      Gallery.Entry e = d.players.get(p.getUUID());
      if (!force && e != null && e.inside && e.season >= d.season) {
         return false;
      } else {
         if (e != null) {
            e.inside = false;
            d.setDirty();
         }

         RT.remove(p.getUUID());
         server.getPlayerList().broadcastSystemMessage(Watchers.chat(p.getScoreboardName() + " is needed again."), false);
         p.connection.send(new ClientboundSetTitlesAnimationPacket(5, 50, 20));
         p.connection.send(new ClientboundSetTitleTextPacket(Component.literal("The glass breaks").withStyle(ChatFormatting.LIGHT_PURPLE)));
         Watchers.sound(p, Holder.direct(SoundEvents.GLASS_BREAK));
         if (LOCKED.remove(p.getUUID())) {
            ServerPlayNetworking.send(p, new Net.GalleryLock(false));
         }

         if (lives > 0) {
            Lives.set(p, lives);
            p.getAbilities().setFlyingSpeed(0.05F);
            p.onUpdateAbilities();
            p.setGameMode(GameType.SURVIVAL);
            Lives.updateColor(p);
            DeathDimension.returnToSpawn(p);
         }

         return true;
      }
   }

   private static ServerLevel levelOf(MinecraftServer server, String dim) {
      return server.getLevel(ResourceKey.create(Registries.DIMENSION, Identifier.parse(dim)));
   }

   private static List<ServerPlayer> living(MinecraftServer server) {
      List<ServerPlayer> out = new ArrayList<>();

      for (ServerPlayer p : server.getPlayerList().getPlayers()) {
         if (p.isAlive() && p.gameMode.getGameModeForPlayer() != GameType.SPECTATOR && p.level().dimension() != KEY && !isInside(p)) {
            out.add(p);
         }
      }

      return out;
   }

   private static void toView(ServerPlayer p, MinecraftServer server, Gallery.Entry e, Gallery.Rt rt) {
      List<String> options = new ArrayList<>();

      for (Gallery.Window w : data(server).windows) {
         if (!("w:" + w.name()).equals(e.view)) {
            options.add("w:" + w.name());
         }
      }

      for (ServerPlayer t : living(server)) {
         String v = "p:" + t.getUUID();
         if (!v.equals(e.view) && !t.getUUID().equals(rt.lastTarget)) {
            options.add(v);
         }
      }

      if (!options.isEmpty()) {
         if (e.view.startsWith("p:")) {
            try {
               rt.lastTarget = UUID.fromString(e.view.substring(2));
            } catch (Exception var8) {
            }
         }

         e.view = options.get(RNG.nextInt(options.size()));
         data(server).setDirty();
      }

      rt.cam = null;
      rt.nextSwitch = server.getTickCount() + 900;
      place(p, server, e, rt, true);
   }

   private static Object[] viewpoint(MinecraftServer server, Gallery.Entry e, Gallery.Rt rt) {
      if (e.view.startsWith("w:")) {
         String name = e.view.substring(2);

         for (Gallery.Window w : data(server).windows) {
            if (w.name().equals(name)) {
               ServerLevel l = levelOf(server, w.dim());
               if (l != null) {
                  return new Object[]{l, new Vec3(w.x(), w.y(), w.z()), w.yaw(), w.pitch()};
               }
            }
         }

         return null;
      } else if (!e.view.startsWith("p:")) {
         return null;
      } else {
         try {
            ServerPlayer t = server.getPlayerList().getPlayer(UUID.fromString(e.view.substring(2)));
            if (t != null && t.isAlive() && t.gameMode.getGameModeForPlayer() != GameType.SPECTATOR && !isInside(t)) {
               float yaw = t.getYRot();
               Vec3 back = new Vec3(Mth.sin(yaw * (float) (Math.PI / 180.0)), 0.0, -Mth.cos(yaw * (float) (Math.PI / 180.0))).scale(4.0);
               Vec3 want = t.position().add(back).add(0.0, 2.0F + t.getEyeHeight() - 1.6, 0.0);
               if (rt.cam != null && (t.level() == null || !(rt.cam.distanceToSqr(want) > 400.0))) {
                  rt.cam = rt.cam.lerp(want, 0.15);
               } else {
                  rt.cam = want;
               }

               return new Object[]{t.level(), rt.cam, yaw, 20.0F};
            } else {
               return null;
            }
         } catch (Exception var7) {
            return null;
         }
      }
   }

   private static void place(ServerPlayer p, MinecraftServer server, Gallery.Entry e, Gallery.Rt rt, boolean force) {
      Object[] v = viewpoint(server, e, rt);
      if (v == null) {
         v = new Object[]{server.overworld(), new Vec3(0.5, 110.0, 0.5), 0.0F, 50.0F};
      }

      ServerLevel level = (ServerLevel)v[0];
      Vec3 pos = (Vec3)v[1];
      float yaw = (Float)v[2];
      float pitch = (Float)v[3];
      if (p.level() == level && !force) {
         boolean outside = Math.abs(Mth.wrapDegrees(p.getYRot() - yaw)) > 0.05F || Math.abs(p.getXRot() - pitch) > 0.05F;
         if (outside) {
            float ny = yaw + Mth.clamp(Mth.wrapDegrees(p.getYRot() - yaw), -0.05F, 0.05F);
            float np = pitch + Mth.clamp(p.getXRot() - pitch, -0.05F, 0.05F);
            p.connection.teleport(new PositionMoveRotation(pos, Vec3.ZERO, ny, np), Set.of());
         } else if (p.position().distanceToSqr(pos) > 4.0E-4) {
            p.connection.teleport(new PositionMoveRotation(pos, Vec3.ZERO, 0.0F, 0.0F), Set.of(Relative.Y_ROT, Relative.X_ROT));
         }
      } else {
         p.teleport(new TeleportTransition(level, pos, Vec3.ZERO, yaw, pitch, TeleportTransition.DO_NOTHING));
      }
   }

   public static boolean requestNext(ServerPlayer p) {
      return false;
   }

   private static void toOverworld(ServerPlayer p, MinecraftServer server) {
      ServerLevel ow = server.overworld();

      for (ServerPlayer o : living(server)) {
         if (o.level() == ow) {
            p.teleport(new TeleportTransition(ow, o.position().add(0.0, 2.0, 0.0), Vec3.ZERO, o.getYRot(), 20.0F, TeleportTransition.DO_NOTHING));
            return;
         }
      }

      p.teleport(p.findRespawnPositionAndUseSpawnBlock(false, TeleportTransition.DO_NOTHING));
   }

   private static void tick(MinecraftServer server) {
      if (!Seasons.isEnabled("gallery")) {
         return;
      }
      Gallery.Data d = data(server);
      long now = server.getTickCount();
      if (now % 100L == 0L && !d.players.isEmpty() && d.players.values().stream().anyMatch(en -> en.inside)) {
         GalleryView.refresh(server);
      }

      for (ServerPlayer p : new ArrayList<>(server.getPlayerList().getPlayers())) {
         Gallery.Entry e = d.players.get(p.getUUID());
         if (e != null && e.inside) {
            Gallery.Rt rt = RT.computeIfAbsent(p.getUUID(), k -> {
               Gallery.Rt r = new Gallery.Rt();
               r.nextSwitch = now + 900L;
               r.nextLine = now + lineGap();
               return r;
            });
            if (p.gameMode.getGameModeForPlayer() != GameType.SPECTATOR) {
               p.setGameMode(GameType.SPECTATOR);
            }

            if (p.getCamera() != p) {
               p.setCamera(p);
            }

            if (LOCKED.remove(p.getUUID())) {
               ServerPlayNetworking.send(p, new Net.GalleryLock(false));
            }

            if (rt.arrivalStart >= 0L) {
               if (p.getAbilities().getFlyingSpeed() != 0.0F) {
                  p.getAbilities().setFlyingSpeed(0.0F);
                  p.onUpdateAbilities();
               }

               long t = now - rt.arrivalStart;
               List<String> arrival = Watchers.lines().getOrDefault("gallery_arrival", List.of());
               int[] at = new int[]{20, 80, 150};

               for (int i = 0; i < at.length && i < arrival.size(); i++) {
                  if (t == at[i]) {
                     Watchers.whisper(p, arrival.get(i));
                  }
               }

               if (t >= 200L) {
                  rt.arrivalStart = -1L;
                  p.getAbilities().setFlyingSpeed(0.05F);
                  p.onUpdateAbilities();
                  toOverworld(p, server);
               } else {
                  ServerLevel g = server.getLevel(KEY);
                  if (g != null && p.level() != g) {
                     p.teleport(new TeleportTransition(g, ARRIVAL_POS, Vec3.ZERO, 0.0F, 0.0F, TeleportTransition.DO_NOTHING));
                  } else if (p.position().distanceToSqr(ARRIVAL_POS) > 4.0E-4 || Math.abs(p.getYRot()) > 0.5F || Math.abs(p.getXRot()) > 0.5F) {
                     p.connection.teleport(new PositionMoveRotation(ARRIVAL_POS, Vec3.ZERO, 0.0F, 0.0F), Set.of());
                  }
               }
            } else {
               if (p.getAbilities().getFlyingSpeed() == 0.0F) {
                  p.getAbilities().setFlyingSpeed(0.05F);
                  p.onUpdateAbilities();
               }

               e.ticks++;
               int cracks = (int)Math.min(6L, e.ticks / 12000L);
               if (cracks != e.cracks) {
                  e.cracks = cracks;
                  d.setDirty();
               }

               if (now >= rt.nextLine) {
                  rt.nextLine = now + lineGap();
                  whisper(p);
               }
            }
         }
      }
   }

   private static void whisper(ServerPlayer p) {
      Map<String, List<String>> lines = Watchers.lines();
      if (Watchers.isOwner(p)) {
         List<String> l = lines.getOrDefault("gallery_peco", List.of());
         if (!l.isEmpty()) {
            Watchers.whisper(p, l.get(RNG.nextInt(l.size())));
         }
      } else {
         if (Watchers.isFriend(p) && RNG.nextInt(100) < 25) {
            List<String> l = lines.getOrDefault("gallery_friend", List.of());
            if (!l.isEmpty()) {
               Lore.send(p, Watchers.peco(l.get(RNG.nextInt(l.size()))));
               return;
            }
         }

         List<String> l = lines.getOrDefault("gallery_waiting", List.of());
         if (!l.isEmpty()) {
            Watchers.whisper(p, l.get(RNG.nextInt(l.size())));
         }
      }
   }

   public static void register() {
      ServerTickEvents.END_SERVER_TICK.register(Gallery::tick);
      ServerPlayConnectionEvents.JOIN.register((Join)(handler, sender, server) -> {
         ServerPlayer p = handler.getPlayer();
         Gallery.Entry e = data(server).players.get(p.getUUID());
         if (Seasons.isEnabled("gallery") && e != null && e.inside) {
            Gallery.Rt rt = new Gallery.Rt();
            rt.nextSwitch = server.getTickCount() + 900;
            rt.nextLine = server.getTickCount() + lineGap();
            LOCKED.remove(p.getUUID());
            RT.put(p.getUUID(), rt);
            p.setGameMode(GameType.SPECTATOR);
         }
      });
      CommandRegistrationCallback.EVENT
         .register(
            (CommandRegistrationCallback)(dispatcher, ctx, selection) -> dispatcher.register(
               (LiteralArgumentBuilder)Commands.literal("peco")
                  .then(
                     ((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal("gallery")
                                 .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)))
                              .then(
                                 ((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal("window")
                                          .then(
                                             Commands.literal("add")
                                                .then(
                                                   Commands.argument("name", StringArgumentType.word())
                                                      .executes(
                                                         c -> {
                                                            if (!Seasons.isEnabled("gallery")) {
                                                               ((CommandSourceStack)c.getSource()).sendFailure(Component.literal("Not active this season."));
                                                               return 0;
                                                            }
                                                            ServerPlayer p = ((CommandSourceStack)c.getSource()).getPlayerOrException();
                                                            Gallery.Data d = data(((CommandSourceStack)c.getSource()).getServer());
                                                            String name = StringArgumentType.getString(c, "name");
                                                            d.windows.removeIf(w -> w.name().equals(name));
                                                            d.windows
                                                               .add(
                                                                  new Gallery.Window(
                                                                     name,
                                                                     p.level().dimension().identifier().toString(),
                                                                     p.getX(),
                                                                     p.getEyeY(),
                                                                     p.getZ(),
                                                                     p.getYRot(),
                                                                     p.getXRot()
                                                                  )
                                                               );
                                                            d.setDirty();
                                                            ((CommandSourceStack)c.getSource())
                                                               .sendSuccess(
                                                                  () -> Component.literal("Gallery window '" + name + "' saved at your position."), true
                                                               );
                                                            return 1;
                                                         }
                                                      )
                                                )
                                          ))
                                       .then(
                                          Commands.literal("remove")
                                             .then(
                                                Commands.argument("name", StringArgumentType.word())
                                                   .executes(
                                                      c -> {
                                                         if (!Seasons.isEnabled("gallery")) {
                                                            ((CommandSourceStack)c.getSource()).sendFailure(Component.literal("Not active this season."));
                                                            return 0;
                                                         }
                                                         Gallery.Data d = data(((CommandSourceStack)c.getSource()).getServer());
                                                         String name = StringArgumentType.getString(c, "name");
                                                         boolean removed = d.windows.removeIf(w -> w.name().equals(name));
                                                         d.setDirty();
                                                         ((CommandSourceStack)c.getSource())
                                                            .sendSuccess(
                                                               () -> Component.literal(
                                                                  removed ? "Removed window '" + name + "'." : "No window called '" + name + "'."
                                                               ),
                                                               true
                                                            );
                                                         return removed ? 1 : 0;
                                                      }
                                                   )
                                             )
                                       ))
                                    .then(
                                       Commands.literal("list")
                                          .executes(
                                             c -> {
                                                if (!Seasons.isEnabled("gallery")) {
                                                   ((CommandSourceStack)c.getSource()).sendFailure(Component.literal("Not active this season."));
                                                   return 0;
                                                }
                                                Gallery.Data d = data(((CommandSourceStack)c.getSource()).getServer());
                                                if (d.windows.isEmpty()) {
                                                   ((CommandSourceStack)c.getSource())
                                                      .sendSuccess(
                                                         () -> Component.literal(
                                                            "No Gallery windows yet. Stand somewhere and use /peco gallery window add <name>."
                                                         ),
                                                         false
                                                      );
                                                }

                                                for (Gallery.Window w : d.windows) {
                                                   ((CommandSourceStack)c.getSource())
                                                      .sendSuccess(
                                                         () -> Component.literal(
                                                            w.name()
                                                               + ": "
                                                               + w.dim()
                                                               + " "
                                                               + Math.round(w.x())
                                                               + " "
                                                               + Math.round(w.y())
                                                               + " "
                                                               + Math.round(w.z())
                                                         ),
                                                         false
                                                      );
                                                }

                                                return d.windows.size();
                                             }
                                          )
                                    )
                              ))
                           .then(Commands.literal("send").then(Commands.argument("player", EntityArgument.player()).executes(c -> {
                              if (!Seasons.isEnabled("gallery")) {
                                 ((CommandSourceStack)c.getSource()).sendFailure(Component.literal("Not active this season."));
                                 return 0;
                              }
                              enter(EntityArgument.getPlayer(c, "player"));
                              return 1;
                           }))))
                        .then(
                           ((LiteralArgumentBuilder)Commands.literal("release")
                                 .then(
                                    ((RequiredArgumentBuilder)Commands.argument("player", EntityArgument.player())
                                          .executes(c -> releaseCmd((CommandSourceStack)c.getSource(), EntityArgument.getPlayer(c, "player"), 0)))
                                       .then(
                                          Commands.argument("lives", IntegerArgumentType.integer(1, 6))
                                             .executes(
                                                c -> releaseCmd(
                                                   (CommandSourceStack)c.getSource(),
                                                   EntityArgument.getPlayer(c, "player"),
                                                   IntegerArgumentType.getInteger(c, "lives")
                                                )
                                             )
                                       )
                                 ))
                              .then(
                                 ((LiteralArgumentBuilder)Commands.literal("season").executes(c -> {
                                       if (!Seasons.isEnabled("gallery")) {
                                          ((CommandSourceStack)c.getSource()).sendFailure(Component.literal("Not active this season."));
                                          return 0;
                                       }
                                       int season = data(((CommandSourceStack)c.getSource()).getServer()).season;
                                       ((CommandSourceStack)c.getSource()).sendSuccess(() -> Component.literal("Gallery season: " + season), false);
                                       return season;
                                    }))
                                    .then(
                                       Commands.literal("next")
                                          .executes(
                                             c -> {
                                                if (!Seasons.isEnabled("gallery")) {
                                                   ((CommandSourceStack)c.getSource()).sendFailure(Component.literal("Not active this season."));
                                                   return 0;
                                                }
                                                Gallery.Data d = data(((CommandSourceStack)c.getSource()).getServer());
                                                d.season++;
                                                d.setDirty();
                                                ((CommandSourceStack)c.getSource())
                                                   .sendSuccess(
                                                      () -> Component.literal(
                                                         "Gallery season " + d.season + " has begun. Players already inside can now be released."
                                                      ),
                                                      true
                                                   );
                                                return d.season;
                                             }
                                          )
                                    )
                              )
                        )
                  )
            )
         );
   }

   private static int releaseCmd(CommandSourceStack src, ServerPlayer p, int lives) {
      if (!Seasons.isEnabled("gallery")) {
         src.sendFailure(Component.literal("Not active this season."));
         return 0;
      }
      if (!release(p, lives)) {
         src.sendFailure(Component.literal(p.getScoreboardName() + " can only return next season. Use /peco gallery season next to start it."));
         return 0;
      } else {
         return 1;
      }
   }

   public static final class Data extends SavedData {
      final List<Gallery.Window> windows = new ArrayList<>();
      final Map<UUID, Gallery.Entry> players = new HashMap<>();
      int season = 1;
   }

   public static final class Entry {
      boolean inside;
      String view = "";
      int cracks;
      long ticks;
      int season = 1;
      static final Codec<Gallery.Entry> CODEC = RecordCodecBuilder.create(
         i -> i.group(
               Codec.BOOL.optionalFieldOf("inside", false).forGetter(e -> e.inside),
               Codec.STRING.optionalFieldOf("view", "").forGetter(e -> e.view),
               Codec.INT.optionalFieldOf("cracks", 0).forGetter(e -> e.cracks),
               Codec.LONG.optionalFieldOf("ticks", 0L).forGetter(e -> e.ticks),
               Codec.INT.optionalFieldOf("season", 1).forGetter(e -> e.season)
            )
            .apply(i, (in, v, c, t, se) -> {
               Gallery.Entry e = new Gallery.Entry();
               e.inside = in;
               e.view = v;
               e.cracks = c;
               e.ticks = t;
               e.season = se;
               return e;
            })
      );
   }

   private static final class Rt {
      long arrivalStart = -1L;
      long nextSwitch;
      long lastKey = -100000L;
      long nextLine;
      UUID lastTarget;
      Vec3 cam;
   }

   public record Window(String name, String dim, double x, double y, double z, float yaw, float pitch) {
      static final Codec<Gallery.Window> CODEC = RecordCodecBuilder.create(
         i -> i.group(
               Codec.STRING.fieldOf("name").forGetter(Gallery.Window::name),
               Codec.STRING.fieldOf("dim").forGetter(Gallery.Window::dim),
               Codec.DOUBLE.fieldOf("x").forGetter(Gallery.Window::x),
               Codec.DOUBLE.fieldOf("y").forGetter(Gallery.Window::y),
               Codec.DOUBLE.fieldOf("z").forGetter(Gallery.Window::z),
               Codec.FLOAT.fieldOf("yaw").forGetter(Gallery.Window::yaw),
               Codec.FLOAT.fieldOf("pitch").forGetter(Gallery.Window::pitch)
            )
            .apply(i, Gallery.Window::new)
      );
   }
}
