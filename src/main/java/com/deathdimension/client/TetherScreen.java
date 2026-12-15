package com.deathdimension.client;

import com.deathdimension.Net;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class TetherScreen extends Screen {
   private final List<Net.TetherTarget> targets;

   public TetherScreen(List<Net.TetherTarget> targets) {
      super(Component.literal("Soul Tether"));
      this.targets = targets;
   }

   protected void init() {
      int w = 160;
      int h = 20;
      int gap = 4;
      int top = this.height / 2 - this.targets.size() * (h + gap) / 2 + 8;

      for (int i = 0; i < this.targets.size(); i++) {
         Net.TetherTarget t = this.targets.get(i);
         this.addRenderableWidget(Button.builder(Component.literal(t.name()), b -> {
            ClientPlayNetworking.send(new Net.TetherPick(t.id()));
            this.onClose();
         }).bounds(this.width / 2 - w / 2, top + i * (h + gap), w, h).build());
      }
   }

   public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
      super.extractRenderState(g, mouseX, mouseY, delta);
      int top = this.height / 2 - this.targets.size() * 24 / 2 + 8;
      g.centeredText(this.font, Component.literal("Who do you pull out of the Gallery?").withStyle(ChatFormatting.BOLD), this.width / 2, top - 22, -1);
      g.centeredText(this.font, Component.literal("You will share health with them.").withStyle(ChatFormatting.GRAY), this.width / 2, top - 11, -5592406);
   }

   public boolean isPauseScreen() {
      return false;
   }
}
