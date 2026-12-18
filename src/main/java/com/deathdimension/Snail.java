package com.deathdimension;

import java.util.UUID;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.navigation.WallClimberNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.Vec3;

/**
 * "The Patient Ones" wildcard's snail. Server-side lifecycle (who it's hunting, when it
 * respawns, when it should teleport) lives in {@link Snails}; this class only handles its
 * own local movement/animation-state each tick plus the touch-kill check.
 */
public class Snail extends PathfinderMob {
   public static EntityType<Snail> TYPE;

   public static final String STATE_WALKING = "walking";
   public static final String STATE_FLOATING = "floating";
   public static final String STATE_FALLING = "falling";
   public static final String STATE_UNDERWATER = "underwater";
   public static final String STATE_CLIMBING = "climbing";
   public static final String STATE_TELEPORTING = "teleporting";
   public static final String STATE_DESPAWNING = "despawning";

   private static final EntityDataAccessor<String> STATE = SynchedEntityData.defineId(Snail.class, EntityDataSerializers.STRING);
   private static final EntityDataAccessor<String> SNAIL_NAME = SynchedEntityData.defineId(Snail.class, EntityDataSerializers.STRING);
   private static final EntityDataAccessor<Boolean> PAUSED = SynchedEntityData.defineId(Snail.class, EntityDataSerializers.BOOLEAN);
   private static final EntityDataAccessor<String> OWNER_SYNC = SynchedEntityData.defineId(Snail.class, EntityDataSerializers.STRING);

   private double lastY;
   private int fallTicks;
   private int teleportTicks;
   private int despawnTicks;
   private Vec3 lastPosForProgress;
   private int noProgressTicks;
   private boolean usingFallbackApproach;
   private String lastVisualState = STATE_WALKING;
   private int ticksInVisualState;
   private int burnSoundCooldown;
   private int lavaSoundCooldown;
   private int lungeCooldown;
   private int breakCooldown;

   public Snail(EntityType<? extends Snail> type, Level level) {
      super(type, level);
      this.setPathfindingMalus(PathType.WATER, 0.0F);
      this.setPathfindingMalus(PathType.LAVA, 0.0F);
      this.setPathfindingMalus(PathType.FIRE, 0.0F);
      this.setPathfindingMalus(PathType.DAMAGING, 0.0F);
      this.lastY = this.getY();
   }

   @Override
   protected PathNavigation createNavigation(Level level) {
      WallClimberNavigation nav = new WallClimberNavigation(this, level);
      nav.setCanFloat(true);
      return nav;
   }

   public static AttributeSupplier.Builder createAttributes() {
      return PathfinderMob.createMobAttributes()
         .add(Attributes.MAX_HEALTH, 1.0)
         .add(Attributes.MOVEMENT_SPEED, 0.1)
         .add(Attributes.FOLLOW_RANGE, 128.0)
         .add(Attributes.STEP_HEIGHT, 1.0);
   }

   @Override
   protected void defineSynchedData(SynchedEntityData.Builder builder) {
      super.defineSynchedData(builder);
      builder.define(STATE, STATE_WALKING);
      builder.define(SNAIL_NAME, "");
      builder.define(PAUSED, false);
      builder.define(OWNER_SYNC, "");
   }

   public UUID owner() {
      String s = this.entityData.get(OWNER_SYNC);
      return s.isEmpty() ? null : UUID.fromString(s);
   }

   public void setOwner(UUID owner) {
      this.entityData.set(OWNER_SYNC, owner == null ? "" : owner.toString());
   }

   public int ticksInVisualState() {
      return this.ticksInVisualState;
   }

   public String debugInfo() {
      return String.format(
         "pos=%.1f,%.1f,%.1f state=%s paused=%b teleportTicks=%d despawnTicks=%d fallback=%b noProgressTicks=%d",
         this.getX(),
         this.getY(),
         this.getZ(),
         this.visualState(),
         this.isPaused(),
         this.teleportTicks,
         this.despawnTicks,
         this.usingFallbackApproach,
         this.noProgressTicks
      );
   }

   /** Distance to the owning player if they're in the same level as this snail, else a large fallback. */
   public float distanceToOwnerClient() {
      UUID id = this.owner();
      if (id == null || this.level() == null) {
         return 1000.0F;
      }
      Player p = this.level().getPlayerByUUID(id);
      return p == null ? 1000.0F : (float) this.distanceTo(p);
   }

   public String visualState() {
      return this.entityData.get(STATE);
   }

   public void setVisualState(String state) {
      this.entityData.set(STATE, state);
   }

   public String snailName() {
      return this.entityData.get(SNAIL_NAME);
   }

   public void setSnailName(String name) {
      this.entityData.set(SNAIL_NAME, name);
      this.setCustomName(net.minecraft.network.chat.Component.literal(name));
      this.setCustomNameVisible(true);
   }

   public boolean isPaused() {
      return this.entityData.get(PAUSED);
   }

   public void setPaused(boolean paused) {
      this.entityData.set(PAUSED, paused);
      if (paused) {
         this.getNavigation().stop();
         this.setDeltaMovement(Vec3.ZERO);
      }
   }

   /** Smashes whatever solid blocks sit between the snail and its target (never bedrock or near a task statue). */
   private void breakInTheWay(ServerLevel level, Vec3 toOwner) {
      Vec3 dir = toOwner.lengthSqr() < 1.0E-4 ? Vec3.ZERO : toOwner.normalize();
      for (double step = 0.7; step <= 1.5; step += 0.8) {
         Vec3 at = this.position().add(dir.x * step, 0.0, dir.z * step);
         int bx = net.minecraft.util.Mth.floor(at.x);
         int bz = net.minecraft.util.Mth.floor(at.z);
         int by = net.minecraft.util.Mth.floor(this.getY() + 0.25);
         int height = toOwner.y > 0.5 ? 3 : 1;
         for (int i = 0; i < height; i++) {
            BlockPos pos = new BlockPos(bx, by + i, bz);
            net.minecraft.world.level.block.state.BlockState st = level.getBlockState(pos);
            if (!st.isAir() && st.getFluidState().isEmpty() && st.getDestroySpeed(level, pos) >= 0.0F && !TaskSystem.nearStatue(level, Vec3.atCenterOf(pos), 5.0)) {
               level.destroyBlock(pos, false, this);
            }
         }
      }
   }

   public void beginTeleport() {
      this.teleportTicks = (int) WcConfig.num("snails", "anim_teleport_fade_ticks", 10);
      this.setVisualState(STATE_TELEPORTING);
   }

   public void beginDespawn() {
      this.despawnTicks = (int) WcConfig.num("snails", "anim_despawn_sink_ticks", 20);
      this.setVisualState(STATE_DESPAWNING);
      this.setPaused(true);
   }

   @Override
   public void tick() {
      super.tick();
      if (!this.level().isClientSide() && this.isPaused()) {
         this.setNoGravity(false);
      }
      if (this.teleportTicks > 0) {
         this.teleportTicks--;
      }

      if (this.despawnTicks > 0) {
         this.despawnTicks--;
      }

      if (this.lungeCooldown > 0) {
         this.lungeCooldown--;
      }

      String vs = this.visualState();
      if (vs.equals(this.lastVisualState)) {
         this.ticksInVisualState++;
      } else {
         this.lastVisualState = vs;
         this.ticksInVisualState = 0;
         if (!this.level().isClientSide()) {
            if (vs.equals(STATE_FALLING)) {
               this.playSound(Sounds.SNAIL_FALL, 1.0F, 1.0F);
            } else if (vs.equals(STATE_FLOATING)) {
               this.playSound(Sounds.SNAIL_PROPELLER, 1.0F, 1.0F);
            }
         }
      }

      if (!this.level().isClientSide() && !this.isPaused() && this.teleportTicks <= 0 && this.despawnTicks <= 0) {
         this.serverStep();
      }
   }

   @Override
   protected SoundEvent getAmbientSound() {
      String vs = this.visualState();
      if (vs.equals(STATE_WALKING) || vs.equals(STATE_CLIMBING)) {
         return Sounds.SNAIL_WALK;
      } else if (vs.equals(STATE_FLOATING)) {
         return Sounds.SNAIL_FLY;
      } else if (vs.equals(STATE_UNDERWATER)) {
         return Sounds.SNAIL_DROWN;
      } else {
         return null;
      }
   }

   private void serverStep() {
      ServerLevel level = (ServerLevel) this.level();
      UUID ownerId = this.owner();
      Player owner = ownerId == null ? null : level.getServer().getPlayerList().getPlayer(ownerId);
      if (owner == null) {
         this.setVisualState(STATE_WALKING);
         return;
      }

      boolean submerged = this.isInWater() || this.isInLava();
      double dy = this.getY() - this.lastY;
      this.lastY = this.getY();
      boolean falling = dy < -0.08;
      if (falling) {
         this.fallTicks++;
      } else {
         this.fallTicks = 0;
      }

      double ownerSpeed = owner.getAttributeValue(Attributes.MOVEMENT_SPEED);
      this.getAttribute(Attributes.MOVEMENT_SPEED)
         .setBaseValue(ownerSpeed * WcConfig.num("snails", "speed_fraction_of_owner", 0.6));

      double distToOwner = this.distanceTo(owner);

      // Lunge at the owner once it's closed most of the gap, rather than only catching them by
      // plainly walking into them - gives a clear, dramatic warning right before the kill, and
      // fires well before the death itself, unlike the catch sound which can get cut off by the
      // player's own screen immediately cutting to their death/respawn.
      double lungeTriggerDistance = WcConfig.num("snails", "lunge_trigger_distance", 7.0);
      double lungeMinDistance = WcConfig.num("snails", "lunge_min_distance", 1.2);
      if (this.lungeCooldown <= 0 && this.onGround() && distToOwner <= lungeTriggerDistance && distToOwner > lungeMinDistance) {
         Vec3 toOwnerFull = owner.position().subtract(this.position());
         Vec3 horiz = new Vec3(toOwnerFull.x, 0.0, toOwnerFull.z);
         if (horiz.lengthSqr() > 1.0E-4) {
            horiz = horiz.normalize();
            float yaw = (float) (Math.atan2(-horiz.x, horiz.z) * 180.0 / Math.PI);
            this.setYRot(yaw);
            this.yBodyRot = yaw;
            this.yHeadRot = yaw;
         }

         double lungeHorizontal = WcConfig.num("snails", "lunge_horizontal_speed", 0.65);
         double lungeVertical = WcConfig.num("snails", "lunge_vertical_speed", 0.45);
         this.setDeltaMovement(horiz.x * lungeHorizontal, lungeVertical, horiz.z * lungeHorizontal);
         this.lungeCooldown = (int) WcConfig.num("snails", "lunge_cooldown_ticks", 30);
         this.playSound(Sounds.SNAIL_ATTACK, 1.0F, 0.8F);
      }

      boolean needsToApproach = distToOwner > 2.0;
      if (!needsToApproach) {
         this.usingFallbackApproach = false;
         this.noProgressTicks = 0;
      } else if (!this.usingFallbackApproach) {
         this.getNavigation().moveTo(owner, 1.0);

         // Don't trust PathNavigation's own isDone()/isStuck() as proof it's actually moving
         // the entity - measure real position change directly, so a navigator that silently
         // never advances still gets overridden by the guaranteed direct-approach fallback.
         double movedThisTick = this.lastPosForProgress == null ? 1.0 : this.position().distanceTo(this.lastPosForProgress);
         if (movedThisTick < 0.01) {
            this.noProgressTicks++;
            // Relentless: stalled for a moment, or the owner is well above and no path is getting closer.
            if (this.noProgressTicks > 10 || (owner.getY() - this.getY() > 2.5 && this.noProgressTicks > 3)) {
               this.usingFallbackApproach = true;
            }
         } else {
            this.noProgressTicks = 0;
         }
      }

      this.lastPosForProgress = this.position();

      if (needsToApproach && this.usingFallbackApproach) {
         // Navigation/MoveControl are still fighting for control here (that's why we're in this
         // branch at all) - stop them outright so they don't yank the entity back/sideways against
         // our own movement every other tick, which is what produced the in-place "dancing" jitter.
         this.getNavigation().stop();

         Vec3 toOwnerFull = owner.position().subtract(this.position());
         Vec3 horiz = new Vec3(toOwnerFull.x, 0.0, toOwnerFull.z);
         if (horiz.lengthSqr() > 1.0E-4) {
            horiz = horiz.normalize();
            float yaw = (float) (Math.atan2(-horiz.x, horiz.z) * 180.0 / Math.PI);
            this.setYRot(yaw);
            this.yBodyRot = yaw;
            this.yHeadRot = yaw;
         }

         // Does anything to reach its target: breaks blocks in the way and flies up when the owner is above.
         // (Snails never take fall damage themselves, so dropping or being dropped doesn't matter.)
         double floatSpeed = WcConfig.num("snails", "relentless_speed_blocks_per_second", 3.0) / 20.0;
         double dyToOwner = toOwnerFull.y;
         boolean flyUp = dyToOwner > 0.8;
         this.setNoGravity(flyUp);
         double vy = flyUp ? Math.min(floatSpeed, dyToOwner * 0.2) : this.getDeltaMovement().y;
         this.setDeltaMovement(horiz.x * floatSpeed, vy, horiz.z * floatSpeed);
         if (this.breakCooldown > 0) {
            this.breakCooldown--;
         } else if (WcConfig.num("snails", "break_blocks", 1.0) > 0.0) {
            this.breakCooldown = (int) WcConfig.num("snails", "break_interval_ticks", 8);
            this.breakInTheWay(level, toOwnerFull);
         }
         this.move(net.minecraft.world.entity.MoverType.SELF, this.getDeltaMovement());
         this.fallDistance = 0.0;

         // This fallback also fires for an ordinary ground slide whenever real pathfinding just
         // stalls, not only when genuinely airborne over a gap - tagging all of it as "floating"
         // kept the propeller-bearing visual state (and its spinning propeller) on screen almost
         // the entire time it was chasing. Only call it floating when it's actually off the ground.
         this.setVisualState(this.onGround() && !flyUp ? STATE_WALKING : STATE_FLOATING);
      } else if (submerged) {
         this.setVisualState(STATE_UNDERWATER);
      } else if (this.fallTicks > 40) {
         this.setVisualState(STATE_FALLING);
         if (this.getDeltaMovement().y < -WcConfig.num("snails", "fall_cap_blocks_per_tick", 0.15)) {
            this.setDeltaMovement(this.getDeltaMovement().x, -WcConfig.num("snails", "fall_cap_blocks_per_tick", 0.15), this.getDeltaMovement().z);
         }
      } else if (this.onClimbable() || !this.onGround() && this.horizontalCollision) {
         this.setVisualState(STATE_CLIMBING);
      } else {
         this.setVisualState(STATE_WALKING);
      }

      if (!(needsToApproach && this.usingFallbackApproach)) {
         this.setNoGravity(false);
      }

      if (this.isOnFire()) {
         if (this.burnSoundCooldown <= 0) {
            this.playSound(Sounds.SNAIL_BURN, 1.0F, 1.0F);
            this.burnSoundCooldown = 40;
         } else {
            this.burnSoundCooldown--;
         }
      } else {
         this.burnSoundCooldown = 0;
      }

      if (this.isInLava()) {
         if (this.lavaSoundCooldown <= 0) {
            this.playSound(Sounds.SNAIL_LAVA, 1.0F, 1.0F);
            this.lavaSoundCooldown = 40;
         } else {
            this.lavaSoundCooldown--;
         }
      } else {
         this.lavaSoundCooldown = 0;
      }

      if (owner instanceof ServerPlayer sp && this.getBoundingBox().intersects(sp.getBoundingBox())) {
         Snails.onCaught(sp, this);
      }
   }

   @Override
   public boolean onClimbable() {
      return this.horizontalCollision && !this.isInWater();
   }

   @Override
   public boolean isInvulnerableTo(ServerLevel level, DamageSource source) {
      return true;
   }

   @Override
   public boolean isPushable() {
      return false;
   }

   @Override
   protected void doPush(Entity entity) {
   }

   @Override
   protected void pushEntities() {
   }

   @Override
   public boolean canBeLeashed() {
      return false;
   }

   @Override
   public boolean isPersistenceRequired() {
      return true;
   }

   @Override
   public boolean removeWhenFarAway(double distanceSq) {
      return false;
   }

   @Override
   public boolean canBreatheUnderwater() {
      return true;
   }

   @Override
   public boolean isPushedByFluid() {
      return false;
   }

   @Override
   public boolean causeFallDamage(double distance, float multiplier, DamageSource source) {
      return false;
   }

   @Override
   protected void checkFallDamage(double y, boolean onGround, net.minecraft.world.level.block.state.BlockState state, BlockPos pos) {
   }

   @Override
   public void checkDespawn() {
   }

   public static void register() {
      net.minecraft.resources.ResourceKey<EntityType<?>> key = net.minecraft.resources.ResourceKey.create(
         net.minecraft.core.registries.Registries.ENTITY_TYPE, DeathDimension.id("snail")
      );
      TYPE = Registry.register(
         BuiltInRegistries.ENTITY_TYPE,
         key,
         EntityType.Builder.<Snail>of(Snail::new, MobCategory.MISC).sized(0.7F, 0.5F).build(key)
      );
      FabricDefaultAttributeRegistry.register(TYPE, Snail.createAttributes());
   }
}
