package com.deathdimension;

import com.deathdimension.power.Power;
import com.deathdimension.power.Powers;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.ServerStarted;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.Join;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * Season presets: one file per season, listing which features/powers/wildcards/tasks
 * are turned on. Everything not listed is off. See docs/tasks/season-selector.md.
 */
public final class Seasons {
   public static final List<String> FEATURE_IDS = List.of(
      "statue",
      "watcher_corruption",
      "power_visuals",
      "boogeyman_rules",
      "judgement",
      "watcher_messages",
      "gallery",
      "statue_tasks",
      "wildcards",
      "end_fight",
      "ascension_deal",
      "snail_skin_uploads",
      "season_intro",
      "winner_ceremony",
      "finale"
   );

   private static final Map<String, Set<String>> DEPENDENCIES = Map.of(
      "watcher_corruption",
      Set.of("statue"),
      "power_visuals",
      Set.of("statue"),
      "judgement",
      Set.of("boogeyman_rules"),
      "ascension_deal",
      Set.of("end_fight", "wildcards"),
      "finale",
      Set.of("winner_ceremony")
   );

   private static final List<String> BUILTIN_IDS = List.of("season1", "season2", "season3");
   private static final String DEFAULT_ID = "season1";

   private static final Map<String, Preset> PRESETS = new LinkedHashMap<>();
   private static String activeId = DEFAULT_ID;
   private static boolean fallbackWarningPending = false;

   private Seasons() {
   }

   public record Preset(
      String id,
      String name,
      int number,
      int lives,
      Set<String> features,
      Set<String> powers,
      Map<String, Integer> powerWeights,
      Map<Wildcards.Pool, Set<String>> wildcards,
      List<String> tasks
   ) {
   }

   public static final class Data extends SavedData {
      String activePreset = DEFAULT_ID;
   }

   private static final Codec<Data> CODEC = RecordCodecBuilder.create(
      i -> i.group(Codec.STRING.optionalFieldOf("activePreset", DEFAULT_ID).forGetter(d -> d.activePreset)).apply(i, a -> {
         Data d = new Data();
         d.activePreset = a;
         return d;
      })
   );
   private static final SavedDataType<Data> TYPE = new SavedDataType(DeathDimension.id("seasons"), Data::new, CODEC, null);

   static Data data(MinecraftServer server) {
      return server.overworld().getDataStorage().computeIfAbsent(TYPE);
   }

   // ---------------------------------------------------------------- loading

   private static Path configDir() {
      return FabricLoader.getInstance().getConfigDir().resolve("pecolife-seasons");
   }

   private static void loadAll() {
      PRESETS.clear();
      for (String id : BUILTIN_IDS) {
         try (InputStream in = Seasons.class.getResourceAsStream("/data/pecolife/seasons/" + id + ".json")) {
            if (in == null) {
               continue;
            }
            try (Reader r = new InputStreamReader(in, StandardCharsets.UTF_8)) {
               Preset p = parse(JsonParser.parseReader(r).getAsJsonObject());
               PRESETS.put(p.id(), p);
            }
         } catch (Exception e) {
            DeathDimension.LOGGER.error("Could not read built-in season preset '{}'", id, e);
         }
      }

      Path dir = configDir();
      try {
         Files.createDirectories(dir);
         try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir, "*.json")) {
            for (Path file : stream) {
               try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                  Preset p = parse(JsonParser.parseReader(r).getAsJsonObject());
                  PRESETS.put(p.id(), p);
               } catch (Exception e) {
                  DeathDimension.LOGGER.error("Could not read season preset file '{}'", file, e);
               }
            }
         }
      } catch (IOException e) {
         DeathDimension.LOGGER.error("Could not read config/pecolife-seasons", e);
      }
   }

   private static Preset parse(JsonObject root) {
      String id = root.get("id").getAsString();
      String name = root.has("name") ? root.get("name").getAsString() : id;
      int number = root.has("number") ? root.get("number").getAsInt() : 0;
      int lives = root.has("lives") ? root.get("lives").getAsInt() : 6;

      Set<String> features = new LinkedHashSet<>();
      if (root.has("features")) {
         for (JsonElement e : root.getAsJsonArray("features")) {
            features.add(e.getAsString());
         }
      }

      Set<String> powers = new LinkedHashSet<>();
      Map<String, Integer> powerWeights = new LinkedHashMap<>();
      if (root.has("powers")) {
         for (JsonElement e : root.getAsJsonArray("powers")) {
            if (e.isJsonObject()) {
               JsonObject po = e.getAsJsonObject();
               String key = po.get("id").getAsString();
               powers.add(key);
               if (po.has("weight")) {
                  powerWeights.put(key, po.get("weight").getAsInt());
               }
            } else {
               powers.add(e.getAsString());
            }
         }
      }

      Map<Wildcards.Pool, Set<String>> wildcards = new LinkedHashMap<>();
      if (root.has("wildcards")) {
         JsonObject wc = root.getAsJsonObject("wildcards");
         for (String key : wc.keySet()) {
            Wildcards.Pool pool;
            try {
               pool = Wildcards.Pool.valueOf(key.toUpperCase());
            } catch (IllegalArgumentException ex) {
               DeathDimension.LOGGER.warn("Unknown wildcard pool '{}' in season preset '{}'", key, id);
               continue;
            }
            Set<String> ids = new LinkedHashSet<>();
            for (JsonElement e : wc.getAsJsonArray(key)) {
               ids.add(e.getAsString());
            }
            wildcards.put(pool, ids);
         }
      }

      List<String> tasks = new ArrayList<>();
      if (root.has("tasks")) {
         for (JsonElement e : root.getAsJsonArray("tasks")) {
            tasks.add(e.getAsString());
         }
      }

      return new Preset(id, name, number, lives, features, powers, powerWeights, wildcards, tasks);
   }

   // -------------------------------------------------------------- accessors

   public static Map<String, Preset> allPresets() {
      return PRESETS;
   }

   public static String activeId() {
      return activeId;
   }

   public static Preset active() {
      Preset p = PRESETS.get(activeId);
      return p != null ? p : PRESETS.get(DEFAULT_ID);
   }

   public static boolean isEnabled(String featureId) {
      Preset p = active();
      return p != null && p.features().contains(featureId);
   }

   public static boolean isPowerAllowed(String powerKey) {
      Preset p = active();
      return p != null && p.powers().contains(powerKey);
   }

   public static int weightOf(Perk perk) {
      if (perk instanceof Power pw) {
         Preset p = active();
         if (p != null) {
            Integer override = p.powerWeights().get(pw.key());
            if (override != null) {
               return override;
            }
         }
      }
      return perk.weight();
   }

   public static boolean isWildcardAllowed(Wildcards.Pool pool, String id) {
      Preset p = active();
      if (p == null) {
         return false;
      }
      Set<String> allowed = p.wildcards().get(pool);
      return allowed != null && allowed.contains(id);
   }

   public static boolean isTaskAllowed(String id, String difficulty, boolean friendsOnly) {
      Preset p = active();
      if (p == null) {
         return false;
      }
      List<String> t = p.tasks();
      return t.contains(id) || t.contains(difficulty) || (friendsOnly && t.contains("friends"));
   }

   public static int startingLives() {
      Preset p = active();
      int lives = p != null ? p.lives() : 6;
      return Math.max(1, Math.min(6, lives));
   }

   // ----------------------------------------------------------- dependencies

   /** Returns a human message describing the first missing dependency, or null if OK. */
   public static String validate(Preset p) {
      for (String feature : p.features()) {
         Set<String> required = DEPENDENCIES.get(feature);
         if (required != null) {
            for (String dep : required) {
               if (!p.features().contains(dep)) {
                  return "'" + feature + "' needs '" + dep + "', which isn't in this preset's feature list.";
               }
            }
         }
      }
      return null;
   }

   public static boolean isBuiltin(String id) {
      return BUILTIN_IDS.contains(id);
   }

   public static Set<String> dependenciesOf(String featureId) {
      return DEPENDENCIES.getOrDefault(featureId, Set.of());
   }

   // ----------------------------------------------------------- apply/select

   public static int select(CommandSourceStack src, String id) {
      Preset p = PRESETS.get(id);
      if (p == null) {
         src.sendFailure(Component.literal("No season preset named '" + id + "'. Use /peco season list."));
         return 0;
      }
      String err = validate(p);
      if (err != null) {
         src.sendFailure(Component.literal("Can't select '" + id + "': " + err));
         return 0;
      }
      if (Session.running()) {
         src.sendFailure(Component.literal("A session is running. Seasons can only be switched between sessions."));
         return 0;
      }

      activateAndLog(src, p);
      return 1;
   }

   /**
    * Applies an admin-GUI draft as the active season without requiring it to be saved
    * as a preset first. Stored under the reserved id "__draft__" so every existing
    * active()/isEnabled()/... accessor keeps working unchanged; an unsaved draft simply
    * doesn't survive a restart (the normal missing-preset fallback already handles that).
    */
   public static String applyDraft(CommandSourceStack src, Preset draft) {
      String err = validate(draft);
      if (err != null) {
         return err;
      }
      if (Session.running()) {
         return "A session is running. Settings can only be changed between sessions.";
      }

      Preset asDraft = new Preset(
         "__draft__", "(unsaved draft)", draft.number(), draft.lives(), draft.features(), draft.powers(), draft.powerWeights(), draft.wildcards(), draft.tasks()
      );
      PRESETS.put("__draft__", asDraft);
      activateAndLog(src, asDraft);
      return null;
   }

   private static void activateAndLog(CommandSourceStack src, Preset p) {
      MinecraftServer server = src.getServer();
      Preset old = active();
      activeId = p.id();
      Data d = data(server);
      d.activePreset = p.id();
      d.setDirty();

      cleanupOnSwitch(server, old, p);
      syncAll(server);

      DeathDimension.LOGGER.info("Season preset set to '{}'", p.id());
      server.getPlayerList()
         .broadcastSystemMessage(Component.literal("[Seasons] Active preset is now '" + p.name() + "'.").withStyle(ChatFormatting.LIGHT_PURPLE), true);
   }

   /** Writes a draft to config/pecolife-seasons/{id}.json. Returns an error message, or null on success. */
   public static String savePreset(String id, String name, Preset draft) {
      if (BUILTIN_IDS.contains(id)) {
         return "'" + id + "' is a built-in preset id and can't be overwritten.";
      }

      Preset toSave = new Preset(
         id, name, draft.number(), draft.lives(), draft.features(), draft.powers(), draft.powerWeights(), draft.wildcards(), draft.tasks()
      );
      String err = validate(toSave);
      if (err != null) {
         return err;
      }

      try {
         Files.createDirectories(configDir());
         Files.writeString(configDir().resolve(id + ".json"), serialize(toSave), StandardCharsets.UTF_8);
      } catch (IOException e) {
         DeathDimension.LOGGER.error("Could not save season preset '{}'", id, e);
         return "Could not write preset file: " + e.getMessage();
      }

      PRESETS.put(id, toSave);
      return null;
   }

   public static String duplicatePreset(String fromId, String newId, String newName) {
      Preset from = PRESETS.get(fromId);
      if (from == null) {
         return "No preset named '" + fromId + "'.";
      }

      return savePreset(newId, newName, from);
   }

   public static String deletePreset(String id) {
      if (BUILTIN_IDS.contains(id)) {
         return "'" + id + "' is a built-in preset and can't be deleted.";
      }
      if (id.equals(activeId)) {
         return "Can't delete the active preset.";
      }

      Path file = configDir().resolve(id + ".json");

      try {
         Files.deleteIfExists(file);
      } catch (IOException e) {
         DeathDimension.LOGGER.error("Could not delete season preset '{}'", id, e);
         return "Could not delete preset file: " + e.getMessage();
      }

      PRESETS.remove(id);
      return null;
   }

   private static final Gson PRETTY = new GsonBuilder().setPrettyPrinting().create();

   private static String serialize(Preset p) {
      return PRETTY.toJson(toJsonObject(p));
   }

   private static JsonObject toJsonObject(Preset p) {
      JsonObject root = new JsonObject();
      root.addProperty("id", p.id());
      root.addProperty("name", p.name());
      root.addProperty("number", p.number());
      root.addProperty("lives", p.lives());

      JsonArray features = new JsonArray();
      p.features().forEach(features::add);
      root.add("features", features);

      JsonArray powers = new JsonArray();

      for (String key : p.powers()) {
         Integer weight = p.powerWeights().get(key);
         if (weight != null) {
            JsonObject po = new JsonObject();
            po.addProperty("id", key);
            po.addProperty("weight", weight);
            powers.add(po);
         } else {
            powers.add(key);
         }
      }

      root.add("powers", powers);

      JsonObject wildcards = new JsonObject();

      for (Map.Entry<Wildcards.Pool, Set<String>> e : p.wildcards().entrySet()) {
         JsonArray ids = new JsonArray();
         e.getValue().forEach(ids::add);
         wildcards.add(e.getKey().name().toLowerCase(), ids);
      }

      root.add("wildcards", wildcards);

      JsonArray tasks = new JsonArray();
      p.tasks().forEach(tasks::add);
      root.add("tasks", tasks);
      return root;
   }

   private static void cleanupOnSwitch(MinecraftServer server, Preset old, Preset next) {
      if (!next.features().contains("wildcards")) {
         Wildcards.sessionEnd(server);
      }
      if (!next.features().contains("judgement")) {
         moveOutOf(server, FailRealm.KEY, "Judgement");
      }
      if (!next.features().contains("gallery")) {
         moveOutOf(server, Gallery.KEY, "Gallery");
      }
   }

   private static void moveOutOf(MinecraftServer server, ResourceKey<Level> dim, String label) {
      for (ServerPlayer p : server.getPlayerList().getPlayers()) {
         if (p.level().dimension() == dim) {
            DeathDimension.returnToSpawn(p);
            server.getPlayerList()
               .broadcastSystemMessage(
                  Component.literal("[Seasons] Moved " + p.getGameProfile().name() + " out of the " + label + " (now off this season).")
                     .withStyle(ChatFormatting.YELLOW),
                  true
               );
         }
      }
   }

   public static void reload(CommandSourceStack src) {
      loadAll();
      if (!PRESETS.containsKey(activeId)) {
         DeathDimension.LOGGER.warn("Active season preset '{}' is missing after reload, falling back to '{}'", activeId, DEFAULT_ID);
         activeId = DEFAULT_ID;
      }
      syncAll(src.getServer());
      src.sendSuccess(() -> Component.literal("Reloaded " + PRESETS.size() + " season preset(s)."), true);
   }

   // ------------------------------------------------------------- networking

   private static void syncAll(MinecraftServer server) {
      for (ServerPlayer p : server.getPlayerList().getPlayers()) {
         sendSync(p);
      }
   }

   static void sendSync(ServerPlayer p) {
      if (ServerPlayNetworking.canSend(p, Net.SeasonSync.TYPE)) {
         Preset a = active();
         ServerPlayNetworking.send(p, new Net.SeasonSync(a.features(), a.powers()));
      }
   }

   // ------------------------------------------------------------- lifecycle

   public static void register() {
      ServerLifecycleEvents.SERVER_STARTED.register((ServerStarted) server -> {
         loadAll();
         Data d = data(server);
         if (PRESETS.containsKey(d.activePreset)) {
            activeId = d.activePreset;
         } else {
            DeathDimension.LOGGER.warn("Active season preset '{}' not found on startup, falling back to '{}'", d.activePreset, DEFAULT_ID);
            activeId = DEFAULT_ID;
            fallbackWarningPending = true;
         }
      });
      ServerPlayConnectionEvents.JOIN.register((Join) (handler, sender, server) -> {
         ServerPlayer p = handler.getPlayer();
         sendSync(p);
         if (fallbackWarningPending && Commands.hasPermission(Commands.LEVEL_GAMEMASTERS).test(p.createCommandSourceStack())) {
            p.sendSystemMessage(
               Component.literal("[Seasons] The saved active season preset was missing on startup; fell back to '" + DEFAULT_ID + "'.")
                  .withStyle(ChatFormatting.YELLOW)
            );
            fallbackWarningPending = false;
         }
      });
   }
}
