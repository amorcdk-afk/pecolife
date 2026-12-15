package com.deathdimension;

import com.deathdimension.power.Power;
import com.deathdimension.power.PowerTree;
import com.deathdimension.power.Powers;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents.AfterRespawn;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents.Load;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.ServerStarted;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.EndTick;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.Join;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.ClickEvent.RunCommand;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;

public final class TaskSystem {
   private static final Random RNG = new Random();
   private static final String BOOK_KEY = "pecolife_task";
   private static final String OWNER_KEY = "owner";
   private static List<TaskSystem.Task> tasks;
   private static JsonObject rewards = new JsonObject();
   private static int easyChance = 70;
   private static final Codec<TaskSystem.Data> CODEC = RecordCodecBuilder.create(
      i -> i.group(
            Codec.STRING.listOf().optionalFieldOf("statues", List.of()).forGetter(d -> d.statues),
            Codec.STRING.listOf().optionalFieldOf("given", List.of()).forGetter(d -> d.given),
            Codec.STRING.listOf().optionalFieldOf("active", List.of()).forGetter(d -> d.active),
            Codec.STRING.listOf().optionalFieldOf("reveals", List.of()).forGetter(d -> d.reveals),
            Codec.STRING.listOf().optionalFieldOf("owed", List.of()).forGetter(d -> d.owed)
         )
         .apply(i, (s, g, a, r, o) -> {
            TaskSystem.Data d = new TaskSystem.Data();
            d.statues.addAll(s);
            d.given.addAll(g);
            d.active.addAll(a);
            d.reveals.addAll(r);
            d.owed.addAll(o);
            return d;
         })
   );
   private static final SavedDataType<TaskSystem.Data> TYPE = new SavedDataType(DeathDimension.id("tasks"), TaskSystem.Data::new, CODEC, null);
   private static final Map<UUID, TaskSystem.Pending> PENDING = new HashMap<>();
   private static final Set<UUID> REISSUE = new HashSet<>();
   private static final Map<UUID, Long> NAGGED = new HashMap<>();
   private static final Map<UUID, List<Net.RewardOption>> PENDING_REWARD = new HashMap<>();

   private static List<TaskSystem.Task> tasks() {
      if (tasks != null) {
         return tasks;
      } else {
         tasks = new ArrayList<>();

         try (Reader r = new InputStreamReader(TaskSystem.class.getResourceAsStream("/data/pecolife/tasks/tasks.json"), StandardCharsets.UTF_8)) {
            JsonObject root = (JsonObject)new Gson().fromJson(r, JsonObject.class);
            if (root.has("rewards")) {
               rewards = root.getAsJsonObject("rewards");
            }

            if (root.has("easy_chance_percent")) {
               easyChance = root.get("easy_chance_percent").getAsInt();
            }

            for (JsonElement e : root.getAsJsonArray("tasks")) {
               JsonObject o = e.getAsJsonObject();
               List<TaskSystem.Req> reqs = new ArrayList<>();

               for (JsonElement ie : o.getAsJsonArray("items")) {
                  JsonObject io = ie.getAsJsonObject();
                  reqs.add(
                     new TaskSystem.Req(
                        io.get("item").getAsString(),
                        io.has("count") ? io.get("count").getAsInt() : 1,
                        io.has("name") ? io.get("name").getAsString() : null,
                        io.has("bookContains") ? io.get("bookContains").getAsString() : null
                     )
                  );
               }

               tasks.add(
                  new TaskSystem.Task(
                     o.get("id").getAsString(),
                     o.get("difficulty").getAsString(),
                     o.get("text").getAsString(),
                     reqs,
                     o.has("friendsOnly") && o.get("friendsOnly").getAsBoolean(),
                     o.has("loreReveal") ? o.get("loreReveal").getAsString() : "",
                     o.has("hint") ? o.get("hint").getAsString() : null
                  )
               );
            }
         } catch (Exception var11) {
            DeathDimension.LOGGER.error("Could not read tasks/tasks.json", var11);
         }

         return tasks;
      }
   }

   private static TaskSystem.Task byId(String id) {
      for (TaskSystem.Task t : tasks()) {
         if (t.id.equals(id)) {
            return t;
         }
      }

      return null;
   }

   // --------------------------------------------------------------- admin GUI

   private static final Map<UUID, String> plannedTasks = new HashMap<>();

   public record Info(String id, String difficulty, String text, boolean friendsOnly, List<String> itemIds) {
   }

   public static List<TaskSystem.Info> allTasks() {
      List<TaskSystem.Info> out = new ArrayList<>();

      for (TaskSystem.Task t : tasks()) {
         List<String> itemIds = new ArrayList<>();

         for (TaskSystem.Req r : t.items) {
            itemIds.add(r.item);
         }

         out.add(new TaskSystem.Info(t.id, t.difficulty, t.text, t.friendsOnly, itemIds));
      }

      return out;
   }

   public static String currentTaskId(ServerPlayer p) {
      String id = activeId(p.level().getServer(), p.getUUID());
      return id == null ? "" : id;
   }

   public static boolean assign(MinecraftServer server, ServerPlayer p, String taskId) {
      TaskSystem.Task t = byId(taskId);
      return t != null && give(server, p, t);
   }

   public static boolean passNow(MinecraftServer server, ServerPlayer p) {
      String id = activeId(server, p.getUUID());
      TaskSystem.Task t = id == null ? null : byId(id);
      if (t == null) {
         return false;
      }

      removeBooks(p);
      setActive(server, p.getUUID(), null);
      pass(server, p, t, p.level(), p.blockPosition());
      return true;
   }

   public static boolean failNow(MinecraftServer server, ServerPlayer p) {
      String id = activeId(server, p.getUUID());
      TaskSystem.Task t = id == null ? null : byId(id);
      if (t == null) {
         return false;
      }

      removeBooks(p);
      setActive(server, p.getUUID(), null);
      fail(server, p, t, false);
      return true;
   }

   public static void setPlannedTask(UUID player, String taskId) {
      if (taskId == null || taskId.isEmpty()) {
         plannedTasks.remove(player);
      } else {
         plannedTasks.put(player, taskId);
      }
   }

   public static String plannedTaskOf(UUID player) {
      return plannedTasks.getOrDefault(player, "");
   }

   private static String reward(String difficulty, String when) {
      return rewards.has(difficulty) && rewards.getAsJsonObject(difficulty).has(when) ? rewards.getAsJsonObject(difficulty).get(when).getAsString() : "none";
   }

   static TaskSystem.Data data(MinecraftServer server) {
      return (TaskSystem.Data)server.overworld().getDataStorage().computeIfAbsent(TYPE);
   }

   private TaskSystem() {
   }

   private static String needs(TaskSystem.Task t) {
      List<String> parts = new ArrayList<>();

      for (TaskSystem.Req r : t.items) {
         String name;
         if (r.item.startsWith("#")) {
            name = "any " + titleCase(r.item.substring(r.item.indexOf(58) + 1).replace('/', ' '));
         } else {
            Item it = (Item)BuiltInRegistries.ITEM.getOptional(Identifier.parse(r.item)).orElse(null);
            name = it == null ? titleCase(r.item.substring(r.item.indexOf(58) + 1)) : it.getName(new ItemStack(it)).getString();
         }

         if (r.name != null) {
            name = name + " named \"" + r.name + "\"";
         }

         if (r.bookContains != null) {
            name = name + " mentioning \"" + r.bookContains + "\"";
         }

         parts.add(r.count + " " + name);
      }

      return String.join(", ", parts);
   }

   private static String titleCase(String s) {
      StringBuilder b = new StringBuilder();

      for (String w : s.replace('_', ' ').split(" ")) {
         if (!w.isEmpty()) {
            b.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1)).append(' ');
         }
      }

      return b.toString().trim();
   }

   private static ItemStack makeBook(TaskSystem.Task t, UUID owner) {
      ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
      MutableComponent page = Component.literal("A Task from the Watchers\n\n")
         .withStyle(new ChatFormatting[]{ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD})
         .append(Component.literal(t.text + "\n\n").withStyle(new ChatFormatting[]{ChatFormatting.BLACK, ChatFormatting.ITALIC}))
         .append(Component.literal("Bring: " + needs(t) + "\n\n").withStyle(new ChatFormatting[]{ChatFormatting.DARK_GREEN, ChatFormatting.BOLD}))
         .append(Component.literal("Difficulty: " + t.difficulty + "\n\n").withStyle(ChatFormatting.DARK_RED))
         .append(Component.literal("Offer it at the Watcher statue.").withStyle(ChatFormatting.DARK_GRAY));
      book.set(
         DataComponents.WRITTEN_BOOK_CONTENT,
         new WrittenBookContent(Filterable.passThrough("A Task from the Watchers"), "The Watchers", 0, List.of(Filterable.passThrough(page)), true)
      );
      CompoundTag tag = new CompoundTag();
      tag.putString("pecolife_task", t.id);
      tag.putString("owner", owner.toString());
      book.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
      return book;
   }

   private static String taskOf(ItemStack s) {
      if (!s.isEmpty() && s.is(Items.WRITTEN_BOOK)) {
         CustomData cd = (CustomData)s.get(DataComponents.CUSTOM_DATA);
         if (cd == null) {
            return null;
         } else {
            String id = cd.copyTag().getStringOr("pecolife_task", "");
            return id.isEmpty() ? null : id;
         }
      } else {
         return null;
      }
   }

   private static UUID ownerOf(ItemStack s) {
      CustomData cd = (CustomData)s.get(DataComponents.CUSTOM_DATA);
      if (cd == null) {
         return null;
      } else {
         try {
            return UUID.fromString(cd.copyTag().getStringOr("owner", ""));
         } catch (IllegalArgumentException var3) {
            return null;
         }
      }
   }

   private static void removeBooks(ServerPlayer p) {
      for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
         if (taskOf(p.getInventory().getItem(i)) != null) {
            p.getInventory().setItem(i, ItemStack.EMPTY);
         }
      }
   }

   private static boolean hasBook(ServerPlayer p) {
      for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
         if (taskOf(p.getInventory().getItem(i)) != null) {
            return true;
         }
      }

      return false;
   }

   private static String activeId(MinecraftServer server, UUID id) {
      for (String e : data(server).active) {
         if (e.startsWith(id + "|")) {
            return e.substring(e.indexOf(124) + 1);
         }
      }

      return null;
   }

   private static void setActive(MinecraftServer server, UUID id, String taskId) {
      TaskSystem.Data d = data(server);
      d.active.removeIf(e -> e.startsWith(id + "|"));
      if (taskId != null) {
         d.active.add(id + "|" + taskId);
      }

      d.setDirty();
   }

   private static void giveBook(ServerPlayer p, ItemStack book) {
      if (!p.getInventory().add(book)) {
         p.drop(book, false);
      }
   }

   private static void ensureBook(ServerPlayer p) {
      String id = activeId(p.level().getServer(), p.getUUID());
      TaskSystem.Task t = id == null ? null : byId(id);
      if (t != null && p.isAlive() && !hasBook(p)) {
         giveBook(p, makeBook(t, p.getUUID()));
      }
   }

   private static int season(MinecraftServer server) {
      return SeasonStart.data(server).number;
   }

   private static TaskSystem.Task pick(MinecraftServer server, ServerPlayer p) {
      TaskSystem.Data d = data(server);
      int season = season(server);
      Set<String> had = new HashSet<>();

      for (String g : d.given) {
         String[] parts = g.split("\\|");
         if (parts.length == 3 && parts[0].equals(p.getUUID().toString()) && parts[1].equals(String.valueOf(season))) {
            had.add(parts[2]);
         }
      }

      boolean red = Lives.get(p) <= 1;
      boolean friend = Watchers.isFriend(p);
      String want = red ? "red" : (RNG.nextInt(100) < easyChance ? "easy" : "hard");

      for (String diff : red ? new String[]{"red"} : (want.equals("easy") ? new String[]{"easy", "hard"} : new String[]{"hard", "easy"})) {
         List<TaskSystem.Task> pool = new ArrayList<>();

         for (TaskSystem.Task t : tasks()) {
            if (t.difficulty.equals(diff)
               && !had.contains(t.id)
               && (!t.friendsOnly || friend)
               && Seasons.isTaskAllowed(t.id, t.difficulty, t.friendsOnly)) {
               pool.add(t);
            }
         }

         if (!pool.isEmpty()) {
            return pool.get(RNG.nextInt(pool.size()));
         }
      }

      return null;
   }

   private static boolean give(MinecraftServer server, ServerPlayer p, TaskSystem.Task t) {
      removeBooks(p);
      TaskSystem.Data d = data(server);
      d.given.add(p.getUUID() + "|" + season(server) + "|" + t.id);
      setActive(server, p.getUUID(), t.id);
      giveBook(p, makeBook(t, p.getUUID()));
      List<String> lines = Watchers.lines().get("task_given");
      if (lines != null && !lines.isEmpty()) {
         Watchers.whisper(p, lines.get(RNG.nextInt(lines.size())));
      }

      return true;
   }

   public static void sessionStart(MinecraftServer server) {
      if (!Seasons.isEnabled("statue_tasks")) {
         return;
      }
      for (ServerPlayer p : server.getPlayerList().getPlayers()) {
         if (!p.isSpectator() && p.isAlive() && Lives.get(p) > 0) {
            String plannedId = plannedTasks.remove(p.getUUID());
            TaskSystem.Task t = plannedId != null ? byId(plannedId) : pick(server, p);
            if (t != null) {
               give(server, p, t);
            }
         }
      }
   }

   public static void sessionEnd(MinecraftServer server) {
      if (!Seasons.isEnabled("statue_tasks")) {
         return;
      }
      TaskSystem.Data d = data(server);

      for (String e : new ArrayList<>(d.active)) {
         String[] parts = e.split("\\|", 2);

         UUID id;
         try {
            id = UUID.fromString(parts[0]);
         } catch (IllegalArgumentException var8) {
            continue;
         }

         TaskSystem.Task t = byId(parts[1]);
         ServerPlayer p = server.getPlayerList().getPlayer(id);
         if (p == null) {
            if (t != null) {
               d.owed.add(id + "|" + t.id);
            }
         } else if (t != null) {
            removeBooks(p);
            fail(server, p, t, false);
         }
      }

      d.active.clear();
      PENDING.clear();
      d.setDirty();
   }

   private static String statueKey(Level level, BlockPos pos) {
      return level.dimension().identifier() + ";" + pos.getX() + ";" + pos.getY() + ";" + pos.getZ();
   }

   private static BlockPos lookedAt(ServerPlayer p) {
      return p.pick(6.0, 1.0F, false) instanceof BlockHitResult b && b.getType() == Type.BLOCK ? b.getBlockPos() : null;
   }

   private static MutableComponent button(String label, ChatFormatting color, String command) {
      return Component.literal("[" + label + "]").withStyle(s -> s.withColor(color).withBold(true).withClickEvent(new RunCommand(command)));
   }

   private static void askToOffer(ServerPlayer p, String statue) {
      PENDING.put(p.getUUID(), new TaskSystem.Pending(statue, (long)(p.level().getServer().getTickCount() + 1200)));
      p.sendSystemMessage(
         Watchers.chat("Offer what we asked for? There is no taking it back.")
            .append(Component.literal("  "))
            .append(button("Offer", ChatFormatting.GREEN, "/peco tasks offer"))
            .append(Component.literal(" "))
            .append(button("Not yet", ChatFormatting.GRAY, "/peco tasks cancel"))
      );
   }

   private static boolean matches(ItemStack s, TaskSystem.Req r) {
      if (!s.isEmpty() && taskOf(s) == null) {
         if (r.item.startsWith("#")) {
            if (!s.is(TagKey.create(Registries.ITEM, Identifier.parse(r.item.substring(1))))) {
               return false;
            }
         } else {
            Item want = (Item)BuiltInRegistries.ITEM.getOptional(Identifier.parse(r.item)).orElse(null);
            if (want == null && r.item.equals("minecraft:chain")) {
               want = (Item)BuiltInRegistries.ITEM.getOptional(Identifier.parse("minecraft:iron_chain")).orElse(null);
            }

            if (want == null || !s.is(want)) {
               return false;
            }
         }

         if (r.name != null) {
            Component cn = s.getCustomName();
            if (cn == null || !cn.getString().equals(r.name)) {
               return false;
            }
         }

         if (r.bookContains != null) {
            WrittenBookContent c = (WrittenBookContent)s.get(DataComponents.WRITTEN_BOOK_CONTENT);
            if (c == null) {
               return false;
            }

            StringBuilder all = new StringBuilder((String)c.title().raw());

            for (Filterable<Component> page : c.pages()) {
               all.append(' ').append(((Component)page.raw()).getString());
            }

            if (!all.toString().toLowerCase().contains(r.bookContains.toLowerCase())) {
               return false;
            }
         }

         return true;
      } else {
         return false;
      }
   }

   private static boolean check(ServerPlayer p, TaskSystem.Task t, boolean take) {
      Inventory inv = p.getInventory();

      for (TaskSystem.Req r : t.items) {
         int have = 0;

         for (int i = 0; i < inv.getContainerSize(); i++) {
            if (matches(inv.getItem(i), r)) {
               have += inv.getItem(i).getCount();
            }
         }

         if (have < r.count) {
            return false;
         }
      }

      if (!take) {
         return true;
      } else {
         for (TaskSystem.Req r : t.items) {
            int left = r.count;

            for (int ix = 0; ix < inv.getContainerSize() && left > 0; ix++) {
               ItemStack s = inv.getItem(ix);
               if (matches(s, r)) {
                  int n = Math.min(left, s.getCount());
                  s.shrink(n);
                  if (s.isEmpty()) {
                     inv.setItem(ix, ItemStack.EMPTY);
                  }

                  left -= n;
               }
            }
         }

         return true;
      }
   }

   private static List<BlockPos> statuesIn(ServerLevel level) {
      List<BlockPos> out = new ArrayList<>();
      String dim = level.dimension().identifier().toString();

      for (String k : data(level.getServer()).statues) {
         String[] a = k.split(";");
         if (a.length == 4 && a[0].equals(dim)) {
            try {
               out.add(new BlockPos(Integer.parseInt(a[1]), Integer.parseInt(a[2]), Integer.parseInt(a[3])));
            } catch (NumberFormatException var7) {
            }
         }
      }

      return out;
   }

   private static boolean nearStatue(ServerLevel level, Vec3 at, double r) {
      for (BlockPos b : statuesIn(level)) {
         if (Vec3.atCenterOf(b).distanceToSqr(at) <= r * r) {
            return true;
         }
      }

      return false;
   }

   private static boolean checkStacks(List<ItemStack> stacks, TaskSystem.Task t, boolean take) {
      for (TaskSystem.Req r : t.items) {
         int have = 0;

         for (ItemStack s : stacks) {
            if (matches(s, r)) {
               have += s.getCount();
            }
         }

         if (have < r.count) {
            return false;
         }
      }

      if (!take) {
         return true;
      } else {
         for (TaskSystem.Req r : t.items) {
            int left = r.count;

            for (ItemStack sx : stacks) {
               if (left > 0 && matches(sx, r)) {
                  int n = Math.min(left, sx.getCount());
                  sx.shrink(n);
                  left -= n;
               }
            }
         }

         return true;
      }
   }

   private static void dropHandIn(MinecraftServer server) {
      for (ServerLevel level : server.getAllLevels()) {
         for (BlockPos pos : statuesIn(level)) {
            List<ItemEntity> items = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(4.0));

            for (ItemEntity bookEntity : items) {
               if (!bookEntity.isRemoved() && taskOf(bookEntity.getItem()) != null) {
                  UUID owner = ownerOf(bookEntity.getItem());
                  ServerPlayer p = owner == null ? null : server.getPlayerList().getPlayer(owner);
                  if (p != null && p.isAlive() && p.level() == level) {
                     String id = activeId(server, owner);
                     TaskSystem.Task t = id == null ? null : byId(id);
                     if (t != null && id.equals(taskOf(bookEntity.getItem()))) {
                        List<ItemEntity> others = new ArrayList<>();
                        List<ItemStack> stacks = new ArrayList<>();

                        for (ItemEntity ie : items) {
                           if (ie != bookEntity && !ie.isRemoved() && taskOf(ie.getItem()) == null) {
                              others.add(ie);
                              stacks.add(ie.getItem());
                           }
                        }

                        if (checkStacks(stacks, t, false)) {
                           checkStacks(stacks, t, true);

                           for (ItemEntity iex : others) {
                              if (iex.getItem().isEmpty()) {
                                 iex.discard();
                              }
                           }

                           bookEntity.discard();
                           removeBooks(p);
                           setActive(server, owner, null);
                           pass(server, p, t, level, pos);
                        } else {
                           long now = server.getTickCount();
                           if (now - NAGGED.getOrDefault(owner, -1000L) > 100L) {
                              NAGGED.put(owner, now);
                              p.sendSystemMessage(
                                 Component.literal(
                                       "Drop everything we asked for next to the book. Something is still missing. Pick the book up to take it back."
                                    )
                                    .withStyle(ChatFormatting.GRAY)
                              );
                           }
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private static int offer(ServerPlayer p) {
      MinecraftServer server = p.level().getServer();
      TaskSystem.Pending pend = PENDING.remove(p.getUUID());
      if (pend != null && server.getTickCount() <= pend.expires) {
         String id = activeId(server, p.getUUID());
         TaskSystem.Task t = id == null ? null : byId(id);
         if (t != null && hasBook(p)) {
            String[] parts = pend.statue.split(";");
            ServerLevel level = server.getLevel(ResourceKey.create(Registries.DIMENSION, Identifier.parse(parts[0])));
            BlockPos pos = new BlockPos(Integer.parseInt(parts[1]), Integer.parseInt(parts[2]), Integer.parseInt(parts[3]));
            if (level != null && level == p.level() && !(p.blockPosition().distSqr(pos) > 144.0)) {
               boolean ok = check(p, t, true);
               removeBooks(p);
               setActive(server, p.getUUID(), null);
               if (ok) {
                  pass(server, p, t, level, pos);
               } else {
                  fail(server, p, t, true, level, pos);
               }

               return 1;
            } else {
               p.sendSystemMessage(Component.literal("You walked away from the statue.").withStyle(ChatFormatting.GRAY));
               return 0;
            }
         } else {
            p.sendSystemMessage(Component.literal("You have no task to offer.").withStyle(ChatFormatting.GRAY));
            return 0;
         }
      } else {
         p.sendSystemMessage(
            Component.literal("Drop your task book and what we asked for next to the statue, or right-click the statue with the book.")
               .withStyle(ChatFormatting.GRAY)
         );
         return 0;
      }
   }

   private static void effects(ServerLevel level, BlockPos pos, boolean good) {
      if (good) {
         level.sendParticles(ParticleTypes.FALLING_OBSIDIAN_TEAR, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, 60, 0.7, 0.8, 0.7, 0.1);
         level.sendParticles(ParticleTypes.DRIPPING_OBSIDIAN_TEAR, pos.getX() + 0.5, pos.getY() + 1.2, pos.getZ() + 0.5, 30, 0.6, 0.6, 0.6, 0.05);
         level.playSound(null, pos, SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.BLOCKS, 1.0F, 1.0F);
      } else {
         level.playSound(null, pos, (SoundEvent)SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(), SoundSource.BLOCKS, 1.0F, 1.0F);
      }
   }

   private static String line(String key, String fallback) {
      List<String> l = Watchers.lines().get(key);
      return l != null && !l.isEmpty() ? l.get(RNG.nextInt(l.size())) : fallback;
   }

   private static void pass(MinecraftServer server, ServerPlayer p, TaskSystem.Task t, ServerLevel level, BlockPos pos) {
      effects(level, pos, true);
      p.sendSystemMessage(Watchers.chat(line("task_pass", "We are satisfied.")));
      giveReward(p, t, reward(t.difficulty, "pass"));
      p.connection.send(new ClientboundSetTitlesAnimationPacket(10, 100, 30));
      p.connection
         .send(
            new ClientboundSetTitleTextPacket(
               Component.literal("Task complete").withStyle(new ChatFormatting[]{ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD})
            )
         );
      p.connection
         .send(
            new ClientboundSetSubtitleTextPacket(Component.literal(t.lore).withStyle(new ChatFormatting[]{ChatFormatting.LIGHT_PURPLE, ChatFormatting.ITALIC}))
         );
      TaskSystem.Data d = data(server);
      if (!d.reveals.contains(t.id)) {
         d.reveals.add(t.id);
         d.setDirty();
      }
   }

   private static void fail(MinecraftServer server, ServerPlayer p, TaskSystem.Task t, boolean atStatue) {
      fail(server, p, t, atStatue, null, null);
   }

   private static void fail(MinecraftServer server, ServerPlayer p, TaskSystem.Task t, boolean atStatue, ServerLevel level, BlockPos pos) {
      if (level != null) {
         effects(level, pos, false);
      }

      p.sendSystemMessage(Watchers.chat(line("task_fail", "Disappointing.")));
      applyPenalty(p, reward(t.difficulty, "fail"));
   }

   private static void giveReward(ServerPlayer p, TaskSystem.Task t, String what) {
      switch (what) {
         case "extra_choice":
            offerRewardChoice(p, 1);
            break;
         case "extra_choice_3":
            offerRewardChoice(p, 3);
            break;
         case "gain_life":
            int lives = Lives.get(p);
            if (lives < 2) {
               Lives.set(p, lives + 1);
               Lives.updateColor(p);
               p.sendSystemMessage(Component.literal("Your reward: one more life.").withStyle(ChatFormatting.GOLD));
            }
      }
   }

   private static void offerRewardChoice(ServerPlayer p, int count) {
      List<Perk> pool = new ArrayList<>(Perk.offerable());
      pool.removeIf(pk -> pk instanceof Power pw && !Seasons.isPowerAllowed(pw.key()));
      pool.removeIf(pk -> !PowerTree.unlocked(p, pk.key()));
      List<Perk> picked = new ArrayList<>();

      for (int n = 0; n < count && !pool.isEmpty(); n++) {
         int total = pool.stream().mapToInt(Seasons::weightOf).sum();
         int r = RNG.nextInt(total);

         for (Perk cand : pool) {
            r -= Seasons.weightOf(cand);
            if (r < 0) {
               picked.add(cand);
               pool.remove(cand);
               break;
            }
         }
      }

      if (picked.isEmpty()) {
         return;
      }

      List<Integer> heartsPool = new ArrayList<>(List.of(1, 2, 3, 4));
      Collections.shuffle(heartsPool, RNG);
      List<Net.RewardOption> options = new ArrayList<>();

      for (int i = 0; i < picked.size(); i++) {
         Perk perk = picked.get(i);
         int hearts = heartsPool.get(i % heartsPool.size());
         options.add(
            new Net.RewardOption(perk.key(), perk.name(), perk.description(), BuiltInRegistries.ITEM.getKey(perk.icon()).toString(), hearts)
         );
      }

      PENDING_REWARD.put(p.getUUID(), options);
      p.sendSystemMessage(Component.literal("Your reward awaits - choose one.").withStyle(ChatFormatting.GOLD));
      ServerPlayNetworking.send(p, new Net.TaskRewardOptions(options));
   }

   private static void applyRewardPick(ServerPlayer p, int index) {
      List<Net.RewardOption> options = PENDING_REWARD.remove(p.getUUID());
      if (options == null || index < 0 || index >= options.size()) {
         return;
      }

      Net.RewardOption chosen = options.get(index);
      Perk perk = Perk.byKey(chosen.key());
      if (perk != null) {
         perk.apply(p);
      }

      Upgrade.byKey("health").applyTimes(p, chosen.hearts());
      p.sendSystemMessage(
         Component.literal(
               "Reward gained: " + chosen.name() + " (" + chosen.description() + ") and +" + chosen.hearts() + (chosen.hearts() == 1 ? " heart" : " hearts")
            )
            .withStyle(ChatFormatting.GOLD)
      );
   }

   private static void applyPenalty(ServerPlayer p, String what) {
      if (what.equals("lose_buff")) {
         List<Runnable> options = new ArrayList<>();
         List<String> names = new ArrayList<>();

         for (Buff b : Buff.ALL) {
            int l = Buff.level(p, b.key());
            if (l > 0) {
               options.add(() -> Buff.setLevel(p, b.key(), l - 1));
               names.add(b.name());
            }
         }

         for (Power power : Powers.ALL) {
            int l = power.level(p);
            if (l > 0) {
               options.add(() -> {
                  if (l > 1) {
                     Buff.setLevel(p, power.key(), l - 1);
                  } else {
                     power.remove(p);
                  }
               });
               names.add(power.name());
            }
         }

         if (!options.isEmpty()) {
            int i = RNG.nextInt(options.size());
            options.get(i).run();
            p.sendSystemMessage(Component.literal("You lose a gift: " + names.get(i) + ".").withStyle(ChatFormatting.RED));
         }
      }
   }

   public static void register() {
      ServerPlayNetworking.registerGlobalReceiver(Net.TaskRewardPick.TYPE, (payload, ctx) -> applyRewardPick(ctx.player(), payload.index()));
      ServerLifecycleEvents.SERVER_STARTED
         .register(
            (ServerStarted)server -> {
               int bad = 0;

               for (TaskSystem.Task t : tasks()) {
                  for (TaskSystem.Req r : t.items) {
                     if (!r.item.startsWith("#")) {
                        boolean known = BuiltInRegistries.ITEM.getOptional(Identifier.parse(r.item)).isPresent()
                           || r.item.equals("minecraft:chain") && BuiltInRegistries.ITEM.getOptional(Identifier.parse("minecraft:iron_chain")).isPresent();
                        if (!known) {
                           bad++;
                           DeathDimension.LOGGER.warn("tasks.json: task {} uses an unknown item {}", t.id, r.item);
                        }
                     }
                  }
               }

               DeathDimension.LOGGER.info("Tasks loaded: {} tasks, {} unknown items", tasks().size(), bad);
            }
         );
      UseBlockCallback.EVENT.register((UseBlockCallback)(player, level, hand, hit) -> {
         if (!Seasons.isEnabled("statue_tasks")) {
            return InteractionResult.PASS;
         }
         if (!level.isClientSide() && player instanceof ServerPlayer sp) {
            if (taskOf(sp.getItemInHand(hand)) == null) {
               return InteractionResult.PASS;
            } else {
               String key = statueKey(level, hit.getBlockPos());
               if (!data(sp.level().getServer()).statues.contains(key)) {
                  return InteractionResult.PASS;
               } else {
                  if (hand == InteractionHand.MAIN_HAND) {
                     askToOffer(sp, key);
                  }

                  return InteractionResult.SUCCESS;
               }
            }
         } else {
            return InteractionResult.PASS;
         }
      });
      UseEntityCallback.EVENT
         .register(
            (UseEntityCallback)(player, level, hand, entity, hit) -> (InteractionResult)(taskOf(player.getItemInHand(hand)) != null
               ? InteractionResult.FAIL
               : InteractionResult.PASS)
         );
      ServerEntityEvents.ENTITY_LOAD.register((Load)(entity, world) -> {
         if (entity instanceof ItemEntity ie && taskOf(ie.getItem()) != null) {
            UUID owner = ownerOf(ie.getItem());
            ServerPlayer p = owner == null ? null : world.getServer().getPlayerList().getPlayer(owner);
            if (!nearStatue(world, ie.position(), 6.0)) {
               if (p != null && p.isAlive()) {
                  if (p.getInventory().add(ie.getItem().copy())) {
                     ie.discard();
                  }
               } else {
                  ie.discard();
                  if (owner != null) {
                     REISSUE.add(owner);
                  }
               }
            }
         }
      });
      ServerTickEvents.END_SERVER_TICK.register((EndTick)server -> {
         if (Seasons.isEnabled("statue_tasks") && server.getTickCount() % 10 == 0) {
            dropHandIn(server);

            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
               AbstractContainerMenu m = p.containerMenu;
               if (m != null && m != p.inventoryMenu) {
                  for (Slot s : m.slots) {
                     if (s.container != p.getInventory() && taskOf(s.getItem()) != null) {
                        ItemStack book = s.getItem();
                        s.set(ItemStack.EMPTY);
                        giveBook(p, book);
                     }
                  }
               }
            }
         }
      });
      ServerPlayConnectionEvents.JOIN.register((Join)(handler, sender, server) -> {
         if (!Seasons.isEnabled("statue_tasks")) {
            return;
         }
         ServerPlayer p = handler.getPlayer();
         TaskSystem.Data d = data(server);

         for (String e : new ArrayList<>(d.owed)) {
            if (e.startsWith(p.getUUID() + "|")) {
               d.owed.remove(e);
               TaskSystem.Task t = byId(e.substring(e.indexOf(124) + 1));
               if (t != null) {
                  fail(server, p, t, false);
               }

               d.setDirty();
            }
         }

         ensureBook(p);
      });
      ServerPlayerEvents.AFTER_RESPAWN.register((AfterRespawn)(oldPlayer, newPlayer, alive) -> {
         REISSUE.remove(newPlayer.getUUID());
         if (Seasons.isEnabled("statue_tasks")) {
            ensureBook(newPlayer);
         }
      });
      CommandRegistrationCallback.EVENT
         .register(
            (CommandRegistrationCallback)(dispatcher, ctx, selection) -> dispatcher.register(
               (LiteralArgumentBuilder)Commands.literal("peco")
                  .then(
                     ((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal("tasks")
                                    .then(Commands.literal("offer").executes(c -> {
                                       if (!Seasons.isEnabled("statue_tasks")) {
                                          ((CommandSourceStack)c.getSource()).sendFailure(Component.literal("Not active this season."));
                                          return 0;
                                       }
                                       return offer(((CommandSourceStack)c.getSource()).getPlayerOrException());
                                    })))
                                 .then(
                                    Commands.literal("cancel")
                                       .executes(
                                          c -> {
                                             if (!Seasons.isEnabled("statue_tasks")) {
                                                ((CommandSourceStack)c.getSource()).sendFailure(Component.literal("Not active this season."));
                                                return 0;
                                             }
                                             PENDING.remove(((CommandSourceStack)c.getSource()).getPlayerOrException().getUUID());
                                             ((CommandSourceStack)c.getSource())
                                                .sendSuccess(() -> Component.literal("Not yet. The task stays with you.").withStyle(ChatFormatting.GRAY), false);
                                             return 1;
                                          }
                                       )
                                 ))
                              .then(
                                 ((LiteralArgumentBuilder)Commands.literal("give").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)))
                                    .then(
                                       ((RequiredArgumentBuilder)Commands.argument("player", EntityArgument.player())
                                             .executes(c -> giveCmd((CommandSourceStack)c.getSource(), EntityArgument.getPlayer(c, "player"), null)))
                                          .then(
                                             Commands.argument("id", StringArgumentType.word())
                                                .suggests((c, b) -> SharedSuggestionProvider.suggest(tasks().stream().map(TaskSystem.Task::id).toList(), b))
                                                .executes(
                                                   c -> giveCmd(
                                                      (CommandSourceStack)c.getSource(),
                                                      EntityArgument.getPlayer(c, "player"),
                                                      StringArgumentType.getString(c, "id")
                                                   )
                                                )
                                          )
                                    )
                              ))
                           .then(
                              ((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal("statue")
                                          .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)))
                                       .then(Commands.literal("set").executes(c -> statue((CommandSourceStack)c.getSource(), true))))
                                    .then(Commands.literal("remove").executes(c -> statue((CommandSourceStack)c.getSource(), false))))
                                 .then(
                                    Commands.literal("list")
                                       .executes(
                                          c -> {
                                             if (!Seasons.isEnabled("statue_tasks")) {
                                                ((CommandSourceStack)c.getSource()).sendFailure(Component.literal("Not active this season."));
                                                return 0;
                                             }
                                             List<String> l = data(((CommandSourceStack)c.getSource()).getServer()).statues;
                                             ((CommandSourceStack)c.getSource())
                                                .sendSuccess(
                                                   () -> Component.literal(
                                                      l.isEmpty() ? "No hand-in blocks are set." : "Hand-in blocks:\n" + String.join("\n", l)
                                                   ),
                                                   false
                                                );
                                             return l.size();
                                          }
                                       )
                                 )
                           ))
                        .then(
                           ((LiteralArgumentBuilder)Commands.literal("reveals").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))).executes(c -> {
                              if (!Seasons.isEnabled("statue_tasks")) {
                                 ((CommandSourceStack)c.getSource()).sendFailure(Component.literal("Not active this season."));
                                 return 0;
                              }
                              TaskSystem.Data d = data(((CommandSourceStack)c.getSource()).getServer());
                              StringBuilder sb = new StringBuilder("Lore revealed so far (" + d.reveals.size() + "):");

                              for (String id : d.reveals) {
                                 TaskSystem.Task t = byId(id);
                                 if (t != null) {
                                    sb.append("\n- ")
                                       .append(t.id)
                                       .append(": \"")
                                       .append(t.lore)
                                       .append("\"")
                                       .append(t.hint != null ? "  [hints at: " + t.hint + "]" : "");
                                 }
                              }

                              String out = sb.toString();
                              ((CommandSourceStack)c.getSource()).sendSuccess(() -> Component.literal(out), false);
                              return d.reveals.size();
                           })
                        )
                  )
            )
         );
   }

   private static int giveCmd(CommandSourceStack src, ServerPlayer target, String id) {
      if (!Seasons.isEnabled("statue_tasks")) {
         src.sendFailure(Component.literal("Not active this season."));
         return 0;
      }
      MinecraftServer server = src.getServer();
      TaskSystem.Task t = id == null ? pick(server, target) : byId(id);
      if (t == null) {
         src.sendFailure(Component.literal(id == null ? "No task is left for that player this season." : "Unknown task id."));
         return 0;
      } else {
         give(server, target, t);
         src.sendSuccess(() -> Component.literal("Gave " + t.id + " (" + t.difficulty + ") to " + target.getGameProfile().name() + "."), true);
         return 1;
      }
   }

   private static int statue(CommandSourceStack src, boolean set) throws CommandSyntaxException {
      if (!Seasons.isEnabled("statue_tasks")) {
         src.sendFailure(Component.literal("Not active this season."));
         return 0;
      }
      ServerPlayer p = src.getPlayerOrException();
      BlockPos pos = lookedAt(p);
      if (pos == null) {
         src.sendFailure(Component.literal("Look at a block (within 6 blocks)."));
         return 0;
      } else {
         TaskSystem.Data d = data(src.getServer());
         String key = statueKey(p.level(), pos);
         if (set) {
            if (!d.statues.contains(key)) {
               d.statues.add(key);
            }

            src.sendSuccess(() -> Component.literal("Hand-in block set: " + key), true);
         } else {
            if (!d.statues.remove(key)) {
               src.sendFailure(Component.literal("That block is not a hand-in block."));
               return 0;
            }

            src.sendSuccess(() -> Component.literal("Hand-in block removed: " + key), true);
         }

         d.setDirty();
         return 1;
      }
   }

   public static final class Data extends SavedData {
      final List<String> statues = new ArrayList<>();
      final List<String> given = new ArrayList<>();
      final List<String> active = new ArrayList<>();
      final List<String> reveals = new ArrayList<>();
      final List<String> owed = new ArrayList<>();
   }

   private record Pending(String statue, long expires) {
   }

   private record Req(String item, int count, String name, String bookContains) {
   }

   private record Task(String id, String difficulty, String text, List<TaskSystem.Req> items, boolean friendsOnly, String lore, String hint) {
   }
}
