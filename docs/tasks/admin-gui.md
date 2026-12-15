# Task: In-game admin GUI to turn anything on or off, and choose wildcards, powers and tasks

> Put this file in the mod repo at `docs/tasks/admin-gui.md`, then tell Claude Code: "do docs/tasks/admin-gui.md".

## Context
- This is the PecoLife mod: **Fabric, Minecraft 26.2** (unobfuscated, Mojang names). Every player has the mod, so a client screen is fine.
- This builds on the **season selector** (`docs/tasks/season-selector.md`): the feature registry, the per-season lists of powers, wildcards and tasks, the preset files, dependencies and the "only between sessions" rule. **Do that task first.** This GUI is a visual front end for the same system. It must not add a second way of storing settings.
- Before writing code, list the screens and packets you'll add and confirm them with me.

## Goal
An op opens one screen in-game and can turn **any feature, power, wildcard or task** on or off, then apply it or save it as a preset, without editing files.

## Requirements

### 1. Opening it
- `/peco admin` opens the screen. There's also a keybind, default **unbound**, in the PecoLife category.
- **Ops only.** The server checks permission when it's opened **and** on every change sent. Non-ops get "You don't have permission".
- On opening, the client asks the server for the current state (active preset, enabled features, lists, the registry of everything available, and whether a session is running).

### 2. Layout
A full-screen GUI in the PecoLife style (dark background, purple accents) with **tabs** across the top:

| Tab | Shows |
|---|---|
| **Features** | Every feature in the registry: name, short description and an on/off toggle. |
| **Powers** | Every statue power: its display item icon, name, description, an on/off toggle and a **weight** number field. |
| **Wildcards** | Every wildcard, grouped under **Watcher**, **Peco** and **Chaos**: name, flavour line and an on/off toggle. |
| **Tasks** | Every statue task, grouped by **easy, hard, foreshadowing, friends, red**: task text, item icons and an on/off toggle. Each group has an "all on" / "all off" toggle. |
| **General** | Starting lives (a number field, 1–20) and anything else in the preset format. |
| **Presets** | Every preset (built-in and config), marking the active one, with **Load**, **Duplicate** and **Delete** (config presets only). |
| **Control** | Choose exactly which wildcards, powers and tasks happen (section 4). |

- **Search box** at the top of each tab, filtering by name or ID.
- **Scrolling lists**, so long lists (like the 58 tasks) work.
- Each row shows its **ID** in small grey text, for reference.
- Hovering a row shows its full description as a tooltip.

### 3. Editing
- Changes are a **draft** at first: toggling things doesn't change the game yet. A bar at the bottom shows "**X unsaved changes**", with buttons:
  - **Apply now**: sends the draft to the server, which applies it as the active season settings. Use the season selector's rules: **refused while a session is running**, with the reason shown in the GUI.
  - **Save as preset…**: asks for a preset ID and name, then saves the draft to `config/pecolife/seasons/<id>.json`. It doesn't apply it.
  - **Discard**: drops the draft.
- **Dependencies:** if a toggle would break a dependency (for example turning on `ascension_deal` without `end_fight`), show a warning on that row and **disable Apply** until it's fixed. Offer a one-click "**Also turn on End Fight**" fix.
- **Turning a feature off** greys out its powers, wildcards and tasks in the other tabs (they stay toggleable, but show "feature off").
- Closing the screen with unsaved changes asks: "Discard changes?"

### 4. Control tab: choose what happens
Unlike the other tabs, these act **immediately**, through the existing commands' code paths. They're allowed **during a session**, because they're game-master actions.

**Wildcards**
- **Next session:** pick one or more wildcards (multi-select from the enabled ones) to be used at the **next session start**, instead of a random pick. This overrides the random pick and the revenge rule, but **not** a pending Ascension deal: if one is pending, show that and ask for confirmation to override it. There's a **Clear** button to go back to random.
- **Right now:** buttons to **Start** any enabled wildcard now (like `/peco wildcard set`), and **End** any active one. Show the active wildcards at the top.

**Powers**
- Pick a **player** (dropdown of online players), then see their current powers and stack counts.
- **Give** any enabled power (choose it from a list with icons), **Remove** one stack, or **Clear all**.
- **Next statue visit:** choose the exact options that player will be offered the next time they're at the statue (2 options, or 3 if their rules allow), instead of random ones. Show a "planned" marker on that player until it's used.

**Tasks**
- Pick a **player**, then see their current task and progress.
- **Assign** any enabled task (searchable list, grouped), replacing their current one, with a new book.
- **Pass** or **Fail** their current task by hand (applies the normal reward or penalty).
- **Next session:** choose the task each player will get at the next session start, instead of a random one. An "**Assign to all**" list sets everyone at once.

**Rules for all of these**
- Only enabled items can be chosen; disabled ones are shown greyed out with "off this season".
- Validate everything on the server (op only, the player exists and is online where needed, the item is enabled).
- Save planned choices (next-session wildcards, planned statue options, planned tasks) in world saved data, so they survive restarts, and clear each once it's used.
- Log every action to the server log and to ops in chat, for example `[PecoLife] {op} planned wildcard the_fog for next session`.
- Matching commands (op only), so the same can be done without the GUI:
  - `/peco wildcard next <id...>` and `/peco wildcard next clear`;
  - `/peco power give|remove|clear <player> [id]`;
  - `/peco power plan <player> <id> <id> [id]`;
  - `/peco tasks give <player> <id>`;
  - `/peco tasks pass|fail <player>`;
  - `/peco tasks plan <player> <id>`.

### 5. Server side
- One packet carries the full draft. The server validates **everything**: op permission, IDs that exist, number ranges, dependencies and the session rule. It answers with OK or a list of errors, which the GUI shows.
- Applying uses exactly the same code path as `/peco season select`, including cleanup (ending wildcards, despawning snails, moving players out of disabled dimensions).
- **Log** every applied change to the server log and to ops in chat: `[PecoLife] {op} changed settings: +2 features, -1 wildcard…`.
- After applying, re-sync all clients (enabled features, visuals and keybinds), as the season selector does.

### 6. Nice to have (only if simple)
- An "**Only show changes**" filter.
- A "**Compare with preset**" dropdown that highlights the differences from another preset.

## Done when
- `./gradlew build` passes.
- In `runServer` with an op client and a non-op client:
  - the op opens the GUI with `/peco admin`; the non-op is refused, and is also refused if they send the packet another way;
  - every tab lists everything from the registry, and search works;
  - toggling and weight changes stay a draft until **Apply now**, then take effect exactly like `/peco season select`;
  - Apply is refused during a session, and with a broken dependency (the fix button works);
  - **Save as preset** writes a file that appears in the Presets tab and in `/peco season list`;
  - the change is logged in the server log and shown to ops;
  - Control tab: planning wildcards for the next session works (and warns about a pending deal); starting and ending wildcards now works; giving, removing and planning powers for a player works and the planned options appear at their next statue visit; assigning, passing, failing and planning tasks works; planned choices survive a restart and clear after use; the matching commands do the same.
- Nothing changes about how the features themselves work.
