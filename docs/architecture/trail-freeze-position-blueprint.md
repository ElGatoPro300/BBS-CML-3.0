# Trail — freeze the position, keep the pose running — blueprint

> **Status:** **Implemented; blueprint signed off in conversation (2026-11-01).** **FP0 ✅** (domain, setting, variable, strings, isolated check), **FP1 ✅** (film adapter), **FP2 ✅** (live forms and preview), **FP3 ✅** (panel button), **FP4 ✅** (guide and closure). **All phases implemented; in-game verification pending** (section 6). Written from a read of the code; nothing run in game. Phases **FP0–FP4** (section 5), one per request.
> **Related:** [modifiers-instances-variables-trail-blueprint.md](modifiers-instances-variables-trail-blueprint.md) (time model D14–D17, baked poses T1c, anchors), [how-to-modifier-trail-variables.md](how-to-modifier-trail-variables.md) (operator guide), [modifiers-rule-time-blueprint.md](modifiers-rule-time-blueprint.md) (`var.copy.time`, `var.copy.life`), [step-interpolation-modifier-blueprint.md](step-interpolation-modifier-blueprint.md) (the other owner of the time of the pose).

---

## 1. Problem and goal

A copy of a Trail has **one clock**. A copy that follows the form shows it at `now - age`: its position, its pose and its procedural animation all come from that past instant, so the copy walks the path the form walked. A **Freeze** stamp shows it at the instant it was left behind and that instant never changes: the position stays where it was, but so does everything else. The pose is replayed from the baked history at that instant (`TrailCopies.bakedAt`), and the procedural animation of a mob from its recorded state (`TrailCopies.mobStatesAt`), both read at `time + poseShift` with `time` fixed. A stamp is a photograph.

What cannot be done today: **leave a copy at the place where it was generated and still let the pose and the procedural animations of the form run** (the walk cycle of a mob, the idle of a model, the IK and the physics). The anchors of the Freeze (world, follow position, follow all) decide *where* a stamp is drawn, not whether its pose runs. The `time` rule of the Variables modifier moves the tracks of one modifier, never the animation of the form (D-T2 of the rule-time blueprint). The Step Interpolation separates the time of the movement from the one of the pose, but for the whole form, not for the copies only.

Goal: a **Freeze mode** on the Trail with two values:

| Mode | Position and anchors | Pose, procedural animation, properties |
|---|---|---|
| **Full** (today, default) | the instant the stamp was left | the same instant (a photograph) |
| **Position only** | the instant the stamp was left | **the present**, as the original shows them |

With Position only a copy stays where it was generated and moves like the form does now: it walks in place if the form walks, keeps its idle, its IK and its physics. It is still a Trail copy: it fades, drops out after `copies * interval` ticks, can be drawn with a different scale or offset, and all the rules of Variables work on it.

## 2. Terms

| Term | Meaning |
|---|---|
| **Place time** | The instant a copy's position, angles and anchors are read at. Today `TrailInstance.time()`. For a stamp: the snapshot instant. |
| **Pose time** | The instant a copy's pose, procedural animation and properties are read at. Today the same as the place time plus the Step shifts (`poseShift`, `propertiesShift`, `transformShift`). New: it can differ from the place time. |
| **Photograph** | A Freeze stamp whose pose time equals its place time (mode Full). |
| **Live pose** | A stamp whose pose time is the present (mode Position only). |

## 3. Decisions to lock

| # | Decision |
|---|----------|
| D-F1 | **One new enum, `freeze_mode`: Full (0) / Position only (1).** Default Full, so nothing existing changes. It only matters for a copy that is frozen at the instant it represents (`TrailInstance.frozen()`); a following copy ignores it. |
| D-F2 | **Stored like `anchor`, overridable per copy by a rule.** Not keyed (an integer enum has no key channel); it is also an exposed instance variable (`freeze_mode`, enum), so a Variables rule can set it per copy (`var.index`, `var.copy.life`, ...). The effective value goes into the instance like `anchor` does (`TrailVariables`, `TrailPlanner`). |
| D-F3 | **The planner exposes the pose time.** `TrailInstance` gains `poseTime()` (double): equal to `time()` for a following copy and for Full; equal to the present (`tick`) for a frozen copy in Position only. The adapters read position, angles and anchors at `time()` and everything of the pose group at `poseTime()` plus their existing Step shifts. The two cannot disagree because the adapters take the value from the instance, not from the settings. |
| D-F4 | **What stays at the place time:** the entity position and angles, the anchor to another entity, the shadow position, the light level, the distance and threshold factors. **What goes to the pose time:** the baked pose of model forms (T1c), the mob animation state, the form properties and the form transform that animate (`applyProperties`, `FilmModifierPlayback.apply`), the modifiers *before* the Trail that shape the copied state. See the table of section 4.2; the exact split is settled in FP1. |
| D-F5 | **`var.copy.time` and `var.copy.life` do not change.** They stay the place time and the age of the stamp: the Pose Overlay rules of the rule-time blueprint (`16 + var.copy.life`) keep their meaning. A new context value is *not* added: the pose time of a live stamp is simply `var.tick`. |
| D-F6 | **Opacity, fade and lifetime do not change.** A Position-only stamp fades with its age and drops out like any stamp (`TrailTransition`, `fade`, `copies * interval`). |
| D-F7 | **No history is needed for the live pose.** A live-pose copy draws what the original is about to draw; it does not read the baked history for the present. How the adapters get that pose is the main risk and is settled in FP1 (section 4.3). |
| D-F8 | **Nested Trails:** the mode of the innermost frozen level decides the pose time of the composed copy, like the anchor does (`TrailNesting#compose`). |
| D-F9 | **Hosts:** film replays, live forms and the form-editor preview, the three adapters. In the form-editor preview a stamp is a copy of the form at an earlier preview clock, so Position only shows the form's present pose at the earlier place. |

## 4. Design

### 4.1 Domain

- `TrailFreezeMode` (enum, domain, zero-UI): `FULL`, `POSITION`, with ids for saving and options for the catalog (as `TrailAnchor`).
- `TrailModifier`: `freeze_mode` (`ValueInt`, 0..1) beside `anchor`; `TrailSettings` gets the stored value (the constructor chain grows by one, as it did for `anchor`).
- `TrailVariables`: the instance variable `freeze_mode` (enum, default from the settings), localized name, description and enum option labels.
- `TrailPlanner`: resolves the effective mode through `value(base, overrides, generator, FREEZE_MODE)` like `anchor`, and builds `TrailInstance` with `poseTime = frozen && mode == POSITION ? tick : time`. `TrailNesting` composes it (D-F8).
- `TrailInstance#poseTime()` with the existing constructors defaulting it to `time` (nothing else changes for code that does not read it).

### 4.2 Adapters: what reads which time

| Value | Today (copy at `time`) | Position only |
|---|---|---|
| Entity x, y, z, angles (`applyEntityTransformOverlays`) | `time + shift` (film: minus the tick of the lag, see T1d) | unchanged |
| Anchor to another entity, shadow, light | place of the copy | unchanged |
| Baked pose (`bakedAt`) | `time + poseShift` | `poseTime + poseShift` |
| Mob state (`mobStatesAt`) | `time + poseShift` | `poseTime + poseShift` |
| Form properties (`applyProperties`) and the form modifiers (`FilmModifierPlayback.apply`) | `time` | `poseTime` |
| Modifier ticks (`TrailTiming#modifierTicks`) | `now - ages` | unchanged (the rules and the Overlays of the copy keep the copy time, D-F5) |

`TrailFilmRenderer#drawCopy`, `TrailLiveRenderer#draw` and `TrailPreviewRenderer` each take `poseTime` from the instance. In the film the Step shifts (`poseShift`, `propertiesShift`, `transformShift`) are relative to `lead` and stay as they are.

### 4.3 The live pose of a copy drawn before the original (the main risk)

The copies are drawn **before** the original, and the baked history is recorded by the original's draw (T1c: "only the original's draw records"). So when a copy asks for the pose at the present, that sample does not exist yet, and `poseBake.at(now)` can return `null`; with `null` the copy is solved the ordinary way, which runs the animator, IK and **physics** of the live renderer once more in the same frame (the stepping the bake was introduced to avoid). Options, to be decided in FP1 with a check and then in game:

1. **Newest baked sample.** Read the history at its last recorded time (the previous frame): one frame late, no extra solving, no physics stepping. Preferred.
2. **Solve it live.** Exact, but steps the simulation twice per frame (visible as jitter or faster physics).
3. **Draw the live-pose copies after the original,** reading what it just recorded. Exact and free, but changes the draw order (the original on top stops being guaranteed) and the depth sorting of fading copies.

### 4.4 UI

- `UITrailModifierPanel`: an option button `Freeze: Full / Position only` (like the anchor button), shown only while Freeze is on or whenever the freeze fields show, with a tooltip.
- The "?" catalog lists `freeze_mode` with its option labels (the contract check requires a label for each enum option).
- Strings in every supported language, with the translations reviewed as the localization rule requires.

## 5. Phases

One phase per request; each compiles, its checks pass and it is checked in game before the next. Reasoning levels: **low / medium / high / very high**.

| Phase | Reasoning | Content | Check |
|-------|-----------|---------|-------|
| **FP0** ✅ | **Medium** | Domain: `TrailFreezeMode`, `freeze_mode` on `TrailModifier` and `TrailSettings`, the exposed enum variable with its strings and option labels, `TrailPlanner` resolving it per copy and filling `TrailInstance#poseTime()`, `TrailNesting` composing it. No adapter reads it yet. Isolated check. | Following copies and Full keep `poseTime == time`; a frozen copy in Position only has `poseTime == tick`; a rule sets the mode per copy; nested Trails compose; `check_modifier_type_contract.py` still reports only its known failure. |
| **FP1** ✅ | **High** | Film adapter: `drawCopy` reads the pose group at `poseTime` and the place at `time`; settles the question of 4.3 for the film (reads the newest sample or the chosen option); keeps the Step shifts and the T1d offset; shadows and anchors untouched. Check that pins the split of 4.2 (a unit test of the times handed to each reader where it can run without the client). | In a film, a Position-only stamp is generated exactly over the form (T1d) and its pose is the form's current one, including a mob's procedural animation, IK and physics; a Full stamp is unchanged. |
| **FP2** ✅ | **High** | Live forms and the form-editor preview: the same split in `TrailLiveRenderer` (`at = clock - offset + poseShift`) and `TrailPreviewRenderer`; the live recording of the history is unchanged. | A morphed player leaves stamps that stay in place and keep walking; the preview shows the same. |
| **FP3** ✅ | **Medium** | Panel and catalog: the option button, tooltip, enum labels in the catalog, strings in all languages; the saved data round trip (`freeze_mode` default for old scenes). | The option is reachable from the panel, saved and restored, listed in "?", and a scene saved before the change loads as Full. |
| **FP4** ✅ | **Low** | Closure: guide (a table "Full vs Position only", the example of a mob that walks in place), edge cases, the checklist of section 6, README line, status here. | Checklist verified in game. |

## 6. Verification checklist (in game, FP4)

1. A mob form with a walk cycle, Trail with Freeze (interval 4, 8 copies), mode Position only: the stamps stay on the path and keep walking in place; the same with Full: they stand still in the pose they were left.
2. A model form with IK (a foot target) and physics (a tail): in Position only the stamps' IK and physics move with the form, and the physics of the original does not speed up or jitter (4.3).
3. Anchors World, Follow position and Follow all with each mode.
4. A rule on `freeze_mode` (`var.index` odd → Position only): copies of both kinds in one Trail.
5. A Pose Overlay after the Trail with the rule `16 + var.copy.life` on a Position-only stamp: the overlay still plays from the birth of the stamp, on top of the live pose.
6. Nested Trails; a Trail inside a Step Interpolation; shadows on; Limbs scope.
7. Film scrubbing, playing and video export from the middle give the same frames (the live pose is read from the present, the stamp place from the table).
8. Live player morph and the form-editor preview.
9. Save and reload the film.

## 7. Edge cases

- **Mode Position only without Freeze:** no effect (the copies follow the form). The button is shown with the freeze fields; the tooltip says so.
- **Freeze keyed on and off:** each copy uses the mode and the freeze value of the instant it represents, as today (D16); the mode is not keyed, so one value holds for the whole Trail unless a rule changes it per copy.
- **A form with no pose or animation to run** (a label, a block): Position only looks like Full.
- **Particles and sounds** of the form are not copied (as for every copy).
- **Copies of the first ticks** (no past yet): hidden or fading in as before; a Position-only stamp that exists has a present pose to show.
- **Distance spacing** (fixed stamps along the path): the same, the place is the point of the path where the stamp was left.

## 8. Open questions

- **How the present pose reaches a copy drawn first** (4.3): newest baked sample, solve live, or draw after the original. FP1 decides with a check of the history API and a look in game; the preference is the newest sample.
- **Whether the modifiers before the Trail also move to the pose time.** D-F4 says yes (they shape the copied state, which is now the present one). A Pose Overlay *before* a Trail is already baked into the pose, so it follows the pose time by construction; a Shake before the Trail on the transform of the form is the case to look at in FP1.
- **A third value, "Pose only"** (the stamp moves with the form but its pose is frozen). It is the mirror image and the anchors "Follow position / Follow all" already cover most of it; left out unless asked.

## 9. Unverified assumptions

- That the three adapters take the position and the pose from independent readers, so only the time handed to the pose group changes (read in `TrailFilmRenderer#drawCopy` and `TrailLiveRenderer#draw`: `bakedAt` / `mobStatesAt` / `applyProperties` take their own time).
- That `poseBake.at(time)` and `stateBake.at(time)` return `null` beyond the newest recorded sample (T1c: "falls back to the re-evaluation where the history does not reach"); the check of FP1 settles it.
- That a live pose copy at the present does not double-step the physics when it reads the previous frame's sample; the checklist item 2 covers it.

### FP0 implementation notes ✅

- **`TrailFreezeMode`** (`FULL`, `POSITION`, `OPTIONS`, `fromIndex`), **`TrailModifier#freezeMode`** (`freeze_mode`, `ValueInt` 0..1, stored, not keyed), **`TrailSettings#freezeMode`** (a last component; the old 18-value shape stays as a constructor meaning Full, every `with*` keeps the mode, new `withFreezeMode`). `TrailModifier#settings` carries it and `configureInstance` puts it in the context like `anchor`.
- **`TrailVariables.FREEZE_MODE`**: writable enum instance variable (`freeze_mode`, options `full` / `position`), listed in `INSTANCE`, so the "?" catalog shows it and a Variables rule can set it per copy. Strings (name, description and the two option labels) in the 22 languages; same native-review note as before for the less common ones.
- **Deviation from the design (D-F3):** the instance does not carry a second time, it carries a flag. `TrailInstance#livePose()` is true for a copy that is frozen at the instant it represents and has the mode Position only (`TrailPlanner`), and `poseTime(double present)` gives `present` for it and `time()` for the rest. Reason: the plan is made at a time that is not always the present (the inner level of nested Trails is planned at the time of the outer copy), so a stored pose time would be wrong there; the adapters know their own present (`now` in the film, `clock` in the live renderer). Nesting composes the flag with an OR (`TrailNesting`), D-F8 simplified: any level that keeps only its position makes the composition read the pose at the present.
- **Check:** `TrailFreezeModeCheck` (`python tools/check_trail_freeze_mode.py`): following copies and Full read the pose at their own time; Position only gives live stamps whose place is still the snapshot and whose pose time is the present; a rule on `freeze_mode` sets the mode per copy; nesting; the old settings shapes and the `with*` methods; the modifier, its instance variable and the catalog entry. The previous Trail, rule-time, replay-order and overlay checks pass; `check_modifier_type_contract.py` keeps only its known `color_mask` failure.
- **Not in FP0:** the panel button (FP3) and every reader of the flag (FP1 film, FP2 live and preview). A copy in Position only still looks like Full until FP1.

### FP1 implementation notes ✅

- **Film adapter (`TrailFilmRenderer#drawCopy`):** the place keeps `instance.time()` (entity position and angles with the T1d offset, anchors, shadow, light, `follow`); the pose group takes `poseT = instance.poseTime(lead)`: `applyProperties`, `FilmModifierPlayback.apply`, the animation tick and partial of the form context, the baked pose (`bakedAt`), the mob state (`mobStatesAt`) and the Step groups of a mob (`copyGroups`). `lead` (the stepped now the plan was made at) is the present of the copy, so the Step shifts (`poseShift`, `propertiesShift`, `transformShift`) work as for the original.
- **The risk of 4.3, settled with option 1 (newest sample):** the copies are drawn before the original, which records the bake, and `TimedHistory#sample` answers `null` after its newest sample. New `TimedHistory#sampleOrLatest(time, blend, tolerance)`; `TrailPoseBake#atPresent` and `MobStateBake#atPresent` (tolerance = the longest gap of a range, 4 ticks) and `TrailCopies.bakedAt(..., present)` / `mobStatesAt(..., present)` use it for a copy with `livePose()`. A live-pose copy therefore shows the previous frame's solved pose (one frame late, nothing is simulated again, no physics stepping); on the very first frame, with no sample yet, it is solved the ordinary way as any copy without history.
- **Modifiers before the Trail (open question of section 8):** `TrailTiming#modifierTicks` does not delay them for a copy that keeps only its position (`p < position ? !live : laterUseCopyTime`): what the Trail copies is the present form. The toggle "Later modifiers use the copy time" still moves what is after the Trail. `CopyRenderer` shares the same map, so the copy modifiers stay consistent.
- **Checks:** `TrailFreezeModeCheck` now also covers `sampleOrLatest` (inside the range it interpolates as before; after the newest sample within the tolerance it gives the newest; beyond it or before the oldest, nothing) and the modifier ticks of photograph versus live stamps with and without the toggle. The Trail phases, rule-time, replay-order, result-pose and overlay checks pass.
- **Not covered by a check (needs the client):** the draw itself. To check in game with FP3 missing a button: set `freeze_mode` to Position only with a Variables rule on the Trail (target Trail → `freeze_mode`, mode expression, `1`) or edit the saved value; the checklist of section 6 applies. Live forms and the editor preview still draw every copy as a photograph until FP2.

### FP2 implementation notes ✅

- **Live forms (`TrailLiveRenderer#draw`):** the place of a copy is still sampled from the recorded positions at `instance.time() + shift` by the caller; the baked pose and the mob state are looked up at `clock + poseShift` instead of `clock - offset + poseShift` for a copy with `livePose()`, with the newest-sample rule of FP1 (`bakedAt(..., present)`, `mobStatesAt(..., present)`, and the new `mobStateAt(form, time, present)` for the Step groups of a mob). The modifiers before the Trail read the present through the same map of ticks as in the film (`TrailTiming#modifierTicks`), so the frames shifted by `ShiftedFrames` keep their offset only for what is meant to follow the copy time.
- **Form-editor preview (`TrailPreviewRenderer#draw`):** a copy has no place of its own (it is the same form at an earlier preview clock), so Position only shows the pose of the preview as it is now: the baked pose and the mob state at `now`, and `previewTick` without the offset. The copy still has its offset, scale and opacity.
- **Compile-verified only** for the two adapters (they need the client). The domain, timing and history checks of FP0 and FP1 cover what they read. The Trail, rule-time, replay-order and result-pose checks still pass.
- **To check in game** (section 6, items 1, 2, 4, 7 and 8): a morphed player or a mob that walks leaves stamps that stay in place and keep walking; the preview shows the same; a stamp left while the player stands still keeps its place when the player walks away.

### FP3 implementation notes ✅

- **Panel (`UITrailModifierPanel`):** a `Freeze mode` button (`UICirculate`, Everything / Position only) in the freeze section, under the Anchor row, with a tooltip; it writes `freezeMode` on the Trail and is refilled with the other fields. Not keyed (an integer enum), like the anchor.
- **Strings:** `trail.freeze_mode`, `_tooltip`, `_full`, `_position` in the 22 languages. They reuse the words of the catalog entry (`var.trail.freeze_mode*`, FP0), copied per language so both places always say the same; the same native-review note applies to the less common languages.
- **Catalog:** nothing new (FP0 listed the variable with its option labels); `check_modifier_type_contract.py` still reports only its known `color_mask` failure.
- **Saved scenes:** the stored value defaults to 0, so a Trail saved before the change loads as Everything (`TrailFreezeModeCheck`, "a new Trail freezes everything").
- **To check in game:** the button appears with the Freeze fields, keeps its value after reselecting the modifier and after saving and reloading, and an old film opens with Everything.

### FP4 implementation notes ✅

- `how-to-modifier-trail-variables.md`: the **Freeze mode** row in the Trail table, the `freeze_mode` row in the exposed variables, the worked example 10 (copies that stay in place but keep walking, with the Variables rule for a mix of both kinds in one Trail and the notes on the same pose for every such copy, the modifiers above the Trail, `var.copy.time` / `var.copy.life`, anchors and following copies), and a limit entry (the pose is the previous frame's; the preview has no place).
- README line updated. The in-game checklist of section 6 is the open item.
- Checks of the feature: `check_trail_freeze_mode.py` (domain, history and timing); the adapters (film, live, preview) are compile-verified only.

