package com.deathdimension;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class WcConfig {
   private static final Map<String, JsonObject> CACHE = new HashMap<>();

   private WcConfig() {
   }

   private static JsonObject file(String name) {
      return CACHE.computeIfAbsent(name, n -> {
         try {
            JsonObject t$;
            try (Reader r = new InputStreamReader(WcConfig.class.getResourceAsStream("/data/pecolife/wildcards/" + n + ".json"), StandardCharsets.UTF_8)) {
               t$ = (JsonObject)new Gson().fromJson(r, JsonObject.class);
            }

            return t$;
         } catch (Exception var6) {
            DeathDimension.LOGGER.error("Could not read wildcards/{}.json", n, var6);
            return new JsonObject();
         }
      });
   }

   public static double num(String file, String key, double def) {
      JsonObject o = file(file);
      return o.has(key) ? o.get(key).getAsDouble() : def;
   }

   public static String str(String file, String key, String def) {
      JsonObject o = file(file);
      return o.has(key) ? o.get(key).getAsString() : def;
   }

   public static List<String> list(String file, String key) {
      JsonObject o = file(file);
      List<String> out = new ArrayList<>();
      if (o.has(key)) {
         JsonArray a = o.getAsJsonArray(key);
         for (int i = 0; i < a.size(); i++) {
            out.add(a.get(i).getAsString());
         }
      }
      return out;
   }
}
