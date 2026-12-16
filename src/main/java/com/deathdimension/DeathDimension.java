package com.deathdimension;

import com.deathdimension.power.Powers;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.AfterDeath;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.AllowDamage;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents.AfterRespawn;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents.CopyFrom;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.EndTick;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.level.levelgen.structure.templatesystem.BlockIgnoreProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class DeathDimension implements ModInitializer {
   public static final String MOD_ID = "pecolife";
   public static final Logger LOGGER = LoggerFactory.getLogger("pecolife");
   public static final ResourceKey<Level> REALM = ResourceKey.create(Registries.DIMENSION, id("inbetween"));

   public static Identifier id(String path) {
      return Identifier.fromNamespaceAndPath("pecolife", path);
   }

   public void onInitialize() {
      Tapo.init();
      Sounds.register();
      Net.register();
      Seasons.register();
      Skins.register();
      Powers.register();
      Gallery.register();
      Winner.register();
      Finale.register();
      NoHelmets.register();
      Border.register();
      SeasonStart.register();
      Meteor.register();
      EndFight.register();
      AscensionDeal.register();
      CartoonLogic.register();
      TaskSystem.register();
      Session.register();
      Boogey.register();
      FailRealm.register();
      Watchers.register();
      Portals.register();
      Spread.register();
      Snail.register();
      Snails.register();
      SnailSkins.register();
      Wildcards.register();
      Admin.register();
      ServerPlayerEvents.COPY_FROM.register((CopyFrom)(oldPlayer, newPlayer, alive) -> {
         if (!alive) {
            Buff.copy(oldPlayer, newPlayer);
            Lives.copy(oldPlayer, newPlayer);

            for (Upgrade u : Upgrade.ALL) {
               double bonus = u.current(oldPlayer);
               if (bonus != 0.0) {
                  u.set(newPlayer, bonus);
               }
            }
         }
      });
      ServerLivingEntityEvents.AFTER_DEATH.register((AfterDeath)(entity, source) -> {
         if (entity instanceof ServerPlayer sp) {
            int before = Lives.get(sp);
            ServerPlayer killerP = source.getEntity() instanceof ServerPlayer k && k != sp ? k : null;
            if (killerP != null) {
               Lives.rewardKill(killerP, before);
               Boogey.onKill(killerP);
            }

            Wildcards.onDeath(sp, killerP);
            Lives.onDeath(sp);
         }
      });
      ServerPlayerEvents.AFTER_RESPAWN.register((AfterRespawn)(oldPlayer, newPlayer, alive) -> {
         if (!alive) {
            Watchers.onRespawn(newPlayer);
            if (Lives.get(newPlayer) <= 0) {
               Lives.eliminate(newPlayer);
            } else {
               MinecraftServer server = newPlayer.level().getServer();
               ServerLevel realm = server.getLevel(REALM);
               if (realm != null) {
                  sendToRealm(newPlayer, realm);
               }
            }
         }
      });
      ServerLivingEntityEvents.ALLOW_DAMAGE
         .register(
            (AllowDamage)(entity, source, amount) -> !(
                  entity instanceof ServerPlayer p && (p.level().dimension() == REALM || p.level().dimension() == FailRealm.KEY)
               )
               && Wildcards.allowDamage(entity, source, amount)
         );
      ServerTickEvents.END_SERVER_TICK.register((EndTick)server -> {
         for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            Abilities.tick(p, server.getTickCount());
         }
      });
      ServerTickEvents.END_SERVER_TICK.register((EndTick)server -> {
         if (server.getTickCount() % 20 == 0) {
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
               Buff.refresh(p);
               Abilities.refresh(p);
               Lives.enforce(p);
               Lives.updateColor(p);
            }
         }
      });
      ServerTickEvents.END_SERVER_TICK.register((EndTick)server -> {
         ServerLevel realm = server.getLevel(REALM);
         if (realm != null && !realm.players().isEmpty()) {
            int t = server.getTickCount();
            Choice.effects(realm);
            Choice.checkStanding(realm);
            if (t % 20 == 0) {
               for (ServerPlayer rp : realm.players()) {
                  Choice.ensure(realm, Choice.baseOf(server, rp.getUUID()), rp);
               }

               for (Mob m : realm.getEntities(EntityTypeTest.forClass(Mob.class), new AABB(-300.0, 0.0, -300.0, 300.0, 256.0, 300.0), mx -> true)) {
                  m.discard();
               }
            }
         }
      });
      UseEntityCallback.EVENT
         .register(
            (UseEntityCallback)(player, level, hand, entity, hit) -> (InteractionResult)(player instanceof ServerPlayer sp && Choice.tryChoose(sp, entity)
               ? InteractionResult.SUCCESS
               : InteractionResult.PASS)
         );
      AttackEntityCallback.EVENT
         .register(
            (AttackEntityCallback)(player, level, hand, entity, hit) -> (InteractionResult)(player instanceof ServerPlayer sp && Choice.tryChoose(sp, entity)
               ? InteractionResult.SUCCESS
               : InteractionResult.PASS)
         );
   }

   private static void ensureStructure(ServerLevel realm, BlockPos base) {
      BlockPos origin = base.offset(-17, 0, -45);
      if (realm.getBlockState(base).isAir()) {
         realm.getServer()
            .getStructureManager()
            .get(id("inbetween"))
            .ifPresentOrElse(
               t -> t.placeInWorld(realm, origin, origin, new StructurePlaceSettings().addProcessor(BlockIgnoreProcessor.STRUCTURE_BLOCK), realm.getRandom(), 2),
               () -> {
                  LOGGER.error("inbetween.nbt missing, using fallback platform");

                  for (int x = -6; x <= 6; x++) {
                     for (int z = -6; z <= 6; z++) {
                        realm.setBlock(new BlockPos(x, 60, z), Blocks.OBSIDIAN.defaultBlockState(), 2);
                     }
                  }
               }
            );
      }
   }

   public static void visitRealm(ServerPlayer player) {
      ServerLevel realm = player.level().getServer().getLevel(REALM);
      if (realm != null) {
         sendToRealm(player, realm);
      }
   }

   private static void sendToRealm(ServerPlayer player, ServerLevel realm) {
      if (!Seasons.isEnabled("statue") || Finale.statueClosed()) {
         return;
      }
      BlockPos base = Choice.baseOf(realm.getServer(), player.getUUID());
      ensureStructure(realm, base);
      player.clearFire();
      player.removeAllEffects();
      player.resetFallDistance();
      player.setHealth(player.getMaxHealth());
      player.getFoodData().setFoodLevel(20);
      player.teleport(
         new TeleportTransition(realm, new Vec3(base.getX() + 0.5, 61.0, base.getZ() + 0.5), Vec3.ZERO, 180.0F, 0.0F, TeleportTransition.DO_NOTHING)
      );
      portalFx(player, true);
      player.sendSystemMessage(Component.literal("Walk to the statue and stand on one of its two palms to choose a reward."));
      Watchers.statue(player);
   }

   private static void portalFx(ServerPlayer p, boolean nausea) {
      ServerLevel l = p.level();
      l.sendParticles(ParticleTypes.PORTAL, p.getX(), p.getY() + 1.0, p.getZ(), 80, 0.5, 1.0, 0.5, 0.8);
      l.playSound(null, p.blockPosition(), SoundEvents.PORTAL_TRAVEL, SoundSource.PLAYERS, 0.6F, 1.0F);
      if (nausea) {
         p.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 80, 0, false, false));
      }
   }

   public static void returnToSpawn(ServerPlayer player) {
      player.setHealth(player.getMaxHealth());
      player.getFoodData().setFoodLevel(20);
      portalFx(player, false);
      player.teleport(player.findRespawnPositionAndUseSpawnBlock(false, TeleportTransition.DO_NOTHING));
      portalFx(player, false);
   }
}
