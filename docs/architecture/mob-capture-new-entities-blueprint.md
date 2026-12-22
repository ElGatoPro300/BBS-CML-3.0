# Mob capture: entities that appear during a take (NE series)

> **Status:** NE0 (this document) **NE1 ✅** (section 11), **NE2 ✅** (sections 12 to 14), **NE3 ✅** (section 15), **NE4 ✅** (section 16), **NE5 ✅** (section 17), **NE6 ✅** (section 18), **NE7 ✅** (section 19) and **NE8 ✅** (section 20): **the series is complete**, with one addition after it (section 21). Compiled; the checklist of section 10 is still to be walked in game. Decisions signed off in conversation on 2026-12-22. **Reworked the
> same day:** the options are split in *Player capture* and *Entity capture*, with tabs in the record menu, in place of the first NE1 (a plain take
> with no option at all). The phases were numbered again. Extends
> [mob-capture-blueprint.md](mob-capture-blueprint.md). 3.0 only: 2.2 has no such feature, so there is nothing to port.

---

## 1. Problem statement

The mob capture makes a replay of the entities picked in its window when the take starts, of the ones the player hits or uses, of the
successor of a captured mob that is converted, and of the experience orbs that appear. Every other entity born during the take is lost: an
iron golem next to villagers, a horde of zombies, a spawn egg, a calf. The film then misses a part of the scene, or shows a real entity made
by an action clip, which walks where it wants.

Wanted: an option that records those entities too, each as a replay that appears at the tick it was born, with a submenu that chooses the
types (**Exclude** or **Include**), and with no real copy of them when the film plays.

With it, the options of the capture are put in order: some of them (ropes, orbs, particles) are about what the player does and apply to every
take, but they can only be seen and changed in the window of nearby mobs. They get a place of their own.

## 2. What the code does today (read on 2026-12-22)

### 2.1 Capture

| Piece | What matters here |
|---|---|
| `MobCaptureRecorder.capture(film, tick, target, refresh, inherit, vanilla)` | Makes the replay (form, hitbox, shadow, group) and starts the session. **Everything a new entity needs is here already**; with an `inherit` it also calls `MobDeathCapture.appear`, which hides the replay before the tick. |
| `openTypeGroup(film, typeId, label)` | The group of a type in this take, made once. |
| `ConversionTracker` + `CLIENT_MOB_CONVERSION` (`c19`) | The server announces an entity by id; the client waits until it is in its world, then captures it. **The model to follow.** |
| `OrbCapture` | Scans around the player for orbs of `age <= 20`. **Not the model to follow**, see 2.2. |
| `MobCaptureRecorder` size | 1292 lines, over the limit of the rules: the feature goes in classes of its own and the recorder must not grow. |

### 2.2 Why the client cannot tell a birth on its own

`Entity.age` on the client counts from the moment the client got the entity. An old zombie that comes into tracking range looks newborn. For
orbs this is harmless; for mobs it would capture everything the player walks up to. Only the server knows.

### 2.3 Where births go through on the server (read in the 1.21.1 bytecode)

All of these end in `ServerWorld.spawnEntity`, which `ServerWorldMixin.onSpawnEntity` hooks already (it calls
`ActionManager.spawnedEntity`):

- breeding (`AnimalEntity.breed`), natural spawns (`SpawnHelper`), golems (`LargeEntitySpawnHelper`), spawn eggs and `/summon`
  (`EntityType`), slimes that split (`SlimeEntity.remove`);
- conversions as well: `MobEntity.convertTo`, and the lightning of a pig or a villager, which does **not** use `convertTo`.

Entities read from a chunk go through `loadEntities` / `addEntities`, which do **not** call `spawnEntity`, so a loaded entity is never taken
for a birth.

Natural spawns happen **at least 24 blocks** from the player (`576` squared distance), often outside the default radius of 32: the entity has
to be remembered until it comes near (D-NE5).

### 2.4 Playback: what would make a real copy

- Using an item records **two** clips: the action, with **Don't spawn entities** (`ActionClip.capturedSpawns`) switched on by
  `ActionRecorder.spawned`, and a `SpawnEntityActionClip` that makes the entity, with its UUID in `recorded_identity`. The toggle asked for
  exists; what is missing is to switch off the second clip when the entity has a replay.
- `ActionRecorder.composeClips` does this for orbs, by type. By type is not enough here: an excluded type must still be spawned by its clip.
- The form of a captured mob keeps its UUID in `mobNBT`, and `EntityActionTarget.isCaptured` already reads it so that an interaction with a
  captured mob does not reach the real one. So feeding two captured cows makes no second calf.
- `FilmDocumentController.receiveActions` gets the clips after the take ended, when the captured replays are in the film.

### 2.5 Options that apply to a plain take but live in the window of nearby mobs

A take started without the window sends no `MobCaptureSetup`, and the recorder then reads the **saved** choices: ropes, orbs, particle effects,
world particles, particle types and excluded NBT keys. So a plain take already records the fishing line, the leads and the swirls of the player,
which is wanted, but the only place to see or change those options is a window about mobs that such a take never opens.

### 2.5b The record menu

- `UIRecordOverlayPanel` (280 x 170) has the icons of the keyframe groups and the toggle *Add mobs* (`mobToMorph`, off each time it opens). With it
  on, picking a group closes the menu, opens `UIMobCaptureOverlayPanel` (500 x 480, tabs *Entities* and *Conditions*) and the take starts from
  there. Closing that window opens the menu again (`onMobCaptureCancel`).
- The same class, without the toggle, is the menu that inserts a keyframe (`UIFilmController`, Ctrl). It must not get the tabs.
- The record key in the world opens the capture window only with the setting *mob capture on Alt*; without it the take starts at once.
- Children drawn outside a `UIOverlayPanel` do get their clicks (`dispatchToChildren` does not look at the area of the parent), and a click that
  nothing takes closes the window. The first 4 pixels at each side of an edge belong to its resizing, and `afterResizeApplied` keeps only the
  panel inside the screen, not what sticks out of it. The size and place of a window are saved by class (`getLayoutId`).

### 2.6 Co-op takes

Ropes, orbs, particle effects and world particles are off in a co-op take since RP8 (`93af2d801`), on purpose:
`CoopSessionClient.sendTakeDirect` sends **only the keyframes of the player**, so a replay made by the take, or a modifier on it, stays in the
client that recorded it and never reaches the film of the room. Every member would also record the same orb, one copy each. New entities have
both problems, so they are off too. Section 9 says what it would take to change that.

### 2.7 Takes recorded from the editor

`FilmRecordingSession` uses the same `MobCaptureRecorder`, but tells nothing to the server: there is no `ActionRecorder`, so
`hasActiveRecorders` is false and **conversions and hits are not announced either**. The player stands in for the controlled replay
(`FilmActorControl.toggleControl` teleports it there), so the player is a valid origin of the area in both kinds of take.

## 3. Decisions

| Id | Decision |
|---|---|
| D-NE1 | **The options are split by what they are about** (section 6.1). *Player capture* applies to **every** take, with or without entities. *Entity capture* applies only to a take that has it on: no picks, area, sounds or new entities without it. The settings of *Settings › Recording* (capture by hitting, projectiles, mob actions) stay as they are. |
| D-NE1b | The record menu loses the toggle *Add mobs* and gets **two tabs that hang from its lower edge, at the right** (first built at its side, moved in section 13): *Entity capture* and *Player capture*. The entities one has its own toggle inside. |
| D-NE1c | **The group icons stay visible on every tab and always start the take.** The step of the second window goes away: what is chosen in the tabs is what the take uses. |
| D-NE1d | **Changed on 2026-12-22 after trying it:** what the menus were left with is remembered while the game runs, the toggle of the entities too (section 13). It is off when the game starts, and its tab is marked while it is on |
| D-NE1e | *Player capture* in the singular ("Captura del jugador"): the one who records. The option *Capture players*, which is about the **others**, is renamed *Include other players* so the two are not confused. It stays with the entities. |
| D-NE1f | One value per option, also when it reaches captured entities (the lead of a captured mob, its swirls). It is not repeated in the other tab; the tooltip says it covers both. |
| D-NE1g | The excluded NBT keys are an option of the entities, but a mob captured by hitting it in a plain take keeps using the saved list, as today: it says **how** a mob is written, not whether it is captured. |
| D-NE2 | New option **Record new entities** in *Entity capture* › *Conditions*, **on** by default. Off with the entities off. |
| D-NE3 | The server announces births. The feature needs the mod on the server; the window says so when it is missing (section 6.3). |
| D-NE4 | **The area follows the player** when the origin is the player, and is fixed when it is a point. The world particles use the same area while the entities are on, so both agree; with them off they are taken from wherever the server sends them, as today. The list of the Entities tab is still made once, when the window is open. |
| D-NE5 | An announced entity is a **candidate for the whole take**: it is captured the first time it is inside the area, and its replay is hidden before that tick. A zombie born 40 blocks away that walks to the player is recorded. |
| D-NE6 | For new entities **the height always counts** (a sphere), also with *Include height* off: otherwise the area is a column that takes the mobs of every cave under the scene. |
| D-NE7 | Types: mode **Exclude** (default) or **Include**, with **one list per mode**, both saved. With a shared list, a change of mode would turn its meaning around. Exclude with an empty list records everything; Include with an empty list records nothing, and the submenu says so. |
| D-NE8 | **No limit by default.** The submenu has *Maximum new entities*, `0` for no limit. When a limit is reached the author is told once during the take and at its end, with how many were left out. |
| D-NE9 | The replays go in the group of their type (`openTypeGroup`), the same one as the entities picked at the start. |
| D-NE10 | What has a system of its own, or acts on the world, is never a candidate and is not listed (section 4). |
| D-NE11 | A conversion is not a birth. The successor of a captured mob follows it as today; the successor of a mob that was **not** captured is not taken, as the author left that mob out. |
| D-NE12 | Duplicates are avoided **by UUID, entity by entity**, never by type. |
| D-NE13 | Off in co-op takes, as the other options (2.6). |

## 4. What is never a new entity

| Left out | Why |
|---|---|
| Players, film actors | Players have their own options; an actor is a replay already |
| Items | `WorldItemActionClip`, `ItemDropActionClip` |
| Projectiles (`ProjectileEntity`: arrows, rockets, bobbers, bullets of the gun) | `ProjectileCapture`, `ProjectileActionClip`, Fishing line |
| Experience orbs, leash knots | `OrbCapture`, `LeashCapture` |
| Primed TNT, falling blocks, lightning | They change the world: a replay would show them, but nothing would explode, land or burn. Their clips and blocks play them for real |
| Area effect clouds, markers, interactions, ominous item spawners | Nothing to draw as a form |
| **What the film itself spawns** | Entities made while a clip runs (`ActionManager.executions` not empty) or by the playback are in the film already |

The rest are candidates: living entities, boats, minecarts, armor stands, end crystals, item frames, paintings, displays, and the entities of
other mods.

## 5. Architecture

### 5.1 Domain (pure Java, `src/main`, `mchorse.bbs_mod.film.capture`)

| Class | Role |
|---|---|
| `EntityTypeFilter` | `record (Mode mode, Set<String> types)`, `accepts(String typeId)`. Ids of a mod that is not loaded are kept |
| `SpawnCandidates` | The announced ids. `announce(id)`; `tick(Resolver, Sink)` resolves each one: not in the client world yet (dropped after a wait of 200 ticks), removed, refused by the filter, outside the area (stays), inside (captured). Holds the limit and counts what it left out |
| `CaptureArea` | The area of a take around an origin that moves or not; gives a `CaptureConditions` per tick, with or without the height. Replaces the fixed area of `PacketParticleCapture` |

`Resolver` and `Sink` are interfaces, as in `ConversionTracker`, so `tools/check_capture_domain.py` can test the class with no game.

### 5.2 Server adapter (`src/main`)

- **`CaptureListeners`** (owned by `ActionManager`): the players with a capture running. The client starts and stops it with a new packet,
  `SERVER_MOB_CAPTURE` (`s17`: running, wants births), so it works the same from the editor and in the world. Same permission checks as
  `handleActionRecording`; cleared on disconnect and when the server stops.
- `broadcastMobConversion` and `broadcastMobCombatHit` go to the recorders **and** the listeners, each player once. This gives the editor takes
  the conversions and hits they miss today (2.7).
- **`CLIENT_ENTITY_SPAWNED`** (`c22`: entity id), sent by `ActionManager.spawnedEntity` when `executions` is empty, no conversion is running
  and `CapturableSpawns.accepts(entity)`, to the listeners that want births, in the same world and within 256 blocks (the largest radius).
- **`CapturableSpawns`**: section 4, in one place, used by the server and by the list of the submenu.
- `MobEntityMixin.convertTo` wraps the call instead of only reading its return, to mark that a conversion is running. The lightning of a pig or
  a villager needs no mark: the client runs the search for successors first (5.3).

With nobody listening the cost is a check of an empty set per spawn.

### 5.3 Client adapter (`src/client`)

- **`SpawnCapture`**: holds `SpawnCandidates`, resolves ids in the `ClientWorld`, opens the group of the type and calls the recorder. It
  refreshes the film UI once per tick, not once per entity, so a horde does not rebuild the list twenty times.
- **Order in `recordTick`:** sessions, then `captureSuccessors`, then new entities. What a conversion takes is captured already and is not taken
  twice. The early return for no sessions and no conversions has to count the candidates.
- `capture` gets the "appears at this tick" flag apart from `inherit`, so a new entity and a successor share `MobDeathCapture.appear`.
- The recorder gets **two setups**, `PlayerCaptureSetup` (always there) and `MobCaptureSetup` (`null` with the entities off), in place of the nullable
  `Boolean` fields (`recordRopes`, `recordOrbs`, ...) that fall back to the saved choice. Both are read from the same saved group,
  `ValueMobCaptureConditions`, with the same ids, so nobody loses their choices and there is nothing to migrate.

### 5.4 No duplicates at playback

`CapturedSpawnClips` (`src/main`, `actions`), called by `receiveActions` before the clips go into the replay, for every
`SpawnEntityActionClip` of the take:

| Case | Result |
|---|---|
| `recorded_identity` is the UUID of a captured mob of the film | The clip is switched off (kept, as for orbs), so the author can switch it on again |
| Only a passenger of its data is captured (an excluded chicken with a captured zombie) | The passenger is taken out of the data; the rest spawns |
| None is captured | Nothing changes: it spawns as today |

The UUID reader of `EntityActionTarget` moves to a shared helper. This also mends a case that is wrong today: a mob from a spawn egg that the
player then hits is captured **and** spawned.

No new toggle is needed: **Don't spawn entities** is in every action clip and stays as it is. The clip that spawns has its own *Enabled*.

## 6. Interface

### 6.0 Record menu (`UIRecordOverlayPanel`)

```
+--------------------------------------+        +------------------------------------------------+
| Record                             x |        | Record                                       x |
|                                      |        |  [x] Capture entities                          |
|   Pick a group of keyframes to       |        |  | Entities | Conditions |                     |
|   record:                            |        |  ... the pages of today's window ...           |
|                                      +---+    |                                                +---+
|                                      | E |    |                                                |=E |
|                                      +---+    |                                                +---+
|  (o)(o)(o)(o)(o)(o)(o)(o)(o)(o)      | P |    |  (o)(o)(o)(o)(o)(o)(o)(o)(o)(o)                | P |
+--------------------------------------+---+    +------------------------------------------------+---+
      no tab open (as today)                          Entity capture open
```

- **E**: *Entity capture*. **P**: *Player capture*. Icons with a tooltip; a click opens the page, a click on the open one goes back to the small menu.
  E is lit with the accent color while the entities are on, whichever page is open.
- *(Replaced by section 13: the window has one size for every page, and the tabs are below it.)*
- With *Capture entities* off, its pages can be read and changed all the same (section 14). With it on and nothing picked and *Record new entities* off, the take is a plain one.
- `UIRecordOverlayPanel` only holds the tabs. The pages are elements of their own (`UIEntityCapturePage`, `UIPlayerCapturePage`), so the window of
  the record key in the world is made of the same ones: tabs *Entities*, *Conditions* and *Player*, the toggle and its *Start* button.

### 6.1 Where each option goes

| *Player capture* (every take) | *Entity capture* (only with it on) |
|---|---|
| Record ropes | Entities in range, vanilla playback |
| Record experience orbs | Radius, *Include height*, origin and coordinates |
| Record particle effects | *Include other players*, name tags, ModelForms |
| Record world particles and particle types | Record mob sounds |
| | Excluded NBT keys |
| | **Record new entities** and **Types of new entities…** |

*Types of new entities* can be changed also with *Record new entities* off (section 14). The tooltip of the *Conditions* tab gets one line with the state of the
option.

### 6.2 Submenu (`UISpawnTypesOverlayPanel`)

- **Mode**: *Exclude* / *Include*, with one line below that says what it does now ("Everything is recorded except the list", "Only the list is
  recorded", "The list is empty: nothing is recorded").
- Two lists with a search each: **all types** and **chosen types**. A click moves a type from one to the other. A row shows the name of the game
  in the language of the player and the id; the search reads both, so `zombie`, a translated name or the id of a mod all work.
- **Clear** empties the list of the current mode.
- **Maximum new entities** (`0`: no limit), with a tooltip about the cost of many replays.

Built with `UISearchList`, as the panels of the excluded keys are. All of it is saved in `ValueMobCaptureConditions`.

### 6.3 The mod on the server

- The tooltip of the toggle always says that in multiplayer the server needs the mod.
- When the player is on a server without it (`ClientNetwork.isIsBBSModOnServer()` false), the page shows a visible notice below the toggle and
  the toggle is disabled, keeping its saved value.

### 6.4 Texts

In the 22 languages in the same change, with parity checked. The names of the types are the ones of the game.

## 7. Phases (one per request)

| Phase | Scope | Result | Difficulty · reasoning |
|---|---|---|---|
| **NE0** ✅ | This blueprint | — | Low · medium |
| **NE1** ✅ | The split: `PlayerCaptureSetup` next to `MobCaptureSetup`, the recorder with both and no nullable fields; the options of the player leave *Conditions* for `UIPlayerCapturePage`, a third tab of the capture window; *Include other players* | The same takes as today, with the options in their place | Low · medium: every reader of the options, on the client and in the packet of the action recording |
| **NE2** ✅ | The record menu (with the texts that say "this window", section 11): the two tabs, the pages, the toggle inside *Entity capture*, sizes per page; the second window and `onMobCaptureCancel` go away in the editor | The options of the player can be changed without the entities, and a take starts with one click | Medium · medium: sizes, small screens, keys, the insert-keyframe menu untouched |
| **NE3** ✅ | `CaptureListeners`, `s17`, `c22`, `CapturableSpawns`, conversion mark; conversions and hits in editor takes | Editor takes follow conversions and hits | Medium · high: threads, permissions, disconnects, what the film spawns |
| **NE4** ✅ | `EntityTypeFilter`, `SpawnCandidates`, `CaptureArea`, `SpawnCapture`, the toggle and its value, groups; the area follows the player, also for world particles; domain checks | New entities are recorded | Medium · high: order of the tick, replays that appear, many at once |
| **NE5** ✅ | `CapturedSpawnClips` and the shared UUID helper; domain check | No real copy when the film plays | Low · medium |
| **NE6** ✅ | Submenu, limit, notices, summary, server tip, texts | The types can be chosen | Medium · medium |
| **NE7** ✅ | The particle types of *Player capture* as a list of chosen particles with a picker, in place of the text separated by commas (section 14.1) | The types are picked and not typed | Medium · medium |
| **NE8** ✅ | Closure: review of the limits, documents, in-game checklist | — | Low · low |

NE4 can be tried with the default (Exclude, empty). Checks extend `tools/check_capture_domain.py`; no new script.

## 8. Risks

- **NE2 changes a known flow.** Who is used to the toggle and the second window finds tabs instead. The rule about not removing elements of the interface is
  kept: every option is still there, one click nearer. The commit message has to say where they went.
- **Two windows with the same pages** (the menu and the one of the record key): they share the elements, so an option is written once.
- **Many replays.** With no limit, a long take at night can make hundreds. The cost is one session per entity per tick and one actor-less replay
  when it plays. The notice, the filter and the limit are the answer; NE4 measures a horde of 50 in game.
- **Caves.** The sphere takes the mobs of a cave within the radius. A smaller radius or the filter helps; "only what the player sees" is a
  possible follow-up, not planned.
- **A birth at the start.** An entity born between the window and the end of the countdown is neither picked nor announced to a running take. The
  listener starts when the take is asked for, before the countdown, and the candidates wait until the take runs.
- **Server versions.** A server with an older version of the mod does not know `s17`: births are not recorded and nothing else changes. NE3 checks that
  the unknown packet is ignored.

## 9. Limits and what is left out

- **The world goes on during playback.** Real villagers can make another golem, and a real spawner another zombie. Only what the film does is
  controlled.
- **Breeding animals that are not captured.** The film feeds the real ones again, so a real calf can be born next to the captured one. With the parents
  captured too it does not happen, as what is done to a captured mob does not reach the real one.
- **A thrown egg** flies again as a real projectile and can hatch a real chick, by chance, next to the captured one.
- **Explosions.** A captured creeper from an egg explodes only in the picture, as any captured creeper.
- **Particles left out, in a take with a point of view clip:** the ones the list of *Player capture* leaves out can still be in what that camera records.
- **Co-op takes** (2.6). To support them, one member (the host) would record the world and `sendTakeDirect` would carry the captured replays, as
  `RecordingMobs` does for a take of one player; the room must agree on who records and drop repeated UUIDs. It would bring back ropes, orbs and
  particles too, so it is a series of its own, after this one, if the author wants it.
- **Orbs keep their own option and class.** `OrbCapture` flies the orb into who takes it, which a plain replay does not.

## 10. In-game checklist (to be walked by the author)

**What is recorded**

1. Breed two captured cows: the calf appears at its tick, small, in the group of its type; when the film plays there is one calf.
2. A spawn egg on the ground and on an adult; one that is then hit; a dispenser with an egg.
3. An iron golem built by the player, and one made by villagers.
4. A horde of 50 by `/summon`: whether the game suffers. One mob that is born far away and walks to the player.
5. A slime that splits: the small ones are recorded.
6. Walk out of the starting area: births near the player are recorded. The same with a fixed point as the origin: they are not.
7. A mob born in a cave far below, *Include height* off: not recorded.
8. *Record new entities* off, and *Capture entities* off: no new entity.

**What is not a birth**

9. A villager turned by a zombie, a pig struck by lightning, a mooshroom that is sheared and a tadpole that grows: captured, the replay goes on with what
   it became; not captured, what it became is not recorded.
10. What the film spawns while the take runs, in one that starts in the middle of a film with clips of its own.

**Types and limit**

11. Exclude and Include with a list, and Include empty; the lists survive a change of mode and a restart.
12. A limit of 3 with 5 births: three replays, the notice during the take and the one at its end.
13. The window of the types: how long it takes to open with many mods, the search by name and by id, a big interface scale.

**At playback**

14. A spawn egg in a take of the world: one mob, and its clip switched off. The same with the type excluded: the real one is spawned.
15. A chicken jockey with only the zombie excluded, and with only the chicken: the one that was left out is spawned by a clip.

15b. A captured mob that was there before the take: it is not seen nor heard with the film open in the editor and while it plays in the world, its
   replay is, and it comes back on leaving. A mob of the same type that was not captured is always seen. With *Hide the captured entities* off, both are.
15c. A take over that film: the mob is seen again if it is picked or hit, and what is captured during the take is seen until it ends.

15d. A zombie and a villager far apart, on hard: after the take both are back where they were at its start, also when the villager was turned. The
   same after playing the film. A zombie that drowns, a creeper that explodes and a pig struck by lightning come back.
15e. A mob killed right before the take ends comes back standing, and a slime does not leave small ones. A tadpole that grew comes back as a tadpole and
   stays one. A jockey, or a villager in a boat, comes back riding.
15f. With *Auto capture mobs* off, the hits, conversions, leads and mounts of the entities that were picked are still recorded.

**Player capture**

16. A take with the entities off: ropes, orbs and particles as *Player capture* says. Each of its options off: it is not recorded.
17. The particle types: add several in a row, copy, paste, Exclude and Include with `/particle flame` and `/particle heart`. The picker of the Vanilla
    Particle form works as before, with its arguments.

**Window, editor and multiplayer**

18. The record menu: it does not move between tabs, the choices are remembered, a big interface scale, the keys of the groups, *Outside*, and the menu
    that inserts a keyframe with no tabs. The tooltip of *Conditions* from both tabs.
19. The record key in the world with *mob capture on Alt* on and off. The options saved before this series are still there.
20. The same births in a take recorded from the editor; hits on a captured mob there make a damage clip.
21. Undo after the take: one step.
22. Multiplayer: a server with the mod and one without it (the notice). A co-op take: nothing of this.

## 11. NE1 implementation notes ✅ (compiled; `check_capture_domain`, `check_particle_emission` and `check_ropes` pass; not run in game)

| Piece | What it does |
|---|---|
| `PlayerCaptureSetup` (`main`, `film.capture`) | A record with the five options of the player and `saved()`, which reads them from `ValueMobCaptureConditions` with the ids they had. A take reads it once, when it starts |
| `MobCaptureSetup` | Only the choices about the entities |
| `MobCaptureRecorder.begin(film, tick, setup)` | Takes the place of `bulkCapture` and is called at the start of **every** take, from `Films` and from `FilmRecordingSession`; `setup` is `null` when the window was not used. The nullable `Boolean` fields, their fallbacks and the four repeated co-op checks are gone (one `records(option)`) |
| `PacketParticleCapture` | Gets its types always, so it no longer reads the settings |
| `UIPlayerCapturePage` | The third tab, *Player*, of the capture window. Public and with no setup to be given, so NE2 can put it in the record menu |

**What changes for the author.** The options of the player are saved **when they are changed**, not when the take starts, as they are not choices of one
take: closing the window with *Cancel* keeps them. The ones about the entities still wait for *Start*. *Capture players* is now *Include other
players*, also in the summary. Everything else records as before.

**Texts.** Two new keys (`tab_player`, `section_player`) and two changed (`players`, `summary_players`) in the 22 languages, parity checked. Least sure
of the wording: `ar`, `az`, `fa`, `he`, `th` and `ur`.

**Left for NE2.** The tooltip of *Record world particles* says "inside the area of this window". It is right while the page lives in the window; in the
record menu it has to say that the area counts only with the entities on.

## 12. NE2 implementation notes ✅ (compiled; not run in game)

| Piece | What it does |
|---|---|
| `UICaptureTabs` | The two tabs that stick out of the lower right side of a window. The one of the entities is marked with the accent color while the capture is on; the open one has the look of an active icon |
| `UIEntityCapturePage` | The toggle *Capture entities* and the tabs *Entities* and *Conditions*, moved out of `UIMobCaptureOverlayPanel`. `take()` saves the choices and gives them, or `null` with the capture off |
| `UIRecordOverlayPanel` | The toggle *Mob to morph* is gone. A tab opens its page in the same window, over the icons of the groups; the same tab closes it. `getLayoutId` has the page, so each one keeps its size, and the window does not move when it changes |
| `UIMobCaptureOverlayPanel` | Only the window of the record key in the world. It has the same tabs and pages, with the capture **on** when it opens, as it is opened to capture. The third inner tab of NE1 is now the tab of the player |
| `UIOverlayPanel.getRightMargin()` | The space a window keeps free at its right when it is held inside the screen; 0 for the rest |

**Gone:** the second window in the editor, `openOnContext`, `onMobCaptureCancel`, `setMobToMorph`, `MobCaptureSetup.captureMobs`, and the keys
`record.mob_to_morph` and `tab_player`.

**A take that could not start** clears `MobCaptureSetup.pending`, so its picks do not go to the next one.

**Texts.** Three new keys; the tooltip of *Record world particles* and the description of the setting *mob capture on Alt* no longer speak of "this window"
or of *Record outside*. In the 22 languages; least sure of `ar`, `az`, `fa`, `he`, `th` and `ur`.

**To look at in game:** points 14 and 15 of the checklist. The first 4 pixels of a tab belong to the resizing of the window.

## 13. NE2 adjustments after the first try ✅ (compiled; not run in game)

Asked by the author: the tabs belong in the row below and must not move, and the menus must remember their options in the session.

- **One size.** The window of the record menu keeps its size (440 x 380 by default, 360 x 300 at least) with any page open or none, and stays centered,
  so nothing moves when a tab is clicked. It has its own saved size and place (`.capture`), apart from the menu that inserts keyframes. Growing only
  upwards from a fixed lower edge was considered and left out: the window would open off center.
- **Tabs below.** `UICaptureTabs` hangs from the lower edge, at the right; `getRightMargin` is now `getBottomMargin`.
- **The icons of the groups** are together in the middle of the row (22 wide, 4 apart) whatever the width, also in the menu that inserts keyframes;
  `addGroup` adds one (*Outside*).
- **`EntityCaptureMemory`** (client, held by `BBSModClient`, as `Films` is made again in every world): the toggle, the open inner tab, the open types, the
  entities picked and their vanilla playback, and the conditions. The same for every film.

| What | Until |
|---|---|
| Toggle, inner tab, open types | The game is closed |
| Entities picked, vanilla playback | The game is closed or another world is joined |
| Conditions | Always: saved when the window closes, also without starting a take |
| Options of the player | Always (NE1) |

- **Entities by UUID.** `MobCaptureSetup.selectedEntities` and `vanillaPlaybackEntities` hold UUIDs and not ids of the network, which change when an
  entity is loaded again. One that leaves the area is out of the list but keeps its mark; if it is not in the area when the take starts, it is not
  captured.
- **The window of the record key** shares the memory but starts with the toggle on, and changing it there does not change the one of the record menu.

## 14. NE2 adjustments, second round ✅ (compiled; not run in game)

- **The summary of the conditions is the tooltip of the *Conditions* tab** (`CaptureConditionsTooltip`): a bold title and a gray line per condition, in the
  colors the summary had, from whichever tab is open. The summary inside *Entities*, its *See more* link and the setting
  `recording.mob_capture_conditions_summary` are gone, with their texts in the 22 languages, so the list has all the height. The lines are read from the
  setup when the tooltip is drawn. On the light tooltip style the gray is darker, to be read.
- **The pages can be changed with *Capture entities* off**: nothing is dimmed and the lists scroll. What is chosen is kept for when it is on.
- **The icon of *Entity capture*** is the white mob (`Icons.MORPH`) and is faint while the capture is off (`UIIcon.faint`), from any tab.
- A new inner tab, such as the types of new entities (NE6), gets its own summary in the same way if it needs one.

### 14.1 NE7: the particle types of *Player capture* (planned)

Asked by the author on 2026-12-22. Today the types are a text separated by commas (`world_particle_types`), which has to be known by heart.

- **The list of the chosen types**, a row for each with its animated icon, its name and an icon to take it off; empty, it says that every type is recorded.
- **Icons of operations** over it: add, take off the selected, clear, copy and paste the list.
- **Adding opens the picker that exists**, `UIParticleListOverlay` (search, favorites, filter by mod, animated preview). To be checked: whether it can stay
  open to add several in a row, and be used with no arguments.
- **The look** is the one of the lists of the Particle group (*Move or copy*: `UIParticleTransferMenu`, `UIParticleEmitterPickOverlay`): rows with an icon,
  a search over them, `UISearchList`.
- **The saved value does not change**: the widget writes the same text, read by `ParticleTypeFilter`, so nothing is migrated and the types of a mod that is not
  loaded are kept.
- **To decide then:** whether it also gets the modes *Exclude* and *Include*, as the new entities have. If NE6 leaves a list of chosen types that serves for
  both, this one uses it.

## 15. NE3 implementation notes ✅ (compiled; `check_capture_domain`, `check_particle_emission` and `check_ropes` pass; not run in game)

- **`CaptureListeners`** (owned by `ActionManager`): the players with a capture running, by UUID, so a respawn does not lose them, each with whether it wants
  the births. `MobCaptureRecorder.begin` and `finish` tell the server with `s17`, so takes of the world and of the editor go the same way. The permission is
  the one of `handleActionRecording`; a player is forgotten on disconnect, and all of them when the server stops.
- **Hits and conversions** go to whoever records or captures in that world, each player once: takes of the editor get them now. The hits are what is new there. The conversions were
  followed already, by looking for a mob that has just appeared where the captured one vanished; now the server names the successor, so it is not a guess.
- **The hits of the player in a take of the editor are written too.** In a take of the world they are left out, as the recorded actions of the player carry
  them; a take of the editor records no actions, so the captured victim gets its damage clip (`Take.recordsActions`).
- **Births** (`c22`): sent by `ActionManager.spawnedEntity` to the listeners that want them within 256 blocks, when no clip of the film is running and
  `CapturableSpawns` accepts the entity. **The client asks for none yet** (`births` is `false`) and has no receiver: NE4 adds both.
- **What is not a birth:** the successor of a conversion (`MobEntityMixin` wraps `convertTo`) and what `DamageControl` puts back when it restores the world.
  The second one was not in the plan: a take that restarts the actions of the film would have recorded the mobs that come back.
- **Servers with an older mod** do not know `s17`: the client asks with `ClientPlayNetworking.canSend` and does not send it.
- **To look at in game:** a clip of the film that hits a captured mob during the take is announced like any other hit, as it was already in takes of the world.

## 16. NE4 implementation notes ✅ (compiled; `check_capture_domain`, extended, and `check_particle_emission` and `check_ropes` pass; not run in game)

- **Record new entities** in *Conditions* (`record_new_entities`, on by default), with its line in the tooltip of the tab, which was planned for NE6. The
  tooltip of the option says that in multiplayer the server needs the mod; the visible notice is still for NE6.
- **`SpawnCandidates`** (pure) holds the announced ids and **`SpawnCapture`** resolves them in the world of the client, after the sessions and the successors
  of the conversions. A birth goes to the group of its type and its replay is hidden until its tick. The vanilla playback is the default of the settings.
- **A birth waits for the whole take.** The plan dropped after 200 ticks the ones that were not in the world of the client; that broke D-NE5 for a mob that is
  born farther than the client sees and walks to the player. An id that waits costs a lookup per tick.
- **Births during the countdown** are noted and captured at the first tick of the take, if they are inside.
- **No `CaptureArea`:** `MobCaptureSetup.area` already gave the area around a point, so it is asked for at every tick, and `CaptureConditions.withHeight`
  gives the sphere of the births. The world particles use the same moving area, with the height as the option says.
- **`EntityTypeFilter`** is in place with nothing left out; its lists are saved and edited in NE6, with the limit.
- **Until NE5** a take of the world that records the clip of a spawn egg plays both: the replay and the real mob of the clip.
- **To look at in game:** a horde of 50 (section 8).

## 17. NE5 implementation notes ✅ (compiled; not run in game)

- **`CapturedSpawnClips.leaveOut`** (`src/main`, `actions`) goes over the clips of a take in `FilmDocumentController.receiveActions`, before they go into the
  replay, so it is in the step of the history of the take and in what is sent to the server. It works as the table of 5.4 says: the clip of a captured mob
  is switched off and kept, and a captured rider is taken out of the data of its mount.
- **`CapturedMobs`** has the reader of the UUID that a captured mob keeps in its form, shared with `EntityActionTarget`, which had it inside.
- **Orbs** keep their own switch (`ActionRecorder.showOrbsAsReplays`), as it goes by the option and not by the replays.
- **Checked** outside the game, once and not kept: riders and riders of riders in the NBT, with and without captured ones. The check of the domain has no
  Minecraft classes in its classpath, so it does not cover this. The switch of the clip has to be looked at in game.
- **Films recorded before** are not changed: their clips can be switched off by hand.

## 18. NE6 implementation notes ✅ (compiled; `check_capture_domain`, extended, passes; not run in game)

- **`UISpawnTypesOverlayPanel`**, opened from *Conditions*: the mode with a line that says what it does now, the available types and the chosen ones with a
  search each, the limit and *Clear*. `UIEntityTypeList` shows the name of the game over the id, reads both in the search, and moves a type with one click,
  keeping the scroll and the search.
- **What is listed** is asked to `CapturableSpawns`, the class the server uses, with an entity made for each type that never enters the world, as the preview
  of the mob form does. A type that cannot be made is listed. A chosen type of a mod that is not loaded stays in its list, shown by its id.
- **Saved** as `include_entity_types`, `excluded_entity_types`, `included_entity_types` and `max_new_entities`. The filter and the limit are read when the take
  starts.
- **The limit** counts what was captured, not what was tried (`SpawnCandidates`). It is told once over the hotbar during the take, and in the editor when it
  ends, with how many were left out: the ones that were inside the area. The two notices are in `TakeNotices`, shared with the ones of the world particles.
- **A server without the mod**, or with a version older than NE3: the toggle is locked with its value kept, and a notice below it says why.
- **The tooltip of *Conditions*** adds the mode with how many types are chosen and, if there is one, the limit.

## 19. NE7 implementation notes ✅ (compiled; `check_particle_emission` passes; not run in game)

- **`UIParticleTypesList`** takes the place of the text in *Player capture*: a search over the chosen types, and icons to add, take off the selected ones,
  clear, copy and paste. The icon at the end of a row takes that one off. Several are selected with Ctrl and Shift.
- **Adding** opens `UIParticleListOverlay.picker`: the picker of the Vanilla Particle form (favorites, mods, search, animated preview) with a button that adds
  the type or takes it off in place of the arguments, which a type has no use for here. It stays open; a double click does the same, and the types that are
  in the list have a bar at the start of their row.
- **`UIParticleIdList`** is the list both share (picture, name over namespace, an icon at the end). The pictures are made when a row is first drawn, not all of
  them when the picker opens.
- **Copy** gives the selected types, or all of them, as the text that is saved; **paste** adds the types of the clipboard that the game has and leaves out any
  other word, and says so when there is none.
- **The saved text is the same**, read by `ParticleTypeFilter`, which now keeps the order. A type of a mod that is not loaded stays in the list.

### 19.1 Exclude mode ✅ (asked by the author on 2026-12-22)

- **Exclude and Include**, chosen over the list with a line that says what the mode does, and a list for each one, as the new entities have
  (`exclude_world_particle_types`, `excluded_world_particle_types`; `world_particle_types` is the list of Include).
- **It starts in Include**, unlike the entities: a list saved before was of the only types recorded, and still means that with nothing to migrate.
- **With none chosen every type is recorded in both modes**, as it always was; recording no particles is what the option over the list is for.

## 20. NE8 closure notes ✅ (compiled; all the checks of the capture pass; not run in game)

The series was read again against the decisions of section 3. Two things did not hold and were mended:

- **D-NE11, conversions that vanilla does not make with `convertTo`:** the lightning on a pig or a villager, a mooshroom that is sheared and a tadpole that
  grows spawn the new mob like any other, so it was announced as a birth also when the old one had been left out. `LightningConversionMixin`,
  `MooshroomEntityMixin` and `TadpoleEntityMixin` run them with the births paused (`ActionManager.withoutBirths`, since section 22 through `transformMob`). A captured one is followed as before.
- **A captured mount with a rider that was left out** lost the rider at playback, as its clip was switched off as a whole. Now the rider gets a clip of its
  own, where it was and at the same tick. The riders were checked outside the game, once and not kept.

The limits of section 9 that are left need the parents of a birth (breeding), another series (co-op) or are what the game does by itself. No text or key of
the capture is unused.

**Debt:** `MobCaptureRecorder` has 1312 lines, 20 more than before the series, over the limit of the rules. The new behaviour is in classes of its own; the
recorder was too long already, and its sounds are the piece that would come out best.

## 21. Hiding the captured entities ✅ (asked by the author on 2026-12-22; compiled; not run in game)

A mob that lived in the world before the take goes on there, so at playback it was seen next to its replay.

- **Setting** *Hide the captured entities* (`recording.hide_captured_entities`, on by default, with the ones of the capture); its tooltip says what it does.
- **`CapturedEntityHider`** (client) gathers at every tick the UUIDs that the mob forms of the films that are on keep in their NBT: the one open in the
  editor, also when it is stopped, the ones that play and the one that is recorded over. Each text of NBT is read once.
- **Only the entity of the world is hidden.** The one a mob form draws has the same UUID, but is not in the world, so it is told by its id there. It is
  left out in `EntityRenderDispatcher.shouldRender`, which the shadows of Iris ask too.
- **What the running take is capturing is seen**, or it would vanish as it is picked. Other players are never hidden.
- **Sounds:** most reach the client with a place and no entity. One is left out when a hidden entity is within 1.5 blocks and is closer than any other, by
  a margin, as the actor of a replay can be in the same place; when in doubt it is heard. The clips of the film are never left out.
- **It is still there:** it can be bumped into and hit, and the loop of a minecart that rolls and the particles it makes are not left out.

## 22. The world after a take ✅ (reported by the author on 2026-12-22; compiled; not run in game)

`DamageControl` saved an entity just before its first damage, so a villager turned by a zombie came back **where it was hit**, next to the zombie, which
nobody had hurt and stayed there: it was attacked again, for real. A mob that turned into another one or exploded with no damage was never saved, and was lost.

- **Places:** the control notes where the living entities and the vehicles are when it starts and at the start of each take (`rememberPlaces`), and what is
  saved later goes back there, standing still. Only the places are noted for all of them; the rest is still saved when something happens.
- **The attacker is saved too** (`attackedWith`), also when it hurts a player, and so is what a mob rides. A player is never moved by this.
- **Saved without damage:** what `convertTo` converts, the conversions of section 20 (`transformMob`) and a creeper that explodes (`CreeperEntityMixin`).
- **What took part in nothing stays where it is.** A mob that was loaded after the start has no place noted: it goes back to where it was when it was saved.
- **Riders** are no longer saved inside their mount: made again with it they would be there twice.
- It is the same control for the playback of films.
- **NeoForge (Sinytra Connector):** the mixins of sections 20 to 22 have their full descriptors. `growUp` had none, and with the Mojang names the tadpole
  has two methods called `ageUp`: the game crashed at the start.

## 23. Final review ✅ (2026-12-22; compiled; not run in game)

**The world after a take** (`DamageControl`)

- **A mob that turns by itself** was saved with its time used up (the age of a tadpole, the zombification of a piglin or a hoglin, the cure of a zombie
  villager): it turned again as it came back, and was lost. `ConversionTimes` puts that time back to what it was at the start.
- **A mob that was dying** when the take ended got its health back, but the game never takes a death back: it was drawn lying down and dropped nothing the
  next time. It is now made again. A slime is not dead when it is taken away, or it would split.
- **What rides together** is saved together, and is mounted again. A mob that got on something during the take gets off first.
- **In multiplayer**, a second player who starts a take no longer changes the places of the one that is running.

**The capture**

- The setting *Auto capture mobs* off also dropped the hits, the conversions, the leads and the mount of the entities that were picked. It now only
  keeps new ones from joining by themselves.
- A conversion during the countdown is followed: it was ignored, and the successor was lost.
- Hitting a real mob that is hidden (section 21) does not add it to the film a second time.

**Interface:** the summary of the conditions has the sounds too, and the coordinates below 0 are the ones of the block, as the game shows them.

**A mark in the list of entities** for the ones that have a replay in the film already (by the UUID of its mob form, whatever the setting of section 21
says), and for their type with how many there are. The menu remembers what was picked, so another take could capture them again without being noticed.

## 24. The start of the record menu ✅ (2026-12-22; compiled; not run in game)

With no tab open, the menu only had its message in the middle of an empty window. It now has the main switches of the tabs, one card for each.

- **`UICaptureCard`:** the icon of the tab (faint while it is off), its name, a summary of three lines at most and the switch. A click anywhere on it
  turns it on or off. It is drawn with the surface of the buttons, and the accent is stronger while it is on.
- **The only one for now** is the capture of entities: how many picked ones are in range, the radius and whether new ones are recorded. The switch is the
  one of its tab, seen from two places. The tab of the player has no main switch, so it has no card.
- **The message** asks for a group of keyframes, so it goes right over them.
- The menu that inserts keyframes has no tabs and does not change, and the window of the record key opens on a page.
