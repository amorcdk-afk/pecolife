package com.deathdimension;

import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

public record Upgrade(String key, String name, String description, Item icon, Holder<Attribute> attribute, double amount, Operation operation) implements Perk {
   public static final List<Upgrade> ALL = List.of(
      new Upgrade("health", "Vitality", "+1 heart", Items.GOLDEN_APPLE, Attributes.MAX_HEALTH, 2.0, Operation.ADD_VALUE),
      new Upgrade("speed", "Swiftness", "+5% movement speed", Items.SUGAR, Attributes.MOVEMENT_SPEED, 0.05, Operation.ADD_MULTIPLIED_BASE),
      new Upgrade("damage", "Might", "+1 attack damage", Items.IRON_SWORD, Attributes.ATTACK_DAMAGE, 1.0, Operation.ADD_VALUE),
      new Upgrade("armor", "Resilience", "+1 armor", Items.IRON_CHESTPLATE, Attributes.ARMOR, 1.0, Operation.ADD_VALUE),
      new Upgrade("toughness", "Fortitude", "+1 armor toughness", Items.NETHERITE_INGOT, Attributes.ARMOR_TOUGHNESS, 1.0, Operation.ADD_VALUE),
      new Upgrade("luck", "Fortune", "+1 luck", Items.EMERALD, Attributes.LUCK, 1.0, Operation.ADD_VALUE),
      new Upgrade("jump", "Spring", "+5% jump strength", Items.RABBIT_FOOT, Attributes.JUMP_STRENGTH, 0.05, Operation.ADD_MULTIPLIED_BASE),
      new Upgrade("attack_speed", "Haste", "+0.2 attack speed", Items.CLOCK, Attributes.ATTACK_SPEED, 0.2, Operation.ADD_VALUE),
      new Upgrade("shorter", "Shrink", "-10% height (down to 50%)", Items.BROWN_MUSHROOM, Attributes.SCALE, -0.1, Operation.ADD_MULTIPLIED_BASE)
   );

   public double current(Player player) {
      AttributeInstance inst = player.getAttribute(this.attribute);
      if (inst == null) {
         return 0.0;
      } else {
         AttributeModifier mod = inst.getModifier(DeathDimension.id("upgrade_" + this.key));
         return mod == null ? 0.0 : mod.amount();
      }
   }

   @Override
   public void apply(Player player) {
      this.applyTimes(player, 1);
   }

   public void applyTimes(Player player, int times) {
      double total = this.current(player) + this.amount * times;
      if (this.key.equals("shorter")) {
         total = Math.max(total, -0.5);
      }

      this.set(player, total);
   }

   public static Upgrade byKey(String key) {
      for (Upgrade u : ALL) {
         if (u.key.equals(key)) {
            return u;
         }
      }

      return null;
   }

   public void set(Player player, double total) {
      AttributeInstance inst = player.getAttribute(this.attribute);
      if (inst != null) {
         inst.addOrReplacePermanentModifier(new AttributeModifier(DeathDimension.id("upgrade_" + this.key), total, this.operation));
      }
   }
}
