package com.deathdimension;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;

/** All PecoLife config lives in config/pecolife/. Old top-level files are moved in on first use. */
public final class Cfg {
   private Cfg() {
   }

   public static Path dir() {
      Path d = FabricLoader.getInstance().getConfigDir().resolve("pecolife");
      try {
         Files.createDirectories(d);
      } catch (IOException ignored) {
      }
      return d;
   }

   /** config/pecolife/{name}; if the old config/{oldName} exists and the new one doesn't, it is moved over. */
   public static Path file(String name, String oldName) {
      Path target = dir().resolve(name);
      Path old = FabricLoader.getInstance().getConfigDir().resolve(oldName);
      try {
         if (Files.exists(old) && !Files.exists(target)) {
            Files.move(old, target);
         }
      } catch (IOException e) {
         DeathDimension.LOGGER.warn("Could not move {} into config/pecolife/", oldName, e);
      }
      return target;
   }
}
