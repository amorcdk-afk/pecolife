package com.deathdimension.power;

import com.deathdimension.Buff;
import com.deathdimension.DeathDimension;
import com.deathdimension.Perk;
import java.util.UUID;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

public abstract class Power implements Perk {
   protected final String id;

   protected Power(String id) {
      this.id = id;
   }

   @Override
   public String key() {
      return this.id;
   }

   @Override
   public String name() {
      return PowerConfig.str(this.id, "name", this.id);
   }

   @Override
   public String description() {
      return PowerConfig.str(this.id, "description", "");
   }

   @Override
   public int weight() {
      return (int)PowerConfig.num(this.id, "weight", 10.0);
   }

   @Override
   public Item icon() {
      return BuiltInRegistries.ITEM.getOptional(Identifier.parse(PowerConfig.str(this.id, "icon", "minecraft:stone"))).orElse(Items.STONE);
   }

   public int maxLevel() {
      return 1;
   }

   public final int level(Player p) {
      return Buff.level(p, this.id);
   }

   public final boolean has(Player p) {
      return this.level(p) > 0;
   }

   protected final double num(String key) {
      return PowerConfig.num(this.id, key, 0.0);
   }

   @Override
   public void apply(Player player) {
      int cur = this.level(player);
      if (cur < this.maxLevel()) {
         Buff.setLevel(player, this.id, cur + 1);
         if (player instanceof ServerPlayer sp) {
            this.onGrant(sp);
         }
      }
   }

   public final void remove(ServerPlayer p) {
      this.onRemove(p);
      Buff.setLevel(p, this.id, 0);
   }

   public void onGrant(ServerPlayer p) {
   }

   public void onRemove(ServerPlayer p) {
   }

   public void tick(ServerPlayer p, long now) {
   }

   public boolean onKey(ServerPlayer p, int key, boolean down) {
      return false;
   }

   public float modifyDamage(ServerPlayer p, DamageSource source, float amount) {
      return amount;
   }

   public void forget(UUID id) {
   }

   protected static Identifier modId(String name) {
      return DeathDimension.id(name);
   }

   protected static void setMod(ServerPlayer p, Holder<Attribute> attr, String name, double amount, Operation op) {
      AttributeInstance inst = p.getAttribute(attr);
      if (inst != null) {
         Identifier mid = modId(name);
         if (amount == 0.0) {
            if (inst.hasModifier(mid)) {
               inst.removeModifier(mid);
            }
         } else {
            AttributeModifier cur = inst.getModifier(mid);
            if (cur == null || !(Math.abs(cur.amount() - amount) < 1.0E-9)) {
               inst.addOrUpdateTransientModifier(new AttributeModifier(mid, amount, op));
            }
         }
      }
   }

   protected static void clearMod(ServerPlayer p, Holder<Attribute> attr, String name) {
      setMod(p, attr, name, 0.0, Operation.ADD_VALUE);
   }

   public static double launchSpeed(double blocks) {
      double lo = 0.0;
      double hi = 4.0;

      for (int i = 0; i < 30; i++) {
         double mid = (lo + hi) / 2.0;
         double v = mid;

         double h;
         for (h = 0.0; v > 0.0; v = (v - 0.08) * 0.98) {
            h += v;
         }

         if (h < blocks) {
            lo = mid;
         } else {
            hi = mid;
         }
      }

      return (lo + hi) / 2.0;
   }
}
