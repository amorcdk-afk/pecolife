package com.deathdimension.power;

import com.deathdimension.Buff;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class Woolly extends Power {
   private static final String LAYERS = "wool_layers";
   private final Map<UUID, Woolly.S> states = new HashMap<>();

   public Woolly() {
      super("woolly");
   }

   public static int layers(Player p) {
      return Buff.level(p, "wool_layers");
   }

   private Item woolItem() {
      String color = PowerConfig.str(this.id, "color", "white");
      Item item = (Item)BuiltInRegistries.ITEM.getValue(Identifier.parse("minecraft:" + color + "_wool"));
      if (item != Items.AIR) {
         return item;
      } else {
         Item white = (Item)BuiltInRegistries.ITEM.getValue(Identifier.parse("minecraft:white_wool"));
         return white == Items.AIR ? Items.STRING : white;
      }
   }

   private void setLayers(ServerPlayer p, int n) {
      int old = layers(p);
      Buff.setLevel(p, "wool_layers", n);
      Powers.setFlag(p, 4, n > 0);
      if (n != old) {
         p.sendOverlayMessage(Component.literal("Wool layers: " + n + "/" + (int)this.num("max_layers")));
      }
   }

   @Override
   public void tick(ServerPlayer p, long now) {
      Woolly.S s = this.states.computeIfAbsent(p.getUUID(), u -> new Woolly.S());
      if (s.nextWool < 0L) {
         s.nextWool = now + (long)this.num("grow_ticks");
      }

      int n = layers(p);
      if (now >= s.nextWool) {
         s.nextWool = now + (long)this.num("grow_ticks");
         if (n < (int)this.num("max_layers")) {
            this.setLayers(p, n + 1);
            n++;
         }
      }

      boolean flag = PlayerFlags.has(p, 4);
      if (flag != n > 0) {
         Powers.setFlag(p, 4, n > 0);
      }

      if (n > 0) {
         p.setTicksFrozen(0);
         if (p.isInWater()) {
            s.wetUntil = now + (long)this.num("wet_ticks");
         }

         VisualState.set(p, "wet", now < s.wetUntil ? 1 : 0);
         if (now < s.wetUntil && now % 10L == 0L) {
            p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 40, 0, true, false, false));
         }
      }
   }

   public static void registerShearing() {
      UseItemCallback.EVENT.register((UseItemCallback)(player, level, hand) -> {
         ItemStack stack = player.getItemInHand(hand);
         if (!level.isClientSide() && player instanceof ServerPlayer sp && stack.is(Items.SHEARS)) {
            Woolly w = Powers.WOOLLY;
            if (w.has(sp) && layers(sp) > 0) {
               int n = layers(sp);
               ItemEntity drop = new ItemEntity(sp.level(), sp.getX(), sp.getY() + 0.5, sp.getZ(), new ItemStack(w.woolItem(), n));
               sp.level().addFreshEntity(drop);
               w.setLayers(sp, 0);
               Woolly.S s = w.states.computeIfAbsent(sp.getUUID(), u -> new Woolly.S());
               s.wetUntil = 0L;
               s.nextWool = sp.level().getGameTime() + (long)w.num("grow_ticks");
               sp.removeEffect(MobEffects.SLOWNESS);
               sp.level().playSound(null, sp.blockPosition(), SoundEvents.SHEEP_SHEAR, SoundSource.PLAYERS, 1.0F, 1.0F);
               stack.hurtAndBreak(1, sp, hand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
               return InteractionResult.SUCCESS;
            } else {
               return InteractionResult.PASS;
            }
         } else {
            return InteractionResult.PASS;
         }
      });
   }

   @Override
   public void onRemove(ServerPlayer p) {
      Buff.setLevel(p, "wool_layers", 0);
      Powers.setFlag(p, 4, false);
      p.removeEffect(MobEffects.SLOWNESS);
      this.states.remove(p.getUUID());
   }

   @Override
   public void forget(UUID id) {
      this.states.remove(id);
   }

   private static final class S {
      long nextWool = -1L;
      long wetUntil;
   }
}
