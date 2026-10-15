# Replay multi-track + binding UI — fix plan

> **Status:** In progress (product answers 2026-10-15).  
> **Progress:** Phases A–F landed (plan complete).  
> **Follow-up:** Expanded weight-track labels use `· Weight` (not `· Value` / Apply).
> Binding weight keys use factory-only chrome (slider + label), same as other
> companion weights; single-binding UISection helpers remain for possible reuse.  
> **Follow-up (Apply undo):** same-identity fingerprint rebuild in
> `UIModifiersTimelineView.sync` re-picks sheet/column-anchor so Ctrl+Z does not
> `pickKeyframe(null)` after a second Apply off→undo cycle.  
> **Related:** [how-to-modifier-replay-properties.md](how-to-modifier-replay-properties.md),  
> [modifiers-shake-phase-blueprint.md](modifiers-shake-phase-blueprint.md),  
> [modifiers-keyed-component-mask-blueprint.md](modifiers-keyed-component-mask-blueprint.md)

Resume this doc if chat context is lost. Implement **one phase at a time**; mark ✅ when done.

---

## 1. Problem

With Shake (or any type) on **Replay** scope + **expanded / multi-track** bank:

1. Binding **UISections** appear on the package parent **and** incorrectly on individual weight tracks (full parent inspector).
2. Selecting a key on a binding weight track shows **all** bindings, not one.
3. Binding weight tracks only exist under **Show companion tracks** (correct) but selecting them mis-routes the side panel.
4. Inserting a key on a binding weight track can **kill Shake** for that binding: empty channel falls back to weight `1`, but a new key often defaults to `0` → overlay strength 0.

---

## 2. Product decisions (locked)

| # | Decision |
|---|----------|
| Tracks in scope | Binding **UISections** (e.g. `bodyYaw — player`), not Phase-only chrome |
| Weight tracks | Exist **only** when Show companion tracks is on |
| Parent sections default | Collapsed **only if no saved** `editorLayout` section state; then respect user |
| Child track UI | Factory header + **one** UISection for that binding; no ↑↓ / delete / Add binding |
| amount / speed / phase / `phase/…` | Stay factory-only (no binding UISections) |
| New weight key default | **1** (match empty-channel fallback) |

---

## 3. Why default weight key = 1

`ModifierReplayOverlay.resolveChannelWeight` uses `resolveFloat(…, formDefault=1F)`.  
No channel / empty → **1**. After insert, channel is non-empty → uses key value. Insert at **0** zeroes the overlay (`delta × 0`). Seeding **1** preserves pre-key behavior.

---

## 4. Implementation phases

### Phase A — `replay/*` factory-only companion weight ✅

- Treat `ModifierKeyframePaths.isReplayPath` like mask/scope/targets in
  `UIModifiersTimelineView.isExpandedCompanionWeightSheet`.
- Side panel: factory only, primary value clamped **0…1**, **no** full modifier inspector.
- **DoD:** Selecting a key on `bodyYaw · Weight` (Bindings subgroup) does **not** show amount/speed/all bindings.
- **Commit hint:** `fix(modifiers): treat replay companion weights as factory-only`

### Phase B — Parent binding sections default collapsed ✅

- When mounting Replay bindings on the **package** inspector (`commonChromeOnly`), UISections
  default collapsed if `editorLayout` has no saved expanded state for that section path.
- **DoD:** First open of package after fresh layout → sections collapsed; reopen after user expands → stays open.
- **Commit hint:** `fix(modifiers): default-collapse replay binding sections when unset`

### Phase C — Child track inspector ✅ (revised)

- Originally: factory + one `UIModifierReplayBindingRow` (no structural actions).
- **Revised:** factory-only like other companion weights (0…1 slider + track label);
  avoids repeating package binding chrome. Helpers
  (`createSingleReplayBindingInspector`, `setStructuralActionsVisible`,
  `setFocusedCompanionWeight`) kept for possible future reuse.
- **DoD:** Child key on `bodyYaw · Weight` shows factory chrome only.
- **Commit hint:** `feat(modifiers): single-binding inspector on replay weight tracks`

### Phase D — Confirm weight tracks stay companion-gated ✅

- **Verified (no code change):** `ModifierKeyframeSheetBuilder` calls
  `appendCompanionSubgroups` only when `BBSSettings.modifiersShowCompanionTracks`
  is on; `appendPhaseSubgroup` always runs (independent of that setting).
- How-to note tightened in [how-to-modifier-replay-properties.md](how-to-modifier-replay-properties.md).
- **DoD:** Companions off → no `replay/…` weight rows; Phase group unchanged.

### Phase E — Dope amount/speed/phase unchanged ✅

- **Verified (no behavior change):** expanded-bank side-panel routing in
  `UIModifiersTimelineView.createModifierKeyframeSidePanel`:
  - `amount` / `speed` / general `phase` → `isExpandedDopeChildSheet` → **factory only**
  - `phase/limb/…` / `phase/bindings/…` → `isExpandedPhaseExtraSheet` → **factory only**
  - Neither path mounts a binding list or full inspector (Phase C only touches
    `replay/<bindingId>/…` companion weights).
- **DoD:** amount/speed/phase / `phase/bindings` still no full binding list.

### Phase F — Insert weight keys at 1 ✅

- Empty `replay/…` channel + dope insert used `FloatKeyframeFactory.createEmpty()` → `0`,
  which zeroes overlay strength (`resolveFloat` empty fallback is `1`).
- Fix: `ModifierReplayCompanionWeights.applyInsertDefaultIfNeeded` (domain) called from
  `UIModifiersTimelineView.onModifierDopeKeyInserted` for replay paths — first sole key
  at `0` becomes `1`. Later inserts interpolate as usual; drag can still go to `0`.
- **DoD:** First key on a binding weight track keeps Shake visible; drag still can go to 0.
- **Commit hint:** `fix(modifiers): default replay companion weight keys to 1`

---

## 5. Likely files

| Phase | Files |
|-------|--------|
| A | `UIModifiersTimelineView.java` |
| B | `UIModifierReplayBindingRow` / `UIModifierReplayBindingsSection`, maybe `UISection` default |
| C | `UIModifiersTimelineView`, `UIModifierReplayBindingRow` (presentation flags) |
| D | `ModifierKeyframeSheetBuilder` (verify) |
| E | smoke / timeline view |
| F | insert path in `UIModifiersTimelineView` / keyframe editor / sink |

---

## 6. Manual test (all phases)

- [ ] Expanded Replay Shake + companions ON: Bindings weight tracks visible.
- [ ] Package key: all binding sections; collapsed if no saved state.
- [ ] Weight-track key: factory only (weight slider + label); no binding UISection.
- [ ] amount/speed/phase keys: factory only.
- [ ] First key on weight track: Shake still applies (weight 1).
- [ ] Companions OFF: no weight tracks; Phase group still present.
- [ ] Package key + binding Apply off → Ctrl+Z → off → Ctrl+Z: panel stays, key stays selected.

In-game verify via `./gradlew runClient` after landing.

---

## Sign-off

| Item | Source |
|------|--------|
| Binding UISections = whole binding rows, not Phase-only | Product |
| Weights companion-gated | Product |
| Collapse default only when unset | Product |
| Child = factory + single section, no structural actions | Product |
| Dope floats stay factory-only | Product |
| Weight insert default 1 | Product |
