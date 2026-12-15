package com.deathdimension.power;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;

public final class Bouncy extends Power {
   private final Map<UUID, Bouncy.S> states = new HashMap<>();

   public Bouncy() {
      super("bouncy");
   }

   private int used(Bouncy.S s, long now) {
      long window = (long)this.num("window_ticks");

      while (!s.bounces.isEmpty() && now - s.bounces.peekFirst() >= window) {
         s.bounces.pollFirst();
      }

      return s.bounces.size();
   }

   private boolean eligible(ServerPlayer p, Bouncy.S s, long now) {
      return s.wasAir && s.lastFall > this.num("min_fall_blocks") && !p.isShiftKeyDown() && !p.isInWater() && this.used(s, now) < (int)this.num("max_bounces");
   }

   @Override
   public void tick(ServerPlayer p, long now) {
      Bouncy.S s = this.states.computeIfAbsent(p.getUUID(), u -> new Bouncy.S());
      if (!p.onGround()) {
         s.wasAir = true;
         s.lastFall = Math.max(s.lastFall, p.fallDistance);
      } else {
         if (s.wasAir) {
            if (this.eligible(p, s, now)) {
               double v = launchSpeed(s.lastFall * this.num("bounce_fraction"));
               p.setDeltaMovement(p.getDeltaMovement().x, v, p.getDeltaMovement().z);
               p.hurtMarked = true;
               s.bounces.addLast(now);
               VisualState.bump(p, "bounce");
               p.level().playSound(null, p.blockPosition(), SoundEvents.SLIME_BLOCK_FALL, SoundSource.PLAYERS, 1.0F, 1.2F);
               int left = (int)this.num("max_bounces") - this.used(s, now);
               p.sendOverlayMessage(Component.literal("Bounces left this minute: " + left));
            }

            s.wasAir = false;
            s.lastFall = 0.0;
         }
      }
   }

   @Override
   public float modifyDamage(ServerPlayer p, DamageSource source, float amount) {
      if (!source.is(DamageTypeTags.IS_FALL)) {
         return amount;
      } else {
         Bouncy.S s = this.states.get(p.getUUID());
         return s != null && this.eligible(p, s, p.level().getGameTime()) ? amount * (float)this.num("damage_multiplier") : amount;
      }
   }

   @Override
   public void onRemove(ServerPlayer p) {
      this.states.remove(p.getUUID());
   }

   @Override
   public void forget(UUID id) {
      this.states.remove(id);
   }

   private static final class S {
      double lastFall;
      boolean wasAir;
      final Deque<Long> bounces = new ArrayDeque<>();
   }
}
