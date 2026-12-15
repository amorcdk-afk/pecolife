package com.deathdimension.power;

import com.deathdimension.DeathDimension;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;

public final class PowerConfig {
   private static JsonObject root;

   private PowerConfig() {
   }

   private static JsonObject root() {
      if (root == null) {
         try (Reader r = new InputStreamReader(PowerConfig.class.getResourceAsStream("/data/pecolife/powers/powers.json"), StandardCharsets.UTF_8)) {
            root = JsonParser.parseReader(r).getAsJsonObject();
         } catch (Exception var5) {
            DeathDimension.LOGGER.error("Could not read powers.json", var5);
            root = new JsonObject();
         }
      }

      return root;
   }

   public static JsonObject of(String id) {
      JsonElement e = root().get(id);
      return e != null && e.isJsonObject() ? e.getAsJsonObject() : new JsonObject();
   }

   public static double num(String id, String key, double fallback) {
      JsonElement e = of(id).get(key);
      return e != null && e.isJsonPrimitive() ? e.getAsDouble() : fallback;
   }

   public static String str(String id, String key, String fallback) {
      JsonElement e = of(id).get(key);
      return e != null && e.isJsonPrimitive() ? e.getAsString() : fallback;
   }

   public static double[] array(String id, String key) {
      JsonElement e = of(id).get(key);
      if (e != null && e.isJsonArray()) {
         JsonArray a = e.getAsJsonArray();
         double[] out = new double[a.size()];

         for (int i = 0; i < out.length; i++) {
            out[i] = a.get(i).getAsDouble();
         }

         return out;
      } else {
         return new double[0];
      }
   }
}
