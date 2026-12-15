package com.deathdimension.client;

import com.deathdimension.Net;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.Disconnect;

public final class GalleryLock {
   private static boolean locked;

   private GalleryLock() {
   }

   public static boolean locked() {
      return locked;
   }

   public static void register() {
      ClientPlayNetworking.registerGlobalReceiver(Net.GalleryLock.TYPE, (payload, ctx) -> locked = payload.on());
      ClientPlayConnectionEvents.DISCONNECT.register((Disconnect)(handler, client) -> locked = false);
   }
}
