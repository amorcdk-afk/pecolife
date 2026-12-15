# Task: New wildcard, "The Patient Ones" (Wild Life-style snails)

> Put this file in the mod repo at `docs/tasks/wildcard-snails.md`, then tell Claude Code: "do docs/tasks/wildcard-snails.md".

## Context
- This is the PecoLife mod: **Fabric, Minecraft 26.2** (unobfuscated, Mojang names). **Every player has the mod**, so a custom entity with its own model and texture is fine.
- The **wildcard system** already exists (pools, announcements, several wildcards active at once, `/peco wildcard set <id>`). Add this as a **new wildcard in the Watcher pool**, using the same interface.
- Mat0u5's Life Series mod has its own snails, but only inside its Wild Life series. **Don't depend on them or call them.** Build our own snail entity so it works on PecoLife. If the Life Series mod's snails are active at the same time, don't conflict with them.
- Reuse the Watcher message styles, the lives system (through the Life Series mod), the statue and the Gallery.
- Before writing code, list the hooks you'll use and confirm them with me, **including the assumptions at the bottom**.

## Wildcard
| ID | Name | Flavour |
|---|---|---|
| `the_patient_ones` | The Patient Ones | "We are patient. So are they." |

Lore: the Watchers send each player a slow, unstoppable snail. It never hurries and never gives up.

## Requirements

### 1. One snail per player
- When the wildcard starts, every alive, non-spectator player gets **their own snail**, spawned 40–60 blocks away from them, out of sight if possible.
- Players who join while it's active get a snail too.
- A snail only ever hunts **its own player**, and ignores everyone else.
- Players in the Gallery, the Judgement, the Ascension Chamber or the In-between have no active snail. Their snail waits where it was, and resumes when they're back in the overworld.

### 2. Snail behaviour
- **Speed:** slow, about **0.6× a player's walking speed**. You can always outrun it, but never lose it.
- **Pathfinding:** it walks towards its player and climbs walls like a spider. If it can't find a path, it slowly floats straight towards them through the air (about 0.4 blocks/s), and passes through blocks while floating.
- **Water and lava:** swims through both at the same slow speed, and isn't harmed.
- **Too far away:** if it's more than **120 blocks** away, or in another dimension, it teleports to a random spot 50–70 blocks from its player, with a soft Watcher whisper to that player: "It found you again."
- **Can't be stopped:** invulnerable to every kind of damage, can't be pushed, leashed or ridden, and doesn't despawn.
- **Touch:** if the snail touches its player (hitboxes overlap), that player **dies**, with the death message `{player} was caught by {snailName}`. This counts as a normal death: they lose a life and go to the statue.
- After a kill, the snail despawns with glass shard particles and respawns 60–80 blocks away after **30 s**.

### 3. Warnings
- **Within 16 blocks:** a slow, quiet heartbeat for its player only, getting faster as the snail gets closer.
- **Within 6 blocks:** a soft dark-purple vignette at the edge of the screen (client) and the action bar shows `{snailName} is close…`.
- Other players see snails as normal mobs, with no warnings.

### 4. Look and names
- **The model is made by me in Blockbench.** Don't design your own model. Use mine from `assets/pecolife/models/entity/snail/` (I'll put the files there), and the texture from `assets/pecolife/textures/entity/snail/default.png`.
  - The files are a **Blockbench "Modded Entity" Java export** (a `.java` model class, Mojang mappings). Adapt it to 26.2 if needed, and register it as the snail's model layer. **No GeckoLib.**
  - Until my files are there, use a simple placeholder cube model, so everything else can be built and tested.
- Keep these effects as code, separate from the model: a slow glass shimmer on the shell, and a faint trail of crying-obsidian particles behind it.
- **Per-player skins:** if `assets/pecolife/textures/entity/snail/<username>.png` exists, use it for that player's snail. It must use the same texture layout as `default.png`.
- **Situational gear (Wild Life style):** the snail automatically puts on gear depending on what it's doing. Nothing is chosen by players.

  | State | Gear | Animation |
  |---|---|---|
  | **Flying** (floating with no path) | A **propeller (helicopter) hat** | The propeller spins; the snail bobs gently up and down. |
  | **Falling** (moving down more than 2 blocks) | The **propeller hat** | The propeller spins fast, slowing its fall to a gentle drift. It takes no fall damage anyway. |
  | **Teleporting closer** | — | The propeller hat pops on, spins, and the snail fades out and back in. |
  | **Normal walking** | Nothing | Normal walk. |

  - Gear switches on and off smoothly: it pops in with a small scale-up over about 0.2 s, and pops off the same way when the state ends.
  - **Falling physics:** while falling with the propeller hat, cap its fall speed at about 0.15 blocks per tick, so it drifts down slowly like in Wild Life. On landing, the hat pops off.
  - **Models:** I'll make the propeller hat in Blockbench as a group under **`head`** in the snail model. **It's the only piece of gear.** Until my model is in `assets/pecolife/models/entity/snail/`, use a simple placeholder shape.
  - Everyone sees the gear (sync the snail's current state to clients).
- **Animation (all in code, in the model's `setupAnim`, no GeckoLib):**
  - **Bone names in my model:** `root`, `body`, `shell`, `head`, `eye_left`, `eye_right`, and the gear bone `propeller_hat` (with a child `propeller`) under `head`. If a bone is missing, skip its animation instead of crashing.
  - **Sync to the render state:** the server sends the snail's state (`walking`, `floating`, `falling`, `underwater`, `climbing`, `teleporting`, `despawning`), and the renderer copies it into the render state each frame.
  - **Animations:**

    | Animation | When | What moves |
    |---|---|---|
    | Idle breathing | Always | `body` slowly grows and shrinks about 3% on a ~3 s cycle. |
    | Eye wobble | Always | `eye_left` and `eye_right` sway gently (±0.15 rad), slightly out of step with each other; faster and wider while it's within 16 blocks of its player, like it's "looking". |
    | Walk squish | Walking | `body` stretches and squashes forward along its length (±5%), scaled by walk speed; `shell` rocks slightly side to side. |
    | Propeller spin | Flying or falling | `propeller` spins around Y: medium speed while flying, fast while rising or falling. |
    | Float bob | Flying | `root` bobs up and down about 1.5 pixels on a ~2 s cycle. |
    | Swim sway | Underwater | `root` sways side to side slowly. |
    | Climb wobble | Climbing | `body` wobbles slightly left and right with each step. |
    | Gear pop | Any gear appearing or disappearing | The gear bone scales 0 → 1.15 → 1 over ~5 ticks when it appears, and 1 → 0 over ~3 ticks when it leaves. |
    | Teleport fade | Teleporting | The propeller hat pops on, then the whole snail scales down to 0 with a spin, and back up at the new spot. |
    | Despawn sink | Kill or wildcard end | The snail sinks into the ground over 1 s while shrinking. |

  - All motion is smooth: use the frame's partial tick, so nothing stutters.
  - Put the animation speeds and sizes in `snails.json`, so they can be tuned without code changes.
- **Players can upload their own snail skin:**
  - **How a player uploads, through their config folder:** the player puts their skin at **`config/pecolife/snail_skin.png`** on their computer. The mod uploads it **automatically** when they join the server, and again whenever the file changes while they're online (watch the file and check about every 10 s). No file picker and no upload command.
    - If the file is deleted, nothing changes on the server. `/peco snail skin reset` goes back to the default.
    - The client config `config/pecolife/client.json` gets `"uploadSnailSkin": true` (default), to turn auto-upload off.
  - **Template:** on first launch, the mod saves `config/pecolife/snail_template.png` (the default texture layout, gear included) for players to paint over and save as `snail_skin.png`.
  - **Checks on the client and again on the server:** it must be a valid PNG with **exactly the same size as `default.png`**, and no larger than 64 KB. Re-encode the image on the server rather than storing the uploaded bytes as they are.
  - **Sending:** upload in small chunks through the mod's own network packets; don't block the game while uploading. Limit each player to one upload every 5 minutes.
  - **Approval:** controlled by the server config `config/pecolife/server.json`, `"requireSnailSkinApproval": true` (default). With it on, new skins are **pending** until an op approves them; with it off, valid skins go live straight away. Until then, only the uploader sees their new skin; everyone else sees the default. Ops get a chat message `[Snail skin] {player} uploaded a skin` with clickable **[Preview]**, **[Approve]** and **[Deny]**.
    - **[Preview]** shows that skin on the op's own snail view for 60 s, so they can check it in-game.
    - Also: `/peco snail skin pending` lists all pending skins, with the same buttons.
  - **Storage:** save approved and pending skins on the server in the world folder (`<world>/pecolife/snail_skins/<uuid>.png`), not in the mod jar. Keep the last approved skin while a new one is pending.
  - **Distribution:** when a player's snail first appears for a client, that client asks the server for the approved skin and caches it (by a hash, so it only downloads again when the skin changes).
  - **Other commands:** `/peco snail skin reset` (back to default), and for ops `/peco snail skin remove <player>`.
  - Admin-supplied skins in `assets/pecolife/textures/entity/snail/<username>.png` still work and count as approved, but an uploaded approved skin takes priority.
- **Names:** each snail has a name tag shown above it, owned by its player. The default is a random name from a list in `snails.json` (for example "Gary", "Patience", "Slow Death", "Mr. Shell", "The Inevitable").
  - `/peco snail name <name>` lets a player rename their own snail (max 20 characters, filtered for blank or offensive names by a simple deny list in the JSON).
  - Names are saved per player and kept across seasons.

### 5. Start and end
- **Announcement:** the normal Watcher announcement, then a whisper to each player: "Yours is coming. It has all the time in the world."
- **When the wildcard ends:** every snail sinks into the ground with glass particles, and the Watchers say "They will remember your scent."

### 6. Admin commands (op only)
- `/peco snail spawn <player>`, `/peco snail despawn <player>`, `/peco snail tp <player>` (moves that player's snail to you, for testing).
- `/peco snail pause` and `/peco snail resume` freeze or unfreeze all snails, for breaks.
- `/peco snail name <player> <name>` sets another player's snail name.

### 7. Data
- Put all numbers (speeds, distances, respawn time, warning ranges, kill radius) and the default name list in `src/main/resources/data/pecolife/wildcards/snails.json`.
- Save snail names and per-player paused state in world saved data. When the server restarts with the wildcard active, respawn each snail at its last saved position.

## Done when
- `./gradlew build` passes.
- In `runServer` with two clients, `/peco wildcard set the_patient_ones`:
  - each player gets their own named snail that hunts only them;
  - snails climb walls, float through blocks when stuck, swim, and teleport closer when too far;
  - snails can't be damaged or pushed;
  - touching your own snail kills you, costs a life, and sends you to the statue; the snail respawns 30 s later;
  - the heartbeat and vignette warnings work for the owner only;
  - per-player textures and `/peco snail name` work;
  - putting `snail_skin.png` in the config folder uploads it on join and when it changes; wrong sizes are rejected; turning `requireSnailSkinApproval` off makes skins go live straight away; it stays hidden from others until an op approves it with the chat buttons; approved skins show on that snail for every client and survive a restart;
  - every animation in the table plays in the right state, smoothly, for every player;
  - the snail shows the propeller hat when flying or falling (and drifts down slowly when falling), with no other gear, switching smoothly, for every player;
  - `clear` removes every snail, and `pause` freezes them;
  - a restart keeps the snails and their names.
- Nothing else changes.

## Assumptions (confirm with me first)
1. **Getting caught costs a life** (a normal death), the same as in Wild Life.
2. Snails are **paused while their player is in the Gallery, the Judgement, the Ascension Chamber or the In-between.**
3. The snail is in the **Watcher pool** (cruel), not Chaos.
