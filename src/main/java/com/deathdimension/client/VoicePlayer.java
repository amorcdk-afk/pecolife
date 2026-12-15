package com.deathdimension.client;

import com.deathdimension.DeathDimension;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents.Game;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

public final class VoicePlayer {
   private static List<VoicePlayer.Entry> entries;
   private static String lastSound = "";
   private static long lastMillis = 0L;

   private VoicePlayer() {
   }

   public static void register() {
      ClientReceiveMessageEvents.GAME.register((Game)(message, overlay) -> hear(message));
   }

   private static void load() {
      entries = new ArrayList<>();

      try {
         label62: {
            try (InputStream in = VoicePlayer.class.getResourceAsStream("/assets/pecolife/voice_index.json")) {
               if (in != null) {
                  for (JsonElement e : (JsonArray)new Gson().fromJson(new InputStreamReader(in, StandardCharsets.UTF_8), JsonArray.class)) {
                     JsonObject o = e.getAsJsonObject();
                     entries.add(
                        new VoicePlayer.Entry(o.get("sound").getAsString(), Pattern.compile(o.get("pattern").getAsString()), o.get("literal").getAsInt())
                     );
                  }
                  break label62;
               }
            }

            return;
         }
      } catch (Exception var7) {
         DeathDimension.LOGGER.warn("Could not load voice_index.json", var7);
      }
   }

   private static String norm(String s) {
      StringBuilder b = new StringBuilder();

      for (char c : s.toLowerCase(Locale.ROOT).toCharArray()) {
         if (c >= 'a' && c <= 'z' || c >= '0' && c <= '9') {
            b.append(c);
         }
      }

      return b.toString();
   }

   public static void hear(Component message) {
      if (message != null && ClientConfig.voiceLines()) {
         String text = message.getString();
         if (text.startsWith("The Watchers: ")) {
            text = text.substring(14);
         } else if (text.startsWith("— P: ")) {
            text = text.substring(5);
         } else if (text.startsWith("P: ")) {
            text = text.substring(3);
         }

         String n = norm(text);
         if (n.length() >= 3) {
            if (entries == null) {
               load();
            }

            VoicePlayer.Entry best = null;

            for (VoicePlayer.Entry en : entries) {
               Matcher m = en.pattern.matcher(n);
               boolean ok = m.lookingAt() ? n.length() - m.end() <= 16 : en.literal >= 24 && m.find();
               if (ok && (best == null || en.literal > best.literal)) {
                  best = en;
               }
            }

            if (best != null) {
               long now = System.currentTimeMillis();
               if (!best.sound.equals(lastSound) || now - lastMillis >= 3000L) {
                  lastSound = best.sound;
                  lastMillis = now;
                  Identifier id = Identifier.fromNamespaceAndPath("pecolife", best.sound);
                  Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvent.createVariableRangeEvent(id), 1.0F));
               }
            }
         }
      }
   }

   private record Entry(String sound, Pattern pattern, int literal) {
   }
}
