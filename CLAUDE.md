# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## What this is

PecoLife is a Fabric mod for Minecraft (targets `~26.2` per `fabric.mod.json`, Java 25+).
It's a "death game" PvP mod: players have 6 lives; dying sends them to a pocket
dimension (The Inbetween) to pick a permanent powerup from a statue, then back to
spawn; a per-session Boogeyman is chosen with a fail penalty into a second pocket
dimension (The Judgement); eliminated players go to a Gallery; there's an endgame
(End Fight / Ascension Chamber / the Watchers' deal); wildcards (temporary global
modifiers) roll periodically; and a Season Selector (`Seasons.java`) turns whole
feature groups, specific powers, wildcard pools, and task pools on/off per season via
JSON presets in `data/pecolife/seasons/`.

**Important provenance note:** this source tree was reconstructed by decompiling the
shipped mod jar (Vineflower) — the original hand-written source was not available.
Class/method names and control flow follow the real mod closely, but some local
variable names or minor structural details may be decompiler artifacts rather than the
author's original code. The `build.gradle` / `gradle.properties` toolchain versions
(Loom version, Yarn mappings, Minecraft/Fabric API versions) are best-effort guesses
copied from `fabric.mod.json`'s `depends` block — they have **not** been verified
against a real Loom/Minecraft-26.2 toolchain in this environment, since none was
available when the project was assembled. Verify/correct them against a real dev
environment before trusting `./gradlew build` output.

## Commands

- `./gradlew build` — compile + build the mod jar (Fabric Loom). Unverified in this
  environment (see provenance note above).
- `./gradlew runServer` — launch a dev Minecraft server with the mod loaded (Loom run
  config in `build.gradle`).
- `./gradlew runClient` — launch a dev client.
- No test suite exists in this repo.

## Architecture

### Package layout
- `com.deathdimension` — all server-authoritative game logic, one class per subsystem
  (see below). `DeathDimension` is the `ModInitializer` entrypoint; it wires up the
  cross-cutting player-death/respawn/damage event listeners and calls every other
  subsystem's `register()`.
- `com.deathdimension.power` — the "Power" system: `Power` is the base class for a
  permanent per-player ability (e.g. `AirDash`, `Climb`, `Ward`); `Powers` is the
  registry + tick/key-input dispatcher + network sync. `Perk` (in the parent package)
  is the umbrella interface implemented by `Power`, `Buff`, `Upgrade`, and `Ability` —
  all four are things the In-Between statue can hand out.
- `com.deathdimension.client` — client-only rendering, HUD, keybinds, screens. Mirrors
  server state via `Net` payloads rather than querying the server directly.
- `com.deathdimension.mixin.client` — Mixins into vanilla player/entity/renderer
  classes (injected per `pecolife.mixins.json`); used for render-state hooks the
  Fabric API doesn't expose directly (e.g. `AvatarRenderStateMixin`,
  `LivingEntityMixin`).

### Networking
All client/server messages are `CustomPacketPayload` records nested inside `Net.java`,
each with a `Type` + hand-rolled `StreamCodec`. There's no automatic serialization —
new payloads follow the existing pattern exactly (write/read primitives, varint-prefixed
collections) and must be registered in `Net.register()` via `PayloadTypeRegistry`.

### Persistence
World-scoped state that must survive a restart uses `SavedData`/`SavedDataType` on
`server.overworld().getDataStorage()`, one small `Data` inner class per subsystem
(`Border.Data`, `SeasonStart.Data`, `Watchers.Data`, `Seasons.Data`, etc.), each with a
Mojang `Codec`. Smaller static JSON config (wildcard tuning, task definitions, power
tuning, season presets) is read directly via Gson from classpath resources under
`data/pecolife/...` — see `WcConfig.java` / `PowerConfig.java` for the pattern.

### The Season Selector (`Seasons.java`)
This is the newest subsystem and sits as a gate in front of every other feature rather
than owning game logic itself. Each season is a `Seasons.Preset` (parsed from
`data/pecolife/seasons/<id>.json`, overridable/extendable by
`config/pecolife-seasons/<id>.json` at runtime) listing which feature IDs, statue
powers, wildcard-pool entries, and task groups are active, plus starting lives. Every
other subsystem's entry points (command executors, tick/event listeners, networking
receivers, client rendering, keybinds) call `Seasons.isEnabled("<feature_id>")` /
`Seasons.isPowerAllowed(...)` / `Seasons.isWildcardAllowed(...)` as a guard — disabled
features and powers still exist in a player's save data (nothing is deleted) but stop
doing anything and stop rendering until a later season re-enables them. The feature ID
list and its dependency graph (e.g. `ascension_deal` requires `end_fight` + `wildcards`)
live as constants at the top of `Seasons.java`. `SeasonsClient.java` is the client-side
mirror, kept in sync via the `Net.SeasonSync` payload sent on join and on any season
change.

New features added to the mod in the future should get a feature ID added to
`Seasons.FEATURE_IDS` (and a dependency entry if applicable) and should guard their own
entry points the same way the existing ones do, rather than being unconditionally
active.
