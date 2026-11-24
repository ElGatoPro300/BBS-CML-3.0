# Array modifier and shared copy generators — blueprint

> **Status:** **Design signed off in conversation (2026-11-02); all phases implemented (AR0–AR9); in-game verification pending (section 7).** Written from a read of the Trail code and of the previous blueprints; the points that were not read in the code are listed in section 9. Phases **AR0–AR9** (section 6), one per request. **AR0 ✅, AR1 ✅, AR2 ✅, AR3 ✅, AR4 ✅, AR5 ✅, AR6 ✅, AR7 ✅, AR8 ✅, AR9 ✅.**
> **Related:** [modifiers-instances-variables-trail-blueprint.md](modifiers-instances-variables-trail-blueprint.md) (instance model, generators, T1d), [trail-freeze-position-blueprint.md](trail-freeze-position-blueprint.md) (pose time and the live pose that the Array reuses for its delay), [modifiers-rule-time-blueprint.md](modifiers-rule-time-blueprint.md) (`var.copy.time`, `var.copy.life`), [how-to-modifier-trail-variables.md](how-to-modifier-trail-variables.md).

---

## 1. Problem and goal

The Trail makes copies of a form **along time**: copy `i` is the form as it was `i * interval` ticks ago (or a stamp left behind), and everything about it comes from the recorded history. There is no way to make copies **in space**: N copies of a form at regular offsets (a row of soldiers, a staircase, a spiral, a ring of echoes), with each copy still being a full form that can be faded, delayed, scaled and driven by Variables rules per copy.

Goal: an **Array modifier** modelled on Blender's, that reuses the copy machinery of the Trail (instances, per-copy variables, opacity, shadow, scope, limbs, delay of the pose, rendering of a copy in the three hosts) instead of duplicating it. The Trail keeps its behaviour exactly.

Out of scope for this series: start and end caps, merge, **fit curve**, offsets driven by the keyed form transform (a Transform Overlay before the Array already does that).

## 2. Terms

| Term | Meaning |
|---|---|
| **Step** | The transform applied once per copy: `step = relative + constant + object` (translation, plus the rotation and scale of the object offset). Copy `i` is placed at `step` applied `i` times (copy 0 is the original). |
| **Relative offset** | Per-axis factor times the size of the form (Blender "Relative Offset"). |
| **Constant offset** | Per-axis distance in blocks (Blender "Constant Offset"). |
| **Object offset** | The transform of another object relative to the form that has the Array (Blender "Object Offset"). Here: a replay of the film, or one limb / body part of a form. |
| **Fit type** | *Fixed count* (the user gives the number) or *Fit length* (the number follows from a length). |
| **Generator** | Anything that decides how many copies exist and gives each one an instance (`InstanceContext`): today the Trail; new: the Array. |
| **Planner** | The part of a generator that turns settings and time into instances. Temporal for the Trail, spatial for the Array. |
| **Copy drawing** | Drawing one instance of the form with its offset, scale, alpha, shadow, scope, limbs and pose time. Shared. |

## 3. Decisions to lock

| # | Decision |
|---|----------|
| D-A1 | **Share by layers, not by one big class.** Shared: the instance model (`InstanceContext`, `IInstanceGenerator`, per-copy variables and rules), copy drawing, alpha / shadow / scope / limbs handling, the time-shift and history machinery (`TrailTiming`, pose time, baked poses). **Separate planners**: `TrailPlanner` (temporal) and a new `ArrayPlanner` (spatial) behind a small interface. |
| D-A2 | **Extract with the Trail as the only client first (AR0–AR1) and prove it changes nothing**, then build the Array on top. The `Trail*` names stay until a dedicated rename phase (AR9). |
| D-A3 | **Copy 0 is the original** (as in the Trail and Blender); `count` includes it. `var.index` goes `0..count-1`, `var.count` is the effective count. |
| D-A4 | **Fit type has two values**: *Fixed count* (default) and *Fit length*. In Fit length the user gives a `length` in blocks and `count = max(1, floor(length / |step translation|))`, as Blender does; a step of zero length gives 1 copy. The result is capped by the maximum of copies (D-A9). *Fit curve* is not offered. |
| D-A5 | **Offsets combine, all three at once**, as in Blender. Relative and constant are per axis (`x`, `y`, `z`) and keyable / rule-driven like other numeric values. |
| D-A6 | **Size of the form for the relative offset** = the size of the form (its hitbox when it has one); fallback **1 block** when the form has no clear size. Settled in AR2 (section 9, point 2). |
| D-A7 | **Offset space: local (default) or world**, an enum option. Local: the array turns with the form; world: the step is fixed in world axes. |
| D-A8 | **Delay.** Default: the **position** of each copy follows from the step relative to the **current** form and only its **pose and animation** run `index * delay` ticks behind (the live pose of the Follow all anchor, reusing `poseLag` / `poseTime`). A second option, **Delay position** (off by default), also delays the position: each copy is placed from the form as it was `index * delay` ticks ago, so the row follows the form like a train. |
| D-A9 | **Maximum of copies is a client setting**, default **1000**, minimum 1, **no upper limit**. Both Fixed count and Fit length are capped by it; a request above the cap is clamped silently (a notice on the panel next to the field). |
| D-A10 | **Object offset is a replay of the film** (picker widget, AR6) with two selection modes: **Form** (default; the whole replay, i.e. its form as placed in the world) and **Members** (a replay plus **one** limb / body part chosen in a form tree and bone tree that allow a single selection, AR7). The step is that object's transform **relative to the form that carries the Array**, applied cumulatively `i` times. |
| D-A11 | **The object is read at the present**; with *Delay position* on, at the delayed instant of each copy. A missing replay or bone gives a zero step; the other offsets still apply. No error. |
| D-A12 | **Outside a film** (animation states, form stack) there are no replays: the picker is hidden and *Form* mode reads as no object; in *Members* mode only a limb of the form that carries the modifier can be selected. |
| D-A13 | **Scope Limbs is in the first version** (the same selection the Trail has, its own tree). It is a separate tree from the single-selection tree of D-A10: the first says *which parts are copied*, the second *which object is the offset*. |
| D-A14 | **Shared with the Trail by construction** (same fields and same exposed variables, so the same rules work): delay, opacity (minimum, reverse, fade in), shadow, include body parts (`propagate`), scope Form / Limbs, per-copy offset / rotation / scale and limb deltas, "later modifiers use the copy time". **Not shared** (Trail only): interval, distance spacing, threshold, axis, freeze mode, anchors, transition curves of the lifetime. |
| D-A15 | **Hosts:** replay stack, animation state stack and form stack, like the Trail. The three adapters (film, live, preview) draw the Array. The live form and the preview have no film: see D-A12. |
| D-A16 | **Several generators in one stack** are allowed and compose with the nesting rule the Trail already has (`TrailNesting`); the first version is checked with one Array, one Trail, and Array above or below a Trail. |

## 4. Design

### 4.1 What is extracted (AR0 and AR1)

| Piece today | Becomes |
|---|---|
| `TrailInstance` (record with time, alpha, offsets, scale, rotation, limbs, `livePose`, `poseLag`, ages) | `CopyInstance`-shaped record read by the shared drawing; the Trail keeps filling it. Fields that only the Trail uses (`frozen`, `anchor`, ages) stay available but optional. |
| `TrailPlanner` | Implements `CopyPlanner` (`plan(settings, time, ...) -> List<instance>`). No change in behaviour. |
| `TrailSettings` | Split in a **common part** (delay, opacity, shadow, scope, propagate, offsets, rotation, scale, limbs, later-use-copy-time) and the **temporal part**. The Trail's record keeps its 19 components and legacy constructors through delegation. |
| `TrailVariables` | The shared instance variables move to a shared holder; the Trail's list is that plus its own. |
| `TrailFilmRenderer`, `TrailLiveRenderer`, `TrailPreviewRenderer`, `CopyRenderer`, `TrailCopies`, `TrailLimbFilter` | Draw "the active generators", not "the first Trail". The copy drawing itself is already per instance. |
| `TrailNesting`, `TrailTiming` | Operate on generators, not Trails. |

Rule: **no behavioural change in AR0 and AR1.** The existing checks (`TrailFreezeModeCheck`, the Trail phase checks, rule-time, replay-order, result-pose) must pass unchanged at the end of each of them.

### 4.2 Array domain (AR2)

- `ArrayModifier` (`bbs:array`): `fit_type`, `count`, `length`, `relative` (x, y, z), `constant` (x, y, z), `offset_space`, `delay`, `delay_position`, the shared common part, the object-offset fields (replay id, mode, member path).
- `ArrayPlanner`: effective count (D-A4, D-A9), then for each `i` the placement: `step^i` in the chosen space; the instance gets the placement in its offset / rotation / scale components so the shared drawing needs no new path. With *Delay position* the placement is computed from the form sampled at `time - i * delay`.
- `ArrayStep` (pure maths): composition of relative, constant and object steps into one affine step and its `i`-th power (exact, no accumulation error).
- Exposed variables: the shared ones, plus `array.step_x/y/z` style per-copy overrides are **not** added; the per-copy offset variables of the shared set are enough and keep rules consistent with the Trail. `var.index`, `var.count`, `var.t` as for any generator.

### 4.3 Rendering

The film adapter draws copy `i` as `drawCopy` does for a Trail copy, placing the entity at the instance position. For a pose-lag copy it uses `poseTime(present)` exactly as Follow all does, so the delay needs no new machinery. The two risks are the **cost of up to a thousand copies per frame** and **entity position reading for the object offset**: both are looked at in AR3, with a culling / budget decision recorded in the notes (section 9).

### 4.4 UI

The panel reuses the Trail panel rows for the shared fields. New widgets: the **fit type** button, the offset triples, the **replay picker** (a button that opens a list of the replays of the film, AR6) and the **single selection** tree for Members mode (AR7). The existing bone-tree list gains a `single` selection mode instead of a new class.

### 4.5 Setting

`BBSSettings`: an integer setting for the maximum of copies, default 1000, minimum 1, with no maximum (declared like the other integer settings; strings in the 22 languages; the panel reads it live).

## 5. Parameters (first version)

| Group | Parameters |
|---|---|
| Count | Fit type (Fixed count / Fit length), count, length |
| Offsets | Relative (x, y, z), constant (x, y, z), object offset (replay + mode + member), offset space (local / world) |
| Time | Delay (ticks per copy), Delay position (off by default), later modifiers use the copy time |
| Look | Opacity minimum, reverse, fade in; shadow |
| Scope | Form / Limbs, include body parts |
| Per copy | Offset, rotation, scale and limb deltas through the shared instance variables and Variables rules |

## 6. Phases

One phase per request; each compiles, its checks pass and it is checked in game before the next. Reasoning levels: **low / medium / high / very high**.

| Phase | Reasoning | Content | Check |
|-------|-----------|---------|-------|
| **AR0** ✅ | **Medium** | Minimal domain extraction: the `CopyPlanner` interface and the shared instance record, with `TrailPlanner`, `TrailNesting` and `TrailTiming` on them. The split of the settings and instance variables into common and temporal parts is **not** done here: it moves to AR2, when the Array needs it. No Array yet, no change of behaviour. | All existing Trail, rule-time, replay-order, result-pose and overlay checks pass unchanged; legacy settings constructors still work; a saved Trail loads identically. |
| **AR1** ✅ | **Medium** | Adapters: `TrailFilmRenderer`, `TrailLiveRenderer`, `TrailPreviewRenderer`, `CopyRenderer`, `TrailCopies`, `TrailLimbFilter` draw "the active generators" through the interface. Still only the Trail. | Compile; in game a Trail looks exactly as before in a film, a live form and the preview (Freeze, Position only, Follow all, Limbs scope, nested Trails). |
| **AR2** ✅ | **High** | Array domain: first the split of the settings and instance variables into common and temporal parts (moved from AR0), then `ArrayModifier`, `ArrayStep` maths, `ArrayPlanner` (count, Fit length, three offsets, local and world space, delay and Delay position), exposed variables, registration, the maximum-of-copies setting, strings of the domain. No panel and no rendering. | Isolated check: effective count (fixed, fit length, zero step, cap), the `i`-th power of a step with rotation and scale, local versus world, delay and Delay position instances, rule override per copy, nesting with a Trail, the form-size fallback. At the start, verify that the offset, rotation and scale components of the instance place a copy in local and world space (see the note below the table). |
| **AR3** ✅ | **Medium** | Film adapter draws Array copies (offset, pose lag via `poseTime`, alpha, shadow). The decision on cost for large counts (budget or culling) is a separate optional step after measuring, recorded in the notes. | In a film a row of copies appears at the offsets; delay shows the pose behind; Delay position makes a train; 1000 copies stay usable or the budget decision is documented. |
| **AR4** ✅ | **Medium** | Live forms and the form-editor preview draw Array copies (no replays there, D-A12). | A morphed player and the editor preview show the row. |
| **AR5** ✅ | **Medium** | Panel and strings: fit type, count, length, relative / constant triples, space, delay, Delay position, shared rows; notice when the cap clamps; strings in the 22 languages; saved data round trip. | Reachable, saved and restored, listed in "?"; `organize_lang.py --parity` clean; old scenes unaffected. |
| **AR6** ✅ | **High** | Object offset by replay: the replay picker widget (button + list of the film's replays), the offset read from the target replay relative to the carrier, hidden outside a film. | A second replay moved by a keyframe drives the step: a spiral / staircase; missing replay gives zero step. |
| **AR7** ✅ | **Medium** | Members mode: the form tree plus the bone tree with **single selection** (`single` mode of the bone-tree list), the step from one limb / body part. | One limb can be picked; picking another replaces it; the step follows the limb animation. |
| **AR8** ✅ | **Low** | Scope Limbs for the Array (the existing limb selection, its own tree) and the limb deltas per copy. | Only the chosen limbs are copied; deltas by rule work; the offset-object tree stays independent. |
| **AR9** ✅ | **Low** | Closure: rename the `Trail*` shared classes to generator names in one commit, how-to guide with worked examples (row, staircase, spiral, train, ring of delayed echoes), README line, checklist of section 7 verified in game, status here. | Everything compiles and every check passes after the rename; checklist verified. |

Reasoning levels measure how much has to be invented and the risk of breaking something, not lines of code. AR0–AR1, AR3–AR4 and AR7–AR9 lean on existing behaviour (the per-instance copy drawing, `poseLag` / `poseTime`, the Trail limb filter and tree, the bone-tree list); AR2 and AR6 are where new design lives.

**Condition for the lowered levels of AR3 and AR4:** they assume the offset, rotation and scale components of the instance can place a copy both in the local space of the form and in world axes. This was read, not verified. If local space needs a new placement path, AR3 and AR4 go back to **High**; AR2 verifies it first and records the result here.

## 7. Verification checklist (in game, AR9)

1. Fixed count 5 with relative X = 1: a row touching the original; constant X = 2: a spaced row; both together add up.
2. Fit length 10 with constant 2: five copies (the original plus four); change the step and the count follows; the cap clamps a huge length and shows the notice.
3. Object offset with a second replay rotated and raised by a keyframe: a spiral staircase; local versus world space.
4. Members mode with a limb (an arm): the step follows the arm's animation.
5. Delay 3 without Delay position: the pose of each copy runs behind, the row stays put; with Delay position: the row trails the form.
6. A Variables rule on `var.index` for opacity, scale and rotation per copy.
7. Scope Limbs: only the chosen limbs repeat.
8. An Array above and below a Trail; two Arrays; an Array in an animation state (no replay picker).
9. Maximum-of-copies setting changed, 1000 copies, film scrubbing, playing and video export give the same frames.
10. Save and reload the film; an old film opens as before.

## 8. Edge cases

- **Count 1 / length smaller than a step:** only the original; no error.
- **Zero step in Fit length:** one copy.
- **Object offset with scale 0 or a very large object:** the step collapses or explodes by construction; no clamping beyond the cap.
- **The offset object is the carrier itself:** the step is the identity; one visible stack.
- **A replay that is deleted or renamed after being picked:** zero step, picker shows it as missing (strings in AR6).
- **Delay with a Freeze-less Array:** the delay is pose-only by default, so there is no history to record unless *Delay position* is on.
- **Particles and sounds** of the form are not copied, as for every copy.

## 9. Open questions and unverified assumptions

- **Cost of many copies.** 1000 copies per frame may be too heavy for forms with many bones. AR3 decides between drawing everything (setting responsibility lies with the user), a distance culling, or a per-frame budget; recorded in the AR3 notes.
- **Size of the form** (D-A6): the code has a hitbox for model and mob forms; for others the fallback is 1 block. AR2 reads the form API to see what exists and records which forms use which source.
- **Replay lookup from a modifier.** That a modifier running in the film adapter can reach the replay list and the transform of another replay at a given tick (it should, as the film adapter already evaluates replays) is read, not verified; settled in AR6.
- **Single-selection mode in the bone tree.** The list was extended with horizontal scrolling; a `single` mode is a small change, but how the selection is saved (path of the limb) is decided in AR7.
- **Compose with nesting.** `TrailNesting` composes `livePose`, lags and offsets for Trail inside Trail; Array inside Trail and Trail inside Array reuse it, but the position-delay case is the one to check (AR3).
- **Rename timing.** Renaming late (AR9) leaves the code reading "Trail" for a while; accepted to keep each phase reviewable.

### AR0 implementation notes ✅

- **`CopyPlanner`** (`modifiers/trail`, functional interface): `plan(tick, parent) -> List<TrailInstance>`, a generator bound to its settings and host. `TrailPlanner.of(settings, host)` builds the Trail's; the static `plan` methods stay, so every caller and check is unchanged.
- **`TrailNesting.Level`** is now `Level(CopyPlanner planner, double window)`; the old `Level(TrailSettings, TrailHost)` stays as a secondary constructor. `plan` and `window` no longer touch Trail types, so an Array level can be nested later. The accessors `settings()` and `host()` were removed (nothing outside `TrailNesting` read them).
- **Decision: the shared record stays `TrailInstance`.** `TrailInstance` is already what the three adapters, `TrailTiming` and `TrailNesting` read, and the Array can fill it (`frozen = false`, `anchor = 0`). A second `CopyInstance` interface would only duplicate its accessors; it becomes a rename in AR9.
- **Moved to later phases:** `TrailTiming` still takes `List<TrailModifier>` (it reads `laterUseCopyTime`); a small generator interface for it goes with the settings split in AR2. The adapters' "first Trail" is AR1.
- **Checks:** `trail_freeze_mode`, `trail_phases`, `trail_factors`, `trail_threshold`, `trail_mobs`, `rule_time`, `rule_time_trail`, `rule_time_state`, `replay_order`, `result_pose_deltas`, `overlay_pose` and `overlay_transform` pass unchanged; `compileClientJava` compiles. No behaviour change, nothing to verify in game.

### AR1 implementation notes ✅

- **`CopyGenerator`** (`modifiers/trail`, implemented by `TrailModifier`): `modifier()`, `copiesBodyParts()`, `laterUsesCopyTime()`, `drawsCopies(...)` and `level(...)`. It is exactly what the adapters, `TrailTiming` and the limb filter read from a generator. `TrailModifier` got the bodies moved out of `TrailCopies` (`active`'s test and the loop of `levels`), unchanged. **`TrailAxisProvider`** (was `TrailCopies.AxisProvider`) moved to the main module so `level` can take it.
- **`TrailCopies`** `active` and `levels` are now thin loops over generators; `skipsBodyParts`, `setResultSide` and `armPoseResultSide` take a `CopyGenerator`. `CopyRenderer`, `TrailLimbFilter`, `TrailTiming` (`List<? extends CopyGenerator>`) and the three adapters work on generators; `Modifier` fields they need (`targetFilter`, `instanceId`) come through `generator.modifier()`.
- **Draw options come from the outermost generator**, as they did from the first Trail with nested Trails (scope, limbs, body parts). That is intrinsic to the nesting, not a limit of this phase.
- **Left Trail-specific on purpose:** the live renderer records the path of the entity, so it reads `breakDistance` (and the time density of its axis provider) from a `TrailModifier`; it falls back to 8 blocks for another generator. The Array has no path.
- **Not done:** the settings and instance-variable split (AR2), the rename (AR9). No behaviour change.
- **Checks:** the same twelve checks pass unchanged; `compileClientJava` compiles; `check_modifier_type_contract.py` keeps only its known `color_mask` failure. The adapters need the client, so the draw itself is compile-verified; in game, a Trail (Freeze, Position only, Follow all, Limbs scope, nested Trails) must look as before in a film, a live form and the editor preview.

### AR2 implementation notes ✅

- **The condition of the lowered levels, verified: partly false.** The translation of a `TrailInstance` (`offsetX/Y/Z`) is in the **world** (the adapters add it to the position of the entity); rotation, scale and pivot are already **local**. World space works as is, but local space needs a translation in the frame of the form, which the planner cannot compute (it does not know the yaw of the entity). New component **`TrailInstance#localOffset`** (`TrailLocalOffset`, last component; the old constructors give `NONE`; `hasLocalTransform` includes it; `TrailNesting` adds the offsets of the levels). **Not read by any adapter yet:** AR3 adds the translation to `InstanceDrawState` and `CopyRenderer#applyLocalTransform` (translate before the pivot, rotation and scale), which the three adapters share, so AR3 and AR4 stay at **Medium**.
- **Shared parts extracted for real now** (the settings split moved here from AR0): `CopyHost` (`firstTick`, `generatorId`, `overrides`; `TrailHost` extends it), `CopyOpacity` (the fade; `TrailPlanner#opacity` delegates) and `CopyVariables` (opacity, delay, shadow, the transform variables and the per-limb family; `TrailVariables` keeps them as aliases so nothing changed). `TrailSettings` stays as it is: the Array has its own record (`ArraySettings`), nothing else needed to be shared.
- **New `modifiers/array` package:** `ArrayModifier` (`bbs:array`; fit type, count, length, relative and constant offsets, space, delay, delay position, minimum opacity, fade curve, reverse, shadows, fade in, propagate, later-use-copy-time), `ArrayModifierType`, `ArrayVariables`, `ArraySettings`, `ArrayStep` (the maths), `ArrayPlanner`, `ArrayHost` (form size, offset object), `ArrayTransform`, `ArrayFitType`, `ArraySpace`.
- **Maths:** the translation of copy `i` is exact (the sum of the step, scaled and turned again at every copy). The rotation of copy `i` is the step rotation `i` times and its scale the step scale to the power `i`; a step that both rotates and scales unevenly would need a shear a copy cannot draw. Euler angles come out of a quaternion, so 180 degrees about Y reads as (180, 0, 180): the same rotation.
- **Planner:** by default the copy is the present with a live pose (`livePose`, `poseLag = k * delay`, as Follow all); with Delay position the place is read at `tick - k * delay` and the offset object is read at that instant too (D-A11). A copy is visible when its pose time is not before the first tick; it fades in over `fadeIn`. Rules reach opacity, delay, shadow, translate / rotate / scale / pivot and the limb deltas; the base values of the rotate and scale variables are those of the placement, so a rule that sets them replaces the step's. In local space the translate variables start at 0.
- **Maximum of copies:** `BBSSettings.arrayMaxCopies` (`array_max_copies`, default 1000, minimum 1, no maximum), strings in the 22 languages (the less common ones need a native review). `ArrayModifier#maxCopies` reads it and falls back to 1000 when the settings do not exist.
- **Deviations:** (1) **The type is not registered** in `BuiltInModifierTypes`: without a panel it would show in the picker; registration, the strings of the type and of the parameters, and the contract check go with AR5. (2) `master` has no fade when `enabled` changes (the Trail has one); eye button and keys switch it on and off. (3) `CopyGenerator#level` builds the Array level with the defaults (1 block, no object): AR3 widens `level` so the adapter hands its form size and offset object (and `TrailAxisProvider` stays Trail-only). (4) The object-offset fields (replay, mode, member) are not stored yet; they arrive with AR6 and AR7.
- **Check:** `check_array_modifier.py` (`ArrayModifierCheck`): step, fit length and its cap, row and spiral placements, local versus world, delay of the pose and of the position (with a moving object), hidden copies, fade, rules per copy, form size, nesting with a Trail in both orders, the shape of the type. The twelve Trail checks pass; `compileClientJava` compiles; `check_modifier_type_contract.py` keeps only its known `color_mask` failure.

### AR3 implementation notes ✅

- **Local offset drawn:** `InstanceDrawState` carries `localX/Y/Z` (loaded from `TrailInstance#localOffset`, counted by `hasLocalTransform`), and `CopyRenderer#applyLocalTransform` translates by it before the pivot, the rotation and the scale. The three adapters share that call, so the film, live and preview adapters all draw it; the world translation is unchanged.
- **`CopyEnvironment`** (record: axes of the Trails, size of the form, offset objects) replaces the `TrailAxisProvider` parameter of `CopyGenerator#level`; `TrailCopies.levels` keeps its old overload (axes only) and adds one for the environment. The film adapter hands the axes of the replay and **the size of the form** (`TrailCopies.formSize`: its hitbox when the form has one, otherwise `null` and the Array uses 1 block). The offset objects stay `null` until AR6.
- **Window:** the level of an Array reports `(count - 1) * delay`, so the baked poses reach back as far as the lag of the last copy (`TrailFilmRenderer` already adds the windows of the levels to the bake).
- **Nothing else changed in the film adapter:** an Array copy is a live-pose, non-frozen instance (as Follow all, without the anchor), so `drawCopy` places it at its time, reads the pose at `poseTime`, and `TrailTiming` delays the modifiers before it by the lag; with Delay position it is an ordinary delayed instance. Compile-verified only.
- **Cost of many copies:** not measured (no way to run the client here, and the type is not registered). Recorded as an open step: measure with 100 / 500 / 1000 copies in game once AR5 makes the Array reachable, then decide between drawing everything, a distance culling or a per-frame budget (section 9).
- **Checks:** `ArrayModifierCheck` also covers the draw state (local versus world), the level an adapter gets (size of the form, window) and `drawsCopies` (copies, count of one, disabled). The twelve Trail checks pass and `compileClientJava` compiles.

### AR4 implementation notes ✅

- **Live forms (`TrailLiveRenderer`):** nothing in the draw path needed to change. The place of a copy is sampled from the recorded positions at `instance.time()`: the present for an Array by default (so the copy is over the form plus its local or world offset), the delayed instant with Delay position. The pose is read at `clock - poseLag` for a live-pose copy and at `clock - timeOffset` otherwise, which is the lag in both cases; `ShiftedFrames` shifts the frames of the form by the time offset of the copy, also its lag. The history window already includes the lag of the last copy (the level's window, AR3). The adapter now hands the level the form size (`CopyEnvironment`).
- **Form-editor preview (`TrailPreviewRenderer`):** a copy has no place of its own, so the preview shows the Array as the copies at their local or world offsets. For a copy that is the present with a pose behind (`livePose` and not a stamp) the frames of the form and the preview clock run `poseLag` behind, instead of the age of a stamp; stamps and Position-only copies keep what they had (their `poseLag` is 0 or they are frozen). Also hands the form size.
- **No offset object in these hosts** (no film, D-A12): `CopyEnvironment.objects` is `null` there; AR6 decides what a limb of the form itself gives.
- **Compile-verified only** for the two adapters; all thirteen checks pass. To check in game once AR5 makes the Array reachable: a morphed player or a mob with an Array (relative X, delay) leaves a row whose pose runs behind; the editor preview shows the row; a Trail in the same stack looks as before.

### AR5 implementation notes ✅

- **Registered:** `ArrayModifierType` in `BuiltInModifierTypes` and `ArrayModifierClientDescriptor` in `ModifierClientDescriptors` (`ALL_DIRECTIONS` icon, purple accent), so the picker offers it. `check_modifier_type_contract.py` now walks the Array too and reports only the known `color_mask` failure.
- **Panel (`UIArrayModifierPanel`):** four sections. *Count*: fit type (fixed count / fit length), the count **or** the length (the rows are rebuilt when the fit type changes), shadows, include body parts. *Offset*: space (local / world), relative offset X Y Z, constant offset X Y Z (three trackpads in a row each). *Time*: delay, delay the position, later modifiers use the copy time. *Opacity*: minimum, fade curve (interpolation menu; the Array has no keyed curve), reverse, fade in. Animatable values go through the timeline sink as in the Trail panel; fit type, count, space and the toggles are stored values.
- **Strings:** 32 keys in the 22 languages (sections, labels, tooltips, the type name and description, the six per-axis parameter labels, the description of the parameters). The Trail keys that already fit (delay, minimum opacity, fade curve, reverse, fade in, shadows, include body parts, the "later modifiers" label, the opacity section) are reused, so the Array and the Trail always say the same. The per-axis labels are the label of the offset plus the axis letter. `organize_lang.py --parity` lists nothing new; **the less common languages need a native review** (the same note as the earlier phases).
- **Deviation:** the notice that the cap clamps the count is a sentence in the tooltips of the count and the length ("Limited by the Array maximum in the settings"), not a live message next to the field.
- **Saved data:** an Array saved with every value changed loads with the same values, and a default Array loads by default (`ArrayModifierCheck`).
- **Checks:** `ArrayModifierCheck` also covers the round trip and the registration; the twelve Trail checks, `check_rule_target_tree`, `check_rule_value_types` and `check_modifier_stack_gate` pass; `compileClientJava` compiles. The panel is compile-verified only.
- **To check in game** (AR3 to AR5 together, section 7 items 1, 2, 5, 6, 8 and 10): add an Array from the picker; a row appears with relative X; constant offset adds; fit length changes the count; the cap clamps; delay shows the pose behind and Delay the position makes the row follow the form; a rule on `var.index` for opacity / scale / rotation; Array above and below a Trail; save and reload. **Also measure 100 / 500 / 1000 copies** (the open cost question of AR3).

### AR6 implementation notes ✅

- **The picker already existed:** the colour mask panel chooses a replay of the film by its `uid` (`ReplayChoice`: the film of the editor, the list as a context menu, the label, `Replay#ensureUid`). The Array reuses it instead of a new widget, with a button and a clear icon. Reading the film from the film adapter is also what the masks do (`FilmReplayPlaces`).
- **Stored value:** `ArrayModifier#objectReplay` (`object_replay`, the uid; empty = none), not keyed. The uid survives reordering and deleting other replays.
- **Maths (`ArrayObjectOffset`, pure):** the transform of the target replay in the frame of the carrier, from two places (position and body yaw), built in the same frame the film draws a form in (translation, then a turn of minus the body yaw). Translation in the local frame of the carrier, rotation about Y as the difference of the yaws; scale 1. A replay that is the carrier gives no step.
- **Adapter (`FilmObjectOffsets`):** looks the uid up among the replays of the film the carrier is in and reads the `x`, `y`, `z` and `bodyYaw` keys of **both** replays at the requested time, so the object is read at the present, or at the delayed instant of each copy with Delay position (D-A11). A missing uid or a replay outside a film gives no object: zero step, the other offsets still apply. Only the film adapter hands it over (`CopyEnvironment.objects`); the live and preview hosts have no replays (D-A12).
- **Panel:** in a film the Offset section gets the *Offset object* row (button + clear) and, when the chosen replay is gone, a warning line; outside a film the row is left out. The button label and the "choose a replay" text are the ones the mask uses. New strings: `array.object`, `.object_tooltip`, `.object_missing` in the 22 languages (native review for the less common ones).
- **Limits to know:** the position comes from the movement **keys**, not from the entity as drawn, so a transform overlay on the target or the carrier does not move the step; a replay that moves by something other than keys (the player of a live recording) is not followed. The step is the position and the yaw only (a replay carries no pitch, roll or scale here). Scaled or pitched objects arrive with Members mode (AR7), where a limb gives a full transform.
- **Checks:** `ArrayModifierCheck` covers the relative place (no turn, a turned carrier, the same replay), the step it gives to every copy and the stored uid in the round trip. The twelve Trail checks and `check_modifier_stack_gate` pass; `compileClientJava` compiles; the contract check keeps only `color_mask`; the panel and the adapter are compile-verified only.
- **To check in game:** a second replay with a keyed position (and a yaw) next to the one with the Array: the row steps by that offset (a staircase if it is raised, a spiral if it turns); remove the replay and the warning shows; the row does not appear in the form editor.

### AR7 implementation notes ✅

- **The single-selection tree already existed too:** choosing the attachment of an anchor (`UIAnchorKeyframeFactory.displayAttachments` with `UIBonePickerContextMenu`) lists the limbs and body parts of the form of a replay as one searchable tree where only one can be picked, and gives the path the matrix cache (`FormRenderer#collectMatrices`) is keyed by. The Array reuses it, so `UIBoneTreeList` did not need a `single` mode. It is not the tree of the Limbs scope (D-A13), which stays apart for AR8.
- **Stored values:** `object_mode` (`ArrayObjectMode`: Form 0 / Members 1) and `object_member` (the path; empty = the whole replay), both not keyed. Choosing another replay clears the member.
- **Maths:** `ArrayObjectOffset#fromMatrix` reads a matrix as translation, rotation (XYZ degrees) and scale (the lengths of its columns); a shear reads as the closest rotation and scale. A limb with a scale makes the copies grow by it to the power `i`.
- **Adapter (`FilmObjectOffsets`):** in Members mode it collects the matrices of the form of the target entity (`collectMatrices`), takes the limb's, and composes `carrier frame⁻¹ · target frame · limb`, all as the film draws them. Found once per draw and used for every time asked.
- **Panel:** with a replay chosen, *Object mode* (Form / Members); Members adds the limb button, which opens the picker, and a clear icon. Strings: 6 keys in the 22 languages (`object_mode`, tooltip, `_form`, `_members`, `object_member`, `object_member_none`; native review for the less common ones).
- **Deviations / limits:** (1) A limb is read **at the present only**: with Delay position the copies take the limb as it is now (the whole-replay object is still read at each delayed instant). Reading a limb at another time would mean replaying the form (`FilmAnchorSampler` does it, too heavy per copy). (2) **Outside a film** (D-A12) Members is not offered, nor the object: reading a limb of the form that is being drawn needs an entity in the shape the live and preview hosts do not have; left for later if it is wanted. (3) An empty limb in Members mode uses the whole replay.
- **Checks:** `ArrayModifierCheck` covers `fromMatrix` (translation, rotation, scale), the growth of the copies by a limb scale, the mode and the stored values in the round trip. The twelve Trail checks and the stack-gate check pass; `compileClientJava` compiles; the contract check keeps only `color_mask`. Adapter and panel are compile-verified only.
- **To check in game:** pick a replay, switch to Members and pick an arm of a model: the row steps by the arm's transform and follows its animation; pick another limb and it replaces the first; change the replay and the limb clears.

### AR8 implementation notes ✅

- **No code was needed for the scope:** everything that makes the Limbs scope work was already generic since AR1 and AR2. The type lists `FORM` and `LIMB` in `getSupportedScopes`, so the base panel offers the scope and its limb selector (the form tree with the checked bones, which is the tree of D-A13 and has nothing to do with the single-selection tree of AR7). `TrailLimbFilter` reads `targetFilter` of the modifier through `CopyGenerator#modifier`, and the film, live and preview adapters already call it for the outermost generator. `ArrayModifierType#getVariableFamilies` returns the per-limb family (`CopyVariables.LIMB`) and `ArrayPlanner` reads the limb deltas of each copy with `TrailLimbDeltas.read`, so a Variables rule on `var.limb.<bone>.transform.*` works per copy.
- **Check added** (`ArrayModifierCheck`): the type works in both scopes and exposes the limb family, the Array carries the target filter, and a rule that sets a bone delta on one copy gives that copy, and only that copy, a delta with the value the rule set.
- **Left as it is (Trail behaviour):** with several generators in a stack the scope and the limbs come from the outermost one; the Limbs scope of a mob form copies only the bones the filter reaches.
- **To check in game:** an Array in the Limbs scope with only an arm checked: only the arm repeats; a rule on `var.index` moving a bone per copy; a mob form in the Limbs scope.

### AR9 implementation notes ✅

- **Rename** (one pass, files moved with `git mv`, every reference in `src` and `tools` updated; the packages stay): `TrailInstance` → `CopyInstance`, `TrailNesting` → `CopyNesting`, `TrailTiming` → `CopyTiming`, `TrailRotation` → `CopyRotation`, `TrailLocalOffset` → `CopyLocalOffset`, `TrailLimbDeltas` → `CopyLimbDeltas`, `TrailPhases` → `CopyPhases`, `TrailCopies` → `CopyAdapters`, `TrailLimbFilter` → `CopyLimbFilter`, `TrailFilmRenderer` → `CopyFilmRenderer`, `TrailLiveRenderer` → `CopyLiveRenderer`, `TrailPreviewRenderer` → `CopyPreviewRenderer`. What is Trail-only keeps its name (`TrailPlanner`, `TrailSettings`, `TrailHost`, `TrailAxis`, `TrailAnchor`, `TrailFreezeMode`, `TrailModifier`, the variables of the Trail...). **The earlier blueprints and guides keep the old names** (they describe the code as it was when written); this map is the way back.
- **Guide:** [how-to-modifier-array.md](how-to-modifier-array.md) (the step, the count, time, scope, eight worked examples, limits); README line added.
- **Checks:** the sixteen checks pass after the rename (`check_array_modifier`, the twelve Trail ones, stack gate, rule target tree, rule value types); `compileClientJava` compiles; the contract check keeps only the known `color_mask` failure.
- **Section 7 (the in-game checklist) is not verified**: nothing of AR3 to AR8 has been run in the client. Open points to settle there: the cost of 100 / 500 / 1000 copies (draw everything, distance culling or a per-frame budget), whether the panel layout is comfortable, and the translations of the less common languages.

## Summary of the series

| Phase | What it left |
|---|---|
| AR0–AR1 | `CopyPlanner`, `CopyGenerator`, the adapters on generators; the Trail unchanged |
| AR2 | The domain (`modifiers/array`), the shared parts (`CopyHost`, `CopyOpacity`, `CopyVariables`), the setting |
| AR3–AR4 | Local offset drawn; film, live and preview adapters |
| AR5 | Panel, strings, registration |
| AR6–AR7 | Offset object by replay and by limb |
| AR8 | Limbs scope (generic wiring, one check) |
| AR9 | Rename, guide, closure |

### Follow-up: replay picker widget (after AR9)

- **`UIReplayPicker`** (`ui/film/replays`, reusable): a row with the preview of the form and the name of the replay (or "No replay selected" / "Replay not found"), a clear icon, an **eyedropper** and, on clicking the row, a **list of the replays of the film that opens right under it** (inside the panel, six rows and a scrollbar; the widget grows and tells its owner to lay out again). Replaces the button and the clear icon of the *Offset object* row of the Array. The colour mask still uses `ReplayChoice` (its menu); it can take the widget later.
- **Picking in the 3D view:** the alt-pick of the film view already highlighted the replay under the mouse and gave its name. `FilmPickingController` gets `requestPick(callback)` / `cancelPick()` / `isPickRequested()`: while a request is armed the view behaves as with Alt held (highlight and name card), the gizmo is off, the next left click on a replay gives it to the callback, and a right click, a click on nothing or Escape cancels. The eyedropper shows as pressed while armed and pressing it again cancels.
- **Strings:** `bbs.ui.film.replays.picker.none / missing / pick` in the 22 languages (native review for the less common ones). The list has no categories (the replay list of the editor has them).
- **Checks:** compile-verified only (UI and the 3D view need the client); the contract and Array checks pass.

### Follow-up: Members picker with two trees (after AR9)

- **`UIMemberSelector`** (`modifiers/ui/limb`) replaces the button that opened the flat list of the anchor picker. In Members mode the *Limb* row is now always a form tree (left half) and the bones of the form picked in it (right half), like the Limb selector of the scope but with no check boxes and no buttons, and with a single row chosen among all the forms and body parts (the *self* row of a body part is its own transform). The tree of the Limbs scope stays apart.
- **Stored value unchanged:** the attachment path (`0/1/arm`). The selector converts between the Limb-target ids it lists (body-part uids) and that path (body-part ids): `path` going out, `locate` to mark the chosen row and open its form when the Array is shown again. The *self* row of the root form is the empty path, which is the whole replay.
- **Strings:** `array.object_member_none` is gone (no button left to label), from `UIKeys` and the 22 languages.
- **Compile-verified only;** the Array check and the contract check are unchanged.

### Follow-up: picker fixes (after AR9)

- **Scroll of the bone list:** choosing a bone made the panel build the section again, which listed the bones again and scrolled to the row. `UIMemberSelector#set` now does nothing when the form and the chosen path are the ones already shown.
- **Mob limbs with no step:** the matrices of a mob's bones are recorded while the model is drawn (`MobPoseRenderContext#afterRotate`), and a part that is hidden is not drawn, so the saddle and the bridle of a camel without them had no matrix and the Array fell back to no object. While matrices are being collected (nothing is drawn then) `prepare` now shows the skeleton parts, and `exit` puts their visibility back. **This is the diagnosis from reading the code; it has not been run.**
- **Replay picker:** with no replay chosen (or a missing one) the row shows the replay icon in the place of the preview.

### Follow-up: every option of the Array is keyable (after AR9)

- **What is keyable now:** besides the numbers it already had, the **fit type, the count, the offset space, the object mode** (numbers: they are float values so a key can hold them and are rounded when read), **delay the position, shadows, include body parts, later modifiers use the copy time** (toggles), **the offset replay and the offset limb** (texts, read as the key before the tick) and the **scope**, which the type now keys with the weights of the Form and of the Limbs like the Shake does (`supportsKeyedScopeWeights`). The per-limb checks of the Limbs scope were already keyed.
- **Read at the tick:** `ArrayModifier#settings` reads every option from the keys (`ModifierParamResolver`); `CopyGenerator` options the adapters read (`copiesBodyParts`, `laterUsesCopyTime`, and the new `scope`) take the keys and the tick, and `CopyLimbFilter`, `CopyAdapters#skipsBodyParts`, `CopyRenderer#stateOf` and `CopyTiming#modifierTicks` pass them (the Trail returns its stored values, unchanged). `CopyEnvironment.ObjectOffsets` is asked with the keys and the tick, and `FilmObjectOffsets` reads the replay, the limb and the mode through them.
- **Scope at a tick:** the one whose keyed weight is on while the other is off (the rule the panel already used to show it); no keys, or both on, keep the stored scope.
- **Panel:** every control writes a key at the playhead on a film (the timeline sink) and stores outside one; the picker and the limb selector write and read their texts the same way. The timeline gets a row for each option (`ArrayModifierClientDescriptor` labels).
- **Rules:** the new options are declared variables (`fit_type`, `offset_space` and `object_mode` as enums, the toggles as booleans), so a Variables rule can drive them; the option labels reuse the words of the buttons (6 keys copied into the 22 languages). `count` is the context variable of every generator, so it is not declared twice. A text (the replay, the limb) is keyed but not a variable.
- **Contract check:** keyed texts are skipped like links (no rule writes a replay), which also removes the old `color_mask` failure: **the contract check now passes completely.**
- **Left unkeyed:** the **fade curve** (an interpolation with arguments; the Trail only keys it as a curve over the copies, not over time) and the size cap, which is a setting.
- **Checks:** `ArrayModifierCheck` covers the keys of the count, fit type, space, toggles and texts, the scope switching with its weights, and the unchanged stored values without keys; all sixteen checks and the contract check pass; `compileClientJava` compiles. The panel and the timeline rows are compile-verified only.
- **Not verified:** whether the timeline shows and edits the new rows (text rows and the scope keys) as comfortably as the existing ones.

### Follow-up: timeline tracks of the Array (after AR9)

- **No "scope · replay" weight track** for a type without the Replay scope: `ModifierKeyframeSheetBuilder` only builds it when the type supports that scope (the Array, and also the Glint, had it with no meaning).
- **Reverted at the author's request:** the mode button for the option tracks and the replay picker for the replay track were taken out again (`ModifierEnumTracks` and the changes of the float and string keyframe editors); those tracks keep the plain trackpad and the text box. Only the removal of the replay-scope track stays.
- **Compile-verified only;** the Array and contract checks pass.

### Follow-up: the limb track shows the tree (after AR9)

- The keyframe editor of the `object_member` track now shows `UIMemberSelector` (the tree of forms and bones, one row chosen) and **under it the text box with the path**, which stays and follows the row chosen, so a limb of a form that is not the one shown can still be read. The tree is of the form of the replay the Array points to at that key: the `object_replay` key that holds at the tick, or the stored replay when it has none. A row chosen writes the key; typing in the box writes it too. Found when first drawn (the editor is not in the tree when it is built). Compile-verified only.

### Follow-up: the distance fade counts the separation of the Array (after AR9)

- **Why:** the minimum travel of the Trail (*Min distance* and *Distance fade*, with *Hide when still*) is measured on the path of the form between the time of the copy and now. An Array sets copies apart in **space**, not in time, so all the copies of one wake of the Trail shared the same factor and an Array that spread them far did not help: the copies stayed transparent until the form had travelled.
- **Option:** the Trail has *Count separation* (`separation`, stored; strings in the 22 languages). With it on, the distance of a copy is the path of the form **plus** how far the offsets of the nesting (the Array: local and world translation) set the copy apart from the form. Off by default, so nothing changes for the existing scenes.
- **How:** the Trail with the option does not apply the factor itself: `CopyInstance` carries a `CopyFade` (threshold, path, times, curves) and `CopyNesting` applies it once the copy is composed, with the length of the composed offset, so it works with the Array before or after the Trail. With two Trails that count it, the inner one wins. A Trail alone behaves as before (its own offsets are the only separation).
- **Checks:** `TrailThresholdCheck` (the extra distance) and `ArrayModifierCheck` (a still form: the copies set apart by an Array stay hidden without the option and show with it); all the others pass.

### Follow-up: longest life of a Trail copy (after AR9)

- **Why:** in Distance spacing a copy is placed where the form was along its path, so while the form stands still the copies had nothing to age them out.
- **Option:** the Trail has *Limit life* (`limit_life`, off by default) and *Max life* (`max_life`, ticks, 100 by default), stored values (not keyed). With it on, a copy whose age (the ticks since the instant it shows: the `delay` variable) reaches the limit is gone; if the Trail has a *Fade in*, the copy fades out over that many ticks before the limit, and with none it is a cut. It applies to every spacing and to stamps (Freeze) too.
- **How:** `TrailSettings` gets a last component `maxLife` (0 or less is no limit; the older shapes of the record give 0 and every `with*` keeps it); `TrailPlanner#lifeFactor` multiplies the opacity of the copy by it. The strings (`limit_life`, `max_life`, tooltip) are in the 22 languages (native review for the less common ones).
- **Check:** `ArrayModifierCheck` (copies 5, 10 and 15 ticks old with a life of 12: the third is gone; the life survives the other `with*` changes; the fade out).

### Follow-up: the fade out of the life of a copy (after the above)

- The first version faded a copy out over the *Fade in* ticks (4 by default) and in Distance spacing that was a cut. The Trail now has its own **Fade out** (`life_fade`, ticks, 40 by default; `TrailSettings#lifeFade`): a copy is full opacity until it is (*Max life* − *Fade out*) ticks old, fades linearly to nothing at *Max life* and is gone; 0 is a cut. A fade longer than the life fades over the whole life. The tooltip of *Limit life* and the new label are in the 22 languages (native review for the less common ones).

### Follow-up: the object offset in time with the drawn replays (after the above)

- **The bug:** a replay is drawn at the interpolation between the previous tick and the current one of its entity, **one tick behind the film time** (`CopyFilmRenderer` already reads the movement of a copy at `time - 1` for this). The object offset of a whole replay was measured from the keys at the film time itself, so a copy (and the copies of the copies of a Trail) was set apart from the drawn form by where the object and the form would be a tick later. While both move it is a constant error; when the form stops with a cut it jumps, and the copy shows a tick of movement ahead of where it should be.
- **Fix:** `FilmObjectOffsets` reads the keys of the carrier and of the object at `time - 1`, where they are drawn. A limb (Members mode) was already read from the drawn entities, so it did not have it. Compile-verified; it needs the film to see.
