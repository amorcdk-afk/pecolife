package com.deathdimension.power;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.Holder;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class Sticky extends Power {
   private final Map<UUID, Sticky.S> states = new HashMap<>();

   public Sticky() {
      super("sticky");
   }

   @Override
   public int maxLevel() {
      return 2;
   }

   public static boolean touchingWall(ServerPlayer p) {
      AABB box = p.getBoundingBox();
      return !p.level().noCollision(p, box.inflate(0.06, 0.0, 0.06)) && p.level().noCollision(p, box);
   }

   public static boolean stuck(Entity e) {
      return PlayerFlags.has(e, 16);
   }

   @Override
   public boolean onKey(ServerPlayer p, int key, boolean down) {
      if (key == 3 && down) {
         long now = p.level().getGameTime();
         Sticky.S s = this.states.computeIfAbsent(p.getUUID(), u -> new Sticky.S());
         if (stuck(p)) {
            this.release(p, s, now);
            return true;
         } else if (now >= s.readyAt && !p.isPassenger() && !p.isInWater() && touchingWall(p)) {
            s.since = now;
            s.at = p.position();
            p.resetFallDistance();
            p.setDeltaMovement(Vec3.ZERO);
            p.hurtMarked = true;
            Powers.setFlag(p, 16, true);
            p.level().playSound(null, p.blockPosition(), SoundEvents.HONEY_BLOCK_SLIDE, SoundSource.PLAYERS, 0.8F, 1.0F);
            return true;
         } else {
            p.connection
               .send(
                  new ClientboundSoundPacket(
                     Holder.direct(SoundEvents.COMPARATOR_CLICK), SoundSource.PLAYERS, p.getX(), p.getY(), p.getZ(), 0.35F, 0.7F, p.getRandom().nextLong()
                  )
               );
            return true;
         }
      } else {
         return false;
      }
   }

   @Override
   public void tick(ServerPlayer p, long now) {
      if (stuck(p)) {
         Sticky.S s = this.states.get(p.getUUID());
         if (s == null || s.at == null) {
            s = this.states.computeIfAbsent(p.getUUID(), u -> new Sticky.S());
            s.at = p.position();
            s.since = now;
         }

         long max = (long)this.num(this.level(p) >= 2 ? "max_stuck_ticks_doubled" : "max_stuck_ticks");
         p.resetFallDistance();
         p.setDeltaMovement(Vec3.ZERO);
         if (p.position().distanceToSqr(s.at) > 0.01) {
            p.connection.teleport(new PositionMoveRotation(s.at, Vec3.ZERO, 0.0F, 0.0F), Set.of(Relative.Y_ROT, Relative.X_ROT));
         }

         boolean wallGone = now % 5L == 0L && !touchingWall(p);
         if (now - s.since >= max || wallGone || p.isInWater() || p.isPassenger()) {
            this.release(p, s, now);
         }
      }
   }

   private void release(ServerPlayer p, Sticky.S s, long now) {
      Powers.setFlag(p, 16, false);
      s.readyAt = now + (long)this.num("cooldown_ticks");
      s.at = null;
      p.level().playSound(null, p.blockPosition(), SoundEvents.SLIME_BLOCK_BREAK, SoundSource.PLAYERS, 0.7F, 1.3F);
   }

   @Override
   public void onRemove(ServerPlayer p) {
      Powers.setFlag(p, 16, false);
      this.states.remove(p.getUUID());
   }

   @Override
   public void forget(UUID id) {
      this.states.remove(id);
      PlayerFlags.SERVER.computeIfPresent(id, (k, v) -> v & -17);
   }

   private static final class S {
      long since;
      long readyAt;
      Vec3 at;
   }
}
