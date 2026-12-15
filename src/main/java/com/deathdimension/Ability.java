package com.deathdimension;

import java.util.List;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

public record Ability(String key, String name, String description, Item icon, int weight) implements Perk {
   public static final List<Ability> ALL = List.of(
      new Ability("shield_bash", "Shield Bash", "Hold a shield and press the Use Power key (R) to slam enemies ahead", Items.SHIELD, 10)
   );

   public static boolean has(Player p, String key) {
      return p.entityTags().contains("dd_buff_" + key + "_1");
   }

   @Override
   public void apply(Player player) {
      Buff.setLevel(player, this.key, 1);
   }
}
