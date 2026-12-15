package com.deathdimension.power;

import com.deathdimension.Gallery;
import com.deathdimension.Net;
import com.deathdimension.Session;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;

public final class SoulTether extends Power {
   private final Map<UUID, SoulTether.T> tethers = new HashMap<>();
   private final Map<UUID, Integer> usedInSession = new HashMap<>();
   static SoulTether INSTANCE;
   private static final String TAG = "dd_tether:";

   public SoulTether() {
      super("soul_tether");
      INSTANCE = this;
   }

   static void registerCommand(SoulTether power) {
      ServerPlayNetworking.registerGlobalReceiver(Net.TetherOpen.TYPE, (payload, ctx) -> open(ctx.player()));
      ServerPlayNetworking.registerGlobalReceiver(Net.TetherPick.TYPE, (payload, ctx) -> pick(ctx.player(), payload.player()));
      CommandRegistrationCallback.EVENT
         .register(
            (CommandRegistrationCallback)(dispatcher, ctx, selection) -> dispatcher.register(
               (LiteralArgumentBuilder)Commands.literal("peco")
                  .then(
                     Commands.literal("revive")
                        .then(
                           Commands.argument("player", EntityArgument.player())
                              .suggests(
                                 (c, b) -> SharedSuggestionProvider.suggest(
                                    ((CommandSourceStack)c.getSource())
                                       .getServer()
                                       .getPlayerList()
                                       .getPlayers()
                                       .stream()
                                       .filter(Gallery::isInside)
                                       .map(p -> p.getGameProfile().name())
                                       .toList(),
                                    b
                                 )
                              )
                              .executes(c -> power.revive((CommandSourceStack)c.getSource(), EntityArgument.getPlayer(c, "player")))
                        )
                  )
            )
         );
   }

   static void open(ServerPlayer me) {
      if (INSTANCE.has(me) && me.isAlive() && !me.isSpectator()) {
         List<Net.TetherTarget> list = new ArrayList<>();

         for (ServerPlayer p : me.level().getServer().getPlayerList().getPlayers()) {
            if (Gallery.isInside(p)) {
               list.add(new Net.TetherTarget(p.getUUID(), p.getGameProfile().name()));
            }
         }

         if (list.isEmpty()) {
            me.sendOverlayMessage(Component.literal("Nobody is in the Gallery."));
         } else {
            ServerPlayNetworking.send(me, new Net.TetherList(list));
         }
      }
   }

   static void pick(ServerPlayer me, UUID id) {
      ServerPlayer target = me.level().getServer().getPlayerList().getPlayer(id);
      String error = target == null ? "That player is not online." : INSTANCE.tryRevive(me, target);
      if (error != null) {
         me.sendSystemMessage(Component.literal(error).withStyle(ChatFormatting.RED));
      }
   }

   private int revive(CommandSourceStack src, ServerPlayer target) throws CommandSyntaxException {
      String error = this.tryRevive(src.getPlayerOrException(), target);
      if (error != null) {
         src.sendFailure(Component.literal(error));
         return 0;
      } else {
         return 1;
      }
   }

   private String tryRevive(ServerPlayer me, ServerPlayer target) {
      if (!this.has(me)) {
         return "You do not have Soul Tether.";
      } else if (!me.isAlive() || me.isSpectator()) {
         return "You cannot do this right now.";
      } else if (!Gallery.isInside(target)) {
         return target.getGameProfile().name() + " is not in the Gallery.";
      } else if (this.usedInSession.getOrDefault(me.getUUID(), -1) == Session.id()) {
         return "You already used Soul Tether this session.";
      } else if (!this.tethers.containsKey(me.getUUID()) && savedPartner(me) == null) {
         Gallery.release(target, 1, true);
         target.teleport(new TeleportTransition(me.level(), me.position(), Vec3.ZERO, me.getYRot(), me.getXRot(), TeleportTransition.DO_NOTHING));
         target.setHealth(Math.min(me.getHealth(), target.getMaxHealth()));
         SoulTether.T t = new SoulTether.T();
         t.other = target.getUUID();
         t.lastMine = me.getHealth();
         t.lastOther = target.getHealth();
         this.tethers.put(me.getUUID(), t);
         me.addTag("dd_tether:" + target.getUUID());
         this.usedInSession.put(me.getUUID(), Session.id());
         Component msg = Component.literal(
               "A tether binds " + me.getGameProfile().name() + " and " + target.getGameProfile().name() + ". They share one health pool."
            )
            .withStyle(new ChatFormatting[]{ChatFormatting.DARK_AQUA, ChatFormatting.ITALIC});
         me.sendSystemMessage(msg);
         target.sendSystemMessage(msg);
         return null;
      } else {
         return "You are already tethered.";
      }
   }

   public UUID partner(ServerPlayer p) {
      SoulTether.T t = this.tethers.get(p.getUUID());
      return t != null ? t.other : savedPartner(p);
   }

   private static UUID savedPartner(ServerPlayer p) {
      for (String tag : p.entityTags()) {
         if (tag.startsWith("dd_tether:")) {
            try {
               return UUID.fromString(tag.substring("dd_tether:".length()));
            } catch (IllegalArgumentException var4) {
            }
         }
      }

      return null;
   }

   private void drop(ServerPlayer p) {
      this.tethers.remove(p.getUUID());
      p.entityTags().removeIf(tag -> tag.startsWith("dd_tether:"));
   }

   @Override
   public void tick(ServerPlayer p, long now) {
      SoulTether.T t = this.tethers.get(p.getUUID());
      if (t == null) {
         UUID saved = savedPartner(p);
         if (saved == null) {
            return;
         }

         ServerPlayer back = p.level().getServer().getPlayerList().getPlayer(saved);
         if (back == null) {
            return;
         }

         t = new SoulTether.T();
         t.other = saved;
         t.lastMine = p.getHealth();
         t.lastOther = back.getHealth();
         this.tethers.put(p.getUUID(), t);
      }

      MinecraftServer server = p.level().getServer();
      ServerPlayer o = server.getPlayerList().getPlayer(t.other);
      if (o != null) {
         boolean meGone = !p.isAlive();
         boolean otherGone = !o.isAlive() || o.isSpectator();
         if (!meGone && !otherGone) {
            float da = p.getHealth() - t.lastMine;
            float db = o.getHealth() - t.lastOther;
            float delta = da != 0.0F && db != 0.0F && da > 0.0F == db > 0.0F ? (Math.abs(da) >= Math.abs(db) ? da : db) : da + db;
            if (delta != 0.0F) {
               float cap = Math.min(p.getMaxHealth(), o.getMaxHealth());
               float target = Math.max(0.0F, Math.min(cap, Math.min(t.lastMine, t.lastOther) + delta));
               if (target <= 0.0F) {
                  this.drop(p);
                  p.kill(p.level());
                  o.kill(o.level());
                  return;
               }

               p.setHealth(target);
               o.setHealth(target);
            }

            t.lastMine = p.getHealth();
            t.lastOther = o.getHealth();
         } else {
            this.drop(p);
            if (!meGone) {
               p.kill(p.level());
            }

            if (!otherGone) {
               o.kill(o.level());
            }
         }
      }
   }

   @Override
   public void onRemove(ServerPlayer p) {
      this.drop(p);
   }

   @Override
   public void forget(UUID id) {
      this.tethers.remove(id);
   }

   private static final class T {
      UUID other;
      float lastMine;
      float lastOther;
   }
}
