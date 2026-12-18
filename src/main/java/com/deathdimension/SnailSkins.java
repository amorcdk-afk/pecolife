package com.deathdimension;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import javax.imageio.ImageIO;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.ClickEvent.RunCommand;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

/** Server side of the per-player uploaded snail skin pipeline: chunk reassembly, validation, approval, distribution. */
public final class SnailSkins {
   private static final int MAX_BYTES = 64 * 1024;
   private static final long RATE_LIMIT_MS = 5 * 60 * 1000L;
   private static final Map<UUID, Upload> IN_PROGRESS = new HashMap<>();
   private static final Map<UUID, Long> LAST_UPLOAD = new HashMap<>();
   private static final Map<UUID, UUID> PREVIEWING = new HashMap<>();
   private static final Map<UUID, Integer> PREVIEW_TICKS_LEFT = new HashMap<>();
   private static Boolean requireApprovalCache;

   private SnailSkins() {
   }

   // ---------------------------------------------------------------- config

   static boolean requireApproval() {
      if (requireApprovalCache == null) {
         requireApprovalCache = true;
         try {
            Path dir = FabricLoader.getInstance().getConfigDir().resolve("pecolife");
            Path file = dir.resolve("server.json");
            if (!Files.exists(file)) {
               Files.createDirectories(dir);
               Files.writeString(file, "{\n  \"requireSnailSkinApproval\": true\n}\n");
            } else {
               JsonObject o = new Gson().fromJson(Files.readString(file), JsonObject.class);
               if (o != null && o.has("requireSnailSkinApproval")) {
                  requireApprovalCache = o.get("requireSnailSkinApproval").getAsBoolean();
               }
            }
         } catch (Exception e) {
            DeathDimension.LOGGER.warn("Could not read config/pecolife/server.json", e);
         }
      }
      return requireApprovalCache;
   }

   // ---------------------------------------------------------------- storage

   private static Path skinDir(MinecraftServer server, String sub) {
      Path p = server.getWorldPath(LevelResource.ROOT).resolve("pecolife").resolve("snail_skins").resolve(sub);
      try {
         Files.createDirectories(p);
      } catch (IOException ignored) {
      }
      return p;
   }

   private static Path pendingFile(MinecraftServer server, UUID player) {
      return skinDir(server, "pending").resolve(player + ".png");
   }

   /**
    * Skins kept only on the server: config/pecolife/snail_skins/<username>.png or <uuid>.png. They need no
    * client file, upload or approval, and take priority over uploaded skins. (Username matches need the owner online.)
    */
   private static Path serverFolderFile(MinecraftServer server, UUID player) {
      Path dir = FabricLoader.getInstance().getConfigDir().resolve("pecolife").resolve("snail_skins");
      try {
         Files.createDirectories(dir);
         java.util.List<String> names = new java.util.ArrayList<>();
         names.add(player + ".png");
         ServerPlayer online = server.getPlayerList().getPlayer(player);
         if (online != null) {
            names.add(online.getGameProfile().name() + ".png");
         }
         try (java.util.stream.Stream<Path> files = Files.list(dir)) {
            for (Path f : (Iterable<Path>) files::iterator) {
               String fn = f.getFileName().toString();
               for (String want : names) {
                  if (fn.equalsIgnoreCase(want) && Files.isRegularFile(f)) {
                     return f;
                  }
               }
            }
         }
      } catch (IOException ignored) {
      }
      return null;
   }

   private static Path skinFor(MinecraftServer server, UUID player) {
      Path fromConfig = serverFolderFile(server, player);
      if (fromConfig != null) {
         return fromConfig;
      }
      Path approved = approvedFile(server, player);
      return Files.exists(approved) ? approved : null;
   }

   private static Path approvedFile(MinecraftServer server, UUID player) {
      return skinDir(server, "approved").resolve(player + ".png");
   }

   static String hash(byte[] data) {
      try {
         MessageDigest md = MessageDigest.getInstance("SHA-256");
         byte[] digest = md.digest(data);
         StringBuilder sb = new StringBuilder();
         for (int i = 0; i < 8; i++) {
            sb.append(String.format("%02x", digest[i]));
         }
         return sb.toString();
      } catch (Exception e) {
         return Integer.toHexString(java.util.Arrays.hashCode(data));
      }
   }

   // ---------------------------------------------------------------- networking

   static void register() {
      // Create the server-side config folders and server.json up front so they are there to drop files into.
      net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STARTED.register(server -> {
         try {
            Path base = FabricLoader.getInstance().getConfigDir().resolve("pecolife");
            Files.createDirectories(base.resolve("snail_skins"));
            Files.createDirectories(base.resolve("snail_models"));
         } catch (IOException e) {
            DeathDimension.LOGGER.warn("Could not create the pecolife config folders", e);
         }
         requireApproval();
      });
      ServerPlayNetworking.registerGlobalReceiver(Net.SnailSkinChunk.TYPE, (payload, ctx) -> onChunk(ctx.player(), payload));
      ServerPlayNetworking.registerGlobalReceiver(Net.SnailSkinRequest.TYPE, (payload, ctx) -> replyWithSkin(ctx.player(), payload.player()));
      net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(SnailSkins::tickPreviews);
   }

   private static void tickPreviews(MinecraftServer server) {
      if (PREVIEW_TICKS_LEFT.isEmpty()) {
         return;
      }

      var it = PREVIEW_TICKS_LEFT.entrySet().iterator();
      while (it.hasNext()) {
         var e = it.next();
         int left = e.getValue() - 1;
         if (left <= 0) {
            it.remove();
            UUID target = PREVIEWING.remove(e.getKey());
            ServerPlayer op = server.getPlayerList().getPlayer(e.getKey());
            if (op != null && target != null) {
               replyWithSkin(op, target);
            }
         } else {
            e.setValue(left);
         }
      }
   }

   private static void onChunk(ServerPlayer p, Net.SnailSkinChunk chunk) {
      Upload up = IN_PROGRESS.get(p.getUUID());
      if (up == null || up.uploadId != chunk.uploadId()) {
         up = new Upload(chunk.uploadId(), chunk.total());
         IN_PROGRESS.put(p.getUUID(), up);
      }

      if (chunk.index() >= 0 && chunk.index() < up.chunks.length) {
         up.chunks[chunk.index()] = chunk.data();
         up.received++;
      }

      if (up.received >= up.chunks.length) {
         IN_PROGRESS.remove(p.getUUID());
         finishUpload(p, up);
      }
   }

   private static void finishUpload(ServerPlayer p, Upload up) {
      long now = System.currentTimeMillis();
      Long last = LAST_UPLOAD.get(p.getUUID());
      if (last != null && now - last < RATE_LIMIT_MS) {
         p.sendSystemMessage(Component.literal("You can only upload a new snail skin every 5 minutes.").withStyle(ChatFormatting.RED));
         return;
      }

      ByteArrayOutputStream combined = new ByteArrayOutputStream();
      for (byte[] part : up.chunks) {
         if (part == null) {
            p.sendSystemMessage(Component.literal("Snail skin upload failed (missing data).").withStyle(ChatFormatting.RED));
            return;
         }
         combined.writeBytes(part);
      }

      byte[] raw = combined.toByteArray();
      if (raw.length > MAX_BYTES) {
         p.sendSystemMessage(Component.literal("That skin is too large (max 64KB).").withStyle(ChatFormatting.RED));
         return;
      }

      byte[] reencoded = reencode(raw);
      if (reencoded == null) {
         p.sendSystemMessage(Component.literal("That file isn't a valid PNG, or its size doesn't match the snail's default texture.").withStyle(ChatFormatting.RED));
         return;
      }

      MinecraftServer server = p.level().getServer();
      try {
         Path target = requireApproval() ? pendingFile(server, p.getUUID()) : approvedFile(server, p.getUUID());
         Files.write(target, reencoded);
      } catch (IOException e) {
         DeathDimension.LOGGER.warn("Could not save uploaded snail skin for {}", p.getGameProfile().name(), e);
         return;
      }

      LAST_UPLOAD.put(p.getUUID(), now);

      if (requireApproval()) {
         p.sendSystemMessage(Component.literal("Your snail skin was uploaded and is awaiting approval.").withStyle(ChatFormatting.YELLOW));
         notifyOps(server, p);
      } else {
         p.sendSystemMessage(Component.literal("Your snail skin is live.").withStyle(ChatFormatting.GREEN));
         pushApprovedSkin(server, p.getUUID());
      }
   }

   /** Decodes, validates dimensions against the bundled default texture, and re-encodes to a canonical PNG. */
   private static byte[] reencode(byte[] raw) {
      try {
         java.awt.image.BufferedImage img = ImageIO.read(new ByteArrayInputStream(raw));
         if (img == null) {
            return null;
         }

         java.awt.image.BufferedImage def = ImageIO.read(
            SnailSkins.class.getResourceAsStream("/assets/pecolife/textures/entity/snail/default.png")
         );
         if (def != null && (img.getWidth() != def.getWidth() || img.getHeight() != def.getHeight())) {
            return null;
         }

         ByteArrayOutputStream out = new ByteArrayOutputStream();
         ImageIO.write(img, "png", out);
         return out.toByteArray();
      } catch (Exception e) {
         return null;
      }
   }

   // ---------------------------------------------------------------- distribution

   /** Custom snail shape, kept only on the server: config/pecolife/snail_models/<username or uuid>.json. */
   private static void sendModel(ServerPlayer to, UUID owner) {
      MinecraftServer server = to.level().getServer();
      Path dir = FabricLoader.getInstance().getConfigDir().resolve("pecolife").resolve("snail_models");
      String json = "";
      try {
         Files.createDirectories(dir);
         java.util.List<String> names = new java.util.ArrayList<>();
         names.add(owner + ".json");
         ServerPlayer online = server.getPlayerList().getPlayer(owner);
         if (online != null) {
            names.add(online.getGameProfile().name() + ".json");
         }
         try (java.util.stream.Stream<Path> files = Files.list(dir)) {
            for (Path f : (Iterable<Path>) files::iterator) {
               String fn = f.getFileName().toString();
               for (String want : names) {
                  if (fn.equalsIgnoreCase(want) && Files.isRegularFile(f) && Files.size(f) <= 60000) {
                     json = Files.readString(f);
                  }
               }
            }
         }
      } catch (IOException ignored) {
      }
      ServerPlayNetworking.send(to, new Net.SnailModelData(owner, json.isEmpty() ? "" : hash(json.getBytes(java.nio.charset.StandardCharsets.UTF_8)), json));
   }

   private static void replyWithSkin(ServerPlayer requester, UUID owner) {
      MinecraftServer server = requester.level().getServer();
      sendModel(requester, owner);
      Path approved = skinFor(server, owner);
      if (approved == null) {
         ServerPlayNetworking.send(requester, new Net.SnailSkinData(owner, "", new byte[0]));
         return;
      }

      try {
         byte[] data = Files.readAllBytes(approved);
         ServerPlayNetworking.send(requester, new Net.SnailSkinData(owner, hash(data), data));
      } catch (IOException e) {
         ServerPlayNetworking.send(requester, new Net.SnailSkinData(owner, "", new byte[0]));
      }
   }

   private static void pushApprovedSkin(MinecraftServer server, UUID owner) {
      Path approved = skinFor(server, owner);
      if (approved == null) {
         return;
      }

      try {
         byte[] data = Files.readAllBytes(approved);
         String h = hash(data);
         Net.SnailSkinData packet = new Net.SnailSkinData(owner, h, data);
         for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            ServerPlayNetworking.send(p, packet);
         }
      } catch (IOException ignored) {
      }
   }

   // ---------------------------------------------------------------- approval workflow

   private static void notifyOps(MinecraftServer server, ServerPlayer uploader) {
      String idStr = uploader.getStringUUID();
      MutableComponent msg = Component.literal("[Snail skin] " + uploader.getGameProfile().name() + " uploaded a skin ")
         .append(button("Preview", ChatFormatting.AQUA, "/peco snail skin preview " + idStr))
         .append(Component.literal(" "))
         .append(button("Approve", ChatFormatting.GREEN, "/peco snail skin approve " + idStr))
         .append(Component.literal(" "))
         .append(button("Deny", ChatFormatting.RED, "/peco snail skin deny " + idStr));

      for (ServerPlayer op : server.getPlayerList().getPlayers()) {
         if (Commands.hasPermission(Commands.LEVEL_GAMEMASTERS).test(op.createCommandSourceStack())) {
            op.sendSystemMessage(msg);
         }
      }
   }

   private static MutableComponent button(String label, ChatFormatting color, String command) {
      return Component.literal("[" + label + "]").withStyle(s -> s.withColor(color).withBold(true).withClickEvent(new RunCommand(command)));
   }

   private static int approve(CommandSourceStack src, UUID target) {
      MinecraftServer server = src.getServer();
      Path pending = pendingFile(server, target);
      if (!Files.exists(pending)) {
         src.sendFailure(Component.literal("No pending skin for that player."));
         return 0;
      }

      try {
         Files.copy(pending, approvedFile(server, target), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
         Files.delete(pending);
      } catch (IOException e) {
         src.sendFailure(Component.literal("Could not approve that skin."));
         return 0;
      }

      pushApprovedSkin(server, target);
      ServerPlayer owner = server.getPlayerList().getPlayer(target);
      if (owner != null) {
         owner.sendSystemMessage(Component.literal("Your snail skin was approved.").withStyle(ChatFormatting.GREEN));
      }
      src.sendSuccess(() -> Component.literal("Approved."), true);
      return 1;
   }

   private static int deny(CommandSourceStack src, UUID target) {
      MinecraftServer server = src.getServer();
      Path pending = pendingFile(server, target);
      if (!Files.exists(pending)) {
         src.sendFailure(Component.literal("No pending skin for that player."));
         return 0;
      }

      try {
         Files.delete(pending);
      } catch (IOException ignored) {
      }

      ServerPlayer owner = server.getPlayerList().getPlayer(target);
      if (owner != null) {
         owner.sendSystemMessage(Component.literal("Your snail skin was denied.").withStyle(ChatFormatting.RED));
      }
      src.sendSuccess(() -> Component.literal("Denied."), true);
      return 1;
   }

   private static int preview(CommandSourceStack src, UUID target) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
      MinecraftServer server = src.getServer();
      Path pending = pendingFile(server, target);
      if (!Files.exists(pending)) {
         src.sendFailure(Component.literal("No pending skin for that player."));
         return 0;
      }

      try {
         byte[] data = Files.readAllBytes(pending);
         ServerPlayer op = src.getPlayerOrException();
         ServerPlayNetworking.send(op, new Net.SnailSkinData(target, "preview-" + hash(data), data));
         PREVIEWING.put(op.getUUID(), target);
         PREVIEW_TICKS_LEFT.put(op.getUUID(), 1200);
         src.sendSuccess(() -> Component.literal("Previewing for 60s (local only)."), false);
      } catch (IOException e) {
         src.sendFailure(Component.literal("Could not load that skin."));
         return 0;
      }

      return 1;
   }

   private static int reset(CommandSourceStack src) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
      ServerPlayer p = src.getPlayerOrException();
      MinecraftServer server = src.getServer();
      try {
         Files.deleteIfExists(approvedFile(server, p.getUUID()));
         Files.deleteIfExists(pendingFile(server, p.getUUID()));
      } catch (IOException ignored) {
      }

      ServerPlayNetworking.send(p, new Net.SnailSkinData(p.getUUID(), "", new byte[0]));
      for (ServerPlayer other : server.getPlayerList().getPlayers()) {
         ServerPlayNetworking.send(other, new Net.SnailSkinData(p.getUUID(), "", new byte[0]));
      }
      src.sendSuccess(() -> Component.literal("Your snail skin was reset to default."), false);
      return 1;
   }

   private static int removeFor(CommandSourceStack src, ServerPlayer target) {
      MinecraftServer server = src.getServer();
      try {
         Files.deleteIfExists(approvedFile(server, target.getUUID()));
         Files.deleteIfExists(pendingFile(server, target.getUUID()));
      } catch (IOException ignored) {
      }

      for (ServerPlayer other : server.getPlayerList().getPlayers()) {
         ServerPlayNetworking.send(other, new Net.SnailSkinData(target.getUUID(), "", new byte[0]));
      }
      src.sendSuccess(() -> Component.literal("Removed " + target.getName().getString() + "'s snail skin."), true);
      return 1;
   }

   private static int listPending(CommandSourceStack src) {
      MinecraftServer server = src.getServer();
      Path dir = skinDir(server, "pending");
      try (var stream = Files.list(dir)) {
         var files = stream.filter(f -> f.toString().endsWith(".png")).toList();
         if (files.isEmpty()) {
            src.sendSuccess(() -> Component.literal("No pending snail skins."), false);
            return 1;
         }

         for (Path f : files) {
            String name = f.getFileName().toString();
            String idStr = name.substring(0, name.length() - 4);
            UUID id;
            try {
               id = UUID.fromString(idStr);
            } catch (IllegalArgumentException e) {
               continue;
            }

            ServerPlayer owner = server.getPlayerList().getPlayer(id);
            String label = owner != null ? owner.getGameProfile().name() : idStr;
            src.sendSuccess(
               () -> Component.literal("- " + label + " ")
                  .append(button("Preview", ChatFormatting.AQUA, "/peco snail skin preview " + idStr))
                  .append(Component.literal(" "))
                  .append(button("Approve", ChatFormatting.GREEN, "/peco snail skin approve " + idStr))
                  .append(Component.literal(" "))
                  .append(button("Deny", ChatFormatting.RED, "/peco snail skin deny " + idStr)),
               false
            );
         }
      } catch (IOException e) {
         src.sendFailure(Component.literal("Could not list pending skins."));
      }

      return 1;
   }

   // ---------------------------------------------------------------- commands

   static LiteralArgumentBuilder<CommandSourceStack> commands() {
      return Commands.literal("skin")
         .then(Commands.literal("reset").executes(c -> reset(c.getSource())))
         .then(
            Commands.literal("remove")
               .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
               .then(Commands.argument("player", EntityArgument.player()).executes(c -> removeFor(c.getSource(), EntityArgument.getPlayer(c, "player"))))
         )
         .then(Commands.literal("pending").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)).executes(c -> listPending(c.getSource())))
         .then(
            Commands.literal("approve")
               .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
               .then(Commands.argument("uuid", StringArgumentType.word()).executes(c -> approve(c.getSource(), UUID.fromString(StringArgumentType.getString(c, "uuid")))))
         )
         .then(
            Commands.literal("deny")
               .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
               .then(Commands.argument("uuid", StringArgumentType.word()).executes(c -> deny(c.getSource(), UUID.fromString(StringArgumentType.getString(c, "uuid")))))
         )
         .then(
            Commands.literal("preview")
               .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
               .then(Commands.argument("uuid", StringArgumentType.word()).executes(c -> preview(c.getSource(), UUID.fromString(StringArgumentType.getString(c, "uuid")))))
         );
   }

   private static final class Upload {
      final int uploadId;
      final byte[][] chunks;
      int received;

      Upload(int uploadId, int total) {
         this.uploadId = uploadId;
         this.chunks = new byte[total][];
      }
   }
}
