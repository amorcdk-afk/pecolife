package com.deathdimension.mixin.client;

import com.deathdimension.client.LoreHud;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.components.ChatComponent.DisplayMode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = {ChatComponent.class}, remap = false)
public abstract class ChatComponentMixin {
   @Inject(
      method = {"extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;IIILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;Z)V"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void pecolife$hideForLore(
      GuiGraphicsExtractor graphics, Font font, int ticks, int mouseX, int mouseY, DisplayMode mode, boolean changeCursor, CallbackInfo ci
   ) {
      if (LoreHud.active()) {
         ci.cancel();
      }
   }
}
