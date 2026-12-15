package com.deathdimension.power;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;

public final class TreePowers extends Power {
   private final List<TreePowers.Bonus> bonuses;

   private TreePowers(String id, List<TreePowers.Bonus> bonuses) {
      super(id);
      this.bonuses = bonuses;
   }

   @Override
   public int maxLevel() {
      return 2;
   }

   @Override
   public void tick(ServerPlayer p, long now) {
      int lvl = this.level(p);
      if (lvl > 0) {
         for (int i = 0; i < this.bonuses.size(); i++) {
            TreePowers.Bonus b = this.bonuses.get(i);
            setMod(p, b.attribute, "power_" + this.id + "_" + i, lvl > 1 ? b.a2 : b.a1, b.op);
         }
      }
   }

   @Override
   public void onRemove(ServerPlayer p) {
      for (int i = 0; i < this.bonuses.size(); i++) {
         clearMod(p, this.bonuses.get(i).attribute, "power_" + this.id + "_" + i);
      }
   }

   private static TreePowers of(String id, Object... spec) {
      List<TreePowers.Bonus> l = new ArrayList<>();

      for (int i = 0; i < spec.length; i += 4) {
         l.add(new TreePowers.Bonus((Holder<Attribute>)spec[i], (Operation)spec[i + 1], (Double)spec[i + 2], (Double)spec[i + 3]));
      }

      return new TreePowers(id, l);
   }

   public static List<TreePowers> all() {
      Operation add = Operation.ADD_VALUE;
      Operation base = Operation.ADD_MULTIPLIED_BASE;
      return List.of(
         of("springy_legs", Attributes.SAFE_FALL_DISTANCE, add, 3.0, 6.0),
         of("rubber_bones", Attributes.FALL_DAMAGE_MULTIPLIER, base, -0.3, -0.6),
         of("silent_step", Attributes.SNEAKING_SPEED, add, 0.3, 0.6),
         of("sure_foot", Attributes.MOVEMENT_EFFICIENCY, add, 0.3, 0.6),
         of("second_wind", Attributes.MAX_HEALTH, add, 2.0, 4.0),
         of("stampede", Attributes.ATTACK_KNOCKBACK, add, 0.5, 1.0),
         of("swimmer", Attributes.WATER_MOVEMENT_EFFICIENCY, add, 0.4, 0.8),
         of("light_weight", Attributes.GRAVITY, base, -0.1, -0.2),
         of("desert_hide", Attributes.BURNING_TIME, base, -0.3, -0.6),
         of("far_hands", Attributes.BLOCK_INTERACTION_RANGE, add, 1.0, 2.0),
         of("featherfall", Attributes.SAFE_FALL_DISTANCE, add, 5.0, 10.0),
         of("lucky_charm", Attributes.LUCK, add, 1.0, 2.0),
         of("diver", Attributes.SUBMERGED_MINING_SPEED, add, 0.4, 0.8),
         of("barnacle_shell", Attributes.ARMOR_TOUGHNESS, add, 1.0, 2.0),
         of("gem_cutter", Attributes.MINING_EFFICIENCY, add, 1.0, 2.0),
         of("digger_back", Attributes.MAX_HEALTH, add, 2.0, 4.0, Attributes.MINING_EFFICIENCY, add, 0.5, 1.0),
         of("shockproof", Attributes.EXPLOSION_KNOCKBACK_RESISTANCE, add, 0.5, 1.0),
         of("bomb_hardened", Attributes.ARMOR, add, 2.0, 4.0),
         of("cosy_fleece", Attributes.ARMOR, add, 1.0, 2.0, Attributes.KNOCKBACK_RESISTANCE, add, 0.15, 0.3),
         of("thick_hide", Attributes.ARMOR, add, 2.0, 4.0, Attributes.ARMOR_TOUGHNESS, add, 0.5, 1.0),
         of("bedrock", Attributes.KNOCKBACK_RESISTANCE, add, 0.2, 0.4, Attributes.EXPLOSION_KNOCKBACK_RESISTANCE, add, 0.3, 0.6),
         of("stone_fist", Attributes.ATTACK_DAMAGE, add, 1.0, 2.0, Attributes.ATTACK_KNOCKBACK, add, 0.3, 0.6),
         of("arrow_catcher", Attributes.ARMOR_TOUGHNESS, add, 2.0, 4.0),
         of("nimble", Attributes.MOVEMENT_SPEED, base, 0.04, 0.08, Attributes.SNEAKING_SPEED, add, 0.1, 0.2),
         of("soul_vigor", Attributes.MAX_HEALTH, add, 2.0, 4.0),
         of("spirit_step", Attributes.MOVEMENT_SPEED, base, 0.05, 0.1, Attributes.MOVEMENT_EFFICIENCY, add, 0.2, 0.4),
         of("giant_grasp", Attributes.BLOCK_INTERACTION_RANGE, add, 1.5, 3.0, Attributes.ENTITY_INTERACTION_RANGE, add, 0.5, 1.0),
         of("lancer", Attributes.ENTITY_INTERACTION_RANGE, add, 0.5, 1.0, Attributes.ATTACK_DAMAGE, add, 1.0, 2.0),
         of("whirlwind", Attributes.SWEEPING_DAMAGE_RATIO, add, 0.25, 0.5),
         of("flurry", Attributes.ATTACK_SPEED, base, 0.15, 0.3, Attributes.MINING_EFFICIENCY, add, 0.5, 1.0),
         of("thorn_hide", Attributes.ARMOR, add, 1.0, 2.0, Attributes.ARMOR_TOUGHNESS, add, 1.0, 2.0),
         of("bulwark", Attributes.MAX_HEALTH, add, 2.0, 4.0, Attributes.KNOCKBACK_RESISTANCE, add, 0.1, 0.2)
      );
   }

   private record Bonus(Holder<Attribute> attribute, Operation op, double a1, double a2) {
   }
}
