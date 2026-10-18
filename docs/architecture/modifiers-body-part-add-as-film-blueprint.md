# Modifiers — "Add to a body part" creates a film modifier

> **Status:** **Signed off (answers 2026-10-18, §7).** **B0 ✅** (creation as film modifier), **B1 ✅** (Move to form into the body part's form), **B2 ✅** (Move to film/state for nested tracks), **B3 ✅** (docs, edge cases). **All phases landed.** Compile-verified, not checked in game.  
> **Amends:** decision D2 of [modifiers-nested-body-part-tracks-blueprint.md](modifiers-nested-body-part-tracks-blueprint.md) (creation in the nested form).  
> **Related:** [modifiers-order-anchors-blueprint.md](modifiers-order-anchors-blueprint.md) (owner moves), [modifiers-limb-form-tree-selector-blueprint.md](modifiers-limb-form-tree-selector-blueprint.md) (body-part targets)

---

## 1. Problem

On a film / state timeline every *Add* creates a **film** (context) modifier, and the user converts it to a form modifier afterwards if wanted (*Move to form*). The timeline action **Add to a body part…** breaks that rule: it stores the new modifier in the nested form's own stack (D2), so it shows the form icon, edits the form asset (possibly shared with other replays) and the user gets no warning. D2 was agreed on a misreading; the expected behaviour is the film one.

## 2. Decisions to lock (proposed)

| # | Decision |
|---|----------|
| B1 | **Add to a body part…** creates a **context** modifier (film / state), exactly like *Add*. It is aimed at the picked body part through its Limb targets, the same mechanism `ModifierBodyPartPromotion.retargetedClone` already produces: scope **Limb**, target `<bp chain>/self`. |
| B2 | The type list offered after picking the body part keeps using that form's capabilities (`FormCapabilitiesBuilder.from(target)`), so only applicable types appear. |
| B3 | The new track is a normal film track: film icon, evaluated in the film stack (tail, empty anchors), listed with the other film tracks; its Limbs label already names the body part (`Sword › Base transform`). It does **not** appear in a body-part region. |
| B4 | *Move to form* promotes to the form that owns the aimed part: a track whose targets all sit inside one body part goes to that **body part's form** stack (inverse retarget: prefix removed, `self` ↔ Form scope, bindings made relative); any other track goes to the **root form** stack (O4 behaviour). |
| B5 | Modifiers that already live in a nested form (old data, or created from the form editor on that form) keep their region group and behaviour. Their menu gains **Move to film/state**, reusing the promotion with retargeting (keys kept, instance id kept), Together with B4 a modifier can travel both ways between film and body-part form. |
| B6 | Clip workspace is unchanged (the action is not offered there). |

## 3. Design

- `UIBodyPartPickerOverlayPanel` already returns the picked `Form`; it must also return the **body-part chain prefix** (`bp/<uid>/…/`, from `UIFormTreeSelector.Node#prefix()`), so the creation code does not search the tree again.
- `UIModifiersTimelineView#addNestedModifierType` is replaced by a context-stack add: create the modifier, ensure a unique instance id, set `targetFilter.scope = LIMB` and `targets = { prefix + self }` when the type supports Limb scope (otherwise Form scope on the root, as plain *Add* would), add it to `host.getContextModifierStack()`, then `afterStackChange()`. Wrapped in `host.editForm` is no longer needed (no form write).
- A small zero-UI helper in `ModifierBodyPartPromotion` (or next to it) builds the target set so the rule "Form scope = `self` of the body part" lives in one place.
- Move to film for nested tracks: `ModifierOwnershipUi.removeOrPromoteNested` already promotes with retargeting when keys exist; add a variant that promotes **without requiring keys**, targeting the current context plus keyed contexts (the same `PromoteTarget` set O4 uses), and removes the modifier from the nested form. Replay / Form / Limb scopes retarget; Clip-scope modifiers cannot (action hidden, as the existing remove already treats them).

## 4. Impact (Phase 0)

| Layer | Classes |
|-------|---------|
| Domain | `ModifierBodyPartPromotion` (target helper) |
| UI | `UIBodyPartPickerOverlayPanel` (return prefix), `UIModifiersTimelineView` (creation, nested menu), `ModifierOwnershipUi` (promote nested without keys) |
| Resources | `UIKeys.java`, `en_us.json`, `es_es.json` (label / tooltip of *Move to film/state* for nested tracks; tooltip of *Add to a body part…*) |
| Docs | this file, nested-body-part blueprint (D2 amended), `how-to-modifier-limb-scope.md`, `README.md` |

About 5–6 files, contained. Blast radius: only modifiers created from that menu entry from now on; existing data is untouched.

## 5. Phases

One phase per request; each compiles and is checked in game before the next.

| Phase | Reasoning | Content | Check in game |
|-------|-----------|---------|---------------|
| **B0** ✅ | **Medium** | Picker returns the prefix; *Add to a body part…* creates a film modifier (Limb scope, `self` target); amend D2 in the nested blueprint. | The new track has the film icon, sits with the film tracks, Limbs label names the body part, the effect applies to that body part, undo removes it, the form asset is not modified. |
| **B1** ✅ | **High** | Inverse retarget (zero-UI, isolated run) + *Move to form* routes body-part-targeted film tracks to the body part's form; root form otherwise. Keys and instance id kept; keyed `targets/` and `phase/limb/` channels renamed; bindings made relative; incompatible cases stay on the root path. | A film track aimed at a body part moves into that body part's region with the same effect and keys; undo restores it. |
| **B2** ✅ | **Medium** | *Move to film/state* for nested tracks (promotion without keys, retargeting, current context + keyed contexts); strings en / es. | A nested track becomes a film track with the same keys and effect; undo restores it; Clip-scope nested modifiers show no action. |
| **B3** ✅ | **Low** | Docs, README, edge cases (§6), mark phases. | Pass over a replay with old nested modifiers and new film ones. |

## 6. Edge cases

- **Form without a Limb tree** (billboard, no pose): `self` is the only target; types that need bones do not appear (B2).
- **Body part removed later:** the target no longer resolves and the track shows as an orphan; *Re-link* (Ph6b) fixes it.
- **Several replays sharing the asset:** the film modifier belongs to this replay only (that is the point of the change).
- **Instance id clash on promotion:** a context that already holds the id is skipped (existing rule).
- **Animation states:** same behaviour on the state's context stack.

## 7. Open questions

Answers (2026-10-18):

1. **B4:** a body-part-targeted film modifier is promoted to **that body part's form**; one in the base form goes to the base form. Chosen despite the extra work (B1 rises to High).
2. **B5:** *Move to film/state* on old nested tracks: yes.
3. The label "Add to a body part…" stays.

### B0 implementation notes ✅

- `UIBodyPartPickerOverlayPanel` now hands back the tree node (form + chain prefix). `UIModifiersTimelineView#addBodyPartModifierType` creates the modifier on the context stack (unique instance id, no form write) and calls the new `ModifierBodyPartPromotion#aimAtBodyPart`: Limb scope with target `<prefix>self`; types without Limb scope keep their default scope.
- The old `addNestedModifierType` (create in the nested form) is gone; nested stacks are only filled from the form editor on that form or by data saved earlier.

### B1 implementation notes ✅

- New zero-UI `ModifierBodyPartDemotion` (inverse of `ModifierBodyPartPromotion`). Eligible: Limb scope with every target inside the **same** body-part chain (none at root level). `demote` strips the chain prefix from the targets; a lone `self` becomes Form scope with no targets; `targets/` and `phase/limb/` channels are renamed without the prefix (in Form mode the `self` weights are dropped and the Limb scope weight becomes the Form weight); the same object is removed from the context stack, anchors cleared, and appended to that body part's form stack. Keys and instance id are kept.
- *Move to form* tries the demotion first and falls back to the base-form insertion of O4 (several parts, root bones, Form / Replay / Clip scope, missing part).
- Isolated run (`Check15`): prefix detection (single, nested chain, two parts, root mixed, empty), stripping, self-only, channel renames, foreign channels untouched, Form-mode weights. The part lookup and the stack moves need real `Form` objects and are verified by reading and compile only.
- Limits: Replay-scope modifiers and Limb tracks that mix root and body-part targets stay on the base-form path; replay bindings are not rewritten (Limb scope does not use them); other contexts holding the same instance id are not touched.

### B2 implementation notes ✅

- Context menu of a nested (region) track gains **Move to film/state** (not in the Clip workspace, hidden for Clip-scope modifiers via `ModifierBodyPartPromotion#canRetarget`). `ModifierOwnershipUi#moveNestedToContexts` calls the existing `ModifierBodyPartPromotion#promote` with the current context first plus every keyed context, so it works with or without keys; the instance is also stripped from the open replay forms, as the remove path does.
- Result: the retargeted clone (Limb scope, prefixed targets, keys renamed) sits at the end of the film stack and the modifier leaves the nested form; the notice reuses *moved to film/state*, or the existing "scope keys dropped" notice when scope weights had to be dropped. Whole action is one `editForm` write (one undo step).
- Compile-verified only; the retargeting itself was already isolated-tested in Ph3.

### B3 implementation notes ✅

- Docs aligned: `how-to-modifier-limb-scope.md` (Add creates a film modifier; moves both ways) and the nested blueprint (Ph2 creation text marked superseded; D2 amended in B0).
- Edge cases in §6 hold by design: forms without bones offer only `self`; a removed body part leaves an orphan target fixed by *Re-link*; the modifier belongs to this replay or state only.
- Open follow-ups: tooltips of the new actions exist in en / es only (others fall back to `en_us`); *Move to form* leaves Replay-scope and mixed-target tracks on the base-form path; nested modifiers created from the form editor still live in the nested form.

## 8. Unverified assumptions

- A Limb-scope context modifier with a `bp/<uid>/self` target applies to that body part in playback and in the inspector without changes (promotion already produces this shape, but only from existing data).
- `UIFormTreeSelector.Node#prefix()` gives the same chain string `ModifierBodyPartPromotion` expects.
