package com.deathdimension.power;

import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;

public final class AttrPower extends Power {
   private final Holder<Attribute> attribute;
   private final Operation op;

   private AttrPower(String id, Holder<Attribute> attribute, Operation op) {
      super(id);
      this.attribute = attribute;
      this.op = op;
   }

   @Override
   public int maxLevel() {
      return 2;
   }

   private String mod() {
      return "power_" + this.id;
   }

   @Override
   public void tick(ServerPlayer p, long now) {
      double[] a = PowerConfig.array(this.id, "amount");
      int lvl = this.level(p);
      if (a.length != 0 && lvl > 0) {
         setMod(p, this.attribute, this.mod(), a[Math.min(lvl, a.length) - 1], this.op);
      }
   }

   @Override
   public void onRemove(ServerPlayer p) {
      clearMod(p, this.attribute, this.mod());
   }

   public static List<AttrPower> all() {
      Operation add = Operation.ADD_VALUE;
      Operation base = Operation.ADD_MULTIPLIED_BASE;
      return List.of(
         new AttrPower("fleet_foot", Attributes.MOVEMENT_SPEED, base),
         new AttrPower("iron_skin", Attributes.ARMOR, add),
         new AttrPower("long_reach", Attributes.ENTITY_INTERACTION_RANGE, add),
         new AttrPower("unmovable", Attributes.KNOCKBACK_RESISTANCE, add),
         new AttrPower("light_step", Attributes.STEP_HEIGHT, add),
         new AttrPower("high_jump", Attributes.JUMP_STRENGTH, base),
         new AttrPower("keen_edge", Attributes.ATTACK_DAMAGE, add),
         new AttrPower("quick_hands", Attributes.ATTACK_SPEED, base),
         new AttrPower("deep_breath", Attributes.OXYGEN_BONUS, add),
         new AttrPower("miners_grip", Attributes.BLOCK_BREAK_SPEED, base)
      );
   }
}
