package com.deathdimension;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.EndTick;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.Vec3;

public final class AscensionDeal {
   private static final Codec<AscensionDeal.Data> CODEC = RecordCodecBuilder.create(
      i -> i.group(
            Codec.STRING.optionalFieldOf("deal", "none").forGetter(d -> d.deal),
            Codec.STRING.optionalFieldOf("join_a", "").forGetter(d -> d.joinA),
            Codec.STRING.optionalFieldOf("join_b", "").forGetter(d -> d.joinB),
            Codec.STRING.optionalFieldOf("stay_a", "").forGetter(d -> d.stayA),
            Codec.STRING.optionalFieldOf("stay_b", "").forGetter(d -> d.stayB),
            Codec.BOOL.optionalFieldOf("stage5", false).forGetter(d -> d.stage5),
            Codec.BOOL.optionalFieldOf("skin", false).forGetter(d -> d.skin),
            Codec.STRING.optionalFieldOf("fate", "").forGetter(d -> d.fate)
         )
         .apply(i, (de, ja, jb, sa, sb, s5, sk, fa) -> {
            AscensionDeal.Data d = new AscensionDeal.Data();
            d.deal = de;
            d.joinA = ja;
            d.joinB = jb;
            d.stayA = sa;
            d.stayB = sb;
            d.stage5 = s5;
            d.skin = sk;
            d.fate = fa;
            return d;
         })
   );
   private static final SavedDataType<AscensionDeal.Data> TYPE = new SavedDataType(DeathDimension.id("ascension_deal"), AscensionDeal.Data::new, CODEC, null);
   private static long showUntil;
   private static MinecraftServer showServer;

   private AscensionDeal() {
   }

   static AscensionDeal.Data data(MinecraftServer server) {
      return (AscensionDeal.Data)server.overworld().getDataStorage().computeIfAbsent(TYPE);
   }

   public static boolean stage5(MinecraftServer server) {
      return data(server).stage5;
   }

   public static boolean skin(MinecraftServer server) {
      return data(server).skin;
   }

   static void becomeWatcher(MinecraftServer server) {
      AscensionDeal.Data d = data(server);
      d.stage5 = true;
      d.skin = true;
      d.setDirty();
      Skins.refreshOwner(server);
   }

   public static String fate(MinecraftServer server) {
      return data(server).fate;
   }

   static void setFate(MinecraftServer server, String fate) {
      AscensionDeal.Data d = data(server);
      d.fate = fate;
      d.setDirty();
   }

   public static boolean noGiftsFor(MinecraftServer server, Player p) {
      return p instanceof ServerPlayer sp && Watchers.isOwner(sp) && fate(server).equals("declined");
   }

   public static boolean choosesPowers(MinecraftServer server, Player p) {
      return p instanceof ServerPlayer sp && Watchers.isOwner(sp) && fate(server).equals("accepted");
   }

   static void clearWatcher(MinecraftServer server) {
      AscensionDeal.Data d = data(server);
      if (d.stage5 || d.skin || !d.fate.isEmpty()) {
         d.stage5 = false;
         d.skin = false;
         d.fate = "";
         d.setDirty();
         Skins.refreshOwner(server);
      }
   }

   private static double[] centre(String a, String b) {
      int[] u = parse(a);
      int[] v = parse(b);
      return new double[]{
         (Math.min(u[0], v[0]) + Math.max(u[0], v[0]) + 1) / 2.0,
         (Math.min(u[1], v[1]) + Math.max(u[1], v[1]) + 1) / 2.0,
         (Math.min(u[2], v[2]) + Math.max(u[2], v[2]) + 1) / 2.0,
         (Math.abs(u[0] - v[0]) + 1) / 2.0,
         (Math.abs(u[1] - v[1]) + 1) / 2.0,
         (Math.abs(u[2] - v[2]) + 1) / 2.0
      };
   }

   static void light(MinecraftServer server, ServerLevel level, long now) {
      AscensionDeal.Data d = data(server);

      for (int k = 0; k < 2; k++) {
         String a = k == 0 ? d.joinA : d.stayA;
         String b = k == 0 ? d.joinB : d.stayB;
         if (!a.isEmpty() && !b.isEmpty()) {
            double[] c = centre(a, b);
            if (now % 2L == 0L) {
               level.sendParticles(ParticleTypes.PORTAL, c[0], c[1], c[2], 16, c[3], c[4], c[5], 0.6);
            }

            if (now % 60L == 0L) {
               level.playSound(null, c[0], c[1], c[2], SoundEvents.BEACON_AMBIENT, SoundSource.AMBIENT, 0.25F, 0.6F);
            }
         }
      }
   }

   static void burst(ServerLevel level, Vec3 at, boolean flare) {
      BlockParticleOption glass = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.TINTED_GLASS.defaultBlockState());
      level.sendParticles(glass, at.x, at.y + 1.0, at.z, 40, 2.5, 1.5, 2.5, 0.2);
      level.sendParticles(ParticleTypes.END_ROD, at.x, at.y + 1.0, at.z, 12, 2.0, 1.2, 2.0, 0.05);
      if (flare) {
         level.playSound(null, at.x, at.y, at.z, SoundEvents.BEACON_ACTIVATE, SoundSource.AMBIENT, 1.0F, 0.8F);
      }
   }

   static void shatter(MinecraftServer server, ServerLevel level) {
      AscensionDeal.Data d = data(server);
      BlockParticleOption glass = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.AMETHYST_BLOCK.defaultBlockState());
      double[] c = !d.joinA.isEmpty() && !d.joinB.isEmpty() ? centre(d.joinA, d.joinB) : null;
      if (c != null) {
         level.sendParticles(glass, c[0], c[1], c[2], 120, c[3], c[4], c[5], 0.3);
         level.playSound(null, c[0], c[1], c[2], SoundEvents.GLASS_BREAK, SoundSource.AMBIENT, 1.5F, 0.5F);
      }
   }

   static void carry(ServerLevel level, Vec3 at) {
      level.sendParticles(ParticleTypes.REVERSE_PORTAL, at.x, at.y + 1.0, at.z, 20, 0.4, 0.8, 0.4, 0.1);
   }

   public static String pending(MinecraftServer server) {
      return data(server).deal;
   }

   public static void set(MinecraftServer server, String deal) {
      AscensionDeal.Data d = data(server);
      d.deal = deal;
      d.setDirty();
   }

   static String take(MinecraftServer server) {
      AscensionDeal.Data d = data(server);
      String deal = d.deal;
      if (!deal.equals("none")) {
         d.deal = "none";
         d.setDirty();
      }

      return deal;
   }

   static boolean portalSet(MinecraftServer server, boolean join) {
      AscensionDeal.Data d = data(server);
      return join ? !d.joinA.isEmpty() && !d.joinB.isEmpty() : !d.stayA.isEmpty() && !d.stayB.isEmpty();
   }

   private static int[] parse(String s) {
      String[] p = s.split(" ");
      return new int[]{Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2])};
   }

   static double reach(MinecraftServer server, boolean join, Vec3 from) {
      if (!portalSet(server, join)) {
         return 0.0;
      } else {
         AscensionDeal.Data d = data(server);
         int[] p = parse(join ? d.joinA : d.stayA);
         int[] q = parse(join ? d.joinB : d.stayB);
         double far = 0.0;

         for (int[] c : new int[][]{p, q}) {
            far = Math.max(far, from.distanceTo(new Vec3(c[0] + 0.5, c[1], c[2] + 0.5)));
         }

         return far;
      }
   }

   static boolean inPortal(MinecraftServer server, boolean join, double x, double y, double z) {
      if (!portalSet(server, join)) {
         return false;
      } else {
         AscensionDeal.Data d = data(server);
         int[] a = parse(join ? d.joinA : d.stayA);
         int[] b = parse(join ? d.joinB : d.stayB);
         return x >= Math.min(a[0], b[0])
            && x < Math.max(a[0], b[0]) + 1
            && y >= Math.min(a[1], b[1])
            && y < Math.max(a[1], b[1]) + 1.8
            && z >= Math.min(a[2], b[2])
            && z < Math.max(a[2], b[2]) + 1;
      }
   }

   private static int setCorner(CommandSourceStack src, boolean join, boolean first) {
      if (!Seasons.isEnabled("ascension_deal")) {
         src.sendFailure(Component.literal("Not active this season."));
         return 0;
      }
      MinecraftServer server = src.getServer();
      BlockPos at = BlockPos.containing(src.getPosition());
      String v = at.getX() + " " + at.getY() + " " + at.getZ();
      AscensionDeal.Data d = data(server);
      if (join) {
         if (first) {
            d.joinA = v;
         } else {
            d.joinB = v;
         }
      } else if (first) {
         d.stayA = v;
      } else {
         d.stayB = v;
      }

      d.setDirty();
      String which = (join ? "Join" : "Stay") + " portal corner " + (first ? "1" : "2");
      src.sendSuccess(() -> Component.literal(which + " saved at " + v + "."), true);
      return 1;
   }

   private static int setDeal(CommandSourceStack src, String deal) {
      if (!Seasons.isEnabled("ascension_deal")) {
         src.sendFailure(Component.literal("Not active this season."));
         return 0;
      }
      set(src.getServer(), deal);
      src.sendSuccess(() -> Component.literal("Pending deal: " + deal + "."), true);
      return 1;
   }

   private static int setSkin(CommandSourceStack src, boolean on) {
      if (!Seasons.isEnabled("ascension_deal")) {
         src.sendFailure(Component.literal("Not active this season."));
         return 0;
      }
      AscensionDeal.Data d = data(src.getServer());
      d.skin = on;
      d.setDirty();
      Skins.refreshOwner(src.getServer());
      src.sendSuccess(() -> Component.literal("Peco Watcher skin " + (on ? "on" : "off") + "."), true);
      return 1;
   }

   private static LiteralArgumentBuilder<CommandSourceStack> portal(String name, boolean join) {
      return (LiteralArgumentBuilder<CommandSourceStack>)((LiteralArgumentBuilder)Commands.literal(name)
            .then(Commands.literal("pos1").executes(c -> setCorner((CommandSourceStack)c.getSource(), join, true))))
         .then(Commands.literal("pos2").executes(c -> setCorner((CommandSourceStack)c.getSource(), join, false)));
   }

   private static ServerLevel chamber(MinecraftServer server) {
      ServerLevel l = null;
      String dim = EndFight.spot(server).dim;
      if (!dim.isEmpty()) {
         l = server.getLevel(ResourceKey.create(Registries.DIMENSION, Identifier.parse(dim)));
      }

      return l != null ? l : server.getLevel(EndFight.KEY);
   }

   private static void outline(ServerLevel l, String a, String b, ParticleOptions p) {
      if (!a.isEmpty() && !b.isEmpty()) {
         int[] u = parse(a);
         int[] v = parse(b);
         double x0 = Math.min(u[0], v[0]);
         double x1 = Math.max(u[0], v[0]) + 1;
         double y0 = Math.min(u[1], v[1]);
         double y1 = Math.max(u[1], v[1]) + 1;
         double z0 = Math.min(u[2], v[2]);
         double z1 = Math.max(u[2], v[2]) + 1;

         for (double x = x0; x <= x1; x += 0.5) {
            for (double y : new double[]{y0, y1}) {
               for (double z : new double[]{z0, z1}) {
                  l.sendParticles(p, x, y, z, 1, 0.0, 0.0, 0.0, 0.0);
               }
            }
         }

         for (double y = y0; y <= y1; y += 0.5) {
            for (double x : new double[]{x0, x1}) {
               for (double z : new double[]{z0, z1}) {
                  l.sendParticles(p, x, y, z, 1, 0.0, 0.0, 0.0, 0.0);
               }
            }
         }

         for (double z = z0; z <= z1; z += 0.5) {
            for (double x : new double[]{x0, x1}) {
               for (double y : new double[]{y0, y1}) {
                  l.sendParticles(p, x, y, z, 1, 0.0, 0.0, 0.0, 0.0);
               }
            }
         }
      }
   }

   private static String info(MinecraftServer server) {
      AscensionDeal.Data d = data(server);
      return "Pending deal: "
         + d.deal
         + ". Fate: "
         + (d.fate.isEmpty() ? "none" : d.fate)
         + ". Join portal: "
         + (portalSet(server, true) ? d.joinA + " to " + d.joinB : "not set")
         + ". Stay portal: "
         + (portalSet(server, false) ? d.stayA + " to " + d.stayB : "not set")
         + ".";
   }

   public static void register() {
      CommandRegistrationCallback.EVENT
         .register(
            (CommandRegistrationCallback)(dispatcher, ctx, selection) -> dispatcher.register(
               (LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal("peco")
                        .then(
                           ((LiteralArgumentBuilder)Commands.literal("ascension").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)))
                              .then(
                                 ((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal("portal").then(portal("join", true)))
                                       .then(portal("stay", false)))
                                    .then(
                                       Commands.literal("show")
                                          .executes(
                                             c -> {
                                                if (!Seasons.isEnabled("ascension_deal")) {
                                                   ((CommandSourceStack)c.getSource()).sendFailure(Component.literal("Not active this season."));
                                                   return 0;
                                                }
                                                showServer = ((CommandSourceStack)c.getSource()).getServer();
                                                showUntil = showServer.getTickCount() + 200;
                                                ((CommandSourceStack)c.getSource())
                                                   .sendSuccess(
                                                      () -> Component.literal("Showing both portal areas for 10 seconds (join = end rod, stay = soul fire)."),
                                                      false
                                                   );
                                                return 1;
                                             }
                                          )
                                    )
                              )
                        ))
                     .then(
                        ((LiteralArgumentBuilder)Commands.literal("skin").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)))
                           .then(
                              ((LiteralArgumentBuilder)Commands.literal("peco_watcher")
                                    .then(Commands.literal("on").executes(c -> setSkin((CommandSourceStack)c.getSource(), true))))
                                 .then(Commands.literal("off").executes(c -> setSkin((CommandSourceStack)c.getSource(), false)))
                           )
                     ))
                  .then(
                     ((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal(
                                          "deal"
                                       )
                                       .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)))
                                    .then(
                                       Commands.literal("fate")
                                          .then(
                                             Commands.argument("fate", StringArgumentType.word())
                                                .suggests((c, b) -> SharedSuggestionProvider.suggest(new String[]{"none", "accepted", "declined"}, b))
                                                .executes(c -> {
                                                   if (!Seasons.isEnabled("ascension_deal")) {
                                                      ((CommandSourceStack)c.getSource()).sendFailure(Component.literal("Not active this season."));
                                                      return 0;
                                                   }
                                                   String v = StringArgumentType.getString(c, "fate");
                                                   if (!v.equals("none") && !v.equals("accepted") && !v.equals("declined")) {
                                                      ((CommandSourceStack)c.getSource()).sendFailure(Component.literal("Use none, accepted or declined."));
                                                      return 0;
                                                   } else {
                                                      setFate(((CommandSourceStack)c.getSource()).getServer(), v.equals("none") ? "" : v);
                                                      ((CommandSourceStack)c.getSource())
                                                         .sendSuccess(() -> Component.literal("Peco's lasting fate: " + v + "."), true);
                                                      return 1;
                                                   }
                                                })
                                          )
                                    ))
                                 .then(Commands.literal("info").executes(c -> {
                                    if (!Seasons.isEnabled("ascension_deal")) {
                                       ((CommandSourceStack)c.getSource()).sendFailure(Component.literal("Not active this season."));
                                       return 0;
                                    }
                                    String s = info(((CommandSourceStack)c.getSource()).getServer());
                                    ((CommandSourceStack)c.getSource()).sendSuccess(() -> Component.literal(s), false);
                                    return 1;
                                 })))
                              .then(
                                 Commands.literal("set")
                                    .then(
                                       Commands.argument("deal", StringArgumentType.word())
                                          .suggests((c, b) -> SharedSuggestionProvider.suggest(new String[]{"none", "accepted", "declined"}, b))
                                          .executes(c -> {
                                             String v = StringArgumentType.getString(c, "deal");
                                             if (!v.equals("none") && !v.equals("accepted") && !v.equals("declined")) {
                                                ((CommandSourceStack)c.getSource()).sendFailure(Component.literal("Use none, accepted or declined."));
                                                return 0;
                                             } else {
                                                return setDeal((CommandSourceStack)c.getSource(), v);
                                             }
                                          })
                                    )
                              ))
                           .then(Commands.literal("accept").executes(c -> setDeal((CommandSourceStack)c.getSource(), "accepted"))))
                        .then(Commands.literal("decline").executes(c -> setDeal((CommandSourceStack)c.getSource(), "declined")))
                  )
            )
         );
      ServerTickEvents.END_SERVER_TICK.register((EndTick)server -> {
         if (showServer == server && server.getTickCount() < showUntil && server.getTickCount() % 5 == 0) {
            ServerLevel l = chamber(server);
            if (l != null) {
               AscensionDeal.Data d = data(server);
               outline(l, d.joinA, d.joinB, ParticleTypes.END_ROD);
               outline(l, d.stayA, d.stayB, ParticleTypes.SOUL_FIRE_FLAME);
            }
         }
      });
   }

   public static final class Data extends SavedData {
      String deal = "none";
      String joinA = "";
      String joinB = "";
      String stayA = "";
      String stayB = "";
      boolean stage5;
      boolean skin;
      String fate = "";
   }
}
