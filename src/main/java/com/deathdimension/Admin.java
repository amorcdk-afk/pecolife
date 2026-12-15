package com.deathdimension;

import com.deathdimension.power.Power;
import com.deathdimension.power.Powers;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;

/**
 * Server-side brains for the in-game admin GUI (docs/tasks/admin-gui.md). Everything
 * here is a thin orchestrator: every action calls the same public method the matching
 * /peco command already calls (or, for give/clear power and give task, the exact same
 * underlying operation those pre-existing commands use), so the GUI and the commands
 * never diverge. Planned-choice state (next wildcard, next task, planned statue options)
 * is held in memory on the owning classes (Wildcards/TaskSystem/Choice) and does not
 * currently survive a server restart — flagged here since the task doc asks for that.
 */
public final class Admin {
   private static final Map<String, String[]> FEATURE_INFO = new LinkedHashMap<>();

   static {
      FEATURE_INFO.put("statue", new String[]{"Statue", "The perk statue where players pick an upgrade on death."});
      FEATURE_INFO.put("watcher_corruption", new String[]{"Watcher Corruption", "Corruption buildup and visuals from stacked perks."});
      FEATURE_INFO.put("power_visuals", new String[]{"Power Visuals", "Visual effects tied to active powers."});
      FEATURE_INFO.put("boogeyman_rules", new String[]{"Boogeyman Rules", "The Boogeyman's rule set."});
      FEATURE_INFO.put("judgement", new String[]{"Judgement", "The Judgement dimension and release timer. Needs Boogeyman Rules."});
      FEATURE_INFO.put("watcher_messages", new String[]{"Watcher Messages", "Narrative whisper/title/sound lines from the Watchers."});
      FEATURE_INFO.put("gallery", new String[]{"Gallery", "The post-death Gallery dimension."});
      FEATURE_INFO.put("statue_tasks", new String[]{"Statue Tasks", "Assigns a statue task to each player every session."});
      FEATURE_INFO.put("wildcards", new String[]{"Wildcards", "Random wildcard events each session."});
      FEATURE_INFO.put("end_fight", new String[]{"End Fight", "The Ascension chamber and End fight."});
      FEATURE_INFO.put("ascension_deal", new String[]{"Ascension Deal", "Peco's end-fight deal offer. Needs End Fight and Wildcards."});
      FEATURE_INFO.put("snail_skin_uploads", new String[]{"Player Skin Uploads", "Lets players upload their own avatar skin."});
      FEATURE_INFO.put("season_intro", new String[]{"Season Intro", "The season's introduction sequence."});
   }

   private Admin() {
   }

   public static void register() {
      ServerPlayNetworking.registerGlobalReceiver(Net.AdminOpen.TYPE, (payload, ctx) -> onOpen(ctx.player()));
      ServerPlayNetworking.registerGlobalReceiver(Net.AdminApply.TYPE, (payload, ctx) -> onApply(ctx.player(), payload));
      ServerPlayNetworking.registerGlobalReceiver(Net.AdminSavePreset.TYPE, (payload, ctx) -> onSavePreset(ctx.player(), payload));
      ServerPlayNetworking.registerGlobalReceiver(Net.AdminLoadPreset.TYPE, (payload, ctx) -> onLoadPreset(ctx.player(), payload));
      ServerPlayNetworking.registerGlobalReceiver(Net.AdminDeletePreset.TYPE, (payload, ctx) -> onDeletePreset(ctx.player(), payload));
      ServerPlayNetworking.registerGlobalReceiver(Net.AdminDuplicatePreset.TYPE, (payload, ctx) -> onDuplicatePreset(ctx.player(), payload));
      ServerPlayNetworking.registerGlobalReceiver(Net.AdminWildcardNext.TYPE, (payload, ctx) -> onWildcardNext(ctx.player(), payload));
      ServerPlayNetworking.registerGlobalReceiver(Net.AdminWildcardNow.TYPE, (payload, ctx) -> onWildcardNow(ctx.player(), payload));
      ServerPlayNetworking.registerGlobalReceiver(Net.AdminPlayerQuery.TYPE, (payload, ctx) -> onPlayerQuery(ctx.player(), payload));
      ServerPlayNetworking.registerGlobalReceiver(Net.AdminPowerAction.TYPE, (payload, ctx) -> onPowerAction(ctx.player(), payload));
      ServerPlayNetworking.registerGlobalReceiver(Net.AdminPowerPlan.TYPE, (payload, ctx) -> onPowerPlan(ctx.player(), payload));
      ServerPlayNetworking.registerGlobalReceiver(Net.AdminTaskAction.TYPE, (payload, ctx) -> onTaskAction(ctx.player(), payload));
      ServerPlayNetworking.registerGlobalReceiver(Net.AdminTaskPlan.TYPE, (payload, ctx) -> onTaskPlan(ctx.player(), payload));
      CommandRegistrationCallback.EVENT.register((dispatcher, ctx, selection) -> registerCommands(dispatcher));
   }

   // ------------------------------------------------------------- permission

   private static boolean isOp(ServerPlayer p) {
      return Commands.hasPermission(Commands.LEVEL_GAMEMASTERS).test(p.createCommandSourceStack());
   }

   private static void deny(ServerPlayer p) {
      p.sendSystemMessage(Component.literal("You don't have permission.").withStyle(ChatFormatting.RED));
   }

   private static void logChange(ServerPlayer op, String what) {
      String msg = "[PecoLife] " + op.getGameProfile().name() + " " + what;
      DeathDimension.LOGGER.info(msg);
      Component chat = Component.literal(msg).withStyle(ChatFormatting.LIGHT_PURPLE);

      for (ServerPlayer o : op.level().getServer().getPlayerList().getPlayers()) {
         if (isOp(o)) {
            o.sendSystemMessage(chat);
         }
      }
   }

   private static String itemId(Item item) {
      return BuiltInRegistries.ITEM.getKey(item).toString();
   }

   // ------------------------------------------------------------- snapshot

   private static Net.AdminSnapshot buildSnapshot(MinecraftServer server) {
      List<Net.FeatureEntry> features = new ArrayList<>();

      for (String id : Seasons.FEATURE_IDS) {
         String[] info = FEATURE_INFO.getOrDefault(id, new String[]{id, ""});
         features.add(new Net.FeatureEntry(id, info[0], info[1], Seasons.isEnabled(id), new ArrayList<>(Seasons.dependenciesOf(id))));
      }

      List<Net.PowerEntry> powers = new ArrayList<>();

      for (Power pw : Powers.ALL) {
         powers.add(new Net.PowerEntry(pw.key(), pw.name(), pw.description(), itemId(pw.icon()), Seasons.isPowerAllowed(pw.key()), Seasons.weightOf(pw)));
      }

      List<Net.WildcardEntry> wildcards = new ArrayList<>();

      for (Wildcards.Card c : Wildcards.allCards()) {
         wildcards.add(
            new Net.WildcardEntry(
               c.id, c.pool.name().toLowerCase(), Wildcards.displayName(c), Wildcards.flavourText(c), Seasons.isWildcardAllowed(c.pool, c.id)
            )
         );
      }

      List<Net.TaskEntry> tasks = new ArrayList<>();

      for (TaskSystem.Info t : TaskSystem.allTasks()) {
         tasks.add(new Net.TaskEntry(t.id(), t.difficulty(), t.text(), t.friendsOnly(), Seasons.isTaskAllowed(t.id(), t.difficulty(), t.friendsOnly()), t.itemIds()));
      }

      List<Net.PresetEntry> presets = new ArrayList<>();

      for (Seasons.Preset p : Seasons.allPresets().values()) {
         if (p.id().equals("__draft__")) {
            continue;
         }

         presets.add(new Net.PresetEntry(p.id(), p.name(), Seasons.isBuiltin(p.id()), p.id().equals(Seasons.activeId())));
      }

      String deal = AscensionDeal.pending(server);
      boolean dealPending = deal != null && !deal.equals("none");
      List<String> online = new ArrayList<>();

      for (ServerPlayer p : server.getPlayerList().getPlayers()) {
         online.add(p.getGameProfile().name());
      }

      return new Net.AdminSnapshot(
         features,
         powers,
         wildcards,
         tasks,
         presets,
         Seasons.active() != null ? Seasons.active().lives() : 6,
         Session.running(),
         Wildcards.activeId(),
         dealPending,
         dealPending ? deal : "",
         Wildcards.plannedNext(),
         online
      );
   }

   // ------------------------------------------------------------- draft <-> preset

   private static Seasons.Preset toPreset(
      String id,
      String name,
      int lives,
      List<String> featureList,
      List<String> powerList,
      List<String> weightIds,
      List<Integer> weightVals,
      List<String> wildcardPairs,
      List<String> taskList
   ) {
      Set<String> features = new LinkedHashSet<>(featureList);
      Set<String> powers = new LinkedHashSet<>(powerList);
      Map<String, Integer> weights = new LinkedHashMap<>();

      for (int i = 0; i < weightIds.size() && i < weightVals.size(); i++) {
         weights.put(weightIds.get(i), weightVals.get(i));
      }

      Map<Wildcards.Pool, Set<String>> wildcards = new LinkedHashMap<>();

      for (String pair : wildcardPairs) {
         int idx = pair.indexOf(':');
         if (idx < 0) {
            continue;
         }

         Wildcards.Pool pool;

         try {
            pool = Wildcards.Pool.valueOf(pair.substring(0, idx).toUpperCase());
         } catch (IllegalArgumentException e) {
            continue;
         }

         wildcards.computeIfAbsent(pool, k -> new LinkedHashSet<>()).add(pair.substring(idx + 1));
      }

      return new Seasons.Preset(id, name, 0, lives, features, powers, weights, wildcards, new ArrayList<>(taskList));
   }

   // ------------------------------------------------------------- packet receivers

   private static void onOpen(ServerPlayer p) {
      if (!isOp(p)) {
         deny(p);
         return;
      }

      ServerPlayNetworking.send(p, buildSnapshot(p.level().getServer()));
   }

   private static void onApply(ServerPlayer p, Net.AdminApply payload) {
      if (!isOp(p)) {
         deny(p);
         return;
      }

      Seasons.Preset draft = toPreset(
         "__draft__",
         "(unsaved draft)",
         payload.startingLives(),
         payload.features(),
         payload.powers(),
         payload.powerWeightIds(),
         payload.powerWeightVals(),
         payload.wildcardPairs(),
         payload.tasks()
      );
      String err = Seasons.applyDraft(p.createCommandSourceStack(), draft);
      if (err != null) {
         ServerPlayNetworking.send(p, new Net.AdminResult(false, List.of(err)));
      } else {
         logChange(p, "applied new season settings from the admin GUI");
         ServerPlayNetworking.send(p, new Net.AdminResult(true, List.of()));
         ServerPlayNetworking.send(p, buildSnapshot(p.level().getServer()));
      }
   }

   private static void onSavePreset(ServerPlayer p, Net.AdminSavePreset payload) {
      if (!isOp(p)) {
         deny(p);
         return;
      }

      Seasons.Preset draft = toPreset(
         payload.id(),
         payload.name(),
         payload.startingLives(),
         payload.features(),
         payload.powers(),
         payload.powerWeightIds(),
         payload.powerWeightVals(),
         payload.wildcardPairs(),
         payload.tasks()
      );
      String err = Seasons.savePreset(payload.id(), payload.name(), draft);
      if (err != null) {
         ServerPlayNetworking.send(p, new Net.AdminResult(false, List.of(err)));
      } else {
         logChange(p, "saved season preset '" + payload.id() + "'");
         ServerPlayNetworking.send(p, new Net.AdminResult(true, List.of()));
         ServerPlayNetworking.send(p, buildSnapshot(p.level().getServer()));
      }
   }

   private static void onLoadPreset(ServerPlayer p, Net.AdminLoadPreset payload) {
      if (!isOp(p)) {
         deny(p);
         return;
      }

      Seasons.Preset preset = Seasons.allPresets().get(payload.id());
      if (preset == null) {
         ServerPlayNetworking.send(p, new Net.AdminResult(false, List.of("No preset named '" + payload.id() + "'.")));
         return;
      }

      List<String> wildcardPairs = new ArrayList<>();

      for (Map.Entry<Wildcards.Pool, Set<String>> e : preset.wildcards().entrySet()) {
         for (String id : e.getValue()) {
            wildcardPairs.add(e.getKey().name().toLowerCase() + ":" + id);
         }
      }

      List<String> weightIds = new ArrayList<>();
      List<Integer> weightVals = new ArrayList<>();

      for (Map.Entry<String, Integer> e : preset.powerWeights().entrySet()) {
         weightIds.add(e.getKey());
         weightVals.add(e.getValue());
      }

      ServerPlayNetworking.send(
         p,
         new Net.AdminPresetBody(
            preset.id(),
            preset.lives(),
            new ArrayList<>(preset.features()),
            new ArrayList<>(preset.powers()),
            weightIds,
            weightVals,
            wildcardPairs,
            expandTasks(preset)
         )
      );
   }

   /**
    * A preset's "tasks" list can contain individual task ids, or group tokens
    * ("easy"/"hard"/"red"/"friends") that enable every matching task at once
    * (see Seasons.isTaskAllowed). The GUI only ever edits individual task ids, so
    * group tokens are expanded here into the exact set of ids they currently enable.
    */
   private static List<String> expandTasks(Seasons.Preset preset) {
      Set<String> raw = new LinkedHashSet<>(preset.tasks());
      List<String> expanded = new ArrayList<>();

      for (TaskSystem.Info t : TaskSystem.allTasks()) {
         if (raw.contains(t.id()) || raw.contains(t.difficulty()) || t.friendsOnly() && raw.contains("friends")) {
            expanded.add(t.id());
         }
      }

      return expanded;
   }

   private static void onDeletePreset(ServerPlayer p, Net.AdminDeletePreset payload) {
      if (!isOp(p)) {
         deny(p);
         return;
      }

      String err = Seasons.deletePreset(payload.id());
      if (err != null) {
         ServerPlayNetworking.send(p, new Net.AdminResult(false, List.of(err)));
      } else {
         logChange(p, "deleted season preset '" + payload.id() + "'");
         ServerPlayNetworking.send(p, new Net.AdminResult(true, List.of()));
         ServerPlayNetworking.send(p, buildSnapshot(p.level().getServer()));
      }
   }

   private static void onDuplicatePreset(ServerPlayer p, Net.AdminDuplicatePreset payload) {
      if (!isOp(p)) {
         deny(p);
         return;
      }

      String err = Seasons.duplicatePreset(payload.fromId(), payload.newId(), payload.newName());
      if (err != null) {
         ServerPlayNetworking.send(p, new Net.AdminResult(false, List.of(err)));
      } else {
         logChange(p, "duplicated season preset '" + payload.fromId() + "' as '" + payload.newId() + "'");
         ServerPlayNetworking.send(p, new Net.AdminResult(true, List.of()));
         ServerPlayNetworking.send(p, buildSnapshot(p.level().getServer()));
      }
   }

   private static void onWildcardNext(ServerPlayer p, Net.AdminWildcardNext payload) {
      if (!isOp(p)) {
         deny(p);
         return;
      }

      Wildcards.setPlannedNext(payload.ids());
      logChange(
         p,
         payload.ids().isEmpty()
            ? "cleared the planned next wildcard (back to random)"
            : "planned wildcard(s) for next session: " + String.join(", ", payload.ids())
      );
      ServerPlayNetworking.send(p, buildSnapshot(p.level().getServer()));
   }

   private static void onWildcardNow(ServerPlayer p, Net.AdminWildcardNow payload) {
      if (!isOp(p)) {
         deny(p);
         return;
      }

      MinecraftServer server = p.level().getServer();
      if (payload.start()) {
         boolean ok = Wildcards.startNow(server, payload.id());
         if (!ok) {
            ServerPlayNetworking.send(p, new Net.AdminResult(false, List.of("Unknown or disabled wildcard '" + payload.id() + "'.")));
            return;
         }

         logChange(p, "started wildcard '" + payload.id() + "' now");
      } else {
         Wildcards.endNow(server);
         logChange(p, "ended the active wildcard");
      }

      ServerPlayNetworking.send(p, new Net.AdminResult(true, List.of()));
      ServerPlayNetworking.send(p, buildSnapshot(server));
   }

   // ------------------------------------------------------------- per-player control

   private static Net.AdminPlayerState playerState(ServerPlayer target) {
      List<String> ids = new ArrayList<>();
      List<Integer> levels = new ArrayList<>();

      for (Power pw : Powers.ALL) {
         int lvl = pw.level(target);
         if (lvl > 0) {
            ids.add(pw.key());
            levels.add(lvl);
         }
      }

      return new Net.AdminPlayerState(
         target.getGameProfile().name(),
         ids,
         levels,
         TaskSystem.currentTaskId(target),
         TaskSystem.plannedTaskOf(target.getUUID()),
         Choice.plannedOptionsOf(target.getUUID())
      );
   }

   private static void onPlayerQuery(ServerPlayer p, Net.AdminPlayerQuery payload) {
      if (!isOp(p)) {
         deny(p);
         return;
      }

      ServerPlayer target = p.level().getServer().getPlayerList().getPlayerByName(payload.player());
      if (target == null) {
         ServerPlayNetworking.send(p, new Net.AdminPlayerState(payload.player(), List.of(), List.of(), "", "", List.of()));
         return;
      }

      ServerPlayNetworking.send(p, playerState(target));
   }

   private static void onPowerAction(ServerPlayer p, Net.AdminPowerAction payload) {
      if (!isOp(p)) {
         deny(p);
         return;
      }

      ServerPlayer target = p.level().getServer().getPlayerList().getPlayerByName(payload.player());
      if (target == null) {
         ServerPlayNetworking.send(p, new Net.AdminResult(false, List.of("Player not online.")));
         return;
      }

      switch (payload.action()) {
         case "give":
            Power giveP = Powers.byKey(payload.powerId());
            if (giveP == null || !Seasons.isPowerAllowed(giveP.key())) {
               ServerPlayNetworking.send(p, new Net.AdminResult(false, List.of("Unknown or disabled power.")));
               return;
            }

            giveP.apply(target);
            logChange(p, "gave " + giveP.name() + " to " + target.getGameProfile().name());
            break;
         case "remove":
            Power removeP = Powers.byKey(payload.powerId());
            if (removeP == null) {
               ServerPlayNetworking.send(p, new Net.AdminResult(false, List.of("Unknown power.")));
               return;
            }

            int cur = removeP.level(target);
            if (cur <= 1) {
               removeP.remove(target);
            } else {
               Buff.setLevel(target, removeP.key(), cur - 1);
            }

            logChange(p, "removed one stack of " + removeP.name() + " from " + target.getGameProfile().name());
            break;
         case "clear":
            Powers.clearAll(target);
            logChange(p, "cleared all powers from " + target.getGameProfile().name());
            break;
         default:
            ServerPlayNetworking.send(p, new Net.AdminResult(false, List.of("Unknown action.")));
            return;
      }

      ServerPlayNetworking.send(p, new Net.AdminResult(true, List.of()));
      ServerPlayNetworking.send(p, playerState(target));
   }

   private static void onPowerPlan(ServerPlayer p, Net.AdminPowerPlan payload) {
      if (!isOp(p)) {
         deny(p);
         return;
      }

      ServerPlayer target = p.level().getServer().getPlayerList().getPlayerByName(payload.player());
      if (target == null) {
         ServerPlayNetworking.send(p, new Net.AdminResult(false, List.of("Player not online.")));
         return;
      }

      Choice.setPlannedOptions(target.getUUID(), payload.ids());
      logChange(p, "planned statue options for " + target.getGameProfile().name() + ": " + String.join(", ", payload.ids()));
      ServerPlayNetworking.send(p, new Net.AdminResult(true, List.of()));
      ServerPlayNetworking.send(p, playerState(target));
   }

   private static void onTaskAction(ServerPlayer p, Net.AdminTaskAction payload) {
      if (!isOp(p)) {
         deny(p);
         return;
      }

      ServerPlayer target = p.level().getServer().getPlayerList().getPlayerByName(payload.player());
      if (target == null) {
         ServerPlayNetworking.send(p, new Net.AdminResult(false, List.of("Player not online.")));
         return;
      }

      MinecraftServer server = p.level().getServer();
      boolean ok;
      switch (payload.action()) {
         case "assign":
            ok = TaskSystem.assign(server, target, payload.taskId());
            break;
         case "pass":
            ok = TaskSystem.passNow(server, target);
            break;
         case "fail":
            ok = TaskSystem.failNow(server, target);
            break;
         default:
            ok = false;
      }

      if (!ok) {
         ServerPlayNetworking.send(p, new Net.AdminResult(false, List.of("That action isn't possible right now.")));
         return;
      }

      logChange(p, payload.action() + "ed task for " + target.getGameProfile().name());
      ServerPlayNetworking.send(p, new Net.AdminResult(true, List.of()));
      ServerPlayNetworking.send(p, playerState(target));
   }

   private static void onTaskPlan(ServerPlayer p, Net.AdminTaskPlan payload) {
      if (!isOp(p)) {
         deny(p);
         return;
      }

      MinecraftServer server = p.level().getServer();
      if (payload.all()) {
         for (ServerPlayer target : server.getPlayerList().getPlayers()) {
            TaskSystem.setPlannedTask(target.getUUID(), payload.taskId());
         }

         logChange(p, "planned task '" + payload.taskId() + "' for all players, next session");
      } else {
         ServerPlayer target = server.getPlayerList().getPlayerByName(payload.player());
         if (target == null) {
            ServerPlayNetworking.send(p, new Net.AdminResult(false, List.of("Player not online.")));
            return;
         }

         TaskSystem.setPlannedTask(target.getUUID(), payload.taskId());
         logChange(p, "planned task '" + payload.taskId() + "' for " + target.getGameProfile().name() + ", next session");
      }

      ServerPlayNetworking.send(p, new Net.AdminResult(true, List.of()));
   }

   // ------------------------------------------------------------- commands

   private static void registerCommands(CommandDispatcher<CommandSourceStack> dispatcher) {
      dispatcher.register(
         Commands.literal("peco")
            .then(
               Commands.literal("admin")
                  .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                  .executes(c -> {
                     ServerPlayer p = c.getSource().getPlayerOrException();
                     ServerPlayNetworking.send(p, buildSnapshot(p.level().getServer()));
                     return 1;
                  })
            )
            .then(
               Commands.literal("wildcard")
                  .then(
                     Commands.literal("next")
                        .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .then(
                           Commands.literal("clear")
                              .executes(c -> {
                                 Wildcards.setPlannedNext(List.of());
                                 c.getSource().sendSuccess(() -> Component.literal("Cleared the planned next wildcard."), true);
                                 return 1;
                              })
                        )
                        .then(
                           Commands.argument("ids", StringArgumentType.greedyString())
                              .executes(c -> {
                                 List<String> ids = List.of(StringArgumentType.getString(c, "ids").trim().split("\\s+"));
                                 Wildcards.setPlannedNext(ids);
                                 c.getSource().sendSuccess(() -> Component.literal("Planned wildcard(s) for next session: " + String.join(", ", ids)), true);
                                 return 1;
                              })
                        )
                  )
                  .then(
                     Commands.literal("end")
                        .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .executes(c -> {
                           Wildcards.endNow(c.getSource().getServer());
                           c.getSource().sendSuccess(() -> Component.literal("Ended the active wildcard."), true);
                           return 1;
                        })
                  )
            )
            .then(
               Commands.literal("power")
                  .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                  .then(
                     Commands.literal("remove")
                        .then(
                           Commands.argument("player", EntityArgument.player())
                              .then(
                                 Commands.argument("id", StringArgumentType.word())
                                    .executes(c -> {
                                       ServerPlayer target = EntityArgument.getPlayer(c, "player");
                                       Power pw = Powers.byKey(StringArgumentType.getString(c, "id"));
                                       if (pw == null) {
                                          c.getSource().sendFailure(Component.literal("Unknown power."));
                                          return 0;
                                       }

                                       int cur = pw.level(target);
                                       if (cur <= 1) {
                                          pw.remove(target);
                                       } else {
                                          Buff.setLevel(target, pw.key(), cur - 1);
                                       }

                                       c.getSource()
                                          .sendSuccess(
                                             () -> Component.literal("Removed one stack of " + pw.name() + " from " + target.getGameProfile().name() + "."),
                                             true
                                          );
                                       return 1;
                                    })
                              )
                        )
                  )
                  .then(
                     Commands.literal("plan")
                        .then(
                           Commands.argument("player", EntityArgument.player())
                              .then(
                                 Commands.argument("ids", StringArgumentType.greedyString())
                                    .executes(c -> {
                                       ServerPlayer target = EntityArgument.getPlayer(c, "player");
                                       List<String> ids = List.of(StringArgumentType.getString(c, "ids").trim().split("\\s+"));
                                       Choice.setPlannedOptions(target.getUUID(), ids);
                                       c.getSource()
                                          .sendSuccess(
                                             () -> Component.literal(
                                                "Planned statue options for " + target.getGameProfile().name() + ": " + String.join(", ", ids)
                                             ),
                                             true
                                          );
                                       return 1;
                                    })
                              )
                        )
                  )
            )
            .then(
               Commands.literal("tasks")
                  .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                  .then(
                     Commands.literal("pass")
                        .then(
                           Commands.argument("player", EntityArgument.player())
                              .executes(c -> {
                                 ServerPlayer target = EntityArgument.getPlayer(c, "player");
                                 if (!TaskSystem.passNow(c.getSource().getServer(), target)) {
                                    c.getSource().sendFailure(Component.literal(target.getGameProfile().name() + " has no active task."));
                                    return 0;
                                 }

                                 c.getSource().sendSuccess(() -> Component.literal("Passed " + target.getGameProfile().name() + "'s task."), true);
                                 return 1;
                              })
                        )
                  )
                  .then(
                     Commands.literal("fail")
                        .then(
                           Commands.argument("player", EntityArgument.player())
                              .executes(c -> {
                                 ServerPlayer target = EntityArgument.getPlayer(c, "player");
                                 if (!TaskSystem.failNow(c.getSource().getServer(), target)) {
                                    c.getSource().sendFailure(Component.literal(target.getGameProfile().name() + " has no active task."));
                                    return 0;
                                 }

                                 c.getSource().sendSuccess(() -> Component.literal("Failed " + target.getGameProfile().name() + "'s task."), true);
                                 return 1;
                              })
                        )
                  )
                  .then(
                     Commands.literal("plan")
                        .then(
                           Commands.argument("player", EntityArgument.player())
                              .then(
                                 Commands.argument("id", StringArgumentType.word())
                                    .executes(c -> {
                                       ServerPlayer target = EntityArgument.getPlayer(c, "player");
                                       String id = StringArgumentType.getString(c, "id");
                                       TaskSystem.setPlannedTask(target.getUUID(), id);
                                       c.getSource()
                                          .sendSuccess(
                                             () -> Component.literal("Planned task '" + id + "' for " + target.getGameProfile().name() + ", next session."),
                                             true
                                          );
                                       return 1;
                                    })
                              )
                        )
                  )
            )
      );
   }
}
