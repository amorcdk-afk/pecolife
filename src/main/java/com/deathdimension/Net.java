package com.deathdimension;

import com.deathdimension.power.Power;
import com.deathdimension.power.Powers;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;

public final class Net {
   private Net() {
   }

   public static void register() {
      PayloadTypeRegistry.serverboundPlay().register(Net.PowerKey.TYPE, Net.PowerKey.CODEC);
      PayloadTypeRegistry.clientboundPlay().register(Net.FlagSync.TYPE, Net.FlagSync.CODEC);
      PayloadTypeRegistry.clientboundPlay().register(Net.OwnedPowers.TYPE, Net.OwnedPowers.CODEC);
      PayloadTypeRegistry.clientboundPlay().register(Net.PowerSync.TYPE, Net.PowerSync.CODEC);
      PayloadTypeRegistry.clientboundPlay().register(Net.SprintBlock.TYPE, Net.SprintBlock.CODEC);
      PayloadTypeRegistry.clientboundPlay().register(Net.Healths.TYPE, Net.Healths.CODEC);
      PayloadTypeRegistry.clientboundPlay().register(Net.LoreMessage.TYPE, Net.LoreMessage.CODEC);
      PayloadTypeRegistry.clientboundPlay().register(Net.Capped.TYPE, Net.Capped.CODEC);
      PayloadTypeRegistry.serverboundPlay().register(Net.TetherOpen.TYPE, Net.TetherOpen.CODEC);
      PayloadTypeRegistry.clientboundPlay().register(Net.TetherList.TYPE, Net.TetherList.CODEC);
      PayloadTypeRegistry.serverboundPlay().register(Net.TetherPick.TYPE, Net.TetherPick.CODEC);
      PayloadTypeRegistry.clientboundPlay().register(Net.TaskRewardOptions.TYPE, Net.TaskRewardOptions.CODEC);
      PayloadTypeRegistry.serverboundPlay().register(Net.TaskRewardPick.TYPE, Net.TaskRewardPick.CODEC);
      PayloadTypeRegistry.clientboundPlay().register(Net.FogSync.TYPE, Net.FogSync.CODEC);
      PayloadTypeRegistry.clientboundPlay().register(Net.WindSync.TYPE, Net.WindSync.CODEC);
      PayloadTypeRegistry.clientboundPlay().register(Net.CartoonSync.TYPE, Net.CartoonSync.CODEC);
      PayloadTypeRegistry.clientboundPlay().register(Net.GalleryLock.TYPE, Net.GalleryLock.CODEC);
      PayloadTypeRegistry.clientboundPlay().register(Net.Squash.TYPE, Net.Squash.CODEC);
      PayloadTypeRegistry.serverboundPlay().register(Net.SkinUpload.TYPE, Net.SkinUpload.CODEC);
      PayloadTypeRegistry.clientboundPlay().register(Net.SkinShow.TYPE, Net.SkinShow.CODEC);
      PayloadTypeRegistry.serverboundPlay().register(Net.SnailSkinChunk.TYPE, Net.SnailSkinChunk.CODEC);
      PayloadTypeRegistry.serverboundPlay().register(Net.SnailSkinRequest.TYPE, Net.SnailSkinRequest.CODEC);
      PayloadTypeRegistry.clientboundPlay().register(Net.SnailSkinData.TYPE, Net.SnailSkinData.CODEC);
      PayloadTypeRegistry.clientboundPlay().register(Net.SnailModelData.TYPE, Net.SnailModelData.CODEC);
      PayloadTypeRegistry.clientboundPlay().register(Net.SnailWarn.TYPE, Net.SnailWarn.CODEC);
      PayloadTypeRegistry.clientboundPlay().register(Net.LivesSync.TYPE, Net.LivesSync.CODEC);
      PayloadTypeRegistry.clientboundPlay().register(Net.CrownSync.TYPE, Net.CrownSync.CODEC);
      PayloadTypeRegistry.clientboundPlay().register(Net.SessionTime.TYPE, Net.SessionTime.CODEC);
      PayloadTypeRegistry.serverboundPlay().register(Net.OpenMenu.TYPE, Net.OpenMenu.CODEC);
      PayloadTypeRegistry.clientboundPlay().register(Net.PerkList.TYPE, Net.PerkList.CODEC);
      PayloadTypeRegistry.clientboundPlay().register(Net.SeasonSync.TYPE, Net.SeasonSync.CODEC);
      ServerPlayNetworking.registerGlobalReceiver(Net.OpenMenu.TYPE, (payload, ctx) -> ServerPlayNetworking.send(ctx.player(), build(ctx.player())));
      PayloadTypeRegistry.serverboundPlay().register(Net.AdminOpen.TYPE, Net.AdminOpen.CODEC);
      PayloadTypeRegistry.clientboundPlay().register(Net.AdminSnapshot.TYPE, Net.AdminSnapshot.CODEC);
      PayloadTypeRegistry.serverboundPlay().register(Net.AdminApply.TYPE, Net.AdminApply.CODEC);
      PayloadTypeRegistry.serverboundPlay().register(Net.AdminSavePreset.TYPE, Net.AdminSavePreset.CODEC);
      PayloadTypeRegistry.clientboundPlay().register(Net.AdminResult.TYPE, Net.AdminResult.CODEC);
      PayloadTypeRegistry.serverboundPlay().register(Net.AdminWildcardNext.TYPE, Net.AdminWildcardNext.CODEC);
      PayloadTypeRegistry.serverboundPlay().register(Net.AdminWildcardNow.TYPE, Net.AdminWildcardNow.CODEC);
      PayloadTypeRegistry.serverboundPlay().register(Net.AdminPlayerQuery.TYPE, Net.AdminPlayerQuery.CODEC);
      PayloadTypeRegistry.clientboundPlay().register(Net.AdminPlayerState.TYPE, Net.AdminPlayerState.CODEC);
      PayloadTypeRegistry.serverboundPlay().register(Net.AdminPowerAction.TYPE, Net.AdminPowerAction.CODEC);
      PayloadTypeRegistry.serverboundPlay().register(Net.AdminPowerPlan.TYPE, Net.AdminPowerPlan.CODEC);
      PayloadTypeRegistry.serverboundPlay().register(Net.AdminTaskAction.TYPE, Net.AdminTaskAction.CODEC);
      PayloadTypeRegistry.serverboundPlay().register(Net.AdminTaskPlan.TYPE, Net.AdminTaskPlan.CODEC);
      PayloadTypeRegistry.serverboundPlay().register(Net.AdminLoadPreset.TYPE, Net.AdminLoadPreset.CODEC);
      PayloadTypeRegistry.clientboundPlay().register(Net.AdminPresetBody.TYPE, Net.AdminPresetBody.CODEC);
      PayloadTypeRegistry.serverboundPlay().register(Net.AdminDeletePreset.TYPE, Net.AdminDeletePreset.CODEC);
      PayloadTypeRegistry.serverboundPlay().register(Net.AdminDuplicatePreset.TYPE, Net.AdminDuplicatePreset.CODEC);
   }

   private static String itemId(Item item) {
      return BuiltInRegistries.ITEM.getKey(item).toString();
   }

   private static void writeStrings(RegistryFriendlyByteBuf buf, List<String> list) {
      buf.writeVarInt(list.size());

      for (String s : list) {
         buf.writeUtf(s);
      }
   }

   private static List<String> readStrings(RegistryFriendlyByteBuf buf) {
      int n = buf.readVarInt();
      List<String> l = new ArrayList<>();

      for (int i = 0; i < n; i++) {
         l.add(buf.readUtf());
      }

      return l;
   }

   private static void writeInts(RegistryFriendlyByteBuf buf, List<Integer> list) {
      buf.writeVarInt(list.size());

      for (int i : list) {
         buf.writeVarInt(i);
      }
   }

   private static List<Integer> readInts(RegistryFriendlyByteBuf buf) {
      int n = buf.readVarInt();
      List<Integer> l = new ArrayList<>();

      for (int i = 0; i < n; i++) {
         l.add(buf.readVarInt());
      }

      return l;
   }

   private static void writeDraft(
      RegistryFriendlyByteBuf buf,
      int lives,
      List<String> features,
      List<String> powers,
      List<String> weightIds,
      List<Integer> weightVals,
      List<String> wildcardPairs,
      List<String> tasks
   ) {
      buf.writeVarInt(lives);
      writeStrings(buf, features);
      writeStrings(buf, powers);
      writeStrings(buf, weightIds);
      writeInts(buf, weightVals);
      writeStrings(buf, wildcardPairs);
      writeStrings(buf, tasks);
   }

   private static Net.Draft readDraft(RegistryFriendlyByteBuf buf) {
      return new Net.Draft(
         buf.readVarInt(), readStrings(buf), readStrings(buf), readStrings(buf), readInts(buf), readStrings(buf), readStrings(buf)
      );
   }

   private record Draft(
      int lives, List<String> features, List<String> powers, List<String> weightIds, List<Integer> weightVals, List<String> wildcardPairs, List<String> tasks
   ) {
   }

   private static Net.PerkList build(ServerPlayer p) {
      List<Net.Entry> list = new ArrayList<>();

      for (Upgrade u : Upgrade.ALL) {
         long count = Math.round(u.current(p) / u.amount());
         if (count > 0L) {
            list.add(new Net.Entry(u.name() + " x" + count, u.description() + " each", itemId(u.icon())));
         }
      }

      for (Buff b : Buff.ALL) {
         int lvl = Buff.level(p, b.key());
         if (lvl > 0) {
            list.add(new Net.Entry(b.name() + (b.maxLevel() > 1 ? " " + (lvl == 1 ? "I" : "II") : ""), b.description(), itemId(b.icon())));
         }
      }

      for (Power pw : Powers.ALL) {
         int lvl = pw.level(p);
         if (lvl > 0) {
            list.add(new Net.Entry(pw.name() + (pw.maxLevel() > 1 ? " " + (lvl == 1 ? "I" : "II") : ""), pw.description(), itemId(pw.icon())));
         }
      }

      for (Ability a : Ability.ALL) {
         if (Ability.has(p, a.key())) {
            list.add(new Net.Entry(a.name(), a.description(), itemId(a.icon())));
         }
      }

      return new Net.PerkList(Lives.get(p), list);
   }

   public record Capped(int[] left, int[] max) implements CustomPacketPayload {
      public static final Type<Net.Capped> TYPE = new Type(DeathDimension.id("capped"));
      public static final StreamCodec<RegistryFriendlyByteBuf, Net.Capped> CODEC = CustomPacketPayload.codec((p, buf) -> {
         buf.writeVarInt(p.left.length);

         for (int v : p.left) {
            buf.writeVarInt(v);
         }

         for (int v : p.max) {
            buf.writeVarInt(v);
         }
      }, buf -> {
         int n = buf.readVarInt();
         int[] l = new int[n];
         int[] m = new int[n];

         for (int i = 0; i < n; i++) {
            l[i] = buf.readVarInt();
         }

         for (int i = 0; i < n; i++) {
            m[i] = buf.readVarInt();
         }

         return new Net.Capped(l, m);
      });

      public Type<? extends CustomPacketPayload> type() {
         return TYPE;
      }
   }

   public record CartoonSync(boolean on) implements CustomPacketPayload {
      public static final Type<Net.CartoonSync> TYPE = new Type(DeathDimension.id("cartoon_sync"));
      public static final StreamCodec<RegistryFriendlyByteBuf, Net.CartoonSync> CODEC = CustomPacketPayload.codec(
         (p, buf) -> buf.writeBoolean(p.on), buf -> new Net.CartoonSync(buf.readBoolean())
      );

      public Type<? extends CustomPacketPayload> type() {
         return TYPE;
      }
   }

   public record Entry(String label, String description, String itemId) {
   }

   public record FlagSync(UUID player, int flags) implements CustomPacketPayload {
      public static final Type<Net.FlagSync> TYPE = new Type(DeathDimension.id("flag_sync"));
      public static final StreamCodec<RegistryFriendlyByteBuf, Net.FlagSync> CODEC = CustomPacketPayload.codec((p, buf) -> {
         buf.writeUUID(p.player);
         buf.writeVarInt(p.flags);
      }, buf -> new Net.FlagSync(buf.readUUID(), buf.readVarInt()));

      public Type<? extends CustomPacketPayload> type() {
         return TYPE;
      }
   }

   public record FogSync(float y, boolean on) implements CustomPacketPayload {
      public static final Type<Net.FogSync> TYPE = new Type(DeathDimension.id("fog_sync"));
      public static final StreamCodec<RegistryFriendlyByteBuf, Net.FogSync> CODEC = CustomPacketPayload.codec((p, buf) -> {
         buf.writeFloat(p.y);
         buf.writeBoolean(p.on);
      }, buf -> new Net.FogSync(buf.readFloat(), buf.readBoolean()));

      public Type<? extends CustomPacketPayload> type() {
         return TYPE;
      }
   }

   public record GalleryLock(boolean on) implements CustomPacketPayload {
      public static final Type<Net.GalleryLock> TYPE = new Type(DeathDimension.id("gallery_lock"));
      public static final StreamCodec<RegistryFriendlyByteBuf, Net.GalleryLock> CODEC = CustomPacketPayload.codec(
         (p, buf) -> buf.writeBoolean(p.on), buf -> new Net.GalleryLock(buf.readBoolean())
      );

      public Type<? extends CustomPacketPayload> type() {
         return TYPE;
      }
   }

   public record Health(UUID player, float health, float max) {
   }

   public record Healths(List<Net.Health> list) implements CustomPacketPayload {
      public static final Type<Net.Healths> TYPE = new Type(DeathDimension.id("healths"));
      public static final StreamCodec<RegistryFriendlyByteBuf, Net.Healths> CODEC = CustomPacketPayload.codec((p, buf) -> {
         buf.writeVarInt(p.list.size());

         for (Net.Health h : p.list) {
            buf.writeUUID(h.player);
            buf.writeFloat(h.health);
            buf.writeFloat(h.max);
         }
      }, buf -> {
         int n = buf.readVarInt();
         List<Net.Health> l = new ArrayList<>();

         for (int i = 0; i < n; i++) {
            l.add(new Net.Health(buf.readUUID(), buf.readFloat(), buf.readFloat()));
         }

         return new Net.Healths(l);
      });

      public Type<? extends CustomPacketPayload> type() {
         return TYPE;
      }
   }

   /** All winner crowns: player uuid -> 1 (cracked, trapped/denied) or 2 (whole, freed). */
   public record CrownSync(java.util.Map<UUID, Integer> crowns) implements CustomPacketPayload {
      public static final Type<Net.CrownSync> TYPE = new Type(DeathDimension.id("crown_sync"));
      public static final StreamCodec<RegistryFriendlyByteBuf, Net.CrownSync> CODEC = CustomPacketPayload.codec((p, buf) -> {
         buf.writeVarInt(p.crowns.size());
         for (java.util.Map.Entry<UUID, Integer> e : p.crowns.entrySet()) {
            buf.writeUUID(e.getKey());
            buf.writeByte(e.getValue());
         }
      }, buf -> {
         int n = buf.readVarInt();
         java.util.Map<UUID, Integer> m = new java.util.HashMap<>();
         for (int i = 0; i < n; i++) {
            UUID id = buf.readUUID();
            m.put(id, (int)buf.readByte());
         }
         return new Net.CrownSync(m);
      });

      public Type<? extends CustomPacketPayload> type() {
         return TYPE;
      }
   }

   public record LivesSync(int lives) implements CustomPacketPayload {
      public static final Type<Net.LivesSync> TYPE = new Type(DeathDimension.id("lives_sync"));
      public static final StreamCodec<RegistryFriendlyByteBuf, Net.LivesSync> CODEC = CustomPacketPayload.codec(
         (p, buf) -> buf.writeVarInt(p.lives), buf -> new Net.LivesSync(buf.readVarInt())
      );

      public Type<? extends CustomPacketPayload> type() {
         return TYPE;
      }
   }

   public record LoreMessage(Component text, int ticks) implements CustomPacketPayload {
      public static final Type<Net.LoreMessage> TYPE = new Type(DeathDimension.id("lore_message"));
      public static final StreamCodec<RegistryFriendlyByteBuf, Net.LoreMessage> CODEC = StreamCodec.composite(
         ComponentSerialization.TRUSTED_STREAM_CODEC, Net.LoreMessage::text, ByteBufCodecs.VAR_INT, Net.LoreMessage::ticks, Net.LoreMessage::new
      );

      public Type<? extends CustomPacketPayload> type() {
         return TYPE;
      }
   }

   public record OpenMenu() implements CustomPacketPayload {
      public static final Type<Net.OpenMenu> TYPE = new Type(DeathDimension.id("open_menu"));
      public static final StreamCodec<RegistryFriendlyByteBuf, Net.OpenMenu> CODEC = StreamCodec.unit(new Net.OpenMenu());

      public Type<? extends CustomPacketPayload> type() {
         return TYPE;
      }
   }

   public record OwnedPowers(List<String> ids) implements CustomPacketPayload {
      public static final Type<Net.OwnedPowers> TYPE = new Type(DeathDimension.id("owned_powers"));
      public static final StreamCodec<RegistryFriendlyByteBuf, Net.OwnedPowers> CODEC = CustomPacketPayload.codec((p, buf) -> {
         buf.writeVarInt(p.ids.size());

         for (String id : p.ids) {
            buf.writeUtf(id);
         }
      }, buf -> {
         int n = buf.readVarInt();
         List<String> l = new ArrayList<>();

         for (int i = 0; i < n; i++) {
            l.add(buf.readUtf());
         }

         return new Net.OwnedPowers(l);
      });

      public Type<? extends CustomPacketPayload> type() {
         return TYPE;
      }
   }

   public record SeasonSync(java.util.Set<String> features, java.util.Set<String> powers) implements CustomPacketPayload {
      public static final Type<Net.SeasonSync> TYPE = new Type(DeathDimension.id("season_sync"));
      public static final StreamCodec<RegistryFriendlyByteBuf, Net.SeasonSync> CODEC = CustomPacketPayload.codec((p, buf) -> {
         buf.writeVarInt(p.features.size());

         for (String id : p.features) {
            buf.writeUtf(id);
         }

         buf.writeVarInt(p.powers.size());

         for (String id : p.powers) {
            buf.writeUtf(id);
         }
      }, buf -> {
         int nf = buf.readVarInt();
         java.util.Set<String> features = new java.util.LinkedHashSet<>();

         for (int i = 0; i < nf; i++) {
            features.add(buf.readUtf());
         }

         int np = buf.readVarInt();
         java.util.Set<String> powers = new java.util.LinkedHashSet<>();

         for (int i = 0; i < np; i++) {
            powers.add(buf.readUtf());
         }

         return new Net.SeasonSync(features, powers);
      });

      public Type<? extends CustomPacketPayload> type() {
         return TYPE;
      }
   }

   public record PerkList(int lives, List<Net.Entry> entries) implements CustomPacketPayload {
      public static final Type<Net.PerkList> TYPE = new Type(DeathDimension.id("perk_list"));
      public static final StreamCodec<RegistryFriendlyByteBuf, Net.PerkList> CODEC = CustomPacketPayload.codec((p, buf) -> {
         buf.writeVarInt(p.lives);
         buf.writeVarInt(p.entries.size());

         for (Net.Entry e : p.entries) {
            buf.writeUtf(e.label);
            buf.writeUtf(e.description);
            buf.writeUtf(e.itemId);
         }
      }, buf -> {
         int lives = buf.readVarInt();
         int n = buf.readVarInt();
         List<Net.Entry> list = new ArrayList<>();

         for (int i = 0; i < n; i++) {
            list.add(new Net.Entry(buf.readUtf(), buf.readUtf(), buf.readUtf()));
         }

         return new Net.PerkList(lives, list);
      });

      public Type<? extends CustomPacketPayload> type() {
         return TYPE;
      }
   }

   public record PowerKey(int key, boolean down) implements CustomPacketPayload {
      public static final Type<Net.PowerKey> TYPE = new Type(DeathDimension.id("power_key"));
      public static final StreamCodec<RegistryFriendlyByteBuf, Net.PowerKey> CODEC = CustomPacketPayload.codec((p, buf) -> {
         buf.writeVarInt(p.key);
         buf.writeBoolean(p.down);
      }, buf -> new Net.PowerKey(buf.readVarInt(), buf.readBoolean()));

      public Type<? extends CustomPacketPayload> type() {
         return TYPE;
      }
   }

   public record PowerSync(UUID player, List<String> ids, List<Integer> levels, Map<String, Integer> state) implements CustomPacketPayload {
      public static final Type<Net.PowerSync> TYPE = new Type(DeathDimension.id("power_sync"));
      public static final StreamCodec<RegistryFriendlyByteBuf, Net.PowerSync> CODEC = CustomPacketPayload.codec((p, buf) -> {
         buf.writeUUID(p.player);
         buf.writeVarInt(p.ids.size());

         for (int i = 0; i < p.ids.size(); i++) {
            buf.writeUtf(p.ids.get(i));
            buf.writeVarInt(p.levels.get(i));
         }

         buf.writeVarInt(p.state.size());

         for (Map.Entry<String, Integer> e : p.state.entrySet()) {
            buf.writeUtf(e.getKey());
            buf.writeVarInt(e.getValue());
         }
      }, buf -> {
         UUID id = buf.readUUID();
         int n = buf.readVarInt();
         List<String> ids = new ArrayList<>();
         List<Integer> levels = new ArrayList<>();

         for (int i = 0; i < n; i++) {
            ids.add(buf.readUtf());
            levels.add(buf.readVarInt());
         }

         int m = buf.readVarInt();
         Map<String, Integer> state = new TreeMap<>();

         for (int i = 0; i < m; i++) {
            state.put(buf.readUtf(), buf.readVarInt());
         }

         return new Net.PowerSync(id, ids, levels, state);
      });

      public Type<? extends CustomPacketPayload> type() {
         return TYPE;
      }
   }

   public record SessionTime(int seconds) implements CustomPacketPayload {
      public static final Type<Net.SessionTime> TYPE = new Type(DeathDimension.id("session_time"));
      public static final StreamCodec<RegistryFriendlyByteBuf, Net.SessionTime> CODEC = CustomPacketPayload.codec(
         (p, buf) -> buf.writeInt(p.seconds), buf -> new Net.SessionTime(buf.readInt())
      );

      public Type<? extends CustomPacketPayload> type() {
         return TYPE;
      }
   }

   public record SkinShow(UUID player, byte[] png) implements CustomPacketPayload {
      public static final Type<Net.SkinShow> TYPE = new Type(DeathDimension.id("skin_show"));
      public static final StreamCodec<RegistryFriendlyByteBuf, Net.SkinShow> CODEC = CustomPacketPayload.codec((p, buf) -> {
         buf.writeUUID(p.player);
         buf.writeByteArray(p.png);
      }, buf -> new Net.SkinShow(buf.readUUID(), buf.readByteArray(30000)));

      public Type<? extends CustomPacketPayload> type() {
         return TYPE;
      }
   }

   public record SkinUpload(byte[] png) implements CustomPacketPayload {
      public static final Type<Net.SkinUpload> TYPE = new Type(DeathDimension.id("skin_upload"));
      public static final StreamCodec<RegistryFriendlyByteBuf, Net.SkinUpload> CODEC = CustomPacketPayload.codec(
         (p, buf) -> buf.writeByteArray(p.png), buf -> new Net.SkinUpload(buf.readByteArray(30000))
      );

      public Type<? extends CustomPacketPayload> type() {
         return TYPE;
      }
   }

   /** One chunk of an uploaded snail skin PNG. {@code total}/{@code index} let the server reassemble out-of-order delivery. */
   public record SnailSkinChunk(int uploadId, int index, int total, byte[] data) implements CustomPacketPayload {
      public static final int CHUNK_BYTES = 8000;
      public static final Type<Net.SnailSkinChunk> TYPE = new Type(DeathDimension.id("snail_skin_chunk"));
      public static final StreamCodec<RegistryFriendlyByteBuf, Net.SnailSkinChunk> CODEC = CustomPacketPayload.codec((p, buf) -> {
         buf.writeVarInt(p.uploadId);
         buf.writeVarInt(p.index);
         buf.writeVarInt(p.total);
         buf.writeByteArray(p.data);
      }, buf -> new Net.SnailSkinChunk(buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readByteArray(Net.SnailSkinChunk.CHUNK_BYTES)));

      public Type<? extends CustomPacketPayload> type() {
         return TYPE;
      }
   }

   /** Client asking the server for a player's current approved snail skin (or "none" if it has none). */
   public record SnailSkinRequest(UUID player) implements CustomPacketPayload {
      public static final Type<Net.SnailSkinRequest> TYPE = new Type(DeathDimension.id("snail_skin_request"));
      public static final StreamCodec<RegistryFriendlyByteBuf, Net.SnailSkinRequest> CODEC = CustomPacketPayload.codec(
         (p, buf) -> buf.writeUUID(p.player), buf -> new Net.SnailSkinRequest(buf.readUUID())
      );

      public Type<? extends CustomPacketPayload> type() {
         return TYPE;
      }
   }

   /** Server's answer: a player's skin PNG + its content hash, or an empty png/hash meaning "use the default". */
   public record SnailSkinData(UUID player, String hash, byte[] png) implements CustomPacketPayload {
      public static final Type<Net.SnailSkinData> TYPE = new Type(DeathDimension.id("snail_skin_data"));
      public static final StreamCodec<RegistryFriendlyByteBuf, Net.SnailSkinData> CODEC = CustomPacketPayload.codec((p, buf) -> {
         buf.writeUUID(p.player);
         buf.writeUtf(p.hash);
         buf.writeByteArray(p.png);
      }, buf -> new Net.SnailSkinData(buf.readUUID(), buf.readUtf(), buf.readByteArray(70000)));

      public Type<? extends CustomPacketPayload> type() {
         return TYPE;
      }
   }

   /** A snail's custom model (Blockbench Bedrock .geo.json text), sent from the server's config folder. */
   public record SnailModelData(UUID player, String hash, String json) implements CustomPacketPayload {
      public static final Type<Net.SnailModelData> TYPE = new Type(DeathDimension.id("snail_model_data"));
      public static final StreamCodec<RegistryFriendlyByteBuf, Net.SnailModelData> CODEC = CustomPacketPayload.codec((p, buf) -> {
         buf.writeUUID(p.player);
         buf.writeUtf(p.hash);
         buf.writeUtf(p.json, 60000);
      }, buf -> new Net.SnailModelData(buf.readUUID(), buf.readUtf(), buf.readUtf(60000)));

      public Type<? extends CustomPacketPayload> type() {
         return TYPE;
      }
   }

   /** Owner-only proximity warning: heartbeat sound cue + the close-range vignette/action-bar toggle. */
   public record SnailWarn(boolean heartbeat, boolean vignette, String snailName) implements CustomPacketPayload {
      public static final Type<Net.SnailWarn> TYPE = new Type(DeathDimension.id("snail_warn"));
      public static final StreamCodec<RegistryFriendlyByteBuf, Net.SnailWarn> CODEC = CustomPacketPayload.codec((p, buf) -> {
         buf.writeBoolean(p.heartbeat);
         buf.writeBoolean(p.vignette);
         buf.writeUtf(p.snailName);
      }, buf -> new Net.SnailWarn(buf.readBoolean(), buf.readBoolean(), buf.readUtf()));

      public Type<? extends CustomPacketPayload> type() {
         return TYPE;
      }
   }

   public record SprintBlock(int ticks) implements CustomPacketPayload {
      public static final Type<Net.SprintBlock> TYPE = new Type(DeathDimension.id("sprint_block"));
      public static final StreamCodec<RegistryFriendlyByteBuf, Net.SprintBlock> CODEC = CustomPacketPayload.codec(
         (p, buf) -> buf.writeVarInt(p.ticks), buf -> new Net.SprintBlock(buf.readVarInt())
      );

      public Type<? extends CustomPacketPayload> type() {
         return TYPE;
      }
   }

   public record Squash(UUID player, int kind, int ticks) implements CustomPacketPayload {
      public static final Type<Net.Squash> TYPE = new Type(DeathDimension.id("squash"));
      public static final StreamCodec<RegistryFriendlyByteBuf, Net.Squash> CODEC = CustomPacketPayload.codec((p, buf) -> {
         buf.writeUUID(p.player);
         buf.writeVarInt(p.kind);
         buf.writeVarInt(p.ticks);
      }, buf -> new Net.Squash(buf.readUUID(), buf.readVarInt(), buf.readVarInt()));

      public Type<? extends CustomPacketPayload> type() {
         return TYPE;
      }
   }

   public record TetherList(List<Net.TetherTarget> list) implements CustomPacketPayload {
      public static final Type<Net.TetherList> TYPE = new Type(DeathDimension.id("tether_list"));
      public static final StreamCodec<RegistryFriendlyByteBuf, Net.TetherList> CODEC = CustomPacketPayload.codec((p, buf) -> {
         buf.writeVarInt(p.list.size());

         for (Net.TetherTarget t : p.list) {
            buf.writeUUID(t.id);
            buf.writeUtf(t.name);
         }
      }, buf -> {
         int n = buf.readVarInt();
         List<Net.TetherTarget> l = new ArrayList<>();

         for (int i = 0; i < n; i++) {
            l.add(new Net.TetherTarget(buf.readUUID(), buf.readUtf()));
         }

         return new Net.TetherList(l);
      });

      public Type<? extends CustomPacketPayload> type() {
         return TYPE;
      }
   }

   public record TetherOpen() implements CustomPacketPayload {
      public static final Type<Net.TetherOpen> TYPE = new Type(DeathDimension.id("tether_open"));
      public static final StreamCodec<RegistryFriendlyByteBuf, Net.TetherOpen> CODEC = CustomPacketPayload.codec((p, buf) -> {}, buf -> new Net.TetherOpen());

      public Type<? extends CustomPacketPayload> type() {
         return TYPE;
      }
   }

   public record TetherPick(UUID player) implements CustomPacketPayload {
      public static final Type<Net.TetherPick> TYPE = new Type(DeathDimension.id("tether_pick"));
      public static final StreamCodec<RegistryFriendlyByteBuf, Net.TetherPick> CODEC = CustomPacketPayload.codec(
         (p, buf) -> buf.writeUUID(p.player), buf -> new Net.TetherPick(buf.readUUID())
      );

      public Type<? extends CustomPacketPayload> type() {
         return TYPE;
      }
   }

   public record TetherTarget(UUID id, String name) {
   }

   public record TaskRewardOptions(List<Net.RewardOption> options) implements CustomPacketPayload {
      public static final Type<Net.TaskRewardOptions> TYPE = new Type(DeathDimension.id("task_reward_options"));
      public static final StreamCodec<RegistryFriendlyByteBuf, Net.TaskRewardOptions> CODEC = CustomPacketPayload.codec((p, buf) -> {
         buf.writeVarInt(p.options.size());

         for (Net.RewardOption o : p.options) {
            buf.writeUtf(o.key());
            buf.writeUtf(o.name());
            buf.writeUtf(o.description());
            buf.writeUtf(o.itemId());
            buf.writeVarInt(o.hearts());
         }
      }, buf -> {
         int n = buf.readVarInt();
         List<Net.RewardOption> l = new ArrayList<>();

         for (int i = 0; i < n; i++) {
            l.add(new Net.RewardOption(buf.readUtf(), buf.readUtf(), buf.readUtf(), buf.readUtf(), buf.readVarInt()));
         }

         return new Net.TaskRewardOptions(l);
      });

      public Type<? extends CustomPacketPayload> type() {
         return TYPE;
      }
   }

   public record TaskRewardPick(int index) implements CustomPacketPayload {
      public static final Type<Net.TaskRewardPick> TYPE = new Type(DeathDimension.id("task_reward_pick"));
      public static final StreamCodec<RegistryFriendlyByteBuf, Net.TaskRewardPick> CODEC = CustomPacketPayload.codec(
         (p, buf) -> buf.writeVarInt(p.index), buf -> new Net.TaskRewardPick(buf.readVarInt())
      );

      public Type<? extends CustomPacketPayload> type() {
         return TYPE;
      }
   }

   public record RewardOption(String key, String name, String description, String itemId, int hearts) {
   }

   public record WindSync(float angle, boolean on) implements CustomPacketPayload {
      public static final Type<Net.WindSync> TYPE = new Type(DeathDimension.id("wind_sync"));
      public static final StreamCodec<RegistryFriendlyByteBuf, Net.WindSync> CODEC = CustomPacketPayload.codec((p, buf) -> {
         buf.writeFloat(p.angle);
         buf.writeBoolean(p.on);
      }, buf -> new Net.WindSync(buf.readFloat(), buf.readBoolean()));

      public Type<? extends CustomPacketPayload> type() {
         return TYPE;
      }
   }

   // ---------------------------------------------------------------- admin GUI

   public record FeatureEntry(String id, String name, String description, boolean enabled, List<String> deps) {
   }

   public record PowerEntry(String id, String name, String description, String itemId, boolean enabled, int weight) {
   }

   public record WildcardEntry(String id, String pool, String name, String flavour, boolean enabled) {
   }

   public record TaskEntry(String id, String difficulty, String text, boolean friendsOnly, boolean enabled, List<String> itemIds) {
   }

   public record PresetEntry(String id, String name, boolean builtin, boolean active) {
   }

   public record AdminOpen() implements CustomPacketPayload {
      public static final Type<Net.AdminOpen> TYPE = new Type(DeathDimension.id("admin_open"));
      public static final StreamCodec<RegistryFriendlyByteBuf, Net.AdminOpen> CODEC = CustomPacketPayload.codec((p, buf) -> {
      }, buf -> new Net.AdminOpen());

      public Type<? extends CustomPacketPayload> type() {
         return TYPE;
      }
   }

   public record AdminSnapshot(
      List<Net.FeatureEntry> features,
      List<Net.PowerEntry> powers,
      List<Net.WildcardEntry> wildcards,
      List<Net.TaskEntry> tasks,
      List<Net.PresetEntry> presets,
      int startingLives,
      boolean sessionRunning,
      String activeWildcardId,
      boolean dealPending,
      String dealLabel,
      List<String> plannedWildcards,
      List<String> onlinePlayers
   ) implements CustomPacketPayload {
      public static final Type<Net.AdminSnapshot> TYPE = new Type(DeathDimension.id("admin_snapshot"));
      public static final StreamCodec<RegistryFriendlyByteBuf, Net.AdminSnapshot> CODEC = CustomPacketPayload.codec((p, buf) -> {
         buf.writeVarInt(p.features.size());

         for (Net.FeatureEntry e : p.features) {
            buf.writeUtf(e.id());
            buf.writeUtf(e.name());
            buf.writeUtf(e.description());
            buf.writeBoolean(e.enabled());
            writeStrings(buf, e.deps());
         }

         buf.writeVarInt(p.powers.size());

         for (Net.PowerEntry e : p.powers) {
            buf.writeUtf(e.id());
            buf.writeUtf(e.name());
            buf.writeUtf(e.description());
            buf.writeUtf(e.itemId());
            buf.writeBoolean(e.enabled());
            buf.writeVarInt(e.weight());
         }

         buf.writeVarInt(p.wildcards.size());

         for (Net.WildcardEntry e : p.wildcards) {
            buf.writeUtf(e.id());
            buf.writeUtf(e.pool());
            buf.writeUtf(e.name());
            buf.writeUtf(e.flavour());
            buf.writeBoolean(e.enabled());
         }

         buf.writeVarInt(p.tasks.size());

         for (Net.TaskEntry e : p.tasks) {
            buf.writeUtf(e.id());
            buf.writeUtf(e.difficulty());
            buf.writeUtf(e.text());
            buf.writeBoolean(e.friendsOnly());
            buf.writeBoolean(e.enabled());
            writeStrings(buf, e.itemIds());
         }

         buf.writeVarInt(p.presets.size());

         for (Net.PresetEntry e : p.presets) {
            buf.writeUtf(e.id());
            buf.writeUtf(e.name());
            buf.writeBoolean(e.builtin());
            buf.writeBoolean(e.active());
         }

         buf.writeVarInt(p.startingLives);
         buf.writeBoolean(p.sessionRunning);
         buf.writeUtf(p.activeWildcardId);
         buf.writeBoolean(p.dealPending);
         buf.writeUtf(p.dealLabel);
         writeStrings(buf, p.plannedWildcards);
         writeStrings(buf, p.onlinePlayers);
      }, buf -> {
         int nf = buf.readVarInt();
         List<Net.FeatureEntry> features = new ArrayList<>();

         for (int i = 0; i < nf; i++) {
            features.add(new Net.FeatureEntry(buf.readUtf(), buf.readUtf(), buf.readUtf(), buf.readBoolean(), readStrings(buf)));
         }

         int np = buf.readVarInt();
         List<Net.PowerEntry> powers = new ArrayList<>();

         for (int i = 0; i < np; i++) {
            powers.add(new Net.PowerEntry(buf.readUtf(), buf.readUtf(), buf.readUtf(), buf.readUtf(), buf.readBoolean(), buf.readVarInt()));
         }

         int nw = buf.readVarInt();
         List<Net.WildcardEntry> wildcards = new ArrayList<>();

         for (int i = 0; i < nw; i++) {
            wildcards.add(new Net.WildcardEntry(buf.readUtf(), buf.readUtf(), buf.readUtf(), buf.readUtf(), buf.readBoolean()));
         }

         int nt = buf.readVarInt();
         List<Net.TaskEntry> tasks = new ArrayList<>();

         for (int i = 0; i < nt; i++) {
            tasks.add(new Net.TaskEntry(buf.readUtf(), buf.readUtf(), buf.readUtf(), buf.readBoolean(), buf.readBoolean(), readStrings(buf)));
         }

         int npr = buf.readVarInt();
         List<Net.PresetEntry> presets = new ArrayList<>();

         for (int i = 0; i < npr; i++) {
            presets.add(new Net.PresetEntry(buf.readUtf(), buf.readUtf(), buf.readBoolean(), buf.readBoolean()));
         }

         int lives = buf.readVarInt();
         boolean running = buf.readBoolean();
         String activeW = buf.readUtf();
         boolean deal = buf.readBoolean();
         String dealLabel = buf.readUtf();
         List<String> plannedW = readStrings(buf);
         List<String> online = readStrings(buf);
         return new Net.AdminSnapshot(features, powers, wildcards, tasks, presets, lives, running, activeW, deal, dealLabel, plannedW, online);
      });

      public Type<? extends CustomPacketPayload> type() {
         return TYPE;
      }
   }

   public record AdminResult(boolean ok, List<String> errors) implements CustomPacketPayload {
      public static final Type<Net.AdminResult> TYPE = new Type(DeathDimension.id("admin_result"));
      public static final StreamCodec<RegistryFriendlyByteBuf, Net.AdminResult> CODEC = CustomPacketPayload.codec((p, buf) -> {
         buf.writeBoolean(p.ok);
         writeStrings(buf, p.errors);
      }, buf -> new Net.AdminResult(buf.readBoolean(), readStrings(buf)));

      public Type<? extends CustomPacketPayload> type() {
         return TYPE;
      }
   }

   public record AdminWildcardNext(List<String> ids) implements CustomPacketPayload {
      public static final Type<Net.AdminWildcardNext> TYPE = new Type(DeathDimension.id("admin_wildcard_next"));
      public static final StreamCodec<RegistryFriendlyByteBuf, Net.AdminWildcardNext> CODEC = CustomPacketPayload.codec(
         (p, buf) -> writeStrings(buf, p.ids), buf -> new Net.AdminWildcardNext(readStrings(buf))
      );

      public Type<? extends CustomPacketPayload> type() {
         return TYPE;
      }
   }

   public record AdminWildcardNow(String id, boolean start) implements CustomPacketPayload {
      public static final Type<Net.AdminWildcardNow> TYPE = new Type(DeathDimension.id("admin_wildcard_now"));
      public static final StreamCodec<RegistryFriendlyByteBuf, Net.AdminWildcardNow> CODEC = CustomPacketPayload.codec((p, buf) -> {
         buf.writeUtf(p.id);
         buf.writeBoolean(p.start);
      }, buf -> new Net.AdminWildcardNow(buf.readUtf(), buf.readBoolean()));

      public Type<? extends CustomPacketPayload> type() {
         return TYPE;
      }
   }

   public record AdminPlayerQuery(String player) implements CustomPacketPayload {
      public static final Type<Net.AdminPlayerQuery> TYPE = new Type(DeathDimension.id("admin_player_query"));
      public static final StreamCodec<RegistryFriendlyByteBuf, Net.AdminPlayerQuery> CODEC = CustomPacketPayload.codec(
         (p, buf) -> buf.writeUtf(p.player), buf -> new Net.AdminPlayerQuery(buf.readUtf())
      );

      public Type<? extends CustomPacketPayload> type() {
         return TYPE;
      }
   }

   public record AdminPlayerState(
      String player, List<String> powerIds, List<Integer> powerLevels, String currentTaskId, String plannedTaskId, List<String> plannedStatueOptions
   ) implements CustomPacketPayload {
      public static final Type<Net.AdminPlayerState> TYPE = new Type(DeathDimension.id("admin_player_state"));
      public static final StreamCodec<RegistryFriendlyByteBuf, Net.AdminPlayerState> CODEC = CustomPacketPayload.codec((p, buf) -> {
         buf.writeUtf(p.player);
         writeStrings(buf, p.powerIds);
         writeInts(buf, p.powerLevels);
         buf.writeUtf(p.currentTaskId);
         buf.writeUtf(p.plannedTaskId);
         writeStrings(buf, p.plannedStatueOptions);
      }, buf -> new Net.AdminPlayerState(buf.readUtf(), readStrings(buf), readInts(buf), buf.readUtf(), buf.readUtf(), readStrings(buf)));

      public Type<? extends CustomPacketPayload> type() {
         return TYPE;
      }
   }

   public record AdminPowerAction(String player, String action, String powerId) implements CustomPacketPayload {
      public static final Type<Net.AdminPowerAction> TYPE = new Type(DeathDimension.id("admin_power_action"));
      public static final StreamCodec<RegistryFriendlyByteBuf, Net.AdminPowerAction> CODEC = CustomPacketPayload.codec((p, buf) -> {
         buf.writeUtf(p.player);
         buf.writeUtf(p.action);
         buf.writeUtf(p.powerId);
      }, buf -> new Net.AdminPowerAction(buf.readUtf(), buf.readUtf(), buf.readUtf()));

      public Type<? extends CustomPacketPayload> type() {
         return TYPE;
      }
   }

   public record AdminPowerPlan(String player, List<String> ids) implements CustomPacketPayload {
      public static final Type<Net.AdminPowerPlan> TYPE = new Type(DeathDimension.id("admin_power_plan"));
      public static final StreamCodec<RegistryFriendlyByteBuf, Net.AdminPowerPlan> CODEC = CustomPacketPayload.codec((p, buf) -> {
         buf.writeUtf(p.player);
         writeStrings(buf, p.ids);
      }, buf -> new Net.AdminPowerPlan(buf.readUtf(), readStrings(buf)));

      public Type<? extends CustomPacketPayload> type() {
         return TYPE;
      }
   }

   public record AdminTaskAction(String player, String action, String taskId) implements CustomPacketPayload {
      public static final Type<Net.AdminTaskAction> TYPE = new Type(DeathDimension.id("admin_task_action"));
      public static final StreamCodec<RegistryFriendlyByteBuf, Net.AdminTaskAction> CODEC = CustomPacketPayload.codec((p, buf) -> {
         buf.writeUtf(p.player);
         buf.writeUtf(p.action);
         buf.writeUtf(p.taskId);
      }, buf -> new Net.AdminTaskAction(buf.readUtf(), buf.readUtf(), buf.readUtf()));

      public Type<? extends CustomPacketPayload> type() {
         return TYPE;
      }
   }

   public record AdminTaskPlan(String player, String taskId, boolean all) implements CustomPacketPayload {
      public static final Type<Net.AdminTaskPlan> TYPE = new Type(DeathDimension.id("admin_task_plan"));
      public static final StreamCodec<RegistryFriendlyByteBuf, Net.AdminTaskPlan> CODEC = CustomPacketPayload.codec((p, buf) -> {
         buf.writeUtf(p.player);
         buf.writeUtf(p.taskId);
         buf.writeBoolean(p.all);
      }, buf -> new Net.AdminTaskPlan(buf.readUtf(), buf.readUtf(), buf.readBoolean()));

      public Type<? extends CustomPacketPayload> type() {
         return TYPE;
      }
   }

   public record AdminLoadPreset(String id) implements CustomPacketPayload {
      public static final Type<Net.AdminLoadPreset> TYPE = new Type(DeathDimension.id("admin_load_preset"));
      public static final StreamCodec<RegistryFriendlyByteBuf, Net.AdminLoadPreset> CODEC = CustomPacketPayload.codec(
         (p, buf) -> buf.writeUtf(p.id), buf -> new Net.AdminLoadPreset(buf.readUtf())
      );

      public Type<? extends CustomPacketPayload> type() {
         return TYPE;
      }
   }

   public record AdminPresetBody(
      String id,
      int startingLives,
      List<String> features,
      List<String> powers,
      List<String> powerWeightIds,
      List<Integer> powerWeightVals,
      List<String> wildcardPairs,
      List<String> tasks
   ) implements CustomPacketPayload {
      public static final Type<Net.AdminPresetBody> TYPE = new Type(DeathDimension.id("admin_preset_body"));
      public static final StreamCodec<RegistryFriendlyByteBuf, Net.AdminPresetBody> CODEC = CustomPacketPayload.codec((p, buf) -> {
         buf.writeUtf(p.id);
         writeDraft(buf, p.startingLives, p.features, p.powers, p.powerWeightIds, p.powerWeightVals, p.wildcardPairs, p.tasks);
      }, buf -> {
         String id = buf.readUtf();
         Net.Draft d = readDraft(buf);
         return new Net.AdminPresetBody(id, d.lives(), d.features(), d.powers(), d.weightIds(), d.weightVals(), d.wildcardPairs(), d.tasks());
      });

      public Type<? extends CustomPacketPayload> type() {
         return TYPE;
      }
   }

   public record AdminDeletePreset(String id) implements CustomPacketPayload {
      public static final Type<Net.AdminDeletePreset> TYPE = new Type(DeathDimension.id("admin_delete_preset"));
      public static final StreamCodec<RegistryFriendlyByteBuf, Net.AdminDeletePreset> CODEC = CustomPacketPayload.codec(
         (p, buf) -> buf.writeUtf(p.id), buf -> new Net.AdminDeletePreset(buf.readUtf())
      );

      public Type<? extends CustomPacketPayload> type() {
         return TYPE;
      }
   }

   public record AdminDuplicatePreset(String fromId, String newId, String newName) implements CustomPacketPayload {
      public static final Type<Net.AdminDuplicatePreset> TYPE = new Type(DeathDimension.id("admin_duplicate_preset"));
      public static final StreamCodec<RegistryFriendlyByteBuf, Net.AdminDuplicatePreset> CODEC = CustomPacketPayload.codec((p, buf) -> {
         buf.writeUtf(p.fromId);
         buf.writeUtf(p.newId);
         buf.writeUtf(p.newName);
      }, buf -> new Net.AdminDuplicatePreset(buf.readUtf(), buf.readUtf(), buf.readUtf()));

      public Type<? extends CustomPacketPayload> type() {
         return TYPE;
      }
   }

   public record AdminApply(
      int startingLives,
      List<String> features,
      List<String> powers,
      List<String> powerWeightIds,
      List<Integer> powerWeightVals,
      List<String> wildcardPairs,
      List<String> tasks
   ) implements CustomPacketPayload {
      public static final Type<Net.AdminApply> TYPE = new Type(DeathDimension.id("admin_apply"));
      public static final StreamCodec<RegistryFriendlyByteBuf, Net.AdminApply> CODEC = CustomPacketPayload.codec(
         (p, buf) -> writeDraft(buf, p.startingLives, p.features, p.powers, p.powerWeightIds, p.powerWeightVals, p.wildcardPairs, p.tasks),
         buf -> {
            Net.Draft d = readDraft(buf);
            return new Net.AdminApply(d.lives(), d.features(), d.powers(), d.weightIds(), d.weightVals(), d.wildcardPairs(), d.tasks());
         }
      );

      public Type<? extends CustomPacketPayload> type() {
         return TYPE;
      }
   }

   public record AdminSavePreset(
      String id,
      String name,
      int startingLives,
      List<String> features,
      List<String> powers,
      List<String> powerWeightIds,
      List<Integer> powerWeightVals,
      List<String> wildcardPairs,
      List<String> tasks
   ) implements CustomPacketPayload {
      public static final Type<Net.AdminSavePreset> TYPE = new Type(DeathDimension.id("admin_save_preset"));
      public static final StreamCodec<RegistryFriendlyByteBuf, Net.AdminSavePreset> CODEC = CustomPacketPayload.codec((p, buf) -> {
         buf.writeUtf(p.id);
         buf.writeUtf(p.name);
         writeDraft(buf, p.startingLives, p.features, p.powers, p.powerWeightIds, p.powerWeightVals, p.wildcardPairs, p.tasks);
      }, buf -> {
         String id = buf.readUtf();
         String name = buf.readUtf();
         Net.Draft d = readDraft(buf);
         return new Net.AdminSavePreset(id, name, d.lives(), d.features(), d.powers(), d.weightIds(), d.weightVals(), d.wildcardPairs(), d.tasks());
      });

      public Type<? extends CustomPacketPayload> type() {
         return TYPE;
      }
   }
}
