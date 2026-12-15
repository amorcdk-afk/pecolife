package com.deathdimension.client;

import com.deathdimension.Net;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * The admin GUI (docs/tasks/admin-gui.md). Toggling things in the five "draft" tabs
 * (Features/Powers/Wildcards/Tasks/General) only edits local client-side state until
 * "Apply now" or "Save as preset" sends it to the server. The Presets and Control tabs
 * act immediately through the server, same as the matching /peco commands.
 */
public class AdminScreen extends Screen {
   private enum Tab {
      FEATURES,
      POWERS,
      WILDCARDS,
      TASKS,
      GENERAL,
      PRESETS,
      CONTROL
   }

   private enum ControlTab {
      WILDCARD,
      POWER,
      TASK
   }

   private static final int ROW_H = 18;
   private static AdminScreen current;

   public static void receiveSnapshot(Net.AdminSnapshot snap) {
      net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
      if (current != null && mc.gui.screen() == current) {
         current.applySnapshot(snap);
      } else {
         mc.setScreenAndShow(new AdminScreen(snap));
      }
   }

   public static void receivePresetBody(Net.AdminPresetBody body) {
      if (current != null) {
         current.applyPresetBody(body);
      }
   }

   public static void receivePlayerState(Net.AdminPlayerState state) {
      if (current != null) {
         current.playerState = state;
         current.rebuild();
      }
   }

   public static void receiveResult(Net.AdminResult result) {
      if (current != null) {
         current.statusMessage = result.ok() ? "" : String.join("; ", result.errors());
         current.rebuild();
      }
   }

   private Net.AdminSnapshot snapshot;
   private Tab tab = Tab.FEATURES;
   private ControlTab controlTab = ControlTab.WILDCARD;
   private String search = "";
   private int page;
   private String statusMessage = "";
   private EditBox searchBox;

   private int draftLives;
   private final Set<String> draftFeatures = new LinkedHashSet<>();
   private final Set<String> draftPowers = new LinkedHashSet<>();
   private final Map<String, Integer> draftWeights = new LinkedHashMap<>();
   private final Set<String> draftWildcards = new LinkedHashSet<>();
   private final Set<String> draftTasks = new LinkedHashSet<>();

   private List<String> plannedWildcardSel = new ArrayList<>();
   private String selectedPlayer = "";
   private Net.AdminPlayerState playerState;

   private boolean saveDialog;
   private EditBox saveIdBox;
   private EditBox saveNameBox;

   public AdminScreen(Net.AdminSnapshot snapshot) {
      super(Component.literal("PecoLife Admin"));
      this.snapshot = snapshot;
      seedDraft();
   }

   private void seedDraft() {
      this.draftLives = this.snapshot.startingLives();
      this.draftFeatures.clear();
      this.draftPowers.clear();
      this.draftWeights.clear();
      this.draftWildcards.clear();
      this.draftTasks.clear();

      for (Net.FeatureEntry e : this.snapshot.features()) {
         if (e.enabled()) {
            this.draftFeatures.add(e.id());
         }
      }

      for (Net.PowerEntry e : this.snapshot.powers()) {
         if (e.enabled()) {
            this.draftPowers.add(e.id());
         }

         this.draftWeights.put(e.id(), e.weight());
      }

      for (Net.WildcardEntry e : this.snapshot.wildcards()) {
         if (e.enabled()) {
            this.draftWildcards.add(e.pool() + ":" + e.id());
         }
      }

      for (Net.TaskEntry e : this.snapshot.tasks()) {
         if (e.enabled()) {
            this.draftTasks.add(e.id());
         }
      }

      this.plannedWildcardSel = new ArrayList<>(this.snapshot.plannedWildcards());
   }

   private void applySnapshot(Net.AdminSnapshot snap) {
      this.snapshot = snap;
      seedDraft();
      this.statusMessage = "";
      rebuild();
   }

   private void applyPresetBody(Net.AdminPresetBody body) {
      this.draftLives = body.startingLives();
      this.draftFeatures.clear();
      this.draftFeatures.addAll(body.features());
      this.draftPowers.clear();
      this.draftPowers.addAll(body.powers());
      this.draftWeights.clear();

      for (int i = 0; i < body.powerWeightIds().size() && i < body.powerWeightVals().size(); i++) {
         this.draftWeights.put(body.powerWeightIds().get(i), body.powerWeightVals().get(i));
      }

      this.draftWildcards.clear();
      this.draftWildcards.addAll(body.wildcardPairs());
      this.draftTasks.clear();
      this.draftTasks.addAll(body.tasks());
      this.statusMessage = "Loaded '" + body.id() + "' into the draft. Apply or save to use it.";
      rebuild();
   }

   private boolean isDirty() {
      Set<String> liveFeatures = new LinkedHashSet<>();
      Set<String> livePowers = new LinkedHashSet<>();
      Set<String> liveWildcards = new LinkedHashSet<>();
      Set<String> liveTasks = new LinkedHashSet<>();

      for (Net.FeatureEntry e : this.snapshot.features()) {
         if (e.enabled()) {
            liveFeatures.add(e.id());
         }
      }

      for (Net.PowerEntry e : this.snapshot.powers()) {
         if (e.enabled()) {
            livePowers.add(e.id());
         }
      }

      for (Net.WildcardEntry e : this.snapshot.wildcards()) {
         if (e.enabled()) {
            liveWildcards.add(e.pool() + ":" + e.id());
         }
      }

      for (Net.TaskEntry e : this.snapshot.tasks()) {
         if (e.enabled()) {
            liveTasks.add(e.id());
         }
      }

      return this.draftLives != this.snapshot.startingLives()
         || !this.draftFeatures.equals(liveFeatures)
         || !this.draftPowers.equals(livePowers)
         || !this.draftWildcards.equals(liveWildcards)
         || !this.draftTasks.equals(liveTasks);
   }

   protected void init() {
      current = this;
      rebuild();
   }

   public void removed() {
      if (current == this) {
         current = null;
      }
   }

   private void setTab(Tab t) {
      this.tab = t;
      this.page = 0;
      this.search = "";
      rebuild();
   }

   private void rebuild() {
      this.clearWidgets();
      int w = this.width;
      int h = this.height;
      int tabW = Math.min(90, (w - 20) / 7);
      Tab[] tabs = Tab.values();

      for (int i = 0; i < tabs.length; i++) {
         Tab t = tabs[i];
         this.addRenderableWidget(
            Button.builder(Component.literal(label(t)), b -> setTab(t)).bounds(10 + i * tabW, 8, tabW - 2, 16).build()
         );
      }

      boolean searchable = this.tab == Tab.FEATURES || this.tab == Tab.POWERS || this.tab == Tab.WILDCARDS || this.tab == Tab.TASKS || this.tab == Tab.PRESETS;
      int listTop = 30;
      if (searchable) {
         this.searchBox = new EditBox(this.font, 10, 30, 200, 16, Component.literal("Search"));
         this.searchBox.setValue(this.search);
         this.searchBox.setResponder(s -> {
            this.search = s;
            this.page = 0;
         });
         this.addRenderableWidget(this.searchBox);
         listTop = 50;
      }

      int listBottom = h - (this.tab == Tab.CONTROL ? 10 : 46);

      switch (this.tab) {
         case FEATURES:
            buildFeaturesList(listTop, listBottom);
            break;
         case POWERS:
            buildPowersList(listTop, listBottom);
            break;
         case WILDCARDS:
            buildWildcardsList(listTop, listBottom);
            break;
         case TASKS:
            buildTasksList(listTop, listBottom);
            break;
         case GENERAL:
            buildGeneral(listTop);
            break;
         case PRESETS:
            buildPresetsList(listTop, listBottom);
            break;
         case CONTROL:
            buildControl(listTop, h - 10);
            break;
      }

      if (this.tab != Tab.CONTROL) {
         buildDraftBar(h);
      }

      if (this.saveDialog) {
         buildSaveDialog(w, h);
      }
   }

   private String label(Tab t) {
      return switch (t) {
         case FEATURES -> "Features";
         case POWERS -> "Powers";
         case WILDCARDS -> "Wildcards";
         case TASKS -> "Tasks";
         case GENERAL -> "General";
         case PRESETS -> "Presets";
         case CONTROL -> "Control";
      };
   }

   private boolean matches(String id, String name) {
      if (this.search.isEmpty()) {
         return true;
      }

      String q = this.search.toLowerCase();
      return id.toLowerCase().contains(q) || name.toLowerCase().contains(q);
   }

   private int rowsPerPage(int top, int bottom) {
      return Math.max(1, (bottom - top - 20) / ROW_H);
   }

   private void addPager(int top, int bottom, int total, int perPage) {
      int pages = Math.max(1, (total + perPage - 1) / perPage);
      if (this.page >= pages) {
         this.page = pages - 1;
      }

      if (pages > 1) {
         int y = top + perPage * ROW_H + 4;
         this.addRenderableWidget(Button.builder(Component.literal("< Prev"), b -> {
            if (this.page > 0) {
               this.page--;
               rebuild();
            }
         }).bounds(10, y, 60, 16).build());
         this.addRenderableWidget(Button.builder(Component.literal("Next >"), b -> {
            if (this.page < pages - 1) {
               this.page++;
               rebuild();
            }
         }).bounds(75, y, 60, 16).build());
      }
   }

   // ------------------------------------------------------------- Features

   private void buildFeaturesList(int top, int bottom) {
      List<Net.FeatureEntry> rows = new ArrayList<>();

      for (Net.FeatureEntry e : this.snapshot.features()) {
         if (matches(e.id(), e.name())) {
            rows.add(e);
         }
      }

      int perPage = rowsPerPage(top, bottom);
      int start = this.page * perPage;

      for (int i = start; i < Math.min(rows.size(), start + perPage); i++) {
         Net.FeatureEntry e = rows.get(i);
         int y = top + (i - start) * ROW_H;
         boolean on = this.draftFeatures.contains(e.id());
         this.addRenderableWidget(Button.builder(Component.literal((on ? "[ON] " : "[off] ") + e.name()), b -> {
            if (on) {
               this.draftFeatures.remove(e.id());
            } else {
               this.draftFeatures.add(e.id());
            }

            rebuild();
         }).bounds(10, y, 260, ROW_H - 2).build());
      }

      addPager(top, bottom, rows.size(), perPage);
   }

   // ------------------------------------------------------------- Powers

   private void buildPowersList(int top, int bottom) {
      List<Net.PowerEntry> rows = new ArrayList<>();

      for (Net.PowerEntry e : this.snapshot.powers()) {
         if (matches(e.id(), e.name())) {
            rows.add(e);
         }
      }

      int perPage = rowsPerPage(top, bottom);
      int start = this.page * perPage;

      for (int i = start; i < Math.min(rows.size(), start + perPage); i++) {
         Net.PowerEntry e = rows.get(i);
         int y = top + (i - start) * ROW_H;
         boolean on = this.draftPowers.contains(e.id());
         int weight = this.draftWeights.getOrDefault(e.id(), e.weight());
         this.addRenderableWidget(Button.builder(Component.literal((on ? "[ON] " : "[off] ") + e.name()), b -> {
            if (on) {
               this.draftPowers.remove(e.id());
            } else {
               this.draftPowers.add(e.id());
            }

            rebuild();
         }).bounds(10, y, 200, ROW_H - 2).build());
         this.addRenderableWidget(Button.builder(Component.literal("-"), b -> {
            this.draftWeights.put(e.id(), Math.max(0, weight - 1));
            rebuild();
         }).bounds(215, y, 16, ROW_H - 2).build());
         this.addRenderableWidget(Button.builder(Component.literal("w:" + weight), b -> {
         }).bounds(233, y, 40, ROW_H - 2).build());
         this.addRenderableWidget(Button.builder(Component.literal("+"), b -> {
            this.draftWeights.put(e.id(), weight + 1);
            rebuild();
         }).bounds(275, y, 16, ROW_H - 2).build());
      }

      addPager(top, bottom, rows.size(), perPage);
   }

   // ------------------------------------------------------------- Wildcards

   private void buildWildcardsList(int top, int bottom) {
      List<Net.WildcardEntry> rows = new ArrayList<>();

      for (Net.WildcardEntry e : this.snapshot.wildcards()) {
         if (matches(e.id(), e.name())) {
            rows.add(e);
         }
      }

      int perPage = rowsPerPage(top, bottom);
      int start = this.page * perPage;

      for (int i = start; i < Math.min(rows.size(), start + perPage); i++) {
         Net.WildcardEntry e = rows.get(i);
         int y = top + (i - start) * ROW_H;
         String key = e.pool() + ":" + e.id();
         boolean on = this.draftWildcards.contains(key);
         this.addRenderableWidget(
            Button.builder(Component.literal((on ? "[ON] " : "[off] ") + "[" + e.pool() + "] " + e.name()), b -> {
               if (on) {
                  this.draftWildcards.remove(key);
               } else {
                  this.draftWildcards.add(key);
               }

               rebuild();
            }).bounds(10, y, 300, ROW_H - 2).build()
         );
      }

      addPager(top, bottom, rows.size(), perPage);
   }

   // ------------------------------------------------------------- Tasks

   private void buildTasksList(int top, int bottom) {
      List<Net.TaskEntry> rows = new ArrayList<>();

      for (Net.TaskEntry e : this.snapshot.tasks()) {
         if (matches(e.id(), e.text())) {
            rows.add(e);
         }
      }

      int perPage = rowsPerPage(top, bottom);
      int start = this.page * perPage;

      for (int i = start; i < Math.min(rows.size(), start + perPage); i++) {
         Net.TaskEntry e = rows.get(i);
         int y = top + (i - start) * ROW_H;
         boolean on = this.draftTasks.contains(e.id());
         String tag = "[" + e.difficulty() + (e.friendsOnly() ? "/friends" : "") + "] ";
         this.addRenderableWidget(
            Button.builder(Component.literal((on ? "[ON] " : "[off] ") + tag + e.id()), b -> {
               if (on) {
                  this.draftTasks.remove(e.id());
               } else {
                  this.draftTasks.add(e.id());
               }

               rebuild();
            }).bounds(10, y, 340, ROW_H - 2).build()
         );
      }

      addPager(top, bottom, rows.size(), perPage);
   }

   // ------------------------------------------------------------- General

   private void buildGeneral(int top) {
      this.addRenderableWidget(Button.builder(Component.literal("-"), b -> {
         this.draftLives = Math.max(1, this.draftLives - 1);
         rebuild();
      }).bounds(10, top, 20, ROW_H).build());
      this.addRenderableWidget(Button.builder(Component.literal("Starting lives: " + this.draftLives), b -> {
      }).bounds(32, top, 160, ROW_H).build());
      this.addRenderableWidget(Button.builder(Component.literal("+"), b -> {
         this.draftLives = Math.min(20, this.draftLives + 1);
         rebuild();
      }).bounds(194, top, 20, ROW_H).build());
   }

   // ------------------------------------------------------------- Presets

   private void buildPresetsList(int top, int bottom) {
      List<Net.PresetEntry> rows = new ArrayList<>();

      for (Net.PresetEntry e : this.snapshot.presets()) {
         if (matches(e.id(), e.name())) {
            rows.add(e);
         }
      }

      int perPage = rowsPerPage(top, bottom);
      int start = this.page * perPage;

      for (int i = start; i < Math.min(rows.size(), start + perPage); i++) {
         Net.PresetEntry e = rows.get(i);
         int y = top + (i - start) * ROW_H;
         String tag = (e.active() ? "* " : "") + e.name() + (e.builtin() ? " (builtin)" : "");
         this.addRenderableWidget(Button.builder(Component.literal(tag), b -> {
         }).bounds(10, y, 180, ROW_H - 2).build());
         this.addRenderableWidget(Button.builder(Component.literal("Load"), b -> ClientPlayNetworking.send(new Net.AdminLoadPreset(e.id())))
            .bounds(194, y, 50, ROW_H - 2)
            .build());
         this.addRenderableWidget(
            Button.builder(Component.literal("Dup"), b -> ClientPlayNetworking.send(new Net.AdminDuplicatePreset(e.id(), e.id() + "_copy", e.name() + " (copy)")))
               .bounds(247, y, 40, ROW_H - 2)
               .build()
         );
         if (!e.builtin() && !e.active()) {
            this.addRenderableWidget(
               Button.builder(Component.literal("Delete"), b -> ClientPlayNetworking.send(new Net.AdminDeletePreset(e.id()))).bounds(290, y, 50, ROW_H - 2).build()
            );
         }
      }

      addPager(top, bottom, rows.size(), perPage);
      this.addRenderableWidget(
         Button.builder(Component.literal("Save current draft as preset..."), b -> {
            this.saveDialog = true;
            rebuild();
         }).bounds(10, bottom + 4, 220, 18).build()
      );
   }

   private void buildSaveDialog(int w, int h) {
      int boxW = 220;
      int left = (w - boxW) / 2;
      int top = h / 2 - 30;
      this.saveIdBox = new EditBox(this.font, left, top, boxW, 16, Component.literal("id"));
      this.saveIdBox.setMaxLength(32);
      this.addRenderableWidget(this.saveIdBox);
      this.saveNameBox = new EditBox(this.font, left, top + 20, boxW, 16, Component.literal("name"));
      this.saveNameBox.setMaxLength(48);
      this.addRenderableWidget(this.saveNameBox);
      this.addRenderableWidget(Button.builder(Component.literal("Save"), b -> {
         String id = this.saveIdBox.getValue().trim();
         String name = this.saveNameBox.getValue().trim();
         if (!id.isEmpty()) {
            ClientPlayNetworking.send(
               new Net.AdminSavePreset(
                  id,
                  name.isEmpty() ? id : name,
                  this.draftLives,
                  new ArrayList<>(this.draftFeatures),
                  new ArrayList<>(this.draftPowers),
                  new ArrayList<>(this.draftWeights.keySet()),
                  new ArrayList<>(this.draftWeights.values()),
                  new ArrayList<>(this.draftWildcards),
                  new ArrayList<>(this.draftTasks)
               )
            );
            this.saveDialog = false;
            rebuild();
         }
      }).bounds(left, top + 42, 100, 18).build());
      this.addRenderableWidget(Button.builder(Component.literal("Cancel"), b -> {
         this.saveDialog = false;
         rebuild();
      }).bounds(left + 110, top + 42, 110, 18).build());
   }

   // ------------------------------------------------------------- draft bar

   private void buildDraftBar(int h) {
      int y = h - 40;
      boolean dirty = isDirty();
      this.addRenderableWidget(Button.builder(Component.literal("Apply now"), b -> {
         if (this.snapshot.sessionRunning()) {
            this.statusMessage = "A session is running. Settings can only be changed between sessions.";
            rebuild();
            return;
         }

         ClientPlayNetworking.send(
            new Net.AdminApply(
               this.draftLives,
               new ArrayList<>(this.draftFeatures),
               new ArrayList<>(this.draftPowers),
               new ArrayList<>(this.draftWeights.keySet()),
               new ArrayList<>(this.draftWeights.values()),
               new ArrayList<>(this.draftWildcards),
               new ArrayList<>(this.draftTasks)
            )
         );
      }).bounds(10, y, 100, 18).build());
      this.addRenderableWidget(Button.builder(Component.literal("Save as preset..."), b -> {
         this.saveDialog = true;
         rebuild();
      }).bounds(115, y, 140, 18).build());
      this.addRenderableWidget(Button.builder(Component.literal("Discard"), b -> {
         seedDraft();
         this.statusMessage = "";
         rebuild();
      }).bounds(260, y, 80, 18).build());
      String msg = !this.statusMessage.isEmpty() ? this.statusMessage : dirty ? "Unsaved changes" : "No changes";
      this.addRenderableWidget(Button.builder(Component.literal(msg), b -> {
      }).bounds(345, y, 300, 18).build());
   }

   // ------------------------------------------------------------- Control

   private void buildControl(int top, int bottom) {
      this.addRenderableWidget(Button.builder(Component.literal("Wildcards"), b -> {
         this.controlTab = ControlTab.WILDCARD;
         this.page = 0;
         rebuild();
      }).bounds(10, top, 90, 16).build());
      this.addRenderableWidget(Button.builder(Component.literal("Powers"), b -> {
         this.controlTab = ControlTab.POWER;
         this.page = 0;
         rebuild();
      }).bounds(105, top, 90, 16).build());
      this.addRenderableWidget(Button.builder(Component.literal("Tasks"), b -> {
         this.controlTab = ControlTab.TASK;
         this.page = 0;
         rebuild();
      }).bounds(200, top, 90, 16).build());
      int innerTop = top + 20;
      switch (this.controlTab) {
         case WILDCARD:
            buildControlWildcard(innerTop, bottom);
            break;
         case POWER:
            buildControlPower(innerTop, bottom);
            break;
         case TASK:
            buildControlTask(innerTop, bottom);
            break;
      }
   }

   private void buildControlWildcard(int top, int bottom) {
      String active = this.snapshot.activeWildcardId();
      this.addRenderableWidget(
         Button.builder(Component.literal(active.isEmpty() ? "No wildcard active" : "Active: " + active), b -> {
         }).bounds(10, top, 200, 16).build()
      );
      this.addRenderableWidget(Button.builder(Component.literal("End active"), b -> ClientPlayNetworking.send(new Net.AdminWildcardNow("", false)))
         .bounds(215, top, 90, 16)
         .build());
      if (this.snapshot.dealPending()) {
         this.addRenderableWidget(
            Button.builder(Component.literal("Deal pending (" + this.snapshot.dealLabel() + ") - planning next still works"), b -> {
            }).bounds(10, top + 18, 300, 16).build()
         );
      }

      this.addRenderableWidget(
         Button.builder(
            Component.literal(this.plannedWildcardSel.isEmpty() ? "Next session: random" : "Planned: " + String.join(", ", this.plannedWildcardSel)),
            b -> {
            }
         ).bounds(10, top + 36, 300, 16).build()
      );
      this.addRenderableWidget(Button.builder(Component.literal("Clear planned"), b -> {
         this.plannedWildcardSel = new ArrayList<>();
         ClientPlayNetworking.send(new Net.AdminWildcardNext(this.plannedWildcardSel));
      }).bounds(315, top + 36, 100, 16).build());
      int listTop = top + 58;
      List<Net.WildcardEntry> rows = new ArrayList<>();

      for (Net.WildcardEntry e : this.snapshot.wildcards()) {
         if (e.enabled()) {
            rows.add(e);
         }
      }

      int perPage = rowsPerPage(listTop, bottom);
      int start = this.page * perPage;

      for (int i = start; i < Math.min(rows.size(), start + perPage); i++) {
         Net.WildcardEntry e = rows.get(i);
         int y = listTop + (i - start) * ROW_H;
         boolean planned = this.plannedWildcardSel.contains(e.id());
         this.addRenderableWidget(Button.builder(Component.literal("[" + e.pool() + "] " + e.name()), b -> {
         }).bounds(10, y, 180, ROW_H - 2).build());
         this.addRenderableWidget(Button.builder(Component.literal("Start now"), b -> ClientPlayNetworking.send(new Net.AdminWildcardNow(e.id(), true)))
            .bounds(195, y, 70, ROW_H - 2)
            .build());
         this.addRenderableWidget(Button.builder(Component.literal(planned ? "Planned" : "Plan"), b -> {
            if (planned) {
               this.plannedWildcardSel.remove(e.id());
            } else {
               this.plannedWildcardSel.add(e.id());
            }

            ClientPlayNetworking.send(new Net.AdminWildcardNext(this.plannedWildcardSel));
            rebuild();
         }).bounds(268, y, 60, ROW_H - 2).build());
      }

      addPager(listTop, bottom, rows.size(), perPage);
   }

   private void buildPlayerPicker(int y) {
      List<String> online = this.snapshot.onlinePlayers();
      this.addRenderableWidget(
         Button.builder(Component.literal(this.selectedPlayer.isEmpty() ? "Pick a player" : this.selectedPlayer), b -> {
            if (online.isEmpty()) {
               return;
            }

            int idx = online.indexOf(this.selectedPlayer);
            this.selectedPlayer = online.get((idx + 1) % online.size());
            ClientPlayNetworking.send(new Net.AdminPlayerQuery(this.selectedPlayer));
            rebuild();
         }).bounds(10, y, 150, 16).build()
      );
   }

   private void buildControlPower(int top, int bottom) {
      buildPlayerPicker(top);
      if (this.selectedPlayer.isEmpty() || this.playerState == null) {
         return;
      }

      this.addRenderableWidget(Button.builder(Component.literal("Clear all"), b -> {
         ClientPlayNetworking.send(new Net.AdminPowerAction(this.selectedPlayer, "clear", ""));
      }).bounds(165, top, 80, 16).build());
      List<String> owned = this.playerState.powerIds();
      List<Integer> levels = this.playerState.powerLevels();
      StringBuilder ownedText = new StringBuilder();

      for (int i = 0; i < owned.size(); i++) {
         if (i > 0) {
            ownedText.append(", ");
         }

         ownedText.append(owned.get(i)).append(" x").append(levels.get(i));
      }

      this.addRenderableWidget(Button.builder(Component.literal(owned.isEmpty() ? "No powers" : ownedText.toString()), b -> {
      }).bounds(10, top + 18, 400, 16).build());
      int listTop = top + 38;
      List<Net.PowerEntry> rows = new ArrayList<>();

      for (Net.PowerEntry e : this.snapshot.powers()) {
         if (e.enabled()) {
            rows.add(e);
         }
      }

      int perPage = rowsPerPage(listTop, bottom);
      int start = this.page * perPage;

      for (int i = start; i < Math.min(rows.size(), start + perPage); i++) {
         Net.PowerEntry e = rows.get(i);
         int y = listTop + (i - start) * ROW_H;
         this.addRenderableWidget(Button.builder(Component.literal(e.name()), b -> {
         }).bounds(10, y, 200, ROW_H - 2).build());
         this.addRenderableWidget(
            Button.builder(Component.literal("Give"), b -> ClientPlayNetworking.send(new Net.AdminPowerAction(this.selectedPlayer, "give", e.id())))
               .bounds(215, y, 50, ROW_H - 2)
               .build()
         );
         this.addRenderableWidget(
            Button.builder(Component.literal("Remove"), b -> ClientPlayNetworking.send(new Net.AdminPowerAction(this.selectedPlayer, "remove", e.id())))
               .bounds(268, y, 60, ROW_H - 2)
               .build()
         );
      }

      addPager(listTop, bottom, rows.size(), perPage);
   }

   private void buildControlTask(int top, int bottom) {
      buildPlayerPicker(top);
      if (this.selectedPlayer.isEmpty() || this.playerState == null) {
         return;
      }

      String cur = this.playerState.currentTaskId();
      this.addRenderableWidget(
         Button.builder(Component.literal(cur.isEmpty() ? "No current task" : "Current: " + cur), b -> {
         }).bounds(165, top, 200, 16).build()
      );
      this.addRenderableWidget(Button.builder(Component.literal("Pass"), b -> ClientPlayNetworking.send(new Net.AdminTaskAction(this.selectedPlayer, "pass", "")))
         .bounds(10, top + 18, 60, 16)
         .build());
      this.addRenderableWidget(Button.builder(Component.literal("Fail"), b -> ClientPlayNetworking.send(new Net.AdminTaskAction(this.selectedPlayer, "fail", "")))
         .bounds(75, top + 18, 60, 16)
         .build());
      int listTop = top + 38;
      List<Net.TaskEntry> rows = new ArrayList<>();

      for (Net.TaskEntry e : this.snapshot.tasks()) {
         if (e.enabled()) {
            rows.add(e);
         }
      }

      int perPage = rowsPerPage(listTop, bottom);
      int start = this.page * perPage;

      for (int i = start; i < Math.min(rows.size(), start + perPage); i++) {
         Net.TaskEntry e = rows.get(i);
         int y = listTop + (i - start) * ROW_H;
         this.addRenderableWidget(Button.builder(Component.literal(e.id()), b -> {
         }).bounds(10, y, 180, ROW_H - 2).build());
         this.addRenderableWidget(
            Button.builder(Component.literal("Assign"), b -> ClientPlayNetworking.send(new Net.AdminTaskAction(this.selectedPlayer, "assign", e.id())))
               .bounds(195, y, 60, ROW_H - 2)
               .build()
         );
         this.addRenderableWidget(
            Button.builder(Component.literal("Plan next"), b -> ClientPlayNetworking.send(new Net.AdminTaskPlan(this.selectedPlayer, e.id(), false)))
               .bounds(258, y, 70, ROW_H - 2)
               .build()
         );
         this.addRenderableWidget(
            Button.builder(Component.literal("Plan ALL"), b -> ClientPlayNetworking.send(new Net.AdminTaskPlan("", e.id(), true)))
               .bounds(331, y, 65, ROW_H - 2)
               .build()
         );
      }

      addPager(listTop, bottom, rows.size(), perPage);
   }

   // ------------------------------------------------------------- render

   public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
      super.extractRenderState(g, mouseX, mouseY, delta);
      g.fill(0, 0, this.width, this.height, -1744830464);
      g.centeredText(this.font, Component.literal("PecoLife Admin").withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD), this.width / 2, 2, -1);
   }

   public boolean isPauseScreen() {
      return false;
   }
}
