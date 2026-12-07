# Mob and projectile capture (Block N) — blueprint

Status: **blueprint, waiting for sign-off. No code written.** Function and behaviour come from
BBS CML Edition 2.2 (`RecorderMobCapture` and friends), used only as a specification: nothing is
copied. 3.0 has no part of this subsystem yet.

Roadmap rows this covers (Block N and Block O): *Mob-capture record overlay*, *Recording
auto-capture mobs / projectiles*, *Mob capture on Alt / conditions / summary*, and the settings
`recordingAutoCaptureMobs`, `recordingAutoCaptureProjectiles`, `recordingAutoCaptureMobActions`,
`recordingMobCaptureOnAlt`, `recordingMobCaptureConditions*`.

---

## 1. Problem statement

While a film is being recorded (or recorded again from the editor), the mobs and players around
the actor should turn into replays on their own: a replay per entity, with its form, its
position and rotation per tick, its equipment, and what happens to it (hit, fire, death,
conversion into another mob). The user chooses which ones before recording, in an overlay that
scans the area and groups the entities by type.

Today in 3.0 a replay can only be recorded for the actor. Everything else is done by hand.

## 2. What 2.2 does

### 2.1 Pieces and size

| 2.2 class | Lines | Role |
|-----------|-------|------|
| `RecorderMobCapture` | 1753 | Sessions per entity, per-tick recording, death, conversion, drops, editor variant |
| `UIMobCaptureRecordOverlayPanel` | 1448 | Pre-recording overlay: Entities tab and Conditions tab |
| `RecorderProjectileCapture` | 396 | Projectiles thrown during the take (arrows, snowballs, …) as replays, impact effects |
| `MobCaptureAreaScanner` | 267 | Scans entities in a box around the player or a point, grouped by type |
| `MorphMountSync` | 445 | Which entity rides which (riding / ridden tracks) |
| `MobCemPoseCapture` / `MobCemItemCapture` | 361 / 102 | Records the CEM pose and item stats of mob forms |
| `PlayerCaptureForms` | 232 | Form for a captured *player* (nametag, model form) |
| `RecorderWorldEffectCapture` | 151 | Snow golem trail snapshots |
| `RecorderMobActionCapture` | 134 | Combat actions from server packets (swipe, attack, hurt) |
| `MobCaptureRecordingSetup` | 81 | Choices of the overlay for one take |
| `ValueMobCaptureConditions` | 37 | Last choices of the Conditions tab (hidden preferences) |

About 5300 lines with the support classes. The recorder itself (`RecorderMobCapture`) is the
monolith: it mixes bookkeeping, world access, replay edits and UI refresh.

### 2.2 Flow

1. **Before the take.** The overlay (key or Alt, setting `mob_capture_on_alt`) scans the area
   (`MobCaptureAreaScanner`), shows the entity types with counts and distances, and lets the user
   pick entities and types, mark which ones play back as vanilla mobs, and set the conditions
   (capture players, nametags, model forms, area size, origin, height). The result is a
   `MobCaptureRecordingSetup`.
2. **Start.** `Films.startRecording` applies the setup to the recorder and calls `bulkCapture`:
   one replay per picked entity at the starting tick.
3. **Every tick** (`recordTick`): for each session the entity is read from the world and its
   state is written into the replay (`replay.keyframes.record`), plus fire and particles when
   they change, plus equipment, mob NBT and CEM pose when the form needs it.
4. **Events.** Hitting or using a mob while recording captures it on the spot
   (`ClientPlayerInteractionManagerMixin` → `onEntityInteraction`). The server tells the client
   about combat hits (`CLIENT_MOB_COMBAT_ACTION`) and conversions (`CLIENT_MOB_CONVERSION`, for
   example zombie villager), which become action clips and a successor replay.
5. **Death.** A dying mob is recorded for 20 ticks, then a `MobDeathActionClip` is added and
   the replay is hidden by visibility keyframes; its equipment can drop as item-drop clips.
6. **End.** `simplify` thins the recorded keyframes and the sessions are cleared.
7. **Editor variant.** The same recorder (`getEditorMobCapture`) also runs when the editor
   records over a film, with `recordTickForFilm`.

### 2.3 Settings in 2.2

`auto_capture_mobs`, `auto_capture_projectiles`, `auto_capture_mob_actions` (all on by
default), `mob_capture_on_alt` (off), `mob_capture_conditions_summary` (on) and the hidden
group `mob_capture_conditions`.

## 3. What 3.0 has and what it lacks

Present and usable: `Recorder` and `Films` (start, tick, stop, `simplify`), `Replay` with
`label`, `nameTag`, `form`, `actions` and `properties`, the action clips of `ActionRecorder`
(`SwipeActionClip`, `ProjectileActionClip`, …), `MobForm` (+ its renderer and the mob pose
overlays), the overlay base (`UIOverlayPanel`), the key and `ClientKeyActions` plumbing, the
server `ActionManager` with its recording registry, and `ClientPlayerInteractionManagerMixin`.

Missing prerequisites (each is something the capture writes or reads):

| Missing in 3.0 | Used for | Notes |
|----------------|----------|-------|
| Form from an entity (`Morph.captureFormFromEntity`, the entity capture handlers) | Turning a mob into a `MobForm` with its NBT | Core; small |
| `PlayerCaptureForms` | Captured players | Optional (phase MC8) |
| `MobDeathActionClip` (Block E row *Mob death*) | The death of a captured mob | Block E; needed for MC4 |
| Replay keyframe channels `fire`, `particles`, `riding`, `ridden` and `insertIfChanged` | Fire, particle state, mounts | Check how 3.0 models these (form properties vs channels) before MC4 |
| `insertVisibleRenderEnabled` on `FormProperties` | Hiding a replay after death / before a successor | Equivalent to be found in 3.0 |
| `Replay.vanillaMobPlayback` | Playing a mob as the real vanilla entity | Not in 3.0; decide if it comes back |
| Server hooks that call `broadcastMobCombatHit` and `broadcastMobConversion`, and their two packets | Combat clips and conversions | Server side; MC7 |
| `MobCemPoseCapture`, `MobCemItemCapture`, `MorphMountSync`, `RecorderWorldEffectCapture` | CEM, mounts, snow trail | Optional |
| Replay `group` / `groupPath` | Putting captured replays in a group | **Not ported on purpose**: 3.0 has no replay groups |

## 4. Proposed approach

Follow *Panels as orchestrators* and the Domain / Adapter split: the 2.2 recorder is split into
small collaborators instead of one class.

### 4.1 Domain (pure Java, no `net.minecraft.*`), package `mchorse.bbs_mod.film.capture`

- `CaptureSession` and `CaptureSessions`: entity id ↔ replay index, uuid, kind flags, last known
  pose, death counters. Pure bookkeeping, unit-testable.
- `CaptureConditions`: the area (size, origin, height) and the player options, with the
  distance test as pure maths (`distanceSq`, `contains`).
- `DeathTimeline`: the 20-tick death recording as a small state machine (alive, dying, done)
  driven by `deathTime` and `isAlive` given as plain values.
- `ConversionTracker`: pending conversions and their timeouts (40 ticks, successor age 5).

### 4.2 Adapter (client)

- `MobCaptureRecorder` (replaces `RecorderMobCapture`): talks to `ClientWorld`, creates
  replays, writes keyframes. Delegates every decision to the domain classes. Target under
  ~500 lines.
- `EntityFormCapture`: `Entity` → `Form` (the NBT strip list of 2.2, the registry key).
- `MobCaptureAreaScanner`: scan + type buckets (adapter; the maths is in `CaptureConditions`).
- `ProjectileCapture`: separate class, same session type.
- `MobActionCapture`: handles the server combat packet.
- `MobCaptureSetup` + `ValueMobCaptureConditions` (hidden preferences via the Value system).
- `UIMobCaptureOverlay` as an orchestrator that composes small panes: `UICaptureEntitiesTab`,
  `UICaptureConditionsTab`, `UICaptureSummary`. Target under ~400 lines each.

### 4.3 Hooks

- `Films.startRecording` / stop: apply the setup, `bulkCapture`, `simplify`, `clear`.
- The editor recording path (`FilmEditorController`): the same recorder, not a copy.
- `ClientPlayerInteractionManagerMixin`: entity interaction capture.
- Server: `ActionManager` already keeps the recorders; add the two broadcasts and packets.
- Settings: the six values above under the `recording` category, shown in Settings, plus the
  strings in the 22 languages.

## 5. Phases

One phase per request, each ends compiling and with the roadmap rows updated.

| Phase | Scope | Result a user can see |
|-------|-------|------------------------|
| **MC0** | This blueprint, decisions of section 7, and a check of the missing prerequisites against the 3.0 code (channels, visibility, death clip) | — |
| **MC1** | Settings (`auto_capture_mobs`, `auto_capture_projectiles`, `auto_capture_mob_actions`, `mob_capture_on_alt`, `mob_capture_conditions_summary`), hidden conditions value, `CaptureConditions` (pure) and `MobCaptureSetup`; strings | The settings exist (they only take effect from MC3 on) |
| **MC2** | Domain: `CaptureSessions`, `DeathTimeline`, `ConversionTracker`, with a plain-Java check in `tools/` | — |
| **MC3** | `EntityFormCapture`, `MobCaptureRecorder` for living mobs without death, hook in `Recorder` and the editor, capture by interaction (hit or use a mob while recording), `simplify` | Hit a mob while recording and it becomes a replay that follows it |
| **MC4** | Death, fire and particles, visibility keyframes, drops (needs `MobDeathActionClip` from Block E and the channel decision) | A mob that dies in the take dies in the film |
| **MC5** | `MobCaptureAreaScanner` and the overlay (Entities and Conditions tabs, summary, Alt trigger), `bulkCapture` at the start | Pick the mobs of the area before recording |
| **MC6** | `ProjectileCapture` (arrows and thrown items, impact effects) | Projectiles of the take become replays |
| **MC7** | Combat actions and conversions: server broadcasts, two packets, `MobActionCapture`, successor capture | Hits show as swipe / attack clips; a zombie villager cure follows |
| **MC8** (optional) | Players (`PlayerCaptureForms`), mounts, snow trail, CEM pose and item capture | Players and riders |

MC1–MC3 are the minimum that gives a working feature. MC4 and MC7 depend on Block E and on
server work; MC5 is the biggest UI piece.

## 6. Risks and trade-offs

- **Not testable without the game.** Most of this reads the live world. The domain classes get a
  plain-Java check; the rest is checked in game by the developer, phase by phase.
- **Server packets and compatibility.** MC7 adds two packets; a client without the server mod
  (`isIsBBSModOnServer`) must keep working, as 2.2 does.
- **Replays in a loop.** Capturing while the editor records over a film can create replays in a
  film other collaborators edit; it must go through `BaseValue.edit` like every replay change
  and respect the collab hooks (`CollabFilmSyncClient`).
- **Performance.** One `getEntityById` and one keyframe write per session per tick; the bulk
  capture of a big area can create dozens of replays at once.
- **Death and conversion** are the fragile parts of 2.2 (timers, successors). They are isolated
  in the domain state machines so they can be reasoned about and checked.
- **Alternative considered:** porting `RecorderMobCapture` almost as it is. Rejected: 1753 lines
  in one class break the class limit and the rules of this repository.

## 7. Decisions needed before MC1

1. **Scope.** Port the whole list (MC1–MC8), or stop after MC1–MC3 and MC5 and leave death,
   projectiles and combat for later?
2. **Replay groups.** 2.2 puts captured replays into a group; 3.0 has none. Proposal: captured
   replays are plain replays, with the entity type as the `category` field 3.0 already has.
3. **Vanilla mob playback** (`vanillaMobPlayback`). It plays a captured mob as the real entity.
   Proposal: leave it out for now (it needs a playback feature 3.0 does not have).
4. **Players** (`PlayerCaptureForms`, MC8). Port with the rest, or later?
5. **Death clip.** MC4 needs `MobDeathActionClip` (Block E, *Mob death*). Port it inside MC4,
   or as its own Block E phase first?
6. **Overlay layout.** Keep the two tabs (Entities, Conditions) as 2.2, or fold the conditions
   into a single scrollable page?

## 8. Relationship to BBS CML 2.2

2.2 is the functional specification only. Behaviour to match: the settings and their defaults,
the 20-tick death recording, the conversion timeouts, the way entities are grouped by type and
distance in the overlay, and the combat clips. Nothing is copied: the classes above are new and
decomposed.
