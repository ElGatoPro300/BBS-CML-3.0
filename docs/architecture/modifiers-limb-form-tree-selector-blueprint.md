# Modifiers — Limb scope: form-tree selector, unified target paths, ancestor playback

> **Status:** **Blueprint signed off (product answers 2026-10-17)** — **Done — Ph0–Ph5 implemented ✅** (compile; in-game check pending). Operator guide: [how-to-modifier-limb-scope.md](how-to-modifier-limb-scope.md).  
> **Related:** [modifiers-core-blueprint.md](modifiers-core-blueprint.md),  
> [modifiers-sequential-composition-blueprint.md](modifiers-sequential-composition-blueprint.md),  
> [modifiers-shake-phase-blueprint.md](modifiers-shake-phase-blueprint.md),  
> [how-to-modifier-shake-phase.md](how-to-modifier-shake-phase.md),  
> [modifiers-keyed-component-mask-blueprint.md](modifiers-keyed-component-mask-blueprint.md)

---

## 1. Problem

1. **Selecting a bone in a nested form is slow.** In the `LIMB` scope the bone tree only drills one level at a time (`[+]` on a bone that has body parts, then a back row). Deeply nested forms need many clicks.
2. **A parent modifier cannot reach bones of nested forms at all.** `ModifierPosePlayback.applyOrdered` runs per renderer and only sees the stack of the form being drawn (`form.modifiers`, then the context stack). Target matching compares a bare bone name against that form's own pose. The existing `limb/<bone>/bp/<id>` path addresses the *body-part transform* attached to a bone, not bones inside the nested form. A selector that merely lets the user pick nested bones would mark targets that do nothing.
3. **Forms without a pose** (e.g. billboard) have no bones. A modifier that supports `LIMB` still has to be usable on them.
4. **Hidden behaviour in Shake:** `stackPhase = stackIndex × 2.3999632` (golden angle) silently desynchronises two Shakes of one stack, so identical Shakes do not add up and the phase of a given modifier depends on which form walk evaluates it.

---

## 2. Product decisions (locked)

| # | Decision |
|---|----------|
| D1 | Selection UI: left half = **read-only form tree** (the same tree as the form editor preview: base form + nested body parts); right half = the existing bone tree for the form selected on the left. Editing forms/body parts stays in the form editor, never in this view. |
| D2 | Targets are **kept** when the bone, body part or form disappears; unresolved entries are highlighted red with the existing "Not found" label (reuse `orphans(...)`). Only the right-hand list can show them — a missing body part has no node on the left. |
| D3 | `LIMB` stays available on **every** form/replay; availability is decided by the modifier type only. A form without a pose exposes its **base transform as a single pseudo-bone `self`** in the bone tree. `self` is also shown for forms that do have a pose. |
| D4 | Pose support is decided from the form type the replay uses *at that moment*. |
| D5 | A parent modifier that targets a bone of a nested form moves that bone with **the same wave** as the same bone of the parent (same angle, applied in each bone's own local frame — it does not copy the other bone's position). |
| D6 | Modifier **order is respected**: outer forms first, then the form's own modifiers, then the context stack; bottom → top inside each stack; sequential local-frame composition (4l). A later modifier on the same target composes on top of what earlier ones produced. |
| D7 | The left tree is rooted at the **owner form** of the modifier (base form + its body-part descendants, no ancestors). For context modifiers in film the owner is the replay's root form. |
| D8 | **One path grammar**, no migration (nobody used this version). Legacy formats and compatibility branches are deleted. |
| D9 | Body-part ids are not stable under reorder — accepted limitation (document it). |
| D10 | The tree needs **horizontal and vertical scroll**. |
| D11 | Per-target **phase extra** works for `self` exactly like it does for bones (`phase/limb/<path>`). |
| D12 | **Remove the golden-angle `stackPhase`.** Angle becomes `tick × speed + phaseGeneral + phaseExtra`. Identical Shakes now add up; users desync with the explicit `Phase`. **Order still matters**, but only where composition is non-commutative (rotation, scale, translate after rotation). Translate-only Shakes commute, so swapping them gives the same result — by design. |
| D13 | Localization for this feature: **`en_us` and `es_es` only**; other locales fall back to English until translators supply them. |
| D14 | Layout label for long paths in the timeline: try `Arm › Sword › head`; revisit after seeing it in the client. |

---

## 3. Target path grammar

```text
[bp/<partId>/]* limb/<bone>     bone of the form at the end of the chain
[bp/<partId>/]* self            base transform of the form at the end of the chain
```

- Empty chain = the owner form itself. Chain segments are `BodyPart#getId()` values, so `bp/a/bp/b` reaches a grand-child of the owner.
- `self` of a **nested** form maps to the `BodyPart` transform copy (same mechanism as today's body-part Limb apply in `FormRenderer#bodyPartTransform`). `self` of the **owner** form maps to the root transform (equivalent to `FORM` scope for that form).
- Removed: bare bone names (`head`), `limb/<bone>/bp/<id>`, `isBodyPartPath`, `boneFromBodyPartPath`, `partIdFromBodyPartPath`, `BACK_ID` handling.
- Introduce a small value object in the domain (`LimbTarget`: `parse`, `format`, `chain()`, `terminal()`) so callers stop slicing strings.
- Keyframe channels keep the same shape: `instances/<id>/<bank>/targets/<path>` and `phase/limb/<path>`; paths now contain more `/` segments (`extractTargetLimbPath` already takes everything after `targets/`).
- **Ph2 decision:** `phase/limb/` now carries the full canonical id (`phase/limb/limb/head`, `phase/limb/bp/3/self`) instead of the old prefix-stripped form, which would have been ambiguous with `self`/`bp/…` ids. No migration (unused version).

---

## 4. Runtime: ancestor playback

For a form `H` being drawn, `ModifierPosePlayback` evaluates, in order:

1. `form.modifiers` of each **ancestor** of `H`, outermost first (via `Form#getParentForm()`);
2. `H.modifiers`;
3. the context stack (film/state), skipping instances already walked (existing `skipIfAlsoIn` rule).

A modifier owned by ancestor `A` applies to `H` only if one of its targets equals `chain(A → H) + limb/<bone>` (or `+ self`). Each applying modifier composes into `H`'s pose/transform with the existing `ModifierTransformCompose.composeLocal`.

Notes:

- A `self` target of a **nested** form is applied by the form that owns the `BodyPart` (the existing `applyToBodyPartTransform` path), so it needs no propagation into the nested renderer.
- Early out: if no ancestor has modifiers the extra walk is skipped.
- Film: `FilmModifierPlayback.applyTree` already arms every nested form with the replay context; relative paths are computed from the replay's root form (the owner of context modifiers). Bare names no longer match across forms (decision confirmed).
- Offline form editor: `UIFormEditor#armPreviewTree` already arms nested forms with the preview clock; ancestors are resolved by the renderer, nothing to arm extra.

### Ph4 implementation notes

- `UIFormTreeSelector` (new, `modifiers/ui/limb`) is a small custom element, not `UIForms`: `UIList` has no horizontal scroll and `UIForms` draws a 3D thumbnail per row. It shows the owner form and its body-part forms with indentation, has a vertical scroll and a horizontal one (Shift + wheel or the bottom bar), selects with a click and never edits forms. Body parts without a form are skipped.
- Form thumbnails (same crop as the form editor tree) are drawn when the setting `modifiers.show_form_tree_thumbnails` is on (default on; `BBSSettings.modifiersShowFormTreeThumbnails`, en/es strings). Turning it off skips the per-row 3D previews.
- `UIModifierLimbSelector` (new) is the 50/50 container: tree on the left, the existing `UIBoneTreeList` (`UIModifierPanel#bones`) on the right. `UIModifierPanel#limbSelector` replaces `bones` as the mounted element (Shake's phase row hangs off it too). The panel only wires it: `fillBoneTree` rebuilds the tree and fills the list for the selected node; `limbNodePrefix` replaces the old `limbNavPath`.
- `ModifierLimbTreeFiller` was rewritten around `fillNode` (a `self` row, the node's model bones, then red "not found" rows for targets that no longer resolve anywhere in the owner tree) and `resolveTree`. Bone ids are `prefix + limb/<bone>`, `self` is `prefix + self`. Target merging across views is unchanged (visible ids are replaced, the rest is kept), so selections on other forms survive switching nodes.
- Orphans are listed in every node view; unchecking one removes it from the targets.
- The `[+]` drill and back-row chrome was removed from `UIBoneTreeList` (nothing else used it).
- New string: `limb_self` (en/es only, per D13). The panel shrank from 1291 to ~1230 lines.
- Ph5 added `ModifierLimbTargetLabels`: timeline track titles for Limbs and Phase extras read `Sword › head` / `Sword › Base transform` (names from the owner tree, raw id as fallback), and the operator guide `how-to-modifier-limb-scope.md`.

### Ph3 implementation notes

- `ModifierHostChain` (domain) resolves a host's ancestors (root first) and the `bp/<id>/…/` prefix from each ancestor down to the host; non-nested hosts share one empty instance. Renderers needed no change: they already pass `this.form`, whose parent links give the chain.
- `ModifierPosePlayback.applyOrdered` walks ancestors' stacks (outermost first), the host's own stack, then the context stack (owned by the root form; deduplicated against the root's `form.modifiers`). (Ph4 later made ancestor stacks evaluate Replay pose bindings too, with a path check; see the body-part tracks blueprint.)
- A target id is `prefix + limb/<bone>` for pose bones, `prefix + bp/<id>/self` for a body part's base transform, and `self` for the owner's own base transform (`formTransform`). Form scope applies to the owner form only.
- `ModifierPlaybackFrame.shouldApply` also returns true when an ancestor owns modifiers, so a nested form with no modifiers of its own still gets moved.
- Without keyed weights (`maps == null`) a prefixed stack is skipped when none of its targets starts with the prefix.
- Behaviour changes: context-stack modifiers no longer apply their Form scope (or bare `limb/<bone>`) on nested forms in film; body parts without a bone are targetable; owner-level `self` works for Limb scope.
- Ph4 cached the chain per host: `ModifierPlaybackFrame#hostChain` reuses it while `ModifierHostChain#matches` (allocation-free walk: same ancestors, same body parts and ids, root still a root) holds, so a nested host no longer allocates lists and prefix strings on each `applyOrdered` call.

### Why removing `stackPhase` also removes the sync problem

With the golden angle, a modifier's angle depended on the walk that evaluated it (own-stack index vs. context index offset by the host's stack size), so the same Shake could get different phases on parent and child. Without it, the angle depends only on the modifier instance (time, speed, general phase) and the per-target extra, so equal targets move identically wherever they are evaluated. No owner-based index rule is needed, and the `stackIndex` plumbing can be deleted.

---

## 5. UI

- **`UIFormTreeSelector`** (new, client): read-only variant of `UIForms` (flat tree with depth). No drag, delete, add or context actions; click selects a node; scroll in both axes.
- **`UIModifierLimbSelector`** (new, client): 50/50 container. Left: `UIFormTreeSelector`. Right: the existing `UIBoneTreeList` filled for the selected node. Replaces `fillRoot` / `fillSubtree`, the `[+]` drill and the back row.
- **`ModifierLimbTreeFiller`** (refactor): fills bones for the selected node's form; for forms with no model pose, fills a single `self` row; keeps orphan rows (red + `FORMS_EDITORS_MODIFIERS_NOT_FOUND`) for targets that do not resolve.
- **`UIModifierPanel`** is already ~1290 lines: only wire the new selector there; no new logic.
- Pose detection (which forms expose bones) lives in a small client adapter next to the filler (`ModelForm` with a resolved `ModelInstance`).
- New strings through `UIKeys` / `IKey`, `en_us` + `es_es`.

---

## 6. Impact (Phase 0)

| Layer | Classes |
|-------|---------|
| Domain | `ModifierLimbPaths` (rewrite) + `LimbTarget`, `ModifierTargetFilter`, `ModifierTargetWeights`, `ModifierKeyframePaths` (phase/limb), `ModifierPosePlayback`, `ModifierChannelOverlay`, `ModifierReplayShakeSample` (drop `stackIndex` and `stackPhase`) |
| Adapter | `FormRenderer`, `ModelFormRenderer` (owner/ancestor context for the walk) |
| UI | `UIFormTreeSelector`, `UIModifierLimbSelector`, `ModifierLimbTreeFiller`, `UIModifierPanel` (wiring), `ModifierKeyframeUiCleanup`, `ModifierOwnershipUi`, `ModifierReplayBindingLabels`, `ModifierTrackListModel` (comment), `UIKeys` |
| Resources | `en_us.json`, `es_es.json` |
| Docs | this file, `how-to-modifier-shake-phase.md` (formula, non-goals), `modifiers-sequential-composition-blueprint.md` (§3.1 note on translate-only order), `how-to-modifier.md` (scope rules), `docs/architecture/README.md` |

More than 5 files → architecturally significant. Blast radius: every form with Limb-scope modifiers, film `targets/*` and `phase/limb/*` tracks, keyframe cleanup on remove/promote. No shader or Iris/Sodium impact (CPU transforms).

---

## 7. Implementation phases

Each phase compiles with `./gradlew compileClientJava` and is tested in game before the next one.

| Phase | Content | Check in game |
|-------|---------|---------------|
| **Ph0** ✅ | Remove `stackPhase` and the `stackIndex` plumbing; update Shake docs and the reorder tooltip wording. | Two identical Shakes add up; reorder of rotate/scale Shakes still changes the result; translate-only reorder is a no-op. |
| **Ph1** ✅ | Unified grammar: `LimbTarget` (legacy `ModifierLimbPaths` helpers removed in Ph2 once their consumers migrated). | Compiles; unit-style manual round-trips of paths. |
| **Ph2** ✅ | Migrate consumers (weights, filter, keyframe paths, playback ids, limb tree filler/panel) and delete `ModifierLimbPaths`. | Film `targets/*` and `phase/limb/*` tracks still read/write; remove/promote cleans keys. |
| **Ph3** ✅ | Ancestor playback in `ModifierPosePlayback` + renderer context. | Parent Shake on `bp/x/limb/arm_right` and `limb/arm_right` moves both arms with one wave; ordering of stacked modifiers respected; film and offline editor. |
| **Ph4** ✅ | `UIFormTreeSelector`, `UIModifierLimbSelector`, filler refactor, `self` rows, scrolling. | Select bones across 5–6 nested forms in a few clicks; billboard shows `self`. |
| **Ph5** ✅ | Red orphans, edge cases, docs, strings (en/es). | Delete a body part → target stays, shows "Not found". |

---

## 8. Risks and alternatives

- **Renderer change touches all forms with modifiers.** Test film playback, offline form editor and animation states (states editor keeps arming only the root, like `StatePlayer`).
- **Behaviour change in film context modifiers:** `limb/arm_right` no longer matches by bone name in every nested form; nested targets must be selected explicitly.
- **Rejected:** UI-only change (would offer bones that do nothing); a root pre-pass computing every form's effect (larger refactor — can follow later through the planned `applyOrdered` pre-pass); referencing body parts by name instead of id.
- **Performance:** one extra walk of ancestor stacks per nested renderer; mitigated by the early out.

---

## 9. Unverified assumptions (check during implementation)

- How `ModifierPhaseExtras` / `phase/limb/<limbRelative>` consume the path beyond the prefix (the doc example `rightArm/bp/0` suggests they accept relative paths).
- Whether `UIBoneTreeList` supports horizontal scroll as is, or needs a small extension.
- That `IModel`-related helpers can stay out of the domain classes (pose detection is client-side by design).
- Whether `BodyPart#getId()` changes on reorder (accepted limitation either way).
