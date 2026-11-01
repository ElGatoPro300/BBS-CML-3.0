# Variables rules — the time a modifier reads its own tracks at — blueprint

> **Status:** **Implemented; blueprint signed off in conversation (2026-11-01).** **TM0 ✅** (domain, universal variable, strings in 22 languages, isolated check), **TM1 ✅** (the walks read it), **TM2 ✅** (picker, catalog, viewer, strings), **TM3 ✅** (Trail semantics by check), **TM4 ✅** (animation states by check), **TM5 ✅** (guide and closure). **All phases implemented; TM6 ✅ (`var.copy.life`); in-game verification of the examples done by the user for Freeze and non-Freeze copies with the Pose Overlay** (section 7 still open for states and export). Written from a read of the code, nothing run in game. Phases **TM0–TM5** (section 5), one per request.
> **Related:** [modifiers-instances-variables-trail-blueprint.md](modifiers-instances-variables-trail-blueprint.md) (instances, `var.*`, overrides, rules, Trail time model), [overlay-modifiers-blueprint.md](overlay-modifiers-blueprint.md) (the Overlays this was asked for; OV8a / OV8b opened them to animation states), [how-to-modifier-trail-variables.md](how-to-modifier-trail-variables.md) (operator guide, gains example 9), [how-to-modifier.md](how-to-modifier.md) (authoring contract, "A modifier that changes the time of other modifiers or values"), [step-interpolation-modifier-blueprint.md](step-interpolation-modifier-blueprint.md) (the other owner of time).

---

## 1. Problem and goal

A modifier that reads keyed tracks (the "Pose base" and bone tracks of a Pose Overlay, the tracks of a Transform Overlay, the phase of a Shake) reads them at **one tick that the walk chooses for it**. The Trail gives only two choices, for the modifiers after it (`TrailTiming.modifierTicks`): the **current tick** (default) or the **copy's time**, `now - age` (the Trail toggle "Later modifiers use the copy time"), the same for every modifier after the Trail.

So today, with a Pose Overlay after a Trail and a "Pose base" track with three keys:

- every copy plays that track at the current time (all alike), or
- every copy plays it **delayed** by its age (copy `k` runs `k * delay` ticks behind).

What cannot be done: **a clock of its own per copy**, e.g. each fixed copy (Freeze) starts the track at its first key **when it is left behind** and plays on from there, or "start at tick 100 of the track", "loop every 40 ticks", "play at half speed". The Variables rules cannot help: they override numeric parameters and instance variables, and the time a track is read at is neither.

Goal: one **universal, optional rule target — `time` — on every modifier that reads keyed values**, so that a Variables rule (any mode: curve, expression, range, ...) decides the tick that modifier reads its own tracks and parameters at. Nothing is added to the panel of any modifier type, so the behaviour exists once and every present and future modifier has it.

The motivating case (example 9 of the guide, section 6): Trail with Freeze, a Pose Overlay after it with a three-key "Pose base", and one rule `Pose Overlay → time = var.tick - var.copy.time` on the copies. Each stamp plays key 1, key 2, key 3 from its birth.

## 2. Terms

| Term | Meaning |
|---|---|
| **Own time** | The tick a modifier is evaluated at: `ModifierEnv.tick()`. It reads the keys of the modifier (its parameters and tracks, envelope, enabled, scope weights, Shake phase) at it. |
| **Form time** | The tick the form's own pose, properties and animation are read at. Owned by the Step Interpolation (`StepTimeline`) and by the Trail copy shift. **Not touched by this feature.** |
| **Age** | `var.tick - var.copy.time` = the time offset of the instance (`InstanceContext.getTimeOffset`). For a Freeze stamp the planner sets `offset = tick - snapshotTime` (`TrailPlanner`, line `double offset = tick - found`), so it is the real age and grows each tick. For a following copy it is `index * delay`, a constant. For the original it is 0. |
| **Default tick** | The tick the walk already chose for the modifier (Trail shift, then Step). The `time` variable defaults to it. |

## 3. Decisions to lock

| # | Decision |
|---|----------|
| D-T1 | **One universal instance variable `time`** (float, ticks), declared for every modifier type that reads its own time. Default = the default tick. Operations are those of `OverrideOp`: **Set** writes an absolute tick, **Add** shifts, **Min / Max** clamp, **Multiply** scales the absolute tick (documented; speed is better written as an expression). Several rules accumulate and "Stop here if it matches" works as for any target. |
| D-T2 | **Scope: own time only.** It changes what the modifier reads its own tracks and keyed parameters at. It does not change the form's pose, properties or animation (that is Step and the Trail's "Later modifiers use the copy time"). A rule on `time` of a Pose Overlay moves the Overlay's tracks, not the model's animation. |
| D-T3 | **Order in the walk:** default tick (Trail shift) → **`time` override** → Step snapping (`StepTimeline.formTime`) → `ModifierEnv`. So a Step placed before the modifier snaps the overridden tick (stop-motion of an age-based clip). **Settled in TM1** (check `check_rule_time.py`: a Step before the overlay snaps the time the rule gave). |
| D-T4 | **Rules never read the overridden time.** Rules read the present (`var.tick`) and the instance (`var.copy.time`, `var.index`, ...) as today; declared variables are keyed at the present. This rules out cycles. The live values viewer shows the resulting `time` as a result, not as an input. |
| D-T5 | **Who has it:** `IModifierType#readsOwnTime()` (default `true`). `false` for the **Trail** (its timing is the planner's) and the **Variables** modifier (reads nothing). Every other type gets it, each documented in its catalog by the shared entry. |
| D-T6 | **Guard.** The result is made finite (NaN and infinities fall back to the default tick). Negative ticks are allowed: a track clamps to its first key before it. |
| D-T7 | **Where it applies:** the same hosts as Variables rules: film replays and animation states (they have keyframe maps). Not the form editor preview nor live forms (no maps; D-V12 of the Overlay blueprint). Said in the catalog entry. |
| D-T8 | **The original counts.** Instance 0 is a normal instance with age 0: a rule on all instances sends the original to the first key. The guide shows the usual condition (`var.index > 0`, or range mode from 1). |
| D-T9 | **No new panel option, no enum "time source", no new modifier.** Discoverability is the "?" catalog, the rule target picker and the guide. If this proves too hidden in use, a shortcut can be added later on top, without changing the model. |
| D-T10 | **Cost.** The walk asks `ModifierOverrides#has(owner, "time")` once per modifier per instance; without a rule on `time` nothing else runs. No allocation per frame. |

## 4. Design

### 4.1 Domain

- `ModifierOwnTime` (package `modifiers.runtime` or `modifiers.overrides`, zero-UI): `resolve(ModifierOverrides overrides, String instanceId, float defaultTick) -> float`. Reads the override with `ModifierOverrides#apply(owner, id, FLOAT, base)`, applies D-T6.
- Exposed variable `time` registered once as a **universal extra** for every type with `readsOwnTime()` (the registry already supports extras per type; this adds a "for all types" list, so addon types get it without code). Localized name and description.
- `IModifierType#readsOwnTime()` (default `true`), overridden to `false` in `TrailModifierType` and `VariablesModifierType`.

### 4.2 The walks

Every path that decides a modifier's tick must ask the same helper, as the how-to already requires for the Step. The sites found by reading:

| Site | Where the tick is chosen today |
|---|---|
| `ModifierStackWalk` | `ticks.getOrDefault(modifier, baseTick)` then `StepTimeline.formTime` (lines ~168-176) |
| `ModifierPosePlayback` | same pair before `effect.applyPose(target, new ModifierEnv(...))` (lines ~305-315): form transform, body part, bones |
| `ModifierReplayOverlay` | channel and property overlays (lines ~497-505 and ~820), `overlayFormProperties` |
| `ModifierClipOverlay` | `env.withTick(StepTimeline.clipTime(...))` (lines ~246-254) |
| Trail result-side path | `TrailLimbDeltas#fromPose` and `poseResultSide` apply the modifiers after the Trail on top of the solved pose: it must read the same tick as the render path |

The overrides come from `maps.getEvaluationOverrides()` (what `ModifierEnv#overrides()` already exposes), prepared per instance by `ModifierRuleHost.prepareForInstance` before a copy is drawn.

### 4.3 UI

- The rule target picker (`RuleTargetTree`, `ModifierRuleTargets`) lists **Time** under every modifier with `readsOwnTime()`, next to its parameters.
- The "?" catalog (`UIModifierVariablesCatalog`) shows the entry for those types with the one-line description and the host limit (D-T7).
- The live values viewer (`ModifierRuleEvaluator#trace`) records the resulting `time` of the rule's target.

### 4.4 What is not touched

`TrailTiming`, `TrailPlanner`, the history and baked poses of the Trail, the Step. The "Later modifiers use the copy time" toggle stays and is the default the rules start from.

## 5. Phases

One phase per request; each compiles, its checks pass and it is checked in game before the next. Reasoning levels: **low / medium / high / very high**.

| Phase | Reasoning | Content | Check |
|-------|-----------|---------|-------|
| **TM0** ✅ | **Medium** | Domain only: `ModifierOwnTime`, `IModifierType#readsOwnTime()` (false for Trail and Variables), the universal `time` variable in the exposed-variable registry (all types that read it, addons included), rule targets and the catalog data (`ModifierRuleTargets`), strings. No walk changes yet. Isolated check (`ModifierOwnTimeCheck`): every operation, accumulation, "stop", non-finite guard, negative ticks, no rule = default tick, the target lists. | A hand-built override moves the tick; types without `readsOwnTime` do not list it; `check_modifier_type_contract.py` still reports only its known failure. |
| **TM1** ✅ | **High** | The walks of 4.2: one helper call in `ModifierStackWalk`, `ModifierPosePlayback`, `ModifierReplayOverlay` (both sites), `ModifierClipOverlay`; the Trail result-side path reads the same tick. Settles the order against the Step (D-T3) with a check. New check (`check_rule_time.py`): the same rule gives the same tick in every path for a Pose Overlay, a Transform Overlay and a Shake, in both Trail orders. | Disagreement between paths is impossible by construction and covered by the check; without a `time` rule nothing changes (existing checks `check_overlay_*`, `check_replay_order`, `check_result_pose_deltas`, `check_trail_phases` pass). |
| **TM2** ✅ | **Medium** | Rule UI: **Time** in the target picker, the catalog entry, the live values viewer line, tooltips. Strings in every supported language as the localization rule in force requires (verify the translations; report any uncertainty). | The picker lists Time under Pose Overlay, Transform Overlay and Shake; the catalog explains it; the viewer shows the resulting tick at the playhead. |
| **TM3** ✅ | **High** | Trail semantics, by check and in game: age of Freeze stamps (grows each tick), following copies (constant `index * delay`), Distance spacing, nested Trails (`ages` list), the original (age 0, D-T8), a Pose Overlay before and after the Trail, baked model poses (T1c) with the rule on a modifier after the Trail. Fix what the check finds in the adapters. | The example of section 6 plays key 1 → 2 → 3 on each stamp from its birth; scrubbing and video export give the same frames. |
| **TM4** ✅ | **Medium** | Animation states: the rule over a state's Overlay (maps exist there), the state fade (`blend`) and the Trail `hold` of OV8b together with a `time` rule; live forms and the form editor documented as not applying. | A state with Trail + Pose Overlay + `time` rule behaves as in a replay, including the fade; nothing changes in the form editor. |
| **TM5** ✅ | **Low** | Closure: guide (example 9, a table of useful expressions), `how-to-modifier.md` rule for new modifier types ("a type that reads its keys gets `time` for free; set `readsOwnTime()` to false only if it must not"), edge cases, README line, status here, the verification checklist (section 7). | Checklist verified in game. |

## 6. Worked examples (for the guide, TM5)

All use a Pose Overlay **after** the Trail, "Pose base" keyed at ticks 0 (default pose), 20 (pose B) and 40 (pose C), and a Variables modifier with one rule: target **Pose Overlay → Time**, mode **Expression**, operation **Set**, condition `var.index > 0` (leaves the original alone).

| Goal | Value expression |
|---|---|
| Each Freeze stamp plays the track from its birth | `var.tick - var.copy.time` |
| Start the track at tick 100 of its own timeline | `100 + (var.tick - var.copy.time)` |
| Loop every 40 ticks | `mod(var.tick - var.copy.time, 40)` |
| Half speed | `(var.tick - var.copy.time) * 0.5` |
| Hold the last key after 40 ticks | `min(var.tick - var.copy.time, 40)` |
| Delay of 10 ticks before the animation starts | `var.tick - var.copy.time - 10` (before the first key the track holds key 1) |
| Delayed playback (what the Trail toggle does) | `var.copy.time` |

For following copies the age is a constant per copy (`index * delay`), so these give a different pose per copy, not a running animation; use Freeze for per-copy running clocks.

## 7. Verification checklist (in game, TM5)

1. Freeze Trail (8 stamps, interval 4), Pose Overlay after it, three-key Pose base, the rule of the first row: each stamp plays the three poses from its birth; the original stays still.
2. Same with a Transform Overlay (a track that moves the base).
3. Loop and half-speed rows.
4. A Step before the Pose Overlay with the rule: the overridden time is snapped (order D-T3).
5. Following copies: pose by index.
6. Nested Trails.
7. Scrub the timeline, play, pause, video export from the middle: same frames.
8. Animation state with the same stack, with fade in and out.
9. Save and reload the film.

## 8. Open questions

- ~~**Order against the Step (D-T3).**~~ Settled in TM1: override first, Step snapping after.
- **Whether `time` of a Shake also moves its seeded randomness.** The Shake reads `phase` and its tracks at the tick; verify in TM1 that nothing else (e.g. `ModifierReplayShakeSample`) takes a second, independent tick.
- **Modifiers that read the tick in more than one place** (Color, Outline, Glint plans read `form.modifierPlayback` directly: `ColorModifierPlans`, `GlintModifierPlans`, `OutlineModifiers`). If they take their tick outside the four walks, they either join the helper in TM1 or are listed as `readsOwnTime() = false` until they do. Decide with the list TM1 produces.

## 9. Unverified assumptions

- ~~That `var.tick - var.copy.time` is the real age for a Freeze stamp in every spacing mode.~~ Confirmed in TM3 with the real planner for following copies, Freeze stamps, a warped axis and nested Trails (Distance spacing uses the same `offset = tick - found` line and was not run with a path table).
- That the Overlay appliers use `env.tick()` for all their reads (the Transform and Pose appliers do: `tick = env.tick()`), and that no second clock exists in the baked-pose path.
- That the rule evaluator prepares overrides for the copy before `ModifierPosePlayback` reads them in the result-side path (OV3's check proves it for `translate_y`; TM1 repeats it for `time`).
- The expression engine has `mod`, `min`, `max`, `clamp`, `lerp` and `ease` (F0 notes list them); the examples in section 6 are to be run in TM3, not only read.

### TM0 implementation notes ✅

- `ModifierOwnTime` (`modifiers.overrides`): `ID = "time"`, the descriptor `VARIABLE` (instance, float, keys `...modifiers.var.time[.description]`), `resolve(overrides, instanceId, defaultTick)` (default when no rule targets it, never NaN / infinite / out of float range, negatives kept) and `resolveHost(maps, instanceId, defaultTick)` for the walks of TM1.
- `IModifierType#readsOwnTime()` (default `true`), `false` in `TrailModifierType` and `VariablesModifierType`. `ExposedVariableRegistry#variablesOf` appends the universal variable for a type that reads it, unless the type declares a variable with that id itself; so `find`, the catalog, `ModifierRuleTargets.list` and the rule picker see it without further code. Addon types get it by default.
- `RuleRuntime` leaves it out of the formula names: `time` is a target, not a value a formula reads (there is no `var.time`).
- Strings: name and description in the 22 `strings/*.json` (en_us, es_es and 20 translations). The translations of the less common languages (ar, he, fa, ur, th, az, hu, vi, id) should get a native review; they are written to be short and literal.
- Checks: new `ModifierOwnTimeCheck` (`python tools/check_modifier_own_time.py`: every operation, accumulation, stop, guards, host form, which types list it, own-variable precedence); `RuleTargetTreeCheck` now counts `time` among the targets of the Transform Overlay. The existing overlay, rule, gate, replay-order and Trail checks pass; `check_modifier_type_contract.py` keeps its known `bbs:color_mask` failure only.
- Not in TM0: no walk reads `time` yet, so a rule on it changes nothing at runtime (TM1).

### TM1 implementation notes ✅

- `ModifierOwnTime.resolveHost(maps, instanceId, tick)` is called right after the Trail shift (`ticks.getOrDefault`) and **before** `StepTimeline.formTime` / `channelTime` / `clipTime` in: `ModifierStackWalk` (the visitors of Color, Glint and Outline), `ModifierPosePlayback#walkStack` (form transform, body parts and bones, including the modifiers after a Trail and the Transform / Pose Overlays), `ModifierReplayOverlay` (the form-property overlays and the numeric track deltas, which the entity channels go through), `ModifierClipOverlay` (clip tracks) and `CopyRenderer` (copy modifiers). The sites that built an env with `ticks == null && !steps` now compare the resulting tick, so a plain evaluation still reuses the shared env.
- `ModifierOverrides#hasId` (a set of the ids in use) makes the lookup free when no rule targets `time`: no key string is built per modifier per frame.
- Order settled (D-T3): the rule gives the time, then the Step snaps it. Checked with a Step before the overlay.
- `RuleTimeCheck` (`python tools/check_rule_time.py`): a real Trail stack with the rule of the blueprint (`var.tick - var.copy.time`, condition `var.index > 0`) and a track keyed every 10 ticks on `translate_y`. Verified: each copy reads the track at its age after the Trail and inside the form before it; the original keeps its tick; the pose walk and the stack walk hand the same tick; the rule disabled changes nothing; shift (`20 + age`), loop (`mod`), `add` and the Step snapping.
- Not covered by a check (same pattern, compile-verified only): the numeric track deltas of the replay overlay (only the Shake implements them), the clip overlay and the copy renderer. Color, Glint and Outline read their tick through `ModifierStackWalk`, so they follow it; the stack walk is covered with the overlay as visitor target.
- Open for TM3: the result-side path of a baked model pose (T1c) is not exercised yet; Freeze stamps (age growing each tick) are checked with a following-copy offset here, not with the Trail planner.
- Existing checks unchanged: overlays, rules, gate, replay order, Trail phases, result pose deltas, outline and glint pass; `check_color_modifiers.py` (`color_mask: the Limb scope is for the effects`) and `check_modifier_type_contract.py` keep the failures they had before.

### TM2 implementation notes ✅

- **Picker:** nothing to add. `time` is a writable instance variable of every type that reads its own time, so `ModifierRuleTargets.list` and `RuleTargetTree` already list it as the leaf **Time** under each such modifier (covered by `RuleTargetTreeCheck`). The Trail and Variables have none.
- **Catalog "?":** the entry of `time` is special-cased in `UIModifierVariablesCatalog#entry`: it shows the bare name `time` (a formula cannot read it, so no `var.time`) and, as its default, "The tick the modifier would read" (new string `...variables.default_tick`) instead of the placeholder 0. The description now ends with the host limit (D-T7): rules apply in film replays and animation states.
- **Live values viewer:** unchanged. The line of a matching rule already shows the value it writes, which for a Set on `time` is the tick the modifier reads; a plain "resulting tick" line would have meant a second evaluation per frame, so it was left out.
- **Strings:** the new `default_tick` and the extended description in the 22 languages. Same review note as TM0 for the less common ones.
- Compile-verified and checked (`check_modifier_own_time`, `check_rule_time`, `check_rule_target_tree`); the layout of the catalog and the picker have not been looked at in game.

### TM3 implementation notes ✅

- New check `RuleTimeTrailCheck` (`python tools/check_rule_time_trail.py`): it asks the real `TrailPlanner` for the instances and plays the Pose Overlay after the Trail through `ModifierPosePlayback.applyToPose` with the `resultOnly` filter, the walk `ModelFormRenderer#getResultPoseDeltas` uses, and also through `TrailLimbDeltas.fromPose` (the deltas the three adapters apply to a baked copy). The track on the head is keyed every tick with value = tick / 10, the rule is `time = var.tick - var.copy.time`.
- **Confirmed:** following copies have the constant age `index * delay` (the same at every tick); Freeze stamps have an age that grows by one each tick and a new stamp starts at 0 (ages 7 → 8 → 9 → 0 → 1 for the first stamp across the snapshot at tick 50, the older stamps 17, 27 → 10, 20); a warped axis keeps `age = present - time shown` (2.5 ticks for five axis units at twice the speed); nested Trails add their ages (10 + 3 · inner index); the original keeps the tick it shows; the baked-copy deltas carry the same value as the pose walk. No code change was needed in the adapters.
- **Documented behaviour (found by the check):** `var.index` is the index of the **innermost** Trail (D2), so with nested Trails the condition `var.index > 0` treats the first copy of the outer Trail as an original. For nested Trails the guide uses the age itself as the condition: `var.tick - var.copy.time > 0`. The same condition also works for a single Trail.
- **Not covered:** Distance spacing with a real path table (the offset formula is the same line of the planner for every spacing mode); the form-editor preview and live forms (no keyframe maps there); a Pose Overlay **before** the Trail, whose time rule only reaches the root instance (documented in the guide, TM5).
- In game still to check: the example of section 6 on a Freeze Trail, scrubbing and video export giving the same frames, and the visual result of baked model forms (TM5 checklist).

### TM4 implementation notes ✅

- New check `RuleTimeStateCheck` (`python tools/check_rule_time_state.py`), domain only: an `AnimationState` with `[Variables, Transform Overlay]` in its `contextModifiers` (kind `STATE`) and a track in `state.modifierKeyframes`, driven through `StatePlayer#assignValues` and read back with `ModifierPosePlayback.applyToFormTransform` exactly as `FormRenderer#applyModifiers` does.
- **Confirmed, no code change:** the rule on `time` reads and moves the tick inside a state; the fade in of the state (`blend` 0.5 at tick 5 of 10) scales what the rule made the overlay read; a Trail copy that holds its frame keeps its tick, its instance and its age while the state is applied again, and the frame is armed for the present once it is released; when the last state of a form ends, `Form#update` clears the frame (a playing state arms it, three updates later it is back to form defaults).
- **Limits (documented, D-T7):** the form editor preview and live forms have no keyframe maps, so a `time` rule does nothing there (`ModifierOwnTime.resolveHost` returns the tick it was given, covered by `ModifierOwnTimeCheck`); the animation-state editor's own preview arms its frame with the state (`UIFormEditor`), so it follows the state, but that screen was not run. Several states at once keep the last one armed (the limit of OV8b, unchanged).
- In game still to check: a state with Trail + Pose Overlay + the rule, with fade in and out; the state editor preview.

### TM5 implementation notes ✅

- `how-to-modifier-trail-variables.md`: a **Time** subsection in section 5 (what it is, the age of a copy, why there is no `var.time`), the worked example 9 with the table of expressions (birth, start tick, loop, half speed, hold, wait, delayed playback), the notes on following copies, nested Trails and modifiers before the Trail, and two entries in the limits.
- `how-to-modifier.md`: the section "The time a modifier reads its own keys at" (rule for new types: `readsOwnTime()`, where the walks read it and the order against the Step, no `var.time`, hosts), the Overlay rule now says replay **or animation state**, and a changelog row.
- README line updated. The in-game checklist of section 7 is the open item; item 8 covers animation states with a Trail and the fades.
- Checks of the feature: `check_modifier_own_time.py`, `check_rule_time.py`, `check_rule_time_trail.py`, `check_rule_time_state.py`, plus `check_rule_target_tree.py` (the target is listed).

### TM6 implementation notes ✅ (`var.copy.life`)

- **Why:** the age is `var.tick - var.copy.time` for Freeze stamps, but for copies that follow the form it is a constant, and the running clock is `var.copy.time`; two formulas for the same idea. `var.copy.life` is the ticks since the copy appeared, in both kinds.
- **Definition (`TrailPlanner#life`):** a Freeze stamp: its delay (its age); a following copy: `max(0, tick - parent offset - delay - firstTick)`; the original: 0. Set on the context of the base (so the rules of a copy that read it) and on the final one. With nested Trails it is the life of the innermost generator (`InstanceContext#getLife` is not summed).
- `InstanceContext#getLife`, `ModifierMathBuilder` (`var.copy.life`, in the built-ins, so the name is reserved and the formula validator knows it), `GeneratorVariables.COPY_LIFE` (the context entry of the "?" catalog), strings in the 22 languages (same review note as TM0 for the less common ones).
- **Check:** `RuleTimeTrailCheck` now also covers the life of following copies (and its clamp to 0 before the copy has a past), of stamps, and the single rule `16 + var.copy.life` with the second rule that switches the original off, in both modes, through the pose walk.
- **Found while documenting (user test):** the condition `var.index > 0` does not leave the original without the overlay: the Pose Overlay still plays at the present tick on it. A second rule on `Enabled` for index 0 is needed for "only on copies"; the guide (example 9) says so. Also written there: a Pose Overlay above the Trail is baked and cannot differ per copy.
