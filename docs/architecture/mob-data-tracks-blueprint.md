# Mob data tracks (TrackedData) and look NBT on change — blueprint

Status: **all phases implemented (MD0 to MD9, MD2b, MD2c, MD4b, MD8b and TP); in-game verification pending.**
The phases are in section 13 (the earlier phase lists and questions are history); what to test is section 34.

## 1. Problem statement

The mob capture records a fixed list of tracks (position, rotation, actions, equipment, the vanilla
pose, and the `mob_*` properties of `MobForm`: aggressive, on fire, hurt, baby, sitting, sheared,
charged...). Anything a mob has that is not in that list cannot be recorded or animated: a mule with
or without chest, the variant of a cat, the state of a fox, a mod mob with its own data, and so on.

Two goals:

1. Read the **TrackedData** (the synced data of the entity, `DataTracker`) of a captured mob and
   expose each readable entry as its own animatable track of the mob form.
2. Stop rewriting the look NBT of the form every 20 ticks as a single static value; follow its
   changes at tick precision, and only when they change, ignoring noise (age and similar).

## 2. Facts found in the code (verified)

| Fact | Where |
| --- | --- |
| `MobForm` has a fixed set of values; the sheet builder shows a `mob_*` track only if `MobAnimationRenderScope.supports(entity, name)` says so. | `MobForm.java`, `MobAnimationRenderScope.java:34`, `ReplayChannelSheetBuilder.java:216` |
| Only some `mob_*` values are recorded by the capture (aggressive, fire, death time...). `mob_sheared` exists but nothing writes it. | `MobDeathCapture.java:151`, `MobCaptureRecorder.java` |
| **`mobNBT` is one static value.** Every 20 ticks the recorder does `form.mobNBT.set(nbt)`: the form keeps only the *last* look read, and it is shown for the whole film (a sheep sheared at tick 100 is sheared from tick 0). It is not a timeline. | `MobCaptureRecorder.java:919` |
| `mobNbt` is a `ValueString` (keyframable, string factory), but nothing keyframes it. `MobFormRenderer.ensureEntity()` rebuilds the whole entity whenever the NBT string differs. | `ValueString.java`, `MobFormRenderer.java:269` |
| There is a precedent for **dynamic tracks**: `ValueMaterials` (`materials/<name>/<channel>`) is special-cased in `FormUtils.collectPropertyPaths` and `FormUtils.getProperty`, and `ModelMaterialTracks.prepare` fills it before the sheets are built. | `FormUtils.java:280-370`, `ModelMaterialTracks.java` |
| A channel is created through `FormProperties.getOrCreate(form, key)`, which needs `FormUtils.getProperty(form, key)` to find a value; unknown types are kept as `ValueOpaque`. Playback sets `property.setRuntimeValue(...)` and the renderer reads the form. | `FormProperties.java:59,286` |
| Existing pattern to push a value into an entity data entry for one frame and restore it: the charged creeper through `CreeperAnimationAccessor`. | `MobVisualStateApplier.java:151` |
| MC 1.21.1 (Yarn `1.21.1+build.3`): `DataTracker.entries` is a private array, `getChangedEntries()` is public but returns only entries that differ from their default, `get/set(TrackedData)` are public. A `TrackedData` has an `int id` and a handler, **no name**. | mappings checked in the loom cache |
| In production the game runs with intermediary names, so the Java field names of the `TrackedData` constants (`CHARGED`, `SHEARED`...) are **not available at runtime**. | Fabric Loom setup |

## 3. Proposed approach

### 3.1 Tracks from TrackedData

Pattern: **Reader → Diff → Writer** on capture, **Container → Applier** on playback. Pieces:

**Domain (pure Java, no `net.minecraft.*`)**, package `mchorse.bbs_mod.forms.mobdata`:

- `MobDataKind` — the kinds of value that become tracks: `BOOLEAN`, `INT`, `FLOAT`, `STRING`, plus the
  ones the project already has factories for (item stack, if it fits).
- `MobDataEntry` — descriptor: stable `key`, `kind`, `index` (entry id inside the tracker), optional
  `bit` (a flag inside a byte), `noise` (never recorded).
- `MobDataSchema` — the entries of one entity type (built by the adapter, queried by the domain).
- `MobDataDiff` — compares the last snapshot with the new one and returns only the changes.
- `MobDataNames` — parses the name table (section 3.3) into key lookups.

**Adapter (client)**:

- `DataTrackerEntriesAccessor` — a mixin accessor on `DataTracker.entries` (needed: `getChangedEntries`
  hides the entries at their default, and a value that goes back to its default must be seen).
- `MobDataReader` — reads an entity into a snapshot using the schema (decomposes flag bytes by bit).
- `MobDataCapture` — one step of `MobCaptureRecorder.record`: diff and write with the existing
  `ReplayPropertyWriter.insertBaseline` / `insertIfChanged`, discrete interpolation.
- `MobDataApplier` — writes the runtime values of the form into the render entity's tracker, in the style
  of `MobAnimationRenderScope`.

**Data (main source set, no client classes)**:

- `ValueMobData` — container value of `MobForm` (id `mob_data`), children created on demand
  (`mob_data/<key>`), modelled on `ValueMaterials`. `FormUtils.collectPropertyPaths` and
  `FormUtils.getProperty` get one more case next to the materials one. It serializes with the form, so
  the film, the server copy and co-op keep working.

### 3.2 Track naming — the main risk

Because field names do not exist in production, the keys come from a **name table**, not from reflection
at runtime:

- A dev-only dump (run once per MC version, in the dev environment where Yarn names exist) walks every
  `EntityType`, finds its `TrackedData` constants by reflection and writes a resource
  `assets/bbs/mob_data/names.json`: `entity class → data index → name (+ kind)`.
- A second, curated part of the table decomposes the **bit-flag bytes** (entity flags: on fire, sprinting,
  glowing...; mob flags: aggressive, no AI; tameable: sitting, tamed; horse flags; fox flags...). A raw
  byte as a track is useless to an animator.
- An entry with no name (a mod mob, a new MC version) falls back to `data_<index>_<kind>`, shown but
  marked as unnamed. Film files store the **name**, never the index, so a film survives an index shift
  between versions as long as the name table covers it.
- Entries already covered by a `mob_*` property (aggressive, baby, sitting, sheared, charged, on fire,
  sneaking...) are mapped to that property instead of creating a second track. Noise entries (air
  supply, frozen ticks, pose when it already follows the actions, health) are excluded by the table.

Entry kinds that are not turned into tracks (particles, text components, NBT compounds, optional
positions, handlers from mods we do not know) stay in the NBT.

### 3.3 Look NBT on change

The honest summary of what the code does today (section 2) changes the shape of the request. Options:

- **A — keyframe `mobNbt` (the string) when it changes.** Reads the NBT on a trigger and writes a string
  keyframe with constant interpolation. Problems: each keyframe is the whole NBT (hundreds of bytes to
  a few KB), and `ensureEntity()` rebuilds the entity at every change, which resets the live state of
  the render entity (walk cycle, applied data values, texture caches).
- **B — tracks first, NBT only for what is left (recommended).** With the TrackedData tracks the visual
  state is in small per-property keyframes. The static NBT stays as the base look (taken when the mob is
  first captured). A keyframed NBT is only written when the NBT, **with the covered keys removed**, really
  changed.
- **Trigger, in both cases: not the NBT every tick.** `writeNbt` per mob per tick is the costly part (the
  reason for `LOOK_INTERVAL`). The cheap trigger is the **snapshot diff of the tracker** (a few entries
  compared per tick, the same one the tracks use): the NBT is written only on a tick where some entry
  changed, or at the old 20-tick interval for what the tracker does not hold. The noise list
  (`STRIPPED_KEYS` in `EntityFormCapture`) grows with `Age`, `ForcedAge`, `InLove`, `LoveCause`, `Health`
  and similar, and the string is compared after stripping.

## 4. Phase 0 — impact analysis

1. **Subsystems:** mob capture (`film.capture`), forms data (`MobForm`, `FormUtils`), form rendering
   (`MobFormRenderer`, `MobAnimationRenderScope`), the replay track UI (`ReplayChannelSheetBuilder`),
   localization.
2. **Files:** about 14 new (domain 5, adapter 4, mixin accessor, value container, dump tool, JSON table,
   tests) and about 8 modified (`MobForm`, `FormUtils`, `MobCaptureRecorder`, `MobFormRenderer`,
   `MobAnimationRenderScope` or a new scope, `ReplayChannelSheetBuilder`, `EntityFormCapture`, the lang
   files and mixins JSON). Over the 5-file threshold: architecturally significant, so it is split in phases.
3. **Existing code to extend, not duplicate:** `ReplayPropertyWriter`, `ValueMaterials` (copy the
   pattern, not the class), `MobAnimationRenderScope`, `MobVisualStateApplier` (the creeper accessor
   becomes a case of the generic one), `EntityFormCapture.STRIPPED_KEYS`.
4. **Blast radius:** forms of every mob (the container is empty for a mob that has none); film
   serialization (new optional key, old films load unchanged); co-op/server copy of replays; any code
   that lists the properties of a form (modifiers, converter of 2.2 presets). No render change when the
   container is empty.
5. **Domain vs adapter:** schema, diff, names, kinds: domain. Tracker access, entity writes, mixin,
   recorder step: adapter.

## 5. Phases (one per request; ✅ when landed)

- **MD0 — Spikes** (read-only): count the entries per vanilla type, check what `getChangedEntries` /
  accessor give for a mule, a fox, a cat, a villager; list the handler kinds with no factory. Output: a
  short table in this doc.
- **MD1 — Domain**: kinds, entry descriptors, schema, diff, names parser; pure Java, can be unit-tested.
- **MD2 — Data**: `ValueMobData` in `MobForm`, `FormUtils` paths/`getProperty`, serialization round trip.
- **MD3 — Name table**: dev dump tool, `names.json`, bit-flag table, mapping to the existing `mob_*`.
- **MD4 — Capture**: accessor mixin, reader, recorder step, baseline and thinning of the new channels.
- **MD5 — Playback**: applier on the render entity, reset when the channel is gone, no visible change
  when a mob has no data tracks.
- **MD6 — Track UI**: sheets for `mob_data/*` (group, localized titles, icon, hidden noise, unnamed
  entries marked), `supports` for data tracks.
- **MD7 — NBT on change**: tracker-diff trigger, extended noise list, keyframed NBT only for the rest
  (and only if MD0–MD6 leave something real uncovered).
- **MD8 — Closing**: roadmap rows, the in-game checklist (mule chest toggled mid-take, a sheep sheared,
  a cat with collar, a mod mob), localization parity.

## 6. Risks and trade-offs

- **Names are not available at runtime** (section 3.2): the name table is a maintenance cost per MC
  version, and mod mobs get ugly fallback names.
- **Bit flags** need curated decomposition; a missing entry shows as a raw number.
- **Side effects of writing the tracker** (`onTrackedDataSet` runs: pose changes dimensions, baby changes
  scale, variants refresh). Writing only when the value differs and only on the form's own render entity
  limits it; some mobs may need a refresh call.
- **Film size**: many entries, many keyframes. The diff writes only changes and `simplify()` runs at the
  end of the take, as it does for the other channels.
- **Entity rebuild** on `mobNbt` change (option A) is the strongest argument for option B.
- **Sync with the real game vs `Replace`/`Math` modifiers** that enumerate form properties: they must
  ignore or handle the new container (checked in MD2).
- **Alternative considered:** deriving the tracks from NBT keys (real names, no table, types known) and
  applying by patching the NBT. Rejected as the main path because applying means rebuilding the entity
  each change; it stays as the idea for MD7.

## 7. Relationship to BBS CML 2.2

2.2 has no equivalent: this is new work in 3.0, not a port. Nothing is copied.

## 8. Questions for the developer (Phase 2)

1. **Naming:** accept a generated name table plus `data_<n>` fallback for unknown entries? Or only show
   named entries and keep the rest in the NBT?
2. **Duplicates:** when a TrackedData entry is already a `mob_*` property (aggressive, baby, sitting,
   sheared...), keep only the existing property (recommended) or add the generic track too?
3. **Which entries are tracks:** all named entries, or a curated whitelist per mob first (mule, horse,
   cat, wolf, fox, villager, sheep, axolotl...) and the rest later?
4. **Where in the UI:** the tracks go under the form like the `mob_*` ones, or in their own group
   ("Mob data")?
5. **NBT on change:** go with option B (tracks first, NBT only for what is left, trigger by tracker
   diff), or implement option A as asked, accepting the entity rebuild?
6. **Playback write:** write the data values directly into the render entity, or one frame at a time with
   restore as the creeper does? (Direct is cheaper; restore is safer for shared entities.)
7. **Old films:** is it enough that old films keep their static NBT and get no data tracks, or should
   loading try to convert it?
8. **Mod mobs:** unnamed entries visible by default, or hidden behind a setting?

## 9. Round 2 — answers and research (supersedes parts of sections 3, 5 and 8)

### 9.1 Answers of the developer

1. Look for a way to have real names, or a better alternative → researched in 9.2.
2. A TrackedData already covered by a `mob_*` property keeps only that property (no duplicate).
3. No curated lists: every named entry becomes a track, inside a **collapsible group** of tracks.
4. Playback write mode: no preference, wants a recommendation → 9.5.
5. New idea: replace the single NBT track by a **group of tracks, one per NBT property**, with timeline
   context-menu actions (add key, remove key, keyframes → NBT, NBT → keyframes) → 9.3 and 9.4.

### 9.2 Names: a way exists, and a better alternative

Verified in the Yarn 1.21.1 mappings: there are **210 `TrackedData` fields in the game, all with a Yarn
name** (`SHEARED`, `CHARGED`, `VILLAGER_DATA`...). So the table is small and can be **generated by a script
from the mappings file** (no game run, no per-index curation):

- Key of the table = *intermediary* class + field (`class_xxxx.field_xxxx`), which exists at runtime in
  production. At startup, the mapping resolver of Fabric turns those names into the runtime ones, the
  field is read by reflection and its `TrackedData.id` gives the index. So names do not depend on the
  index and survive a shift of ids.
- Mod mobs: their own classes are not obfuscated, so reflection over their `TrackedData` fields gives the
  real field name with no table at all.
- Remaining problem: **bit-flag bytes** still need a decomposition table, and a data entry has a name but
  no *meaning* for the NBT of the mob.

**Better alternative: name the tracks after the NBT keys instead of the TrackedData fields.** The NBT
already has real names (`Sheared`, `ChestedHorse`, `Sitting`, `CollarColor`...), already has the flag bytes
decomposed into separate keys, and already has a type per key. The TrackedData stays as the cheap
**trigger** (the tracker changed on this tick), not as the source of names. This removes the name table
and the bit-flag table. Open point to verify in MD0: the client `writeNbt` of the entity must reflect the
synced state (the tracker-backed keys do; state that the server never syncs is not on the client at all,
under either approach).

### 9.3 The refactor of the NBT track: is it real, and is it viable?

**The premise is correct.** Today a change of one property rewrites the whole string (`mobNBT.set(nbt)`),
and keyframing it (option A of 3.3) would write the whole NBT in every keyframe. One track per property
writes **only the keys that changed**, each in a small keyframe, which is also what makes the film smaller.

**Viability — checked against the code:**

| Need | What exists | Verdict |
| --- | --- | --- |
| Dynamic channels with no matching form value | `FormProperties.registerChannel(key, factory)` (used for pose-bone channels) and `getOrCreate` already create channels for keys a form does not declare; unknown factories survive as `ValueOpaque`. | **Reuse it.** No new `ValueMobData` container is needed: channels `mob_nbt/<path>` live in `replay.properties`, the form is untouched. (This replaces the container of 3.1.) |
| Value types | `BOOLEAN`, `INTEGER`, `LONG`, `FLOAT`, `DOUBLE`, `STRING` factories exist. No byte/short: they ride on `INTEGER` with the original tag kept in the channel metadata or the key. | **Fine** |
| Nested / complex keys (lists such as `Items`, compounds such as `VillagerData`) | Compounds can be flattened to `a/b`. Lists, arrays and what has no factory stay as **one SNBT string track per key**: still "only that key". | **Fine**, with that rule |
| Collapsible group in the replay timeline | The replay editor already has expandable parent tracks with children (pose bone tabs, state saved per replay) and `UIKeyframeGroup` (chevron) used by the action tracks. | **Reuse**, no new widget |
| Context menu only over that group | `UICurveClip` / `UIEffectsClip` already add items to the keyframes menu using `getDopeSheet().getGroup(mouseY)` / `getSheet(mouseY)`. | **Same pattern** |
| Dialog for "add key" (name + type) | Overlay panels with prompts and pickers exist (`UIPromptOverlayPanel`, the effects picker). | **Fine**, small new overlay |
| Applying the tracks to the mob | `MobFormRenderer.ensureEntity()` builds the entity from `mobNBT`. New step: effective NBT = base `mobNBT` + the values of the channels at this tick; the entity is **only rebuilt/re-read when the effective value changed** (hash of the few runtime values), not every frame. `FormPropertyInterceptors` / a render-side overlay carry the runtime values. | **Viable; the one real risk** (see 9.6) |
| Capture | Tracker-diff trigger → `writeNbt` only on the changed tick → flatten → diff against the previous flat map → `insertBaseline` + `insert` for the changed keys only. | **Viable**, cheaper than today's read every 20 ticks |
| Old films | They keep the static `mobNbt` as the base; no tracks. "NBT → keyframes" (action 4) is also the **migration tool** for them. | Answers question 7 |

### 9.4 The four actions of the timeline menu

Shown only when the right click lands on the NBT group (or one of its tracks). Logic in the domain, UI
as thin adapters (the flatten/unflatten functions are pure Java and testable).

1. **Add NBT key**: opens an overlay with *path* (autocomplete from the keys the mob type writes, by
   running `writeNbt` of a fresh entity) and *type* (boolean, byte, short, int, long, float, double,
   string, SNBT for lists/compounds). Creates the channel with a first keyframe at the playhead holding the
   current value. It is the manual door of what the capture does by itself, so a deleted track can come back.
2. **Remove NBT key**: removes the channel (undoable, as other track deletions). With a track selected it
   acts on that one; with several selected, on all.
3. **Keyframes → NBT**: builds the **full compound at the playhead tick** (base `mobNbt` + every channel
   interpolated there). Output: to the clipboard as SNBT and, as a second button, written into the base
   `mobNbt` of the form. This is the single-listing view that 2.2 had.
4. **NBT → keyframes**: takes an SNBT compound (clipboard, or the base `mobNbt`), flattens it and writes a
   keyframe at the playhead for every key that **differs** from the track's current value; keys with no
   track get a new track with the type of the NBT element. Reports how many keys were created or changed.

### 9.5 Recommendation for playback write mode (question 4)

**Write the data into the render entity directly and only when the effective value changes; do not
apply/restore every frame.** Reasons: the render entity of a form is private to that form (created in
`createEntity`), so nothing else sees the change and nothing must be restored; per-frame
apply-and-restore would run `onTrackedDataSet` side effects (size refresh, pose refresh) twice per frame
for nothing; a changed value happens a handful of times per film. What stays per-frame with restore is
only what the code already does that way (hurt, death time, aggressive, fire...), because those are
animated continuously. When a channel is cleared or the tick moves to before its first keyframe, the
effective NBT falls back to the base, and the entity is re-read once.

### 9.6 Risks of the new idea, honestly

- **Re-reading NBT on a live entity** (`readNbt`) can reset things the form had set (hurt time, death time,
  pose): they are applied after it in the same scope, so the order must be tested (MD0 spike).
- **Position/rotation inside NBT** are stripped today and must stay stripped from the tracks, as must the
  keys that equipment tracks and `mob_*` properties already cover (`HandItems`, `ArmorItems`, `Sheared`...):
  a small **alias table NBT key → existing property** (about a dozen entries) keeps answer 2.
- **Noise keys** (`Age`, `Health`, `InLove`...) are an exclusion list, not a track list; unknown keys of mod
  mobs are tracks by default, which can add noise → the group is collapsed by default and has a setting
  to ignore chosen keys.
- **A key that changes every tick** would write a keyframe per tick: the diff must have a cap (a key that
  changed on more than N consecutive ticks is dropped from that take and reported).
- **Count of tracks**: a villager or a horse can produce 20+ tracks; the collapsed group and the filter of
  the sheets that the editor already has contain it.
- **Clipboard/dialog UI** needs localization in all supported languages (project rule).

### 9.7 Revised phases (replace section 5)

- **MD0 — Spikes**: (a) does the client `writeNbt` reflect each synced state (mule chest, sheep, cat,
  villager, fox); (b) `readNbt` on the render entity: what it resets; (c) cost of the tracker-diff per tick
  with 50 mobs; (d) list of keys per type and which are noise. Result goes into this doc.
- **MD1 — Domain** (pure Java): NBT flatten/unflatten, flat diff, type tags, alias/noise tables, key
  filter. Unit-testable.
- **MD2 — Capture**: accessor mixin for the tracker, tracker-diff trigger, NBT diff → keyframes of
  `mob_nbt/<path>`, baseline, cap for noisy keys; `STRIPPED_KEYS` moves to the domain table.
- **MD3 — Playback**: effective NBT from base + channels, re-read only on change, reset on clear.
- **MD4 — Track UI**: the collapsible NBT group in the replay editor (state saved per replay), titles,
  icon, hidden/ignored keys.
- **MD5 — Menu actions 2 and 3** (remove key, keyframes → NBT): the ones with no dialog.
- **MD6 — Menu actions 1 and 4** (add key with its overlay, NBT → keyframes) and the migration of old films.
- **MD7 — Closing**: localization parity in all languages, roadmap rows, in-game checklist (mule chest
  toggled mid-take, a sheep sheared, a cat with collar, a villager changing profession, a mod mob).

The TrackedData-direct path of sections 3.1 and 3.2 (name table from the mappings) stays documented as
the **fallback** if MD0 shows that the NBT of the client entity does not hold enough.

### 9.8 Questions left (Phase 2, round 2)

1. Source of the tracks: **NBT keys with the tracker as trigger** (recommended) or TrackedData fields with
   the generated name table?
2. The output of "Keyframes → NBT": clipboard only, clipboard plus a button that writes into the base
   `mobNbt`, or only the base `mobNbt`?
3. A key that changes every tick: drop it from the take with a notice (recommended), or record it anyway?
4. Should "Add NBT key" offer autocomplete of the keys of that mob type?
5. Mod mobs: all their unknown keys become tracks (collapsed group) or only the ones a setting allows?

## 10. Round 3 — closed decisions, research and the excluded-keys design

### 10.1 Closed (developer, round 2 answers)

- Tracks are named after the **NBT keys**; the tracker (`TrackedData`) is only the change trigger.
- "Keyframes → NBT" **copies to the clipboard only** (no write into the base `mobNbt`).
- A key that changes every tick **is recorded anyway** (no cap, no drop). The defence is the excluded list (10.4).
- Every key detected on a mob form becomes a track in the collapsible NBT group of that form, unless it is excluded.
- The user can **create keys that the mob does not have** (custom keys, for example of a texture pack) and animate them.
- Autocomplete and a listing of existing/possible keys: researched, viable (10.5).

### 10.2 Mod entities whose visual state lives only in a `TrackedData`

The worry is correct to ask, and the honest answer has two sides:

- **Capture side, usually fine.** The state of a mod mob that must survive a save/reload is written by its
  own `writeNbt`, so a chest on the side of a war turtle is normally an NBT key too (and the tracker
  changes at the same tick, which triggers the read). It shows as a track with no extra work.
- **Playback side, fine when the mod reads it back.** Adding or animating the track makes the form re-read
  the effective NBT with `readNbt`; the mod's own reader calls its setters, and those update the tracker and
  the model. This is the same path the game uses to load the entity, so it works for anything the mod
  persists.
- **The gap:** a visual state kept *only* in a tracker entry (not saved, or derived from other logic) has no
  NBT key. The capture would see "the tracker changed, the NBT did not". For that case the design keeps a
  **fallback: direct data tracks** (`mob_nbt/@data/<name>`, name by reflection of the field, which is real
  for mod classes). It is an **optional phase (MD8)**, built only if MD0 finds such cases in real mods.
- A custom key typed by hand reaches the entity only if the mob's reader reads it.

### 10.3 Custom keys of texture packs

Technically, a track `mob_nbt/<any key>` with a typed value is storable and animatable. What it **does**
depends on who reads it: `Entity.readNbt` ignores keys it does not know and the entity does not keep them.
Nothing in this project exposes the NBT of a mob form to a texture pack today, so for such keys to have
effect, a *consumer* is needed (for example a BBS-side lookup used by texture selection, or a mod that
reads them). That is a separate feature; this blueprint only guarantees the keys are stored, animated and
copied. Open question 10.8-c.

### 10.4 Excluded NBT keys

- **Two lists, not one.**
  - *Always stripped* (not editable): what would break the render or duplicate other systems — `Pos`,
    `Motion`, `Rotation`, `UUID`, `Brain`, `Attributes`, `Passengers`, `ActiveEffects`, the equipment lists
    (`HandItems`, `ArmorItems`...), and the keys with an existing `mob_*` property (alias table).
  - *Excluded by default* (editable): the keys that change all the time and mean nothing visually, for
    example `Age`, `ForcedAge`, `InLove`, `LoveCause`, `Health`, `FallDistance`, `PortalCooldown`. The exact
    list is fixed in MD0 by recording a few vanilla mobs.
- **Where it lives:** a list of strings in `ValueMobCaptureConditions` (saved with the recording
  preferences, as the other choices of the overlay), copied into `MobCaptureSetup` at the start of a take.
  A new replay captured from then on starts with that list applied: nothing of it is written for those keys.
- **The new option of the overlay** ("Excluded NBT keys", next to sounds / ropes / orbs): a button that
  opens an overlay with the list, **add** (typed or picked from the key listing), **remove**, and **restore
  defaults**. Removing a default key from the list records it in the next takes.
- Optional, if wanted: at the end of a take, a notice with the keys that changed on many consecutive ticks
  and a button that adds them to the list (keeps the "record anyway" rule, and lets the user learn the noisy
  ones of a mod).

### 10.5 Autocomplete and key listing — viable

- **Keys of a mob type:** create a fresh entity of the type and run `writeNbt` (the same thing `createEntity`
  / `lookNbt` already do on the client): every key and its NBT type, vanilla and mods. Cheap, once per type,
  cached. Limit: keys that the entity omits while at their default value (optional keys) are missing, so the
  list is merged with the keys already seen in the replay and in the session.
- **For the excluded-keys window:** the same listing for the types of the mobs around (the area scan that the
  overlay already does) plus the keys seen earlier in the session; a free text field stays for keys of no
  listed mob.
- **For "Add NBT key":** the listing of the replay's mob form, choosing a key fills the type; typing a new
  key asks for the type (boolean, byte, short, int, long, float, double, string, SNBT).

### 10.6 What question 5 meant

Example: a mod adds `WarTurtle` with the key `ChestLeft` that no vanilla list knows. The question was whether
that key should become a track *by itself* the first time it is seen, or only after an allow-list. The answer
above covers it: **by itself, as a track in the group, unless it is in the excluded list.** Closed.

### 10.7 Phase changes (adjust sections 5 and 9.7)

- MD1 (domain) also holds the always-stripped / excluded rules and the alias table.
- MD2 (capture) reads the excluded list from `MobCaptureSetup`.
- New **MD5b — Excluded keys**: setting in `ValueMobCaptureConditions`, button in the Conditions tab, the list
  overlay, localization in every language.
- MD6 ("Add NBT key") includes the key listing / autocomplete of 10.5.
- MD8 (optional, only if MD0 shows the need): direct data tracks for tracker-only state (10.2).

### 10.8 Questions left

1. Should the always-stripped set be fixed in code, or also editable in the overlay (with a warning)?
2. Should the exclusions also be stored **in the replay** (so a key the user removed from a replay is not
   brought back when that replay is captured again), or only in the global list of the overlay?
3. For custom keys of texture packs: is there a consumer in mind (a lookup of BBS, a specific mod/pack), or is
   storing and animating them enough for now?
4. Is the optional fallback of direct data tracks (10.2, MD8) acceptable as "only if needed"?
5. Wanted: the end-of-take notice of noisy keys (10.4), or leave it out?

## 11. Round 4 — war turtle mod, two track kinds, exclusions per replay, Brain, texture packs, action tracks

Supersedes 10.2 (the data tracks are no longer an optional fallback), 10.4 (scope of the exclusions),
10.7 and 10.8.

### 11.1 Closed in this round

- The noisy-keys notice (10.8-5) is **left out**.
- Exclusions are **not only global**: they also live in each replay and are editable from the timeline
  (11.4).
- `Brain` is **not hard-excluded**: editable, with a warning tip (11.5).
- Texture-pack support for mob forms: look into it, as a Settings toggle on by default (11.6).
- New track source: tracks come in **two kinds** — NBT and TrackedData (11.3).

### 11.2 What the war turtle mod really does (read from its source)

Folder `1.21 mods/mc-course-mod-template-1.21.1`, class `WarturtleEntity`:

- The three chests are `TrackedData<Boolean>`: `HAS_TIER_1_CHEST`, `HAS_TIER_2_CHEST`, `HAS_TIER_3_CHEST`
  (plus `LAST_POSE_TICK` and `DYE_STACK`). The model shows each chest from them (`tier1.visible = ...`).
- **The chest booleans are not written to the NBT.** `writeCustomData` writes only `LastPoseTick` and the
  `Items` list (the line that wrote `ChestedHorse` is commented out).
- The flags are set from the inventory: a chest item in slots 2/3/4 turns the flag on (an
  `InventoryChangedListener`, lines 351-371). `readCustomData` rebuilds the inventory from `Items`, so the
  chests come back **indirectly**, through that list, if the listener fires on `setStack` (to confirm in the
  spike).
- So this mod is exactly the "gap" case, only half closed: capturing sees the `Items` list change (a
  complex key, one SNBT string), never the three booleans; playback through `readNbt` probably works but
  the user cannot animate "chest 1 visible" on its own.
- Caveat for testing: the mod is written for **MC 1.21.11** (`ReadView`/`WriteView`, render states), while
  this repository builds for 1.21.1. It cannot be loaded in the same game. It is a reference for the
  design; a real test needs a 1.21.1 build of the mod (or a small stand-in entity with the same pattern).

**Conclusion:** the TrackedData tracks are worth building as a first-class kind, not as a later fallback.

### 11.3 Two kinds of tracks in the group

| | NBT track | TrackedData track |
| --- | --- | --- |
| Id | `mob_nbt/<path>` | `mob_data/<name>` |
| Reads | key of `writeNbt` | entry of the entity's `DataTracker` |
| Applies | effective NBT, re-read with `readNbt` only when it changed | `DataTracker.set(entry, value)` on the render entity, after the NBT |
| Name | the key | reflected field name (real for mod classes; vanilla through the generated table of 9.2, or `data_<index>` until it exists) |
| Types | by NBT element | by handler: boolean, int, long, float, string, item stack, block state (the ones that have a factory); the rest are not tracks |

- **Automatic capture:** NBT tracks as designed. A tracker entry also becomes a data track when it changed on
  a tick where **no scalar NBT key changed with it** (nothing at all, or only complex keys such as `Items`).
  That gives the three chests of the war turtle and skips the entries that an NBT key already covers
  (`Sheared`, `CollarColor`...). Entries covered by a `mob_*` property stay with that property.
- **Order on playback:** `mob_*` properties as today → effective NBT (`readNbt`) → data tracks. The data
  track wins when both touch the same visual, as it is the more direct one.
- **Add track overlay:** a first selector **Source: NBT key / TrackedData**. NBT: key (with the listing of
  10.5) and type. TrackedData: the entries of the replay's mob type (fresh entity, entries by reflection,
  type taken from the handler). Both are viable: the key listing reuses `writeNbt` of a fresh entity; the
  entry listing needs the accessor mixin of 3.1 plus reflection over the entity class chain.
- **Excluding** works on both kinds (a data entry is excluded by its name).

### 11.4 Exclusions per replay (opinion: yes, three levels)

Recommended, because "exclude for this form" and "exclude by default" are different needs:

1. **Global default** — the list of the capture overlay (option 5 of 10.4), editable there.
2. **Per replay** — when a replay is captured, the global list is **copied into the replay** (a set of
   strings stored in the film, like the other per-replay sets). A later change of the global list does not
   alter old replays.
3. **Timeline** — a menu entry **"Excluded NBT keys…"** on the NBT group opens the same list overlay bound to
   that replay. "Remove NBT key" gets a checkbox **"also exclude it"**, so a track the user deleted does not
   come back when that form is recorded again.

Note: today `MobCaptureRecorder.capture` always makes a **new** replay (`replays.addReplay()`), so the
per-replay list is first read by the capture of that replay and by any recording over an existing form.
Both the list overlay and the data are one component used from two places (overlay and menu).

### 11.5 Brain and the rest of the "stripped" keys (opinion)

Agreed that `Brain` must be choosable: a pack can read any NBT key (ETF-style NBT conditions exist in the
wild), and `Attributes` also matters (the scale attribute changes the size of a mob). Opinion:

- **Hard list, not editable, as small as possible:** `Pos`, `Motion`, `Rotation`, `UUID`, `Passengers`, the
  equipment lists (`HandItems`, `ArmorItems`...) and the keys that already have a `mob_*` property.
- **Editable, excluded by default, with a tip for the heavy ones:** `Brain` (large compound with memories,
  positions and timestamps that change all the time: tip "can be very large and noisy"), `Attributes`,
  `ActiveEffects`, `Age`, `ForcedAge`, `InLove`, `Health`, `FallDistance`, ...
- **Size rule for compounds:** a compound with a few scalar leaves is flattened into `a/b` tracks; a big one
  (`Brain`) is **one SNBT string track** for that key, never dozens of tracks. The threshold is measured in
  MD0 on real mobs.
- The same list also decides what the **base `mobNbt`** keeps, so including `Brain` also puts it in the
  base look (today it is stripped from there too).

### 11.6 Texture packs for mob forms

What the code shows today:

- A mob form draws with the **real vanilla renderer**, so ordinary resource packs (textures, models of the
  vanilla format) already apply, like on a normal mob.
- The render entity is made with `type.create(world)` and `readNbt`: it has a **random UUID**, no custom
  name (**wrong, see 12.1: `CustomName` is kept by `lookNbt`**) and no world position. Mods and packs that choose a variant by UUID, name, biome or
  position (random-texture and custom-model mods) therefore see a different identity than the captured mob.
- Unknown NBT keys do not survive `readNbt`, so a pack that reads a custom key from the entity cannot see it
  through this path.

Proposal: a Settings toggle **"Give the render entity the identity of the captured mob"** (on by default):
the capture stores the UUID and the custom name, and the render entity gets them. It would only change what
mods/packs that read them show. The part about custom keys needs a real consumer (open question 11.9-3).
Needs a spike with the mod/pack the developer has in mind before it gets a phase number.

### 11.7 Action tracks (swim, crossbow...): brief research

- There are **23 action tracks** (`PlayerActionChannels`: 5 poses, 9 item uses, 8 flags, attack), listed
  for **every** replay by `ReplayChannelSheetBuilder` whatever its form. They feed a `PlayerAnimationState`
  that is read by player-style animators (`VanillaPlayerAnimator`, `Animator`, `ItemUseArms`,
  `MobMotionSync`, equipment/rope anchors). A form that has no such consumer shows the tracks and ignores
  them. So hiding them per form type is **viable and clean**, the same way `MobAnimationRenderScope.supports`
  already hides `mob_*` tracks.
- Overlap seen in the code: `touching_water` is set by the flag track, by the `swimming`/`crawling` pose
  tracks, and again at the end of `apply`; and `mob_swimming` / `mob_sneaking` / `mob_on_fire` of the mob form
  cover part of the same ground. That is where "duplicated and a bit buggy" most likely lives. **Not
  verified in game** — this was read, not run.
- **Opinion on moving populated no-op tracks into the NBT group: no.** Those channels live in the replay's
  keyframes, not in the form properties, and they are not NBT; mixing them into that group would make the
  group mean two things. Better rule: **a track with keyframes is never hidden**; it stays in the Actions
  group and gets a "no effect on this form" mark, and can be deleted. Hiding applies only to empty tracks.
- **Recommendation:** do **not** fold this into this blueprint. It is its own series (working name
  "Action tracks audit"): AT0 audit of track × consumer × form type and reproduction of the swim problems;
  AT1 per-form visibility rules plus the never-hide-populated rule; AT2 fixes of the confirmed bugs. This
  blueprint only needs the rule "populated tracks are never hidden" to stay compatible with it.

### 11.8 Phases (replace 9.7 and 10.7)

- **MD0 — Spikes:** (a) `writeNbt` of the client entity reflects the synced state; (b) `readNbt` on the
  render entity, what it resets, and whether the war turtle pattern (inventory listener) fires; (c) cost of
  the tracker diff with 50 mobs; (d) sizes of compounds (`Brain`, `Attributes`, `VillagerData`) and the
  threshold; (e) the real default exclusion list.
- **MD1 — Domain:** flatten/unflatten, flat diff, type tags, hard list, default list, alias table, size
  rule, exclusion rules (pure Java, unit-testable).
- **MD2 — Capture (NBT):** accessor mixin, tracker-diff trigger, NBT diff → `mob_nbt/*` keyframes, baseline.
- **MD3 — Capture (TrackedData):** entry reflection, data tracks by the rule of 11.3.
- **MD4 — Playback:** effective NBT, re-read only on change, data tracks after it, reset on clear.
- **MD5 — Track UI:** collapsible group with two sub-groups (NBT / Data), state saved per replay, titles.
- **MD6 — Exclusions:** list in `ValueMobCaptureConditions` + overlay button, copy into the replay, the
  per-replay overlay, "also exclude" on remove.
- **MD7 — Menu actions** remove key and keyframes → clipboard.
- **MD8 — Menu actions** add key (source selector, listings) and NBT → keyframes, plus migration of old films.
- **MD9 — Closing:** localization parity, roadmap rows, in-game checklist (war turtle, mule, sheep, cat,
  villager).
- **TP — Texture-pack identity toggle:** after MD4, only once its spike (11.6) says it is worth it.
- **AT — Action tracks audit:** separate blueprint (11.7).

### 11.9 Questions left

1. For MD0/MD3 on a real mod: build the war turtle mod for 1.21.1 (or a stand-in entity with the same
   pattern), or test only on vanilla and the code reading above?
2. Per-replay exclusions as in 11.4 (global copy → replay → menu): OK?
3. Texture packs: which mod or pack do you have in mind (a random-texture/custom-model mod, a resource pack
   with NBT conditions)? It decides whether TP is worth building.
4. Action tracks as a separate series (AT), with only the "populated tracks are never hidden" rule shared:
   OK?
5. Brain handling of 11.5 (editable, excluded by default, tip, one SNBT track when big): OK?

## 12. Round 5 — answers, mod review, UUID, and custom NBT keys for texture mods

Supersedes 11.6 and 11.9. Status: **the blueprint is complete; the next step is MD0.**

### 12.1 Corrections to earlier sections

- 11.6 said the render entity has no custom name from the capture. **Wrong:** `EntityFormCapture.lookNbt`
  only strips the keys of `STRIPPED_KEYS`, and `CustomName` is not one of them, so the name already reaches
  the render entity through `readNbt`. Among the identity data, **only the UUID is stripped today.**
- 11.2 said the mod could not be loaded in this game. The mod is now on its `1.21.1` branch (Minecraft
  1.21.1, Yarn 1.21.1+build.3, same as this repository). That caveat no longer applies.

### 12.2 Closed in this round

- Action tracks stay a **separate series** ("Action tracks audit", AT0–AT2, 11.7). Shared rule: a track that
  has keyframes is never hidden.
- Exclusions per replay as in 11.4; `Brain` as in 11.5 (editable, excluded by default, tip, one SNBT track
  when big).
- **The UUID leaves the hard list and is captured by default** (12.3). It stays editable like the rest.
- Texture-pack integration: no concrete pack or mod yet; researched below (12.4).

### 12.3 UUID

- Remove `UUID` from `STRIPPED_KEYS` (and from the hard list of 11.5). It then travels in the base `mobNbt`,
  and `Entity.readNbt` restores it on the render entity (to confirm in MD0, with `CustomName` as a control).
- It is the only identity value that variant mods derive from the entity: ETF takes the **low bits of the
  UUID as the id** that picks the random variant (read in its source, 12.4).
- Players: `PlayerCaptureForms` already stores the player's UUID in the form (`playerUuid`), so keeping it in
  the NBT adds no new data about players.
- Editing: the UUID is a normal key of the editable list; a user who shares films and does not want it can
  exclude it. A Settings toggle is not needed.

### 12.4 Can a custom NBT key reach a texture mod? — researched

Source read: the public repository of **Entity Texture Features** (ETF), branch `master` (the newest line of
the mod, which builds several Minecraft versions; the 1.21.1 build may differ in details, so MD0 must repeat
the check against the 1.21.1 jar). Facts:

1. **How it reads NBT:** its `nbt` property calls `entity.etf$getNbt()`, implemented in `MixinEntity` as
   vanilla's `NbtPredicate.getEntityTagToCompare(entity)` plus the `id`, cached for one tick per entity UUID.
   That function is the entity's own **`writeNbt`**. So ETF sees exactly what the entity writes: **a custom
   key is invisible unless the entity itself writes it.** Setting it through `readNbt` does not help, since
   the entity drops keys it does not know.
2. **How it picks the variant:** `etf$getOptifineId` is `uuid.getLeastSignificantBits() & 0x7FFFFFFF`. A
   render entity with a random UUID gets a different variant than the captured mob; with the captured UUID
   it gets the same one (12.3).
3. **A condition that matters for us:** `ETFManager.getETFTextureVariant` returns the **plain texture, no
   variants**, when the entity's `blockPos` is `(0, 0, 0)` (it treats it as a GUI/inventory entity). The
   render entity of a form is placed at the position of the replay entity by `MobMotionSync` (line 250), so
   during film playback its block position is non-zero; in previews that draw at the origin (form editor,
   inventory-style views) ETF will show no variants. This is a limit to document, not to fix.

**Design that makes custom keys readable** (viable, small):

- A **duck-typed holder** on the render entity stores the "extra NBT" of the form: the keys of the effective
  NBT that the entity does not write itself (custom keys added by the user, and the ones it omits at default,
  which is harmless).
- A client-only **mixin on `Entity.writeNbt`** appends those keys to the result **only when the holder is
  non-empty** and **never overwrites a key the entity already wrote**. Anything that reads the entity through
  `writeNbt` (ETF's `nbt` property and any mod that does the same) then sees the custom keys. Entities that
  are not render entities of a form pay one null check.
- It is built **after** MD4 (playback), as phase **TP**, with a spike first: install ETF 1.21.1 in a test
  instance by hand (gradle is not touched), put a rule `nbt.MyKey=1` in a pack, and check that the form
  changes texture when the track changes. The in-game check is the developer's (the project rule is not to
  launch the client from here).

Not covered (stated honestly): mods that read NBT in another way (a separate packet, server data) and
packs that need the entity to be in the world (biome, light, weather conditions use the position the form's
entity has).

### 12.5 The war turtle mod, reviewed on its 1.21.1 branch

- `gradle.properties`: Minecraft 1.21.1, Yarn 1.21.1+build.3 (same as this repository).
- Chests: three `TrackedData<Boolean>`. `writeCustomDataToNbt` writes `LastPoseTick` and the inventory; there
  is **no boolean written** for the chests (a search for `putBoolean` finds none).
- Playback path checked in the code: `readCustomDataFromNbt` → `createInventory()` (which does
  `inventory.addListener(this)`) → `setStack` on slots 2/3/4 → the inventory notifies its listeners →
  `onInventoryChanged` → `setChest` → `dataTracker.set(HAS_TIER_n_CHEST, ...)`. **So re-reading the effective
  NBT turns the chests on and off correctly.** The data tracks are still worth it, because the NBT only
  shows the chests as one `Items` list; `mob_data/HAS_TIER_1_CHEST` lets a user animate each chest alone.
- The mod is a good **test case for MD0 and MD3**: one entity with a tracker entry that no scalar NBT key
  covers (`HAS_TIER_n_CHEST`), one covered only by a list (`Items`), and a `LAST_POSE_TICK` long.

### 12.6 Final phase list (summary; the table with difficulty is section 13)

MD0 spikes (now also: `readNbt` restores `UUID`, the war turtle chests, key sizes) → MD1 domain (UUID not
stripped) → MD2 capture NBT → MD3 capture TrackedData → MD4 playback → MD5 track UI → MD6 exclusions → MD7
menu: remove key, keyframes → clipboard → MD8 menu: add key, NBT → keyframes, migration → **TP texture-mod
visibility** (12.4) → MD9 closing. Series apart: **AT** action tracks audit.

### 12.7 Left for the phases (not design questions)

Exact default exclusion list and size threshold (MD0), names of the settings and localization keys (MD6),
the layout of the add-key overlay (MD8), and the 1.21.1 ETF recheck (TP).

## 13. Phases (final table)

Supersedes the lists of sections 5, 9.7, 10.7, 11.8 and 12.6. One phase per request; after each one the
project checks run (compile with `compileClientJava`, `python tools/organize_imports.py`, plain-Java checks in
`tools/`, `python tools/organize_lang.py --parity` when strings change) and the **developer tests in game**:
the client is not launched from the agent side. Mark ✅ here as each phase lands.

**Difficulty column.** *Difficulty* is the size and risk of the phase for the implementing agent;
*reasoning* is the level of AI reasoning to ask for. It follows the rule of the other blueprints: **low**
where the behaviour already exists in the project and the phase copies its pattern, **medium** where one
self-contained piece is new on top of existing patterns, **high** where a new mechanism touches the
recorder, the renderer or several systems, and **high to max** only for what has no precedent and is
fragile. Each row says what already exists (reuse, do not reinvent) and what is really new.

| Phase | Scope | Result a user can see | Difficulty and reasoning |
|---|---|---|---|
| **MD0 ✅** | Spikes, read-only (results in section 14): `readNbt` restores `UUID` and `CustomName`; the war turtle chests come back through `Items`; `writeNbt` of the client entity reflects the synced state (mule, sheep, cat, villager); cost of the tracker diff; sizes of `Brain`, `Attributes`, `VillagerData` and the compound threshold; the real default exclusion list. Results are written in this document | — | **Low-medium** · reasoning medium. Mostly code reading (the mod and `createEntity` are already read). Only a few items need runtime: a temporary log that the developer runs and reports, then removed. Nothing new is built. |
| **MD1 ✅** | Domain, pure Java: flatten/unflatten of an NBT compound to flat keys with types, flat diff, size rule, hard list, default-excluded list, alias table (NBT key → `mob_*`), exclusion rules; `UUID` leaves `STRIPPED_KEYS`; a plain-Java check in `tools/` | — (nothing visible; the base look now keeps the UUID) | **Medium** · reasoning medium. **Reuse:** the project's own data types (`MapType`/`BaseType`) and the existing NBT conversion if there is one (search first, section 2.3 of the rules); `STRIPPED_KEYS` moves, it is not rewritten. **New:** flatten/diff and the tables, small and fully testable. Trap: types (byte, short, int, long) must survive a round trip. |
| **MD2 ✅** | Capture of NBT tracks: accessor mixin on the tracker entries, tracker-diff trigger, `writeNbt` only on a changed tick, flat diff → keyframes `mob_nbt/<path>`, baseline, excluded keys read from `MobCaptureSetup`, aliases skipped | Capturing a take makes `mob_nbt/*` tracks (a sheep sheared at tick 100 changes at tick 100) | **Medium-high** · reasoning medium-high. **Reuse:** `ReplayPropertyWriter` (`insertBaseline`, `insertIfChanged`), `FormProperties.registerChannel` for channels with no form value, the accessor-mixin pattern of `CreeperAnimationAccessor`, the recorder step of `MobCaptureRecorder.record`. **New:** the trigger and the diff. Fragile part: timing and baseline, as with the death timeline; the recorder is touched. |
| **MD2b ✅** | Keyframe economy (section 18): a new channel method `insertLinear` that moves the last keyframe along the line instead of adding one while a numeric value goes on at the same step (tiny float tolerance, linear interpolation only); used only by the mob capture for its numeric channels (position, rotation, velocity, `mob_*` properties, NBT tracks); NBT numeric tracks written linear; a plain-Java check in `tools/` | A take with moving mobs and counters has two keyframes per straight run instead of one per tick; nothing visible changes | **Medium** · reasoning medium. **Reuse:** the idea and the factory `compare` of `insertIfChanged`, the writer path of `ReplayKeyframes.put` / `ReplayPropertyWriter`. **New:** the line test and its tolerance. Trap: `insertIfChanged` and `simplify()` are shared with the recording of the player and are **not** changed; angles that wrap must break the line; strings, item stacks and constant steps are never touched. |
| **MD2c ✅** | Exact lines for integers and longs (section 20): `insertLinear` also stretches an integer or long channel that goes on at a step of exactly +1 or -1 per tick, only after checking that the factory gives back every dropped value; a run is cut at 256 ticks so the check stays cheap; the NBT tracks of byte, short, int and long stay constant steps and a run of three samples at that step becomes a line segment (its start keyframe linear, the end keyframe a step that holds); a plain-Java check in `tools/` | A counter that a user takes off the excluded list (a timer, the age of a baby, the fuse) is two keyframes per run and not one per tick | **Medium-high** · reasoning medium-high. **Reuse:** `LinearRun`, `canExtendLine` / `extendLine` and the check of MD2b, the interpolation of the factory itself as the judge of exactness. **New:** the exact verification and the run cap, and the switch of a constant step to a line. Trap: the integer factories cut the value they interpolate, so exactness is proved at every whole tick, not assumed; booleans are never lines. |
| **MD3 ✅** | Capture of TrackedData tracks: entries by reflection over the class chain (real names for mod classes, `data_<index>` for vanilla until a table exists), handler → factory map, the orphan rule of 11.3, `mob_data/<name>` | The war turtle chests appear as three boolean tracks | **High** · reasoning high. **Reuse:** the accessor of MD2, the factories that already exist (boolean, int, long, float, string, item stack, block state). **New and without precedent in the project:** reflection over `TrackedData` fields and the orphan rule; it must never throw on a mod class it does not understand. |
| **MD4 ✅** | Playback: effective NBT = base `mobNbt` + channel values, `readNbt` only when the effective value changed, data tracks applied after it with `DataTracker.set`, reset on clear; `mob_*` properties as today | Changing a track changes the mob (chests, sheared, collar) | **High to max** · reasoning high. **Reuse:** `ensureEntity`/`createEntity`, the render scope pattern of `MobAnimationRenderScope`, `FormPropertyInterceptors`. **New and fragile:** partial application of NBT on a live entity (what `readNbt` resets: hurt time, death time, pose), no per-frame rebuild, no flicker of the walk cycle. This is the phase most likely to need a fix after the developer's test. |
| **MD4b ✅** | Keys that appear and disappear (section 26): a new keyframe value for the NBT tracks that holds, together, whether the key is present and its value (kind and payload), with its own factory; the capture writes a keyframe with the key absent when it disappears and one with the baseline absent before a key that appears; playback removes absent keys from the NBT, reads the NBT in place and makes the entity again only when the live entity still writes a key that must be gone (the generic check of 26.8, no table of keys); every replacement of the entity goes through one method that carries the state of the model mods over to the new entity (`MobEntityState`, 26.11: the `var.*` map of Entity Model Features, so Fresh Animations does not snap); `FallFlying` and `SleepingX/Y/Z` leave the excluded list and the list that `lookNbt` drops; checks in `tools/` | A villager that wakes up in the middle of a take wakes up in the film; a `CustomName` that is removed is removed; a key that appears is not there before | **High** · reasoning high. **Reuse:** the channel, the line and counter code of MD2b/MD2c (unwrapping the number), `MobTrackValues`, `NbtPathOverlay`, the recording and playback paths of MD2/MD4. **New:** the value type and its factory (save, copy, compare, interpolate), the absent state in the overlay and the renderer, the check before the recreation, and `MobEntityState` with its one reflective carrier (the part that cannot be tested without the game, EMF and the pack). Trap: a new serialized format in the films; the tracks that MD2 already wrote with plain factories must still play. |
| **MD5 ✅** | Track UI: the collapsible group in the replay editor with two sub-groups (NBT / Data), state saved per replay, titles, icon, tracks of `mob_*` already covered not repeated | The group shows in the timeline, collapsed by default | **Medium** · reasoning medium. **Reuse almost all:** the expandable parent/children tracks of the pose bones (`poseTabs`, state per replay in `UIReplaysEditor`), `UIKeyframeGroup` and its chevron, `ReplayChannelSheetBuilder`. **New:** only the grouping rule and the titles. |
| **MD6 ✅** | Exclusions: list in `ValueMobCaptureConditions`, button in the Conditions tab, list overlay (add, remove, restore defaults, `Brain` tip), copy into the replay at capture, per-replay overlay from the timeline menu, "also exclude" on remove; strings in all languages | The option "Excluded NBT keys" in the capture menu and in the group menu | **Low-medium** · reasoning low-medium. **Reuse:** the saved choices of `ValueMobCaptureConditions`, the toggles/buttons of `MobCaptureConditionsTab`, the per-replay string sets (as `shownHiddenBones`), the overlay panels. **New:** one list editor. The cost is the localization volume (22 languages, reviewed per language), not the logic. |
| **MD7 ✅** | Menu actions without a dialog: **Remove NBT key** and **Keyframes → NBT** (clipboard only), shown only over the NBT group | Right click on the group: remove a key, copy the NBT of the playhead tick | **Low-medium** · reasoning low-medium. **Reuse:** the menu pattern of `UIEffectsClip` / `UICurveClip` (`getDopeSheet().getGroup(mouseY)`), the existing track removal with undo, the clipboard helpers; the unflatten of MD1. **New:** the two actions. |
| **MD8 ✅** | **Add NBT key** (overlay with the source selector NBT / TrackedData, key listing from a fresh entity, type picker), **NBT → keyframes** (clipboard SNBT or the base `mobNbt`, flat diff at the playhead, new tracks for new keys), (the conversions with the legacy single track are MD8b, section 15) | Add or remove keys by hand; paste an NBT and get its keyframes | **Medium-high** · reasoning medium-high. **Reuse:** `createEntity`/`lookNbt` for the listing, the picker overlays, the diff and flatten of MD1, `registerChannel`. **New:** the overlay and the type handling (byte, short, SNBT for lists). The biggest UI piece of the series. |
| **MD8b ✅** | The two conversions with the legacy single track (section 15): **To a single NBT channel** and **To multiple NBT tracks**, shown only when they apply; no automatic migration of old films | Right click on the NBT group: switch a replay between the old single `mobNbt` track and the per-key tracks, both ways | **Low-medium** · reasoning medium. **Reuse:** flatten, flat diff and unflatten of MD1, the legacy `mobNbt` `ValueString` channel and its constant keyframes, the menu pattern of MD7, the undo of track edits. **New:** the sampling of ticks (every tick where some key changes) and the rules for what cannot be converted (data tracks, excluded keys). |
| **TP ✅** | Texture-mod visibility: a holder on the render entity with the extra NBT, a client mixin on `Entity.writeNbt` that appends it when non-empty and never overwrites the entity's own keys; spike first with ETF 1.21.1 put by hand in a test instance | A custom key of the form can drive an NBT rule of a texture pack (limits in 12.4) | **High** · reasoning high. **Reuse:** the mixin setup of the project, the effective NBT of MD4. **New:** a mixin on a class every entity goes through, so the guard (holder empty → untouched) and the spike matter more than the code. Only built if the spike confirms the 1.21.1 build of ETF reads `writeNbt` the way `master` does. |
| **MD9 ✅** | Closing: roadmap rows, in-game checklist (war turtle, mule, sheep, cat, villager, a mod mob), localization parity check, this document marked complete | — | **Low** · reasoning low. Documentation and checks; no new behaviour. |

Dependencies: MD1 → MD2 → MD2b → MD2c and MD3; MD2 and MD3 → MD4; MD4 → MD4b → MD5; MD4 and MD5 → MD6, MD7, MD8; MD8 → MD8b; MD4 → TP.
MD2–MD4 give a working feature (the tracks are recorded and played); MD5–MD8 make it editable; TP is
optional. The series **Action tracks audit** (AT0–AT2, 11.7) is separate and shares only the rule that a
track with keyframes is never hidden.

## 14. MD0 results (read-only spikes) ✅

Method: the keys were read from the **bytecode of Minecraft 1.21.1** (`minecraft-merged.jar`, class and method
names translated with the Yarn 1.21.1+build.3 mappings): every string literal of `writeNbt`, `readNbt`,
`writeCustomDataToNbt` and `readCustomDataFromNbt` of the vanilla entity classes. The game was not launched.
Limit of the method: a key written from a lambda or a helper (a codec, `Brain`, `VillagerData`) is not in the
lists below; the two runtime-only questions are moved to MD2 (14.5).

### 14.1 Keys that vanilla entities write in 1.21.1

| Class | Keys written |
|---|---|
| `Entity` | `Pos`, `Motion`, `Rotation`, `FallDistance`, `Fire`, `Air`, `OnGround`, `Invulnerable`, `PortalCooldown`, `UUID`, `CustomName`, `CustomNameVisible`, `Silent`, `NoGravity`, `Glowing`, `TicksFrozen`, `HasVisualFire`, `Tags`, `Passengers` |
| `LivingEntity` | `Health`, `HurtTime`, `HurtByTimestamp`, `DeathTime`, `AbsorptionAmount`, `attributes`, `active_effects`, `FallFlying` (+ `Brain` and `Sleeping*` read; `Brain` is written through a codec) |
| `MobEntity` | `CanPickUpLoot`, `PersistenceRequired`, `ArmorItems`, `ArmorDropChances`, `HandItems`, `HandDropChances`, `body_armor_item`, `body_armor_drop_chance`, `LeftHanded`, `DeathLootTable`, `DeathLootTableSeed`, `NoAI` |
| `PassiveEntity` / `AnimalEntity` | `Age`, `ForcedAge` / `InLove`, `LoveCause` |
| `TameableEntity` | `Owner`, `Sitting` |
| `SheepEntity` | `Sheared`, `Color` |
| `AbstractHorseEntity` / `AbstractDonkeyEntity` | `EatingHaystack`, `Bred`, `Temper`, `Tame`, `Owner`, `SaddleItem` / `ChestedHorse`, `Items` |
| `CatEntity`, `WolfEntity`, `FoxEntity` | `variant`, `CollarColor` / `CollarColor` (+ `variant` read) / `Trusted`, `Sleeping`, `Type`, `Sitting`, `Crouching` |
| `VillagerEntity` / `MerchantEntity` | `FoodLevel`, `Gossips`, `Xp`, `LastRestock`, `LastGossipDecay`, `RestocksToday`, `AssignProfessionWhenSpawned` (+ `VillagerData` through a codec) / `Offers` |
| `CreeperEntity`, `ZombieEntity`, `AxolotlEntity` | `powered`, `Fuse`, `ExplosionRadius`, `ignited` / `IsBaby`, `CanBreakDoors`, `InWaterTime`, `DrownedConversionTime` / `Variant`, `FromBucket` |

### 14.2 Findings that change the plan

1. **`STRIPPED_KEYS` has two stale names.** It lists `Attributes` and `ActiveEffects`; 1.21.1 writes
   **`attributes`** and **`active_effects`** (lowercase, underscore). Those two keys are **not stripped today**
   and are part of every captured `mobNbt`. MD1 fixes the names in the new tables (and the key lists must be
   compared with the version of the game they run on).
2. **`readNbt` reads `UUID` and `CustomName`** (both strings are in `Entity.readNbt`), so keeping the UUID in
   the base `mobNbt` (12.3) restores it on the render entity. The reading of `UUID` as an int array is the
   usual vanilla one; its effect on the variant of a texture mod stays to check in TP.
3. **The war turtle correction (replaces 12.5, third and fourth bullets).** On the client the inventory of an
   entity is **not synced**: the client `writeNbt` of `AbstractDonkeyEntity` and of the mod's `Warturtle`
   writes an `Items` list that is empty there, and `ChestedHorse` comes from the tracker. So the chests are
   **never visible through the NBT of the client entity**: they are a pure **orphan** case of 11.3 (the tracker
   entry changes, no NBT key does), and the data track `mob_data/HAS_TIER_n_CHEST` is the **only** way to
   capture and animate them. The orphan rule is right as written; the "only complex keys changed" clause of
   11.3 is not needed for this mod. On playback, `readNbt` with an empty `Items` leaves the chests off and the
   data tracks then turn them on, in that order (section 11.3).
4. **Data conversion exists.** `DataStorageUtils.toNbt` / `fromNbt` convert `NbtElement` ↔ `BaseType`
   keeping byte, short, int, long, float, double, string, list and map (and the int, byte and short arrays).
   The MD1 domain works on `BaseType`/`MapType`, so it stays free of `net.minecraft.*`. Not covered: long
   arrays (none of the keys above uses one). Reuse it, do not write a second conversion.
5. **Tracker-diff cost** (estimate, not measured): an entity has about 8–25 tracker entries; comparing them
   once per tick is a few dozen `equals` per mob, so about a thousand for 50 mobs, no allocation if the
   entries array is read through the accessor. Not a concern; the 50-mob measure becomes a line of the MD2
   test.
6. **Sizes (estimate):** `attributes` and `VillagerData` are small; `Brain`, `Offers` and `Gossips` are the big
   ones, from hundreds of bytes to kilobytes. Because of that the size rule is **structural, not a measured
   threshold**: a compound is flattened only when it has at most 8 scalar leaves and no list inside; every
   list, `Offers`, `Gossips` and `Brain` is one SNBT track (11.5). 8 is a default of MD1 and can change in
   the MD2 test.

### 14.3 Tables for MD1 (proposal, from 14.1)

- **Hard list (not editable):** `Pos`, `Motion`, `Rotation`, `Passengers`, `ArmorItems`, `HandItems`,
  `body_armor_item`, `SaddleItem` (equipment has its own tracks), plus every key of the alias table.
- **Alias table (NBT key → existing `mob_*`):** `Sheared` → `mob_sheared`, `Sitting` → `mob_sitting`,
  `IsBaby` → `mob_baby`, `powered` → `mob_charged`, `Color` of a sheep and `CollarColor` → `mob_dye_color`,
  `Fire` → `mob_on_fire`, `TicksFrozen` → `mob_frozen`, `HurtTime` → `mob_hurt`, `DeathTime` →
  `mob_death_time`. `ignited` / `Fuse` get no alias (`mob_swelling` is an animation progress, not the key).
- **Excluded by default (editable):** `Health`, `HurtByTimestamp`, `AbsorptionAmount`, `FallDistance`, `Air`,
  `OnGround`, `PortalCooldown`, `FallFlying`, `attributes`, `active_effects`, `Brain`, `Age`, `ForcedAge`,
  `InLove`, `LoveCause`, `Temper`, `Owner`, `Bred`, `Items`, `DeathLootTable`, `DeathLootTableSeed`,
  `PersistenceRequired`, `CanPickUpLoot`, `ArmorDropChances`, `HandDropChances`, `body_armor_drop_chance`,
  `Sleeping*`, `InWaterTime`, `DrownedConversionTime`, and the villager counters and trades (`FoodLevel`,
  `Gossips`, `Xp`, `LastRestock`, `LastGossipDecay`, `RestocksToday`, `Offers`,
  `AssignProfessionWhenSpawned`). `Brain` and `attributes` carry the tip of 11.5 (the scale attribute lives in
  `attributes`).
- **Tracked by default** (the visual ones): `Sleeping`, `Crouching`, `Sitting` of the fox, `variant`, `Type`,
  `Variant`, `Color`/`CollarColor` where not aliased, `CustomName`, `CustomNameVisible`, `Glowing`, `Silent`,
  `NoGravity`, `HasVisualFire`, `LeftHanded`, `NoAI`, `Tame`, `ChestedHorse`, `EatingHaystack`, `Trusted`,
  `ignited`, `powered` (aliased), `Tags`, `UUID`, `VillagerData`, `CanBreakDoors`, `FromBucket`, and any key
  of a mod mob.

### 14.4 What the table of section 13 needs to change

Nothing in the order. MD1 gets two extra inputs: the corrected key names (14.2-1) and the tables above. MD3
keeps the orphan rule as written. The TP spike also checks the UUID variant.

### 14.5 Left for MD2's in-game test (cannot be settled by reading)

1. That the client `writeNbt` shows each tracker-backed key changing at the tick the tracker changes (sheep
   sheared, cat collar, fox sleeping, horse chest) — by construction it should, since these keys read the
   same getters the renderer uses.
2. The real size of `Brain`, `Offers`, `Gossips` and `attributes` of a villager, and the count of `mob_nbt`
   keyframes of a 30-second take with a few mobs. Both are one printed line each in the MD2 test.

## 15. Old films and the legacy single track — supersedes the migration of 12.7 and of the MD8 row

Status: **signed off by the developer** (both questions of 15.5 answered yes: the base `mobNbt` is left untouched by the conversions, and the single channel with complete NBT strings is accepted as a compatibility option with a size warning).

### 15.1 What the two "NBT → keyframes" things are (clarified)

- **NBT → keyframes** (action 4, MD8): takes an NBT compound with several keys (from the clipboard or from
  the base `mobNbt`), flattens it and writes **one keyframe per key, each in its own track**, at the playhead
  tick. It never merges tracks back into one.
- **Keyframes → NBT** (action 3, MD7): the opposite, **to the clipboard**: the full compound at the playhead.
  It does not change any track either.

### 15.2 Old films are not converted automatically

- A film made before the series **stays as it is**: the base `mobNbt` and, if the author animated it, the
  `mobNbt` string track keep playing as today (the effective NBT is the base plus the track plus zero per-key
  tracks). Nothing is rewritten when a film is loaded or when a replay is opened.
- **New captures use the new system by default**: a replay made by the mob capture gets the `mob_nbt/*` and
  `mob_data/*` tracks. The choice is per **replay**, not per film: an old film with a new capture inside has
  old replays and new replays side by side. A replay with a mob form made by hand has an empty group and
  the legacy track available; the actions of the group work on it.
- This replaces the "convert when a replay is opened" proposal: no automatic change of saved data at all.

### 15.3 Two manual conversions (new actions 5 and 6, MD8b)

| Action | Shown when | What it does |
|---|---|---|
| **To a single NBT channel** | the replay has **two or more** `mob_nbt/*` tracks | Samples every tick at which **any** `mob_nbt/*` key has a keyframe; at each one builds the effective compound (base + the keys at that tick) and writes it as one keyframe of the legacy `mobNbt` track, constant interpolation. Then removes the `mob_nbt/*` tracks. One undo step. |
| **To multiple NBT tracks** | the legacy `mobNbt` track **has keyframes** | For each keyframe in time order, flattens its NBT, diffs it against the previous one and writes keyframes only for the keys that changed, in `mob_nbt/*` tracks (new tracks for new keys). Empties the legacy track. One undo step. Exclusions of the replay apply. |

With **no keyframes** on the legacy track, the base is converted with action 4 instead; the two actions are
therefore not offered then.

Rules and limits to state in the confirmation text of each action:

- **Data tracks (`mob_data/*`) are not touched** by either conversion: they have no NBT form (the war turtle
  chests are the example). The single-channel action says that they stay as tracks.
- **Keys of the excluded list** are not written into the single channel; the base keeps what it had.
- The single channel plays with the rebuild of the entity at each keyframe (as the legacy track always did),
  so it can show a small flicker of the live animation state that the per-key tracks avoid. It is offered for
  compatibility (a film that must be read by an older build, or a user who wants the old behaviour), not as
  the better option.
- A **round trip** (multiple → single → multiple) gives the same keys and types; interpolation is discrete
  everywhere, so nothing else can differ.
- If both exist at the same time (legacy keyframes and `mob_nbt/*` tracks), the order on playback is:
  legacy track as the base of that tick → per-key tracks over it → data tracks last (11.3).

### 15.4 Menu of the NBT group (final list)

Add NBT key · Remove NBT key · Keyframes → NBT (clipboard) · NBT → keyframes · To a single NBT channel ·
To multiple NBT tracks · Excluded NBT keys… (the replay's list). Each appears only where it applies; the last
one is always there.

### 15.5 Questions

1. The conversions leave the replay's `mobNbt` base untouched in both directions. OK?
2. The single channel is built from **base + tracks** at each tick, so the legacy track ends with complete
   NBT strings (large for a mob with many keys). Acceptable as a compatibility option, with the size warning
   in the confirmation?

## 16. MD1 results ✅

**What landed** (package `mchorse.bbs_mod.film.capture.nbt`, in `src/main`, no `net.minecraft.*`; check:
`python tools/check_nbt_tracks.py` after `gradlew compileClientJava`, about 60 checks, passes):

| Class | Role |
|---|---|
| `FlatNbt` | `flatten` / `unflatten` / `overlay` of an NBT compound (`MapType`) to flat paths joined with `/`. A compound is flattened only with at most 8 numbers or strings, no list or array, not empty, no key with `/`; otherwise it stays whole as one value. Keys come out sorted; values are copies. |
| `FlatNbtDiff` | `compare(previous, current)` → keys that are new or changed (another NBT type counts as changed) and keys that are gone. |
| `NbtValueKind` | BYTE, SHORT, INT, LONG, FLOAT, DOUBLE, STRING, COMPLEX; `toValue` (the plain Java value a keyframe holds) and `toType` (back to the same NBT type). COMPLEX is held as one string in the data notation of the project. |
| `NbtKeyRules` | `classify(mobId, flatKey, excluded)` → HARD, ALIAS (with the `mob_*` property and whether the capture already writes it: fire, death time), EXCLUDED, TRACK; the default excluded list; `isExcluded` (a key above the path counts); `isHeavy` for the `Brain` / `attributes` tip. |

**Decisions taken while building it (changes to the text above)**

1. **The base look is not decided by the exclusion list.** 11.5 said the list also decides what the base
   `mobNbt` keeps; that would remove `Age` from a baby (it would look adult). The exclusions only decide the
   **tracks**. `EntityFormCapture.lookNbt` keeps its own list of "state of the moment" keys; the only change
   made to it is that **`UUID` is no longer stripped**. Not changed on purpose: `Attributes` and
   `ActiveEffects` there are the stale names of 14.2-1, so the real `attributes` / `active_effects` are still
   kept in the base today; stripping them would change the scale of the mob. Decision for MD2/MD6 with the
   rest of the list.
2. **Aliases only for the mobs a `mob_*` property exists for** (`Sheared`, `Color` → sheep; `CollarColor` →
   wolf, cat; `Sitting` → wolf, cat, parrot, so the fox keeps its own key; `powered` → creeper). An alias
   marks the key as covered; MD2 writes the property from the NBT value for the aliases the capture does not
   write yet (`recordedElsewhere` false), and skips the two it writes already (`Fire`, `DeathTime`).
   Several of those properties are not shown in the track list yet (`mob_dye_color` is not in
   `MobAnimationRenderScope.supports`): MD5 decides what to do with them.
3. **A change to shared code.** `DataParser` could not read the arrays that `ByteArrayType`, `ShortArrayType`
   and `IntArrayType` write (`[b;1b,2b]`, `[s;..]`, `[i;1,2]`): it threw "Something went wrong with parsing a
   list". A COMPLEX value that holds an array (the `UUID` of a nested compound, a list of items) would not
   have come back from its string. `DataParser.parseArray` now reads those three forms; text that is not one
   of them is read as a list as before, and a list of strings that starts like one (`["i;1"]`) is still a
   list (in the check). The only inputs whose result changes are the ones that threw.
4. **`UUID` of a captured player** now also travels in the NBT of its form (it was stripped for every mob;
   `PlayerCaptureForms` already stored `playerUuid`). To check in MD2's test with a player capture.

**Limits left to later phases:** the type of a track of a `mob_*` alias (byte to boolean, `TicksFrozen` to a
0–1 value) is converted in MD2; the long arrays that NBT has are not a type of the data package (none of the
keys of 14.1 uses one).

## 17. MD2 results ✅

**What landed** (compiles with `compileClientJava`; `check_nbt_tracks.py` and `check_capture_domain.py` pass; the
capture itself needs the game and is **not tested in game**):

| Piece | Where | Role |
|---|---|---|
| `DataTrackerEntriesAccessor` | client mixin (registered in `bbs.client.mixins.json`) | the entries of an entity's data tracker, also the ones at their default |
| `MobNbtCapture` | `film.capture` (client) | per captured mob: compares the tracker values each tick; when one changed (or every 20 ticks) writes `entity.writeNbt`, flattens it, classifies each key, and writes only the changes |
| `NbtTrackId` | `film.capture.nbt` (domain) | track id `mob_nbt/<path>`, with a mark `@b` (byte), `@s` (short) or `@c` (complex) because integer and string keyframes also hold the other kinds |
| `MobCaptureSetup.excludedNbtKeys` | main | the list of the take (the defaults for now; MD6 fills it from the overlay) |
| `MobCaptureRecorder` | client | calls `MobNbtCapture` in the record step of a mob that is not a player, copies the list from the setup, clears at the end of the take |

**How it behaves**

- The first reading of a mob writes **nothing**; a key gets its track the **first time it changes**, with the
  value it had before at the tick before (so the track does not hold the new value from the start). A mob that
  never changes has no `mob_nbt` tracks: no spam, which is what autocapture needed.
- Values keep their NBT type through the id mark; keyframes are constant (a state holds until the next one).
- Keys of a `mob_*` property that the capture did not write are written to that property: `powered` →
  `mob_charged`, `HurtTime` → `mob_hurt` (true while above 0), `TicksFrozen` → `mob_frozen` (0 to 1 by the
  mob's freeze ticks), `Color` of a sheep and `CollarColor` → `mob_dye_color`. `Fire` and `DeathTime` are left
  to the code that already writes them.
- **Change to the MD1 table:** `Sheared`, `Sitting` and `IsBaby` are **not aliases any more**. Their `mob_*`
  property only plays when `mob_animation_enabled` is on, which also takes over the walk of the mob, so writing
  it from the capture would not show the change. They are ordinary NBT tracks, which MD4 plays through
  `readNbt`. Answer 2 of the developer (no duplicates) is kept for the aliases that do play alone.
- The old behaviour is **not removed yet**: every 20 ticks the form's base `mobNbt` is still overwritten with
  the latest look. That keeps today's result until MD4 can play the tracks; MD4 removes that overwrite.

**Shared code touched (both fix a case that the new tracks would hit)**

1. `FormUtils.getProperty` returns `null` for the path of an NBT track. Without it, a path such as
   `mob_nbt/color` was split and its last segment found the `color` property of the form, so the channel would
   have been applied to the wrong property.
2. `FormProperties.resetProperties` did `return` at the first channel with no property of the form (a bone
   track, now an NBT track) and so skipped the reset of the channels after it; it is `continue` now.

**Known limits (for MD4 / MD5 and the test)**

- The tracks are **not shown in the timeline** until MD5 (the sheet builder lists form properties), and **not
  played** until MD4. Until then the effect of MD2 is the new data in the film and the properties above.
- A key that **appears** later (no value before) gets its first keyframe at that tick and holds it from the
  start; a key that **disappears** writes nothing (a keyframe cannot say "absent"). MD4 decides how the
  effective NBT treats both.
- A mob whose `writeNbt` throws is skipped for that reading.
- Players are not read (their forms are made apart).

**Test for the developer after MD2 (limited, as there is no track list yet):** a take must behave as before
(same look, no errors in the log); capturing a charged creeper, a sheep that is dyed, a frozen or hurt mob
gives the `mob_*` track of that property; a captured wolf/cat/player must still look right with the UUID kept in
its NBT. The `mob_nbt` tracks can be seen by opening the saved film data; the list arrives with MD5.

## 18. Keyframe economy for values that change all the time — signed off (see 18.8)

Asked by the developer after MD2. Applies to the NBT tracks (both modes) and, as a second step, to the other
tracks that the mob capture writes.

### 18.1 The problem, as the code is today

- `KeyframeChannel.insertIfChanged` writes a keyframe only when a value changes (and a keyframe that holds the
  old value on the tick before a gap), and `simplify()` at the end of the take removes keyframes equal to both
  neighbours. That already handles values that **stand still**.
- A value that **changes every tick** (a walk, a timer, a counter) still gets one keyframe per tick, even when
  it grows by the same amount each time, because `simplify()` only looks for equal values, not for a straight
  line.

### 18.2 The idea

A run in which the value moves along a line is stored as **its first and its last keyframe** (the start of the
change and the tick where it stops or changes slope), with linear interpolation between them. The comparison is
the one asked for: the value of the previous tick against the current one; while the step stays the same the
run goes on, and when it breaks the end of the run is a keyframe. At the end of the take the last point is a
keyframe too (a value that still changes there keeps its end).

### 18.3 Two ways to do it (recommended: B first)

| | A. While recording | B. When the take ends (recommended) |
|---|---|---|
| How | each new sample that lies on the line of the last two keyframes **moves the last keyframe** to the new tick instead of adding one | after the take, a pass over each channel removes a keyframe that lies on the line between its neighbours |
| End of the take | free: the last keyframe is always the latest sample | free: the first and the last keyframe are never removed |
| Risk | touches `insertIfChanged`, used by six places; a mistake affects every recording | one new method called only from `MobCaptureRecorder.finish`; `simplify()` is shared with the recording of the player and is **not** changed |
| Result | the same keyframes | the same keyframes |

Both give the same file; B costs more memory while the take runs (the keyframes wait until the end, as they do
today) and carries no risk for what is not the mob capture.

### 18.4 Rules that keep it safe

1. **Only numeric channels with linear interpolation** (double, float, integer, long) and only runs where the
   keyframes have the default interpolation. Strings, item stacks, flags written as constant steps and the
   action channels are never touched.
2. **Exact first.** The line test uses a tiny tolerance for floating point (about 1e-6 of the value), so the
   result is the same animation the samples gave; a looser tolerance that saves more keyframes in a walk (where
   the speed changes a little each tick) would be a later, optional setting, as it changes the recording.
3. **NBT numeric tracks become linear.** MD2 writes them as constant steps; with the economy they are written
   linear (a flag that goes 0 → 1 is a one-tick line, the same at whole ticks), so a timer or a counter becomes
   two keyframes. Strings and complex values stay constant.
4. **Angles:** a yaw that wraps around (179 → -179) breaks the line, so it simply writes a keyframe there, as
   it does now.
5. **The single-channel mode** (a string per keyframe) cannot be a line: it keeps writing a keyframe only on the
   ticks where the filtered NBT changes. A key that changes every tick is best left out by the list of the
   replay; "To a single NBT channel" (section 15) builds its strings at the ticks where the per-key tracks have a
   keyframe, so with the economy it has far fewer of them, with the limit that between two of them the value
   holds instead of running along the line.

### 18.5 Where it would go

New phase **MD2b — Keyframe economy** (after MD2, before MD4): a pure method on the channel for the line test
and removal (domain, with a check in `tools/`), the NBT numeric tracks written linear, the call at the end of
the take. Difficulty **medium** · reasoning medium: **reuse** `simplify()` as the model of the pass,
`factory.compare`, the existing finish of the capture; **new:** the line test and its tolerance. The extension to
the position, rotation and other channels is the same pass and needs no new code, only the decision to apply it
(18.6).

### 18.6 Questions

1. B (at the end of the take) first, A not planned: OK?
2. The pass applies to **every numeric channel of the replays that the mob capture makes** (position,
   rotation, velocity, `mob_*` properties, NBT tracks), with the exact tolerance of 18.4-2, or only to the NBT
   tracks for now?
3. Should a looser tolerance be a Settings option later (off by default)?

### 18.7 Update: do not create the keyframes at all (replaces the recommendation of 18.3)

Asked by the developer: is it better not to create the keyframes while recording, instead of removing them
after the take? The file is the same either way; what differs is the cost **while recording**:

- **Memory and objects.** With the pass at the end, every sample of a moving value lives as a keyframe object
  until the take stops. A take of a few minutes with several moving mobs and about thirty channels each is
  hundreds of thousands of keyframes (not measured). Writing them already compressed keeps one or two per run.
- **Notifications.** Each `insert` runs `preNotify` / `postNotify` on the channel and the values above it; fewer
  inserts mean fewer notifications per tick.
- **CPU:** the cost of the final pass is small; this is not the reason.

So the recommendation changes to **A, in a new method of its own** (for example `insertLinear`), used only by
the mob capture, so that `insertIfChanged` and `simplify()` (shared with the recording of the player) stay as
they are. The method looks at the last two keyframes of the channel, which are the state, so it needs no extra
bookkeeping and no flush at the end: the last keyframe is always the latest sample. The rules of 18.4 stay.
Both could exist (the pass at the end remains the way to compress a channel that was written another way), but
only A is planned.

### 18.8 Decisions (developer)

- The new method of the channel, used only by the mob capture (18.7), is the way; the pass at the end of the
  take is not planned. Phase **MD2b** (table of section 13), done before MD4.
- Answers to 18.6 taken from "follow the recommendation": it applies to **every numeric channel that the mob
  capture writes**, with the exact tolerance of 18.4-2; a looser tolerance is a later optional Settings entry,
  off by default, and is not part of MD2b.

## 19. MD2b results ✅

**What landed** (compiles; `check_keyframe_economy.py` passes, with `check_insert_if_changed.py`,
`check_nbt_tracks.py` and `check_capture_domain.py` still passing; not tested in game):

| Piece | Role |
|---|---|
| `LinearRun.continues` (`utils.keyframes`, pure) | the line test: a point on the line of two earlier ones, relative tolerance 1e-6; a line that does not move is not a run |
| `KeyframeChannel.canExtendLine` / `extendLine` / `insertLinear` | `insertLinear` is `insertIfChanged` plus: a float or double that goes on at the same step moves the last keyframe to the new tick instead of adding one |
| `ReplayKeyframes.put` | uses `insertLinear` when `changedOnly`, which only the mob capture asks for (position, rotation, velocity, hurt timer, the flags written as doubles) |
| `ReplayPropertyWriter.insertIfChanged` | extends the line first (the death time of a mob, 20 keyframes, is now a start and an end; frozen as well) |
| `MobNbtCapture` | float and double NBT tracks use `insertLinear` (lines); byte, short, int, long and strings stay constant steps |

`insertIfChanged` and `simplify()` are untouched, so the recording of the player is as before.

**Decisions taken while building it (changes to 18.4)**

1. **Only float and double.** The integer and long factories cut the value they interpolate, so a line of
   integers is off by one at some ticks (the check showed `57 * 7 / 19` giving 20 instead of 21). Integers are
   never stretched. This also means the NBT tracks of bytes, shorts, ints and longs stay constant steps, which is
   right for flags, ids and enums: a line would show a wrong id for the fraction of a tick between two states.
2. **The end of the take** needs no work: the last keyframe of a run that still changes is already at the last
   sample (in the check, a ramp that goes on to the end of the take ends with a keyframe on the last tick).
   A value that ends standing still is held by its last keyframe, as before.
3. **Float noise in the check:** the interpolation uses float arithmetic, so two channels that agree to 1e-9
   can differ by about 2e-9; the check compares to 1e-6.

**Limits**

- The saving in a walk depends on the step being the same each tick; with a speed that changes a little each
  tick, positions will compress less than a counter does. A looser tolerance stays an optional later setting.
- A channel that was already written by other code (not through these paths) is not compressed.

## 20. MD2c — exact lines for integers and longs (planned; signed off by the developer)

### 20.1 Why

Two kinds of saving exist (see the answer after MD2b): writing a value **only when it changes** already covers
bytes, shorts, ints, longs and booleans, and is as small as it can be (one keyframe per change for a constant
step). What MD2b did not cover is an integer or long that **changes every tick by the same step** (a timer, the
age of a baby, the fuse of a creeper, the water time of a zombie). They are in the excluded list by default, but
a user can take them off the list to animate them, and then each tick would be a keyframe. MD2c makes them two
keyframes per run.

### 20.2 What stops a plain extension (found in MD2b)

The integer and long factories **cut** the value they interpolate. A line between two integers is therefore off
by one at some whole ticks (`57 * 7 / 19` gave 20 instead of 21 in the check). So an integer line is allowed
only when it is **proved** exact, not when it looks straight.

### 20.3 Rules

1. **Step of exactly +1 or -1 per tick** (what the counters of the game do). Any other step, or ticks that
   are not consecutive whole ticks, is not stretched: it keeps one keyframe per sample.
2. **The proof:** before the last keyframe is moved, the channel's own interpolation is asked for the value at
   every whole tick between the first keyframe of the run and the new tick, and each one must be the integer that
   was sampled (the line `value + step * ticks`). If any is different, the keyframe is added as before.
3. **The run is cut at 256 ticks.** The proof costs one pass over the run, so the cost per run is bounded
   (about 32 000 steps in the worst case); a counter that goes on longer is a new run, two more keyframes per
   256 ticks.
4. **Booleans are never lines**, and a value that is not an integer or a long is not touched by this rule.
5. **The NBT tracks of bytes, shorts, ints and longs** are written as constant steps (a state holds until the
   next keyframe), as in MD2. When the third sample of a run at the step of rule 1 arrives, the **start
   keyframe of the run becomes linear** and the run is stretched; the keyframe at its end stays a step, so the
   value holds after the run. A one-time change (an id, a variant, a flag) never has three samples in a row at
   that step in practice, so it stays a step. If it does (an id that goes 1, 2, 3 in three ticks), it becomes a
   line that is exact at every whole tick, and between two whole ticks it shows the value truncated, which is the
   old step for an increasing run.
6. `insertIfChanged`, `simplify()` and the recording of the player are untouched, as in MD2b.

### 20.4 Where

`KeyframeChannel.canExtendLine` / `extendLine` get the integer and long case and the proof; the writers already
call them (`ReplayKeyframes.put`, `ReplayPropertyWriter`, `MobNbtCapture`); `MobNbtCapture` only needs the switch
of the start keyframe of a run (rule 5). The check `KeyframeEconomyCheck` gets the cases: a counter of +1 and of
-1 is two keyframes and exact at every whole tick; a run of 1000 ticks is cut at 256; a step of 2 and a gap
between ticks are not stretched; a boolean is not; an id that jumps once stays a step.

### 20.5 Order

Before MD3: it is the same code as MD2b and the same writers, and doing it later would mean opening them again.

## 21. MD2c results ✅ (with a limit that needs a decision)

**What landed** (compiles; `check_keyframe_economy.py`, `check_insert_if_changed.py`, `check_nbt_tracks.py` and
`check_capture_domain.py` pass; not tested in game):

- `LinearRun.unitStep` (pure): +1 or -1 when three whole ticks go on at exactly that step, else 0;
  `LinearRun.MAX_COUNTER_RUN` = 256.
- `KeyframeChannel.canExtendLine` now covers integers and longs: step of exactly +1/-1, run of at most 256
  ticks, and the **proof**: a probe channel with the start of the run and the new point is asked for every whole
  tick and must give the sampled integer; otherwise a keyframe is added as before. `extendLine` makes the start
  keyframe linear (the end keyframe keeps its own interpolation, so the value holds after the run).
- `MobNbtCapture` tries the same for the byte, short, int and long tracks before writing a constant step.
- Booleans, steps other than one, a jump of an id and ticks that are not whole are never stretched (all in the
  check, with the exactness at every whole tick of the runs that are stretched).

**The limit (measured in the check).** The integer and long factories cut a float computed value, and that float
is wrong in the last digit often: a plain line from 0 to 19 gives the wrong integer at **7 of its 20 ticks**.
The proof therefore refuses most long runs, and what is left is exact but small:

| Counter, 200 ticks | Keyframes |
|---|---|
| goes up by 1 | 41 (runs of 5 ticks) |
| goes down by 1 | 101 (runs of 2 ticks) |
| without MD2c | 200 |

So integer counters are saved by about 5 times going up and about 2 times going down, never wrong by one.
Timers that count down are the usual case, so this is the weak side.

**Option to decide (shared code): snap the integer interpolation.** The cause is in
`IntegerKeyframeFactory.interpolate` and `LongKeyframeFactory.interpolate` (`(int) value`). A value that is within
about 1e-4 of a whole number would be rounded to it before the cut, so `20.999999` is `21`. It changes the result
only where the float noise made a wrong integer, in every integer channel of the project (texture indices,
selected slots...), so it is a fix, but it touches code shared by everything. With it the proof would pass for
whole runs and a counter would be two keyframes per 256 ticks. Without it MD2c stays as it is now.

## 22. MD2c follow-up — the integer cut is snapped ✅ (closes the decision of section 21)

**Decision (developer):** round the interpolated value of the integer and long channels so the proof of MD2c stops
failing.

**What landed:** `NumericCut.toInt` / `toLong` (`utils.keyframes.factories`): the interpolated number is cut as
before, except when it is within 1e-4 of a whole number, which it is taken as. `IntegerKeyframeFactory` and
`LongKeyframeFactory` use it in the interpolation of a line (the value-based one and the spline sampling of the
integer). The Bezier branches and `yToValue` are untouched. The tolerance is far above the float noise of a run of
256 ticks (about 1.5e-5) and far below the 0.5 where it could change which value a user sees. Compiles; the
`KeyframeEconomyCheck` passes with the new cases (the snapping itself, a line of 0 to 19 that gives back all its
whole ticks, a value between two ticks still cut).

**Measured in the check (200 ticks of a counter):**

| Counter | Before the snap | After |
|---|---|---|
| goes up by 1 | 41 keyframes | **2** |
| goes down by 1 | 101 keyframes | **2** |
| a long counter, 100 ticks | many | **2**, exact |
| 1000 ticks | 201 | 5 to 8 (cut every 256) |
| without MD2c | 200 | 200 |

**What changes outside the capture:** every integer and long channel of the project interpolates with the snapped
cut. The result differs only where the float noise gave a wrong integer (a value like `20.999999` that is now `21`),
so it is a fix and not a change of behaviour; it was not tested in game.

**The rest of the checks:** `tools/check_*.py` were run all together: 101 of 105 pass. The other four are not
related to this change: `check_java_fixture` needs an argument, `check_model_fog_textures` needs the Python
module `PIL`, and `check_pov_ui` / `check_pov_world` start a game fixture (they were started by the sweep by
mistake and fail on a missing `run/config/bbs` file; they leave nothing changed in the repository).

## 23. MD3 results ✅

**What landed** (compiles; `check_nbt_tracks.py` (with the new id cases), `check_keyframe_economy.py` and
`check_capture_domain.py` pass; the reflection and the capture need the game and are **not tested in game**, nor
can they be checked in plain Java without starting Minecraft):

| Piece | Role |
|---|---|
| `NbtTrackId` | now also `mob_data/<name>` (`ofData`, `isDataTrack`, `dataName`) and `isAnyTrack` |
| `FormUtils.getProperty` | returns `null` for both kinds of track (it was only the NBT ones) |
| `MobDataEntries` (client) | the entries to record for a mob class, found once by reflection and cached: the static `TrackedData` fields declared by the classes of the mob **up to the first class of the game**, of a kind that has keyframes (boolean, byte, int, long, float, string, item stack). The name is the name of the field (`HAS_TIER_1_CHEST`); a repeated name gets `_<id>` |
| `MobDataCapture` (client) | reads the values, finds which changed, writes `mob_data/<name>` with the value before at the tick before, and leaves out the names on the excluded list as `mob_data/<name>` |
| `TrackKeyframes` (client) | the one way of writing a value used by both kinds of track: lines for float and double, counters stretched, constant steps for the rest (moved out of `MobNbtCapture`, same behaviour) |
| `MobNbtCapture` | reads the data entries too; a change of one forces the NBT reading of that tick and, **when no NBT track changed on that tick**, writes the data tracks |

**Decisions taken while building it**

1. **Only the entries that a class of a mod declares.** The classes of the game do not keep the names of their
   fields in the running game and their NBT already says what they hold; recording them by index would fill
   every sneaking or aggressive mob with tracks such as the byte of the entity flags. A table for the game's own
   entries stays a later option. A mob of a mod that extends a game class is covered for what the mod declares.
2. **What "orphan" means in the code.** An entry is recorded when it changed and **no track of the NBT**
   (a key that is not excluded, not covered by a `mob_*` property and not hard) changed on that tick. A change of
   an excluded key such as `Health` on the same tick does not hide it. The war turtle chests are the case:
   the chest booleans change and no key of the client NBT does (its `Items` list is empty there and is excluded).
3. **Excluding a data track** is done with `mob_data/<name>` in the same list as the NBT keys, so a name can
   never be confused with a key.
4. **Types.** A byte is held as an integer in the track; the handler of the field says what to write back, which
   is the work of MD4. Enums (the pose), optional values, text and the other handlers are not tracks.

**Limits**

- Not visible in the timeline (MD5) and not played (MD4), as with the NBT tracks.
- A mod that adds its entries without a static field (built in a loop, held in another class) is not found.
- The vanilla entries that the NBT does not say (the flags of sneaking, sprinting or swimming, the pose) are not
  recorded; of those, only aggressive is, by the code that already existed.
- A change of an entry in the same tick as a change of a track of the NBT is taken as explained by it.

## 24. MD4 results ✅

**What landed** (compiles; `check_nbt_tracks.py` with the new `MobTrackValues` cases, `check_keyframe_economy.py`,
`check_insert_if_changed.py` and `check_capture_domain.py` pass; **nothing here has been seen in game**, and the
parts that touch Minecraft's NBT classes cannot run in the plain-Java checks, as their classpath only has the
intermediary jar):

| Piece | Role |
|---|---|
| `MobTrackValues` (`film.capture.nbt`, pure) | the values the tracks give a mob form at the tick shown: NBT values by flat key and data values by name, with a revision of the NBT part that changes only when a value does; not saved |
| `MobForm.trackValues` | one per form, filled while the replay is applied |
| `FormProperties.applyProperty` / `applyTrack` | a channel `mob_nbt/...` or `mob_data/...` gives its value at the tick to the mob form (the NBT kind from the mark of the id or the type of the keyframes), or takes it away when it has none; `resetProperties` clears them |
| `NbtPathOverlay` (`data`) | the base `mobNbt` parsed as it is, with the values written at their paths; nothing else in it is converted |
| `MobFormRenderer` | the entity is made from that NBT; when the revision changes the NBT is read again on the live entity (position, velocity and look direction kept); the data entries are set after it, only when they differ; when a track stops giving an entry it gave, the entity is made again |
| `MobDataEntries` | moved to `forms.renderers.mob` (public) with `write`, to set an entry in the tracker as its type holds it |
| `MobCaptureRecorder` | the overwrite of the base `mobNbt` every 20 ticks is **removed**: the base is the look at the first capture and the tracks say the rest |

**Errors found and fixed on the way (shared code)**

1. **`DataStorageUtils` did not convert NBT arrays** (it had `TODO: ArrayType`, and `MapType.put` ignores a null
   without saying). So the `UUID` (an int array) and every key that is an array were dropped by `fromNbt`. The
   claim of MD0 (14.2-4) that the conversion kept the arrays was **wrong**. It affected MD2 (an array key could
   never be a track) and would have lost the UUID in MD4. Byte arrays and int arrays now convert both ways
   (copied, not shared); short arrays and long arrays still do not (no NBT type, no type here).
2. For the same reason MD4 does not pass the base NBT through the data types: `NbtPathOverlay` writes only the
   paths of the tracks into the parsed NBT.

**Behaviour**

- A track that has no value at the tick (an empty channel) gives nothing; before its first keyframe it holds the
  first one, which for a key that existed before the track began is the value it had (MD2 writes it).
- The data tracks are written to the tracker every frame only when the entity has another value, so a chest that
  the track says is on stays on.
- The base `mobNbt` no longer follows the mob during the take. What changed in keys that are **excluded** (`Age`,
  `Health`...) is therefore no longer in the film: a baby that grows up in the middle of a take stays a baby.
  Excluding is the user's choice (MD6 adds the list per replay).

**Limits and risks (to look at in the game test)**

- Re-reading the NBT on a live entity (`readNbt`) can reset what the NBT holds that the form does not set again.
  Position, velocity and look direction are kept; hurt time, death time, fire and the like are set every frame by
  the visual state of the form. Anything else a mod entity resets on `readNbt` is not known.
- A track of a float or double NBT value that moves every frame (a key a user took off the excluded list) makes
  the revision change every frame, so `readNbt` runs every frame for that mob.
- A key that **appears** after the start has no value before its first keyframe (it holds the first one from the
  start); a key that **disappears** keeps its last value.
- A deleted track keeps giving its last value until the form is reset or the entity is made again.
- The geometry cache of the texture tweens and the outlines (`MobGeometries`) and the step sounds read the base
  `mobNbt`, not the one with the tracks, so a variant that a track changes does not change those.
- Not shown in the timeline yet: MD5.

**Test for the developer (the order shows what is likely to fail first)**
1. A take without tracks: the film plays as before; a captured wolf, cat and player keep their look and the UUID.
2. A sheep sheared in the middle of the take: it is sheared at that tick and not before; going back in the
   timeline shows the wool again.
3. A war turtle that gets a chest in the middle of the take: the chest appears at that tick, and is gone when
   the timeline is moved back before it.
4. A mob whose NBT changes a lot (a villager): no flicker of the walk and no jump of position when a track changes.

## 25. Correction after MD4: `Age` is not noise in the client

**What was wrong.** The default excluded list (14.3) had `Age` among the counters. Section 24 then said that a
baby that grows up in the middle of a take would stay a baby, and took it as the price of the exclusion.

**What the code says** (read in the bytecode of 1.21.1, `PassiveEntity.getBreedingAge`): when the world is the
client, the method returns **-1 if the `CHILD` entry of the data tracker is set and 1 if not**; the real counter
lives only on the server. The NBT that the capture reads is the one of the client entity, so its `Age` is -1 for a
baby and 1 for an adult: two states, and it changes once, when the baby grows up. It was never a counter there.

**What changed.** `Age` is **taken off the default excluded list**, so it is an ordinary NBT track
(`mob_nbt/Age`, a step from -1 to 1 at the tick of the growth). On playback `Age: 1` goes through `readNbt`, whose
`setBreedingAge` sets the `CHILD` entry and grows the mob up at that tick. `ForcedAge` stays excluded (constant in
the client). The check has the new case (age is a track, `ForcedAge` is excluded). The text of section 24 about
the baby that stays a baby is replaced by this one.

**Other keys of the excluded list, looked at again for what the client really holds** (so nothing else that
changes how a mob looks is hidden): `InLove` and `LoveCause` are not synced to the client (0), `Health` and the
villager counters do not change the model, `Owner`, `Temper`, `Bred`, `Items` have no look of their own. Two are
left open and not decided here: `SleepingX/Y/Z` (the bed of a sleeping villager, which sets which way it lies)
and `FallFlying`; the pose itself is not in the NBT at all, only in the bones that the vanilla playback records.

## 26. MD4b — keys that appear and disappear (planned; design by the developer)

### 26.1 What is missing today

From section 24: a key that **disappears** keeps its last value in playback, and a key that **appears** holds its
first value from the start of the film. A mob that falls asleep and wakes up writes `SleepingX/Y/Z` while it
sleeps and nothing after; `FallFlying`, the same keys and `CustomName` are examples. `FallFlying` and
`SleepingX/Y/Z` are still on the excluded list and on the list that `lookNbt` drops from the base look, so they are
not captured at all (section 25). Capturing them as they are would leave a villager that wakes up asleep for the
rest of the film.

### 26.2 Decision (developer): the toggle is part of the keyframe, not a companion track

A companion track (`mob_nbt/<key>@a`) was the first idea. The developer chose to put the "present" toggle in the
**same keyframe** as the value, so no extra track exists (even a hidden one), and deleting or moving a keyframe
carries both together, with no association to keep in step between two channels.

### 26.3 Design

1. **A value type** `NbtTrackValue` (pure domain, immutable): `enabled` (the key is in the NBT from here), `kind`
   (`NbtValueKind`) and `payload` (an `Integer`, `Long`, `Float`, `Double` or `String` as in section 17; a complex
   value is its string). A keyframe whose `enabled` is false says "the key is not in the NBT from this tick".
2. **A keyframe factory** `NbtTrackValueKeyframeFactory`, registered as `nbt_value`: saves `{on, kind, value}`,
   copies, compares, and interpolates: when both keyframes are enabled, have the same numeric kind and the
   interpolation is linear, the payload is interpolated as its own factory does (the integers through
   `NumericCut`); in any other case the value of the first keyframe holds (a step).
3. **The kind is inside the value**, so the marks `@b`, `@s`, `@c` of the ids are no longer written. Ids stay
   `mob_nbt/<path>`. Channels that MD2 already wrote (plain integer, long, float, double or string factories, with
   or without a mark) are still read, always enabled; nothing is converted.
4. **Capture** (`MobNbtCapture`): a key that was tracked and is not in the NBT any more writes a keyframe with
   `enabled = false` (its last payload kept); when it comes back, one with `enabled = true`. A key that appears for
   the first time writes, at the tick before, a keyframe with `enabled = false` as the **baseline** and the value at
   the tick: this closes the limit of a key that held its first value from the start.
5. **The line and counter economy** (sections 18 to 22) works on the number inside the value: `canExtendLine`
   unwraps the three values when they are enabled and of the same numeric kind, and `extendLine` writes the value
   back wrapped; the probe of the integer proof is built with the same factory. A disabled keyframe or a change of
   kind is never part of a line.
6. **Playback:** `FormProperties.applyTrack` gives `MobTrackValues` the key as present with its value, or as
   **absent**; `MobTrackValues` keeps the set of absent keys and its revision changes when a key goes from present
   to absent or back. `NbtPathOverlay` takes the absent paths out of the parsed NBT before it writes the values.
7. **The entity is made again, not read again, when a key goes absent**: `readNbt` cannot remove what an entity
   already has (a villager that was put to sleep stays asleep). When a key goes from absent to present or only its
   value changes, `readNbt` is used as in MD4. The entries of the data tracker are set again after the new entity.
8. **The data tracks (`mob_data`) are not changed**: an entry of the tracker is always there.
9. **`FallFlying` and `SleepingX/Y/Z`** leave the default excluded list and the list of `EntityFormCapture` that
   drops keys from the base look (a villager that sleeps when the take starts is asleep in the base).
10. **Later phases:** the editor of a keyframe of this factory (the value and an "enabled" toggle) is part of MD5
    and MD8 ("Add NBT key" makes the first keyframe enabled); "To a single NBT channel" and "To multiple NBT
    tracks" (section 15) treat a disabled keyframe as the key being removed from the compound.

### 26.4 What it changes in the earlier sections

- The limits of 24 about a key that appears or disappears are closed.
- The marks of `NbtTrackId` stay only to read what MD2 wrote; new tracks use the kind inside the value.
- Section 17 says each track is a plain factory; from MD4b a new `mob_nbt` track is `nbt_value`.

### 26.5 Risks and trade-offs (stated so they are decided and not found later)

- **A new format in the films.** A film saved with `nbt_value` tracks cannot be understood by an older build; the
  tracks that MD2 wrote are not rewritten. The series is still in beta and nothing of it is released.
- **A keyframe editor is needed** for the new factory (a value plus a toggle); MD5 and MD8 carry it, so those
  rows grow. The existing editors of the plain factories do not apply.
- **The economy code of the shared channel is opened again** (`canExtendLine` for the wrapped value). It is kept
  inside the channel's rule that a number must be an enabled, same-kind payload.
- **Each keyframe is a little bigger** (a flag and a kind next to the value).
- **A recreation of the entity** when a key goes absent: the walk cycle of the form restarts at that tick. It
  happens only when a key disappears, as when a villager wakes up.

### 26.6 Checks to write (plain Java)

The value type and the factory (save, load, copy, compare, interpolate step and line, kind change); the line and
the counter of MD2b/MD2c through wrapped values (two keyframes, exact at every tick, a disabled keyframe cuts the
line); a baseline `enabled = false` before a key that appears; `MobTrackValues` with absent keys and its revision.
The part that uses the NBT classes (`NbtPathOverlay` removing a path) is not checkable in plain Java, as in MD4.

### 26.7 Questions for the developer

1. Do **all** new `mob_nbt` tracks use the new factory (recommended: one format, the kind inside the value), or
   only the keys that have disappeared once (a plain track that is replaced the first time a key is absent)?
2. When a key disappears, is it right that the value of the disabled keyframe is the last one it had (so the
   editor still shows what it was), and that going back to enabled needs its own value?

### 26.8 Answers of the developer and the generic check (decided)

- **26.7-1:** every new `mob_nbt` track uses the new factory, so the presence of a key can be animated and recorded.
- **26.7-2:** when a key disappears, its disabled keyframe keeps the last value; coming back needs its own value.

**What recreating the entity costs.** The code that drives the form copies the state of the real mob into the
render entity on every frame (`MobMotionSync`: age, limb position and speed, head and body direction, hand swing,
pose, position), so the animation that the game computes from those values does not depend on how long the entity
has lived and continues after a recreation. What is lost is only what an object keeps for itself between frames:
the previous-frame values of the entity, and, if a mod keeps state per entity (the variables and smoothing of the
model mods that run resource-pack animations such as Fresh Animations), that state starts again for one frame at
that tick. Whether such a mod keeps it on the entity or by its UUID (which is kept in the NBT) was **not
verified**. It happens only on the tick a key goes absent, not while the film plays.

**Decision (developer): a generic check instead of a table of handlers.** No list of keys with a way back is
written. When a key goes absent:

1. `readNbt` is done on the live entity as for any change (the keys that are still present are updated).
2. The live entity writes its NBT (`writeNbt`), and that is compared with the effective NBT of the form: if the
   entity **no longer writes** the key (or never wrote it), nothing else is done and the entity is kept.
3. Only if the entity **still writes** a key that the effective NBT says is absent (a villager that goes on
   sleeping, a name that stays), `readNbt` has shown that it cannot remove it, and the entity is made again.

It costs one `writeNbt` when the revision changes, which is rare, works for any key of any mob, also of a mod, and
needs no knowledge of the mob. What it does not do is avoid the recreation that is really needed (the villager that
wakes up). A table of handlers for the keys that are always recreated stays as an optional later optimization, to be
written only if a test with a resource pack that animates the model (Fresh Animations) shows a jump at that tick.

### 26.9 What Entity Model Features keeps per entity (read in its source)

Source read: the public repository of **Entity Model Features** (EMF), branch `master`, files
`mixin/mixins/MixinEntity.java` and `utils/EMFEntity.java`; the 1.21.1 build may differ, so the first test must
repeat the check against its jar. Fresh Animations is a resource pack of animations written for EMF (the model
files hold the expressions); the code that runs them and keeps their state is EMF's, so the pack itself was not
downloaded or opened.

- EMF adds to **every `Entity`** (a mixin, `@Unique` field) a map `emf$variableMap` of `String → Float`, the
  persistent `var.*` variables of the animation expressions (the smoothing, timers and states that a pack keeps
  between frames), and exposes it with the public method `emf$getVariableMap()` of its interface `EMFEntity`.
  It also keeps two copies of it for the rendering in a GUI.
- The state is **in the entity object, not by UUID**. A new entity starts with an empty map, so the pack's
  `var.*` values restart from zero at the tick the entity is made again: smoothed motions snap, timers and
  toggles go back to their start. This is the loss the developer asked about, and it is real for packs like Fresh
  Animations. The global variables (`varb.*`, the ones shared by all entities) are not affected.
- The previous-frame values that EMF reads from the entity (`emf$prevX`, the previous pitch, the age and so on)
  come from the fields that `MobMotionSync` already writes on every frame, so they continue.

**How to avoid the loss without a table of keys: carry the map over.** When the form replaces its entity by a new
one (in MD4b, when a key goes absent and the check of 26.8 says it must be made again; and in the other places where
`MobFormRenderer` makes the entity again), the variables of the old entity are copied into the new one:

1. The method `emf$getVariableMap` is looked up by reflection on the class of the old entity; it exists only when
   EMF is installed and loaded, and nothing is done when it does not. The repository is not given a dependency on
   EMF (gradle is not touched).
2. `putAll` of the old map into the map of the new entity; a failure of any kind is ignored.
3. It is one small class (`MobEntityState`, client) that is called at the point where the entity is replaced, so
   other mods that keep state in a similar way can be added to it one at a time when one is found, without
   changing the renderer.

This keeps the smoothness of the model animation across the recreation, with the cost of one reflective call at that
moment. It is part of MD4b. The table of handlers (26.8) stays out.

**Not verified:** that the 1.21.1 build of EMF has the same field and method; that a pack stores what it needs in
`var.*` (Fresh Animations does use them for its smoothing, but the pack was not opened); and ETF, which caches by
UUID (kept in the NBT) and rebuilds what it needs.

### 26.10 Checked with the pack and the full source of EMF (developer gave permission)

Read: `FreshAnimations_v1.11.2_1.20+.zip` (extracted in a folder of its own, read only) and a shallow clone of
`Traben-0/Entity_Model_Features` (master, mod version 3.3.16, built for 1.20.1 to 1.21.11 from one source with
`//#if MC` switches).

**The pack.** 2531 assignments to `var.*` or `varb.*` variables in its `.jem`/`.jpm` files, **631 of them read the
value that the same variable had in the previous frame**: accumulators and smoothing, for example
`var.ls_offset = ... var.ls_offset + frame_time * ... * limb_speed ...` (the phase of the leg swing, summed
frame after frame) and `var.bodyrx = if(varb.pfc, var.bodyrx, body.rx)` (a held value). Their value is the whole
motion, so starting them from zero in a new entity is a visible snap (legs that jump to another phase, a body that
returns to its first rotation).

**EMF.**
- `var.*` and `varb.*` are **per entity** (one `Map<String, Float>` in a mixin field of `Entity`); the shared ones
  are `global_var.*` and `global_varb.*` (this corrects 26.9, which called `varb` global).
- The field and `emf$getVariableMap()` are not inside a version switch, so the 1.21 builds have them as read. The
  map that the method returns is **the one for the context** (the normal one, a copy when EMF renders in a GUI, a
  copy for the first-person hand); asking both entities for it in the same context gives matching maps.
- For 1.21.x, EMF reaches the entity through `EMFEntityRenderStateViaReference`, which calls
  `emf$getVariableMap()` on the entity itself: the state is the entity's, as 26.9 said.
- Not verified: the released 1.21.1 jar (the source says so, the jar was not opened).

### 26.11 The system (decided, to build in MD4b)

**One place where the entity is replaced.** `MobFormRenderer` replaces `this.entity` in three places (a change of
the id, the slim flag, the player or the world; the recreation of 26.8; and the first creation). They all go
through one method, `replaceEntity(Entity next)`.

**One class that carries the state over, `MobEntityState` (client):**
1. `carry(old, next)` does nothing unless both exist and are of the **same entity type** (a different mob has
   different variables); a failure of any kind is swallowed.
2. For each carrier it knows, it copies the state. The first is EMF: the method `emf$getVariableMap` is looked up
   by reflection once per entity class (cached, also the absence), and the map of `old` is put into the map of
   `next` (`putAll`). When EMF is not installed the lookup finds nothing and the cost is one cached miss.
3. A second carrier is one more method in that class; the renderer does not change.

**Fewer replacements, so fewer carries.** The check of 26.8 (read the NBT in place; make the entity again only if
it still writes a key that must be gone) is what keeps the entity in the cases that can keep it. The recreation
that remains (a villager that wakes up) carries the variables, so the legs and the smoothing continue.

**What stays outside this:** the game state (limbs, age, head, pose, hand swing) is already written every frame by
`MobMotionSync`; the global variables are not per entity; the `frame_time` and `frame_counter` of EMF are its own.

**How it will be tested** (no plain-Java check can load EMF or Minecraft's entities): the carry class is small and
only calls two methods; the proof is in game with EMF 1.21.1 and Fresh Animations: a mob form whose key goes absent
(a sleeping villager that wakes up in a recorded take) must not show a snap of the legs or the body at that tick.
The order of tests is added to section 24.

## 27. MD4b results ✅

**What landed** (compiles; the 101 checks of `tools/` that run without the game pass, with the new cases in
`check_keyframe_economy.py` and `check_nbt_tracks.py`; **none of it has been seen in game**, and the renderer, the
NBT overlay and the carry cannot be run in plain Java):

| Piece | Role |
|---|---|
| `NbtTrackValue` (pure) | the value of a keyframe: present or not, kind, payload |
| `NbtTrackValueKeyframeFactory`, `nbt_value` | saves `{on, kind, value}`; between two present numbers of one kind it interpolates (whole numbers through `NumericCut`), in any other case the first keyframe holds |
| `KeyframeChannel` | the line and counter economy of MD2b/MD2c works on the number inside a wrapped value (the three keyframes present and of one kind); a keyframe that says absent cuts a line |
| `MobNbtCapture` | **every** new `mob_nbt` track uses `nbt_value` and has an id with no mark; a key that is gone writes a keyframe that says it is absent (it keeps the last value), a key that shows up writes, at the tick before, one that says it was absent |
| `MobTrackValues` | also the set of absent keys; the revision changes when a key goes absent, comes back or changes |
| `FormProperties.applyTrack` | a wrapped keyframe gives the key as present with its value or as absent; the old plain channels are read as before |
| `NbtPathOverlay` | takes the absent paths out of the NBT before it writes the values; `has` and `remove` by flat path |
| `MobFormRenderer` | the NBT is read in place; if a key newly absent is still written by the live entity (the check of 26.8) the entity is made again; all replacements go through `replaceEntity`, which hands the old entity to `MobEntityState` |
| `MobEntityState` | carries the `var.*` map of Entity Model Features from the old entity to the new one by reflection (same entity type only; nothing happens without EMF) |
| Lists | `FallFlying` and `SleepingX/Y/Z` are not excluded by default and `EntityFormCapture` keeps them in the base look |

**Notes**

- The marks of `NbtTrackId` (`@b`, `@s`, `@c`) and the plain factories are only read now, for what MD2 wrote.
- The data tracks (`mob_data`) are unchanged.
- The check of 26.8 looks only at the keys that **became** absent since the last time the entity was given the
  tracks, so a key that the game always writes (and that a user marked absent) does not make a new entity at every
  change.
- A key that shows up for the first time is now absent before its first keyframe in the playback, which closes the
  limit of section 24; a key that disappears now disappears, with the recreation as the fallback.

**Not done / to know**

- There is no editor for a keyframe of this factory yet (a value and an "enabled" toggle): the tracks are still not
  shown in the timeline, so nothing can be edited by hand until MD5.
- `readNbt` with `SleepingX/Y/Z` sets the sleeping pose of the entity, which is wanted; `LivingEntity` also moves an
  entity to its bed when it is not in its first update. The position is kept after each read, but if the render
  entity counts as past its first update the first read could still show it in the bed for a frame (not verified).
- The traspaso of Entity Model Features was written from its source (3.3.16, master); the released 1.21.1 jar was not
  opened, and the carry is a no-op if the method has another name there.

**Test for the developer (in this order)**
1. A take without any change in a mob: nothing new in the film and the playback is as in MD4.
2. A villager that sleeps in the middle of a take and wakes up later: asleep at the tick that it fell asleep and
   awake again at the tick it woke up, and moving back in the timeline puts it back asleep.
3. A mob whose `CustomName` is removed in the middle: the name goes at that tick.
4. With EMF and Fresh Animations: the case of 2 or 3 must show no jump of the legs or the body at the tick where the
   entity is made again.
5. A film recorded in MD2 or MD4 (plain tracks): it still plays.

## 28. MD5 results ✅

**What landed** (compiles; `organize_imports` and the 22 language files done; **the UI was not opened in game**, and
none of it can be run in plain Java because it lives in the client source set):

| Piece | Role |
|---|---|
| `KeyframeTrackCatalog.Family.NBT` | a family for the tracks of NBT keys and data entries; `family()` answers it for any id of those two kinds, before it looks at the name of the key |
| `UIKeyframeTrackLayout.arrange` | the family gets a group `NBT` that **starts folded**; the data entries go in a child group `Synced data` inside it. The fold state is the one of every other group (by the id of the group, per replay) |
| `ReplayChannelSheetBuilder.mobTrackSheets` | the tracks are channels of the replay with no property in the form, so the list of the properties of the form never had them: they are added as sheets, sorted by id and only when they are not empty, in the `All` and `Model` categories of a replay whose form is a mob form. The title is the key or the field (data, not text of the editor) |
| `UINbtTrackValueKeyframeFactory` | the editor of a keyframe of the new factory: a toggle "Key is in the NBT" and the value as its kind says (a trackpad, whole for the whole kinds, or a text box for a string or a complex value); registered with the other keyframe editors |
| Strings | `track_group.nbt` ("NBT", the same in every language), `track_group.nbt_data` and `nbt_present`, in the 22 files, sorted by `organize_lang.py` |

**Notes**

- The tracks of the properties `mob_*` that the capture writes (charged, hurt, frozen, dye) were already in the
  list of the form; nothing had to be done so they are not repeated, as the keys they cover never become NBT tracks.
- The tracks written before MD4b (plain integer, string... factories) show in the same group and are edited with
  the editors of their own factories.
- With several keyframes of the track selected, a change in the editor sets them all to the same value (as for any
  non-numeric factory of the editor); the kind of a keyframe cannot be changed here (MD8 adds the kind to "Add NBT key").
- The `Actions` category (its own layout) does not list them.

**Languages.** `organize_lang.py --parity` lists 20 files with missing keys; they were 20 before this phase and none
of the missing keys is one of the three added (the 26 missing keys are of other features). The two translated
strings are short phrases written for this phase, not reviewed by a speaker of each language; the least certain
ones are Arabic, Persian, Hebrew, Urdu, Thai, Azerbaijani, Hungarian, Indonesian and Vietnamese.

**To look at in game:** open a replay with a captured mob that changed (a sheep sheared, a villager that slept): the
`NBT` group is in the track list, folded; opening it shows the keys; a keyframe opens the toggle and the value; the
war turtle chests are in `Synced data`; the group stays folded or open as left when the replay is changed and
changed back.

## 29. MD6 results ✅

**What landed** (compiles; `check_nbt_tracks.py` passes with the new case; **the UI and the capture were not tried
in game**):

| Piece | Role |
|---|---|
| `ValueMobCaptureConditions.excludedNbtKeys` | the saved list of the capture window; it starts with the defaults, and a saved list, even an empty one, takes their place (`ValueStringKeys` got a constructor with a starting set) |
| `MobCaptureSetup` | loads it from the preferences and saves it when the take starts, like the other choices |
| `Replay.excludedNbtKeys` | the list of one replay, saved with the film; the capture copies the list of the take into each mob replay it makes, and the recording of that replay reads **its** list each tick |
| `UIExcludedKeysOverlayPanel` | the list editor, used from both places: add a key by name, take off the selected one, restore the defaults; `Brain`, `attributes`, `Offers` and `Gossips` show the "very large" warning when selected. A key that is never a track (`Pos`, equipment...) or empty is refused (`NbtKeyRules.listKey`) |
| Conditions tab | the button "Excluded NBT keys" |
| Timeline menu | the same entry on the right click over the `NBT` group, its data group or one of its tracks, editing the replay's list |
| Strings | four new ones in the 22 languages |

**Moved to MD7:** "also exclude it" on removing a key, as removing a key is MD7's action.

**What the replay's list does today (to know).** The capture always makes a new replay, so a list edited on a replay
after the take is read by nothing yet: it takes effect in what writes into that replay later, the "NBT → keyframes"
of MD8 and the conversions of MD8b (both say the exclusions of the replay apply). Excluding a key does not remove the
track it already has (MD7 removes it). And the menu entry needs an NBT track to be on: a replay without any has the
global list only.

**Languages.** The same limits as in 28: short phrases written for this phase and not reviewed by a speaker of each
language.

## 30. MD7 results ✅

**What landed** (compiles; `check_nbt_tracks.py` passes; **not tried in game**, and the snapshot and the menu cannot
run in plain Java):

| Piece | Role |
|---|---|
| `NbtTrackMenus` | the three entries of the right click over the `NBT` group, its data group or one of its tracks: excluded keys (moved here from MD6), copy the NBT at the playhead, remove tracks |
| `MobNbtSnapshot` (`film.replays`) | the whole NBT at a tick: the base `mobNbt` (or the legacy string track at that tick) with every NBT track of the tick put over it and the absent keys taken out, built the way the playback does, on a form made for it |
| `FormProperties.removeChannel` | takes a track away as one undoable change |
| `UIRemoveNbtTracksOverlayPanel` | confirmation with the number of tracks and the "also exclude them" choice (the one moved from MD6): the excluded list gets the NBT paths and the `mob_data/<name>` ids |
| Strings | five new ones in the 22 languages |

**Behaviour**

- Removing acts on the track under the cursor and on every NBT or data track with selected keyframes; on the group
  header with nothing selected there is no removal entry. After removing, the channel list and the film entities
  are made again so the removed values do not stay on the preview.
- The copied NBT is what a mob form reads for that tick (the UUID and every other base key included); the data
  tracker entries are not part of an NBT and are not in it.

**Limits**

- The removal and the addition to the excluded list are two changes of the film; undo may take them back one by one.
- The copy goes to the clipboard only (answer of the developer).
- Languages: the same limit as in 28.

## 31. MD8 results ✅

**What landed** (compiles; `check_nbt_tracks.py` with the new paste cases, `check_keyframe_economy.py`,
`check_insert_if_changed.py` and `check_capture_domain.py` pass; **not tried in game**, and the overlay, the clipboard
and the writing into a replay cannot run in plain Java):

| Piece | Role |
|---|---|
| `NbtPaste` (pure) | what a listing writes: keys for tracks, keys that go to a `mob_*` property, and how many are left out |
| `MobNbtKeys` (`film.replays`) | writes an `nbt_value` keyframe by hand, with the value the key had on the tick before when the track is new |
| `MobNbtAliases` | the value a `mob_*` property takes for its NBT key, moved out of the capture so both use it |
| `UIAddNbtKeyOverlayPanel` | "Add NBT key": source NBT key or Tracked data, the list of keys or entries with search, a text field for a new key and the type (byte, short, int, long, float, double, string, SNBT) |
| `NbtKeyEntry` | the three actions: add a key, clipboard NBT to keyframes, base NBT to keyframes, all at the playhead |
| `NbtTrackMenus` | offers them over the NBT group, and anywhere in a mob replay that has **no NBT track yet** (there is no group to click there) |
| Strings | eight new ones in the 22 languages |

**Behaviour**

- The key list is what the mob has at the playhead plus what a new mob of the same type writes. A key can also be
  typed (a custom key of a texture pack); a key that is never a track is refused.
- Adding a key holds what the mob has at that tick from that tick on, and keeps what was before (absent, when the
  key was not there). Adding a key that was on the excluded list of the replay takes it off.
- The clipboard listing writes a keyframe only for the keys that differ from what the mob has at that tick; the
  keys of the listing that are not in it are not removed. The base listing writes every key that is allowed, so it
  makes many tracks (it is the way to split the single NBT of an old film).
- The keys of the excluded list and the ones the capture writes from the entity (`Fire`, `DeathTime`) are left out;
  the ones a `mob_*` property covers are written to that property. A message says how many keys and new tracks.

**Limits**

- A data track added by hand started with the value of a new mob; fixed with MD8b (section 32).
- A replay whose NBT tracks were written by MD2 (ids with marks, plain factories) would get a second track for a key
  added again. Only films of the development builds have them.
- Languages: the same limit as in 28.

## 32. MD8b results ✅

**What landed** (compiles; the four plain-Java checks pass, with the new sample-ticks case; **not tried in game**, and
the conversions and the menu cannot run in plain Java):

| Piece | Role |
|---|---|
| `MobNbtConversion` (`film.replays`) | **To a single NBT track** and **To one track per NBT key**, each one undoable step, with the rules of section 15 (data tracks and excluded keys left alone, base untouched) |
| `NbtSampleTicks` (pure) | the ticks where the listing of the tracks can change: every keyframe, and every tick inside a line, so the single track keeps the motion of the numbers |
| `MobNbtSnapshot.of(replay, tick, skip)` | the NBT of a tick applying only chosen channels |
| `NbtTrackMenus` | "To one track per NBT key" when the single track has keyframes (over the group, its track, or anywhere if there is no NBT track); "To a single NBT track" over the group with two or more key tracks; both ask first |
| `MobNbtKeys.write(..., steps)` | keys written from the single track hold as steps, as the single track did |
| Strings | four new ones in the 22 languages |

**Fixed with it (the limit of section 31, and what was behind it).**

- A data track added by hand now starts with what the mob **shows at that tick**: the value of the track when it
  exists, else the value of an entity made from the NBT of that tick.
- **The capture lost the data entries that a mod mob already had when the take started** (a chest put before
  recording): the client NBT does not say them and the first reading wrote nothing, so the playback showed them off.
  The first reading now writes a keyframe for each entry that differs from what a new mob with the same look holds.

**Limits**

- The single track from lines can have many keyframes (one per tick of a moving number); that is what keeping the
  motion costs.
- The `mob_*` property tracks stay as they are in both conversions: they are not NBT tracks.
- Films recorded before this fix do not have the initial data keyframes; it cannot be recovered from them.
- Languages: the same limit as in 28.

## 33. TP results ✅

**Spike (read, not run).**

- Vanilla 1.21.1: `NbtPredicate.entityToNbt` calls `Entity.writeNbt` (bytecode of `minecraft-merged.jar`).
- ETF 7.1 (the NeoForge build for 1.21 found in the developer's `.minecraft/mods`, same source as the Fabric one):
  `etf$getNbt` reads through `NbtPredicate.getEntityTagToCompare`, the same function, cached for the frame.
- EMF 3.1.1 from the same folder has the public `emf$getVariableMap()`, so the carry of MD4b (26.11) matches that
  build too.

**What landed** (compiles; the mixin target was checked in the remapped jar, `method_5647`; the four plain-Java checks
pass; **not tried in game**):

| Piece | Role |
|---|---|
| `EntityExtraNbtMixin` (client) | every entity can hold extra NBT; appended to the result of `writeNbt`, only when there is some and the setting is on, never replacing a key the entity wrote |
| `ExtraNbtHolder`, `MobExtraNbt` | after the entity of a mob form reads its NBT, the keys of that NBT it does not write itself are worked out and given to it (inside compounds too) |
| `NbtPathOverlay.missing` / `addMissing` | the difference and the merge of two NBT |
| `MobFormRenderer` | exposes the keys when the entity is made and after each reading; hides them before it reads |
| Setting | "Show custom NBT keys to texture mods" (Recording › Mob capture), **on by default**, in the 22 languages |

**Limits**

- ETF gives no variants when the block position of the entity is (0, 0, 0): previews drawn at the origin (the form
  editor) show the plain texture; playing the film does not.
- A mod that reads NBT in another way than `writeNbt` does not see the keys.
- The keys are worked out when the entity reads its NBT: a key the entity starts or stops writing on its own
  between two readings is as it was at the last one.

**Test for the developer.** With ETF in the client, a resource pack with
`assets/minecraft/optifine/random/entity/cow/cow.properties` holding `textures.1=2` and `nbt.1.MyKey=1`, and a
different texture `cow2.png` next to it. A cow form with the key `MyKey` (int) added in the replay shows `cow2` while the
track says 1 and the normal cow while it says 0, during playback; switching the setting off shows the normal cow.

## 34. MD9 — closing ✅

**Checks at closing.** `compileClientJava` and `remapJar` pass; the 101 scripts of `tools/check_*.py` that run without
the game pass (`check_pov_ui` and `check_pov_world` start a game fixture, `check_java_fixture` needs an argument and
`check_model_fog_textures` needs the `PIL` module: not run). The 26 strings the series added are in the 22 languages,
with the same placeholders as English and none left in English. `organize_lang.py --parity` still lists 20 files with
missing keys; none is of this series. **Code removed as unused** (only the checks called it): `NbtKeyRules.aliasOf`,
`FlatNbt.unflatten` / `overlay`, the `NbtTrackId.of` that wrote a kind mark and the getter of the extra NBT.

**In-game checklist** (in the order of what is most likely to fail first; nothing of this series has been seen in game).

| # | Do | Expect |
|---|---|---|
| 1 | Play a film made before the series, and record a take where no mob changes | Both as before; a captured wolf, cat and player keep their look (the UUID is now kept) |
| 2 | Record: shear a sheep in the middle; move the timeline back and forth | Sheared from that tick, wool before it; `mob_nbt/Sheared` in the `NBT` group (folded at first) |
| 3 | A baby animal that grows up in the take | Grows at that tick (`mob_nbt/Age`) |
| 4 | A villager that goes to sleep and wakes up; a mob whose name is removed | Asleep and awake at the right ticks, going back too; no jump of position |
| 5 | A donkey or mule that gets a chest; a villager that changes profession | Both change at their tick |
| 6 | The war turtle (1.21.1 mod): one with a chest before the take, one that gets it during it | Both show the chests; `mob_data/HAS_TIER_n_CHEST` in `Synced data` |
| 7 | A keyframe of an NBT track; the toggle "Key is in the NBT" and the value | The mob follows the edit; the key goes away when the toggle is off |
| 8 | NBT menu: add a key (NBT and tracked data), paste an NBT, base NBT to keyframes, copy the NBT, remove with "also exclude", the excluded list in the replay and in the capture window | Each does what it says; undo takes it back |
| 9 | "To a single NBT track" and back, with undo | The mob looks the same after each, and the data tracks stay |
| 10 | A take with about ten mobs, save and reload the film | No stutter at capture, tracks survive the reload |
| 11 | ETF with a rule `nbt.1.MyKey=1` (section 33) and the setting on and off | The custom key changes the texture during playback |
| 12 | EMF with Fresh Animations on a mob that is made again (a villager that wakes) | No snap of the legs or body |
| 13 | Switch the language and open the NBT menu, the lists and the setting | Every label is translated and reads well |

**Left as known limits** (not blocking): data tracks only for the entries that a mod's class declares; ETF shows no
variant in previews at the origin; OptiFine not verified; the translations of the series are not reviewed by native
speakers; `MobFormRenderer` (about 930 lines) and `MobCaptureRecorder` (about 990, about 985 before the series) are
over the soft limit of 600 to 800 lines per class — the part of the renderer that follows the tracks could move to its
own class after the game test.
