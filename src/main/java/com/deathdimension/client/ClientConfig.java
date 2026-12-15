package com.deathdimension.client;

import com.deathdimension.DeathDimension;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;

public final class ClientConfig {
   private static boolean voiceLines;
   private static boolean reduceMotion;
   private static boolean showPowerVisuals = true;
   private static boolean showOwnPowerVisuals = true;
   private static boolean showCorruption = true;
   private static String powerParticles = "all";
   private static boolean cHead = true;
   private static boolean cBody = true;
   private static boolean cArms = true;
   private static boolean cLegs = true;
   private static boolean cSkipArmor = true;

   private ClientConfig() {
   }

   public static boolean reduceMotion() {
      return reduceMotion;
   }

   public static boolean voiceLines() {
      return voiceLines;
   }

   public static boolean showPowerVisuals() {
      return showPowerVisuals;
   }

   public static boolean showOwnPowerVisuals() {
      return showOwnPowerVisuals;
   }

   public static String powerParticles() {
      return powerParticles;
   }

   public static boolean showCorruption() {
      return showCorruption && showPowerVisuals;
   }

   public static boolean corruptionHead() {
      return cHead;
   }

   public static boolean corruptionBody() {
      return cBody;
   }

   public static boolean corruptionArms() {
      return cArms;
   }

   public static boolean corruptionLegs() {
      return cLegs;
   }

   public static boolean corruptionSkipArmor() {
      return cSkipArmor;
   }

   public static boolean get(String key) {
      return switch (key) {
         case "voice" -> voiceLines;
         case "power" -> showPowerVisuals;
         case "own" -> showOwnPowerVisuals;
         case "corruption" -> showCorruption;
         case "head" -> cHead;
         case "body" -> cBody;
         case "arms" -> cArms;
         case "legs" -> cLegs;
         default -> cSkipArmor;
      };
   }

   public static void set(String key, boolean v) {
      switch (key) {
         case "voice":
            voiceLines = v;
            break;
         case "power":
            showPowerVisuals = v;
            break;
         case "own":
            showOwnPowerVisuals = v;
            break;
         case "corruption":
            showCorruption = v;
            break;
         case "head":
            cHead = v;
            break;
         case "body":
            cBody = v;
            break;
         case "arms":
            cArms = v;
            break;
         case "legs":
            cLegs = v;
            break;
         default:
            cSkipArmor = v;
      }
   }

   public static void cycleParticles() {
      powerParticles = powerParticles.equals("all") ? "reduced" : (powerParticles.equals("reduced") ? "off" : "all");
   }

   public static void save() {
      try {
         JsonObject o = new JsonObject();
         o.addProperty("reduceMotion", reduceMotion);
         o.addProperty("voiceLines", voiceLines);
         o.addProperty("showPowerVisuals", showPowerVisuals);
         o.addProperty("showOwnPowerVisuals", showOwnPowerVisuals);
         o.addProperty("powerParticles", powerParticles);
         o.addProperty("showCorruption", showCorruption);
         JsonArray parts = new JsonArray();
         if (cHead) {
            parts.add("head");
         }

         if (cBody) {
            parts.add("body");
         }

         if (cArms) {
            parts.add("arms");
         }

         if (cLegs) {
            parts.add("legs");
         }

         o.add("corruptionParts", parts);
         o.addProperty("corruptionSkipArmor", cSkipArmor);
         Files.writeString(
            FabricLoader.getInstance().getConfigDir().resolve("pecolife-client.json"), new GsonBuilder().setPrettyPrinting().create().toJson(o) + "\n"
         );
      } catch (Exception var2) {
         DeathDimension.LOGGER.warn("Could not save pecolife-client.json", var2);
      }
   }

   public static void load() {
      Path file = FabricLoader.getInstance().getConfigDir().resolve("pecolife-client.json");

      try {
         if (!Files.exists(file)) {
            Files.writeString(
               file,
               "{\n  \"reduceMotion\": false,\n  \"voiceLines\": false,\n  \"showPowerVisuals\": true,\n  \"showOwnPowerVisuals\": true,\n  \"powerParticles\": \"all\",\n  \"showCorruption\": true\n}\n"
            );
            return;
         }

         JsonObject o = (JsonObject)new Gson().fromJson(Files.readString(file), JsonObject.class);
         if (o == null) {
            return;
         }

         if (o.has("voiceLines")) {
            voiceLines = o.get("voiceLines").getAsBoolean();
         }

         if (o.has("reduceMotion")) {
            reduceMotion = o.get("reduceMotion").getAsBoolean();
         }

         if (o.has("showPowerVisuals")) {
            showPowerVisuals = o.get("showPowerVisuals").getAsBoolean();
         }

         if (o.has("showOwnPowerVisuals")) {
            showOwnPowerVisuals = o.get("showOwnPowerVisuals").getAsBoolean();
         }

         if (o.has("showCorruption")) {
            showCorruption = o.get("showCorruption").getAsBoolean();
         }

         if (o.has("corruptionParts")) {
            Set<String> parts = new HashSet<>();
            o.getAsJsonArray("corruptionParts").forEach(ex -> parts.add(ex.getAsString().toLowerCase()));
            cHead = parts.contains("head");
            cBody = parts.contains("body");
            cArms = parts.contains("arms");
            cLegs = parts.contains("legs");
         }

         if (o.has("corruptionSkipArmor")) {
            cSkipArmor = o.get("corruptionSkipArmor").getAsBoolean();
         }

         if (o.has("powerParticles")) {
            powerParticles = o.get("powerParticles").getAsString();
         }
      } catch (Exception var3) {
         DeathDimension.LOGGER.warn("Could not read pecolife-client.json", var3);
      }
   }
}
