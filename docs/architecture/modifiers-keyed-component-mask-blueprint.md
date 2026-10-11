# Modifiers — Keyed component-mask blueprint (per-keyframe weights)

> **Status:** Draft for sign-off (no implementation yet).  
> **Trigger:** Film inspector edits to mask toggles (and perceived “per keyframe”
> chrome) currently mutate the shared `Modifier` instance, so all keys on the
> track share one mask. Desired: each key stores its own mask state, and an
> axis going off between keys **fades toward 0** instead of holding then
> hard-cutting.  
> **Related:** [modifiers-core-blueprint.md](modifiers-core-blueprint.md) §
> keyframe maps; [modifiers-sequential-composition-blueprint.md](modifiers-sequential-composition-blueprint.md)
> (sample → delta from mask); plan phases in
> [../plans/modifiers-implementation-phases.md](../plans/modifiers-implementation-phases.md).

---

## 0. Impact analysis (Phase 0)

| Question | Answer |
|----------|--------|
| **Subsystem** | Modifiers keyframes + DATA pose playback + film/form inspector mask chrome |
| **Files (est.)** | Domain: `ModifierKeyframePaths`, new resolver/helper, `ModifierTransformCompose` / `ModifierPosePlayback`, optional `IModifierType` hook, ownership transfer. Client: `UIModifierComponentMaskSection`, `ModifierAnimatableSink` / timeline sink, sheet builder, possibly Shake panel wiring. Docs: this file + phases row when signed off. **>~5 files → architecturally significant.** |
| **Existing reuse** | `ModifierKeyframeMaps` + `ModifierKeyframeResolver.resolveFloat`; sparse path scheme; `ModifierComponentMaskLayout` for UI rows; form `componentMask` as defaults |
| **Blast radius** | Shake (and future transform DATA types using component mask). Form editor defaults unchanged when no maps. Playback deltas per axis. Undo/ownership promote paths that copy animatable channels. |
| **Domain vs adapter** | Weights + resolve + compose = **Domain**. Toggle UI + sink writes + sheets = **Adapter**. |

---

## 1. Problem statement

| Today | Desired |
|-------|---------|
| `componentMask` (and scope / limbs / envelope) live on the shared `Modifier` in form/context stack | Mask **weights per keyframe** on film/animation-state maps |
| Timeline mask toggles call `modifier.componentMask.setComponent` → affect whole clip | Toggle at selected key writes **that tick’s** channel value |
| Playback: axis in set → full sample; out of set → 0 (hard gate) | Axis weight interpolates **0…1**; sample × weight → soft fade to 0 |
| Only `amount` / `speed` are in `getAnimatableParams()` | Mask components also keyable (floats), without requiring 12 `ValueFloat` fields on the instance |

**Out of scope for this blueprint (unless sign-off expands it)**

- Per-keyframe **scope** / limb targets (still instance-level; see §6).
- Per-keyframe `enabled` / `envelope` (same; envelope remains global scale).
- Changing procedural Shake phase rules or stack compose order (4l unchanged).

---

## 2. Design principle

Keep the existing split:

* **Form / context stack** = static **defaults** (`Modifier.componentMask` boolean set).
* **Replay / animation-state maps** = sparse **overrides** over time.

Extend overlays from “float params listed on the type” to “float **mask weights**
per component id”, resolved like `amount`/`speed`. The inspector toggle is a
convenience editor for weight **0 or 1** at the active tick; the dope sheet may
expose the same float channels for fine curves later.

Boolean keyframe channels (`resolveBoolean`) are **rejected** for this feature:
they hold/step and cannot express “transition toward 0”. Weights must be
**floats** with normal channel interpolation.

---

## 3. Data model

### 3.1 Channel paths

Extend `ModifierKeyframePaths`:

```text
instances/<instanceId>/<paramId>           # existing (amount, speed, …)
instances/<instanceId>/mask/<componentId>  # new (translate_x, rotate_y, …)
```

Suggested API:

* `maskPath(instanceId, componentId)` → full path  
* `isMaskPath(path)` / `extractMaskComponentId(path)` for ownership + sheets  
* Keep `extractParamId` behavior documented: for mask paths the “param” segment
  may be `mask/<componentId>` or helpers treat mask as a first-class branch
  (prefer dedicated extractors over overloading `extractParamId`).

### 3.2 Weight semantics

| Context | Resolved weight for component `c` |
|---------|-----------------------------------|
| `FORM_DEFAULTS` | `1` if `c ∈ componentMask.effectiveSelected(defaults)`, else `0` |
| `FILM_REPLAY` / `ANIMATION_STATE` with **non-empty** channel at path | `clamp(interpolate(tick), 0, 1)` |
| Maps null / channel missing / empty | Same as form default (above) |

**Empty instance mask + type defaults:** unchanged — `effectiveSelected(defaults)`
supplies which axes default to weight `1` when no keys exist.

**First timeline edit of an axis:** sink materializes a float key at the active
tick (`1` or `0`). Other axes without channels keep form defaults (no need to
duplicate a full mask into the map on first edit — sparse overlay rule from
core blueprint).

### 3.3 Instance `componentMask` role after this change

| Surface | Role of `Modifier.componentMask` |
|---------|----------------------------------|
| Form editor Modifiers tab | Authoritative defaults (as today) |
| Film / state timeline inspector | **Read fallback** for UI when no key at tick; **writes go to maps** when a timeline sink is mounted |
| Playback | Form-default weights only; never the sole source when maps have keys |

Do **not** remove the Value field; do not sync every keyframe back into the
instance set (that caused the current “all keys share one mask” bug).

### 3.4 Type API

Keep `getComponentMaskOptions` / `getDefaultComponentMask`.

Optional (recommended) on `IModifierType`:

```java
/** Component ids that may appear as mask/<id> float channels. Default: same as getComponentMaskOptions(FORM) union or ALL offered ids. */
default List<String> getAnimatableMaskComponents() { … }
```

Shake: return `ModifierTransformComponent.ALL_IDS` (or options for FORM). Sheet
builder and ownership transfer iterate this list **in addition to**
`getAnimatableParams()`.

---

## 4. Playback / compose

### 4.1 Sample path (`ModifierPosePlayback`)

Today: `writeShakeDelta(..., shake.componentMask, defaults, dx, dy, dz)`.

Target:

1. Resolve weight `w_c` for each relevant component id at `(context, maps, tick)`.
2. Pass weights into compose (new overload or small `float[]` / weight map).
3. Apply:  
   - translate: `delta.t.x = dx * w_translate_x` (etc.)  
   - rotate / pivot: same  
   - scale: `delta.s.x = 1 + dx * w_scale_x` (preserve identity when weight 0)

Helper suggestion (domain):

```text
ModifierComponentMaskWeights.resolve(context, maps, instanceId, tick, mask, defaults)
  → Map<String, Float> or float[12] aligned to ModifierTransformComponent.ALL
```

### 4.2 `ModifierTransformCompose.writeShakeDelta`

Add overload that takes **weights** (or replace boolean set gating with
weights). Unset / weight `0` ⇒ identity contribution on that channel (same as
sequential-composition blueprint).

Hard boolean set remains usable for form-only evaluation by treating
selected→1 / unselected→0.

### 4.3 Visual intent (accepted)

Keyframe A: Translate X on (`w=1`). Keyframe B: Translate X off (`w=0`).  
Between A and B, `w` interpolates → effective shake on X goes to 0 **smoothly**
(subject to the channel’s interpolation mode, same as `amount`). No hold-then-cut
unless the user sets CONST interp on that channel.

---

## 5. UI / adapter

### 5.1 Mask section dual binding

`UIModifierComponentMaskSection` gains an optional sink (or small
`ComponentMaskBinding`):

| Mode | Read | Write |
|------|------|-------|
| Form (no sink) | `componentMask.effectiveSelected` | `componentMask.setComponent` |
| Timeline (sink mounted) | weight at tick ≥ 0.5 ⇒ toggle on (or exact float if we later show trackpads) | `writeFloat(maskParam, on ? 1 : 0)` at sink tick |

Threshold `0.5` for toggle display is a UI convenience; playback uses the true
float.

### 5.2 Sink capability

`ModifierTimelineAnimatableSink.writeFloat` today requires
`modifier.get(paramId)` to be a `BaseKeyframeFactoryValue`. Mask weights are
**not** instance ValueFloat children.

**Change:** allow writes for known mask paths / param ids without an instance
field — `maps.getOrCreate(path, floatFactory)` (same pattern sheet builder uses
for amount/speed). Keep batching via `UIKeyframes` cache/submit.

Extend `ModifierAnimatableSink` if needed with `writeMaskWeight(componentId, w)`
or encode param id as `mask/<componentId>` consistently.

### 5.3 Sheet builder

* Optionally add child sheets under the modifier track for each animatable mask
  component (can be **phase 2** if inspector-only keys are enough for v1).
* Minimum v1: keys exist in maps when toggled; dope sheet may not list every
  axis until a follow-up (document as explicit slice).

**Recommendation:** v1 inspector writes + playback; v1.1 expand dope-sheet rows
for mask weights (otherwise tracks stay amount/speed only and keys are
“invisible” except via inspector — acceptable short-term if undo/resync works).

### 5.4 Refresh on key/playhead change

When the selected key or playhead moves, remount/rebind mask toggles from
resolved weights at that tick (same class of fix as amount/speed sink reads).

### 5.5 Form editor

Unchanged: edits instance mask only. No maps.

---

## 6. Scope / limbs / envelope (explicit non-goals)

| Field | Decision for this blueprint |
|-------|-----------------------------|
| `targetFilter.scope` | **Stays instance-level.** Changing scope in the film inspector updates the modifier for the whole clip (current behavior). Per-key scope is a separate, larger feature (filter topology over time). |
| Limb targets | **Instance-level** (same). |
| `enabled` / `envelope` | **Instance-level** for v1 of this blueprint. |
| Mask component weights | **Keyed** as specified above. |

If product later wants keyed scope, do not overload mask weights — add a
dedicated channel / model.

---

## 7. Ownership / promote / cleanup

`ModifierOwnershipTransfer` (and any path that copies `getAnimatableParams()`
channels) must also copy `mask/<componentId>` channels for
`getAnimatableMaskComponents()`.

Keyframe cleanup when removing a modifier continues to delete
`instances/<id>/` prefix (already covers nested `mask/…` if prefix delete is
used — verify).

---

## 8. Risks and trade-offs

| Risk | Mitigation |
|------|------------|
| Many channels (12 axes × N shakes) | Sparse maps: only create channels when user toggles; defaults cover the rest |
| Toggle hysteresis at 0.5 | Document; optional later: show float or snap keys to 0/1 only |
| Invisible keys if no dope rows | Ship inspector-first; follow-up sheets; or ship sheets in same PR if cheap |
| Sink without `BaseKeyframeFactoryValue` | Centralize factory choice next to sheet builder (one float factory) |
| Legacy projects | No mask channels → identical to today’s instance mask |
| Scope confusion | UI copy / tooltip: mask is per-key on timeline; scope is instance (when locales touched) |

**Rejected alternatives**

* Keying boolean mask set as one blob — no per-axis fade.  
* Keying booleans per axis — hold/cut, not fade.  
* Baking disabled axes into `amount` — cannot fade one axis while others stay on.  
* Writing mask back into `Modifier.componentMask` from the selected key — recreates the bug.

---

## 9. Relationship to BBS CML 2.2

2.2 is functional reference only. Do **not** copy monolithic film panels.
Reimplement on 3.0 maps + resolver + compose helpers.

---

## 10. Suggested implementation slices (ordered)

1. **Domain paths + weight resolver** — `ModifierKeyframePaths.maskPath`,
   `ModifierComponentMaskWeights` (name TBD), unit-logic pure Java.
2. **Compose / playback** — weight-aware `writeShakeDelta`; wire
   `ModifierPosePlayback` for film + animation-state contexts.
3. **Sink write path** — timeline sink can write mask floats without instance
   `ValueFloat`; ownership copy mask channels.
4. **Inspector bind** — `UIModifierComponentMaskSection` + panel: form vs
   timeline sink; rebind on tick/selection.
5. **(Optional same PR or follow-up)** Dope-sheet rows for mask weights +
   localization for any new chrome strings.
6. **Verify** — form tab still instance-only; film: two keys different X mask →
   smooth fade; undo; promote/demote; shaders on/off N/A for pose math.

---

## 11. Open questions (sign-off)

1. **Scope in film inspector:** confirm **instance-level** (this blueprint) vs
   also keying scope in the same effort (much larger).
2. **Dope sheet v1:** inspector-only mask keys first, or mask weight tracks in
   the same landing?
3. **Toggle threshold:** display on when `w ≥ 0.5`, or only snap UI to 0/1 and
   never show intermediate toggle state?
4. **Animation-state Modifiers timeline:** same sink rules as film in v1?
5. **Param path spelling:** `mask/translate_x` vs `components/translate_x` —
   prefer `mask/` to match UI vocabulary?

---

## 12. Definition of done (when implemented)

- [ ] Changing a mask toggle on film with a key selected does **not** alter
      other keys’ resolved weights at their ticks.
- [ ] Axis on→off across two keys fades contribution to 0 under default float
      interpolation (not a hard cut at the second key unless CONST).
- [ ] Form editor mask still edits instance defaults only.
- [ ] Empty maps / legacy files behave as today’s instance mask.
- [ ] Ownership transfer / remove cleanup handles `mask/` channels.
- [ ] Domain code has zero `net.minecraft.*`; imports organized; `runClient`
      smoke on film Shake + form tab.
