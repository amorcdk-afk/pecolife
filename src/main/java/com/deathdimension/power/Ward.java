package com.deathdimension.power;

import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;

public final class Ward extends Power {
   private final TagKey<DamageType> tag;

   public Ward(String id, TagKey<DamageType> tag) {
      super(id);
      this.tag = tag;
   }

   @Override
   public int maxLevel() {
      return 2;
   }

   @Override
   public float modifyDamage(ServerPlayer p, DamageSource source, float amount) {
      int lvl = this.level(p);
      if (lvl > 0 && (this.tag == null || source.is(this.tag))) {
         double[] pct = PowerConfig.array(this.id, "percent");
         if (pct.length == 0) {
            return amount;
         } else {
            double reduce = pct[Math.min(lvl, pct.length) - 1];
            VisualState.bump(p, this.id);
            return amount * (float)(1.0 - reduce / 100.0);
         }
      } else {
         return amount;
      }
   }

   public static List<Ward> all() {
      return List.of(
         new Ward("ward_protection", null),
         new Ward("ward_fire", DamageTypeTags.IS_FIRE),
         new Ward("ward_blast", DamageTypeTags.IS_EXPLOSION),
         new Ward("ward_projectile", DamageTypeTags.IS_PROJECTILE),
         new Ward("ward_fall", DamageTypeTags.IS_FALL)
      );
   }
}
