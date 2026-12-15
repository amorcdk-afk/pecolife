package com.deathdimension.power;

import com.deathdimension.Ability;
import com.deathdimension.Buff;
import com.deathdimension.DeathDimension;
import com.deathdimension.Perk;
import com.deathdimension.Upgrade;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

public final class PowerTree {
   private static final Map<String, String> PARENT = new LinkedHashMap<>();
   private static final Map<String, Integer> LAYER = new LinkedHashMap<>();
   public static final Map<String, Integer> GEM = new LinkedHashMap<>();

   private static void node3(String id, String parent, int gem) {
      node(3, id, parent);
      GEM.put(id, gem);
   }

   private static void node(int layer, String id, String parent) {
      PARENT.put(id, parent);
      LAYER.put(id, layer);
   }

   private PowerTree() {
   }

   public static String parent(String id) {
      return PARENT.getOrDefault(id, "");
   }

   public static int layer(String id) {
      return LAYER.getOrDefault(id, 0);
   }

   public static int order(String id) {
      int i = 0;

      for (String k : PARENT.keySet()) {
         if (k.equals(id)) {
            return LAYER.get(id) * 100 + i;
         }

         i++;
      }

      return Integer.MAX_VALUE;
   }

   static void sortAndCheck(List<Power> all) {
      all.sort(Comparator.comparingInt(px -> order(px.key())));

      for (String id : PARENT.keySet()) {
         if (Perk.byKey(id) == null) {
            DeathDimension.LOGGER.warn("Power tree: {} has no power", id);
         }
      }

      for (Power p : all) {
         if (!PARENT.containsKey(p.key())) {
            DeathDimension.LOGGER.warn("Power tree: power {} is not on the tree", p.key());
         }
      }
   }

   private static boolean owns(Player p, String id) {
      Perk perk = Perk.byKey(id);
      if (perk instanceof Power pw) {
         return pw.has(p);
      } else if (perk instanceof Buff b) {
         return Buff.level(p, b.key()) > 0;
      } else if (perk instanceof Upgrade u) {
         return Math.round(u.current(p) / u.amount()) > 0L;
      } else {
         return perk instanceof Ability a ? Ability.has(p, a.key()) : false;
      }
   }

   public static boolean unlocked(Player p, String id) {
      if (!PARENT.containsKey(id)) {
         return true;
      } else if (owns(p, id)) {
         return true;
      } else {
         String par = PARENT.get(id);
         return par.isEmpty() || owns(p, par);
      }
   }

   private static void line(ServerPlayer p, Component c) {
      p.sendSystemMessage(c);
   }

   private static int show(ServerPlayer p) {
      line(p, Component.literal("Power tree").withStyle(new ChatFormatting[]{ChatFormatting.GOLD, ChatFormatting.BOLD}));

      for (int layer = 0; layer <= 3; layer++) {
         MutableComponent row = Component.literal("Layer " + layer + ":  ").withStyle(ChatFormatting.GRAY);

         for (String id : PARENT.keySet()) {
            if (LAYER.get(id) == layer) {
               Perk pw = Perk.byKey(id);
               if (pw != null) {
                  int lv = owns(p, id) ? (pw instanceof Power pp ? pp.level(p) : (pw instanceof Buff bb ? Buff.level(p, bb.key()) : 1)) : 0;
                  ChatFormatting colour = lv > 0 ? ChatFormatting.GREEN : (unlocked(p, id) ? ChatFormatting.YELLOW : ChatFormatting.DARK_GRAY);
                  String par = PARENT.get(id);
                  String tail = lv > 1 ? " x2" : "";
                  String from = par.isEmpty() ? "" : " <" + par + ">";
                  row.append(Component.literal(pw.name() + tail).withStyle(colour)).append(Component.literal(from + "   ").withStyle(ChatFormatting.DARK_GRAY));
               }
            }
         }

         line(p, row);
      }

      line(
         p,
         Component.literal("Green: owned. Yellow: can be offered. Grey: needs the power in <>.")
            .withStyle(new ChatFormatting[]{ChatFormatting.GRAY, ChatFormatting.ITALIC})
      );
      return 1;
   }

   public static void register() {
      CommandRegistrationCallback.EVENT
         .register(
            (CommandRegistrationCallback)(dispatcher, ctx, selection) -> dispatcher.register(
               (LiteralArgumentBuilder)Commands.literal("peco")
                  .then(Commands.literal("tree").executes(c -> show(((CommandSourceStack)c.getSource()).getPlayerOrException())))
            )
         );
   }

   static {
      node(0, "climb", "");
      node(0, "air_dash", "");
      node(0, "ward_protection", "");
      node(0, "watchers_eyes", "");
      node(1, "sticky", "climb");
      node(1, "crawl", "climb");
      node(1, "air_launch", "air_dash");
      node(1, "high_jump", "air_dash");
      node(1, "ward_fire", "ward_protection");
      node(1, "iron_skin", "ward_protection");
      node(1, "night_heart", "watchers_eyes");
      node(1, "keen_edge", "watchers_eyes");
      node(2, "bouncy", "sticky");
      node(2, "light_step", "sticky");
      node(2, "momentum", "crawl");
      node(2, "fleet_foot", "crawl");
      node(2, "camel_dash", "air_launch");
      node(2, "ward_fall", "air_launch");
      node(2, "deep_breath", "high_jump");
      node(2, "miners_grip", "high_jump");
      node(2, "ward_blast", "ward_fire");
      node(2, "woolly", "ward_fire");
      node(2, "unmovable", "iron_skin");
      node(2, "ward_projectile", "iron_skin");
      node(2, "soul_tether", "night_heart");
      node(2, "long_reach", "night_heart");
      node(2, "quick_hands", "keen_edge");
      node(2, "spiked_shield", "keen_edge");
      node3("springy_legs", "bouncy", 7920730);
      node3("rubber_bones", "bouncy", 15790290);
      node3("silent_step", "light_step", 5921390);
      node3("sure_foot", "light_step", 9858630);
      node3("second_wind", "momentum", 16766790);
      node3("stampede", "momentum", 13138000);
      node3("swimmer", "fleet_foot", 3975910);
      node3("light_weight", "fleet_foot", 15133685);
      node3("desert_hide", "camel_dash", 5283900);
      node3("far_hands", "camel_dash", 13806190);
      node3("featherfall", "ward_fall", 11192510);
      node3("lucky_charm", "ward_fall", 3988590);
      node3("diver", "deep_breath", 5949630);
      node3("barnacle_shell", "deep_breath", 13150870);
      node3("gem_cutter", "miners_grip", 5301990);
      node3("digger_back", "miners_grip", 9863780);
      node3("shockproof", "ward_blast", 14433330);
      node3("bomb_hardened", "ward_blast", 7237235);
      node3("cosy_fleece", "woolly", 16119280);
      node3("thick_hide", "woolly", 10511420);
      node3("bedrock", "unmovable", 3947586);
      node3("stone_fist", "unmovable", 8553095);
      node3("arrow_catcher", "ward_projectile", 12492910);
      node3("nimble", "ward_projectile", 13150850);
      node3("soul_vigor", "soul_tether", 5294300);
      node3("spirit_step", "soul_tether", 6599935);
      node3("giant_grasp", "long_reach", 15124570);
      node3("lancer", "long_reach", 5291690);
      node3("whirlwind", "quick_hands", 14475755);
      node3("flurry", "quick_hands", 16435260);
      node3("thorn_hide", "spiked_shield", 12464710);
      node3("bulwark", "spiked_shield", 9858630);
      String[][] extra = new String[][]{
         {"shield_bash", "ward_protection"},
         {"jump", "high_jump"},
         {"regeneration", "iron_skin"},
         {"strength", "keen_edge"},
         {"night_vision", "night_heart"},
         {"fire_resistance", "ward_fire"},
         {"water_breathing", "deep_breath"},
         {"dolphins_grace", "fleet_foot"},
         {"slow_falling", "ward_fall"},
         {"resistance", "unmovable"},
         {"speed", "momentum"},
         {"damage", "spiked_shield"},
         {"armor", "ward_projectile"},
         {"toughness", "ward_blast"},
         {"luck", "miners_grip"},
         {"attack_speed", "quick_hands"},
         {"shorter", "light_step"}
      };

      for (String[] e : extra) {
         node(LAYER.get(e[1]) + 1, e[0], e[1]);
      }
   }
}
