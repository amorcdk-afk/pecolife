package com.deathdimension;

import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

public record Buff(String key, String name, String description, Item icon, Holder<MobEffect> effect, int maxLevel) implements Perk {
   private static final String PREFIX = "dd_buff_";
   public static final List<Buff> ALL = List.of(
      new Buff("night_vision", "Night Eyes", "Permanent Night Vision", Items.GOLDEN_CARROT, MobEffects.NIGHT_VISION, 1),
      new Buff("fire_resistance", "Ember Skin", "Permanent Fire Resistance", Items.MAGMA_CREAM, MobEffects.FIRE_RESISTANCE, 1),
      new Buff("water_breathing", "Gills", "Permanent Water Breathing", Items.PUFFERFISH, MobEffects.WATER_BREATHING, 1),
      new Buff("dolphins_grace", "Tide Runner", "Permanent Dolphin's Grace", Items.HEART_OF_THE_SEA, MobEffects.DOLPHINS_GRACE, 1),
      new Buff("slow_falling", "Featherfall", "Permanent Slow Falling", Items.FEATHER, MobEffects.SLOW_FALLING, 1),
      new Buff("regeneration", "Renewal", "Permanent Regeneration (stacks to II)", Items.GHAST_TEAR, MobEffects.REGENERATION, 2),
      new Buff("resistance", "Bulwark", "Permanent Resistance (stacks to II)", Items.SHIELD, MobEffects.RESISTANCE, 2),
      new Buff("strength", "Rage", "Permanent Strength (stacks to II)", Items.BLAZE_POWDER, MobEffects.STRENGTH, 2)
   );

   public static int level(Player p, String key) {
      String start = "dd_buff_" + key + "_";

      for (String t : p.entityTags()) {
         if (t.startsWith(start)) {
            try {
               return Integer.parseInt(t.substring(start.length()));
            } catch (NumberFormatException var6) {
            }
         }
      }

      return 0;
   }

   public static void setLevel(Player p, String key, int level) {
      String start = "dd_buff_" + key + "_";
      p.entityTags().removeIf(t -> t.startsWith(start));
      if (level > 0) {
         p.addTag(start + level);
      }
   }

   @Override
   public void apply(Player player) {
      int cur = level(player, this.key);
      if (cur < this.maxLevel) {
         setLevel(player, this.key, cur + 1);
      }
   }

   public static void refresh(ServerPlayer p) {
      for (Buff b : ALL) {
         int lvl = level(p, b.key);
         if (lvl > 0) {
            p.addEffect(new MobEffectInstance(b.effect, 260, lvl - 1, true, false, true));
         }
      }
   }

   public static void copy(Player from, Player to) {
      for (String t : from.entityTags()) {
         if (t.startsWith("dd_buff_")) {
            to.addTag(t);
         }
      }
   }
}
