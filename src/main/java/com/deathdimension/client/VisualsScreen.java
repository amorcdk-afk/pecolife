package com.deathdimension.client;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class VisualsScreen extends Screen {
   private static final String[][] SWITCHES = new String[][]{
      {"voice", "Voice lines"},
      {"power", "Power visuals"},
      {"own", "Show on yourself"},
      {"corruption", "Corruption skin"},
      {"head", "Corruption: head"},
      {"body", "Corruption: body"},
      {"arms", "Corruption: arms"},
      {"legs", "Corruption: legs"},
      {"armor", "Keep corruption off armor"}
   };

   public VisualsScreen() {
      super(Component.literal("Visuals"));
   }

   private static Component label(String name, boolean on) {
      return Component.literal(name + ": ").append(Component.literal(on ? "ON" : "OFF").withStyle(on ? ChatFormatting.GREEN : ChatFormatting.RED));
   }

   protected void init() {
      int w = 200;
      int h = 20;
      int gap = 4;
      int top = this.height / 2 - (SWITCHES.length + 2) * (h + gap) / 2 + 12;
      int row = 0;

      for (String[] sw : SWITCHES) {
         String key = sw[0];
         String name = sw[1];
         this.addRenderableWidget(Button.builder(label(name, ClientConfig.get(key)), b -> {
            ClientConfig.set(key, !ClientConfig.get(key));
            b.setMessage(label(name, ClientConfig.get(key)));
            ClientConfig.save();
         }).bounds(this.width / 2 - w / 2, top + row++ * (h + gap), w, h).build());
      }

      this.addRenderableWidget(Button.builder(Component.literal("Particles: " + ClientConfig.powerParticles()), b -> {
         ClientConfig.cycleParticles();
         b.setMessage(Component.literal("Particles: " + ClientConfig.powerParticles()));
         ClientConfig.save();
      }).bounds(this.width / 2 - w / 2, top + row++ * (h + gap), w, h).build());
      this.addRenderableWidget(
         Button.builder(Component.literal("Done"), b -> this.onClose()).bounds(this.width / 2 - w / 2, top + row * (h + gap) + 4, w, h).build()
      );
   }

   public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
      super.extractRenderState(g, mouseX, mouseY, delta);
      int top = this.height / 2 - (SWITCHES.length + 2) * 24 / 2 + 12;
      g.centeredText(this.font, Component.literal("Visuals").withStyle(ChatFormatting.BOLD), this.width / 2, top - 22, -1);
      g.centeredText(this.font, Component.literal("Choose where the corrupted skin shows").withStyle(ChatFormatting.GRAY), this.width / 2, top - 11, -5592406);
   }

   public boolean isPauseScreen() {
      return false;
   }
}
