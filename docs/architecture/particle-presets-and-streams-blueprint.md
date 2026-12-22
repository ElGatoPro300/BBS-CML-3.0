# Particle presets, lighter Particle groups and recorded streams — blueprint (PS0)

> **Status:** PS0 ✅ (this blueprint), PS1 ✅ (light groups, section 11), PS2 ✅ (moving source, section 12), PS3 ✅ (rail turn, section 13), PS4 ✅ (particle stream, section 14; the rolling sound of the minecart, section 15). PS5 ✅ (bridge to emitters, section 16). PS6 ✅ (preset format and loading, section 17). PS7 ✅ (preset menu, section 18). PS8 ✅ (base set, section 19). PS9 ✅ (Record event, section 20). PS10 ✅ (closure, section 21). Decisions signed off in conversation (2026-12-18).
> Nothing was run in game. Every claim marked **[bytecode]** was read from the Yarn 1.21.1 jar with `javap`, every claim
> marked **[read]** from this repo, **[external]** from a public repository (read for how it works, **nothing was copied**),
> **[not verified]** is a guess to confirm in its phase.
> Continues [particle-effects-modifier-blueprint.md](particle-effects-modifier-blueprint.md) (series PE0–PE9, closed). Follows
> [how-to-modifier.md](how-to-modifier.md). Related: [mob-capture-blueprint.md](mob-capture-blueprint.md).

## 1. Problem and goal

Three things came out of testing the Particle effects series in game and of the talks after it:

1. **A moving source made thousands of tracks.** A looped `/execute at @e[type=minecart] run particle ...` on a minecart was
   recorded, but opening the Particle group in the timeline listed thousands of tracks and the game and the UI lagged.
2. **Heavy effects (plugin tornados, spirals) cannot be tracks at all.** Even with the first problem fixed, an effect of
   tens of particles per tick over many seconds is data, not something to edit track by track.
3. **The preset buttons of the modifier are three, tiny and hardcoded** (Potion, Smoke, Hearts), and the game has many more
   particle events (hearts, totem, explosion, torches, campfires, villagers...) that the author may want as a start.

Goal, in four deliverables:

- **A.** Particle groups that stay light: few tracks, a paged timeline, a cheaper playback.
- **B.** A moving source captured as **one** emitter with a keyed position.
- **C.** A **second form for recorded streams** (not editable, compact) for heavy effects, with a bridge back to the editable
  Particle group, under limits.
- **D.** **Particle presets as JSON files** (a base set that ships with the mod, plus the user's own) with a menu, and a
  **Record event** action that writes a preset from a modifier or a Particle group.

Plus a diagnosis of why a minecart took the curves of a rail more straight than the game does (section 8).

## 2. What exists (reuse, do not duplicate)

| Piece | Where | Use |
|---|---|---|
| Shared emitter engine | `particles/emission` (`ParticleEmitterSpec`, `SeededParticleSet`, `ParticleBudget`), `ParticleEffectsEmitting` | Both forms and the modifier emit through it. The budget is `ParticleBudget.DEFAULT_LIMIT` = 32768 alive particles per set **[read]**. |
| Particle group form | `forms/forms/particlegroup` (`ParticleEmitterEntry`, `ValueParticleEmitters`, `ParticleGroupSettings`), panel `UIParticleGroupFormPanel`, playback `ParticleGroupPlayback` | Each emitter has ~21 values; every one is a track `emitters/<id>/<value>` **[read]**. |
| Packet capture | `PacketParticleCapture`, `PacketEmitterMerger`, `PacketEmitterWriter`, `ParticleTypeFilter` | Packets of the server become emitters of a group on a replay of their own. Limit 1024 emitters a take **[read]**. |
| Capture of entity effects | `ParticleEffectsCaptureWriter` (`add`, `addBurst`, `addEmitter`), `EntityParticleCapture`, `EmitterCapture`, `ParticleOrigin` | Already writes the three shapes of modifier a preset needs. |
| Particle picker | `UIParticleSettings` (overlay with the list and the arguments) | The base of the preset menu. |
| General modifier presets | **[not verified]** where they are stored | The user said they save single modifiers with their values; section 7 needs to share a folder or a loader with them. |
| Keyframe channels | `KeyframeChannel#simplify` | Removes a key only when it equals both neighbours, so it never changes a curve **[read]**. |

## 3. What was found

**The minecart case [read]** (`PacketEmitterMerger`). Two packets are the same only if every value is the same, the position
included. A cart moves, so each tick brings a packet at another place and each becomes **an emitter of its own**, up to the take
limit of 1024. Each emitter has ~21 values and `ValueParticleEmitters#getTrackPaths` lists **every visible channel of every
emitter**, keyed or not: about 1024 × 21 tracks. That, and not the disk, is what lagged.

**Playback cost [read]** (`ParticleGroupPlayback#step`). For every emitter and tick it resolves ~21 values, each with a new
text (`prefix + "emitters/" + id + "/" + name`) and a map lookup, even when the emitter has no key at all.

**Disk [not verified, estimate].** An emitter is a few hundred bytes, so 1024 of them are hundreds of KB. The capture writes
only two keys (`enabled`) per continuous emitter. The disk was not the problem; to be measured with a real film.

**How the game makes the event particles [bytecode].** There is no registry of "events with particles". They are in:
`handleStatus(byte)` of 34 entity classes (14 of them give particles: animals' hearts, villager happy / angry / hearts,
dolphin, witch, fox, arrow, egg, snowball, allay, ocelot, tameable, horse, firework, rabbit); `ParticleManager#addEmitter`
called from `ClientPlayNetworkHandler` (the totem, 30 particles); `WorldRenderer#processWorldEvent` (explosion, wax on/off,
dragon breath, egg crack, sculk charge, trial spawner...); `ExplosionS2CPacket` (carries its two particle effects); and
`randomDisplayTick` of 37 blocks (torches, campfire, furnaces, portals, end rod, enchanting table, respawn anchor...). Each
has its values inside its own method, so a list is made **by reading, not by walking a registry**. The clean way to fix the
values is to **measure what the game does** with the capture that already exists.

**How replay mods do it [external].** Flashback (license field "Other", no `LICENSE` file found on `master`) writes every
packet that reaches the client as it is, in chunks of five minutes with a first snapshot, and the game remakes the particles
on playback. It fixes the random seed of each particle on export so the result is the same every time, and the editor can
hide all particles or filter some types without touching the recording. ReplayMod is known to record the packet stream with
time stamps the same way (its `PacketListener`; **its code was not read**). Neither makes particles editable. **This is the
model for heavy effects** (section 5), not a thing to copy.

## 4. Decisions

| # | Decision |
|---|---|
| D-PS1 | **Editable for few sources, recorded for many.** Effects that are a few sources (a looped `/particle`, a trail, a fire) stay editable emitters of a **Particle group**. Heavy effects (tornados, spirals, plugins) go to a **new form of recorded streams** that has no emitters and no tracks. The capture chooses by a threshold (D-PS8). |
| D-PS2 | **The timeline of a Particle group shows only channels with keys,** and the rest of the channels of the emitter picked in the panel. A page selector shows **N emitters at a time** (default 16 [not verified], the same N for every group). The page is a **UI state, not stored data**. |
| D-PS3 | **The playback keeps, for each emitter, the list of its channels that have keys,** made once and made again when keys change, so it stops building a text per value and tick. No change to the stored format. |
| D-PS4 | **Packets that differ only in the position and come at a constant distance of ticks are one continuous emitter** whose `offset_x/y/z` are keyed, one key per packet, positions relative to the first. The path is thinned: keys that lie on the straight line of their neighbours, inside a small tolerance, are not written. Everything else keeps the rule "when in doubt, no merge". |
| D-PS5 | **The cap of 1024 emitters a take is not lowered.** |
| D-PS6 | **A recorded stream stores events, not packets as a whole:** tick, place relative to an anchor, particle (an index into a table of the stream), arguments (the same), count and the offset and speed values only when they are not zero. Compressed. No tracks. The panel shows a summary (events, ticks, types, particles a tick), a filter by type, a range of ticks and a shift in time. The playback uses a **fixed seed** so it is the same every time. |
| D-PS7 | **The bridge from a stream to a Particle group** turns a chosen type or range of ticks of a stream into emitters (using the merge of D-PS4), under the cap of D-PS5, and warns before it when the part chosen is too big. |
| D-PS8 | **The threshold that sends a source to the editable group or to a stream** is not fixed here: it is set while building PS4 from a real recording (number of distinct sources and of keys). If in doubt, **stream**. |
| D-PS9 | **Presets are JSON files, one file for each preset,** with the values of the modifier and **one or more emitters** (a totem has more than one). A base set ships inside the mod; the user's folder adds or replaces by id. There is **no resource reloader at first**. The preset has an id, a category, an optional name key (for the base set, translated) or a plain name (for the user's), and the particle shown as the picture of its entry (the first emitter's). |
| D-PS10 | **The preset menu replaces the three buttons** and is built from the particle picker: picture, name, category, search. Applying a preset is one step of undo and keys the values on a film as any other change does now (`apply` in `UIParticleEffectsModifierPanel`). |
| D-PS11 | **Record event** writes a preset from a modifier or from a Particle group, in two modes: the **values at the playhead** (default), or, with keys selected, **those keys with their ticks relative to the first**. |
| D-PS12 | **Out of scope, decided:** not recording the particles of projectiles (they would duplicate the projectile), no live recording of a preset, no lower cap per take. |
| D-PS13 | **Localisation:** the names and categories of the base set are keys in the 22 languages in the same change. The names of the user's presets are the user's data and are not translated. |

## 5. The recorded stream form (C)

- **Name and id [not verified]:** "Particle stream", `bbs:particle_stream`.
- **Data:** one value, a compact binary block (see below), plus the anchor (made from the replay), the shift in time and the
  filter. It is **not** a list of values, so `FormUtils` and the timeline see no tracks.
- **Format [not verified, estimate]:** places as 16-bit deltas of 1/256 of a block from the anchor; the type and the
  arguments as indexes into a small table; the count as one byte; offset and speed only with a flag. About 8–10 bytes an
  event before compression, against ~45–50 for a whole packet. A tornado of 50 particles a tick for 10 s (10 000 events) is
  ~100 KB before compression. Before the format is fixed, **check how forms are written to disk** (a block in a text format
  is base64 and a third bigger).
- **Playback:** a loop over the events of the tick, no lookups by emitter. The budget of the engine applies and warns.
- **Panel:** summary, filter by type, range of ticks, shift in time, the **Convert to emitters** button of the bridge.
- **Performance test:** a datapack function that draws a helix, run by the author. Without it the threshold is a guess.

## 6. Particle presets (D)

### 6.1 Format

One JSON file for each preset. The fields are the ones of `ParticleEmitterEntry` and of the modifier, with the same names
as the stored values, so the files are written by the same code that writes the form. Several emitters in a preset are a
list. The picture of the entry is the particle of the first emitter.

### 6.2 Loading

Base set: files in the resources of the mod. User set: a folder next to the presets of the general system **[not verified
where]**, so the user can add files by hand. A file that does not parse is skipped with a visible warning, never a crash.
The loader is pure Java (domain) with a thin client adapter for the folders.

### 6.3 The base set

Made by **reading**, and fixed by **measuring** where it can be (the capture of PE5b/PE6c already makes `add`, `addBurst`
and `addEmitter`): hearts of a bred animal, angry and happy villager, totem, explosion, torch and campfire smoke, furnace,
nether portal, end rod, enchanting table, respawn anchor. An approximate value is marked as such in its file.

### 6.4 Record event

From the modifier: the values at the playhead of its keyed fields, or the selected keys. From a Particle group: the picked
emitters (or all of them). Writes a user preset. The file name comes from a name the author types.

## 7. Phases

One phase for each request; mark ✅ here when it lands.

| Phase | Risk | Effort | What | Done when |
|---|---|---|---|---|
| **PS0** ✅ | Low | low | This blueprint. | Signed off. |
| **PS1** ✅ | Medium | medium | **Light groups:** the timeline lists only channels with keys (D-PS2); the page selector; the playback keeps the keyed channels of each emitter (D-PS3). | A group of 1000 emitters opens at once and plays without building a text for each value. |
| **PS2** ✅ | High | high | **Moving source as one emitter** (D-PS4): the merge of packets that differ only in the position, the keyed `offset_x/y/z`, the thinning of the path, the invariant "particles out = particles in" kept. Check script for the pure part. | The minecart trail is one emitter with three keyed tracks. |
| **PS3** ✅ | Medium | medium | **Rail path (section 8):** measure, then fix the capture of the minecart. | The minecart and its particles follow the curves of a rail as the game does. |
| **PS4** ✅ | High | very high | **Particle stream form:** format, capture rule (D-PS8), panel, the performance test. | A looped helix is a stream of a small size and plays the same every time. |
| **PS5** ✅ | Medium | high | **Bridge** from a stream to a group (D-PS7), under the cap, with its warning. | A chosen type of a stream becomes editable emitters. |
| **PS6** ✅ | Medium | medium | **Preset format and loader** (D-PS9): domain classes, the base folder, the user folder, warnings. Check script for the parse. | A JSON file is read to the values of a modifier and of a group. |
| **PS7** ✅ | High | high | **Preset menu** (D-PS10): from the particle picker, replaces the three buttons, strings in the 22 languages. | A preset is picked in a menu with a picture and applied in one step. |
| **PS8** ✅ | Medium | high | **Base set** (6.3): the files and their names in the 22 languages. | Each entry is a real preset of the game's event. |
| **PS9** ✅ | Medium | medium | **Record event** (D-PS11). | A modifier or a group is saved as a preset in both modes. |
| **PS10** ✅ | Low | low | Closure: README row, notes in how-to-modifier, checklist in game. | Checklist walked in game. |

## 8. The minecart and the curves of a rail

**What was seen.** The cart and the particles from the command took a curve more straight than in the game, where the cart
goes a little inside the curve but follows it.

**What is known.**
- The capture writes the position of the entity every tick with `MCEntity.update()` and `recordChanged` **[read]**, with
  no thinning of curves: `simplify()` only removes keys equal to both neighbours **[read]**. So it is **not** the thinning.
- The renderer of the minecart in 1.21.1 calls `AbstractMinecartEntity#snapPositionToRail` and `snapPositionToRailWithOffset`
  on a lerped position **[bytecode]**. The shown position is therefore not the raw position of the entity.
- The command particles are made at the position of the cart on the **server** when the command runs **[not verified]**.

**Hypotheses [not verified].**
1. The game **shows** the cart on the rail (snapped, lerped per frame) while the capture writes the **raw** per-tick position,
   which is another point near a curve.
2. The position of the client entity lags the server one (the cart's own client steps), so the path written is the lagged one.
3. The shape is different between ticks: the game lerps each frame, the replay interpolates the keys of a tick another way.

**Resolved in PS3 (section 13):** the author found that the position is right and that it is the **turn** that lagged; none of the three hypotheses above was the cause. The plan below was not needed.

**Plan (not followed).** First a **measurement** (PS3 step 1): write, only while testing, the raw position, the snapped position of the
renderer and the server position of the command particle for the same ticks, over a curved rail, and compare them. This is
the one step that needs the game, to be run by the author. The fix follows the result: most likely to write the **snapped**
position for rail vehicles and to place the particle by the same path.

## 9. Risks and open points

- **Where the page and the filter live.** The page is UI state; it must survive changing the form and not leak into the film.
- **The timeline remembers folded tracks.** A page change has to respect that (`IDynamicTrackContainer`) **[not verified]**.
- **The keyed position may not interpolate like the capture wrote it** (PS2): check that the engine interpolates `offset_*`
  with the same rule before trusting the thinning.
- **The threshold of D-PS8** is a guess until a real heavy effect is recorded.
- **The format on disk of a stream** depends on how forms are saved (base64 or not).
- **Presets of events made by hand are approximations.** Mark them; improve them with measures.
- **Three particle packets can mean different things** (a command and a plugin look the same): the capture cannot tell; the
  filters of type and area are the only tools, as before.
- **The licence of the replay mods** was not settled; nothing was copied and nothing is to be.

## 10. Verification checklist (to walk in game at PS10)

1. A minecart trail from a looped command is one emitter, with three keyed tracks, and the timeline opens fast.
2. A group with hundreds of emitters pages in the timeline and plays smoothly.
3. A looped helix becomes a stream; its size on disk is small; it plays the same twice.
4. The bridge turns one type of the stream into emitters and refuses what is over the cap.
5. A preset of the base set appears in the menu with its picture, applies in one step and undoes in one.
6. A user preset made by hand is loaded; a broken file shows a warning and nothing else breaks.
7. Record event, in both modes, gives a preset that applies back to the same values.
8. The cart and its particles follow the curves of a rail as the game does.

## 11. PS1 implementation notes ✅ (compiled and checked, not run in game)

**What landed.**

| Piece | Where | Role |
|---|---|---|
| `ParticleEmitterTrackView` | `main`, `forms/forms/particlegroup` | The page (`PAGE_SIZE` = 16) and the picked emitter, with `shows(id, index, count, keyed)`: all the tracks of the picked emitter, and the keyed ones of the emitters on the page that is on. Pure; a state of the interface, **not stored** (`ValueParticleEmitters#view()`). |
| `IDynamicTrackContainer#getTrackPaths(Predicate)` | `main`, `forms/forms/utils` | A default method that is the whole list; `ValueParticleEmitters` overrides it to list only what the view shows. `ValueMaterials` is unchanged. |
| `FormUtils#collectPropertyPaths(Form, Predicate)` | `main` | The same walk, giving the container a test by full path. The old signatures are unchanged. |
| `ReplayChannelSheetBuilder` | `client`, `ui/film/replays` | Asks for the paths with a test "the replay has keys on this track", so an emitter with no keys makes no sheet and no empty channel. |
| `ParticleGroupPlayback#keyedChannels` | `client`, `film` | The channels with keys of each emitter are found once for each replay and again after a change of the replay; an emitter with none resolves its values with no lookup. The stored format is the same. |
| Page selector | `UIParticleGroupFormPanel` | Two arrows and "Timeline page n / m", shown from more than 16 emitters. Picking, adding, copying or removing an emitter sets the picked one, moves to its page and lists the tracks of the film again (`UIFilmPanel#replayEditor`) when the film is open. |
| Strings | `particle_group.page`, `particle_group.page_tip` | In the 22 languages. |

**Decisions made while building it.**
- The unkeyed tracks of an emitter that is **not** picked are not listed, also in a small group: to key a value of an emitter, pick it in the panel. This is D-PS2 as signed off.
- The keyed tracks of an emitter on another page are not listed but **still play**: the playback reads the replay, not the list.
- Nothing is stored for the page: it starts again at the page of the first emitter when the form is opened.

**Limits and open points.**
- The cache of the playback depends on the replay telling when it changes (its post callback, which the playback already used to make the particles again). **[not verified]** that every way of adding a key reaches it.
- `computeIfAbsent` with a text for the set of each emitter still runs for every emitter on every frame in `render`; only the lookups of the values were removed. To measure with a big group before spending more on it.
- The timeline folding state across a page change **[not verified]**.
- Verification in game pending: open a group with more than 16 emitters (a looped command on a moving entity gives them), page through the tracks, key a value of the picked emitter, play, and check the particles are the same as before.

## 12. PS2 implementation notes ✅ (compiled and checked, not run in game)

**What landed.**

| Piece | Where | Role |
|---|---|---|
| `PacketEmitterMerger` | `main`, `film/capture` | A packet that did not repeat exactly goes on from the emitter of **the same packet with its place left out** when it is the only one of its kind in the tick, comes at the distance of ticks of the run, and moved at most `min(16, 4 × ticks)` blocks from the last place. The emitter keeps the place of each occurrence (`Emitter#path`, `null` when it never moved). Exact repeats are tried first, so still loops behave as before. |
| `PacketPathThinner` | `main`, `film/capture` | Ramer-Douglas-Peucker over the time: the fewest keys that put every place back within `TOLERANCE` (0.03 blocks) when the engine goes straight between keys. First and last kept. |
| `PacketEmitterWriter` | `main`, `film/capture` | `Written#path`: the thinned keys relative to the anchor (empty for a still emitter). The entry itself holds the first place. |
| `PacketParticleCapture` | `client`, `film/capture` | Writes the keys on `emitters/<id>/offset_x|y|z` at the tick of each packet. |
| `check_particle_emission.py` | `tools` | Extended: a line is one emitter with two keys; a curve keeps its keys and every place is back within the tolerance; two sources of a kind in a tick are not a path; a jump starts another emitter and no particle is lost; a still emitter has no path. |

**Result.** A looped `particle` command on a moving minecart is **one emitter** with three keyed tracks (`offset_x/y/z`) and the `enabled` pair, and not one emitter for each tick. The 1024-emitter take limit is unchanged (D-PS5). The invariant "particles out = particles in" is kept: a path changes where the particles are made, not how many.

**Decisions made while building it.**
- The tolerance is 0.03 blocks and the step limit 4 blocks a tick, both constants of the pure classes; to tune from a real recording.
- A tick with **two or more packets of one kind at different places** (two sources, or a plugin that draws many points) never makes a path: they stay exact, as before.

**Limits and open points.**
- Two still loops of the same packet close to each other, with their packets in different ticks, can be read as one path that jumps between them, and then fragment into pairs. Rare; it keeps every particle. The fix would be to ask for a third place before calling it a path.
- A source that circles fast (a plugin spiral from one packet a tick) keeps almost a key for each tick: it is still one emitter but with many keys. That is the case of the stream form (PS4).
- **[not verified]** that the keys are inserted with linear interpolation by `ReplayPropertyWriter#insert` and that the playback reads `offset_*` by the same rule at the tick of each emission; the check covers only the pure part. Verification in game: the minecart trail from the first test should be one emitter, follow the cart, and match the old take.
- The curves of the rail (PS3) are not touched here.

## 13. PS3 implementation notes ✅ (compiled and checked, not run in game)

**The cause (found by the author in game, confirmed in the bytecode).** The position of the cart was captured right. What lagged was its **rotation**: in the film the cart turned later and slower than in the game on a curve. The renderer of the game does not draw a cart with the yaw of its entity: when the cart is on a rail it works the yaw and the pitch out each frame from two points of the rail a little way ahead and behind it **[bytecode: `MinecartEntityRenderer#render` calls `snapPositionToRailWithOffset` with ±0.3, normalises the difference, yaw = `atan2(z, x)` in degrees, pitch = `atan(y)` × 73]**. The entity holds the angle the server sent, reached through the interpolation steps of the client, which is a few ticks behind on a curve. The capture wrote `entity.getYaw()`, so the film played the lagged angle.

| Piece | Where | Role |
|---|---|---|
| `RailAngles` | `main`, `film/capture` | The yaw and pitch of the renderer from the three points (the cart on the rail, ahead, behind), and `unwrap`, which brings an angle next to a reference so a turn never goes the long way round. Pure. |
| `RailVehicleCapture` | `client`, `film/capture` | Reads an entity for the capture: a cart that is on a rail gets the angles of the renderer (unwrapped against the last yaw written for it); anything else, or a cart off its rail, is read as before. |
| `RailVehicleEntity` | `client`, `film/capture` | An `MCEntity` whose yaw, head yaw, body yaw and pitch are those angles, so every rotation channel of the replay gets them. |
| `MobCaptureRecorder#record` | `client` | Reads the entity through `RailVehicleCapture`; `clear()` forgets the last yaws. |
| `check_capture_domain.py` | `tools` | Extended: a rail along x or z, a slope, a diagonal, a missing end, no rail, no direction, the short way round. |

**Decisions made while building it.**
- The change is in the **capture**, not in the playback: the replayed form is turned by the keys of the replay, so recording what is drawn is what the film plays. Films already recorded keep the old angles.
- The position written is the one of the entity, as it was: the author saw it was right, and the particles of a command follow that position.
- The angles are read at the end of the tick (the place of the entity), where the renderer interpolates inside a tick; the keys are a tick apart.

**Limits and open points.**
- **[not verified]** in game: a cart on a curve should turn in the film as fast as in the game, and the particles of the command should follow the cart as before. The angle of a cart that goes backwards is the same along the rail (the cart is the same both ways), so a reversal does not flip it.
- Other rail vehicles are all `AbstractMinecartEntity`; the boats and the other vehicles are untouched.
- If a cart is read while its chunk has no rail loaded, it falls back to the angle of the entity.

## 14. PS4 implementation notes ✅ (compiled and checked, not run in game)

**What landed.**

| Piece | Where | Role |
|---|---|---|
| `ParticleStream` | `main`, `film/capture` | The compact list of events (D-PS6): ticks as deltas, places in 1/1024 of a block relative to the anchor, the kind of particle as an index into a table, the push (offsets and speed) only when it has one; deflated and in base64 so it is **one text**. `parse` of a bad text gives an empty stream. Pure. |
| `PacketParticleSorter` | `main`, `film/capture` | Sits in front of the merger. Remembers every kept packet; a particle (with its arguments) that has made **more than 64 emitters** (`HEAVY_EMITTERS`) is a heavy effect: its emitters are dropped from the merger (`PacketEmitterMerger#drop`) and all its packets, also the earlier ones, go to the stream. Up to 400 000 packets are remembered (`MAX_EVENTS`); past it a packet is refused and counted. Pure. |
| `ParticleStreamForm` | `main`, `forms/forms` (`bbs:particle_stream`) | `events` (the text), `types`, `shift`, `from`, `to`. None is a track (`invisible()`): a stream has no tracks. |
| `PacketParticleCapture#finish` | `client`, `film/capture` | Now makes **two replays at most**: the Particle group of the editable emitters, and one with a Particle stream (labelled "Particle events (stream)"). `MobCaptureRecorder` adds both. |
| `ParticleStreamPlayback` | `client`, `film` | Played by `ParticleGroupPlayback` (same particles, same ticks made again behind a jump, same budget): at each tick the events of that tick, after the shift, the range and the type filter, each as the burst the game would have made. It reuses `PacketEmitterWriter#describeBurst` through one scratch entry, so no object is made for each event. |
| `ParticleStreamFormRenderer`, `UIParticleStreamForm`, `UIParticleStreamFormPanel` | `client` | Symbol in the lists; panel with the summary (events, ticks), a line for each kind, the types, the shift and the range of ticks. Registered in `BBSMod`, `FormUtilsClient`, `ExtraFormSection`, `UIFormEditor`. |
| Strings | 22 languages | 9 keys (`particle_stream.*` and `world_particles_stream_label`). The least verified are ar, fa, he, th and ur. |
| `check_particle_emission.py` | `tools` | Extended: the round trip of a stream, a tornado of 200 ticks × 50 points is a stream with every packet while the cart trail stays one emitter and no particle is lost, ten sources are not a stream. |

**Measured (the pure check).** A stream of 10 000 events (a tornado of 50 points for 200 ticks) is a text of ~86 000 characters, well below the 1 MB of the aim and below the estimate of section 5 (~100 KB before compression).

**Decisions made while building it.**
- The threshold of D-PS8 is **by emitters of one particle**, not by keys: 64. It is the one that decides at the time of the take, packet by packet, before the 1024 emitters of a take are used up by a tornado (which would have refused the rest of it). To tune from a real recording.
- A packet of a particle that turns heavy **moves with all its past** to the stream: nothing stays half in each.
- There is **no preview of a stream in the form editor**: it plays in the film (symbol only in the editor). It would need its own preview clock.
- A stream is moved as a whole by its replay; the shift, the range and the types are values of the form that are not animated.

**Limits and open points.**
- A heavy particle that is also close to a still, editable source of the same kind (the same particle with the same arguments) goes entirely to the stream. The bridge to emitters is PS5.
- The jump history of the playback is 100 ticks, as for the groups: a particle that lives longer is not made again after a jump.
- **[not verified]** in game: the timing cost of a big stream (the 100-tick history of a jump makes the events of 100 ticks again), and the look of the burst of a packet with a count against the game's own gaussian (the limit of PE8 is the same).
- The message of a full take still says "emitters"; a stream that is full says it too.
- Films recorded before this keep the merged emitters they have.

## 15. The rolling sound of the minecarts ✅ (compiled and checked, not run in game; asked with PS4)

**The cause.** The sound a cart makes on a rail is the loop of `MovingMinecartSoundInstance` (`entity.minecart.riding`, category NEUTRAL, repeating), which the game makes when the cart is made. The detector of sounds of the take drops anything that repeats, and a take that starts after the cart was made never hears it start.

**What was done.** It is not heard: it is **made again from the speed of the cart**, with the volume the game gives it **[bytecode: `tick()` of `MovingMinecartSoundInstance`: silent under 0.01 blocks a tick, otherwise the horizontal speed held to 0.5 times 0.7]**.

| Piece | Where | Role |
|---|---|---|
| `RollingSoundPlan` | `main`, `film/capture` | The volume of the game at a speed, and when the sound is to start again: at once when the cart rolls, and again each time the sound has ended while it still rolls. Pure. |
| `RollingSoundCapture` | `client`, `film/capture` | For each captured minecart, each tick, a `SoundActionClip` of `entity.minecart.riding` with the volume of that tick, at the place of the cart. The length of the sound is read from its file once (`OggAudioStream`), 80 ticks when it cannot be. |
| `MobCaptureRecorder#collectSounds` | `client` | Feeds the carts to it when sounds are recorded. |
| `check_capture_domain.py` | `tools` | Extended with the plan. |

**Limits.** A clip plays once at a fixed volume, so the volume does not follow the speed inside one repeat; the place of the clip is where the cart was when it started, so a long repeat does not follow it; **[not verified]** that the length read from the file is the one of the loop and that the clips join without a gap or an overlap you can hear.

## 16. PS5 implementation notes ✅ (compiled and checked, not run in game)

**What landed.**

| Piece | Where | Role |
|---|---|---|
| `ParticleStreamBridge` | `main`, `film/capture` | `plan(stream, accepts, shift, from, to, limit)`: the packets that play (the same selection as the playback: types, range of the ticks of the stream, shift; a tick that the shift puts before 0 is left out) go through `PacketEmitterMerger`, so a moving source becomes one emitter with a keyed path as in PS2. The plan says the emitters, how many packets were selected and how many did not fit the limit of 1024. `big()` from 256 emitters (`SOFT_LIMIT`). Pure. |
| `PacketGroupReplay` | `client`, `film/capture` | The replay with a Particle group of some emitters (the keys of `enabled` and of the path included), taken out of `PacketParticleCapture`, which now uses it too. |
| `ParticleStreamConversion` | `client`, `film/capture` | `preview` (no change), `filmOf` (the open film that holds the form) and `convert`: a **new replay** at the place of the stream, moved to the first place of the emitters; the stream is left as it is. |
| `UIParticleStreamFormPanel` | `client` | Button **Convert to emitters**. No open film that holds the stream, or nothing that plays: an error. From 256 emitters a confirmation first. After it, a notice with the emitters made, and a second one when packets were left out. |
| Strings | 22 languages | 7 keys (`particle_stream.convert*`). The least verified are ar, fa, he, th and ur. |
| `check_particle_emission.py` | `tools` | Extended: a trail is one moving emitter; a range and a shift keep the ticks it plays at; what does not fit is counted; a shift before the start leaves packets out. |

**Decisions made while building it.**
- It converts **what plays now** (the types, the range and the shift set in the panel), so the author picks the part with the controls the stream already has. There is no list of kinds to pick from.
- The limit of the group is the 1024 emitters of a take, not lowered (D-PS5); the soft limit of 256 only asks.
- The conversion is a plain action, not an undo step of the form: it adds a replay, which the film's own undo handles.

**Limits and open points.**
- A packet with more than 512 particles is split in several entries as in the capture, which counts as one emitter of the plan.
- **[not verified]** in game: the confirmation overlay and the notices, and the new replay appearing in the list (it uses the refresh of the capture, `showRecordedReplays`).
- A stream inside a body part of a replay is found, but the group is a new replay at the stream's replay position, not a part of the same form.

**UX pass over the panel of the stream (asked after PS5, compiled, not run in game).**

| Change | How |
|---|---|
| What the button would make is shown under it | `preview` reads the plan from the stream the panel already holds (`ParticleStreamConversion#preview(stream, form)`), at most every 200 ms, so a drag of a field does not read the stream each frame: "Makes N emitters from M packets", orange from 256 emitters, red with the packets that do not fit, grey when nothing plays. |
| The button is off when it cannot work | No open film that holds the stream, or nothing that plays: it is disabled and its tooltip says why. The notices on click stay as a fallback. |
| Types as switches | One switch for each kind of particle (up to 12) with its number of packets; they write the text of the types (empty when all are on) and follow it when it is typed. A kind past the 12 keeps its state. |
| "... and N more kinds" | Said when the stream has more than the 12 switches. |
| The range says what the stream spans | The tooltip of the first and last tick says "The stream goes from tick A to tick B". |
| The confirmation says the timeline pages | It now says how many emitters are listed at a time (`ParticleEmitterTrackView.PAGE_SIZE`). |

Strings: 4 new keys and `convert_big` changed (two values now), in the 22 languages. **Not done:** a shortcut to the new replay after converting (it depends on what the notices allow); and the range as one field, left until the panel is seen in game.

## 17. PS6 implementation notes ✅ (compiled and checked, not run in game)

**Approach.** The way the game reads and writes its own data: **codecs** (`com.mojang.serialization`, `RecordCodecBuilder`, `DataResult` with a message for what is wrong) over **Gson** (`JsonOps`), which reach any `DynamicOps`; plain records as the model. The codec library is not the game (`net.minecraft.*`), so the domain stays pure and the check runs without the game.

| Piece | Where | Role |
|---|---|---|
| `ParticlePreset` | `main`, `particles/preset` | The model: `category`, `name`, `translation`, and 1 to 64 `Emitter`s with the values of an emitter of a Particle group, a `Shape` (point, box, sphere, ring, cone), `Vec` and the `tracks` (keys of the values that change in time, ticks from the start of the preset). |
| `ParticlePresetCodecs` | `main` | The codecs. Fields that can be left out take the values of a **new emitter** (the same as `ParticleEmitterEntry`: count 5, frequency 4, box, radius 0.5, area 0.5); limits as the ones of the entry (count 0-512, frequency 1-200, chance 0-1, size 0-64, scatter 0-4); the id of a particle is checked; a track must be a value that can change (`TRACKS`, the numbers and switches) and its keys must be in the order of their ticks; a `format` that is missing or later than 1 is refused. |
| `ParticlePresetFiles` | `main` | `parse`, `read` (whole or not at all), `write` (pretty, in the order of the fields), `readFolder` (every `.json` under a folder, id = its path without the extension in lower case with `/`; a file that is wrong is reported and does not stop the others) and `save` (an id cannot leave the folder). |
| `ParticlePresetEntries` | `main` | The values between an emitter of a preset and an entry of a group, and `addTo` a group. The keys of the tracks are not written here: they belong to the replay (PS7). |
| `ParticlePresetCatalog` | `client`, `forms/particles` | The catalog: the files of the resources `assets/<namespace>/particle_presets/**.json` (the mod's and any resource pack's, read through the resource manager) and the ones of the user in `presets/particles` of the settings, which add and replace by id. Read each time it is asked for; **no reloader**, as decided. |
| `check_particle_emission.py` | `tools` | Extended: a full file, defaults, 10 kinds of wrong file, the round trip, the entries both ways, a folder with a file that is wrong, and an id that leaves the folder. |

**An example of a file.**
```json
{
  "format": 1,
  "category": "animals",
  "name": "Love hearts",
  "translation": "bbs.particle_presets.love_hearts",
  "emitters": [
    { "particle": "minecraft:heart", "burst": true, "count": 7, "shape": "sphere", "radius": 0.6, "offset": [0, 0.5, 0],
      "velocity": [0, 0.05, 0], "scatter": 0.1,
      "tracks": { "offset_y": [ { "tick": 0, "value": 0.5 }, { "tick": 10, "value": 1.5 } ] } }
  ]
}
```

**Decisions made while building it.**
- **An invalid value is not a missing one.** The codec of an optional field gives back the default with an error next to it; `read` refuses the preset in that case, so a file with `"count": -1` is reported and not loaded as if it had no count.
- The tracks hold **numbers** (a switch is 0 or 1); the particle and its arguments are not tracks.
- The ids of a preset are the same on Windows and elsewhere (lower case, `/`).
- No base presets ship yet (PS8): the catalog finds none until then, and the folder of the user is the way to try it.

**For PS7 (asked by the author).** The menu is to **reuse the menu that the Particle effects modifier shows when a particle is picked** (`UIParticleSettings` and its list with the picture of each particle), so the presets are a list of the same kind, with the picture of the first emitter, the name, the category and a search; and not a menu from scratch.

**Limits and open points.**
- The resource files are read through the resource manager, so a resource pack can add or replace presets; the id of a file of another namespace starts with it.
- **[not verified]** in game: that `findResources` gives the files of the mod (there are none yet) and the folder of the user is read from where the settings are.

## 18. PS7 implementation notes ✅ (compiled and checked, not run in game)

**What landed.**

| Piece | Where | Role |
|---|---|---|
| `UIParticlePresetOverlay` | `client`, `ui/forms/editors/utils` | The menu, built like the one that picks a particle (`UIParticleListOverlay`): a search list with the picture of the particle of each preset (`VanillaParticleIcon`, the one of its first emitter), a category button, and on the right a card with the name and id, the animated preview (`UIVanillaParticlePreview`) and the emitters it has. A row shows the preset; the button applies it, so a click never changes values by mistake. The search looks at the name, the id and the category. |
| Particle effects modifier | `UIParticleEffectsModifierPanel` | The three buttons are one **Presets** button. A modifier is one emitter, so it takes the **first** emitter of the preset (one step of undo, keyed on a film as any change) and says how many were left out. `ParticleEffectsPresets` is gone. |
| Particle group | `UIParticleGroupFormPanel` | A **Presets** button that adds **all** the emitters of a preset, and picks the first. |
| `hitbox` | `ParticlePreset.Emitter`, codec | A field added to the format (nothing was published yet, so it stays format 1): the emitter gives particles off around the hitbox of what it is on, as the modifier does in its own mode; a group ignores it, a modifier then leaves its shape and area alone. |
| Presets that ship | `src/main/resources/assets/bbs/particle_presets` | `potion`, `smoke`, `hearts`: **the three of the old buttons as files**, with the names the modifier already had in the 22 languages (the `translation` of each file is the existing key). PS8 adds the rest. |
| Strings | 22 languages | 9 new keys (`particle_presets.*`). The least verified are ar, fa, he, th and ur. |
| `check_particle_emission.py` | `tools` | The three old checks of the built-in presets are now a check that the shipped files are all read, give particles, are from the hitbox and have a translated name. |

**Decisions made while building it.**
- The menu is **not** the picker of particles itself: that one lists the ids of the registry of the game with their arguments; this one lists presets. It shares what is worth sharing (the icon, the preview, the structure and the look).
- The **tracks** of a preset are not applied by the menu: they are keyed at ticks of the replay, which the panels do not hold. They are written and applied with Record event (PS9).
- **The name** of a preset is the one it says, else the translation it names, else the end of its id.
- A file that is wrong is counted at the bottom of the list, with the first reasons as its tooltip.

**Limits and open points.**
- **[not verified]** in game: the look of the menu, the filter, and the preview of an `entity_effect` with arguments.
- A preset with several emitters cannot be put in a modifier whole; the notice says so and points to the group.
- Favourites and tabs as in the particle picker are not in the menu.

## 19. PS8 implementation notes ✅ (compiled and checked, not run in game)

**What landed.** 19 presets as files in `src/main/resources/assets/bbs/particle_presets`, next to the 3 of PS7 (22 in all), each with its name and its category in the 22 languages (`bbs.ui.particle_presets.names.<id>` and `...categories.<id>`). The menu translates the categories of these (a category of a file of the user is shown as it is written). The values were **read from the Yarn 1.21.1 jar with `javap`** (every one is marked [bytecode] below), and the ones that the game does not make from a fixed number are marked approximate.

| Preset | Category | What the game does [bytecode] | In the file |
|---|---|---|---|
| `love_hearts` | animals | `AnimalEntity#handleStatus(18)`: 7 `heart`, a gaussian of 0.02 for each speed, at `getParticleX(1.0)`, `getRandomBodyY() + 0.5`, `getParticleZ(1.0)` | burst of 7, from the hitbox, up 0.5, scatter 0.035 (an even spread of the variance of 0.02) |
| `tame_failed` | animals | `TameableEntity#showEmoteParticle` and `AbstractHorseEntity#spawnPlayerReactionParticles`: the same with `smoke` | the same with `smoke` |
| `villager_happy`, `villager_angry`, `villager_hearts` | villagers | `MerchantEntity#produceParticles`: 5 of them, the same gaussian, up **1.0** | burst of 5, from the hitbox, up 1.0 |
| `death_poof` | combat | `LivingEntity#addDeathParticles`: 20 `poof`, the same gaussian, with no rise | burst of 20, from the hitbox |
| `witch_magic` | effects | `WitchEntity#handleStatus(15)`: `nextInt(35) + 10` `witch` particles at ±0.13 of the head, 0.5 over the box, with no speed | burst of 27 (the middle of 10 to 44), box of 0.13, up 2.45 |
| `totem` | effects | `ParticleManager#addEmitter(entity, TOTEM_OF_UNDYING, 30)` (section 18 of the PE blueprint) | the emitter of PE6c: 8 a tick in a sphere, a track that switches it off at tick 30 |
| `explosion_big`, `explosion_small` | world | `ExplosionS2CPacket` carries `explosion_emitter` or `explosion`; the client adds it with the speed `(1, 0, 0)`, which the particle reads as its size | one particle with velocity `[1, 0, 0]` |
| `torch`, `soul_torch` | blocks | `TorchBlock#randomDisplayTick`: a `smoke` and the flame of the block, at (0.5, 0.7, 0.5), speed 0 | two emitters, chance 0.02 |
| `redstone_torch` | blocks | `RedstoneTorchBlock#randomDisplayTick`: a red `dust`, ±0.1 of (0.5, 0.7, 0.5) | the same, with the default dust argument |
| `campfire_smoke`, `signal_fire_smoke` | blocks | `CampfireBlockEntity#clientTick`: with the chance of 0.11 a tick, 2 to 3 `campfire_cosy_smoke` (or `signal`), over 0 to 2 blocks and ±1/3 of the block, speed (0, 0.07, 0) | 2, chance 0.11, a box of 0.33 / 1 / 0.33 up 1, velocity 0.07 up |
| `furnace` | blocks | `FurnaceBlock#randomDisplayTick`: a `smoke` and a `flame` in front, 0.52 out, ±0.3 along the face, up to 6/16 high | two emitters, in front of its south face |
| `fire_smoke` | blocks | `AbstractFireBlock#randomDisplayTick`: up to 3 `large_smoke` a call, from 0.5 to 1 above the floor | 3, a box |
| `nether_portal` | blocks | `NetherPortalBlock#randomDisplayTick`: 4 `portal` a call, a speed of ±0.25 for each axis | 4, scatter 0.25 |
| `end_rod` | blocks | `EndRodBlock#randomDisplayTick`: one `end_rod` in five calls, at ±0.05 of its tip, a speed of 0.005 along it | one, chance 0.004 |

**The rate of the blocks is approximate.** The game picks the blocks of its `randomDisplayTick` at random: about 667 positions a tick among the ~36 000 within 16 blocks of the player **[not verified: from the count of the world's display ticks, not read in this phase]**, so a block is called about once in 54 ticks. The files take **0.02 a tick** as the chance of a call, and multiply it by what the game does in each call. A source that is always on (the campfire, whose smoke is made by the block entity each tick) is the exception, and keeps its real chance.

**Limits.**
- **From the hitbox** (animals, villagers, death) the area of the game is 2 widths (`getParticleX(1.0)` goes ±width), and the mode of the modifier is the hitbox: it is a little narrower.
- **The totem** and any preset with `tracks` are written whole but the menu does not apply the tracks until PS9, so the totem runs on until it is switched off by hand.
- The soul-fire torch and the redstone dust were not looked at in game.
- A preset of several emitters (the torches, the furnace) goes whole into a Particle group; a modifier takes the first.
- Not in the set, on purpose: the enchanting table (its particles fly to the table from the bookshelves: they need a target), the items and blocks that break (they need an item or a block), the sweep of a sword, the rain.

## 20. PS9 implementation notes ✅ (compiled and checked, not run in game)

**What landed.**

| Piece | Where | Role |
|---|---|---|
| `ParticlePresetRecorder` | `main`, `particles/preset` | Pure: `relative` / `relativeAll` put the keys at ticks counted from the **first key of all the tracks** (a group's emitters keep their distance in time), `idOf` turns a name into a file id (lower case, underscores), `freeId` adds `_2`, `_3`... when taken, `build` makes the preset (name as typed, no translation, at most 64 emitters). |
| `ParticlePresetRecording` | `client`, `forms/particles` | Asks for a name (the prompt overlay) and saves the emitters in the user folder (`presets/particles`) with `ParticlePresetFiles.save`; says it was saved or why not. The menu lists it from then on as "Tuyo". |
| `ParticleGroupReplayTracks` | `client`, `forms/particles` | Reads the **selected keys** of the open film for each value of an emitter (`<form path>/emitters/<id>/<value>`), and **keys the tracks of a preset** in the replay from the cursor, as the kind of value the channel holds (whole, switch or decimal). Nothing happens with no film open. |
| Sink | `ModifierAnimatableSink` | Two default methods: `writeFloatAt` (a key at a tick that is not the playhead) and `selectedFloatKeys` (the keys selected in the track of a value). The timeline sink implements them. |
| Modifier panel | `UIParticleEffectsModifierPanel` | A **Record event** button next to Presets. Keys selected in the timeline become tracks; none selected, the values at the playhead. Applying a preset now also **keys its tracks** from the playhead, in the same step of undo. |
| Group panel | `UIParticleGroupFormPanel` | **Record event** records all the emitters (selected keys as tracks); adding a preset keys its tracks in the open film. |
| Strings | 22 languages | 6 keys (`particle_presets.record*`). The least verified are ar, fa, he, th and ur. |
| `check_particle_emission.py` | `tools` | The keys relative to the first, the shared first key, ids from names, free ids, and a recorded preset read back with its tracks. |

**Decisions made while building it.**
- **Two modes** as D-PS11: with keys selected the preset holds the tracks; otherwise the values at the playhead. The base values are always the ones at the playhead; a track overrides its value from tick 0.
- The tracks that a modifier does not have (`enabled`, the switch that turns an emitter off, as the totem has) are **left out** when a preset is applied to a modifier; a group takes all of them.
- A recorded preset has **no category** (the menu shows it under "Yours") and no translation: the name is what was typed.
- Same name twice never overwrites: the second file is `<id>_2`.

**Limits and open points.**
- **[not verified]** in game: that the keys written by applying a preset are one step of undo in the film (the modifier uses its sink; the group writes with `BaseValue.edit` as the capture does), and that the selected keys of a group are found by the path of the sheet.
- A modifier records **one emitter**; a recorded preset from a group that has more than 64 emitters keeps the first 64.
- The recorded preset has no category and no way to pick which emitters of a group are recorded (all of them).
- Outside the film (the form editor) there are no keys: Record event saves values only and applying a preset leaves the tracks out.

## 21. PS10 closure ✅ (documents only)

- The README row of the architecture folder says the series is done in code and docs.
- `how-to-modifier.md` has a short note: a preset of particles is data (JSON with tracks), where the base set and the user's folder are, and that Record event writes one back; plus a changelog row.
- **Left for the author:** walk the checklist of section 10 in game. Items 5 to 7 are the presets, the user folder and Record event; the open unverified points are in sections 17 to 20 (look of the menu, `entity_effect` preview, undo of the tracks a preset keys in a group, the selected keys of a group, the 0.02 chance of the blocks, and the strings of ar, fa, he, th and ur).

## 22. Fix: packets a tick off the rhythm are the same emitter ✅ (compiled and checked, not run in game)

**Found in game.** A command block looping `/execute at @e[type=minecraft:minecart] run particle campfire_cosy_smoke ~ ~1 ~ 0 0 0 1 0 normal` on **one still cart** made one emitter after another until the particle was taken for a heavy effect and went to a stream. Cause: a packet is stamped with the tick the client was at when it **arrived**, which does not line up with the server's, so now and then one comes a tick late and the next comes with it. The merger asked for the exact rhythm and the same copies in each tick, so each such tick closed the emitter and opened another. Reproduced with the real merger: 1 emitter at a perfect rhythm, 11 with 2 % of the packets a tick late, 49 with 5 %, a stream from 10 %.

**What changed** (`PacketEmitterMerger`, pure):
- The gap from the last packet may be the interval **give or take 2 ticks** (each of the two packets may be a tick off); while the interval is known from one gap only, up to 4.
- Where two packets can share a tick (an emitter that goes off every tick or every second one), a tick with **a whole number of times** the copies of the emitter is that many occurrences: the late packet came with the next.
- The interval is the one of the whole run (`(tick - start) / (occurrences - 1)`), so the first gap being a tick off is put right by the next packets, and the emitter goes off at even ticks.
- A **moving** source with several of its packets in one tick (the same bunching) follows the path in the order of the nearest place, each at most one step from the one before (`chain`).
- No particle is lost or made up: `copies × occurrences` is the number of packets.

**Decisions and limits.**
- What is **not** merged: another colour or delta, a gap that is not the interval give or take 2 (the check that said 17 after 0, 5, 10 was a break now uses 18: a gap of 7 for an interval of 5 is a tick off in each packet), and several sources of a kind at once without bunching.
- A pause of 1 or 2 ticks in an emitter that goes off every tick is **bridged** and the ticks after it come a little earlier or later (at most 2 ticks); the particles are the same.
- Still open: **several sources** (several carts) in the same tick at once, not as bunching, are not followed as paths.
- **[not verified]** in game: the take of the still cart and of a moving cart. The check covers rhythms of 1, 2 and 5 ticks with 5 % and 20 % of the packets a tick off, the particles conserved, a break, another delta and a moving source with jitter.

## 23. Follow-up series: one visible emitter, multi-source tracking (PLANNED, nothing implemented)

**Why.** A group of many emitters shows no tracks in the film (D-PS2 shows only keyed channels, plus all channels of the one "picked" emitter, and only the form editor panel sets `picked`). That decision was badly posed for the film. Also, heavy effects (tornado, spiral) go to a stream as hundreds of events although they are really a few sources moving.

### 23.1 Decisions

| # | Decision |
|---|---|
| D-PS14 | **One emitter visible at a time, with all its tracks,** in the film and in the form editor (8 at a time and then 4 were discarded). The shared state lives in `ParticleEmitterTrackView` (`form.emitters.view()`): previous, next, go to number. The default is the first emitter, so the film is never empty. The other emitters keep playing with their keys. Track titles name the emitter ("Emitter 3 · count"). **[to check before PS11]** that the film and the form editor share the same form instance, and how the tracks are titled today. |
| D-PS15 | **Film:** a new widget `◀ 3 / 57 ▶` plus a numeric field, drawn in the row of a new collapsible group of emitters and their options. It needs a new kind of element in the keyframe sheet (drawing and clicks). Precedents: `UIKeyframeGroup`, `NbtTrackRow`, `UIKeyframeTrackLayout` (`ui/film/replays`, `ui/framework/elements/input/keyframes`). |
| D-PS16 | **Form editor (`UIParticleGroupFormPanel`):** a row `◀ Emitter n / N ▶` with a numeric field instead of the column of buttons. With few emitters (about 6) the current buttons stay. With more, the row can have a **sliding strip of up to 6 numbered buttons around the current emitter** (so there is no page flipping to reach a neighbour), next to the arrows and the numeric field for far jumps; decided while building PS11. Add, duplicate and remove stay as they are. |
| D-PS17 | **Streams are not edited.** They stay as captured, unless they get smaller or better grouped by the tracking of D-PS18 (see 23.3). |
| D-PS18 | **Multi-source tracking at capture:** each packet of a tick is assigned to the nearest **open path**; if the assignment is ambiguous (two candidates at similar distance, or one candidate wanted by two packets) **nothing is merged**. A tornado of k points becomes k emitters with long paths. Curves (more keys with a tuned tolerance, or a fitted circle / helix / line) come only if this is not enough, and only with a check that the result looks like the recording. |
| D-PS19 | **Measure on a real capture before fixing the tolerances.** Needs from the author: which plugin or command makes the tornado. |
| D-PS20 | **Slots and a pool, in one pass.** Each event (packet at capture, event of a stored stream) goes to a **slot**: first the open path of the same signature (particle, args, delta, speed) that is nearest and within a maximum step; if none, a **free slot of the same signature** (an emitter whose burst has ended) which is reused by **jumping** its `offset_x/y/z` with step (constant) keys; if none is free, a new slot. The number of emitters of a kind is the **maximum simultaneity in one tick**, not the number of events. The threshold of D-PS8 counts emitters **after** the pool. The maximum step keeps a random point from being glued to a path. The function is pure over events and is used at capture and by the "Reduce" action of a stream. **[to check first]** that the offset tracks allow easing per key (smooth on a path, step on a jump); if not, a jump needs a key pair a tick apart. Never replace a stored stream by a result that is bigger, unless the user asks to edit it. Maximum step, tolerance and cap of open paths are fixed on a real capture (D-PS19). |
| D-PS22 | **A take may give several Particle groups,** split by **particle type and by closeness in space** (a fire tornado and a cloud tornado come out as two forms). The split runs **after** the slots of D-PS20: slots are joined into one cluster when their places are near each other during the ticks they share (a path moves, so closeness is tested along the path, not at one instant). Far apart sets of the same type are different clusters. The distance, the handling of a cluster that splits or joins in the middle of a take, the anchor of each form and a cap on forms a take are fixed on a real capture (D-PS19). **Planned as PS13b**, after the tracking, optional; before it, a take is one group as now. Fewer emitters per form also means less paging (D-PS14). |
| D-PS21 | **No migration** of the earlier Particle group form or stream: only the author has used them, in test worlds. They keep loading as they are; the reduction applies to new takes and to the "Reduce" action. |

### 23.2 Phases (one per request)

1. **PS11 ✅:** shared state and the pager of the form editor (D-PS14, D-PS16), section 24.
2. **PS12 ✅:** the film widget (D-PS15), section 25.
3. **PS13 ✅:** multi-source tracking **and the pool of slots** (D-PS18, D-PS20), measured on a real capture (D-PS19), with the "Reduce" action on a stream.
4. **PS13b ✅:** a take split into several Particle groups by particle type and closeness (D-PS22), after PS13.
5. **PS14 (series, section 28):** time-aware clusters, heavy test and streams by cluster, split a part off a stream, group to stream; **curves and a compact format are PS15** (section 34).

### 23.3 Streams reduced to moving emitters: opinion and limits

The idea is sound, and it is **the same algorithm as PS13**: a stream event is (tick, place, particle, args, count, delta, speed), which is a packet minus its framing. So the tracker should be written **once, as a pure function over events**, and used in two places: at capture (packets) and on a stored stream (events). That also makes the bridge of PS5 (stream → emitters, which today merges only single sources) follow several sources, so converting a stream to a normal editable Particle group becomes much more useful. This is where the idea pays most: **editability, not size**.

What to be careful with:
- **It only works where there is structure.** k points that orbit or rise (the usual plugin tornado or ring) become k paths. A parametric curve drawn by one point per tick is one path. Random clouds, explosions and a decoration drawn with many fixed points have no paths; they must stay as events. Gain is uneven, so measure first (D-PS19).
- **Size is not a given win.** A key of three offset channels costs more than the 8–10 bytes of an event (section 5). A path of straight steps thins well, but a circle needs a key a step, so it can be bigger than the events. Rule: **replace events by a path only if the result is smaller or the user asks for editing**; never grow a stored stream.
- **Not exact.** Places are quantised to 1/256 of a block, so the thinning tolerance must be above that noise; the fixed seed gives the same draws for the stream but an emitter with count > 1 draws its own, so the look is the same, not the bit.
- **Hybrid inside the stream** is an option that needs no emitters: a "run" event (start place, step per tick, number of ticks, count) for linear motion, lossless and tiny, with the rest as events. Then a stream stays a stream and its storage shrinks.
- **Where a server draws decorations with many individual points,** keep the stream as it is; the tracker leaves unmatched events alone, so it is safe by construction ("when in doubt, no merge").
- **Cost:** matching is O(events × open paths) per tick; fine for tens of paths, it needs a cap (more open paths than the cap = stop matching, keep events).
- **Do not migrate stored streams automatically** (D-PS21). Offer it as an action ("Reduce") on the stream panel, or run it only on the next take.
- **The pool** (D-PS20) is what handles the points and clouds that have no path: it cuts the emitters, not the data.

### 23.4 Parked ideas, not decided

- **Compact group format:** store each emitter with only its non-default values (~21 each). Measure a group of 1000 emitters first; if the film is already compressed the gain may be small.
- **One form without a stream:** a group with open emitters and a block of events, opening and closing by particle type. An emitter goes back to events only if what was edited fits a packet, and turning a long regular emitter into events costs far more. Saved streams would need a migration, and servers that draw with many single points still suit a stream. The reduction of 23.3 gets most of the benefit with no change of form.

### 23.45 Edges of a take (a source that began before the recording)

A packet is a spawn order; the particles already alive are not packets and are not recorded, and the client moves them alone. So an effect already running when the take starts is seen from its **first recorded tick** as sources with no history: no earlier path, no velocity. The same happens at the end of the take and when a source enters or leaves the view range of the player. Consequences for PS13: a path is opened by the first event of a source and needs no history (nearest within the maximum step, no prediction); on the first tick with an ambiguous assignment the events are not merged and go to **free slots of the pool** (D-PS20), so the few extra emitters at the start are absorbed; nothing is dropped and nothing is made up.

### 23.5 Rules for the series

New section of this blueprint before each phase; new strings in the 22 languages (least verified: ar, fa, he, th, ur); compile and `tools/check_*.py` only, no game; each phase ends with a ready commit message.

## 24. PS11 implementation notes ✅ (compiled, not run in game)

**Checked before writing (the two open points of D-PS14).**
- **Same form in the film and the form editor:** `ReplayChannelSheetBuilder` lists the tracks from `replay.form.get()` through `FormUtils.collectPropertyPaths`, which asks `ValueParticleEmitters.getTrackPaths(hasKeys)`; the panel already relied on `replayEditor.updateChannelsList()` after a change. So the view that lives in `form.emitters.view()` is the one both read, as long as the editor edits the replay's own form. **[not verified]** in game.
- **Titles of the tracks:** a sheet is titled with `Form.getTrackName(channel id)`, and the id is the path `emitters/e1/count`, so the title already names the emitter by its **id** (`e1`, `e2`...), not by its position. Left as it is: the id is what is stored, and a title "Emitter 3 · count" would lie after a remove. Decide again in PS12 if the film widget shows the number next to it.

**What changed.**
- `ParticleEmitterTrackView` (pure): pages are gone. It holds the picked id and the helpers `fewEmitters` (up to `BUTTONS` = 6), `clamp` and `stripStart`. Only the tracks of the shown emitter are listed; the option that listed the keyed tracks of the rest was removed (it saturated the timeline with many emitters).
- `ValueParticleEmitters.shown()`: the picked emitter, or **the first** when none is picked or the picked one is gone, so the film is never empty. `getTrackPaths(hasKeys)` uses it. Nothing is stored; the playback does not read the view (the other emitters keep playing with their keys).
- `UIParticleGroupFormPanel`: up to 6 emitters keep one button each. With more: a row `◀ Emitter n / N ▶`, a numeric field to jump, a **sliding strip of 6 buttons** around the picked emitter, and no pages. The fold by particle (`FOLD_FROM`, the headers of 12 or more emitters) is removed: the strip and the field replace it. The option `others` is a toggle shown with more than one emitter. Add, duplicate and remove are as they were.
- `UIParticleStreamFormPanel`: the warning of a big conversion no longer says "by page" (`convert_big` has one number now).
- **Strings** in the 22 languages: new `pager`, `pager_tip`, `jump`, `others`, `others_tip`; `convert_big` changed; `page` and `page_tip` removed. `fold` stays (the stream panel uses it). The least verified are ar, fa, he, th and ur.

**Checks.** `compileClientJava` passes, `organize_imports.py` and `organize_lang.py` run; `organize_lang.py --parity` reports no mismatch for these keys (the 26 keys it lists for `zh_cn` and `zh_tw` are older and not from this phase). No new check script: the view is a few lines of pure logic.

**[not verified] in game.** The look of the row and the strip; that the film lists only the shown emitter after a pick; that the toggle brings back the keyed tracks of the others; the six new translations in ar, fa, he, th and ur.

## 25. PS12 implementation notes ✅ (compiled, not run in game)

**What the film shows now.** A Particle group replay has a new group **Emitters** at the top of its tracks. It holds every track `emitters/...` of the form, taken out of the families the arrangement had spread them in (particles, transform, and so on; a family group left empty is dropped). By section 24 only the shown emitter has tracks there (all of them), plus, with the option on, the keyed tracks of the others. The group folds like any other and remembers its state (`:particle_emitters`, open at first).

**The new kind of element (D-PS15).** `UIKeyframeGroup.pager` is an optional control of the **header row**, drawn across the tracks (as `emptyHint` is), so it does not take room from the label column:
- `UIKeyframeGroupPager` (framework, no knowledge of emitters): `◀`, the text `Emitter n / N`, `▶` and a check box with a label. Drawing and clicks share one layout. A click on a part is taken (previous, next, number, check box); anywhere else the row behaves as before. It is drawn only when the row is at least 12 px high.
- The number is a **click-to-type** field, not an inline text box: a click on it opens a small prompt to type the number (an inline field in a dope sheet row would need focus and key handling that the sheet does not have; the prompt is the same one the track rename uses). Decided here instead of a field drawn in the row.
- `DopeSheetGraphRenderer` draws it and `DopeSheetInputHandler` takes its clicks, both before the existing header behaviour.
- `ParticleEmitterTrackRow` (film side, like `NbtTrackRow`) builds the group and the control from `form.emitters`, and calls `updateChannelsList()` after a change.

**Both sides agree.** The film writes the shown emitter into `form.emitters.view()` and the form editor panel reads it when it opens (`shown()`). **Limit:** if the film's control is used **while the form editor panel is open**, the panel keeps the emitter it had until it is opened again; the other way round (panel to film) is live. Left as it is: a listener from the view to the panel would tie the pure view to the interface.

**No new strings:** the group uses `emitters`, the text `pager`, the check box `others` and the prompt `jump` and `pager_tip` of section 24.

**Limits.** Only the form at the root of the replay (id `emitters/...`); a Particle group inside a body part keeps its tracks in the families, with the shown emitter rule of section 24. The pager has no tooltips (the row has no tooltip for a part of itself); the text and the check box say what they do.

**Checks.** `compileClientJava` passes; `organize_imports.py` ran. No check script: the code is drawing and clicks.

**[not verified] in game.** The look and the hit zones of the control at different track heights and label widths; that a click on it does not also fold or select the row; the prompt; that the group keeps its fold state; that tracks with keys of other emitters appear with the check box on; the second row of limits above.

## 26. PS13 several sources and the pool of one-shot emitters ✅ (compiled and checked, not run in game)

**Read from the code first.**
- A packet burst is one `PacketEmitterMerger.Run`; only exact repeats, one source that moves, or a bunched source are merged. Several sources of one kind in one tick were **never** followed: each place was its own emitter, so a tornado made one emitter for each point and tick until the kind passed `HEAVY_EMITTERS` = 64 and went to a stream.
- An emitter plays when it is `enabled`, the tick is past `start`, and (burst) the age is 0; **every value, `start`, `burst`, `frequency` and the offsets included, is a keyable track** (`ParticleGroupSettings.resolve`). A continuous one with `frequency` 1 fires every tick it is enabled. The capture already switches a continuous emitter with `enabled` keys (`true` at the start, `false` the tick after the last).

**The pool is made of one-shot emitters, and is encoded with the tracks that exist.** A one-shot emitter (one occurrence, no path, one entry) has the same signature as another when the packet without its place and the copies are equal. All the one-shots of a signature are dealt out to **slots** by tick (a slot is free for any tick after the one it last fired at, so the slots needed are the most one-shots that share a tick). A slot with more than one burst is written as **one continuous emitter with `frequency` 1**: `enabled` is true only on the ticks it fires (consecutive ticks are one window), and its `offset_x/y/z` have a key at each fire. The emitter glides between two places only while it is disabled, so no constant interpolation is needed (this answers the open point of D-PS20). A slot with one burst stays an ordinary burst entry. Continuous emitters and paths are **not** pooled (their rhythm is their own).

**Following several sources (D-PS18).** The open paths of a kind are a list. The events of a tick that are not an exact repeat are matched to the open paths that fit (the rhythm of the path, the distance of one step) by the **nearest, only when it is the nearest for both sides and the second nearest is at least 1.5 times farther**; anything ambiguous starts a new emitter, which the pool then absorbs. With one source of the kind in the tick the old limits stay; with several, a tighter step (2 blocks a tick, 8 in all) and a first link of at most 4 ticks, so random points do not become a path. A path has no history at the start of a take (section 23.45): the first tick opens paths and the second links them by distance, with no prediction.

**The heavy test counts slots, not emitters (D-PS8).** The sorter no longer asks how many emitters a kind made but `slots = paths that go on + most one-shots at one tick`, and a second limit on the bursts of a kind (`MAX_POOLED_BURSTS`) because each pooled burst costs five keys. The limit of the take counts slots too.

**Reduce is the existing "Convert to emitters".** It already builds a new replay and leaves the stream as it is, so a stream is never replaced by something bigger. It now uses the same merger and writer, so it follows several sources and pools; the "more than 256 emitters" question counts slots. No separate action is made.

**Measure (D-PS19).** There is no real capture of a tornado yet, so the constants (step, ratio, first link, `MAX_POOLED_BURSTS`) are provisional and the check uses made-up rotating sources and random clouds. To be tuned on the author's capture.

**What was built.**
- `EmitterPool` (pure): `poolable` (one occurrence, still, one entry), `deal` (slots by signature and tick, first fit) and `count`.
- `PacketEmitterMerger`: the open paths of a kind are a list (at most 256, closed after 204 ticks without a packet); `match` does the nearest-for-both-sides assignment with the 1.5 ratio; with one place of the kind in the tick only the latest path is a candidate, as before. `Stats` gives `slotsOf` and `burstsOf`, and the take limit counts slots.
- A link among several sources is **tentative** until the run has 4 packets (`CONFIRM`); at the end of the take a tentative run is told back into one-shots with their own ticks and places, so no particle changes and the pool takes them. A first link needs the next tick and at most 1 block; a path that has a rhythm goes on at it give or take a tick, at most 2 blocks a tick and 8 in all.
- `PacketEmitterWriter`: a slot with more than one burst is one continuous entry with `frequency` 1 and the places as keys; `Written` has `fires`. `PacketGroupReplay` writes `enabled` windows from them (consecutive ticks are one window).
- `PacketParticleSorter`: heavy when `slotsOf` > 64 or `burstsOf` > `MAX_POOLED_BURSTS` (4096). `ParticleStreamBridge.Plan.big()` counts slots, so Convert to emitters asks about slots.
- Check (`ParticleEmissionCheck.severalSources`): a tornado of 20 turning points is 20 emitters with 100 packets each and stays a group; crossing sources lose no packet; a random cloud of 10 a tick (2000 packets) is **16 entries** (10 slots and 6 chance chains), no packet lost, fires strictly growing; a cloud of 30 a tick in a 40 × 40 area stays a group; 100 sources at once, and 5000 one-shots, go to a stream.

**Limits and what is left to measure.**
- Sources that move **more than 1 block a tick** have no link at the first step, so they become one-shots and are pooled, not followed (the writer cost is five keys a burst instead of a path). The constants (1 block, 2 and 8, the ratio 1.5, `CONFIRM` 4, `MAX_POOLED_BURSTS`) were tuned on made-up data only: planar clouds of 30 points a tick still make ~20 chance chains of 1500 packets. To be tuned on the author's capture (D-PS19).
- Two sources that cross are not merged where they are ambiguous, which can split a path in two emitters; no packet is lost.
- A pooled burst's particles are drawn from the slot's seed, so the look is the same but not the same draws.
- The playback of a slot (`frequency` 1, `enabled` windows, offsets keyed at the fire ticks) is by reading `ParticleGroupSettings` and `VanillaParticleEmitter`; **not run in game**. Convert to emitters keeps the stream; there is no separate Reduce.

## 27. PS13b a take split into several Particle groups (D-PS22) ✅ (compiled and checked, not run in game)

**Rule (provisional, to tune on a real capture, D-PS19).** After the merge, the emitters of a take are split **by particle type** (the id, not the arguments: a gradient of dust colours is one effect) and, inside a type, **by closeness in space**: each emitter has the box of all the places it is at (its path, or its one place), and two emitters of a type whose boxes, widened by `DISTANCE` = 8 blocks, touch are in one cluster; the link is transitive. Time is not a link: an effect that stops and starts again at the same place is one form. Each cluster is a Particle group in a replay of its own, with its own anchor, so the pool of D-PS20 works inside each.
- At most `MAX_GROUPS` = 16 forms a take: past it the smallest clusters (fewest emitters) are joined into one, so nothing is lost and the film is not flooded.
- One cluster only: nothing changes (same replay, same label). With several, the label of the replay is the usual one plus the particle id in brackets (an id is data, not a translated sentence).
- The order of the emitters inside a cluster is the order of the take, and the clusters go in the order of their first tick.

**Limits.** The heavy particles still go to **one** Particle stream (the clusters of a stream are not split). Convert to emitters on a stream stays **one** group, from the types the author chose. A cluster that splits or joins in the middle of a take is decided by the whole boxes, not by ticks. A moving effect that sweeps a long way is one big box. Distance, cap and the type rule are provisional.

## 28. PS14 series: clusters over time, streams by cluster, split from a stream (PLANNED, nothing implemented)

**Asked after PS13b.** Two fire tornados that start apart and cross are one group today (section 27 links the boxes of the whole paths). A big and a small effect of one type go together to a stream, because the heavy test is by type over the whole take. A stream cannot give a part of itself to a group: **today** the panel of a stream has the types that play, the first and last tick and the shift, and Convert to emitters makes a new replay from what plays **and leaves the stream whole**, so the converted events keep playing in the stream too; there is no choice by place or by number, and nothing is taken out.

### 28.1 Decisions

| # | Decision |
|---|---|
| D-PS23 | **Clusters are linked over time.** Two emitters of a type are linked when they are within `DISTANCE` of each other during at least **50 % of the ticks they share**, measured over the shorter one (a short effect must be able to link). Emitters that share no tick (the one-shots of a pool) keep the link by the closeness of their boxes. The places at a tick come from the emitter's path (or its one place). Two effects that only cross for a moment stay apart; the points of one tornado, always close, stay together. |
| D-PS24 | **The heavy test is by cluster, not by type.** A cluster that needs more than `HEAVY_EMITTERS` slots, or more than `MAX_POOLED_BURSTS` bursts, becomes a stream; the others stay editable groups. The sorter keeps the packets of every type already, so this is decided when the take ends, by clustering the packets and merging each cluster. Small effects are therefore editable first. |
| D-PS25 | **A stream for each cluster and type** (the same split as the groups), each in a replay of its own, with its own anchor, shift and visibility. The filter by type stays inside the form. |
| D-PS26 | **The cap of 16 forms stays for the small clusters** (they are joined into one group, which stays editable); big clusters do not take a place in the cap because they are streams (D-PS24). |
| D-PS27 | **Split a part off a stream.** The panel of a stream gets a choice of what to take: a type, a range of ticks (as now) and, new, **a cluster** (the stream's events are clustered in space as in D-PS23) or the events inside **a box around a place**. "Take to a group" makes the group from that part **and removes those events from the stream** (one undo step), so nothing plays twice; a second action converts and **keeps** the stream, as Convert does now. The groups made follow D-PS20 (paths and pool). |
| D-PS28 | **Group to stream.** An emitter of a group becomes events: a packet-shaped one (point with an area, as the capture writes it) exactly, a keyed or shaped one (ring, cone, edited values) **sampled tick by tick, approximately, and the panel says so before it is done**. The author is told how many emitters are approximate. The result is a new replay; the group is kept. |
| D-PS29 | **Round trips lose no particle but are not bit for bit.** Stream to group and back moves a jittered tick by at most one tick (the merger puts packets on the rhythm), quantises places to 1/256 of a block, and replaces a gaussian spread by an even one of the same variance. This is written in the panel's tip. |
| D-PS30 | **Size first.** Before D-PS28 is built, the sizes on disk of a group and of a stream for the same data are **measured** (a cloud of one-shots, a looped emitter, a tornado of paths), and the format that is smaller is offered as the default. The stream is about 8.6 characters an event (the check); a pooled burst is about five keys; the cost of a key has not been measured. |

| D-PS31 | **Moving parts between forms, in all directions.** The operations are one family: *take a part* from a source (a stream or a group), *put it* in a target (a new replay, or a stream or group that is already in the film), and *move* it (it leaves the source) or *copy* it. The part of a **stream** is chosen by type, range of ticks, cluster or box (D-PS27); the part of a **group** by emitters (the shown one, the ones checked in the list, or all of a particle type). Targets: a new stream or group, or an existing one of the same kind. One undo step each. |
| D-PS32 | **What each pair is.** Stream to **new stream** (split a part off, exact: events are copied with their places moved to the anchor of the new replay). Stream to group (D-PS27, paths and pool). Group to **new group** (move emitters, exact; their tracks and keys go with them under new ids). Group to stream (D-PS28; exact for packet-shaped emitters, sampled otherwise). **Merging** is moving all of a part into an existing target: stream into stream (the tables of kinds are joined, exact), group into group (exact), group into stream and stream into group (as D-PS28 and D-PS27). So a part taken out to be edited can be **put back into the stream** later, with the losses of D-PS29. |
| D-PS33 | **Places and time are baked in.** A part moves with the **world place** it plays at: the places of its events or emitters are moved by the difference between the anchors and positions of the two replays, and the shift in time and the first and last tick of a stream are applied to the ticks of what moves (what plays is what moves). Where the two replays differ in more than a position (a rotation or a scale, or keyed transforms of the replay), the operation says so before it is done and applies only the position at tick 0, as Convert does now. |

### 28.2 Phases (one per request)

1. **PS14a ✅:** D-PS23 (section 29), the clusters over time (pure, with the check).
2. **PS14b ✅:** D-PS24, D-PS25, D-PS26 (section 30): the heavy test by cluster and a stream for each cluster and type.
3. **PS14c ✅:** D-PS27 (section 31), split a part off a stream.
4. **PS14d ✅:** D-PS30 (measure) and D-PS28, D-PS29, group to stream (section 32).
5. **PS14e ✅:** D-PS31 to D-PS33 (section 33), the rest of the family: split a part of a stream into another stream, move emitters of a group to another group, merge forms of one kind, and put a part into a stream or group that already exists. PS14c and PS14d are the first two members; PS14e shares their code (the selection of a part, the move of places and time, the undo step).

PS15 (optional, not planned in detail): curves and the compact format of 23.4.

### 28.3 Design closed

The design questions of the Particle group and the streams are **closed** with D-PS14 to D-PS33. What stays open is **measured, not decided**: the distance and the share of ticks of the clusters (D-PS23), the constants of the tracking and the pool (section 26), the sizes on disk (D-PS30) and the way each of these plays in game. They are tuned on the author's capture of a tornado. No new design is added without a new section. The next request is **PS14a**.

## 29. PS14a implementation notes ✅ (compiled and checked, not run in game)

`EmitterClusters` links two emitters of a type only when their boxes (widened by 8 blocks) are near **and**, if they are both on at some ticks, they are within 8 blocks of each other at **at least half of the shared ticks** (up to 64 ticks sampled evenly; the place at a tick is the nearest key of the path, or the one place). Two emitters that are never on together keep the link by the closeness of their boxes, so a cloud of one-shots stays one effect. The check has two tornados that cross for 8 % of their time (two clusters), two that go side by side (one), a short emitter near a long one and a far one (as the path is at each tick); the path-and-box case of section 27 changed with it, as the rule is now the one of D-PS23. **Limits:** the half is of the ticks the pair shares (not of the longer one's life); the cost is the pairs of near boxes times 64 ticks, for at most 1024 emitters; `SHARE` and `DISTANCE` are provisional (D-PS19); not run in game.

## 30. PS14b the heavy test by cluster, and a stream for each cluster ✅ (compiled and checked, not run in game)

**What changed.** The sorter no longer sends a whole particle type to a stream when it passes 64 slots. It now plans at the end of the take (`PacketParticleSorter.plan()`):
1. The emitters of every type are merged (a type that went over `ONLINE_SLOTS` = 512 slots or `MAX_POOLED_BURSTS` while recording, which is only a guard for memory and the take limit, is merged again from the packets the sorter kept).
2. They are split into clusters (`EmitterClusters.splitAll`, section 29). A cluster that needs more than `HEAVY_EMITTERS` = 64 slots or more than `MAX_POOLED_BURSTS` = 4096 bursts is **heavy**; the others are editable groups (D-PS24).
3. The packets of a heavy cluster are found by **the exact place of each packet** among the places of the emitters of the cluster (a packet's place is copied into its emitter) and the ticks of the emitter give or take 4; they become a **Particle stream of their own** with its own anchor (D-PS25). No packet is read twice and none is dropped: the emitters of a heavy cluster are not written.
4. The editable clusters are capped at 16 forms (`EmitterClusters.cap`, the smallest are joined), and heavy clusters do not use a place of the cap (D-PS26).

**In the film.** One replay for each group and one for each stream; when a take makes more than one of a kind, the label has the particle type in brackets (as in section 27).

**Limits.** A packet that finds no emitter place would be missing from a heavy stream; the check counts every packet to see none is. The merge again of a type that went over the guard costs one more pass over its packets. Heavy clusters of a type that went over the guard are decided on the merge again, which can differ a little from the online one. Not run in game.

## 31. PS14c take a part of a stream to a group ✅ (compiled and checked, not run in game)

**What the panel of a stream has now.** A button **Part** that goes through the separate effects of what plays (the types and the range of ticks, as before): "All effects", then one for each cluster, with its type, its events and the place it is near. Under it, **Take to a group** makes the emitters of the chosen part in a new replay **and removes those events from the stream in the same undo step**; **Convert to emitters** makes them and keeps the stream, as before. Both use the chosen part (All is what plays, as Convert always did).

**How the parts are found** (`ParticleStreamParts`, pure). The events that play are merged as a take is (`PacketEmitterMerger`), the emitters are clustered (`EmitterClusters.splitAll`, section 29) and each event goes to the cluster that has its exact place at its tick (`EmitterEvents.assign`, the same search the sorter of section 30 uses, now shared). The emitters of the group are made from the events of the part alone, with the same bridge as Convert. The stream that is left (`ParticleStream.without`) loses the kinds that no event uses.

**Decisions and limits.**
- The **box around a place** of D-PS27 is not made: the list of parts reaches any effect that is apart from the rest, and a box needs a picker for a place. It is left for PS14e, which shares the selection of a part.
- The shift and the range of the stream stay as they are in what is left; what is taken is what plays.
- The parts are found again when the types or the range change (not for the shift), at most every 200 ms like the preview; a very long stream makes the panel wait for that.
- Events that no emitter claims (none are expected) stay in the stream.
- Strings: `part`, `part_all`, `part_tip`, `take`, `take_tip`, `take_done` in the 22 languages (least verified: ar, fa, he, th, ur). Not run in game.

## 32. PS14d sizes on disk, and a group to a stream ✅ (compiled and checked, not run in game)

**Sizes (D-PS30), measured** with the same packets as a group (`PacketEmitterWriter`, the keys of the capture, the values of the emitters and of the channels as text) and as a stream (`ParticleStream.toText()`), by characters and by gzip of that text. Scratch measurement, not kept as a check.

| Case | Emitters | Group chars | Group gzip | Stream chars | Stream gzip |
|---|---|---|---|---|---|
| Cloud of 2000 one-shots (10 a tick) | 12 | 472 517 | 53 418 | 21 682 | 16 450 |
| One looped emitter, 1200 packets | 1 | 689 | 271 | 178 | 133 |
| Tornado of 20 paths, 2000 packets | 20 | 204 819 | 16 533 | 13 690 | 10 361 |
| Cart that moves, 600 packets | 1 | 28 111 | 2 093 | 2 562 | 1 935 |

**What it says.** The stream is the smaller format **in all four cases**: from 22 times (the cloud, as text) to about the same (the cart, once gzipped). A key costs about 47 characters as text, so a pooled burst (five keys) is ~230 characters against ~11 of a stream event. Whether the film file is compressed on disk was not read here; the table gives both. So D-PS30's "offer the smaller one" is always the stream, and **a group is only chosen to be edited**. This backs `MAX_POOLED_BURSTS` = 4096 being generous (about 1 MB of text for a cloud of that size): the author may lower it once the real captures are seen (D-PS19); it is not changed here.

**Group to stream (D-PS28, D-PS29).** `ParticleGroupStreams` (pure) walks the ticks of each emitter, resolves its values with the keys of that tick (`ParticleGroupSettings.resolve`), and for each tick it gives particles off at (`runsAt` and, if not a burst, `(tick - start) % frequency == 0`, the rule of the playback) makes the events:
- **Exact** (comes back as the packet it was): a point with an area and a count (the capture's own shape), or particles that all go one way (one packet for each particle, with the push as offsets and speed 1).
- **Approximate** (counted and told to the author): a box, sphere, ring or cone (read as a point that spreads over the box it fills), a chance below 1 (the count times the chance), and a push together with a spread (the push is left out).
- Keys, `enabled` windows, paths and pooled slots are all baked in; the stream has an event for each firing tick. The draws of the particles differ (the stream has its own seed): same look, not the same particles.
- At most `LIMIT` = 400 000 events; past it the rest is left out and the author is told.

**In the interface.** The panel of a Particle group has **Group to a stream** (all emitters) and **Emitter to a stream** (the shown one): a new replay with a Particle stream at the place of the replay of the group at tick 0, and the group stays. The message says how many of the emitters were approximate. Moving emitters out of the group, putting them in an existing stream and choosing several emitters belong to PS14e (D-PS31).

**Limits.** The place is the position of the replay at tick 0 plus the offsets, as Convert does (a rotation or a keyed transform of the replay is not baked in; section D-PS33 of PS14e adds the warning). Not run in game.

## 33. PS14e move and copy a part between streams and groups ✅ (compiled and checked, not run in game)

**The family, as built.** Both panels (stream and group) have **Move to…** and **Copy to…**. They open a menu with **New stream**, **New group** and every other replay of the film whose form is a stream or a group at its root (a form inside a body part, and the replay of the source itself, are not offered). Move takes the part out of the source, Copy leaves it; one step of undo (everything is done in one change of the film).

| From | To | What happens |
|---|---|---|
| Stream (chosen part, section 31) | stream | The events are added to the target (kinds joined, ticks and places moved), exact |
| Stream | group | The emitters of the part, with paths and pool (PS13), are written into the target group |
| Group (scope below) | group | The emitters are copied with new ids; **their keys go with them** (every keyed track under the new id), offsets moved by the difference of places |
| Group | stream | The events of D-PS28 are added to the target stream (approximations counted as in section 32) |

The scope of a group is a button that goes through **the shown emitter**, **all emitters** and **the emitters of the shown emitter's particle**. The chosen part of a stream is the one of section 31.

**Place and time are baked in (D-PS33).** A part keeps the place it plays at in the world: places move by the difference of the two replays' positions at tick 0. A stream target adds the shift of the source and takes away its own, so what moves plays at the same film tick (an event whose tick would be before 0 stays in the source and is counted). The filters of a stream target are widened so what arrived plays: a type is added to its list when the list is not empty, and its first and last tick are widened. If either replay has a rotation, or a position with more than one key, **the author is asked first** and only the position at tick 0 is used.

**Merging forms** is the same operation on all of a form: choose All effects (stream) or All emitters (group) and Move to the other form. The emptied source replay stays; the author removes it.

**Limits.** Not made: the **box around a place** (PS14c left it here: the list of parts reaches any separate effect), choosing emitters one by one in a list (the scope button is three fixed sets), and moving to a form inside a body part. A group that moves keeps the **seed** of each emitter, so its particles are drawn the same. Not run in game, and the undo of the whole move as one step is expected from how the changes nest, not seen.

## 34. PS15 curved paths and a compact emitter ✅ (compiled and checked, not run in game)

**Curves (23.4, first idea: more keys with a tuned tolerance; second: fit a circle or a helix).** A fit of a circle or a helix was **not** made: it needs a check that the fit looks like the recording, and it only helps one shape. What is made is the general form of the same idea: **the keys of a path may use the smooth interpolation the film already has** (`Interpolations.HERMITE`, the one that goes through its neighbours, a Catmull-Rom). `PacketPathThinner.thinSmooth` starts with keys **evenly spaced** (the number of them grows by a fifth, a few tries) and adds a key at the place with the worst error until every place is within the tolerance of 0.03 blocks, measured **with the same formula as the engine** (`Lerps.cubicHermite` with the keys before and after as neighbours, the segment's own ends where there are none, which is why the ends need extra keys). The first try was to start from the two ends and add one key at a time; it needed more keys than the straight line (260 against 161 for a circle), because Catmull-Rom with uneven gaps fits badly. The fewest keys of the tries is kept. The writer thins the path both ways and keeps the **smooth** one only when it has **fewer keys** than the straight-line one, and then puts Hermite on every key of the three offset tracks. A straight path stays two linear keys. Pooled slots (jumps between places) and `enabled` windows are not touched.

**Compact emitter.** A saved emitter writes only the values that are not the default ones (`ParticleEmitterEntry.canPersist` with `isDefault`); a value that is not written is the default when it is read, which is what every reader already does (a group is read into new entries). The 21 values of an emitter shrink to the few the author or the capture set. Old films read as they were.

**Left as they were.** The tolerance, the keys of the pool, the format of the stream and the sizes of section 32. A circle needs fewer keys with Hermite, but each key costs the same ~47 characters.

**Not run in game.** The look of a path written with Hermite keys, and that the film editor shows them as the interpolation of those keys.

**Measured (the same scratch measurement as section 32).**
- **Circle** (600 places, 5 turns of radius 3): **161** straight keys against **124** smooth ones, 23 % fewer; every place within 0.03 blocks by the engine's formula (the check).
- **Cart with a drift and a sine** (600 places): the straight line needs 125 and the smooth one does not do better, so it stays straight. Noise and straight lines also stay as they were.
- **Compact emitter:** one looped emitter, 689 to **359** characters (gzip 271 to 177), about half; a cloud of 2000 one-shots, 472 517 to 469 644 (**0.6 %**), a tornado of paths 204 819 to 199 430. The keys decide the size of a group, not its emitters, so the compact format helps a group of many plain emitters and does little for what the capture makes. A group stays much larger than a stream for the same data (section 32).
- The gain of curves is real but small; a fit of a circle or a helix is **not** worth its risk with 23 %, and is left out.

## 35. Fixes of the minecart capture ✅ (compiled and checked; the turn confirmed in game by the log, the rest not run in game)

**Found in game.** The smoke that follows a cart by a command ran ahead of the cart; the rolling sound was thinner than it played; the model of the cart sometimes turned a quarter.

**1. The smoke ahead: left as it was.** Two tries were made and both taken back. Writing the place the server last sent made the cart jump from rail block to rail block (the server sends a cart's place only every fifth tick), and giving the packets of a take with a cart 3 ticks more lagged the smoke back onto the cart, but the author then saw that **a real cart also has the smoke ahead**, so the faithful capture is the one that does not move anything: the cart as the client draws it, the packets at the tick they came. Nothing of either try is left (`DISPLAY_LAG`, the shifted packets and `positionOf` are gone).

**2. The turn of the model: found with the log, fixed.** The log (`logs/bbs_cart_debug.log`, 6174 FRAME lines) showed that the entity a cart form draws is put at the replayed place (`MobMotionSync.tickEntity`) but never ticked, so its `lastRender` place stays at the origin, and the game's renderer for carts lerps its drawing place from there to the real one by the frame's `tickDelta`: the places it drew at were, for example, (2.4, -4.8, 0.4), (10.4, -20.4, 1.5), (30.9, -59.9, 3.3), all on the line from the origin to the cart. The renderer looks for a rail under that place, and when the lerp was near the end the place was over a real rail: it then **replaced the turn the form gave** with the one of the rail (FRAME lines with `vanilla=yaw=-90 / -74.84 / -98.55 / 180`, on `rail`, `powered_rail` and `detector_rail`), which is a quarter turn from the one it draws without a rail. In the frames with no rail (975 of 1027 non-origin frames) it kept the form's. That is the quarter turn, frame by frame, and it needs the world to hold rails at the place (why the first play after entering the world was right: the chunks were not loaded). `MobDispatch.draw` now draws a cart **from a place with nothing in it** (`y` = -100000, and the last-draw place the same) and puts the entity back after, so it always keeps the turn the form gives; nothing else of the drawing uses that place (the light and the shadow are given). The capture (REC lines) wrote a turn along the rail axis, stepping 90° at the corners where the entity turns smoothly; the cart is symmetrical so it does not show, and it was **not changed**.

**3. The rolling sound.** The synthetic sound (a clip each time the file ends, from the speed) is back as it was, with one change: the **volume is read from the loop the game itself is playing for the cart** (the sound system's list of playing sounds, through two accessors, `SoundManagerAccessor` and `SoundSystemAccessor`; the loop of a cart is the repeatable `entity.minecart.riding` within 1.5 blocks of it), so a clip starts when the game's loop is heard and at the volume it has, which is what the author hears. When no loop is found, the speed gives the volume as before. The second attempt (a speed over 10 ticks, silent off a rail, clips that overlap) made the sound disappear because `isOnRail()` was **false in every tick** on the client (REC lines `onRail=false`): that gate is gone, and the overlap and the smoothed speed with it. A log line **SND** (tick, the loop's volume, the velocity, the volume a clip starts at) is added to the temporary log.
**Third pass (the log said why only two clips were recorded in 222 ticks).** The SND lines showed the game's loop at 0.035 when the cart set off (tick 22) and 0.34 at tick 102; the clip of tick 22 lasted the whole file (about 80 ticks) at 0.035, which is silence, and nothing else could start until it ended. So the plan is the one of the overlap again (a clip every fourth of the file, each quieter by the square root of the overlap) **with the real volume of the loop**, plus a clip that starts **at once when the loop gets louder than the last clip started at** (by 1.5 times and 0.05; at least 3 ticks apart). **Clips now follow the replay:** `SoundActionClip` has a `follow` option (default false, a toggle in its editor); a clip with it plays through `FollowingSoundInstance`, which moves to the position of the entity of the replay each tick while it sounds, instead of staying where it started. The clips of the rolling sound have it on. A clip is not played "at the coordinates of its form" by default: it plays at the `position` it stores. **Limit:** a clip still has one volume for its whole length and cannot be cut, so the tail after a stop (at most the length of the file) is left.

**The temporary log** (`CartDebugLog`) stays until the author has seen the turn and the sound right; it is removed with its calls then. The pitch on ramps and the shake of a hit have not been checked.

**4. The cart slides on after a curve (fixed).** The cart was written at the place the client **smooths** it to (it closes the distance to each update in steps), which cuts the inside of a curve and then catches up along the straight after it. The game's renderer does not draw that place: it moves the cart **onto the rail it is on** (`x`, `z` of `snapPositionToRail`, and the height the middle of the two points along the rail). The form of a cart is now drawn from a place with nothing under it (point 2), so nothing snaps it on playback; the capture writes the snapped place (`RailVehicleEntity` has a place), as the renderer would have drawn it. In the log, REC lines now have `wrotePos`; for example a tick at (34.338, -59.938, 6.615) on a straight at x = 34.5 is written at x = 34.5. A cart that is not on a rail keeps the place of its entity. **[not verified]** in game.

**5. The sound is cut when the cart stops (done).** The game's loop ends at once when the cart stops; a clip played to the end of its file. A clip with `follow` now **ends with its clip**: when its duration is more than one tick the sound is cut after that many ticks (`FollowingSoundInstance` counts its own ticks); at one tick (the default) it ends with its file as before. The capture keeps the rolling clips of each cart that may still be sounding and, at the tick the game's loop goes quiet (its volume under `MIN_VOLUME`, or the speed when no loop is found), sets the duration of those whose file would still be sounding to the ticks they sounded (at least 2), so the film cuts them there. The clips that had already ended keep a duration of one. **[not verified]** in game.

**6. The temporary log is removed.** `CartDebugLog` and its calls (REC, SND, SYNC, FRAME) are gone now that the turn, the position on the rail and the sound are confirmed in game. The clip option is called "follows the form" in the editor (it follows the form of the replay), in the 22 languages.

## 36. Fix: freeze when moving an overlapped sound clip, and overlapping rolling clips ✅ (compiled; not run in game)

**The freeze.** `ClipTimelineDragController.resolveCollisions` lowered `dx` and `dy` one step at a time until no collision was left. A clip that already overlaps others where it stands (the recorded rolling clips: a long cut clip under short ones in one row) still collides at `dx = dy = 0`, so the loop never ended. It now stops at no move (the clip stays where it was, overlap or not).

**Overlaps at capture.** The capture put every sound clip in row 0 and later gave the rolling clips of a stopped cart a longer duration, so they overlapped. `addSoundClip` now picks the first free row (`findFreeLayer`), and `cutRolling` puts the cut clips in the first free rows again, in start order. The rolling sound of a cart that the sound detector also heard is no longer added a second time (it is made from the speed).

**Old short clips that sounded whole.** A clip recorded before the `follow` option had a length but played through the plain path, which cannot cut. A clip of the minecart rolling with a duration over one tick now plays through the following path (cut at its length) even without `follow`.

**Not done.** Recordings already made keep their overlaps (only moving them no longer freezes). Not run in game.

**36.1 Rolling clips have the length of the sound.** A rolling clip was made one tick long and only got its length when the cart stopped, so the film showed one-tick clips that sounded to the end of their file, and the clips still sounding at the stop all ended on the stop tick (a staircase). Now it is made with the length of the sound (`RollingSoundCapture.length()`, from its file) and the stop only shortens the ones whose sound would still be playing. Layers are chosen with the real length. Not run in game.

**36.2 The rolling clip was twice as long as its sound.** The game's rolling sound (`minecart/base.ogg`, mono, 44.1 kHz) lasts 1.94 s, 39 ticks, and has sound to the end (read from the file's last page). The clips were 80 ticks because the measure by `OggAudioStream` did not give a length and the fallback was 80. The length is now read from the file itself (sample rate in the first Vorbis header, samples in the last page), and the fallback is 39. Clips recorded before this keep their length. Not run in game.

## 37. Sound clips with their real duration, and the "fit" option (planned, then built below)

**Asked.** A clip option **Fit the sound to the clip duration** (`fit`) and a setting **Create sound clips with their real duration** (`recording.sound_real_duration`, on by default) that decides the value of `fit` and the length of the clips the capture and the editor make.

**Rules.**
1. **Playback.** A sound clip cuts its sound when the clip ends if its duration is more than one tick and `fit` is on (or `follow` is on, or it is an old rolling clip of a cart, as in section 36). A clip of one tick lets the sound end with its file. The cut plays through the same timed instance as `follow`, which gets a fixed-place mode (`moves` = false). A clip with no `fit` in its data reads as **off**, so films made before this play as they did. A server-played clip (actor replays) cannot be cut: the server plays the whole sound.
2. **New clips.** A clip made in the film editor, and every clip the capture makes, takes `fit` from the setting.
3. **Setting on.** The capture makes the clip as long as the sound lasts (`SoundFileLength`: the length of the Ogg file the game picked, divided by the pitch; the rolling of a cart uses the same reading) with `fit` on.
4. **Setting off.** The capture makes one-tick clips with `fit` off, as before.
5. **A sound cut short (both settings).** The capture follows each recorded sound while it plays (`SoundManager.isPlaying` of the instance it heard). When it stops before its expected end (more than 2 ticks early, for `/stopsound`, a mob that dies, a cart that stops, or a sound whose length is unknown) the clip gets the duration it really lasted (at least 2) and `fit` **on**, whatever the setting says; it is the only way a cut sound is recorded when the setting is off. A cart's rolling does the same through its existing stop detection.
6. **Layers.** Durations are final when the clip is added, so the free layer is chosen as in section 36.

**Limits.** The stop is noticed a tick late at most; a sound still playing when the take ends keeps its expected length; looping sounds other than the cart's rolling are not recorded (as now); the server cannot cut an actor's clip.

**37.1 Built (compiled and checked; not run in game).** `SoundActionClip.fit` (off when absent from the data), setting `recording.sound_real_duration` (`BBSSettings.recordingSoundRealDuration`), toggle in `UISoundActionClip`, new editor sound clips take `fit` from the setting (`ClipTimelineActions`). Playback goes through the timed instance with a `moves` flag (`ClientSoundBridge.Follower`, `FollowingSoundInstance`). Capture: `OggLength` (pure, reads a file's length) and `SoundFileLength` (cached, by the sound the game picked); `RecordedSoundTracker` follows each recorded sound and `MobCaptureRecorder.applyStopped` gives a cut sound its lasted time with `fit` on; the cart's rolling takes the setting and sets `fit` on when the stop shortens it. Strings in the 22 languages (`sound.fit`, `sound.fit-tooltip`, `sound_real_duration`, `-comment`; least verified: ar, fa, he, th, ur). **Limits:** the server cannot cut an actor's clip; a stop is seen up to a tick late; a sound that was heard but whose instance the game replaced is seen as stopped.

**37.2 One-tick clips are cut too.** A clip with `fit` on cuts its sound at its end whatever its length, one tick included (a long sound can be limited to one tick). Setting `recording.sound_one_tick_whole` (off by default) lets a clip of one tick with `fit` on end with its file instead, for films that were made when one tick meant that. Clips with `follow` and old rolling clips keep needing more than one tick to cut (their one-tick clips of before meant "end with the file"). Films made before `fit` are not affected: no `fit` in their data reads as off. Strings in the 22 languages (`sound_one_tick_whole`, its comment, and the changed `sound.fit-tooltip`). Not run in game.

**37.3 Extend to the sound duration.** A button in the sound clip editor (`UISoundActionClip.extendToSound`) lengthens the clip to the length of its sound (`SoundFileLength.ticksOf`: the variant the clip's seed picks, at its pitch), at most up to the start of the next clip of the same row, so no clip ends inside another. It is one change of the duration with undo marks around it (one step of undo and redo). When there is nothing to gain (already as long, the next clip is in the way, or the file cannot be read) it only says so. It does not change `fit`. Strings in the 22 languages. Not run in game.

## 38. Rolling clips one after another in a single row ✅ (compiled and checked; not run in game)

**Why.** Section 15 made the loop again with clips that overlap (a start every fourth of the file, four sounding at once), which showed as a staircase of rows. `RollingSoundPlan` now starts a clip when the one before ends (`period` ticks, the length of the file), so they follow each other in one row and no clip overlaps another.

**Volume.** A clip has one volume for its whole length, so it takes the **average of the game's loop volume over the time it covers**, set when the next clip starts or the cart stops (`takeClosed`, `average`, `RollingSoundCapture.Averaged`, `MobCaptureRecorder.setRollingVolume`). The first volume (at its start) is only the value until then. The overlap gain and the early start for a louder loop are gone. **Limit:** the volume now changes once a clip (about two seconds), not every few ticks as with the overlap; it is the price of the single row.

**Distance.** Nothing to add: a clip that follows the form plays through `FollowingSoundInstance`, a moving sound with the game's linear attenuation, and a clip that does not follow plays at its place by the world's own sound call, which is positional too. Both fade with the distance to the listener as any sound of the game does; the volume recorded is the loop's own, without the distance.

The check (`CaptureDomainCheck.rollingSound`) is rewritten for the chained clips.

## 39. Animated volume of a sound clip (series SV1-SV3; SV1 built here)

**Idea.** A sound clip keeps its **one volume** and can also have a **track of keyframes** for the volume, as the subtitle clip has for its values ("one value for the whole clip" or "values along the clip"). Phases, one per request:
1. **SV1 ✅ (compiled; not run in game):** the track and the playback.
2. **SV2:** the "Edit keyframes" button and the embedded view in `UISoundActionClip`, as `UISubtitleClip` does.
3. **SV3:** the capture records the changing volume of a sound (the cart's rolling included, which then stops using the average per clip of section 38).

**Decisions.**
- `volume` stays a flat float (the stored format does not change). `HudProperty` keeps its value inside a group, which would move `volume` and break saved films, so what is shared is its sampling: `HudProperty.sampleTrack(track, base, tick, animated, discrete)` is now a static helper that `HudProperty.sample` uses too, and the sound clip uses it.
- New values: `volume_track` (keyframes, relative to the start of the clip) and `animate_volume` (off by default, like `animate_content`). With the flag off or an empty track the clip plays as it did.
- **The track multiplies the slider**: volume at a tick = `volume` × the track (1 where there is no track). The slider stays the general volume.
- **Only a sound the clip keeps hold of can change its volume**, so a clip with an animated volume always plays through `FollowingSoundInstance` (as the game's own loops do): it asks the curve for the volume each tick (`ClientSoundBridge.VolumeCurve`). A server-played clip (actor replays) cannot animate it, as it cannot cut either.

**SV1 built.** `HudProperty.sampleTrack`; `SoundActionClip.volumeTrack`, `animateVolume` and `volumeCurve()`; `ClientSoundBridge.follow` and `Follower` take the curve; `FollowingSoundInstance` sets its volume from it every tick. No interface yet (SV2) and no capture (SV3), so nothing creates a track but the data.

**SV2 ✅ (compiled; not run in game).** `UISoundActionClip` has a section Keyframes with the toggle **Animate the volume** and the button **Edit keyframes** (the key `edit_keyframes` the camera clips use), which embeds a `UIKeyframeEditor` with one sheet, `volume_track`, the way `UISubtitleClip` does (undo id `sound_volume_keyframes`, the embed is kept in the undo data, `getKeyframeEmbedEditor`). Turning the toggle on the first time puts a key of 1 at the start of the track, so there is a point to edit; turning it off keeps the keys. The toggle is one change of the value with its undo step. Strings `animate_volume` and its tooltip in the 22 languages (least verified: ar, fa, he, th, ur). **Limits:** the sheet shows the factor, not the final volume; the volume slider above stays the general volume.

**SV3 ✅ (compiled and checked; not run in game): capture of the changing volume.** The capture samples the volume of each sound every tick it plays (the instance's own volume for a heard sound, the game's loop for a cart) and turns the samples into a clip volume and a track (`VolumeKeys.fit`, pure): the clip's `volume` is the **loudest** sample and the track holds the factor `sample / loudest`, thinned (Douglas-Peucker, tolerance 0.02) so a straight ramp is two keys. A sound whose volume does not change (every factor within the tolerance of 1) keeps one volume and **no animation** (`animate_volume` stays off, as the idea asked). A cart's chained clips (section 38) each get their own curve instead of the average, so the volume is continuous across clips. The samples are applied when the sound stops, when the next rolling clip starts, and at the end of the take (`MobCaptureRecorder.flushSounds`). Limits: the volume is sampled once a tick and does not include the distance; a sound the game does not tick (a plain one-shot) is constant by nature.

**SV3 fix: the first tick of an animated sound.** A `FollowingSoundInstance` was built with the clip's volume (the loudest sample) and only asked its curve from its first `tick()` on, so the first tick of a clip sounded at the loudest volume instead of the value of its first key (a cart that starts rolling is quiet at first). It is now built at `curve.at(0)`. Not run in game.

## 40. Looping sound clips (series LP1-LP3; LP1 built here)

**Why.** The cart's rolling was made again as clips one after another (section 38), and the file is not exactly a whole number of ticks long, so there is a small gap between clips. The game plays the rolling as one sound with `repeat = true`, which the audio engine loops with no gap. A clip option **Play in a loop** does the same.

**Phases (one per request).**
1. **LP1 ✅ (compiled; not run in game):** the option `loop` and its playback and editor toggle.
2. **LP2:** the capture makes one clip per stretch of rolling (one curve of volume for all of it, section 39), ignoring the settings of real duration and one tick when it animates the volume, as a cut sound already does.
3. **LP3:** start inside a looping clip, taking the idea of the audio clip (`AudioClientClip`): the phase is `(tick - start + offset) mod length of the file`, only while the film plays and not when the cursor is dragged, with `AL_SEC_OFFSET` as `SoundPlayer` does. Where the file is streamed (the offset does not work) the sound starts from the beginning of the file with the time that is left. The same transport rule would pause a sound when the film is paused, which it does not today. The camera Audio clip uses its own OpenAL player with `Link` assets, not sound events, so only its technique is reused.

**LP1 decisions.**
- `loop` is off when the data has no value. A looping clip always cuts its sound when the clip ends (its duration, one tick included), whatever `fit` and the setting of one-tick clips say: a loop never ends by itself.
- It plays through `FollowingSoundInstance` (the only sound the clip holds), built repeatable with no delay. The volume curve of section 39 applies to it as to any other.
- A server-played clip (actor replays) cannot loop, as it cannot cut or animate the volume. A sound repeats its one variant, as the game's own loops do.

**LP2 ✅ (compiled and checked; not run in game).** The capture makes **one looping clip for each stretch of rolling** of a cart, from the tick its loop is heard to the tick it goes quiet (the game's loop stops at once with the cart; the end of the take ends a stretch that is still going). `RollingSoundPlan` is now only the sampler of that stretch (`begin`, `sample`, `end`); the chain of clips of section 38, its period and the average volume are gone. `RollingSoundCapture.note` starts a stretch and gives the clip (`startRolling`, with the length of the sound until it ends, `loop` and `fit` on, following the form); when it ends `endRolling` gives the clip its real duration and, with `fitVolume` (section 39), its volume (the loudest sample) and one curve for all of it. The settings of real durations do not apply to it, as for a cut sound: it is recorded as the game plays it. The check (`CaptureDomainCheck.rollingSound`) tests the sampler and the volume keys. **Limits:** a loop whose volume dips under the least for a tick ends the stretch and starts another; the exact phase of a clip that starts in the middle is LP3; films recorded before keep their chained clips.

## 41. LP3 start inside a looping clip, and a sound that stops with the film (design, then built below)

**Found.** Client actions run only on the first tick of a clip (`ActionClip.applyClient`: relative tick 0, or every `frequency`), so a looping clip is never heard if the playback starts inside it, and a sound that is playing is never paused (the game's `SoundSystem` has no per-sound pause). The camera Audio clip (`AudioClientClip`) is a different engine (its own OpenAL player with `Link` assets, a global source): only its rule is reused: **the sound is a function of (tick of the clip, whether the film plays)**, with its phase `(tick - start + offset) mod length`, resynchronised when it drifts, and `AL_SEC_OFFSET` as the way to set it.

**Design.**
- `ActionClip.spansClip()` (false; true for a looping sound clip) makes `applyClient` also call `applyClientSpan(entity, film, replay, tick, playing)` on every tick of the clip. `Replay.applyClientActions` takes `playing` (the editor controller: `controller.isPlaying()`; the base controller: not paused).
- `SoundActionClip.applyClientSpan` keeps a small state for each (entity, clip): **film plays and nothing sounds** -> start the sound with the time that is left of the clip as its lifetime, a volume curve that starts at the tick it starts at, and a **phase** of `(tick - start + offset)` ticks; **film does not play** (parked, paused or dragged) -> stop the sound; a jump of the tick while playing -> start again at the new phase. So a pause stops the sound and playing again resumes it in phase; dragging the cursor makes no sound.
- A sound that has not been asked for in a second is cut (`alive` guard in `FollowingSoundInstance`), so closing or stopping the film does not leave a loop running to the end of its clip.
- The phase is applied to the source with `AL_SEC_OFFSET` through an accessor to the pointer of the game's `Source` (`SourceAccessor`), as soon as the sound system has its source (a few ticks). It needs a static sound: where the file is streamed the sound starts from the beginning of the file with the time that is left.
- `offset` (ticks, as `AudioClip.offset`) is kept by `shiftLeft` and `breakDownClip`, so trimming the start of a looping clip or splitting it keeps the phase.
- `ClientSoundBridge.follow` returns a `Handle` (stop, active) and takes the phase and the guard.

**Limits.** Only looping sound clips are paused this way; the other sound clips still play to their end after a pause (a one-shot has no phase to resume). The offset is set a few ticks after the start. A server-played clip (actor replays) is not touched. Not run in game.

**LP3 ✅ (compiled and checked; not run in game).** Built as designed: `ActionClip.spansClip` / `applyClientSpan`, `Replay.applyClientActions(..., playing)` with `BaseFilmController.isClockRunning` (the editor: `controller.isPlaying()`), `SoundActionClip.applyClientSpan` with its per-entity state (restart on a jump of more than 10 ticks, a second without being asked cuts it), `ClientSoundBridge.Handle`, `FollowingSoundInstance` (phase by `AL_SEC_OFFSET` through `SourceAccessor`, `alive` guard, `stop`), `SoundFileLength.secondsOf`, and `SoundActionClip.offset` kept by `shiftLeft` and `breakDownClip`. The volume curve of a sound that starts in the middle starts at that tick of the track. **Limits:** trimming the start of a clip does not move the keys of its volume track; the phase is set a few ticks after the sound starts; a streamed sound starts from the beginning of its file; one-shot sound clips still play to their end after a pause. **To check in game:** that a loop joined in the middle is in phase and audible, that pause stops it and play resumes it, that dragging the cursor is silent, that closing the film does not leave a loop sounding, and that the mixin loads.

**LP3 fix: long (streamed) sounds start in phase too.** The first LP3 only set the phase of a sound that is not streamed (`AL_SEC_OFFSET`); a streamed sound (a music disc, which `sounds.json` marks `stream: true`) started from the beginning of its file. Now the sound system's own call that starts a sound notes it (`SoundSystemPlayMixin`, `StreamedSoundPhase`), and the loader of the stream (`SoundLoaderStreamMixin`, inside that same call on the game thread) wraps it in `SkippingAudioStream`, which throws away the first `phase × 0.05 s × pitch` of audio (modulo the length of the file; a repeating stream loops by itself). The decoding of the skipped part is done by the sound thread when the stream is first read (about a second of work for a minute skipped). Also fixed: the static-sound phase gave up at once when the sound system had not resolved the sound yet, instead of waiting a few ticks. **To check in game:** a looping disc clip played from the middle, and a static loop (the cart). Two mixins added: `SoundSystem.play(SoundInstance)` and `SoundLoader.loadStreamed`.

**LP3 extended: every sound clip of more than one tick follows the film.** The pause and the phase were only for looping clips, so a plain clip (`ui.loom.take_result`) played from its first tick and nothing stopped it. `SoundActionClip.spansClip` is now `loop || duration > 1`: such a clip is evaluated on every tick of the clip (`applyClientSpan`), plays only while the film plays, is stopped by a pause or a drag, and joins in the middle in phase (`AL_SEC_OFFSET` for a static sound, the skipping stream for a streamed one). A sound that is not a loop and has ended is not started again until the film is paused or the playhead jumps; one that was already over where the clip is joined is not heard (no wrap-around). The sound ends with its file unless the clip cuts it (`loop`, `fit`, `follow` or the old cart rolling), as before. **Changed:** a clip of more than one tick no longer sounds when the cursor is parked on its first tick (it sounds only while playing); a clip of one tick still does. Not run in game.

**LP3 fix: a static sound the game had not loaded yet.** Found in game: a looping clip with `ui.loom.take_result` (a short sound, never loaded before) did not pause and always started from the beginning, while a disc (streamed) and the cart (already loaded) were fine. The game loads a static sound's file asynchronously and only then gives its source the buffer and plays it, so the offset (and a stop) that `FollowingSoundInstance` sent right after starting it reached a source that had no sound yet, and the game then played it from the start, unstoppable. Now: the sound starts at a volume nobody hears (`SILENT`, not 0: the sound system skips a sound of volume exactly 0) until its source is **playing** and has been moved (the offset is sent only when the source state is `AL_PLAYING`, and tried again each tick until it took); and a stop silences the sound and is asked again every tick for 10 ticks, so a load that ends after the stop cannot leave it playing. Not run in game.

**LP3 second fix: pause holds the source, it does not stop the sound.** The fix above did not change the symptom in game (a static sound such as `ui.loom.take_result` starts again from its beginning after a pause; a disc goes on in phase), and the cause of the offset not taking for static sounds is not known. So a pause no longer depends on the offset at all: `ClientSoundBridge.Handle` has `pause` and `resume`; `FollowingSoundInstance.pause` pauses the OpenAL source (`alSourcePause`, once it is `AL_PLAYING`; tried every tick while it is not) and freezes its age and lifetime, and `resume` plays the same source (`alSourcePlay`), so the sound goes on exactly where it was, for a static and a streamed sound alike. `SoundActionClip.applyClientSpan` keeps the sound while the film is paused (a drag keeps it held), resumes it when the playhead is within 3 ticks of where it was paused, and only starts a new sound (with the phase, which uses the offset) when the playhead has moved away or jumped more than 10 ticks between two ticks (the check now compares ticks, not wall-clock time). The offset for a static sound that a clip joins in the middle is still unverified. Not run in game.

**LP3 third fix: editing a sound clip while it sounds.** The sound that a clip keeps over its ticks was kept by (entity, clip) and nothing noticed that the clip had been edited, so changing its sound with the playhead inside the clip left the old one sounding (`Running.signature`, `SoundActionClip.signature`). A sound is now started with a signature of what cannot change afterwards (sound, category, seed, pitch, loop, follow, fit and place); when it differs the sound is stopped and, if the film plays, started again in phase. The volume and its curve are read while the sound sounds, so they follow edits without a restart. Not run in game.

**LP3 fourth fix: undo and redo of a sound clip (cause not confirmed).** In game, after undoing the change of the sound of a clip the panel showed the old sound but the one that sounded was the one the undo had taken away. The signature of the third fix is compared every tick on the clip that is asked, so it cannot see a clip that is no longer the one in the film (undo and redo apply the stored values to the path, and other undo steps replace whole clips or replays) or that is not asked any more. So `Replay.applyClientActions` now tells `SoundActionClip.releaseOutside` which clips are active at the tick, and a sound whose clip is not one of them (by identity) is stopped, with its state dropped: leaving a clip, dragging out of it while paused, or an undo that replaced the clip. A sound that started from a clip that the film still holds is untouched. I could not reproduce it without the game, so this is a safeguard for the most likely cause; if it persists, a log of the path of the undo and of the clip object that sounds is what is needed. Not run in game.

**LP3 fifth fix: leaving the film with a held loop.** A looping clip that was paused and then left (the editor closed) played for a few seconds. The game resumes every held sound when a screen closes (as after a pause menu), which resumed the held source, and it went on until the guard that cuts a sound nobody asks for (one second) finished it. Now a held sound is also **silent** (volume 0, restored on resume), is **held again on every tick** while it is paused (`applyPause` only pauses a source that is playing), and when the guard says nobody asks for it any more it is **stopped** (`stop`) and not only marked done. Not run in game.

## 42. Offset of a sound clip ✅ (compiled; not run in game)

The `offset` of the sound clip (ticks of its file already played at the start of the clip, section 41) is now a field of the editor, **Offset**, with the label of the Audio clip's (`bbs.ui.camera.panels.audio.offset`, already in the 22 languages, so no new string). **Positive:** the sound starts that far into its file, by the same phase as joining a clip in the middle. **Negative:** the sound is held back that long inside the clip and starts from the beginning of its file when the clip has gone on for that long (`applyClientSpan` does not start before `relative + offset >= 0`). The offset is part of the signature of a sounding clip, so editing it while it sounds starts the sound again in the new phase. "Extend to the sound duration" counts the offset (`sound length - offset`, so a negative one adds the wait). **Clips of one tick** are not evaluated over their ticks (the sound outlives the clip, and a sound whose clip is not active is stopped): with a positive offset the plain path starts the sound that far into its file; a negative one has no effect there, as there is no room inside the clip to hold it. Not run in game.

**SV2 fix: the empty side panel of the volume keyframes.** `UIKeyframeEditor` always keeps 140 px at the right of its view for the panel of the picked keyframe (value and interpolation), so with none picked that strip is empty. It is the editor's own behaviour, not something the subtitle clip passes on. The new `sidePanelOnDemand()` (off by default, so no other editor changes) gives the view all the width and makes room for the panel only while a keyframe is picked; the sound clip uses it. Not run in game.

**SV2 fix (second): the panel of a picked keyframe goes to the Inspector.** The keyframe editor of the replays is made with `.target(editArea)`, the top offset of the inspector and `focusInspectorTab`, so the panel of a picked key is mounted over the panel of the clip in the area that the layout gives to properties (the side panel or the Inspector tab) and goes away when the key is deselected, which shows the panel of the clip again. The editors that the clips embed (**Edit keyframes**) were made without it, so their panel stayed beside the view. `IUIClipsDelegate` now has `getInspectorTarget`, `getInspectorTopOffset` and `focusInspector` (implemented by `UIClipsPanel` from the film panel), and `UIClip.inspect` applies them; it is used by the sound clip, the camera clips with that button (subtitle, image, boss bar, hotbar, curve, effects, keyframe, remapper, tracker, video) and the envelope editor. With no area (no film panel) the editor keeps its old side strip (`sidePanelOnDemand` for the sound clip). Not run in game.

**SV2 fix (third): the two panels at once.** The panel of a picked keyframe was mounted over the panel of the clip, but the replay editor has nothing under it and here the panel of the clip went on drawing and taking clicks. Now the clip's panel is **hidden while the keyframe's one is mounted** and shown again when it is taken away: `UIKeyframeEditor.unmountListener` (new; called when the side panel is cleared, another key is picked, or the editor leaves its parent) and the existing `mountListener` call `IUIClipsDelegate.setInspectorBaseVisible` (implemented by `UIClipsPanel` on its current panel), from `UIClip.inspect`. Not run in game.

**SV2 fix (fourth): opening an embedded keyframe view starts with nothing picked.** Going back into the view showed the keys picked before but with no panel (the panel of a key is only mounted when a key is picked). Most clips already reset the view and clear the selection in the button that opens it (as `openKeyframeEmbed` and the envelope editor do); the sound, subtitle, boss bar and hotbar clips only embedded the view. They now use `UIClip.embedKeyframes`, which embeds, resets the view and clears the selection. The restore that an undo does (it brings back the embedded view as it was) is left as it was. Not run in game.

**LP3 sixth fix: undo of duplicated sound clips.** After duplicating clips of a cart and undoing down to one, several sounds went on until the film dashboard was closed. `Replay.getEventClips` keeps an index of the clips of the actions (`pointActions`, `rangedActions`) that it rebuilt only when `actionRevision` changed, which the notifications of an edit bump; an undo or a redo puts the values back without notifying, so the index kept the clips that the undo had taken out and the film went on playing them (and `releaseOutside`, which compares with that same list, saw them as active). The index now also remembers the clips it was made from and the tick and duration of each, and is rebuilt when the actions are not the same objects at the same times (`Replay.indexIsCurrent`, a pass over the clips of one replay each tick). Not run in game.

## 43. Sound origin as an offset from the form ✅ (compiled; not run in game)

The position of a sound clip is the **Sound origin** (it said "Item position"). With **Follows the form** the position used to be ignored (the sound went to the form). New value `origin_offset` (off when the data has none, so what was recorded with an absolute place keeps its sound at the form): when it is on **and** the clip follows, the position is an **offset from the form**, in blocks, in world axes (it does not turn with the form). `FollowingSoundInstance` adds it to the place of the entity each tick; `ClientSoundBridge.follow` takes x, y, z as the offset when the sound `moves`; the server (actor replays) plays at the actor plus the offset. `shift` (moving a film) leaves an offset as it is. **Where it is turned on:** the follow toggle of the editor sets `origin_offset` to the toggle and, when turning it on, the position to nothing (turning it off leaves the place as it was); the capture writes follow clips (the cart's rolling) as `origin_offset` with a position of nothing; the offset is part of the signature of a sounding clip. The tooltip of the follow toggle says it (22 languages; `sound.origin` for the section name). **Limit:** a film recorded before has `follow` without `origin_offset`: its position is still ignored, until the toggle is turned off and on. Not run in game.

**43 corrected: the offset has a value of its own.** In game, changing the offset and turning "Follows the form" off and on lost it (turning it on set the position to nothing, and the same field held a place and an offset). `origin_offset` is gone. The clip has **`follow_offset`** (a point, nothing when the data has none) next to `position`: the position is the place of a sound that does not follow, `follow_offset` is where a sound that follows is from the form, and each keeps its value when the toggle changes. The fields of the editor edit the one that applies and are filled again when the toggle changes. The sound, the server and the signature use it; the capture writes the place as before. A film recorded before plays as it did (no `follow_offset`: the sound is at the form); data written by the first version of this (with `origin_offset`) loses nothing but that flag. Not run in game.

## 44. PS16 series: a trail that the capture cut is one emitter again (PS16 to PS19 done in code and docs; the checklist of section 51 is to be walked in game)

**Asked after a recording of a minecart on a small circuit** with a command block that ran `/particle` for clouds above it. The Particle group came out with **4 emitters** of the cloud: two with no moving offset and two with an animated offset, where the first stopped and the second began just as the cart took a curve on a slope. The packet is the same, one source, and nothing moved more than 0.4 blocks a tick, so the step limits of `PacketEmitterMerger` (`STEP_PER_TICK`, `STEP_LIMIT`) are **not** the likely cause. Most likely a rule of the **rhythm** (`fit`: the gap to the last packet is the interval give or take the jitter) or the **exact equality** of the packet (count, offset, speed) failed once, and a failure there starts an emitter of its own wherever the source is. This is **a hypothesis, not measured**: PS16 measures it.

What the author saw in the two emitters that were one trail:

- The first one's `enabled` track goes to false and the second one's goes to true **one tick later**, not at the same tick.
- The last row of offset keys of the first and the first row of the second are **at the same tick** (the same column).
- The offset keys do not match in number between the two, but the **decimals** of the values coincide although the origins differ.

### 44.1 Decisions

| # | Decision |
|---|---|
| D-PS34 | **A pass after the take, over the finished emitters** (a join pass), not a looser rule inside `commit`. The tracking keeps its strict rule of "when in doubt, it is not merged"; the pass joins only what several independent signs confirm. The strict rules stay for several sources (a tornado). |
| D-PS35 | **Where a join is considered.** Two emitters A and B of the **same particle kind** (`kindKey`, the same copies) where B starts at or just after the end of A: the relay of ticks is **A.last to B.start within 1 tick** (the author saw one tick of gap in `enabled`). Emitters that are sisters of one packet split by `MAX_COUNT` (they share their ticks on purpose) are never candidates. |
| D-PS36 | **The signs, strongest first.** (1) The relay of ticks (D-PS35). (2) The **last key of A and the first key of B are at the same tick**, so the joined path has no hole. (3) The **world places** (origin plus offset) are near at the relay, within a distance taken from the speed the trail had, not a fixed radius. (4) The **decimals** of the offsets coincide on every axis within a small margin; the number of keys does **not** have to match. The decimals are a confirmation and a tie-break, **never the only condition**: an origin at whole blocks makes them coincide always. |
| D-PS37 | **One candidate or a clear winner.** With a single trail of that kind active, the relay of ticks plus the nearness of places is enough. With several candidates, only the one that passes the decimals test and is clearly nearer (as `AMBIGUITY`) is joined; otherwise nothing is joined. |
| D-PS38 | **What a join does.** The path of A goes on with the places of B (one emitter, one continuous `enabled`), so the one tick of gap in `enabled` disappears: a cart that goes on rolling must not switch its clouds off for a tick. Particles are never lost: the packets are the same, only the emitter that holds them is. |
| D-PS39 | **One-shots on the trail are absorbed.** The no-path emitters left on the route of a trail (the "empty" ones of the recording) are taken into it as points of its path when they sit at its places and ticks; the ones that do not stay as they are for the pool. |
| D-PS40 | **Measure before tuning.** No margin (ticks, distance, decimals) is fixed before PS16 prints the reason of each cut on the author's recording of the cart; the numbers come from that data. |

### 44.2 Phases (one per request)

1. **PS16 ✅ (section 45):** diagnostic, no change of behaviour. For each emitter of a take, why it was made (gap in ticks, copies or packet different, step too long, ambiguous) and, against the previous emitter of the same kind, the gap in ticks, the distance of the world places and the difference of the decimals per axis. Printed in the log of the take; a check of the pure part.
2. **PS17 ✅ (section 46):** the join pass for **one trail** (D-PS34, D-PS35, D-PS36 signs 1 to 3, D-PS38), with the margins measured in PS16.
3. **PS18 ✅ (section 47):** the decimals test for several candidates, the absorption of one-shots (D-PS36 sign 4, D-PS37, D-PS39).
4. **PS19 ✅ (section 51):** closure: README row, notes, checklist in game (the cart circuit forward and backward, a tornado that must **not** join, a command block with two separate clouds).

Pure Java in `film/capture` next to `PacketEmitterMerger` (no `net.minecraft.*`); whether the pass works on `PacketEmitterMerger.Emitter` before they become group entries or on the entries after is decided in PS16 after reading `ParticleGroupStreams` and `ParticleEffectsCaptureWriter`, and written here before PS17.

### 44.3 Limits and risks

- **The decimals may say nothing** when the origins are whole blocks; hence D-PS36 and D-PS37.
- **Two real trails that hand over** (one cloud ends, another of the same kind begins where it stopped) look like a cut trail. With one source they are the same emitter anyway; with several, D-PS37 keeps them apart when it is not clear.
- **The cause is not proven.** If PS16 shows the cut was a changed count or offset of the command and not a timing failure, the signs of D-PS36 still apply, but the margins of the ticks change.

## 45. PS16 implementation notes ✅ (compiled; checked with a scratch probe, not run in game)

**No behaviour changes.** The take is merged and written exactly as before; PS16 only **writes to the game log** (`latest.log`, lines starting `[particle capture]`) when a take ends.

- **`PacketEmitterMerger.Cut` and `Reason`** (pure): each time a packet starts an emitter while another one of the same particle (with its arguments) is the last that got a packet, the merger keeps why the packet did not go on from it: `PACKET` (count, offsets or speed differ; the text says which), `SAME_TICK`, `STALE`, `RHYTHM` (the gap is not the rhythm of the emitter, or the copies differ), `STEP` (farther than a packet may move in that gap) or `AMBIGUOUS` (it could go on, but several sources made the match unclear). Each cut has the tick, the end tick of the previous emitter, the gap, its rhythm and packet count, the distance to its last place and how many sources of the kind there were in the tick. `cuts()` lists them (cap 512; `drop` and `clear` forget them). It is told by `lastOfKind`, the emitter of each particle that got a packet last, updated in `grow` and where an emitter is made.
- **`EmitterJoinReport`** (pure, `film/capture`): over the finished emitters of the groups, for each one the emitter of the same particle that ended just before it started (its last packet from 1 tick after the start to 8 ticks before): the gap in ticks, the blocks moved on each axis between its last place and the first place of the next, and the distance of the **decimals** of the two places on each axis (0 the same, 0.5 the most apart). Lines are capped at 400.
- **`PacketParticleSorter.cuts()`** and **`PacketParticleCapture.logJoins`** (client) write the lines. Only the main merger is read: the effects that stopped being merged on the way and were merged again at the end (`again` in `plan()`) are not in the cuts, but their emitters are in the links.

**Probe (scratch, not committed):** one source of 3 clouds a tick moving 0.4 blocks a tick, with 4 ticks without packets in the middle, and a last packet with another count. It makes 3 emitters: the lag is a `RHYTHM` cut (`gap=5` against `interval=1`, distance 2.0, far under the step limit) and the change of count is a `PACKET` cut (`count 3->4`). So a gap of lag of more than a few ticks is enough to cut a trail, which fits the hypothesis of 44; **whether it is what cut the author's cart is not known until the take is read in the log.**

**What the author does next:** record the cart circuit again (or any trail that gets cut), end the take, and send the `[particle capture]` lines. With the reasons, the gaps and the decimals of the real cut, PS17 fixes its margins (D-PS40). The `enabled` hole of one tick and the shared tick of the last and first offset keys are **not** measured here (they come from the thinned path at writing time); if the log is not enough to decide, PS17 starts by adding them.

**Decimals, to keep in mind:** the offsets of the keys are relative to the whole block of the first packet of the replay, the same for all the emitters of a group. Two emitters that describe one trail therefore share decimals **only** if the cart's place does; on a straight rail the cross axis keeps one decimal for the whole run, so equal decimals can come from the rail and not from the trail. That is why D-PS36 keeps them as a confirmation only.

**PS16 result in game (author, two takes of the cart circuit):** in both takes the clouds stayed **one emitter**; no cut happened, so the split of the first recording was **not reproduced** and its cause is still unknown (the hypothesis of lag or a changed packet is neither confirmed nor ruled out). Consequence for the series: D-PS40 (measure before tuning) has no real cut to measure yet, so PS17 and PS18 are **defensive**: they only join what several signs confirm, and the margins are those of D-PS35 to D-PS37 until a real cut shows up in the `[particle capture]` log. The author keeps the log on for later takes; a cut that appears is read there before the margins are touched.

## 46. PS17 implementation notes ✅ (compiled; checked with a scratch probe, not run in game)

**Where the pass lives (the question left open in 44.2):** it works on the **finished `PacketEmitterMerger.Emitter`s, before they are clustered and written** (`PacketParticleSorter.plan()`, right after the emitters of the take and of the effects merged again are put together). So the writer, the pool, the clusters and the heavy test see the joined emitters; nothing in `ParticleGroupStreams` or `ParticleEffectsCaptureWriter` changes. The Convert action of a stream (`ParticleStreamBridge`) does **not** run it yet.

**`EmitterJoin`** (pure, `film/capture`): for each emitter A with at least 2 packets and each emitter B, they are joined when **all** hold:

1. The same packet (the same values but the place) and the same copies.
2. **Relay of ticks:** B starts after A's last packet; the gap is a whole number of A's intervals, give or take 1 tick (`JITTER`), with at most `MAX_FILL` = 4 packets missing between them (so up to 4 ticks of lag are bridged). B's own rhythm, when it has one, equals A's.
3. **Near places:** the distance from A's last place to B's first is at most the steps taken times twice A's mean step (at least 0.5 blocks a step), capped at 16 blocks.
4. **Nobody else:** no other emitter of the same particle (with its arguments) was alive between A's first and B's last tick. This is what keeps a tornado, or two separate clouds, from being joined, and it is the single-trail rule of D-PS37.

A join is one emitter with A's start and rhythm and the places of A, the **drawn** places of the packets that never came (a straight line between the two) and the places of B; its ticks stay on A's rhythm, so the hole in `enabled` is gone (D-PS38). Chains join (A+B, then AB+C). Each join writes a `join ...` line in the log with the ticks, the missing packets and the distance. The signs of D-PS36 not used yet: the shared tick of the offset keys (a thing of the written path, not of the emitters) and the decimals (PS18).

**Added particles:** the packets drawn for the missing ticks **add** particles that the take did not read (at most 4 for a join). They are what the trail would have given had the packets not been lost; it is the one place where the take gives more than it read, and it is said here on purpose.

**Probe (scratch):** a cart cloud with 4 ticks of lag is **one emitter** of 60 packets (4 drawn); with 8 ticks of lag, with a changed count, or with a second cloud alive in the middle, nothing is joined.

**Limits:**

- The single-trail rule also stops a join when **any** emitter of that particle is alive in between, including the one-shots that the capture left on the trail (the "empty" emitters of the author's first recording). Those are the case of PS18 (D-PS39), so the first recording may still not be fixed by PS17 alone.
- `MAX_FILL`, `MIN_STEP`, `STEP_FACTOR` and `STEP_LIMIT` are **not measured** on a real cut (the author's two takes did not cut); they are the first values written.

## 47. PS18 implementation notes ✅ (compiled; checked with a scratch probe, not run in game)

`EmitterJoin` (section 46) gets the two things PS18 asked for. Same file, same place in the pipeline; the join lines of the log now say `fromOneShots` and `aliveOthers`.

- **One-shots on the trail (D-PS39), without losing a particle.** A one-shot emitter of the **same packet and copies** that sits **in the hole** between two emitters, on a slot of the rhythm (give or take a tick) and near the line between them (as near as the trail's own step), is a *filler*: it takes the place of the packet that would have been drawn, with its real place, and it leaves the list of emitters. Its particles are the ones that the join needed, so the count never goes down and the drawn packets are fewer. A one-shot that sits on a tick the trail already has a packet in is **not** absorbed: that would drop a particle, so it stays an emitter of its own. (In a chain the pass also joins such a one-shot as a "second" emitter of one packet; the result is the same trail.)
- **Other emitters alive (D-PS36 sign 4, D-PS37).** PS17 refused any join with another emitter of the particle alive in between. Now the pair is still a candidate and is joined only when **all** hold: (1) the decimals of A's last place and B's first place differ by at most `DECIMAL_TOLERANCE` (0.05 block, circular) on every axis; (2) A has no other candidate B and B no other candidate A that is nearer than `AMBIGUITY` (1.5) times the distance of the pair; (3) every other emitter alive is at least 1.5 times farther from the relay than the pair is from each other. Otherwise nothing is joined.
- **Probe (scratch), a cart cloud cut by 4 ticks of lag:** with one-shots in the hole, one emitter; with a second trail alive and far, joined; two trails cut at the same time and far apart, each joined with its own continuation; two trails 1 block apart, **nothing joined**; decimals of the relay off by 0.3, nothing joined.

**Limits:**

- **The decimals are weaker than they look.** A relay whose displacement is a whole number of blocks has equal decimals by itself, and on a straight rail the cross axis keeps one decimal for the whole run. So the test confirms and rejects some cases, it does not prove a trail. `DECIMAL_TOLERANCE` and `AMBIGUITY` are not measured on a real cut.
- With other emitters alive the decimals are **required**, so a real continuation whose gap moved a non-whole number of blocks stays two emitters when something else of that particle is alive: the safe side.
- The Convert action of a stream still does not run the join.

## 48. PS16b: the diagnostic reads every open path, and what the log of two minecarts said ✅ (compiled; checked with a scratch probe, not run in game)

**What the log of two minecarts that collided and were pushed said (author, 10 emitters where 2 were expected):** all the cuts had `sources=2`; no `join` line, so PS17 and PS18 joined nothing. The reasons (`SAME_TICK`, `STEP`, distances of 3.6 to 4.2 blocks) were **not the real ones**: the PS16 cut compared the new packet with the emitter that got a packet last, and with two carts that is the *other cart's* emitter (the distance was the separation of the carts). Also, the decimals of two different carts coincided (a distance of `(2, 0, -3)` with decimals `(0, 0, 0)`) because rails fix the decimals of the place: **the decimals say nothing about which trail is which on rails**, which is what the author saw at the cut of the keys. The one visible relay (gap of 5 ticks, 3.7 blocks, 0.75 blocks a tick) had decimals of 0.24 and 0.46 and would have been refused by the decimals test of PS18 anyway.

**What changed (log only, no change of behaviour):**

- **`PacketEmitterMerger.Cut`** now holds **every open path of the packet** (the nearest four), each as a `Candidate`: the tick of its last packet, the gap, its rhythm, its packets, its copies, the distance, the most the packet might have moved, and a verdict (`FITS`, or `TAKEN` by a packet of the same tick, `COPIES`, `RHYTHM`, `FIRST_GAP`, `STEP`). The reason of the cut is the verdict of the nearest path, or `AMBIGUOUS` when some path fits and the match was still not clear; `NO_PATH` when there was none (and `PACKET` with what differs when the packet changed).
- **`EmitterJoinReport`** lists **every emitter** of the take (start, last, rhythm, packets, first and last place), and for each emitter up to three that ended just before it started, with the gap, the distance, the **prediction error** (how far the next one is from where the previous one would be going on at its last step: a better sign than the decimals), the decimals, and the **verdict of the join** (`EmitterJoin.verdict`: which rule stops the pair, or `joinable`).
- The log is still capped at 400 lines; the emitters come first, then the cuts, then the links, then the `join` lines.

**Next:** the author records the two carts again; with the reasons of each cut and the prediction errors of the links, a join for several sources (matching by continuity of the movement, among all ends and starts at once) is designed from that data and written here before it is built.

## 49. PS16c: two sources taken for late packets of one (`chain`) ✅ (compiled; checked with a scratch probe, not run in game)

**What the second log of two minecarts said (16 emitters).** Every cut was `RHYTHM` against old paths (gaps of 23 to 181 ticks) while the path that was alive was `TAKEN` by the other packet of the tick. The emitters overlapped in time two by two, and a path that had been alive had **more packets than ticks** (88 packets, last tick 50; 77 packets at tick 39). That is the signature of `PacketEmitterMerger.chain`, which treats several packets of one kind at different places in one tick as packets that were due in earlier ticks and came late, and puts them all in the **same** emitter one after the other. Its test was `|ticks since the emitter's last packet - packets in this tick| <= 2`, so with an emitter that got a packet last tick (1 tick) and two minecarts (2 packets) it passed, whenever the two were within 4 blocks of each other (`STEP_PER_TICK`). The two carts then fed one emitter that zigzags between them (two occurrences a tick, re-timed to one a tick), the emitter of the other cart was left alone and went quiet, and when the carts went more than 4 blocks apart the chain stopped, one packet went on and the other started a new emitter. Each approach and each parting left an emitter behind: 16 for two carts.

**Fix.** Late packets are never more than the ticks that went by since the emitter's last packet. The test is now `ticks since the last packet - packets in this tick` between 0 and 2 (`JITTER` twice): with one more packet than ticks, the extra is another source and `chain` is not used. Nothing else changed.

**Probe (scratch):** two clouds 2 blocks apart, then 4.3, then 2 again, one packet each per tick: before, 5 emitters with 78 packets for 39 ticks; now the packets match the ticks and each cart has its own emitter, with a split at each jump of the separation (the probe jumps the separation by 2.3 blocks in one tick, which a cart does not; the join pass of PS17 and PS18 is what joins what is left). **Not run in game**: the log of the same take again shows if it is two emitters, or what is left.

**Why PS17 and PS18 joined nothing in that log:** the emitters overlapped in time (the zigzag emitter was alive all the while), so the pairs were not a relay.

**A reading note for the log:** `last=` in a cut's open path is the tick of its last packet; the `last=` of the emitter list is `start + (packets - 1) * every`. They differ when a path has more packets than ticks, which is how this was found.

## 50. PS16d: the match among several sources goes from the nearest pair on ✅ (compiled; `check_particle_emission` passes; checked with a scratch probe, not run in game)

**What the third log of two minecarts said (8 emitters, after the fix of section 49):** the two long emitters of the carts were whole until the carts hit each other (ticks 122 to 143), and there the take broke into a few small emitters (8 and 14 packets, three single packets) before two long ones went on to the end. Every cut there was `AMBIGUOUS`: a path that fit existed, but `match` refused it. Two reasons: (1) it took a pair only when each was the **nearest of the other** and the second nearest was 1.5 times farther, so when the nearest path of a packet preferred another packet that was already taken by a third path, the packet had no match at all even with a free path at 0.47 blocks; (2) once an extra emitter was born, **three paths for two carts** at 0.3 to 0.4 blocks of each other were always "in doubt", so each new tick bred another. The decimals again said nothing (every verdict of the join was "the decimals differ" or "overlap in time").

**Fix (`PacketEmitterMerger.match`).** The pairs of packet and path that fit are taken **from the nearest on**, so a path that its first choice left is given to the next free packet. A pair is refused as ambiguous only when another path or packet that is **still free** is within 1.5 times its distance **and farther than `SWAP_RADIUS` (0.5 block)**: two carts that touch are at the same place for all that matters, either match is right and the path goes on. With one place of the kind in the tick nothing changes (one packet, one path).

**Probe (scratch):** two clouds that bounce between the ends of 4 blocks of rail and bump each other (swap speeds when within 0.6 blocks) for 400 ticks: **2 emitters of 400 packets**; before this change the same run gave one emitter that held two carts (798 packets for 400 ticks) and two single-packet emitters. `check_particle_emission` (the cases of the tornado and the rhythm of one source) passes. **Not run in game**; the log of the same take again says whether the carts' two emitters stay whole through the collision.

**Limits:** `SWAP_RADIUS` is not measured. Many points that stay within half a block of each other (a dense cloud with a rhythm) may now follow a path where before they were left as one-shots; it is the same rule as for the carts, and the first four packets still have to confirm the link (`CONFIRM`). The decimals test of PS18 is left as it is; the author's logs show that on rails it says nothing, so with several emitters alive the joins of PS18 are rare.

## 51. PS19 closure ✅ (documents only)

**What the series did, in the order it happened.** PS16 wrote to the log why a trail was cut; the first real cut it found was not the one of the first recording (two takes of one cart did not cut), but two minecarts did: PS16b listed every open path and every emitter, PS16c stopped `chain` from taking two sources for late packets of one (section 49), and PS16d made the match among several sources go from the nearest pair on (section 50). The two-cart take now gives **2 emitters of 985 packets** and no cut but the birth of the second at tick 0. PS17 and PS18 (`EmitterJoin`, sections 46 and 47) stayed as a **safety net** for a trail cut by lag, with its limits written: the decimals are of little use on rails (sections 47 and 48), and the margins are not measured on a real cut.

**Left for the author: checklist to walk in game**

1. One minecart on a small circuit, forward and back, with a looped command block: **one** emitter of clouds, with its offset animated and `enabled` on all the while.
2. Two minecarts that collide and change direction many times, pushed now and then: **two** emitters, each of the whole take, as the last log showed before the diagnostics were removed (section 52).
3. Lag on a looped command (a game under load, a burst of lag in the middle): if the trail is cut, it has to be one emitter again with no hole in `enabled`; if it is not, bring the diagnostics back (section 52) to see which rule stopped it. **This is the one that has not happened yet**; the margins of section 46 are tuned on it.
4. A tornado or a ring of a plugin (many points a tick): still a stream or many paths as before (D-PS18); **no** emitters joined into a false trail. The check `check_particle_emission` covers it in code.
5. A command block with two separate clouds of the same particle far apart: two emitters, no join.
6. A group made before this series is read as it was; nothing is migrated (D-PS21).

**Open and not decided:** a join for several sources by continuity of the movement (the prediction error of the log) was designed on paper only and is not needed by the takes tried; an action to merge the emitters of a group that already exists, working on keyframes, is left as an idea (the Convert action of a stream does not run the join either). The closing question of each is whether a real take needs it: they are built from a log that shows it.

## 52. The diagnostics are removed; the tag `particle-trail-diagnostics`

The `[particle capture]` lines of `latest.log` (the emitters of a take, each cut with the open paths and why each did not take the packet, the links between emitters with the prediction error, the `join` lines and the verdict of each pair) were temporary, to find the causes of sections 49 and 50. They are **removed** from the code: `EmitterJoinReport`, `PacketEmitterMerger.Cut`, `Candidate`, `Reason`, `noteCut`, `lastOfKind`, `PacketParticleSorter.cuts` and `joinLines`, `PacketParticleCapture.logJoins` and its logger, and `EmitterJoin.verdict` and its text. `EmitterJoin.join` now returns the emitters only. What stays is the behaviour: the join pass (PS17, PS18), the fix of `chain` (section 49) and the match from the nearest pair on (section 50).

**To bring them back:** the git tag **`particle-trail-diagnostics`** is on the last commit that still has them (the one that closes PS19). `git show particle-trail-diagnostics:src/main/java/mchorse/bbs_mod/film/capture/EmitterJoinReport.java` reads the report, and a diff of that tag against `HEAD` over `src/main/java/mchorse/bbs_mod/film/capture` and `src/client/java/mchorse/bbs_mod/film/capture/PacketParticleCapture.java` is the whole removal. The tag is local until it is pushed with `git push origin particle-trail-diagnostics`.

## 53. EM series: merge emitters of a group that already exists (planned, nothing built)

**Asked after section 51 left it open.** A Particle group made before the capture fixes (or edited by hand) can hold one trail cut into two emitters of the same particle. At that point there are no packets, only keys, so the join pass of PS17 and PS18 cannot run. The question was whether to merge "columns of keyframes". The answer of the chat was no for a blind, automatic merge (the thinned path no longer says whether two columns were one trail cut or two sources, and on rails the decimals match between different carts), and **yes** for a merge that **the author chooses** and that **refuses when the keys are ambiguous**. This section is that second form. The series is named EM (emitter merge) so it does not clash with PS16 to PS19.

### 53.1 Decisions

| # | Decision |
|---|---|
| D-EM1 | **A manual action, never automatic.** "Merge emitters" is an action of the options menu of the form editor next to Move or copy (`ParticleGroupActions`). It opens its own window; nothing is merged without the author choosing the two emitters and the stretch of each. |
| D-EM2 | **The window reuses the pick window of Move or copy** (`UIParticleEmitterPickOverlay`: search by number, name or particle, shortcuts, pages) as a variant that picks **exactly two** emitters, A and B, and lists only emitters of the **same particle kind** as the first one picked (same particle, same fixed parameters: rhythm, speed, copies). The variant is a mode of the shared list code, not a copy of the class (DRY). |
| D-EM3 | **A stretch of time for each emitter.** After the two are picked, the window asks for the stretch of A (default: from its first key to its last) and of B (default: its whole range) in ticks. The defaults are the sensible case: the end of A and the start of B. A stretch is chosen with two ticks fields and, if the film timeline allows it, a pick from the cursor; the exact control is decided in EM2. |
| D-EM4 | **The test of ambiguity.** In the chosen stretches, the tracks of A and B **must not have keys that overlap in time**: all keys of A lie before all keys of B, with only the last key of A and the first key of B allowed at the joint (the same tick, or a gap of at most a small number of ticks). A key of either emitter in the middle of the other's stretch means the two are two sources, and the merge is **refused** with the reason. When in doubt, not merged (the rule of the capture). |
| D-EM5 | **The `enabled` tracks are left out of the test.** In a trail that was cut, one goes off where the other comes on, so those keys are not a conflict. They are also **rewritten**: the merged emitter is on over the stretch of A and over the stretch of B, and the off key of A and the on key of B at the relay are removed, so the joint has no flicker of a tick. The case that **is** refused: both emitters on **at the same ticks** in the stretches, because that is two sources. |
| D-EM6 | **The joint is judged by keys, not by distance.** What must match is the type and the fixed parameters (D-EM2). There is **no limit of distance or of time** between the end of A and the start of B when the space between them holds **no key** of either emitter: two emitters far apart in time (or in place) can be merged, and the result simply has no keys across that space. If there **is** a key inside the stretch, at the end of A or at the start of B beyond the one allowed at the joint (D-EM4), or in the space between them, the merge is **refused**, with the reason. The author decides if the jump is wanted; the action only refuses when keys would be ambiguous. |
| D-EM7 | **Nothing is deleted without saying.** A stretch that is shorter than the whole emitter (for example, A is cut short) is accepted only if what is cut off has **no keys**; otherwise it is refused. The preview says what stays, what is joined and what is removed. |
| D-EM8 | **Chains.** The action merges two at a time, and the result can be picked again, so A+B+C is two actions. A "merge all that qualify" in one pass is left out. |
| D-EM9 | **Preview with the verdict.** Before Apply, the window shows the verdict: "can be merged", or the reason (keys overlap in time, a key in the space between them, both on at once, different kind). The same reasons are written in the notification when it is refused, so the action never seems to do nothing. |
| D-EM10 | **One undo step.** Apply is one edit of the group: the merged emitter keeps the id of A, B is removed, and one undo brings both back. |
| D-EM11 | **Equal keys are not a conflict.** Where the end of A and the start of B each hold a key (at the joint, or in the space between them) and the two keys have **exactly the same values** in a track, they are one key and do not refuse the merge: the merged emitter keeps one of them (the one of A, with its tick). The same holds for the keys of A and B that fall on the same tick with equal values. Keys that differ in any value, or differ in the interpolation, stay a conflict (D-EM4, D-EM6). The comparison is per track, so a track can be equal and another not. The preview says which keys were taken as one. |

### 53.2 Phases (one per request)

1. **EM0 ✅ (section 54):** the pure part, in the film code next to `PacketEmitterMerger` (no `net.minecraft.*`): the test of D-EM4 to D-EM7 and D-EM11 over the tracks of two emitters, with the verdict and its reason, and the join of the tracks. A check only if a silent break would be costly (saved data: it is, because it rewrites a group).
2. **EM1 ✅ (section 55):** the action in the options menu and the pick variant for two emitters of the same kind (D-EM1, D-EM2).
3. **EM2 ✅ (section 56):** the stretches and the preview with the verdict (D-EM3, D-EM9), and the apply with one undo step (D-EM10).
4. **EM3 ✅ (section 57):** the strings of the window in every language, the README row and the checklist in game.

### 53.3 Limits and risks

- **Long gaps.** The test does not know whether a long hole between A and B was lag or a real pause, and it does not need to (D-EM6): a hole with no keys is accepted at any length, and a hole with a key is refused. The preview shows the size of the gap and of the jump so the author sees what is being joined.
- **Keys of other tracks.** "All tracks except `enabled`" is a wide rule: a track that is keyed on purpose in both emitters (a size animation that overlaps) will refuse the merge. That is intended; the author can edit the keys and try again.
- **Needs a look at the pick window.** Whether a mode for two emitters fits in `UIParticleEmitterPickOverlay` without a god class (it is about 300 lines already, with a page of rows and shortcuts) is decided in EM1; if it does not, the list part is extracted and both windows use it.
- **Not run in game.** Nothing is built; the checklist is written in EM3.

## 54. EM0 implementation notes ✅ (compiled; checked with a scratch probe, not run in game)

`film/capture/EmitterMerge` (pure Java): `test(a, aFrom, aTo, b, bFrom, bTo)` takes two `Emitter` records (keys by track id, base value of each track, whether `enabled` is on by default) and returns a `Verdict`: the reason (`NONE`, `OVERLAP`, `BOTH_ON`, `INTERLEAVED`, `DIFFERENT_AT_JOINT`, `TRIMMED_KEYS`, `BASE_DIFFERS`), the track and tick that failed, the merged keys per track and how many pairs of equal keys were taken as one. A `Key` carries the tick, the caller's own object (`source`, the keyframe), the `value` and a `signature` (value plus interpolation and handles): equal signatures are the "equal keys" of D-EM11. It has no `net.minecraft.*`, so the adapter of EM1/EM2 builds the records from the channels `emitters/<id>/<value>` and applies the result.

**What it does, track by track.** `enabled` is left out of the conflict test; its off key at the end of A and its on key at the start of B are dropped when they are that pair. Any other track: every key of A must be at or before every key of B; at the same tick the two signatures must be equal (one is kept), otherwise `DIFFERENT_AT_JOINT`. **No gap limit**: a hole of any size with no key is accepted (D-EM6), so the "gap of a few ticks" of D-EM4 turned out not to be needed and is not a constant. Keys outside a stretch refuse the merge (D-EM7). A track keyed on one side only is accepted when the other emitter's base value equals the nearest key (the value it would hold), otherwise `BASE_DIFFERS`. Stretches that overlap are refused as `BOTH_ON` when both emitters are on somewhere in the overlap, else `OVERLAP`.

**Not in EM0 (for the adapter).** The same particle kind and fixed values (D-EM2: `particle`, `arguments`, `burst`, `count`, `frequency`, `shape`, `seed`...). Only what is a track is compared here. The keys of the merged emitter go under the id of A, B is removed, one undo step (D-EM10).

**Probe results:** a hole of one tick with `enabled` off/on at the relay gives the merged offset keys and an `enabled` with the relay keys dropped; equal keys at the joint give one key; different keys at the joint, overlapping stretches with both on, keys outside a stretch and a base that differs are each refused with their reason. No kept check: the probe was scratch.

## 55. EM1 implementation notes ✅ (compiled; not run in game)

**The action.** "Merge emitters" is in the options menu of the group, after Move or copy (`ParticleGroupActions.pickToMerge`). It opens the pick window in its **pair** variant.

**One window, two modes (D-EM2).** `UIParticleEmitterPickOverlay` got a `pair` flag and `openPair(...)`; the list, the search, the pages and the rows are the same code, and the file stays at about 400 lines, so the extraction foreseen in 53.3 was **not** needed. In the pair mode: only two shortcuts (the shown emitter, and none); a single button, **Merge…**, enabled when exactly two are picked; the first emitter picked sets the kind, so the rows of another kind are **disabled**; a third pick takes the place of the first. The callback gets the two in the order of the group.

**The kind** is `ParticleEmitterKind.same` (pure, in `forms/forms/particlegroup`): the particle, its arguments, `burst`, `count`, `frequency` and `shape`, as the values the emitters hold. Places, speed and the rest are not part of it, since keys animate them.

**What it does not do yet.** The button closes the window and nothing else: the stretches, the verdict and the merge are EM2. Two things for EM2 to settle: a track with **no keys on either side** whose base values differ (`EmitterMerge` only checks base values for a track keyed on one side; the places `offset_*` should be left out of that check, the rest compared), and which of the two is A (the earlier one in time).

**Strings:** `bbs.ui.particle_merge.submenu`, `.hint`, `.button`, in `en_us` and `es_es` only; the rest fall back to English (the exception of the translation fallback).

## 56. EM2 implementation notes ✅ (compiled; checked with a scratch probe, not run in game)

**Flow.** Merge… in the pair window opens `UIParticleEmitterMergeOverlay` over it: four trackpads (from and to of each emitter, in ticks, starting as all that each holds), a verdict line that is asked again at every change (green with the count of equal keys, or red with the reason and the track and tick), and the Merge button, enabled only when the verdict is good. Apply closes both windows, shows the merged emitter and says so. The reasons are the seven of `EmitterMerge.Reason`, each with its text.

**The adapter** is `film/capture/ParticleEmitterMerge` (client): `plan` reads the two emitters from the channels `emitters/<id>/<value>` of the replay, puts the earlier one first (by the first tick it holds, then by its `start`), and gives the default stretches; `test` asks `EmitterMerge`; `apply` writes the merged keys into the channel of the first emitter (copies of the keyframes, with their interpolation and handles) and removes the second with `ParticleTransfer.removeEmitter`, all inside `ParticleTransfer.edit`, so it is **one step of the undo of the film** (D-EM10). `edit` and `removeEmitter` went from private to package-private for this.

**Changes to `EmitterMerge` found while building this**
- **The relay is dropped only within `RELAY_GAP` (1 tick).** Further apart, the off key of A and the on key of B stay, so the hole between them stays off. Without this a far gap (D-EM6) would have given particles in the hole.
- **A on where B starts is refused as `BOTH_ON`**, besides the overlap of the stretches: an emitter with no off key keeps giving particles, so it is a second source. Two emitters that are on all the time with nothing to tell them apart are refused for that.
- **Tracks with no keys on either side** are now compared by their base value: if B holds a different one (a place, a size), merging would lose it, so it is `BASE_DIFFERS`.

**Details.** The `start` is not a track: the merged emitter has the start of the first. A later emitter that is on from its start with no key to say so gets an on key at its start in the read (not stored if it is not merged), so it does not stay off in the hole. The merged emitter keeps the id of the first. The rhythm of the second emitter now counts from the start of the first (the same limit as any change of the start).

**Not done / to check in game:** the whole of it; the checklist for EM3 should have a cut trail merged (one tick of relay), two far apart with a hole, two with keys mixed (refused), and an undo that brings both back.

## 57. EM3 closure ✅ (strings, README row, checklist; documents only)

**Strings.** The twelve keys `bbs.ui.particle_merge.*` are in `en_us` and `es_es`; the other languages fall back to English (the translation exception). The Spanish was read for meaning and terms ("keys", "tramo", "fuente", "emisor", as in the rest of the interface) and the placeholders `%s` are in the same order as the English. `tools/organize_lang.py --parity` lists 29 other keys missing that were already missing before this series; none of them is a `particle_merge` key.

**README.** The row of the blueprint in `docs/architecture/README.md` now names EM0 to EM3 (sections 53 to 57) and the checklist of section 57.

**Checklist to walk in game**

1. A group with the two halves of a cut trail (one tick of relay in `enabled`, the last offset key of the first and the first of the second at the same tick or one apart): Merge emitters, pick the two, the verdict is green, merge: **one** emitter with a continuous offset and `enabled` on all along, no flicker at the joint.
2. Two halves far apart in time with no key in the hole: green; after the merge the hole stays **off** (no particles between).
3. Equal keys at the same tick on both sides: green, the count says how many were taken as one.
4. Keys of both mixed in the same stretch, or both emitters on at once: red with the reason and the track and tick; the Merge button is off.
5. A key outside the stretch typed by hand: red `trimmed`; widening the stretch makes it green.
6. Two emitters of different particle: the second row is off in the pick window.
7. After a merge, **undo**: both emitters are back with their own keys, and one redo merges them again.
8. A third pick in the window takes the place of the first; the shown-emitter shortcut picks only that one.
9. A group that is not in a film (the form editor alone): the action says there is no film instead of failing.

**Limits.** The rhythm of the second emitter counts from the start of the first. Merging is two at a time. The merged emitter takes the base values of the first for tracks with no keys, and the merge is refused when the two differ. Nothing here has been run in game.

**Review after EM3 (the logic of the merge).** One fix in `ParticleEmitterMerge`: the on key that the read adds at the start of the later emitter is added **only** when the emitter really is on from its start up to its first `enabled` key: with no key, when its own value is on; with keys, only when the first key is on (a channel holds the value of its first key back to the start). Before, a later emitter whose first key was an off key got an on key it never had. The rest was read and holds: the stretches and the trimmed keys, the equal keys at the joint, the relay within one tick, the base values, and the apply (the keys are copied before the channel is emptied, the first emitter keeps its id and start, the second goes with its channels, one undo step).

## 58. ET series: names and folding groups for the tracks of an emitter (planned, nothing built)

**Asked after EM3.** In the timeline of a Particle group the tracks of an emitter show the raw id (`emitters/emitter_1/offset_x` as the sheet title), unlike the other tracks of the film, and they are a flat list that takes a lot of height. Two changes: a **name** for each track, and **folding sub-groups** (chevrons) that gather similar tracks.

**What was read.** `ParticleEmitterTrackRow` takes the sheets whose id starts with `emitters/` out of the groups the layout made and puts them under one group (`:particle_emitters`) that has the emitter pager. The title of a sheet comes from `UIKeyframeSheet.title(...)`, which for a form property is `Form.getTrackName(id)`: the raw path when the form has no track name, so that is where the raw text comes from. The layout already has the two things needed: `TrackGroup` with `child = true` is a folding sub-group (the NBT data and the effects use it), and a sheet takes its title from a localized key (`TrackPresentation.labelKey`, `L10n.lang(...)`). A **Particle stream has no tracks** (its row is only a header with a summary and the options), so the names and the groups apply to the group form; the stream needs nothing here.

### 58.1 Decisions proposed

| # | Decision |
|---|---|
| D-ET1 | **One table of tracks, in pure Java** (`forms/forms/particlegroup/ParticleEmitterTrackCategory`): for each value id of an emitter, its category and its label key. The values come from `ParticleEmitterEntry`; `start` is not a track. Adding a value to the entry without a row in the table is caught by the table itself (a default category), not by the screen. |
| D-ET2 | **Categories (proposed):** *Emission* (`enabled`, `burst`, `count`, `frequency`, `chance`, `seed`), *Particle* (`particle`, `arguments`), *Area* (`shape`, `radius`, `area_x`, `area_y`, `area_z`), *Offset* (`offset_x`, `offset_y`, `offset_z`), *Motion* (`velocity_x`, `velocity_y`, `velocity_z`, `scatter`). |
| D-ET3 | **Names.** A localized label for each value id (`bbs.ui.forms.editors.particle_group.track.<id>`, for example "Offset X"), set as the title of the sheet in `ParticleEmitterTrackRow` after the sheets are taken. The id of the track does not change, so nothing stored or replayed is touched. |
| D-ET4 | **Sub-groups.** In the emitters group, one `TrackGroup` (child) per category that has a track, in a fixed order, each with its own folded state kept in the `collapsed` map as the other groups do. Only categories with a sheet are shown. The pager and the options stay on the emitters group. |
| D-ET5 | **Open by default**, and the open or folded state of each group is **kept where the film keeps the other groups** (the feature that saves the open and closed groups in the presets of a film), so these groups follow it. ET2 reads that feature first. |
| D-ET6 | **Names (answered).** Under a group named for the category the tracks are named short: *X*, *Y*, *Z* for the axes (offset, area, velocity), which are **not translated**; the other tracks have a localized name. **Colors by category**, a tone of the particles family for each. |

### 58.2 Phases (one per request)

1. **ET0 ✅ (section 59):** the pure table (D-ET1, D-ET2) and the label keys in `en_us` and `es_es`.
2. **ET1 ✅ (section 60):** the names (D-ET3) in the timeline.
3. **ET2 ✅ (section 61):** the sub-groups with their folded state (D-ET4, D-ET5).
4. **ET3 ✅ (section 62):** the same names where the values of an emitter are listed elsewhere (the track list of the replay and the filters, if they show the raw id), the README row and the checklist in game.

### 58.3 Questions before building

1. Are the five categories right, or do you want them split differently (for example `enabled` and `burst` apart as *State*)?
2. Folded by default for all of them, for none, or only the rare ones (Area, Motion)?
3. Should an axis track be named with its axis ("Offset X") or live under a group named "Offset" with the short names "X, Y, Z"?
4. Do you want colors by category, as the other families have, or the particle color for all?

## 59. ET0 implementation notes ✅ (compiled; not run in game)

`ParticleEmitterTrackCategory` (pure Java, in `forms/forms/particlegroup`): the enum of the categories in the order they are listed (*Emission*, *Particle*, *Area*, *Offset*, *Motion*, and *Other* for what the table does not know), the table of values, `of(valueId)` giving the category and the name of a track (`Track(category, key, constant)`: a localized key, or a text that is not translated, as the axes), `knows(valueId)` and `key()` for the name of the category. Every value of `ParticleEmitterEntry` but `start` is in the table (read against the fields of the entry); a value added later without a row would show under *Other* with its id, so it still shows.

**Strings:** `bbs.ui.forms.editors.particle_group.category.*` (six) and `.track.*` (eleven: enabled, burst, count, frequency, chance, seed, particle, arguments, shape, radius, scatter) in `en_us` and `es_es`; the axes have no key. Nothing uses them yet: ET1 (names) and ET2 (groups).

**Open for ET1/ET2:** the *Area* group has *Shape* and *Radius* beside X, Y, Z (the half sizes of the area), and *Motion* has X, Y, Z (the velocity) beside *Scatter*; if X, Y, Z reads as ambiguous in game, the group name is where to say it.

## 60. ET1 implementation notes ✅ (compiled; not run in game)

In `ParticleEmitterTrackRow.add`, each sheet taken for the emitters group gets its title from `ParticleEmitterTrackCategory.of(<last part of the sheet id>)`: the localized name of the track, or, for an axis, **the name of its category and the axis** ("Offset X", "Área Y" in the language of the game). The short "X, Y, Z" of D-ET6 waits for ET2: until the tracks are in groups named for the category, three tracks called "X" in one list would not say which is which. A value that is not in the table shows its id as before. The id of the sheet and of the track do not change, so the keys, the selection and the film files are the same; the filters of the replay read the same title.

## 61. ET2 implementation notes ✅ (compiled; not run in game)

`ParticleEmitterTrackRow.gather` puts the tracks of the emitters group in **one folding sub-group per category that has tracks**, in the order of the enum (*Emission*, *Particle*, *Area*, *Offset*, *Motion*, *Other*). A sub-group is a `TrackGroup` with `child = true` (as the NBT data and the effects are), its id is `:particle_emitters:<category>`, its title the localized name of the category, its color a tone of the particles family by the place of the category (`subcategoryTone`), and the sheets under it take a shade of that color. The tracks are named **short** now: an axis is just *X*, *Y* or *Z* (not translated), the rest by their own name; the "Offset X" of ET1 was only for the flat list.

**Where the fold is kept.** The state of every group is read from the `collapsed` map of the replay and written back by the same walk that remembers the others (`UIKeyframeTrackLayout.remember` goes through the children), and the editor also saves the fold of a `TrackGroup` in the layout settings (`setTrackGroupFolded`), which are the ones a layout preset carries. These ids have no `/` and are not UUIDs, so `portableTrackGroupFolds` keeps them in a preset. Nothing of that was changed: the new groups follow it by being `TrackGroup`s with a stable id. All of them start **open** (D-ET5) unless something was saved.

**Streams** have no tracks, so nothing changes in their row.

**To check in game (goes to the checklist of ET3):** the order and colors of the groups; folding one and reopening the film keeps it; a layout preset made with *Offset* folded gives a folded *Offset* in another film; the pager still goes through the emitters and the groups stay as they were; an emitter with a keyed track shows its keys inside the right group; the header row of a folded group still shows the keys of what is inside, as the other groups do.

## 62. ET3 closure ✅ (compiled; not run in game)

**Other places that list the tracks.** The sheets are named once (ET1, ET2), so the timeline, its search and its pickers read the new title. The one place that still showed the raw name was the list of tracks to hide (the filter of sheets): it is by the **name of the value**, the same for every emitter, so `ParticleEmitterTrackRow.labelFilters` gives it the label "category · track" (for example "Offset · X"), without an emitter in it, and only where no label was set. In the POV tab the labels are the sheet titles as before. A stream has no tracks, and Record event and the capture read the ids, which did not change.

**README.** The row of the blueprint in `docs/architecture/README.md` now names ET0 to ET3 (sections 58 to 62) and the checklist of section 62.

**Checklist to walk in game**

1. A Particle group replay: the emitters group has, inside, the groups *Emission*, *Particle*, *Area*, *Offset*, *Motion* (only the ones with tracks), each with its own color, and the tracks are named (*Count*, *Frequency*, *Seed*, *X*, *Y*, *Z*...), none with its raw id.
2. Language change: the names and the groups follow the language; X, Y and Z stay.
3. Fold *Offset*, close and open the film: it is still folded. Fold it in one film and make a layout preset: another film that applies the preset has *Offset* folded.
4. The pager (emitter 1 / n) changes the emitter and the groups keep their fold.
5. A keyed track (the offset of a captured trail): its keys are inside *Offset*, and the folded header still shows them.
6. The filter of sheets lists "Offset · X" and the like; hiding one hides that value in every emitter, as before.
7. A Particle stream replay: its row is as before.
8. An emitter made before this series is listed the same, only named.

**Limits.** The colors are tones of the particles family by the order of the category, so a new category in the table takes the next tone. The names have only English and Spanish; the others fall back to English.
