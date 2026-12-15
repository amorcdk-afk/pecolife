package com.deathdimension.client;

import com.deathdimension.Net;
import java.util.Set;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.Disconnect;

/**
 * Client-side mirror of the active season's enabled features/powers, kept in sync via
 * {@link Net.SeasonSync}. Client-only entry points (HUD, visuals, keybinds) gate on this
 * instead of reaching across to the server.
 */
public final class SeasonsClient {
   private static volatile Set<String> features = Set.of();
   private static volatile Set<String> powers = Set.of();

   private SeasonsClient() {
   }

   public static boolean isEnabled(String featureId) {
      return features.contains(featureId);
   }

   public static boolean isPowerAllowed(String powerKey) {
      return powers.contains(powerKey);
   }

   public static void register() {
      ClientPlayNetworking.registerGlobalReceiver(
         Net.SeasonSync.TYPE, (payload, ctx) -> {
            features = payload.features();
            powers = payload.powers();
         }
      );
      ClientPlayConnectionEvents.DISCONNECT.register((Disconnect) (handler, client) -> {
         features = Set.of();
         powers = Set.of();
      });
   }
}
