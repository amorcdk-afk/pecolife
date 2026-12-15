package com.deathdimension.client;

import com.deathdimension.Net;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public class PerkScreen extends Screen {
   private static final int ROW_H = 22;
   private static final int COL_W = 150;
   private static final ChatFormatting[] LIFE_COLOR = new ChatFormatting[]{
      ChatFormatting.DARK_RED,
      ChatFormatting.DARK_RED,
      ChatFormatting.RED,
      ChatFormatting.GOLD,
      ChatFormatting.YELLOW,
      ChatFormatting.GREEN,
      ChatFormatting.DARK_GREEN
   };
   private final Net.PerkList data;

   public PerkScreen(Net.PerkList data) {
      super(Component.literal("Powerups"));
      this.data = data;
   }

   public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
      super.extractRenderState(g, mouseX, mouseY, delta);
      int panelW = Math.min(this.width - 20, 490);
      int left = (this.width - panelW) / 2;
      int top = 20;
      int bottom = this.height - 20;
      g.fill(left, top, left + panelW, bottom, -1072689128);
      g.outline(left, top, panelW, bottom - top, -5609729);
      g.centeredText(this.font, Component.literal("Powerups").withStyle(ChatFormatting.BOLD), this.width / 2, top + 6, -1);
      int avX1 = left + 8;
      int avX2 = left + 150;
      int avTop = top + 20;
      int avBottom = bottom - 28;
      g.fill(avX1, avTop, avX2, avBottom, 1610612736);
      if (this.minecraft != null && this.minecraft.player != null) {
         InventoryScreen.extractEntityInInventoryFollowsMouse(g, avX1, avTop, avX2, avBottom, 55, 0.0625F, mouseX, mouseY, this.minecraft.player);
      }

      int lives = Math.max(0, Math.min(6, this.data.lives()));
      g.centeredText(this.font, Component.literal("Lives: " + lives + "/6").withStyle(LIFE_COLOR[lives]), (avX1 + avX2) / 2, bottom - 20, -1);
      int listX = left + 160;
      int listTop = top + 22;
      int rowsPerCol = Math.max(1, (bottom - 10 - listTop) / 22);
      List<Net.Entry> entries = this.data.entries();
      if (entries.isEmpty()) {
         g.text(this.font, Component.literal("No powerups yet. Die and choose a reward!").withStyle(ChatFormatting.GRAY), listX, listTop + 4, -5592406);
      }

      Net.Entry hovered = null;

      for (int i = 0; i < entries.size(); i++) {
         int col = i / rowsPerCol;
         int row = i % rowsPerCol;
         int x = listX + col * 150;
         int y = listTop + row * 22;
         if (x + 150 > left + panelW) {
            break;
         }

         Net.Entry e = entries.get(i);
         boolean over = mouseX >= x && mouseX < x + 150 - 4 && mouseY >= y && mouseY < y + 22 - 2;
         g.fill(x, y, x + 150 - 4, y + 22 - 2, over ? -2136316161 : 1090519039);
         Item item = (Item)BuiltInRegistries.ITEM.getValue(Identifier.parse(e.itemId()));
         g.item(new ItemStack(item), x + 2, y + 1);
         g.text(this.font, e.label(), x + 22, y + 6, -1);
         if (over) {
            hovered = e;
         }
      }

      if (hovered != null) {
         g.setComponentTooltipForNextFrame(
            this.font,
            List.of(
               Component.literal(hovered.label()).withStyle(new ChatFormatting[]{ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD}),
               Component.literal(hovered.description()).withStyle(ChatFormatting.GRAY)
            ),
            mouseX,
            mouseY
         );
      }
   }

   public boolean keyPressed(KeyEvent event) {
      if (DeathDimensionClient.OPEN_KEY.matches(event)) {
         this.onClose();
         return true;
      } else {
         return super.keyPressed(event);
      }
   }

   public boolean isPauseScreen() {
      return false;
   }
}
