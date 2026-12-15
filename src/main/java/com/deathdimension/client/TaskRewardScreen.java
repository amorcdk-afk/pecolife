package com.deathdimension.client;

import com.deathdimension.Net;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public class TaskRewardScreen extends Screen {
   private static final int ROW_H = 36;
   private static final int ROW_GAP = 6;
   private static final int ROW_W = 280;
   private final List<Net.RewardOption> options;

   public TaskRewardScreen(List<Net.RewardOption> options) {
      super(Component.literal("Choose your reward"));
      this.options = options;
   }

   private int top() {
      return this.height / 2 - this.options.size() * (ROW_H + ROW_GAP) / 2 + 8;
   }

   protected void init() {
      int top = this.top();

      for (int i = 0; i < this.options.size(); i++) {
         Net.RewardOption o = this.options.get(i);
         int y = top + i * (ROW_H + ROW_GAP);
         int idx = i;
         this.addRenderableWidget(
            Button.builder(
                  Component.literal(o.name() + "  (+" + o.hearts() + (o.hearts() == 1 ? " heart" : " hearts") + ")"),
                  b -> {
                     ClientPlayNetworking.send(new Net.TaskRewardPick(idx));
                     this.onClose();
                  }
               )
               .bounds(this.width / 2 - ROW_W / 2 + 24, y, ROW_W - 24, 20)
               .build()
         );
      }
   }

   public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
      super.extractRenderState(g, mouseX, mouseY, delta);
      int top = this.top();
      g.centeredText(
         this.font,
         Component.literal("Choose your reward").withStyle(new ChatFormatting[]{ChatFormatting.GOLD, ChatFormatting.BOLD}),
         this.width / 2,
         top - 22,
         -1
      );
      int x = this.width / 2 - ROW_W / 2;

      for (int i = 0; i < this.options.size(); i++) {
         Net.RewardOption o = this.options.get(i);
         int y = top + i * (ROW_H + ROW_GAP);
         Item item = BuiltInRegistries.ITEM.getValue(Identifier.parse(o.itemId()));
         g.item(new ItemStack(item), x, y + 1);
         g.text(this.font, Component.literal(o.description()).withStyle(ChatFormatting.GRAY), x + 24, y + 23, -5592406);
      }
   }

   public boolean isPauseScreen() {
      return false;
   }
}
