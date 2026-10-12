# Modifiers — Keyed mask + scope weights (timeline inspector)

> **Status:** **Signed off** for implementation (decisions §11).  
> **Trigger:** Film/animation-state inspector edits to mask toggles and scope
> currently mutate the shared `Modifier` instance, so all keys share one mask /
> scope. Desired: per-keyframe float weights, soft fades that **respect each
> keyframe’s interpolation**, dual Form×Limb application during scope
> crossfades, and multi-track inspector ownership (common chrome on parent track).  
> **Related:** [modifiers-core-blueprint.md](modifiers-core-blueprint.md);
> [modifiers-sequential-composition-blueprint.md](modifiers-sequential-composition-blueprint.md);
> [../plans/modifiers-implementation-phases.md](../plans/modifiers-implementation-phases.md).

---

## 0. Impact analysis (Phase 0)

| Question | Answer |
|----------|--------|
| **Subsystem** | Modifiers keyframes + DATA pose playback + film/form/animation-state inspector + multi-track sheet chrome |
| **Files (est.)** | Domain: `ModifierKeyframePaths`, weight resolvers, `ModifierTransformCompose` / `ModifierPosePlayback`, `IModifierType` hooks, ownership transfer. Client: mask/scope bind + sink, `ModifierKeyframeSheetBuilder` / side panel routing, header expand behavior, factory layout label. **Architecturally significant.** |
| **Existing reuse** | `ModifierKeyframeMaps` + `resolveFloat`; sparse paths; `ModifierComponentMaskLayout`; form defaults on `Modifier` |
| **Blast radius** | Shake (and future transform DATA with mask); form tab defaults; film + animation-state timelines; expanded multi-track UI |
| **Domain vs adapter** | Weights + dual-scope apply + compose = **Domain**. Inspector / sink / sheets = **Adapter**. |

---

## 1. Problem statement

| Today | Desired |
|-------|---------|
| `componentMask` + `targetFilter.scope` on shared instance | **Float weights per key** on film / animation-state maps |
| Mask toggle / scope edit affects whole clip | Edit writes **active tick** only |
| Axis / scope hard on/off | Interpolated **0…1** × contribution; CONST holds, linear fades, etc. |
| Expanded multi-track: parent track chrome weak / common UI duplicated on param keys | **Parent track** keeps common UI (mask, scope, …); **child tracks** factory-only (+ param label) |
| `amount` / `speed` only animatable | Also `mask/<componentId>`, `scope/form`, `scope/limb`, `targets/<limbPath>` |

**Also keyed (Shake `getAnimatableParams`):** `enabled` (boolean hold), `envelope` (float), plus `amount` / `speed`.

**Keyed limb targets:** per-bone floats under `targets/<limbPath>`; **no** bone dope rows in multi-track (inspector limb tree only).

**Unchanged:** stack compose order (4l), procedural phase rules.

---

## 2. Design principle

* **Form / context stack** = static **defaults** (mask set, scope enum used as default weights).
* **Replay / animation-state maps** = sparse **float overlays** over time.
* **Interpolation** = whatever the float channel / keyframe uses (linear, constant/hold, bezier, …). No special-case mask/scope interp.
* Boolean key channels **rejected** for mask/scope (cannot fade).

---

## 3. Data model

### 3.1 Channel paths

```text
instances/<instanceId>/<paramId>              # amount, speed, …
instances/<instanceId>/mask/<componentId>     # translate_x, …
instances/<instanceId>/scope/form             # 0…1
instances/<instanceId>/scope/limb             # 0…1
instances/<instanceId>/targets/<limbPath>     # limb/head, limb/head/bp/…, 0…1
```

API on `ModifierKeyframePaths`:

* `maskPath(instanceId, componentId)`
* `scopePath(instanceId, "form"|"limb")` (or `scopeFormPath` / `scopeLimbPath`)
* `targetPath(instanceId, limbPath)`
* `isMaskPath` / `isScopePath` / `isTargetPath` + extractors (do not overload `extractParamId` blindly)

Path spelling **`mask/`**, **`scope/`**, and **`targets/`** are fixed. Multi-track UI
does **not** change path scheme — only which inspector edits which channels.
**Bone target channels are never shown as dope child rows** (inspector-only).

### 3.2 Mask weight semantics

| Context | Weight for component `c` |
|---------|--------------------------|
| `FORM_DEFAULTS` | `1` if `c ∈ componentMask.effectiveSelected(defaults)`, else `0` |
| Film / anim-state + non-empty channel | `clamp(interpolate(tick), 0, 1)` |
| Missing / empty channel | Form default (above) |

Sparse: first toggle creates one channel; other axes keep defaults.

### 3.3 Scope weight semantics (dual weights)

Signed-off model: **two independent floats**, not a keyed enum.

| Context | `scope/form` default | `scope/limb` default |
|---------|----------------------|----------------------|
| Instance scope `FORM` | `1` | `0` |
| Instance scope `LIMB` | `0` | `1` |
| Maps channel present | interpolated clamp 0…1 | same |

**Coexistence:** both weights may be `> 0` mid-crossfade (required).

**UI scope control (timeline):** cycling / setting scope at a key writes the
active tick’s weights, e.g. choose Form → keys `scope/form=1`, `scope/limb=0`
at that tick (and does **not** wipe the other key’s values). Form editor still
sets `targetFilter.scope` on the instance (defaults only).

**Instance `targetFilter.scope` after this change:** default source for missing
channels; timeline writes do **not** overwrite instance scope on every key edit
(same bug class as mask). Optional: keep instance enum in sync with “last edited”
only if needed for form-tab consistency — prefer **not** syncing from timeline.

### 3.4 Limb bones (keyed weights)

* Form defaults: instance `targetFilter.targets` set → weight `1` / `0`.
* Timeline: sparse `targets/<limbPath>` floats (same resolve rules as mask).
* Playback: limb contribution × `w_limb` × `w_bone` (and mask weights).
* UI check ON iff `w ≥ 0.5` (visual only).
* Multi-track: **no** per-bone dope sheets; limb tree on parent inspector writes keys.
* Form root receives shake × `w_form` (× mask weights).

### 3.5 Instance fields vs maps

| Field | Form tab | Timeline (sink) | Playback |
|-------|----------|-----------------|----------|
| `componentMask` | edit defaults | fallback read; write → `mask/*` | default weights |
| `targetFilter.scope` | edit defaults | fallback for scope weights; write → `scope/form`+`scope/limb` | default weights |
| `targetFilter.targets` | edit defaults | fallback read; write → `targets/*` | default bone weights |
| `amount` / `speed` | defaults | maps (existing) | resolver |

### 3.6 Type API

```java
default List<String> getAnimatableMaskComponents() { /* options / ALL_IDS */ }
/* scope channels are fixed form+limb for types that support LIMB; helper lists them */
```

Ownership transfer copies `getAnimatableParams()` + mask components + scope
channels under the instance prefix.

---

## 4. Playback / compose

### 4.1 Dual application

For each applicable Shake (and similar DATA types) at tick `t`:

1. Sample procedural `dx,dy,dz` and resolve `amount`/`speed`/`envelope` as today.
2. Resolve mask weights `w_c` and scope weights `w_form`, `w_limb`.
3. If `w_form > ε`: build delta with mask weights, scale contribution by `w_form`,
   compose onto **form root** (existing form-scope path).
4. If `w_limb > ε`: build delta with mask weights, scale by `w_limb`, compose onto
   **selected limbs** (existing limb path + instance targets).

Same sample can feed both applies; phase/stack index unchanged.

### 4.2 Mask in compose

`writeShakeDelta` (or overload) multiplies each axis by `w_c` (scale: `1 + dx*w_c`).
Weight `0` ⇒ identity on that channel.

### 4.3 Interpolation

No custom easing in playback beyond `KeyframeChannel.interpolate`. CONST ⇒ hold
until next key; linear ⇒ default crossfade; etc.

---

## 5. UI / adapter

### 5.1 Mask section dual binding

| Mode | Read | Write |
|------|------|-------|
| Form (no sink) | `effectiveSelected` | `componentMask.setComponent` |
| Timeline | `w ≥ 0.5` ⇒ toggle ON (visual only) | `write` mask float `0` or `1` at tick |

Playback uses true float; threshold is display-only (sign-off).

### 5.2 Scope control dual binding

| Mode | Read | Write |
|------|------|-------|
| Form | instance enum | instance enum |
| Timeline | derive display from weights (e.g. dominant / both mid-fade) | write `scope/form` + `scope/limb` at tick |

Exact display while both `> 0` (label “Form+Limb”, mixed toggle, etc.) — implementer
choice; must not force a single enum write to the instance.

### 5.3 Sink

Allow float writes for `mask/*` and `scope/*` **without** instance
`BaseKeyframeFactoryValue` children — `maps.getOrCreate` + float factory.
Batch via `UIKeyframes` cache/submit. Same sink rules on **film and
animation-state** timelines (sign-off).

### 5.4 Dope sheet tracks for mask/scope

**Landed (expanded mode):** child rows for `scope/form`, `scope/limb`, and each
mask component from type options (float channels via `KeyframeFactories.FLOAT`,
`property == null`). Compact mode stays a single package track; inspector still
edits weights. Empty channels are not persisted (`canPersist`).

### 5.5 Multi-track inspector ownership (same landing)

When a modifier is in **expanded / multiple tracks** mode:

1. **Parent / package track remains visible** and selectable.
2. Selecting a key (or the parent track’s edit surface) shows **common chrome
   only**: enabled/envelope as today if still instance-level, **mask**, **scope**,
   limb bone picker (instance), and any other shared modifier chrome — **not**
   duplicated on every param child.
3. Selecting a **param child** track/key shows **default keyframe factory UI
   only** for that value type (float/bool/int/…). Move the primary value field
   **down**; add a **label above** with the param/track name (`IKey` /
   localized track title — no hardcoded English).
4. Compact (single-track) mode: one inspector can show common chrome + type
   params as today (or common + summary); must not regress form defaults path.

Implementation touchpoints: `ModifierKeyframeSheetBuilder`, timeline side-panel
routing in `UIModifiersTimelineView` (or equivalent), `UINumericKeyframeFactory`
/ factory layout (hide-primary vs labeled value — align with existing
`hidePrimaryValueField` patterns where useful).

### 5.6 Rebind on tick / selection

Mask toggles + scope UI rebind from resolved weights when playhead or selected
key changes. **Landed:** `UIModifierPanel.resyncTimelineChrome()` +
`UIModifiersTimelineView.syncBoundTimelineInspector()` (skip while sink
`isEditing()`; in-place toggle refresh when limb chrome visibility unchanged).

### 5.7 Form editor

Instance-only; no maps.

---

## 6. Ownership / cleanup

* Copy mask + scope channels on promote/transfer.
* Delete `instances/<id>/` prefix removes nested `mask/` and `scope/`.

---

## 7. Risks and trade-offs

| Risk | Mitigation |
|------|------------|
| Dual apply cost | Cheap; two compose calls only when weight `> ε` |
| Mid-fade “which scope?” UI | Show mixed state; don’t collapse to instance enum |
| Invisible mask/scope keys | Inspector + undo; dope rows later |
| Multi-track panel routing bugs | Explicit parent vs child edit-owner tests |
| Legacy files | Missing channels → instance defaults (today’s look) |

**Rejected**

* Boolean mask/scope keys.  
* Syncing every key into `Modifier.componentMask` / instance scope.  
* Fading via global `amount` only.  
* Hiding parent track in expanded mode.

---

## 8. Relationship to BBS CML 2.2

Functional reference only — no monolith paste.

---

## 9. Implementation slices (one work unit)

1. Paths + mask/scope weight resolvers (domain).
2. Playback dual apply + weight-aware delta.
3. Sink writes for mask/scope floats; ownership copy.
4. Mask + scope inspector bind (form vs timeline); tick rebind; film **and**
   animation-state.
5. Multi-track: keep parent track; route common vs factory-only side panel;
   param factory label + value layout.
6. Verify: per-key mask; Form↔Limb crossfade with coexistence; CONST hold;
   form tab defaults; expanded parent chrome; compile + `runClient` smoke.

---

## 10. Definition of done

- [ ] Mask toggle at key A does not change resolved weights at key B.
- [ ] Axis / scope weight fades follow **that channel’s** interpolation (CONST =
      hold; linear = smooth, etc.).
- [ ] Form→Limb: `scope/form` → 0 and `scope/limb` → 1 can coexist mid-way;
      form root and limbs both receive weighted shake.
- [ ] Limb bones = keyed `targets/<limbPath>` × `scope/limb` (no bone dope rows).
- [ ] Form editor still instance defaults only.
- [ ] Expanded multi-track: parent track visible; common UI on parent; children
      factory-only with labeled value; **no** individual bone tracks.
- [ ] Film and animation-state share sink rules.
- [ ] Ownership / cleanup cover `mask/`, `scope/`, and `targets/`.
- [ ] Domain free of `net.minecraft.*`; imports organized.

---

## 11. Sign-off decisions (locked)

| # | Decision |
|---|----------|
| 1 | **Keyed scope** via dual floats `scope/form` + `scope/limb`; dual apply; mid-fade coexistence OK. |
| 2 | Multi-track parent holds common UI; param/mask/scope tracks factory-only + label. Dope child rows for mask/scope **landed** (expanded mode). **No** per-bone dope rows. |
| 3 | Toggle ON when `w ≥ 0.5` — **visual only**. |
| 4 | **Same rules** on animation-state Modifiers timeline. |
| 5 | Paths **`mask/`**, **`scope/`**, and **`targets/`** (UI ownership does not rename paths). |
| + | All transitions obey **per-keyframe interpolation** on those float channels. |
| + | Limb bones keyed as per-path floats; edited via inspector tree only. |
