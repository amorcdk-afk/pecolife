package com.deathdimension;

import com.deathdimension.power.PowerTree;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Interaction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;

public final class Choice {
   public static final String TAG = "dd_choice";
   private static final String PERK_PREFIX = "dd_perk_";
   private static final String HEARTS_PREFIX = "dd_hearts_";
   private static final Map<UUID, List<String>> PLANNED_OPTIONS = new HashMap<>();

   public static void setPlannedOptions(UUID player, List<String> perkKeys) {
      if (perkKeys == null || perkKeys.isEmpty()) {
         PLANNED_OPTIONS.remove(player);
      } else {
         PLANNED_OPTIONS.put(player, perkKeys);
      }
   }

   public static List<String> plannedOptionsOf(UUID player) {
      return PLANNED_OPTIONS.getOrDefault(player, List.of());
   }
   private static final double[][] HANDS = new double[][]{{-12.5, 0.0, -26.5}, {13.5, 0.0, -26.5}};
   private static final double HAND_Y = 61.0;
   private static List<BlockPos> cells;
   private static final Map<UUID, Long> NEXT_PICK = new HashMap<>();
   private static final int EXTRA_DELAY = 100;

   public static BlockPos baseOf(MinecraftServer server, UUID id) {
      if (cells == null) {
         cells = new ArrayList<>();

         for (int r = 0; r < 6; r++) {
            for (int c = 0; c < 8; c++) {
               int bx = -232 + 64 * c;
               int bz = -205 + 80 * r;
               boolean overlapsOld = bx - 17 < 23 && bx + 21 > -19 && bz - 45 < 5 && bz + 3 > -47;
               if (!overlapsOld) {
                  cells.add(new BlockPos(bx, 60, bz));
               }
            }
         }
      }

      return cells.get(Watchers.roomSlot(server, id) % cells.size());
   }

   private static int count(ServerLevel realm, BlockPos b) {
      if (Wildcards.openHands()) {
         return 3;
      } else {
         for (ServerPlayer p : realm.players()) {
            if (p.entityTags().contains("dd_task_three") && baseOf(realm.getServer(), p.getUUID()).equals(b)) {
               return 3;
            }
         }

         return 2;
      }
   }

   private static double hx(BlockPos b, int i) {
      return i < 2 ? b.getX() + HANDS[i][0] : b.getX() + 0.5;
   }

   private static double hz(BlockPos b, int i) {
      return i < 2 ? b.getZ() + HANDS[i][2] : b.getZ() - 18.5;
   }

   private Choice() {
   }

   public static void effects(ServerLevel realm) {
      if (!Seasons.isEnabled("statue")) {
         return;
      }
      for (ServerPlayer p : realm.players()) {
         realm.sendParticles(ParticleTypes.PORTAL, p.getX(), p.getY() + 2.0, p.getZ(), 60, 14.0, 6.0, 14.0, 0.4);
         realm.sendParticles(ParticleTypes.REVERSE_PORTAL, p.getX(), p.getY() + 2.0, p.getZ(), 20, 14.0, 6.0, 14.0, 0.05);
         BlockPos b = baseOf(realm.getServer(), p.getUUID());

         for (int i = 0; i < count(realm, b); i++) {
            realm.sendParticles(ParticleTypes.PORTAL, hx(b, i), 63.2, hz(b, i), 12, 0.6, 0.9, 0.6, 0.6);
            realm.sendParticles(ParticleTypes.REVERSE_PORTAL, hx(b, i), 62.0, hz(b, i), 4, 0.4, 0.3, 0.4, 0.05);
         }
      }
   }

   private static boolean waiting(ServerPlayer p) {
      Long until = NEXT_PICK.get(p.getUUID());
      if (until == null) {
         return false;
      } else {
         long now = p.level().getServer().getTickCount();
         if (now >= until) {
            NEXT_PICK.remove(p.getUUID());
            return false;
         } else {
            if ((until - now) % 20L == 0L) {
               p.sendOverlayMessage(Component.literal("Next choice in " + (until - now) / 20L + "...").withStyle(ChatFormatting.LIGHT_PURPLE));
            }

            return true;
         }
      }
   }

   public static void checkStanding(ServerLevel realm) {
      if (!Seasons.isEnabled("statue")) {
         return;
      }
      for (ServerPlayer p : realm.players()) {
         if (!waiting(p)) {
            BlockPos b = baseOf(realm.getServer(), p.getUUID());

            for (int i = 0; i < count(realm, b); i++) {
               boolean heightOk = i < 2 ? p.getY() >= 61.9 && p.getY() <= 63.6 : p.getY() >= 60.9 && p.getY() < 61.9;
               if (heightOk) {
                  double hx = hx(b, i);
                  double hz = hz(b, i);
                  if (Math.abs(p.getX() - hx) <= 1.5 && Math.abs(p.getZ() - hz) <= 1.5) {
                     if (Wildcards.noGifts() || AscensionDeal.noGiftsFor(realm.getServer(), p)) {
                        DeathDimension.returnToSpawn(p);
                        return;
                     }

                     for (Interaction box : boxes(realm, b)) {
                        if (Math.abs(box.getX() - hx) < 0.5 && Math.abs(box.getZ() - hz) < 0.5) {
                           tryChoose(p, box);
                           return;
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private static List<Interaction> boxes(ServerLevel realm, BlockPos b) {
      AABB area = new AABB(b.getX() - 30, 40.0, b.getZ() - 50, b.getX() + 30, 100.0, b.getZ() + 10);
      return realm.getEntities(EntityTypeTest.forClass(Interaction.class), area, e -> e.entityTags().contains("dd_choice"));
   }

   private static List<Entity> allChoiceEntities(ServerLevel realm, BlockPos b) {
      AABB area = new AABB(b.getX() - 30, 40.0, b.getZ() - 50, b.getX() + 30, 100.0, b.getZ() + 10);
      return realm.getEntities((Entity)null, area, e -> e.entityTags().contains("dd_choice"));
   }

   public static void ensure(ServerLevel realm, BlockPos b) {
      ensure(realm, b, null);
   }

   public static void ensure(ServerLevel realm, BlockPos b, Player who) {
      if (!Seasons.isEnabled("statue")) {
         return;
      }
      for (int i = 0; i < count(realm, b); i++) {
         if (!realm.hasChunkAt(BlockPos.containing(hx(b, i), 61.0, hz(b, i)))) {
            return;
         }
      }

      List<Interaction> existing = boxes(realm, b);
      if (existing.size() != (giftsOff(realm, who) ? 0 : count(realm, b)) || hasLockedPower(existing, who)) {
         roll(realm, b, who);
      }
   }

   private static boolean giftsOff(ServerLevel realm, Player who) {
      return Wildcards.noGifts() || who != null && AscensionDeal.noGiftsFor(realm.getServer(), who);
   }

   private static boolean hasLockedPower(List<Interaction> options, Player who) {
      if (who == null) {
         return false;
      } else {
         for (Interaction e : options) {
            for (String t : e.entityTags()) {
               if (t.startsWith("dd_perk_") && !PowerTree.unlocked(who, t.substring("dd_perk_".length()))) {
                  return true;
               }
            }
         }

         return false;
      }
   }

   public static void roll(ServerLevel realm, BlockPos b) {
      roll(realm, b, null);
   }

   public static void roll(ServerLevel realm, BlockPos b, Player who) {
      if (!Seasons.isEnabled("statue")) {
         return;
      }
      for (Entity e : allChoiceEntities(realm, b)) {
         e.discard();
      }

      if (!giftsOff(realm, who)) {
         List<Perk> pool = new ArrayList<>(Perk.offerable());
         pool.removeIf(pk -> pk instanceof com.deathdimension.power.Power pw && !Seasons.isPowerAllowed(pw.key()));
         if (who != null) {
            pool.removeIf(pk -> !PowerTree.unlocked(who, pk.key()));
            pool.removeIf(pk -> pk instanceof com.deathdimension.power.Power pw && pw.maxLevel() <= 1 && pw.has(who));
         }

         List<Perk> picked = new ArrayList<>();
         Random rng = new Random();
         List<String> planned = who != null ? PLANNED_OPTIONS.remove(who.getUUID()) : null;
         if (planned != null) {
            for (String key : planned) {
               Perk p = Perk.byKey(key);
               if (p != null && pool.contains(p) && picked.size() < count(realm, b)) {
                  picked.add(p);
                  pool.remove(p);
               }
            }
         }

         while (picked.size() < count(realm, b) && !pool.isEmpty()) {
            int total = pool.stream().mapToInt(Seasons::weightOf).sum();
            int r = rng.nextInt(total);

            for (Perk cand : pool) {
               r -= Seasons.weightOf(cand);
               if (r < 0) {
                  picked.add(cand);
                  pool.remove(cand);
                  break;
               }
            }
         }

         List<Integer> hearts = new ArrayList<>(List.of(1, 2, 3, 4));
         Collections.shuffle(hearts);
         CommandSourceStack src = realm.getServer()
            .createCommandSourceStack()
            .withLevel(realm)
            .withPermission(PermissionSet.ALL_PERMISSIONS)
            .withSuppressedOutput();

         for (int i = 0; i < count(realm, b); i++) {
            spawn(src, realm, hx(b, i), hz(b, i), picked.get(i), hearts.get(i), i);
         }
      }
   }

   private static void run(CommandSourceStack src, ServerLevel realm, String cmd) {
      realm.getServer().getCommands().performPrefixedCommand(src, cmd);
   }

   private static void spawn(CommandSourceStack src, ServerLevel realm, double x, double z, Perk perk, int hearts, int idx) {
      String icon = BuiltInRegistries.ITEM.getKey(perk.icon()).toString();
      String heartsText = "+" + hearts + (hearts == 1 ? " heart" : " hearts");
      run(
         src,
         realm,
         String.format(
            "summon minecraft:item_display %s %s %s {Tags:[\"%s\"],billboard:\"center\",item_display:\"ground\",item:{id:\"%s\",count:1},transformation:{left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f],translation:[0f,0f,0f],scale:[2.2f,2.2f,2.2f]}}",
            x,
            63.4,
            z,
            "dd_choice",
            icon
         )
      );
      run(
         src,
         realm,
         String.format(
               "summon minecraft:text_display %s %s %s {Tags:[\"%s\"],billboard:\"center\",background:0,text:[{text:\"%s\",color:\"gold\",bold:true},{text:\"\n%s\",color:\"green\"},{text:\"\n%s\",color:\"red\"},{text:\"\nStand on the palm to choose\",color:\"yellow\"}]}",
               x,
               64.7,
               z,
               "dd_choice",
               perk.name(),
               perk.description(),
               heartsText
            )
            .replace("Stand on the palm", idx < 2 ? "Stand on the palm" : "Stand under this")
      );
      run(
         src,
         realm,
         String.format(
            "summon minecraft:interaction %s %s %s {Tags:[\"%s\",\"%s%s\",\"%s%d\"],width:1.8f,height:2.4f,response:1b}",
            x,
            62.0,
            z,
            "dd_choice",
            "dd_perk_",
            perk.key(),
            "dd_hearts_",
            hearts
         )
      );
   }

   public static boolean tryChoose(ServerPlayer p, Entity target) {
      if (!Seasons.isEnabled("statue") || Finale.statueClosed()) {
         return false;
      }
      if (p.level().dimension() != DeathDimension.REALM) {
         return false;
      } else if (!(target instanceof Interaction) || !target.entityTags().contains("dd_choice")) {
         return false;
      } else if (waiting(p)) {
         return true;
      } else {
         Perk perk = null;
         int hearts = 1;

         for (String t : target.entityTags()) {
            if (t.startsWith("dd_perk_")) {
               perk = Perk.byKey(t.substring("dd_perk_".length()));
            } else if (t.startsWith("dd_hearts_")) {
               hearts = Integer.parseInt(t.substring("dd_hearts_".length()));
            }
         }

         if (perk != null && !PowerTree.unlocked(p, perk.key())) {
            p.sendSystemMessage(
               Component.literal("You need the power before " + perk.name() + " first. The options were changed.").withStyle(ChatFormatting.RED)
            );
            roll(p.level(), baseOf(p.level().getServer(), p.getUUID()), p);
            return true;
         } else {
            if (perk != null) {
               perk.apply(p);
            }

            Upgrade.byKey("health").applyTimes(p, hearts);
            p.sendSystemMessage(
               Component.literal(
                     "Reward gained: "
                        + (perk == null ? "" : perk.name() + " (" + perk.description() + ") and ")
                        + "+"
                        + hearts
                        + (hearts == 1 ? " heart" : " hearts")
                  )
                  .withStyle(ChatFormatting.GOLD)
            );
            boolean hadExtra = p.entityTags().contains("dd_wc_extra");
            if (hadExtra && p.entityTags().remove("dd_task_pending")) {
               p.addTag("dd_task_three");
            } else if (!hadExtra) {
               p.entityTags().remove("dd_task_three");
            }

            if (!p.entityTags().remove("dd_deal_extra_done") && !hadExtra && AscensionDeal.choosesPowers(p.level().getServer(), p)) {
               p.addTag("dd_wc_extra");
               p.addTag("dd_deal_extra_done");
            }

            roll(p.level(), baseOf(p.level().getServer(), p.getUUID()), p);
            if (p.entityTags().remove("dd_wc_extra")) {
               NEXT_PICK.put(p.getUUID(), p.level().getServer().getTickCount() + 100L);
               p.sendSystemMessage(
                  Component.literal("Extra choice! Look at the new options. You can pick again in 5 seconds.")
                     .withStyle(new ChatFormatting[]{ChatFormatting.LIGHT_PURPLE, ChatFormatting.ITALIC})
               );
               return true;
            } else {
               DeathDimension.returnToSpawn(p);
               return true;
            }
         }
      }
   }
}
