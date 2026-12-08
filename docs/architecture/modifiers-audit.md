# Modifiers code — audit (roadmap line L1)

> **Status:** audit written 2026-12-03. **R0 ✅ to R7 ✅** (2026-12-03/04, sections 6 to 13): the L1 refactor is complete. It is the first step of line L1 of [shaders-and-photon-roadmap.md](../plans/shaders-and-photon-roadmap.md): a prioritized list of what to clean before the shader modifiers API (L3) is built on the same code. The refactor phases in section 5 are a **proposal** for the author to pick from; each picked phase gets its own request.
> Measured at commit `4984ba0b0` (3.0 beta-11).

## 1. Scope and method

- **Scope:** every Java file under a `modifiers` package (`src/main` and `src/client`): **478 files, about 72,900 lines**. The render consumers outside those packages were read where the modifiers reach them (the per-form plans of colour, glint, material and outline).
- **Method:** scripted measurements (sizes by package, exact and structural clone detection, references to every class and method across `src` and `tools/checks`, the rules of `CONTRIBUTING.md`, `instanceof` on concrete modifier types, allocation-prone patterns) and a manual read of the core areas the shader API will touch: the keyframe core, the capability walks and the per-form plans.
- **Not measured:** run-time cost. Every performance item below is a **structural** finding (work repeated or allocated per frame) and needs a measurement before it is claimed (phase R0).

### 1.1 Size by area

| Area | Lines | Files |
|---|---|---|
| `client:ui/timeline` | 9,686 | 33 |
| `client:ui/panel` | 5,728 | 20 |
| `main:keyframes` | 5,532 | 20 |
| `main:trail` + `client:trail` | 6,148 | 51 |
| `main:runtime` | 3,683 | 21 |
| `main:(root)` (migrations, promotion / demotion, ownership) | 3,362 | 20 |
| `main:overlay` + `client:types/overlay` | 4,123 | 39 |
| Variables (`main` + `client`) | 4,199 | 21 |
| Colour (`main:color`, `color/mask`, `client:types/color`) | 3,992 | 40 |
| Everything else | about 26,400 | about 213 |

## 2. What is already in good shape

- **Code style:** no `var`, no `//` comments, no lowercase literal suffixes in the modifiers packages. Only one class goes past 800 lines (`ModifierKeyframePaths`, 839).
- **Little copy-paste:** exact clone detection finds almost nothing across files; the repetition that exists is structural (similar shapes with other names), mostly in the type panels and in a few twin types (Outline / Outline Geometry, Array / Trail).
- **The capability pattern of the effects blueprint** (X0–X4) is in place: Color, Glint, Material, Outline and Outline Geometry collect through capabilities into per-form tables.

So the feeling of "patches on patches" is not about duplicated text. It comes from four structural issues (section 3) that each add work or special cases every time something new is built.

## 3. Findings (prioritized)

### F1 — One stack walk per capability, repeated per call site (performance, structure) — **high**

- Each capability has its own walk (`ColorPlayback`, `GlintPlayback`, `MaterialPlayback`, `OutlinePlayback`, `OutlineGeometryPlayback`, all on `ModifierStackWalk`) and its own client resolver of the same shape (`ColorModifierPlans`, `GlintModifierPlans`, `MaterialModifierPlans`, `OutlineModifiers`, `OutlineGeometryModifiers`).
- **Nothing is cached per frame.** The resolvers are called from many draw sites: `ColorModifierPlans.planOf` from 10 places in 8 files, `GlintModifierPlans.tableOf` / `bodyTableOf` from 22 places, the material table from 4. A model form with colour, glint and an outline can walk its stacks several times per frame, and every Trail or Array copy multiplies that.
- **Every walk prepares the Variables rules again:** `ModifierStackWalk.walk` calls `ModifierRuleHost.prepareForInstance`, which syncs every Formula modifier and runs `ModifierRuleEvaluator.evaluate` over the whole ordered stack, then stores the result in shared state of the maps (`setEvaluationOverrides`). Each walk also allocates the evaluation split, a merged list, a new table, a target record per contribution and the lambdas.
- **Why it matters for L3:** a shader capability would add a sixth walk, a sixth resolver and more call sites.
- **Direction:** one collection per form per frame: a single walk that offers each modifier to every capability it implements, fills all the tables at once, prepares the rules once, and is cached on the form's playback frame (keyed by the frame and the tick) so every draw site reads the same tables. New capabilities register a table instead of adding a walk.

### F2 — The vestigial compact keyframe bank (structure) — **high**

- The track fold blueprint landed "always the `expanded/` bank" (the compact / expanded toggle is gone from the UI and is listed as an anti-pattern), but the data model still carries both banks: `ModifierKeyframeBank.COMPACT`, the per-instance `activeBanks` map persisted as `__active_banks`, and a `bank` parameter threaded through almost every path function.
- Spread: **55 files, 257 references**, 85 calls to `getActiveBank`. Some places still default to `COMPACT` when the maps are `null` (`ModifierScopeWeights`, six times) while `getActiveBank` defaults to `EXPANDED`: harmless today, confusing for anyone adding code.
- `ModifierKeyframeBankSeeder` (289 lines) is no longer referenced at all; `isExpandedBankActive` neither.
- **Direction:** keep the serialized segment `expanded` (no change to saved data), drop `COMPACT` and the active-bank map, and remove the `bank` parameter from the path API; a load step moves any channel still under `compact/` into `expanded/`. Fewer parameters on every keyframe call, one source of confusion less.

### F3 — Dynamic tracks are special cases, and parameters are fixed per type (structure) — **high for L3**

- A type declares its parameters as **string lists per type** (`getAnimatableParams`, `getDopeTrackParams`, `getPerTargetParams`, `getDopeParamGroups`); the panels are built by hand per type.
- Every kind of track that does not fit (pose tracks, texture tracks, block tracks, Variables uids, per-target limb / binding / bone tracks, replay channel / mask / bone tracks, scope and mask weights, Phase) has its **own path builder and extractor** in `ModifierKeyframePaths` and its own handling in the sheet builders (`ModifierPoseTrackSheets`, `ModifierTextureTrackSheets`, `ModifierActionsTrackSheet`...). Texture tracks alone touch 14 files.
- **Why it matters for L3:** a Custom shader or a Photon material has **per-instance** parameters (they depend on the shader file) and a group per material. Today that would be one more special kind of track and one more hand-built panel.
- **Direction:** a per-instance **parameter schema** (id, value type, range, group, label) that the timeline and the panel read to build tracks and rows; the existing special kinds become providers of that schema over time. This is large and is best done as the first phase of L3 (section 5), not as a standalone refactor.

### F4 — Consumers that still know concrete types (structure) — **medium**

Outside each type's own panel and descriptor, these places test concrete modifier classes, against decision X-D1 of the effects blueprint:

| File | Types tested |
|---|---|
| `color/ColorLimitOverflow` | Color Mask, Tint, Paint, Grade |
| `ui/client/ModifierClientDescriptors` | the six colour types |
| `ui/timeline/ModifierKeyframeSheetBuilder` | Overlay Actions, Variables |
| `ui/timeline/ModifierTimelineSidePanels` | Formula, Overlay Actions |
| `ui/timeline/UIModifiersTimelineView`, `ui/timeline/ModifierTextureTrackSheets` | Variables, Texture Transition |
| `ui/stack/UIModifierStackPanel` | Glint |
| `runtime/ModifierReplayOverlay` | Shake |
| `types/variables/ModifierRuleHost` | Formula |
| `ui/framework/.../UIStringKeyframeFactory` | Array |

`ColorMigration` also tests the colour types, which is fine for a migration. **Direction:** move each test behind a capability, a type flag or a descriptor hook, one consumer at a time.

### F5 — Dead code (size) — **low risk, small gain**

- **Unreferenced classes:** `ModifierKeyframeBankSeeder` (289 lines, see F2), `instances/InstanceWalk` (128 lines; the Trail took another route, only the blueprint mentions it), `trail/TrailPreRoll` (46 lines; the blueprint says "nothing uses it now").
- **Methods with no caller** in `src` or `tools/checks`: about 36, for example `ModifierKeyframePaths.extractScopeId / phasePath / extractVariableUid`, `ModifierOverrides.hasSet / applyLink`, `LimbTarget.isOwnerBone / descendInto`, `ModifierScope.isReplayProperties`, `OutlineGeometryTable.hasGlow`, `StepLiveHold.clockTime`, `UIModifiersTimelinePanel.syncFromFilm`, `ModifierTimelineSidePanels.createSingleReplayBindingInspector`, `ModifierTrackDragProcessor.getDraggingId`. The full list is in appendix A.
- **Used only by the checks:** 14 methods (appendix A); keep them while their checks exist.
- **Kept on purpose, although unused:** the composition API of `InstanceDrawState` (`multiplyAlpha`, `multiplyTint`, `addLimbs`, `requestShadow`, `addEffect`) and `ModifierEnv.withInstance`. They are the contract of the copy capability (X3); `addEffect` is the hook a shader effect on Trail copies will use.

### F6 — Rule exceptions (style) — **low**

- **Constructors past the ~150-line limit:** `UIOutlineGeometryModifierPanel` (about 228 lines), `UITrailModifierPanel` (about 193), `UIGlintModifierPanel` (about 165); `ModifierTimelineContextActions.fillSheetActions` and `ModifierPanelScopeChrome.remountFilterChrome` are close (about 148 and 139).
- **Mutable static state** in the modifiers packages: `LiveModifierClock.live`, `trail/ItemTimeShift.delay / frozenKey` (client), `ui/stack/UIModifierStackPanel.savedListHeight`, `color/ColorLimits.compiled` (volatile, set when the shader compiles), since R2 `runtime/ModifierFrameClock` (the frame count of the client), and since R4 the path cache of `keyframes/ModifierKeyframePaths` (a memo). The clocks are shared on purpose; they are noted against the "zero mutable global state" rule, not as bugs.

### F7 — Repeated panel shapes (size) — **medium, overlaps F3**

Structural clone detection pairs the type panels with each other: Glint / Outline / Outline Geometry / Color Mask / Material, Array / Trail / Step, and the colour panels among themselves (sections of style, scope rows, keyed sections). Shared section builders would remove part of it; a schema-driven panel (F3) would remove most of it for new types.

### F8 — Shared helpers missing (size, structure) — **medium, several serve L3**

A second, closer read of the clone pairs and of how the modifiers read and edit their parameters. Each item is a helper that does not exist yet, so every type writes its own copy.

| # | Helper | Repeated today in | Serves L3 |
|---|---|---|---|
| **H1** | **Keyed parameter reads on the modifier** (`value`, `link`, `flag`, `integer`, `choice` at the tick of an evaluation, with the Variables rules in force) | Only the colour types have it (`ColorModifier.value / link`). The others spell out `ModifierParamResolver.resolveXHost(keyContext, maps, instanceId, "id", tick, stored)` each time: Outline Geometry 20 times, Array 19, Glint 16, Outline 14, Step 11, Trail and Texture Transition 10, Material 9 | **Yes**: shader parameters are read the same way; it is also the natural place for the path cache of R4 |
| **H2** | **RGBA colour parameter** (four keyed floats `color_r/g/b/a`, registered together, read as one packed ARGB, written from one) | Glint, Outline, Outline Geometry, Color Glow, Color Paint, Color Tint declare the four values; the same `pack` / `setColor` code is in Glint, Outline, Outline Geometry, Outline Gradient stops and two client panels. `Colors` already has the channel getters | **Yes**: colour is a common shader parameter type |
| **H3** | **Animatable scope split** (with no keys use the stored scope; otherwise read the form and limb weights, skip what is below the epsilon, and visit each part with its weight and `LimbReach`) | Glint and Material in the same shape; the Shake and Overlay appliers in their own way; the six `ModifierScopeWeights` overloads that pick the bank (F2) | Yes, for surface and masked shaders with Form / Limb scope |
| **H4** | **Exposed variable factory with a lang prefix** (`instance(prefix, id, type, default)` building the name and description keys) | The identical private `instance(...)` / `variable(...)` in `OutlineVariables`, `OutlineGeometryVariables`, `CopyVariables`, `ShakeVariables`, `StepVariables`, `TrailVariables` | No |
| **H5** | **Keyed controls in panels** (`keyedFloat`, `keyedToggle`, `keyedColor` in `UIModifierPanel`, writing to the animatable sink when there is one and to the modifier otherwise) | The identical private `floatTrackpad(param, write)` in the Array, Glint, Outline, Step and Trail panels, a `toggle` in the Texture Transition panel; direct sink writes in 15 panels | **Yes**: the first step towards the schema-driven panel of F3 |
| **H6** | **Generator support** (the instance-source adapter, `modifier()`, the legacy `propagate` key moved to `include_body_parts` in `fromData`) | Array and Trail (modifier, type and client descriptor) | No |
| **H7** | **Defaults plus `with…` copies instead of telescoping overloads** | `OutlineGeometryStyle` (494 lines, 9 constructors / `of` overloads, one added per new field) and `TrailSettings` (334 lines, 7 constructors) | No |
| **H8** | **Option enums** (id, `OPTIONS`, clamped `fromIndex`) | `ArraySpace`, `ArrayObjectMode`, `ArrayFitType`, `TrailFreezeMode` and other option enums of the modifiers | No (optional) |
| **H9** | **One binding-from-sheet builder** parameterized by kind | `ModifierClipBindingFromSheet` and `ModifierReplayBindingFromSheet` differ only in the binding kind, the path and the family | No |

## 4. Expectations

- **Size:** dead code about 450–700 lines; the compact bank about 300–600; one walk per form about 200–400 net; shared panel builders about 300–800; the helpers of F8 about 900–1,300 (H7 alone 300–400). In all roughly **2,200–3,800 lines (3–5 % of the modifiers code)**. Less than the 5–10 % guessed before the audit: the code is not duplicated text, it is complex.
- **Performance:** the real candidate is F1 (repeated walks and rule evaluations per frame, multiplied by copies). The path strings built on every keyed read (`ModifierKeyframePaths.path`, a concatenation and a hash per read) are a second, smaller one. Both need numbers first.
- **The main gain is for L3:** after F1, F2 and F4 a new capability plugs in without a new walk, without the bank parameter, and without consumers that need to learn its type.

## 5. Proposed refactor phases

Each phase keeps the behaviour identical and is checked like the X0–X4 series (plain-Java checks where the domain allows it; golden comparisons of the tables and plans before and after). **Risk to keep in mind:** several series are still waiting for their in-game checklists (MI, TX, OV, MR, Array...); passing at least those first makes any later bug easy to attribute.

| Phase | Content | Level | Risk |
|---|---|---|---|
| **R0** ✅ | Measurement: debug-only counters of walks, rule evaluations and keyed reads per frame (and their time), logged on demand; a heavy test scene (many forms, a Trail with copies, Variables rules) for the author to run | Low | Low |
| **R1** ✅ | Remove the dead code of F5 (not the kept API, not the check-only methods) | Low | Low |
| **R2** ✅ | One collection per form per frame (F1): single walk, rules prepared once, tables cached on the playback frame, resolvers reduced to a read of that cache | High | Medium-high (every coloured / glinted / outlined draw goes through it) |
| **R3** ✅ | Remove the compact bank (F2), with the load step for `compact/` channels | Medium | Medium (55 files, saved data) |
| **R4** ✅ | Cached parameter paths per modifier instance (no string built per keyed read), if R0 shows it matters | Low | Low |
| **R5** ✅ | Consumers of concrete types behind capabilities or descriptor hooks (F4), one consumer per step | Medium | Low-medium |
| **R6** ✅ | Panel helpers: the keyed controls of H5, then split the long panel constructors (F6) and extract shared section builders (F7) | Low-medium | Low |
| **R7** ✅ | Domain helpers of F8: H1 (keyed reads) and H2 (RGBA parameter) first, then H3, H4, H6, H7, H9; H8 only if it comes cheap | Medium | Low-medium |
| *(L3-1)* | The per-instance parameter schema (F3), as the first phase of the shader API rather than here | High | Medium |

**Suggested order:** R0 and R1 first (cheap, and R0 tells whether R2 and R4 pay off), then R2 (the change L3 benefits from most), R3, R7 (H1 and H2 before R4, which caches inside H1), R5, R6. R4 only if R0 supports it.

## 6. R0 — measuring ✅

**What was added:** `mchorse.bbs_mod.modifiers.ModifierProfiler`, debug-only counters that cost nothing while off (every call returns on a constant).

- **Timed sections:** the pose walk (`ModifierPosePlayback.applyOrdered`), the five capability walks (`ColorPlayback`, `GlintPlayback`, `MaterialPlayback`, `OutlinePlayback`, `OutlineGeometryPlayback`) and the rule preparation (`ModifierRuleHost.prepareAtPresent`). A walk's time includes the rules it prepares.
- **Counted sections:** keyed reads (every `ModifierKeyframeResolver.resolve*`) and keyframe paths built (`ModifierKeyframePaths.path`).
- **Report:** `BBSRenderingWorldPass.onWorldRenderEnd` closes a frame; every 5 seconds a block starting with `Modifier profile:` goes to the log with the frames, the fps and, per frame, the count of each section and the time of the timed ones.
- **Check:** `python tools/check_modifier_profiler.py` (window, per-frame averages, reset after a report).

**How to run it (for the author):**

1. Start the client with the JVM argument `-Dbbs.debug.modifierProfile=true`, or with the environment variable `BBS_DEBUG_MODIFIER_PROFILE=true` (for `./gradlew runClient` the variable must be set before Gradle starts; stop a running daemon with `./gradlew --stop` first).
2. Build a heavy scene in a film, for example:
   - 10–20 model forms (some with body parts) carrying a Color Tint or Paint, a Glint and an Outline (Visual or Geometry);
   - one of them with a **Trail** of 20–30 copies (or an Array of the same size) placed **before** the colour, glint and outline modifiers, so every copy runs them;
   - a **Variables** modifier with a few rules (for example on the Trail copies' opacity) and a Math modifier;
   - some keyed parameters on each modifier.
3. Play the film for about 20 seconds (and once more while scrubbing), then close the game.
4. Copy two or three `Modifier profile:` blocks from `run/logs/latest.log` (one while playing, one while still) and the fps you saw without the property.

**First measurement (2026-12-03, steady playback, about 16 fps = 61 ms per frame, no shader pack).** Scene: a film whose heaviest part is a Trail of about 10 copies combined with an Array of 6–8 copies (nested generators multiply: roughly 60–80 copies), plus a good number of other forms in the world. With roughly 100–120 forms drawn, that is about 18–20 walks and 17 rule preparations per drawn form per frame. Per frame:

| Section | Count | Time |
|---|---|---|
| Pose walks | 815 | 1.3 ms |
| Colour walks | 359 | 0.75 ms |
| Glint walks | 231 | 0.9 ms |
| Material walks | 240 | 0.05 ms |
| Outline walks | 172 | 0.05 ms |
| Outline geometry walks | 339 | 0.4 ms |
| Rule preparations | 1,890 | 3.3 ms |
| Keyed reads | 13,690 | (not timed) |
| Keyframe paths built | 13,500 | (not timed) |

Reading: about 2,150 walks and 1,890 rule preparations per frame. The rules are most of the walk time (the walk times include them) and the largest single item, about 3.3 ms (5 % of the frame). Nearly every keyed read builds a path string (13,500 per frame). The modifiers runtime as a whole is about 4–5 ms of the 61 ms frame: the rest of the frame (drawing, passes, the pack) is outside what this profiler measures, so R2 and R4 lower CPU work and garbage but are not the main lever for this scene's frame rate. With R2 the rules would be prepared about once per drawn form (around 100–120 per frame instead of 1,890). The frame rate of nested generators is driven by drawing every copy (model, outline shells, glint and glow passes); measuring that is a separate step (a render profiler such as the Spark mod, or timers around the copy renderer and the effect passes).

**What the numbers decide:** many walks or rule preparations per frame (compared with the number of forms and copies on screen) support R2; many keyframe paths built per frame support R4. Without numbers, R2 and R4 stay as they are planned.

## 7. R1 — dead code removed ✅

- **Classes deleted:** `ModifierKeyframeBankSeeder`, `instances/InstanceWalk`, `trail/TrailPreRoll` (463 lines).
- **Methods deleted:** the 28 of appendix A marked unused, plus 3 that became unused with them (`ModifierKeyframeMaps.hasNonEmptyChannelsForBank`, `OutlineGeometryModifier.getFaceColor`, the private `ModifierReplayCompanionWeights.hasKeyAt`) and their imports: about 420 lines in 24 files.
- **Kept:** the composition API of `InstanceDrawState`, `ModifierEnv.withInstance`, and the 14 methods only the checks use.
- **Checked:** `compileJava` and `compileClientJava` pass; the 20 checks that touch the edited classes pass (Action Overlay, Array, colour migration and modifiers, copy dissipation, Formula ×4, Glint, held choice keys, limb variable ids, Math pose, own time, type contract, Outline, Outline Geometry, outline migration, visual gradient, Overlay Pose).
- The blueprints that mention the deleted classes (`modifiers-instances-variables-trail-blueprint.md`, `modifiers-keyed-component-mask-blueprint.md`, `outline-modifier-blueprint.md`) keep the names as history.

## 8. R2 — one collection per form per frame ✅

**What changed:**

- **One walk for every table capability.** `ModifierCapabilityCollect` walks the stacks once (`ModifierStackWalk#walkMask`, the capabilities of each modifier as bits) and fills the colour, glint, material, Visual outline and Geometry outline tables in stack order, into a `ModifierCapabilityTables` record. The five `*Playback` classes of those capabilities are gone; `ModifierStackWalk#walk` (one predicate) stays for the other users.
- **Tables reused per arming and frame.** The result is kept on the form's playback frame (`ModifierFrameCache`) with the frame of the client (`ModifierFrameClock`, advanced at the head of `GameRenderer#render`), the **generation** of the playback frame (bumped by every change of what the modifiers are evaluated with: `set`, `clear`, the instance, the per-modifier ticks, the sides of a Trail, the replay, the real tick), the tick and the colour limits. Every draw of the same arming in the same frame reads the same tables; a Trail copy re-arms the frame, so each copy collects its own.
- **Rules prepared once per arming and frame.** `ModifierRuleHost#prepareForFrame` evaluates the Variables rules once and keeps the result; the pose walk and the capability walk of the same arming put it back on the maps (another form may have replaced it in between). The Math and Replace modifiers are still synced every time, as before.
- **Resolvers reduced to a read.** `ColorModifierPlans`, `GlintModifierPlans`, `MaterialModifierPlans`, `OutlineModifiers` and `OutlineGeometryModifiers` read `ModifierFrameTables#of` (client); their call sites did not change.
- **Hosts without frames** (the server, the plain-Java checks) never reuse: the cache needs the client to have advanced the clock once.
- **Profiler:** the five walk sections became `capability walks`, with `capability tables reused` and `rule results reused` next to `rule preparations`.
- **`ModifierFrameClock`** is a counter shared by the client, like `LiveModifierClock` (noted with F6).

**Checked:** `compileJava` and `compileClientJava` pass; `tools/check_modifier_capability.py` (new) checks that the single walk gives the same tables as one walk per capability, the reuse and its invalidation (same frame and arming, a new arming, a new frame, no frames), and one rule preparation reused by the next walk; the other 68 plain-Java checks pass (two that fail do not touch the modifiers: one needs the Python PIL module, the shared library check fails on a concurrent merge of the storage).

**Measured in game (2026-12-04, the same kind of scene, steady playback, 21–27 fps), per frame:**

| Section | Before R2 | After R2 |
|---|---|---|
| Pose walks | 815 (1.3 ms) | 505–528 (0.6–0.8 ms) |
| Capability walks | 1,341 in five walks (about 2.2 ms) | 107–112 (0.6–0.8 ms) |
| Capability tables reused | — | 776–809 |
| Rule preparations | 1,890 (3.3 ms) | 360–420 (1.3–1.5 ms) |
| Rule results reused | — | 505–528 |
| Keyed reads / paths built | 13,690 / 13,500 | about 5,800 / 5,800 |

The scene drew fewer pose walks than the first measurement, so the counts are compared as ratios: capability walks went from about 1.6 per pose walk to 0.2, rule preparations from 2.3 per pose walk to about 0.75, and the keyed reads fell with the walks. The modifiers runtime went from about 6–7 ms to about 3 ms per frame. No error in the log.

## 9. R3 — the compact bank removed ✅

**What changed:**

- `ModifierKeyframeBank` is gone. Every path builder of `ModifierKeyframePaths` lost its `bank` parameter and builds under `expanded/` (`BANK_SEGMENT`); `bankPrefix(instanceId)` is the prefix of the parameters of an instance; `extractBank` is gone. The parsers still accept a `compact/` segment (`LEGACY_COMPACT_SEGMENT`), so a path from an old save or the clipboard is still understood.
- `ModifierKeyframeMaps` lost the active banks (`getActiveBank`, `setActiveBank`, `ensureExpandedBank`) and no longer writes `__active_banks`.
- **Load step:** when a save still has the old banks, the maps read it as it played. An instance whose active bank was `compact` gets its compact channels (and field expressions) moved to `expanded/`, replacing the expanded ones; the compact channels of every other instance were never played and are dropped. Nothing of the old bank is written back.
- The callers (about 70 files, the checks included) lost the bank locals, parameters and arguments; ten overloads that only filled in the active bank (in `ModifierScopeWeights`, `ModifierTargetWeights`, `ModifierComponentMaskWeights`) collapsed into the method they called. The loops over both banks in `ModifierBodyPartDemotion`, `ModifierBodyPartPromotion` and `ModifierTargetRelink` now run once.
- Code: 944 lines removed and 537 added, the load step and the new check included.

**Checked:** `compileJava` and `compileClientJava` pass; `tools/check_modifier_compact_bank.py` (new) checks the paths, the load of a save with both banks (the played bank wins, the unplayed one is dropped, expressions follow, a second load keeps the result) and that nothing of the old bank is saved; the other 70 plain-Java checks pass, except the two unrelated ones of section 8. Not seen in game: an old film whose modifiers were keyed while the compact bank existed should play the same.

## 10. R4 — parameter paths cached ✅

R0 showed a path string built for almost every keyed read (13,500 per frame before R2, about 5,800 after). `ModifierKeyframePaths#path` now builds `instances/<id>/expanded/<param>` once per instance and parameter and hands the same string back from a cache (`ConcurrentHashMap` by instance, then by parameter; it starts over past 4,096 instances, so a long session does not grow without end). No allocation per read, and the string keeps its cached hash for the lookup of the channel. The profiler's `keyframe paths built` now counts only the paths really built, so in game it should fall to almost nothing next to `keyed reads`.

It is done inside the existing builder, ahead of H1 (R7): when H1 brings the keyed reads onto the modifier, they go through this same cached builder. The cache is a memo of a pure function shared by every thread, noted with F6.

**Checked:** `compileJava` and `compileClientJava` pass; `tools/check_modifier_path_cache.py` (new) checks the text, that the same string is handed back (also for equal but distinct strings), invalid inputs, and the reset past the limit; the other plain-Java checks pass, except the two unrelated ones of section 8. Not measured in game.

## 11. R5 — consumers of concrete types behind hooks ✅

| Consumer | Before | Now |
|---|---|---|
| `color/ColorLimitOverflow` | tested Tint, Paint and Grade for their place in the shader and for neutral values | `ColorModifier#shaderKind()` and `#isNeutral()`, overridden by the three effects |
| `types/variables/ModifierRuleHost` | synced only `FormulaModifier` | `Modifier#sync(List)` (no-op by default; the Formula modifiers override it) for every modifier |
| `runtime/ModifierReplayOverlay` | `ShakeModifier` or `FormulaModifier` with transform bindings | the channel capability (`IChannelModifier`), which they implement |
| `ui/timeline/ModifierKeyframeSheetBuilder` | `OverlayActionsModifier` (fold default and actions track), `VariablesModifier` | `IModifierType#hasActionsTrack()` and `#hasVariableTracks()` |
| `ui/timeline/ModifierTimelineSidePanels` | `OverlayActionsModifier` (fields of an actions key) | `IModifierType#hasActionsTrack()` |
| `ui/timeline/UIModifiersTimelineView` | listed the declared variables of a `VariablesModifier` in the track shape | `Modifier#appendTrackShape(StringBuilder)` |
| `ui/stack/UIModifierStackPanel` | set the UV mapping of a new `GlintModifier` on a label | `Modifier#configureForForm(Form)` |
| `UIStringKeyframeFactory` | read `ArrayModifier#objectReplay` | the `object_replay` value of the modifier that owns the track, by its id |

**Kept on purpose** (code of the type's own family, not a consumer that must learn new types): `ModifierClientDescriptors` (the registration table, one descriptor per type), the colour mask count in `ColorLimitOverflow` and the `ColorModifier` base, the formula judge of the formula key factory, the cast inside the Variables track appender and the block track of `ModifierTextureTrackSheets` (both run only for their own type), and `ColorMigration`.

**Behaviour:** identical, except that the Replay overlay now also offers its walk to the other channel modifiers (Texture Overlay, Math and Replace already were Formula); a Texture Overlay has no transform bindings in its editor, so nothing changes in practice.

**Checked:** `compileJava` and `compileClientJava` pass; the plain-Java checks pass, except the two unrelated ones of section 8. Not seen in game: a Glint added to a label still maps on its UV, Action Overlay and Variables tracks still list and fold as before.

## 12. R6 — panel helpers and long constructors ✅

- **Keyed controls in the base panel (H5).** `UIModifierPanel#keyedFloat(Class, param, write)` and `#keyedToggle(Class, label, param, write)`: they write a key through the animatable sink while the panel edits keys and the stored value otherwise, and wire the key markers. The six private copies of `floatTrackpad` (Array, Glint, Outline, Outline Geometry, Step, Trail: 45 uses) and the toggle of the Texture Transition panel go through them; Outline Geometry keeps a one-line `floatTrackpad` for its gradient and transform editors, which live beside it.
- **Long constructors split (F6).** The limits, tips, option labels and key markers of the controls moved into `configureControls()`; the fields stay `final` and are still made in the constructor. Outline Geometry also got a `storedToggle` helper for its four stored toggles and `mountTextureRow()`. Constructors now: Outline Geometry 229 → 138 lines, Trail 194 → 148, Glint 166 → 132.
- **Not done here:** broader shared section builders (F7). With the keyed controls shared, what is left of the repeated panel shapes is their layout, which the schema-driven panel of F3 (first phase of L3) replaces; building another layer now would be thrown away.
- Code: 337 lines removed, 247 added.

**Checked:** `compileClientJava` passes; the plain-Java checks pass, except the two unrelated ones of section 8 (no check covers the panels). Not seen in game: the edited panels (Array, Glint, Outline, Outline Geometry, Step, Trail, Texture Transition) should look and write exactly as before, keys and stored values.

## 13. R7 — domain helpers of F8 ✅

| Helper | Done | Where |
|---|---|---|
| **H1** keyed reads on the modifier | ✅ | `Modifier#keyedFloat`, `#keyedFlag` (with the context, maps and tick, or with a `ModifierEnv`), `#keyedLink`, `#keyedBlend`. 98 calls of `ModifierParamResolver.resolve…Host(context, maps, id, …)` inside the modifiers became one of them; the colour types lost their own `value`/`link`/`blend`/`flag`. The static appliers that read another modifier's parameters (Overlay, Formula, Shake, `TrailFactors`) keep the resolver. |
| **H2** RGBA colour parameter | ✅ | `ModifierColor` (`pack`, `set`, `red`/`green`/`blue`/`alpha`) and `Modifier#keyedColor(context, maps, prefix, tick, r, g, b, a)`. Glint, Outline, Outline Geometry (main colour and faces), the gradient stops and two client panels lost their own `pack`/`channel` and unpacking. The four `color_*` values stay as they were, so saved data does not change. |
| **H3** animatable scope split | ✅ | `ModifierScopeSplit#forEach`, used by Glint and Material (the stored scope with no keys, else the form and limb weights above the epsilon). The Shake and Overlay appliers have their own shapes and stay. |
| **H4** prefixed exposed variables | ✅ | `ExposedVariable#prefixed(prefix, id, type, default)`; the six identical private wrappers are gone (62 calls). |
| **H6** generator support | ✅ | `GeneratorModifier` (its own `CopyGenerator`, `copiesBodyParts` from `include_body_parts`, the legacy `propagate` key); Array and Trail extend it. |
| **H9** one binding-from-sheet builder | ✅ | `ModifierReplayBindingFromSheet#numeric`, used by the replay and the clip builders. |
| **H7** defaults with copies instead of telescoping overloads | Not done | Only the full form of `OutlineGeometryStyle` and `TrailSettings` is used by the mod; the short overloads serve the checks. Defaults plus one `with…` per field would add about as many lines as they remove. Worth doing only when one of the records gets a new field. |
| **H8** option enums | Not done | Optional in the plan; the four enums are short and not worth a shared utility. |

- Code: 505 lines removed, 440 added (three helper classes included).

**Checked:** `compileJava` and `compileClientJava` pass; the plain-Java checks pass (Glint, Outline, Outline Geometry, visual gradient, Array, Trail, colour, Formula, rules and the rest), except the two unrelated ones of section 8. Not seen in game.

## Appendix A — unreferenced methods

Unused in `src` and `tools/checks`:

`effects/ModifierEnv.withInstance` (kept, see F5) · `effects/InstanceDrawState.multiplyAlpha / multiplyTint / addLimbs / requestShadow / addEffect` (kept) · `instances/ExposedVariableRegistry.clearExtras` · `instances/InstanceContext.getAlpha` · `instances/InstanceWalk.countInstances` · `keyframes/ModifierComponentMaskWeights.resolveAllKnown` · `keyframes/ModifierKeyframeBankSeeder.seedOnceIfEmpty` · `keyframes/ModifierKeyframeColumnSync.moveOtherDopeParams` · `keyframes/ModifierKeyframeCompanionMove.moveBy` · `keyframes/ModifierKeyframeMaps.isExpandedBankActive` · `keyframes/ModifierKeyframePaths.extractScopeId / phasePath / extractVariableUid` · `keyframes/ModifierReplayCompanionWeights.seedBindingWeightsAtTick` · `keyframes/ModifierScopeWeights.exclusivePair` · `keyframes/ModifierTargetWeights.collectVisibleKeyedLimbPaths` · `math/ModifierMathBuilder.setCopyTime` · `model/LimbTarget.isOwnerBone / descendInto` · `model/ModifierScope.isReplayProperties` · `outlinegeometry/OutlineGeometryModifier.getFaceColors` · `outlinegeometry/OutlineGeometryTable.hasGlow` · `overrides/ModifierOverrides.hasSet / applyLink` · `step/StepLiveHold.clockTime` · `trail/TrailAxisTable.getSteps` · `trail/TrailLazyAxis.getTable` · `types/overlay/UIOverlayTransformGrid.fillR2` · `ui/limb/UIModifierLimbSelector.isShowingHidden` · `ui/timeline/ModifierTimelineSidePanels.createSingleReplayBindingInspector` · `ui/timeline/ModifierTrackDragProcessor.getDraggingId` · `ui/timeline/UIModifiersTimelinePanel.syncFromFilm`

Used only by `tools/checks`:

`color/ColorPassPlan.luminousOnly / withoutLuminous` · `color/mask/ColorMaskLayer.usesTexture` · `glint/GlintTable.equipmentStyles` · `instances/ExposedVariableRegistry.findVariable` · `instances/LimbVariableId.toTarget` · `keyframes/ModifierKeyframeColumnSync.moveChildrenWithParent` · `outline/OutlineTable.styleOf / distinctStyles` · `outlinegeometry/OutlineGeometryModifier.remapGradientStops / gradientDefault / gradientPart / getGradientColor / setFaceColors`

The list comes from a name search; a method reached only by reflection or by a name built at run time would show here too. Each removal is confirmed by compiling.
