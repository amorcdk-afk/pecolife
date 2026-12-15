package com.deathdimension;

import com.deathdimension.power.Power;
import com.deathdimension.power.Powers;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;

public interface Perk {
   String key();

   String name();

   String description();

   Item icon();

   void apply(Player var1);

   default int weight() {
      return 10;
   }

   static List<Perk> offerable() {
      List<Perk> all = new ArrayList<>();

      for (Upgrade u : Upgrade.ALL) {
         if (!u.key().equals("health")) {
            all.add(u);
         }
      }

      all.addAll(Buff.ALL);
      all.addAll(Ability.ALL);
      all.addAll(Powers.ALL);
      return all;
   }

   static Perk byKey(String key) {
      for (Upgrade u : Upgrade.ALL) {
         if (u.key().equals(key)) {
            return u;
         }
      }

      for (Buff b : Buff.ALL) {
         if (b.key().equals(key)) {
            return b;
         }
      }

      for (Ability a : Ability.ALL) {
         if (a.key().equals(key)) {
            return a;
         }
      }

      for (Power pw : Powers.ALL) {
         if (pw.key().equals(key)) {
            return pw;
         }
      }

      return null;
   }
}
