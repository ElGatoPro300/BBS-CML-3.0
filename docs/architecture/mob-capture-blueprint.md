# Mob and projectile capture (Block N) — blueprint

Status: **blueprint complete: all design questions answered (section 12); each phase group still gets its own detailed blueprint (RG0, MS0 check, LS0) before code. No code written yet.** Function and behaviour come from
BBS CML Edition 2.2 (`RecorderMobCapture` and friends), used only as a specification: nothing is
copied. 3.0 has no part of this subsystem yet.

Roadmap rows this covers (Block N and Block O): *Mob-capture record overlay*, *Recording
auto-capture mobs / projectiles*, *Mob capture on Alt / conditions / summary*, and the settings
`recordingAutoCaptureMobs`, `recordingAutoCaptureProjectiles`, `recordingAutoCaptureMobActions`,
`recordingMobCaptureOnAlt`, `recordingMobCaptureConditions*`.

Follow-up: entities that appear during a take are in
[mob-capture-new-entities-blueprint.md](mob-capture-new-entities-blueprint.md) (NE series). It also changed the interface described here: the toggle
*Mob to morph* and the second window are tabs of the record menu, the summary is a tooltip, and the setting `mob_capture_conditions_summary` is gone.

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
| `Replay.vanillaMobPlayback` (+ the replay overlay toggle and the `vanilla_mob_playback_default` setting) | Samples the vanilla mob animations (walk, bow draw, hurt, …) and item stats into pose keyframes while recording and playing | Not in 3.0; ported in MC9 |
| Server hooks that call `broadcastMobCombatHit` and `broadcastMobConversion`, and their two packets | Combat clips and conversions | Server side; MC7 |
| `MobCemPoseCapture`, `MobCemItemCapture`, `MorphMountSync`, `RecorderWorldEffectCapture` | CEM, mounts, snow trail | Optional |
| Replay groups (`isGroup`, `uuid`, `group`) and their tracks | Putting the captured replays of one entity type in a folder | **To be ported first** (phases RG0–RG4, section 9); 3.0 has no replay groups |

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

| Phase | Scope | Result a user can see | Difficulty and reasoning |
|-------|-------|------------------------|--------------------------|
| **MC0** | This blueprint, the decisions of section 7, and a check of the missing prerequisites against the 3.0 code (channels, visibility) | — | **Low** · reasoning low. Reading and checking; already done for the blueprint. |
| **MC1** ✅ | Settings (`auto_capture_mobs`, `auto_capture_projectiles`, `auto_capture_mob_actions`, `mob_capture_on_alt`, `mob_capture_conditions_summary`), hidden conditions value, `CaptureConditions` (pure) and `MobCaptureSetup`; strings | The settings exist (they only take effect from MC3 on). **Done**: the five settings under Settings › Recording › Mob capture, the hidden `ValueMobCaptureConditions` (with `record_sounds`, off by default), `CaptureConditions` (area maths, `tools/check_capture_conditions.py`) and `MobCaptureSetup` in `mchorse.bbs_mod.film.capture`, strings in the 22 languages; tested in game (settings only) | **Low** · reasoning low. Port of 2.2 (settings, a hidden value group, pure conditions): mechanical. Most of the time goes into the 22 translations. |
| **MC2** ✅ | Domain: `CaptureSessions`, `DeathTimeline`, `ConversionTracker`, with a plain-Java check in `tools/` | — (**Done**: `CaptureSession`, `CaptureSessions`, `PoseState`, `DeathTimeline` (alive, dying 20 ticks, player waiting for the respawn, done), `ConversionTracker` (successors announced, searches around the place, silent removals, 40 ticks) in `mchorse.bbs_mod.film.capture`, with `tools/check_capture_domain.py`) | **Medium** · reasoning medium-high. Redesign, not a copy: the death and conversion timers of a 1753-line 2.2 class become small pure state machines, so the 2.2 behaviour must be read carefully first. |
| **RG0–RG6** ✅ | Replay groups (section 9), detailed in [replay-groups-blueprint.md](replay-groups-blueprint.md): RG0 blueprint ✅ (signed off), data, list, application to members, tracks common to all members, copy and 2.2 import, capture into groups | Folders in the replay list with their own tracks | **High** · reasoning high. RG0 (own blueprint) high; RG1 list and data medium-high (port of a large 2.2 list, decomposed); RG2 application to members medium (port); **RG3 common tracks high (new: intersection of the form tracks, form colors, hidden data kept)**; RG4 2.2 import medium (port). |
| **MC3** ✅ | `EntityFormCapture`, `MobCaptureRecorder` for living mobs without death, hook in `Recorder` and the editor, capture by interaction (hit or use a mob while recording), `simplify`; a captured replay goes into the group of its entity type when RG exists, and stays a plain replay with the type in `category` until then | Hit a mob while recording and it becomes a replay that follows it (**Done, tested in game**: `EntityFormCapture`, `MobCaptureRecorder`, `MobCaptureHooks` in `mchorse.bbs_mod.film.capture`; the `Recorder` and the editor take (`FilmRecordingSession`) record the sessions every tick and thin the keyframes at the end; the interaction mixin calls the hook on attack, use and use-at. Limits until the next phases: a mob that dies or vanishes ends its session and its replay keeps the last pose (MC4), players are not captured (MC8), no fire or particle tracks, no group yet (RG phases), the replay gets the entity type in `category`) | **High** · reasoning high. Port of 2.2 but decomposed: entity-to-form, replay creation, per-tick recording, hooks in `Recorder`, the editor and the interaction mixin. Cannot be tested without the game. |
| **ME-D** ✅ (Block E, own phase) | `MobDeathActionClip` (Block E row *Mob death*): the clip, its playback and its editor panel | A death clip can be added to any replay by hand (**Done, tested in game**: `MobDeathActionClip` plays the 20-particle puff on the client, registered as `bbs:mob_death` with the skull icon and its empty editor panel, name in the 22 languages; the rule that other client clips stop after the death needs a death time on the entity and is left to MC4) | **Medium** · reasoning medium. Port of an action clip, its playback and its panel; the pattern already exists in 3.0 (other action clips). |
| **MC4** ✅ | Death, fire and particles, visibility keyframes, drops; needs ME-D and the channel / visibility decision of MC0 | A mob that dies in the take dies in the film (**Done, tested in game**, adapted to the 3.0 mob form instead of the 2.2 replay channels: the death is the new animatable `mob_death_time` property of `MobForm` (0–20, applied by `MobVisualStateApplier` as the vanilla death tilt and red flash), the fire is the existing `mob_on_fire` property (only changes are written), the mob is hidden with the `visible` property of the form and the `MobDeathActionClip` puff; `MobDeathCapture` writes the death frames (the real entity, or a stub at the pose of the death when it already vanished), the drops as `ItemDropActionClip`s (the items seen at the place of the death, or its equipment) and finishes a death left open when the take stops. A mob that vanishes without dying is only hidden. Not ported: the `death_time`, `fire` and `particles` replay channels of 2.2 (3.0 keeps them as form properties), the ambient-particle switch, and the rule that stops other client clips after the death; the drop clips and `visible` follow the film like any track, but drop clips only play on actor replays) | **Very high** · reasoning high to max. Port of the most fragile part of 2.2 (death timing, visibility keyframes, drops) and the 3.0 channels it needs do not exist yet, so part of it is new design. |
| **MC5** ✅ | `MobCaptureAreaScanner` and the overlay (Entities and Conditions tabs, summary, Alt trigger), `bulkCapture` at the start | Pick the mobs of the area before recording (**MC5a done, tested in game**: `MobCaptureAreaScanner` finds the capturable entities of the area of a setup, grouped by type, the nearest type and the nearest entity first (players and film actors left out); `MobCaptureRecorder.bulkCapture` captures the picked entities at the start of a take, one group per type (RG6) with a replay per entity; `Films.startRecording` and the editor take (`FilmRecordingSession`) run it for the `MobCaptureSetup.pending` the overlay will leave. **MC5b done, tested in game**: `UIMobCaptureOverlayPanel` (with `MobCaptureEntitiesTab` and `MobCaptureConditionsTab` in `ui/film/replays/capture`) opens over the game when the record-replay key (Right Alt) is pressed and `mob_capture_on_alt` is on: an Entities tab with the types found (a toggle to pick all of a type, a chevron to open it and pick entity by entity, with their coordinates and distance), refresh, select all and deselect all; a Conditions tab with the radius, include height, player origin or coordinates, and the record-sounds option (saved, it acts with the MS phases); a footer with how many are picked in how many types, the radius line when `mob_capture_conditions_summary` is on, and Start recording, which leaves the setup for `Films.startRecording`. Not yet: the options for players (MC8) and the vanilla playback marks (MC9), a summary of every condition (only the radius), and the editor record button does not open it (only the key does)) | **High** · reasoning medium. Port of a 1448-line overlay, split into panes: mostly mechanical UI, but long; depends on RG and the scanner. |
| **MC5c** ✅ | The "Mob to morph" toggle of the record panel of the film editor, as in 2.2 (**Done, tested in game**: `UIRecordOverlayPanel` has an optional toggle above the keyframe-group icons; when it is on, picking a group opens the mob capture overlay over the editor (`UIMobCaptureOverlayPanel.openOnContext`) and the take starts with what it picked (`MobCaptureSetup.pending`, already read by `FilmRecordingSession`); closing the overlay without starting opens the record panel again with the toggle on; keys `bbs.ui.film.record.mob_to_morph` and its tooltip in the 22 languages, 20 from 2.2, az / he written by me) | The editor can pick the nearby mobs before a take without the Alt key | **Low** · reasoning low. |
| **MC5d** ✅ | Restyle of the mob capture window after 2.2 (**Done, tested in game**: the window was a prototype with plain buttons; it is now `UIMobCaptureOverlayPanel` (header, centred description, footer with Cancel and Start) with `MobCaptureTabButton` (icon tabs with an accent line), `MobCaptureEntitiesTab` (summary of the conditions in two columns with a "See more..." link, bold section title with the refresh icon, count line, and a list with the column names Add and VA, a select-all row, type rows with the open arrow, indented entity rows, row highlight and room for the scroll bar) and `MobCaptureConditionsTab` (labelled radius, height, origin mode button with the coordinates, players, nametags, model forms and sounds, each with its tooltip). The refresh / select all / deselect all buttons were replaced by the refresh icon and the select-all row; 12 texts in the 22 languages, 11 from 2.2 and the tooltip of the sounds option written by me, plus az / he; `deselect_all` was removed) | The window looks and reads like the 2.2 one | **Medium** · reasoning medium. |
| **MC6** ✅ | `ProjectileCapture` (arrows and thrown items, impact effects) | Projectiles of the take are put in the film (**Done, tested in game**; note that, as in 2.2, a projectile does not become a replay: it becomes a `summon` command clip on the replay of whoever shot it, at the tick it appeared, and the fire it leaves where it lands becomes `setblock` command clips: `ProjectileCapture` and `WorldEffectCommands` in `film/capture`, run by the `Recorder` and by the editor take while `auto_capture_projectiles` is on. It follows the projectiles of the captured mobs and of the film actors; the ones of the player who records are left to the actions of the take, to avoid shooting them twice; the shooter of a firework rocket is read with the same accessor mixin as 2.2 (`FireworkRocketEntityAccessor`). Command clips only run for replays that are actors, like the drop clips) | **Medium** · reasoning medium. Port of 396 lines (sessions, owner resolving, impact effects). |
| **MC7** ✅ | Combat actions and conversions: server broadcasts, two packets, `MobActionCapture`, successor capture | Hits show as swipe / attack clips; a zombie villager cure follows (**Done, tested in game**: the server side is `ActionManager.hasActiveRecorders / broadcastMobCombatHit / broadcastMobConversion`, the packets `c18` / `c19` (`CLIENT_MOB_COMBAT_ACTION`, `CLIENT_MOB_CONVERSION`, kinds melee / projectile / damage), the hit classification added to the existing `LivingEntityMixin.applyDamage` hook and the new `MobEntityMixin` on `MobEntity.convertTo`; all of it does nothing when nobody is recording in the world, and a client without the mod just never gets the packets. On the client `MobCaptureHooks` finds the running take (world recorder or editor take) and `MobActionCapture` writes the clips: a captured attacker gets a `SwipeActionClip` and, when the victim is captured too, an `AttackActionClip` aimed at it; a captured victim whose attacker is not captured gets a `DamageActionClip`; the hits of the recording player are skipped because its own recorded actions already carry them. Conversions: `MobCaptureRecorder.onConversion` plus `ConversionTracker` (announced successors, search around the place of a silent removal, 40 ticks); the old replay is hidden, the successor is captured into the group the old one had and stays hidden until its first tick (`MobDeathCapture.appear`). Gated by `recording.auto_capture_mob_actions` for the clips. Limits: 3.0 has no `ProjectileAttackActionClip` (in 2.2 it is an empty subclass of the attack clip, so it was left out); the combat packet carries the id of the projectile and a hit by a projectile that `ProjectileCapture` put in the film writes no clip, because it flies and hits by itself when it plays, while a hit by a projectile that was not captured (shooter not captured, or far from the player) is a damage clip on the victim; action clips only play on actor replays; the vanilla playback flag of the old replay is not inherited until MC9) | **High** · reasoning high. Port plus server work: two packets, the `ActionManager` hooks and the successor capture of a conversion; compatibility with servers without the mod. |
| **MC8** ✅ | Players: `PlayerCaptureForms` (nametag, model form), the capture conditions for players | Players around you are captured too (**Done, tested in game**: `PlayerCaptureForms` makes either a `MobForm` of `minecraft:player` that carries the name, uuid and arm model of the player (new invisible `playerName` / `playerUuid` values of `MobForm`, same names as 2.2, so the renderer dresses the entity with the real skin) or a Steve / Alex `ModelForm` with the skin read from `models/playerskins` or downloaded from Mojang (async, saved there for the next time; the full `SkinManager` row stays open). The Conditions tab got the three toggles (capture players, player nametags, player model forms, in the 22 languages; az and he written by me), the scanner lists players when asked, `MobCaptureRecorder` captures them by interaction or in bulk (the recording player and film actors stay out), sets the replay nametag, and keeps the session of a dead player: no smoke clip, the replay is hidden and, when the same uuid is alive again, `MobDeathCapture.revive` shows it and clears the death pose and the same replay goes on. Limits: the form of a player is not refreshed while recording (its NBT holds the inventory); a player that changes dimension or leaves hides and resumes if it comes back) | **Medium** · reasoning medium. Port of 232 lines of player forms and their conditions. |
| **MS1** ✅ · **MS2** ✅ · **MS3** ✅ · **MS4** ✅ | Mob sounds (section 10; **MS1 done, check in `tools/check_mob_sound_filter.py`**: the option `record_sounds` was already in the Conditions tab and the remembered preferences since MC1 / MC5, so MS1 added the filter `MobSoundFilter` (pure Java: everything is recorded except ids with a `step` part, `entity.zombie.step`, `block.grass.step`, `entity.horse.step_wood`, also modded ones) and the flag `MobCaptureRecorder.recordsSounds()`, taken from the setup at the start of the take and off otherwise; nothing is recorded yet, MS2 reads the flag; **MS2 done, check in `tools/check_mob_sound_owners.py`, tested in game**: `MobSoundDetector` is a `SoundInstanceListener` (what the subtitles use) registered only in a take that has the option on; it keeps the sounds that are not interface, loops, footsteps or block / music / weather categories. What the listener exposes: id, category, position, volume and pitch, the already chosen variant (`getSound()`) and, for a sound that follows an entity, the entity through the new `EntityTrackingSoundInstanceAccessor`; it does not expose the seed, so `findSeed` searches the first seed (0 to 4095) for which the sound set picks that same variant, and the clip will store it, which is what makes the variant the same on every playback. Owner: the followed entity when captured, else `SoundOwners.nearest` (closest captured entity within 3 blocks; the recording player takes the sound if closer), and `SoundDedup` keeps one sound per entity, id and tick. The result is a `RecordedSound` given to `MobCaptureRecorder.setSoundSink`, which MS3 consumes; **MS3 done, tested in game**: `MobCaptureRecorder.addSoundClip` adds a `SoundActionClip` (sound id, category, absolute position, volume, pitch, seed, one tick long) on the action track of the replay of the owner, through `BaseValue.edit`; sounds with no captured owner were already left out in MS2; **MS4 done, tested in game**: `SoundActionClip` is now a client clip too (`applyClientAction`): the film controllers already call the client actions of every replay each tick, so a replay that is not an actor (and not first person, which the server plays for everybody) plays the sound in the client world at the recorded position with the recorded seed, hence the same variant every time. Shared code cannot touch client classes and the game plays a seeded positioned sound in a client world only for the local player, so `ClientSoundBridge` (in the style of `CollabFilmBranchBridge`) is registered by `BBSModClient`; a parked playhead plays each sound once per entity and tick (`noteClientFilmTick`, as the swipe does). Limits: dragging the cursor in the editor plays the sounds it passes; the sound is heard only by the client that plays the film): setting and filter, detection, clip creation, playback of the clips on non-actor replays | Mobs make their sounds in the film | **High** · reasoning high. New in 3.0 (no 2.2 reference): MS1 setting low, **MS2 detection high (check what the sound listener exposes, same variant on every playback)**, MS3 clip creation medium, MS4 playback on non-actor replays medium-high. |
| **MC9a** ✅ · **MC9b** ✅ | Vanilla mob playback (**MC9a done, check in `tools/check_vanilla_bone_pose.py`, tested in game**: `Replay.vanillaMobPlayback` (`vanilla_mob_playback`, same name as 2.2, written only when on), the setting `recording.vanilla_mob_playback_default` (Recording › Mob capture, off), `MobPoseCapture` and the pure `VanillaBonePose`. 3.0 does not pose a mob like 2.2: the pose of a mob form is an offset from the rest of each bone and `fix` 1 replaces the animation of the game, so instead of porting the 2.2 sampling of a hidden copy driven by the replay stub, the capture reads the real entity: `animateModel` + `setAngles` on its renderer model at the end of the tick, takes the bones of `MobSkeleton` that moved (rotation ≥ 0.05, translation ≥ 0.05, scale ≥ 0.01, anything when the mob uses an item, is hurt or dies) and writes them to the `pose` track with `fix` 1, skipping a pose equal to the last one. A successor of a conversion inherits the flag. Item stats (done after MC9b, tested in game): 3.0 has no `using_item` / `item_use_time` / `active_hand` tracks (they became the player animation tracks), but a captured mob already records its use of an item in them, because `MCEntity.getPlayerAnimationState` reads `isUsingItem`, the use time and the hand of any living entity; what was missing was playback, so `MobMotionSync.applyItemUse` puts that state on the mob drawn for the replay (active stack, use flags, `itemUseTimeLeft` from the recorded use ticks), which draws a bow being pulled, food being eaten, and gives the model the arm pose of the game for the item. Not ported: the live sampling at playback; and 2.2 poses of mob forms are not converted. **MC9b done, tested in game**: the toggle "Vanilla mob playback" in the replays overlay (only for a replay that shows a `MobForm`, applied to every selected replay) and, in the Entities tab of the capture overlay, a mark on every entity row and on every type row (the type row marks the picked entities that can have it); `MobCaptureSetup.vanillaPlaybackEntityIds` carries them to `bulkCapture`; an entity seen for the first time starts marked when the default of the settings is on; the mark is only enabled for picked living entities, and not for players captured as model forms (`MobCaptureRecorder.allowsVanillaPlayback`). The tooltip text is new, because the 2.2 one promised item stats that were not ported, and was written in the 22 languages by me, so it deserves a native review (above all ar, fa, ur, th, he, az)). Original row: MC9 Vanilla mob playback: `MobCemPoseCapture` and `MobCemItemCapture`, the `vanillaMobPlayback` value of the replay with its toggle in the replays overlay and the `vanilla_mob_playback_default` setting, and the per-entity marks of the capture overlay | A captured mob keeps its real walk, bow draw and hurt animations | **High** · reasoning high. Port of 463 lines of CEM pose and item capture whose target (how 3.0 poses a mob form) differs from 2.2; hard to check without the game. |
| **MC10a** ✅ · **MC10b** | Snow golem trail (**MC10a done, tested in game**: `SnowTrailCapture` writes a `setblock` command clip for every snow layer that shows up or grows in the 3 x 3 blocks around the feet of a captured snow golem, at that tick, once per layer height (`CaptureSession.snowLayers`); the clips only play on actor replays, like the other command clips). **MC10b (mounts, full port, decided by the developer)** in three sub-phases. What 3.0 already has: the rider flag, as the `action_riding` track of the player animation; and the registry of replay tracks (`ReplayTrackRegistry`), where a new track gets its channel, its recording group and its sheet in the editor. So the 2.2 `riding` channel is not added again and the `ridden` channel becomes the track `bbs:ridden`. **MC10b1 ✅ model (check in `tools/check_mount_resolver.py`)**: `MountLink` and its keyframe factory (`mount_link`, same name as 2.2), the track `bbs:ridden` (`MountTracks`, group actions), `MountResolver` (pure: the link of a channel, off before the first keyframe; the mount of a rider; the riding of a rider) and `KeyframeChannel.removeFrom(tick, test)`. **MC10b2 ✅ playback, tested in game**: mount, rider and sitting fields in `IEntity` / `StubEntity` / `MCEntity`, the port of `MorphMountSync` (445 lines in 2.2), its calls from the film controllers and the editor controller, and `MobFormRenderer` making the mob ride (sitting pose and the vehicle for the model). Done as: `IEntity` / `StubEntity` / `MCEntity` got the mount, rider and sitting fields; `MorphMountSync` (client) was rewritten on the `MountTracks` (assign the targets before the replays are applied, then put the riders where they were recorded relative to the mount, turned with it, with the anchor at the latest keyframe of `action_riding` that is on), called from `BaseFilmController.updateEntities` (the editor controller goes through it); `MobMotionSync` draws a rider, or a replay that sits alone, in the sitting pose and `MobFormRenderer.tick` makes the mob of the rider ride the mob of its mount (`MorphMountSync.applyRiding`), so the game draws the sitting legs and the riding animations. Limits: the actor entities are not driven by it (the 2.2 `ActorReplayStateSync` part), and model forms keep using the riding flag of their player animation. **Follow-up after the first in-game test**: a mount can have several riders (a boat with a zombie and a slime), which the single link of `bbs:ridden` cannot say, so the capture now writes the link on the rider, in the new track `bbs:mount` (`MountCapture.writeMount`), and `MountTracks.resolveRiding` reads it first and the `bbs:ridden` of the mounts after it (2.2 films); a rider with no mount in the film still sits, on a seat entity that is never in the world (`MorphMountSync`); the light of a replay is the brightest of two heights, so a rider half a block into the ground is not drawn black; a whole take is one undo step (`UIFilmUndoHandler.beginTake` / `endTake`, over the replays of the film). **Second round of fixes**: the attack clip of a captured mob now targets the replay of its victim (`EntityActionTarget.replay`, found only among the entities the film plays, `SuperFakePlayer.getFilmActors`) and never an entity of the world, which also removes the doubled hurt sound (the real entity answered the hit besides the recorded sound clip); a death starts its `mob_death_time` track with a 0 baseline (`ReplayPropertyWriter.insertBaseline`), because a track that begins at the death held that first value from tick 0 and the mob looked dead and red the whole film. Films recorded before this keep the old clips and tracks. **Third round of fixes**: the sound clip played on the server for every replay and, since MS4, on the client for the replays that are not actors, so a film that the server also runs (the editor sends `RESTART` when a film is opened) was heard twice, or three times with a second controller; now the server plays only actors and first-person replays (`SoundActionClip.applyAction`), and the client skips a sound of the same replay that another entity just played; a projectile is first seen after its first move, so its `summon` now uses the place before that move and the move as its motion (`WorldEffectCommands.addSummon`: the ball appeared one step, 1.4 blocks, ahead of the golem); the dummy mob of a form moved with `setPos`, which leaves the bounding box behind, so the hitboxes of F3 + B floated away (`MobMotionSync` uses `setPosition`). **Multiplayer sync round**: the baseline a take sends replaces the working film of the server, so a second player starting a take of the same film while one runs is no longer given it (`RecordingTakes.begin`, an abandoned take stops counting after 15 minutes); a finished take is merged into the replay found by its uid, not by the index of the client (`RecordingTakes.resolve`, with a fallback to the index for a replay the server holds with no uid; the client gives every replay a uid before the baseline and the take replay before it finishes); the structural changes of other players (replays added, removed, moved) are ignored on the client while its own take runs, like the full film already was, so the indices the capture follows do not shift. Limits: the structural changes ignored during a take are not requested again when it ends, so they show up with the next film sync; coop sessions keep their own path; check in `tools/check_recording_takes.py`. **MC10b3 ✅ recording and editing, tested in game** (`MountCapture` writes the riding flag and the link; `MobCaptureRecorder.recordMount` / `recordPlayerMount` capture the mount of a rider and of the recording player and clear the links to the player from the first tick of the take, called from `Recorder.update` and the editor take; `UIMountLinkKeyframeFactory` and the name of the `bbs:ridden` sheet, 3 texts in the 22 languages, 20 from 2.2 and az / he written by me; limits: a rider with a vehicle that is not captured sits alone, the 2.2 "mounted on" picker is not ported because the link lives on the mount, and an entity captured while it already rides is linked from that tick) the capture writes `action_riding` and `bbs:ridden` for captured mobs and the recording player (`removeLinksFrom` when a rider is recorded again), the keyframe editor panel for a link (`UIMountLinkKeyframeFactory`) and the name of the track, in the 22 languages. Original row: MC10 Mounts (`MorphMountSync`: riding / ridden) and the snow golem trail (`RecorderWorldEffectCapture`) | Riders and trails | **Medium** · reasoning medium. Port of 596 lines (mount sync and snow trail); the mount channels do not exist in 3.0 and have to be modelled. |
| **DM1** ✅ | **Mute damage**: the damage and attack clips show their existing `captured_sounds` value (the *Separate sounds* toggle of every action clip) next to the damage as *Mute damage sound*, instead of adding a second control; the capture turns it on in the clips it makes when *Record mob sounds* is on; 2 texts in the 22 languages, written by me | An actor replay no longer plays the generic hurt sound over the recorded one (**done, tested in game**) | **Low** · reasoning low. |
| **LS0–LS5** | The **Leash** modifier and its integration with the capture; see section 11 | Ropes between entities, recorded with the take | **Very high** · reasoning high to max. All new in 3.0 (no 2.2 reference); per phase in section 11.4. |

**Difficulty and reasoning column.** *Difficulty* is the size and risk of the phase;
*reasoning* is the level of AI reasoning to ask for. Most of the blueprint already exists in 2.2
and is a port, which is cheaper than new design: **low** for mechanical ports (settings,
strings), **medium** for ports of one self-contained class or panel, **high** for ports that must
be decomposed or that touch the network, the recorder or several systems, and **high to max**
only for what is new in 3.0 or for the fragile parts (death and conversion timing, the Leash
rendering). The new things are: replay-group tracks common to all members (RG3), the mob sounds
(MS1–MS4) and the whole Leash modifier (LS0–LS5). Phases that cannot be checked without the game
(most of them) need the developer's in-game test after each one, whatever their difficulty.

MC1–MC3 are the minimum that gives a working feature. MC4 depends on ME-D, MC7 on server work;
MC5 is the biggest UI piece. Everything in the list is in scope; the order above is the order
of work, one phase per request.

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

## 7. Decisions (taken by the developer)

1. **Scope: everything** (MC1–MC10), including players, vanilla mob playback, mounts and the
   snow trail; then the Leash phases of section 9.
2. **Replay groups:** ported (reversal of the first decision). The captured replays go into replay groups like in 2.2, not into `category`. Groups and their tracks are a prerequisite of MC5; see section 9.
3. **Vanilla mob playback:** included (MC9). It is a replay option: with it on, the vanilla
   animations of the mob (walk cycle, bow draw, hurt, item use) are sampled into pose keyframes
   and item stats while recording and playing, instead of leaving the mob form to guess them.
4. **Players:** included (MC8).
5. **Death clip:** its own phase (ME-D, Block E), before MC4.
6. **Overlay:** keep the two tabs, Entities and Conditions, as in 2.2.

## 8. Relationship to BBS CML 2.2

2.2 is the functional specification only. Behaviour to match: the settings and their defaults,
the 20-tick death recording, the conversion timeouts, the way entities are grouped by type and
distance in the overlay, and the combat clips. Nothing is copied: the classes above are new and
decomposed.

## 9. Replay groups (phases RG0–RG4)

Decision taken after the first sign-off: bring the replay groups of 2.2 back before the capture
needs them (the bulk capture of 2.2 makes one group per entity type), instead of using
`category`.

### 9.1 What 2.2 has

- A group is a `Replay` with `isGroup = true` and a `uuid`; members point to it with
  `group = <uuid>` (nested groups exist: the list builds a path of uuids).
- The replay list shows groups as folders (collapse, drag into and out, rename, count).
- A group has its **own timeline**, limited in 2.2 to a fixed list of properties that "every form
  can take": `visible`, `render`, `transform`, `transform_overlay`, `illusion`, `color`,
  `color_grade`, `paint`, `glow`, plus the shadow size and opacity channels. They are applied to
  every member at render time (`BaseFilmController`) over a dummy form.
- The mob capture builds one group per entity type and puts the picked entities in it.

### 9.2 What the developer asks for in 3.0

- The group tracks must have **the same colors and the same behaviour as the tracks of the
  forms** (the sheet color per property, the same editors, interpolation and keyframe shapes),
  not a separate look.
- A group can hold forms of different types, so the group only offers **the tracks that every
  member form has** (the intersection of the property sets of its members), instead of a fixed
  list like 2.2.

### 9.3 Proposed design

- **Data:** `isGroup`, a stable id and the member link on `Replay`, serialized like the rest
  (names and migration of old data to be decided in RG0; 3.0 already has `uid` and `stableId`
  on `Replay`). The group keeps its tracks in the same `FormProperties` structure a replay uses
  for its form, over a neutral form, so the keyframe editors work unchanged.
- **Track set:** a pure function `GroupTrackSet.common(List<Form>)` returns the property ids
  (with their type) present in every member form; it is recomputed when members change. Data in
  a track that stops being common is **kept but hidden**, never deleted, and it comes back if
  the set grows again.
- **Application:** the group value is combined with the member's own value by one rule per
  property kind (visibility: both on; color: multiplied; transform: the group is the parent;
  paint, glow and so on as the form does for its own overlay). Same code path as the form,
  not a copy.
- **Phases:** RG0 own blueprint (this section is only the outline); RG1 data and replay-list
  folders; RG2 application to members at render and in the editor preview; RG3 group tracks with
  the common-set rule and the form colors; RG4 import of 2.2 groups in the converter, context
  menu actions and strings.

### 9.4 Decisions

- **Nested groups**, as in 2.2 (a group inside a group; the list builds a path of ids).
- A group value combines with the member's own value **as in 2.2**: the group transform acts as
  the parent, the color multiplies, visibility needs both on.
- **No modifier stack on groups** for now. The new Leash modifiers do not need to live in groups.
- The converter **imports 2.2 groups the same way 2.2 stores them** (`isGroup`, `uuid`,
  `group`, and the old fixed track set mapped onto the common-track rule).

## 10. Mob sounds (phases MS1–MS4)

New option **Record mob sounds**: when a captured entity makes a sound (idle, hurt, death, attack,
special sounds, sound events, …), a sound clip is added to its replay at that tick. **Footsteps
are never recorded.** The option is a condition of the **mob capture menu** (the Conditions tab
of the overlay, `MobCaptureSetup.recordSounds`, remembered in the hidden conditions preferences),
so the user chooses on each take whether the captured entities are recorded with sound clips.

### 10.1 Facts found in the code

- 3.0's mob form renderer has **no sound code**: a `MobForm` never makes idle sounds on its own,
  so there is nothing to duplicate or suppress. Sounds only come from action clips.
- The sound clip that exists is `SoundActionClip` (sound id, category, position, volume, pitch,
  seed). It is played **by the server** in `ActionPlayer`, and `ActionPlayer` only runs the
  actions of replays that are *actors* (`actor` or first person). A captured mob is a plain
  form replay, so its sound clips would not play unless playback is added for it (MS4).
- The server already hooks `ServerWorld.playSound` and `playSoundFromEntity`
  (`ServerWorldMixin` → `ActionManager.playedSound`) to record the sounds of a recording player,
  with position, volume, pitch and seed. The client has `SoundManager.registerListener`, which
  is what the in-game subtitles use: it sees every sound instance with its id, position, volume
  and pitch, but not the entity that made it.

### 10.2 Proposed approach

- **Detection (MS2):** a client listener (like the subtitles) collects the sounds played near a
  captured entity during the take; a sound is assigned to the captured entity closest to it
  within a small radius on the same tick. No table of sounds per entity type is needed: the
  entity says what it plays. The server hook stays as an alternative, because
  `playSoundFromEntity` knows the entity, but it needs the mod on the server.
- **Filter (MS1):** the option above, and one rule: every sound of the entity is recorded except
  footsteps (hurt, death, idle, attack, special sounds, events). No per-kind toggles.
- **A sound is recorded once and always plays the same.** On a server with several players every
  client hears the same sound, and the sound set of an event holds several variants (for a cow
  the idle sound has more than one file). The recorded clip must not pick a variant at random
  on each playback. MS2 checks what the client listener exposes: if the seed of the sound
  instance is available it is stored in the clip (the same seed picks the same variant), and
  if only the resolved variant is available the clip stores that variant and plays it directly.
  The same sound reaching the listener twice in the same tick for the same entity is recorded
  once.
- **Clip creation (MS3):** `SoundActionClip` on the replay's action track with the sound's seed
  so playback is identical; sounds with no captured owner are left alone.
- **Playback (MS4):** if the replay is not an actor, play its sound clips on the client at the
  replay's position at that tick (a small playback path next to the actor one).

## 11. Leash modifier (phases LS0–LS5), reworked

> **Superseded** by [rope-modifiers-blueprint.md](rope-modifiers-blueprint.md) (LS0 written, two
> modifiers: Leash and Fishing line). The text below is the earlier design.

Requested by the developer for after the capture. A *leash* here is the lead of the game. The
architecture notes already list a future Leash
([bbs-3.0-modifiers-and-variables.md](bbs-3.0-modifiers-and-variables.md), *Component
selection*).

### 11.1 Design asked for

- **Looks like the game's lead**, a hanging rope with its sag between the two ends, **not a
  straight line**. A straight line is kept as a separate **mode** of the modifier.
- **Owner:** the modifier lives on the form of the entity that *holds* the lead (usually a
  player) and is created by the capture from what that entity does.
- **Destination:** one entity, chosen with an *entity field* like the **object** field of the
  Array modifier ("Displacement object", `ModifierParamResolver` / `FilmObjectOffsets`), plus an
  optional **single bone and transform/position** of the destination, chosen in the bone tree
  of that entity's form.
- **Origins:** a bone tree on the base form with the **limb scope** only: **one rope is drawn per
  selected bone** of the base form (several origins, one destination). With no bone selected the
  origin is the base transform. The start transform of each origin is adjustable.
- Rope look: thickness, sag, colors and textures, vanilla by default.

It follows [how-to-modifier.md](how-to-modifier.md): feasibility note, authoring contract, a tip
on every option, grouped parameters, one action one undo step, the form parity rule, and the
render-route rules of the other repaint modifiers. LS0 writes its own blueprint.

### 11.2 Decisions

- **Destination modes:** *Entity* (the entity field with the optional bone and transform) and
  **Block** (a fixed point in the world, for a lead tied to a fence or any block). The mode is
  a field of the modifier; a rope to a fence knot uses *Block*.
- **Block destination:** a point given by x, y, z and an animatable **Relative** toggle. With
  Relative off the point is a fixed position in the world (the default). With Relative on the
  point is an offset from the base transform of the holder's form, so the rope end moves with
  the holder. The toggle is a track of the modifier, so it can change during the film.
- **Attach and detach** are driven by the **track of the modifier** (an on/off track), like the
  other modifiers' tracks.
- The Leash modifiers do not need to be placed in replay groups.

### 11.3 Integration with the capture (LS4)

The recorder reads the holder of every captured entity each tick and writes attach and detach
changes, not a rope per tick: a Leash modifier is added to the holder's replay with its
destination replay, with start and end ticks, and with the vanilla offsets of both ends stored as
the start transform and the destination transform. A holder or a fence knot that is not captured
uses the *Block* destination.

### 11.4 Phases

| Phase | Scope | Difficulty and reasoning |
|-------|-------|--------------------------|
| **LS0** | Leash blueprint (feasibility note, data model, rope shape, destination resolving, route per form type) | **High** · reasoning high. New design and feasibility note, no code. |
| **LS1** | Domain and registration: type, values, evaluation, the rope geometry (pure: sag curve and straight mode) | **Medium-high** · reasoning high. Pure geometry (sag curve, straight mode) and registration following `how-to-modifier.md`; easy to check in plain Java. |
| **LS2** | Rendering for model, mob, billboard and extruded forms, with and without a shader pack | **Very high** · reasoning high to max. New rendering across model, mob, billboard and extruded forms, vanilla and shader packs, soft transparency; the riskiest phase. |
| **LS3** | Inspector: destination entity and bone, origin bone tree, start transform, mode and look; strings in the 22 languages | **Medium** · reasoning medium. Inspector following the modifier panel rules; the bone trees and the entity field already exist in the Array modifier. |
| **LS4** | Capture integration: leash attach and detach recorded as modifiers | **High** · reasoning high. New capture logic (leash holder per tick, attach and detach as modifier tracks); needs MC3. |
| **LS5** | Polish found in use (fences, several ropes, shader and soft-transparency checks) | **Medium** · reasoning medium. Polish found in use. |

LS0–LS3 only need the modifier system; LS4 needs MC3.

## 12. Decisions and remaining questions

**Answered by the developer**

1. Nested groups: yes.
2. Group and member values combine as in 2.2: yes.
3. No modifiers for groups for now; Leash modifiers need no group support.
4. The converter imports 2.2 groups the way 2.2 does.
5. Sound detection with the client listener, recorded once and always the same variant (see 10.2).
6. Record every non-footstep sound; footsteps are not recorded.
7. Playback of sound clips on non-actor replays on the client: yes.
8. Leash destination mode *Block* next to *Entity*.
9. Attach and detach as a track of the modifier.
10. The sound recording is an option of the mob capture menu, chosen per take.

11. **Default of the sound option:** off when the overlay opens for the first time; the choice is
    remembered afterwards.
12. **Block destination:** a fixed world position by default, with an animatable **Relative**
    toggle (offset from the base transform of the holder) that can be switched along the film.

**Left to each phase group (not design questions):** the detailed blueprint of the replay groups
(RG0: names of the data fields, undo rules, list UI), the check of what the sound listener
exposes (MS0/MS2: seed or resolved variant), and the blueprint of the Leash (LS0: data model,
rope geometry, render route per form type, vanilla offsets of both ends).
