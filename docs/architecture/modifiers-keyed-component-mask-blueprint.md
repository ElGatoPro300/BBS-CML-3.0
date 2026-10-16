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
| `amount` / `speed` only as dope tracks | Mask/scope/targets keyed via inspector floats; package parent = `enabled` |

**Shake dope tracks (`getDopeTrackParams`):** `amount`, `speed` only.  
**Also keyed (inspector / package, not dope children):** `enabled` (package parent), `envelope` (chrome), `mask/*`, `scope/*`, `targets/*`.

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

### 3.1 Channel paths (expanded bank + fold UI)

Timeline always uses a **multi-track sheet tree** (`ModifierTrackGroup` +
children). The group **fold** chooses package UI vs visible children — not a
second keyframe bank.

```text
instances/<instanceId>/expanded/<paramId>              # amount, speed, …
instances/<instanceId>/expanded/mask/<componentId>     # translate_x, …
instances/<instanceId>/expanded/scope/form             # 0…1
instances/<instanceId>/expanded/scope/limb             # 0…1
instances/<instanceId>/expanded/targets/<limbPath>     # limb/head, …, 0…1
```

**Active bank:** always forced to `ModifierKeyframeBank.EXPANDED` on sync/sheet
build (`ensureExpandedBank`). Resolvers still take a bank argument for path
helpers; in practice they read `expanded/`. The `compact/` path segment and
`ModifierKeyframeBank.COMPACT` remain in the enum for dormant/legacy reads —
**no UI writes COMPACT**, no compact↔expanded toggle, no migration.

Fold state lives in `ValueEditorLayout.modifier_track_folds` (default
**collapsed** = package / column-sync UI). See
[modifiers-track-fold-unify-blueprint.md](modifiers-track-fold-unify-blueprint.md).

API on `ModifierKeyframePaths` (all take `ModifierKeyframeBank`):

* `path` / `maskPath` / `scopePath` / `scopeFormPath` / `scopeLimbPath` / `targetPath`
* `bankPrefix` / `extractBank` / `isMaskPath` / `isScopePath` / `isTargetPath` + extractors

Path spelling **`mask/`**, **`scope/`**, and **`targets/`** under the bank
segment are fixed. **Bone target channels are never shown as dope child rows**
(inspector-only).

#### Bank switch seed (S2 — dormant)

`ModifierKeyframeBankSeeder` remains for optional follow-up cleanup. The UI no
longer flips banks, so S2 is not invoked from the timeline. **No migration** of
legacy flat or `compact/` paths in this landing.

#### Future alternative (S1 — not implemented)

If product later wants full-curve parity tooling between dormant banks, replace
with a one-shot **clone** — document only; do not implement unless re-signed.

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

### 4.1 Dual application (MTI amount × scope)

For each applicable Shake (and similar DATA types) at tick `t`:

1. Sample a **unit** procedural waveform from `speed` / phase (amount not baked in).
2. Resolve **formStrength** / **limbStrength** via **multiply-then-interpolate (MTI)**
   on `amount × w_form` and `amount × w_limb` (`ModifierAmountScopeMti`), then
   multiply by `envelope(t)`.
3. Resolve mask weights `w_c` as today.
4. If `formStrength > ε`: apply unit sample × `formStrength` × mask onto **form root**.
5. If `limbStrength > ε`: apply unit sample × `limbStrength` × `w_bone` × mask onto
   **selected limbs**.

**Why MTI:** `interp(amount) × interp(wScope)` bumps mid-fade when Form+amount0 →
Limb+amount1 (form briefly receives rising amount while `wForm` is still &gt; 0).
MTI interpolates the **products at amount-segment endpoints**, so that case stays
form=0 and limb fades 0→1. Coexistence mid-fade remains valid when both endpoint
products are non-zero.

Same unit sample feeds both applies; phase/stack index unchanged.

### 4.2 Mask in compose

`writeShakeDelta` (or overload) multiplies each axis by `w_c` (scale: `1 + dx*w_c`).
Weight `0` ⇒ identity on that channel. (Mask×amount MTI is a possible later
hardening; not required for the Form→Limb amount0 bump.)

### 4.3 Interpolation

Amount×scope strengths use the **amount** key’s interpolation on the products.
Other channels (`speed`, `envelope`, mask, bones) still use plain
`KeyframeChannel.interpolate`. CONST ⇒ hold product until next amount key;
linear ⇒ product crossfade; etc.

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

### 5.4 Dope sheet tracks (always multi-track + fold)

**Dope child rows are only** `IModifierType.getDopeTrackParams()` (Shake:
`amount`, `speed`). Mask / scope / targets stay **inspector-only** — no dope
rows (earlier mask/scope dope rows are **rejected**; leave any legacy channels
in maps, simply do not show them). Children are **always built** (even when
folded) so interpolation stays coherent.

**Package parent row:**

* **Unfolded:** group header backed by `enabled` (`UIKeyframeGroup.packageSheet`).
* **Folded (default):** package sheet is the first dope param (usually `amount`)
  with compact column-sync; children/companions stay hidden in the list.

Envelope stays in parent chrome only (no envelope dope row).

### 5.5 Multi-track inspector ownership

When the modifier group is **unfolded**:

1. **Parent / package track** (`enabled`) is visible, has keys, and is selectable.
2. Selecting a parent key (or header) shows **common chrome only**: enabled,
   envelope, **mask**, **scope**, limb tree — **not** amount/speed rows.
3. Selecting a **dope child** (`amount` / `speed` / …) shows **factory only**:
   param **label above** + primary value field moved **down** (`IKey` titles).
4. **Folded:** package track (first dope param) + full inspector (ex-compact);
   scope/limb/binding weights use inspector chrome, not companion rows.
5. Optional setting `bbs.config.modifiers.show_companion_tracks` (default
   **off**): when on, unfolded multi-track nests companions under foldable
   subgroups (empty subgroups omitted):
   - **Masks**: independent **Scope Form** and **Scope Limb** weight tracks
     first (each factory 0…1 with its own interp), then mask weights ordered
     Translate→Rotate→Scale→Pivot × X→Y→Z. Form↔Limb cycle remains on the
     parent inspector chrome.
   - **Limbs**: per-bone `targets/*` rows (sorted by path), factory 0…1.
   - Mask/target side panels stay factory-only (clamped **0…1**).
   - Fold state persists in `ValueEditorLayout.modifier_track_folds`
     (main modifier default **collapsed**; Masks/Limbs default **collapsed**).
   - Group fold chevron is the only package↔detail control (no bank mode button).

#### Column sync (parent ↔ dope children)

| Action | Effect |
|--------|--------|
| Move parent T → T' | Move dope children + inspector companions. **S1** coalesce deferred to mouse-up / dirty nudge (not mid-drag — overlapping another key on the same track must not delete it live). Same path for dope drag **and** tick trackpad (`moveSelectedBy`). |
| Move dope child T → T' (unfolded) | Ensure bound parent at T'; orphan cleanup at T; **C1** no companion move (dest chrome stays); param coalesce on submit / dirty |
| Move folded package track T → T' | First dope param (usually `amount`) is a **column anchor**: move sibling dope + inspector companions + bind `enabled` (same undo cache/expander as parent). |
| Delete parent at T | Delete dope-child keys at T (+ inspector companions) |
| Delete folded package key at T | Wipe sibling dope + companions + orphan `enabled` at T (mirrored parent delete) |
| Delete last dope child at T (unfolded) | Delete orphan parent `enabled` at T |
| Insert parent at T | Seed missing dope-child keys at T (sampled values) + pin missing companions (scope/mask/targets/replay/phase extras) |
| Insert folded package at T | Same as parent insert (first dope param is column anchor) |
| Insert dope child at T (unfolded) | Seed missing parent `enabled` at T if absent; **no** companion seed (C1) |
| Scale / spread / round / stack / paste / sink write | Same invariant via `ModifierColumnInvariant` (`afterParamWrite` / `afterPaste` / `repairInstance`) — not only `moveSelectedBy` |

Same-tick coalesce (`coalesceKeep`) must remove **silently** (`KeyframeChannel.remove(i, false)`). Notifying mid-merge during `preSubmit` poisons film undo `oldValue` with the temporary dual-key-at-dest state, so Ctrl+Z leaves two keys at the merge tick instead of restoring the pre-drag column.

Dope **delete** (ctrl+click / Delete / context remove) must go through `cacheKeyframes` → silent channel + column removes (`removeChildrenWithParent` / `removeOrphanParent` / `CompanionRemove`) → `submitKeyframes`. Otherwise orphan-parent / companion drops land outside the BEFORE/AFTER undo pair (child returns on Ctrl+Z, parent does not). `ModifierColumnCacheExpander.extraChannels` includes companions for any selected package **or** dope sheet of the instance.

Dope **create** (ctrl+click insert) must likewise cache → silent insert → `afterParamWrite` / column seed (children + optional scope pin) → submit, with `expandCacheAroundSheet` so sibling dope sheets are in BEFORE even when nothing was selected. Otherwise Ctrl+Z removes only the clicked parent and leaves seeded children.

No orphan parents: a package key must not remain alone in its column.

**Unified helper:** `ModifierColumnInvariant` is the single facade for ensure +
repair after any mutation that can desync package ↔ dope ticks. Live drag/nudge
still use `ModifierKeyframeColumnSync` move paths; bulk UI ops hook
`UIKeyframes.afterBulkTickMutation` → `repairInstance`. Future keyframe ops
(e.g. a variant of scale) should call the same helper / hook rather than
re-implementing column rules.

Bulk tick ops (**scale / spread / round / stack**) must use
`cacheKeyframes` → silent channel mutates → `afterBulkTickMutation` (repair) →
`submitKeyframes`. Scale caches at gesture start and submits on commit (cancel
discards the cache). Otherwise `repairInstance` parent inserts/orphan drops
land outside the undo pair.

**Paste / alt+duplicate:** `pasteKeyframes` caches while source selection is
live (expander companions), ensures dest sheet(s) are in BEFORE, silent-inserts
dope keys, runs `afterPaste` (companions + column repair, already silent), then
`submitKeyframes`. Ctrl+Z must drop both pasted dope keys and copied
scope/mask/targets.

**Discrete nudge** (`moveSelectedBy(..., dirty=true)`, e.g. Alt+scroll): same
cache → silent `setTickBy` → committed column coalesce → submit. Must not
`setTick(..., dirty=true)` mid-nudge (that would poison undo oldValue before
coalesce).

**Scope:** Column rules are **modifiers multi-track only**. Shared KF plumbing
(`afterBulkTickMutation`, identity selection, cache expander, preSubmit) is
generic and no-ops for non-modifier hosts that leave the hook unset.

**Undo (option A):** `ModifierColumnCacheExpander` snapshots **all** dope sheets
+ companion channels for the instance (whole-channel `toData`), not only keys at
the selected tick — required so parent merge T1→T2 still undo-restores dest-only
children. AFTER submit always unions BEFORE sheet/channel sets. No visual
multi-select.

Mask/targets on parent merge: sparse **union** with incoming preference on
shared paths (dest-only paths kept).

Implementation: `ModifierKeyframeSheetBuilder`, `ModifierKeyframeColumnSync`,
`ModifierColumnInvariant`, `ModifierColumnCacheExpander`,
`UIModifiersTimelineView` side-panel routing, `UINumericKeyframeFactory` label
layout.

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
- [ ] Form→Limb: `scope/form` → 0 and `scope/limb` → 1 can coexist mid-way when
      both endpoint products are non-zero; Form+amt0 → Limb+amt1 keeps form at 0
      (MTI).
- [ ] Limb bones = keyed `targets/<limbPath>` × `scope/limb` (no bone dope rows).
- [ ] Form editor still instance defaults only.
- [ ] Unfolded multi-track: parent track visible; common UI on parent; children
      factory-only with labeled value; **no** individual bone tracks.
- [ ] Folded package: first dope param + column sync; children built but hidden.
- [ ] Film and animation-state share sink rules.
- [ ] Ownership / cleanup cover `mask/`, `scope/`, and `targets/` under `expanded/`; remove clears `__active_banks` entry.
- [ ] Active bank always `expanded/`; fold chevron only (no bank mode button).
- [ ] Domain free of `net.minecraft.*`; imports organized.

---

## 11. Sign-off decisions (locked)

| # | Decision |
|---|----------|
| 1 | **Keyed scope** via dual floats `scope/form` + `scope/limb`; dual apply; mid-fade coexistence OK. |
| 1b | **MTI amount×scope:** playback uses `interp(amount×w)` per scope (not `interp(a)×interp(w)`), so Form+amt0 → Limb+amt1 does not shake the form mid-fade. |
| 2 | Multi-track parent holds common UI when unfolded (`enabled`); dope children = `getDopeTrackParams()` only (factory + label). **No** mask/scope/bone dope rows. Column sync + undo A (invisible cache); S1 parent merge; C1 unfolded child merge; **folded package track = column anchor** (siblings + companions move/delete with it); tick field = same as drag. |
| 3 | Toggle ON when `w ≥ 0.5` — **visual only**. |
| 4 | **Same rules** on animation-state Modifiers timeline. |
| 5 | Paths **`mask/`**, **`scope/`**, and **`targets/`** under `expanded/` (UI ownership does not rename paths). |
| 6 | **Expanded bank + fold UI:** keys under `instances/<id>/expanded/…`; active bank forced EXPANDED; fold = package vs children (see fold-unify blueprint). `compact/` dormant. |
| 7 | **Bank seed S2:** dormant (no bank flip from UI); S1 (full curve clone) deferred as future alt. |
| + | All transitions obey **per-keyframe interpolation** on those float channels. |
| + | Limb bones keyed as per-path floats; edited via inspector tree only. |
