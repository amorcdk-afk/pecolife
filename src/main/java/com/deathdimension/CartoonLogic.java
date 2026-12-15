package com.deathdimension;

import com.deathdimension.power.PlayerFlags;
import com.deathdimension.power.Power;
import com.deathdimension.power.Powers;
import com.mojang.math.Transformation;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents.Before;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.entity.Display.BlockDisplay;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class CartoonLogic {
   private static final Random RNG = new Random();
   private static final Identifier BURN = DeathDimension.id("wc_cartoon_burn");
   static boolean on;
   private static final Map<UUID, CartoonLogic.St> ST = new HashMap<>();
   private static final List<CartoonLogic.Snd> SND = new ArrayList<>();

   private CartoonLogic() {
   }

   private static double num(String key, double def) {
      return WcConfig.num("cartoon", key, def);
   }

   static void start(MinecraftServer s) {
      on = true;
      ST.clear();

      for (ServerPlayer p : s.getPlayerList().getPlayers()) {
         sync(p);
      }
   }

   static void stop(MinecraftServer s) {
      on = false;
      SND.clear();

      for (ServerPlayer p : s.getPlayerList().getPlayers()) {
         CartoonLogic.St st = ST.get(p.getUUID());
         if (st != null && st.pile != null) {
            removePile(p.level(), st);
         }

         Powers.setFlag(p, 32, false);
         Powers.setFlag(p, 64, false);
         AttributeInstance a = p.getAttribute(Attributes.MOVEMENT_SPEED);
         if (a != null && a.hasModifier(BURN)) {
            a.removeModifier(BURN);
         }

         ServerPlayNetworking.send(p, new Net.CartoonSync(false));
      }

      ST.clear();
   }

   static void sync(ServerPlayer p) {
      ServerPlayNetworking.send(p, new Net.CartoonSync(on));
   }

   static void intro(MinecraftServer s) {
      long now = s.getTickCount();

      for (int i = 0; i < 6; i++) {
         SND.add(new CartoonLogic.Snd(null, now + i * 3, 0, 0.6F + i * 0.2F));
      }

      SND.add(new CartoonLogic.Snd(null, now + 22L, 1, 1.8F));
      SND.add(new CartoonLogic.Snd(null, now + 28L, 2, 1.8F));
   }

   public static boolean blocked(ServerPlayer p) {
      return on && (PlayerFlags.has(p, 32) || PlayerFlags.has(p, 64));
   }

   private static boolean ashed(Object e) {
      return on && e instanceof ServerPlayer p && PlayerFlags.has(p, 64);
   }

   public static void coyoteMove(LivingEntity self, Vec3 input) {
      Vec3 d = self.getDeltaMovement();
      if (Math.abs(input.x) < 1.0E-4 && Math.abs(input.z) < 1.0E-4) {
         d = Vec3.ZERO;
      } else {
         float yaw = self.getYRot() * (float) (Math.PI / 180.0);
         double sin = Math.sin(yaw);
         double cos = Math.cos(yaw);
         double len = Math.max(1.0, Math.hypot(input.x, input.z));
         double accel = WcConfig.num("cartoon", "coyote_accel", 0.02);
         double ax = (input.x * cos - input.z * sin) / len * accel;
         double az = (input.z * cos + input.x * sin) / len * accel;
         double fr = WcConfig.num("cartoon", "coyote_friction", 0.985);
         double max = WcConfig.num("cartoon", "coyote_max_speed", 0.2);
         double x = (d.x + ax) * fr;
         double z = (d.z + az) * fr;
         double sp = Math.hypot(x, z);
         if (sp > max) {
            x *= max / sp;
            z *= max / sp;
         }

         d = new Vec3(x, 0.0, z);
      }

      self.setDeltaMovement(d);
      self.move(MoverType.SELF, d);
   }

   private static void play(ServerPlayer p, SoundEvent ev, float vol, float pitch) {
      play(p, Holder.direct(ev), vol, pitch);
   }

   private static void play(ServerPlayer p, Holder<SoundEvent> ev, float vol, float pitch) {
      p.connection.send(new ClientboundSoundPacket(ev, SoundSource.PLAYERS, p.getX(), p.getY(), p.getZ(), vol, pitch, RNG.nextLong()));
   }

   private static void playKind(ServerPlayer p, int kind, float pitch) {
      switch (kind) {
         case 0:
            play(p, SoundEvents.NOTE_BLOCK_FLUTE, 1.0F, pitch);
            break;
         case 1:
            play(p, SoundEvents.SLIME_JUMP, 1.0F, pitch);
            break;
         case 2:
            play(p, SoundEvents.NOTE_BLOCK_DIDGERIDOO, 1.0F, pitch);
            break;
         default:
            play(p, SoundEvents.NOTE_BLOCK_BASS, 1.0F, pitch);
      }
   }

   private static void squash(ServerPlayer p, int kind, int ticks) {
      Net.Squash pk = new Net.Squash(p.getUUID(), kind, ticks);
      ServerPlayNetworking.send(p, pk);

      for (ServerPlayer o : PlayerLookup.tracking(p)) {
         ServerPlayNetworking.send(o, pk);
      }
   }

   static boolean allowDamage(LivingEntity e, DamageSource src, float amount) {
      if (on && e instanceof ServerPlayer p) {
         if (ashed(p)) {
            return false;
         } else {
            CartoonLogic.St st = ST.computeIfAbsent(p.getUUID(), u -> new CartoonLogic.St());
            long now = p.level().getServer().getTickCount();
            if (st.chain && src.is(DamageTypeTags.IS_FALL)) {
               return false;
            } else {
               if (src.getEntity() instanceof LivingEntity hitter && hitter.getMainHandItem().is(ItemTags.SWORDS)) {
                  squash(p, 0, (int)Math.round(num("squash_seconds", 1.5) * 20.0));
                  play(p, SoundEvents.SLIME_SQUISH_SMALL, 1.0F, 1.0F);
               }

               if (src.is(DamageTypeTags.IS_FIRE)) {
                  st.fire.removeIf(fx -> now - fx[0] > num("ash_window_seconds", 10.0) * 20.0);
                  st.fire.add(new double[]{now, amount});
                  double sum = 0.0;

                  for (double[] f : st.fire) {
                     sum += f[1];
                  }

                  if (sum >= num("ash_damage", 8.0) && now >= st.ashReady) {
                     st.fire.clear();
                     startAsh(p, st, now);
                     return false;
                  }
               }

               return true;
            }
         }
      } else {
         return true;
      }
   }

   private static void startAsh(ServerPlayer p, CartoonLogic.St st, long now) {
      st.ashUntil = now + (long)(num("ash_seconds", 4.0) * 20.0);
      st.ashReady = now + (long)(num("ash_cooldown_seconds", 60.0) * 20.0);
      st.ashAt = p.position();
      st.hang = false;
      p.clearFire();
      p.setDeltaMovement(Vec3.ZERO);
      Powers.setFlag(p, 32, false);
      Powers.setFlag(p, 64, true);
      ServerLevel lv = p.level();
      lv.playSound(null, p.blockPosition(), SoundEvents.SAND_BREAK, SoundSource.PLAYERS, 1.0F, 1.0F);
      lv.playSound(null, p.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 1.0F, 1.0F);
      BlockDisplay pile = (BlockDisplay)EntityTypes.BLOCK_DISPLAY.create(lv, EntitySpawnReason.EVENT);
      if (pile != null) {
         pile.setBlockState(Blocks.GRAVEL.defaultBlockState());
         pile.setTransformation(new Transformation(new Vector3f(-0.45F, 0.0F, -0.45F), new Quaternionf(), new Vector3f(0.9F, 0.35F, 0.9F), new Quaternionf()));
         pile.setPos(p.getX(), p.getY(), p.getZ());
         lv.addFreshEntity(pile);
         st.pile = pile.getUUID();
      }
   }

   private static void removePile(Level level, CartoonLogic.St st) {
      if (st.pile != null && level instanceof ServerLevel lv && lv.getEntity(st.pile) != null) {
         lv.getEntity(st.pile).discard();
      }

      st.pile = null;
   }

   private static void reform(ServerPlayer p, CartoonLogic.St st) {
      Powers.setFlag(p, 64, false);
      removePile(p.level(), st);
      ServerLevel lv = p.level();
      lv.sendParticles(ParticleTypes.POOF, p.getX(), p.getY() + 1.0, p.getZ(), 30, 0.4, 0.6, 0.4, 0.05);
      lv.playSound(null, p.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.6F, 1.6F);
      p.setHealth((float)num("ash_health", 4.0));
      squash(p, 1, 6);
      st.ashAt = null;
   }

   static void tick(MinecraftServer s) {
      long now = s.getTickCount();

      for (int i = SND.size() - 1; i >= 0; i--) {
         CartoonLogic.Snd n = SND.get(i);
         if (now >= n.due) {
            SND.remove(i);

            for (ServerPlayer p : s.getPlayerList().getPlayers()) {
               if (n.who == null || n.who.equals(p.getUUID())) {
                  playKind(p, n.kind, n.pitch);
               }
            }
         }
      }

      for (ServerPlayer px : s.getPlayerList().getPlayers()) {
         if (!px.isSpectator() && px.isAlive()) {
            CartoonLogic.St st = ST.computeIfAbsent(px.getUUID(), u -> new CartoonLogic.St());
            ServerLevel lv = px.level();
            AttributeInstance speed = px.getAttribute(Attributes.MOVEMENT_SPEED);
            if (speed != null) {
               boolean burning = px.isOnFire();
               if (burning && !speed.hasModifier(BURN)) {
                  speed.addOrUpdateTransientModifier(new AttributeModifier(BURN, num("burn_speed", 0.4), Operation.ADD_MULTIPLIED_TOTAL));
               } else if (!burning && speed.hasModifier(BURN)) {
                  speed.removeModifier(BURN);
               }

               if (burning && now % 2L == 0L) {
                  lv.sendParticles(ParticleTypes.SMOKE, px.getX(), px.getY() + 0.3, px.getZ(), 2, 0.15, 0.1, 0.15, 0.01);
               }
            }

            if (st.ashUntil > 0L) {
               if (now >= st.ashUntil) {
                  st.ashUntil = 0L;
                  reform(px, st);
               } else {
                  if (st.ashAt != null && px.position().distanceToSqr(st.ashAt) > 0.04) {
                     px.connection.teleport(new PositionMoveRotation(st.ashAt, Vec3.ZERO, 0.0F, 0.0F), Set.of(Relative.Y_ROT, Relative.X_ROT));
                  }

                  px.clearFire();
                  if (now % 2L == 0L) {
                     lv.sendParticles(ParticleTypes.ASH, px.getX(), px.getY() + 1.0, px.getZ(), 6, 0.3, 0.5, 0.3, 0.01);
                  }
               }
            } else {
               double y = px.getY();
               boolean ground = px.onGround();
               boolean special = px.isInWater() || px.isPassenger() || px.getAbilities().flying || px.isFallFlying() || px.onClimbable();
               if (st.hang) {
                  boolean standing = !lv.noCollision(px, px.getBoundingBox().move(0.0, -0.15, 0.0));
                  if (now >= st.hangEnd || standing || special) {
                     st.hang = false;
                     Powers.setFlag(px, 32, false);
                  }
               } else if (st.wasGround && !ground && st.armed && !special && y - st.lastY <= 0.01) {
                  double drop = num("coyote_drop_blocks", 6.0);
                  AABB column = px.getBoundingBox().expandTowards(0.0, -drop, 0.0);
                  if (lv.noCollision(px, column) && !lv.containsAnyLiquid(column)) {
                     st.hang = true;
                     st.armed = false;
                     st.hangEnd = now + (long)(num("coyote_seconds", 2.0) * 20.0);
                     st.hangY = y;
                     Powers.setFlag(px, 32, true);
                     SND.add(new CartoonLogic.Snd(px.getUUID(), now, 3, 0.9F));
                     SND.add(new CartoonLogic.Snd(px.getUUID(), now + 5L, 3, 0.6F));
                  }
               }

               if (ground) {
                  st.armed = true;
               }

               if (special) {
                  st.maxY = y;
                  st.airborne = false;
               } else if (ground) {
                  if (st.airborne) {
                     landed(px, st, lv, y);
                  }

                  st.maxY = y;
                  st.airborne = false;
               } else {
                  if (!st.airborne) {
                     st.maxY = Math.max(y, st.lastY);
                  }

                  st.airborne = true;
                  st.maxY = Math.max(st.maxY, y);
               }

               st.wasGround = ground;
               st.lastY = y;
            }
         } else {
            ST.remove(px.getUUID());
         }
      }
   }

   private static void landed(ServerPlayer p, CartoonLogic.St st, ServerLevel lv, double y) {
      double fall = st.maxY - y;
      BlockState below = lv.getBlockState(p.blockPosition().below());
      boolean soft = below.is(BlockTags.BEDS) || below.is(Blocks.SLIME_BLOCK) || below.is(Blocks.HONEY_BLOCK);
      double h = fall * num("bounce_fraction", 0.6);
      if (!soft && !p.isShiftKeyDown() && fall > num("bounce_min_fall", 3.0) && h >= num("bounce_min_height", 1.0)) {
         st.chain = true;
         st.bounces++;
         Vec3 m = p.getDeltaMovement();
         p.setDeltaMovement(m.x, Power.launchSpeed(h), m.z);
         p.hurtMarked = true;
         lv.playSound(null, p.blockPosition(), SoundEvents.SLIME_JUMP, SoundSource.PLAYERS, 1.0F, 0.8F + 0.15F * st.bounces);
         squash(p, 1, 6);
         st.maxY = y;
      } else {
         st.chain = false;
         st.bounces = 0;
      }
   }

   public static void register() {
      AttackBlockCallback.EVENT
         .register((AttackBlockCallback)(player, level, hand, pos, dir) -> (InteractionResult)(ashed(player) ? InteractionResult.FAIL : InteractionResult.PASS));
      AttackEntityCallback.EVENT
         .register(
            (AttackEntityCallback)(player, level, hand, entity, hit) -> (InteractionResult)(ashed(player) ? InteractionResult.FAIL : InteractionResult.PASS)
         );
      UseBlockCallback.EVENT
         .register((UseBlockCallback)(player, level, hand, hit) -> (InteractionResult)(ashed(player) ? InteractionResult.FAIL : InteractionResult.PASS));
      UseItemCallback.EVENT
         .register((UseItemCallback)(player, level, hand) -> (InteractionResult)(ashed(player) ? InteractionResult.FAIL : InteractionResult.PASS));
      UseEntityCallback.EVENT
         .register(
            (UseEntityCallback)(player, level, hand, entity, hit) -> (InteractionResult)(ashed(player) ? InteractionResult.FAIL : InteractionResult.PASS)
         );
      PlayerBlockBreakEvents.BEFORE.register((Before)(level, player, pos, state, be) -> !ashed(player));
   }

   private record Snd(UUID who, long due, int kind, float pitch) {
   }

   private static final class St {
      boolean wasGround = true;
      boolean armed = true;
      boolean airborne;
      boolean hang;
      boolean chain;
      double lastY;
      double maxY;
      double hangY;
      long hangEnd;
      long ashUntil;
      long ashReady;
      int bounces;
      UUID pile;
      Vec3 ashAt;
      final List<double[]> fire = new ArrayList<>();
   }
}
