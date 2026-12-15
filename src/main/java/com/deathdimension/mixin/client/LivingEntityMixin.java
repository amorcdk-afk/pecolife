package com.deathdimension.mixin.client;

import com.deathdimension.CartoonLogic;
import com.deathdimension.power.Climb;
import com.deathdimension.power.PlayerFlags;
import com.deathdimension.power.Powers;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = {LivingEntity.class}, remap = false)
public abstract class LivingEntityMixin {
   @Inject(
      method = {"onClimbable"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void pecolife$cling(CallbackInfoReturnable<Boolean> cir) {
      if (Climb.clinging((LivingEntity)(Object)this)) {
         cir.setReturnValue(true);
      }
   }

   @Inject(
      method = {"isSuppressingSlidingDownLadder"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void pecolife$hold(CallbackInfoReturnable<Boolean> cir) {
      LivingEntity self = (LivingEntity)(Object)this;
      if (Climb.clinging(self)) {
         cir.setReturnValue(!self.isShiftKeyDown());
      }
   }

   @Inject(
      method = {"travel"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void pecolife$stuck(Vec3 input, CallbackInfo ci) {
      LivingEntity self = (LivingEntity)(Object)this;
      if (self instanceof Player && !self.isSpectator()) {
         if (PlayerFlags.has(self, 16) || PlayerFlags.has(self, 64)) {
            self.setDeltaMovement(Vec3.ZERO);
            ci.cancel();
         } else if (PlayerFlags.has(self, 32)) {
            CartoonLogic.coyoteMove(self, input);
            ci.cancel();
         }
      }
   }

   private boolean pecolife$powerGlide() {
      LivingEntity self = (LivingEntity)(Object)this;
      return self instanceof Player && PlayerFlags.has(self, 8) && !self.onGround() && !self.isPassenger();
   }

   @Inject(
      method = {"canGlide"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void pecolife$glide(CallbackInfoReturnable<Boolean> cir) {
      if (this.pecolife$powerGlide()) {
         cir.setReturnValue(true);
      }
   }

   @Inject(
      method = {"updateFallFlying"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void pecolife$noWear(CallbackInfo ci) {
      LivingEntity self = (LivingEntity)(Object)this;
      if (this.pecolife$powerGlide()) {
         for (EquipmentSlot slot : EquipmentSlot.VALUES) {
            if (LivingEntity.canGlideUsing(self.getItemBySlot(slot), slot)) {
               return;
            }
         }

         self.checkFallDistanceAccumulation();
         ci.cancel();
      }
   }

   @WrapMethod(
      method = {"hurtServer"}
   )
   private boolean pecolife$powers(ServerLevel level, DamageSource source, float amount, Operation<Boolean> original) {
      return (Boolean)original.call(new Object[]{level, source, Powers.modifyDamage((LivingEntity)(Object)this, source, amount)});
   }
}
