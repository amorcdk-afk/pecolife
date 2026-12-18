package com.deathdimension.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class SkinScreen extends Screen {
   private final List<String> files = new ArrayList<>();

   public SkinScreen() {
      super(Component.literal("Life skins"));
   }

   protected void init() {
      this.files.clear();
      this.files.add(null);
      this.files.addAll(SkinManager.available());
      int y = 40;

      for (int l = 6; l >= 1; l--) {
         int lives = l;
         this.addRenderableWidget(Button.builder(this.label(lives), b -> {
            int i = this.files.indexOf(SkinManager.choice(lives));
            SkinManager.setChoice(lives, this.files.get((i + 1) % this.files.size()));
            b.setMessage(this.label(lives));
         }).bounds(this.width / 2 - 100, y, 200, 20).build());
         y += 24;
      }

      this.addRenderableWidget(Button.builder(Component.literal("Done"), b -> this.onClose()).bounds(this.width / 2 - 50, y + 8, 100, 20).build());
   }

   private Component label(int lives) {
      String c = SkinManager.choice(lives);
      return Component.literal(lives + (lives == 1 ? " life: " : " lives: ") + (c == null ? "normal skin" : c));
   }

   public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
      super.extractRenderState(g, mouseX, mouseY, delta);
      g.centeredText(this.font, Component.literal("Life skins"), this.width / 2, 14, -1);
      g.centeredText(this.font, Component.literal("Put 64x64 PNG files in config/pecolife/skins, then click to cycle."), this.width / 2, 26, -5592406);
   }
}
