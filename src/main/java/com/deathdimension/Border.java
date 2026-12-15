package com.deathdimension;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.ServerStarted;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

public final class Border {
   public static final double SIZE = 500.0;
   private static final Codec<Border.Data> CODEC = RecordCodecBuilder.create(
      i -> i.group(Codec.BOOL.optionalFieldOf("applied", false).forGetter(d -> d.applied)).apply(i, applied -> {
         Border.Data d = new Border.Data();
         d.applied = applied;
         return d;
      })
   );
   private static final SavedDataType<Border.Data> TYPE = new SavedDataType(DeathDimension.id("border"), Border.Data::new, CODEC, null);

   private Border() {
   }

   public static void register() {
      ServerLifecycleEvents.SERVER_STARTED.register((ServerStarted)server -> {
         Border.Data data = (Border.Data)server.overworld().getDataStorage().computeIfAbsent(TYPE);
         if (!data.applied) {
            data.applied = true;
            data.setDirty();

            for (ServerLevel level : server.getAllLevels()) {
               WorldBorder border = level.getWorldBorder();
               if (border.getSize() > 1000000.0) {
                  border.setCenter(0.0, 0.0);
                  border.setSize(500.0);
                  DeathDimension.LOGGER.info("World border of {} set to {}x{}", new Object[]{level.dimension().identifier(), 500, 500});
               }
            }
         }
      });
   }

   public static final class Data extends SavedData {
      boolean applied;
   }
}
