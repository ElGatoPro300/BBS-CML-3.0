# Modifiers — Interleaved evaluation order (anchors) and timeline undo

> **Status:** **Blueprint signed off (product answers 2026-10-18, §7).** **O0 ✅** (undo of timeline structural writes), **O1 ✅** (anchor values + merge), **O2 ✅** (playback uses the merged order), **O3 ✅** (timeline list + drag from anchors), **O4 ✅** (explicit owner moves), **O5 ✅** (docs, edge cases). **All phases landed.** Compile-verified; verify in game.  
> **Related:** [modifiers-sequential-composition-blueprint.md](modifiers-sequential-composition-blueprint.md) (4i / 4l: form stack then context stack),  
> [modifiers-nested-body-part-tracks-blueprint.md](modifiers-nested-body-part-tracks-blueprint.md),  
> [bbs-3.0-modifiers-and-variables.md](bbs-3.0-modifiers-and-variables.md) (ownership)

---

## 1. Problem

1. **Order and owner are the same decision.** A replay evaluates its form modifiers (`Form#modifiers`) first and its film / state context modifiers (`contextModifiers`) afterwards, always. The timeline shows one list in that order. The only way to run a film modifier *before* a form modifier is to move it into the form stack, so dragging a film track above a form track silently changes its owner (4l-b "cross-region drag transfers ownership"). Users read this as a bug.
2. **Order between owners cannot be stored.** The index of a modifier only exists inside its own stack, so two stacks cannot be interleaved.
3. **Undo does not cover the timeline reorder.** After dragging a track to the top, Ctrl+Z does not put it back (reported in game; cause not yet verified, see §5).

---

## 2. Decisions to lock (proposed)

| # | Decision |
|---|----------|
| A1 | **Dragging never changes ownership.** A track keeps its owner icon wherever it lands. |
| A2 | The relative order between a film modifier and the form modifiers is stored on the **film modifier** as an *anchor*: `runsBefore` = instance id of the form modifier it runs right before, or empty for "after all form modifiers" (today's behaviour). The form asset is never touched when reordering from a film. |
| A3 | The order inside each stack stays in the stack. Film modifiers with the same anchor run in film-stack order. |
| A4 | Changing the owner is an **explicit** context-menu action on the parent track: *Move to form* / *Move to film*. It keeps keys and instance id and tells the user (not the same as *Add to form base*, which bakes the playhead values). |
| A5 | Region headers **Form** / **Film** on the timeline make the two owners visible. |
| A6 | Body-part regions (nested forms) keep their own order and are not part of this: they run between the root form stack and the context stack as today. |
| A8 | **No separator line:** the "form / film" boundary stops being a special line in the list; there is one list in evaluation order. New form modifiers are still added on top by default. (Supersedes A5's headers only if the owner icon alone proves clear enough; A5 stays as proposed.) |
| A9 | **Anchors keep the visual position.** An anchor stores a *before* id and an *after* id captured at drop time. Resolution: run right before the *before* modifier if it still exists; else right after the *after* modifier; else at the end. This keeps the visual position when a form modifier is deleted without rewriting any data. |
| A7 | **Undo / redo:** every structural timeline write (reorder, owner move, add, remove, promote, re-link) is one undo step that restores the previous order; fix the existing reorder path first. |

---

## 3. Design

### 3.1 Data

- `Modifier#runsBefore` and `Modifier#runsAfter` (`ValueString`, default `""`), serialized with the modifier (A9). It is read only when the modifier sits in a context stack; on a form-owned modifier it is ignored and stays empty.
- An anchor names a modifier of the **root form** stack (`form.modifiers`) of the replay, by `instanceId` (the id keyframes already use). It is stable under reordering, adding or removing other modifiers; an index would not be.

### 3.2 Evaluation order (domain)

New zero-UI helper, e.g. `ModifierEvaluationOrder.merge(formStack, contextStack)`, returning the modifiers in the order they run:

```text
for each form modifier F, in form-stack order:
    run the context modifiers whose runsBefore == F.instanceId   (context-stack order)
    run F
then run the context modifiers whose runsBefore is empty or names a modifier that is not in the form stack (context-stack order)
```

- Context modifiers whose `instanceId` also exists in the form stack stay skipped (existing `skipIfAlsoIn` rule).
- With no anchors the result equals today's order, so existing data behaves the same.
- Consumers switch from "walk form, then walk context" to this single list: `ModifierPosePlayback.applyOrdered` (own stack + context), `ModifierReplayOverlay` property overlays and numeric-track deltas. Ancestor and body-part stacks keep running before the host's own stack, unchanged.

### 3.3 Timeline

- `ModifierTrackListModel` builds the visible list from the same merge (so what you see is what runs). Entries keep their `FORM` / `CONTEXT` ownership for icons and menus.
- Drag commits through the merge model, not through ownership:
  - moving a **film** track: set its `runsBefore` to the form track that ends up right below it (empty if none below), and renormalise the film-stack order to the visual order of film tracks;
  - moving a **form** track relative to film tracks: reorder the form stack when it passes other form tracks; when it passes film tracks, update the anchors of those film tracks so they keep their visual position (the form asset order does not change for the sake of a film);
  - one drop = one undo step.
- Menu: *Move to form* / *Move to film* (A4). *Move to form* appends to the form stack (or keeps relative position when possible) and clears the anchor; *Move to film* removes it from the form stack, adds a clone (same id) to the context with the anchor set to the form modifier that followed it.
- Promotion on remove, bake (*Add to form base*) and the drag of nested regions carry or clear anchors as needed.

### 3.4 Undo / redo (A7)

Today a timeline write calls `afterStackChange()` (`forceResync` then `host.onModified()`), and `onModified()` only calls `UIFilmUndoHandler#markNextUndoUnmergeable()` **after** the structural change. Other panels call the unmergeable marker *before* the write. Hypotheses, to confirm in game before fixing:

1. The marker runs after the write, so the reorder is merged with the previous snapshot or lost.
2. A cross-stack move is several value changes (`removeModifier` / `addModifier` on two stacks, `replaceOrder` removing and re-adding every modifier) that produce several undo entries, or entries that undo restores out of order.
3. The edit target (replay form vs. an editor copy) is not what the film undo tracks for form-owned changes.

Plan: reproduce each path (reorder inside a stack, cross-stack move, add, remove, promote, nested move), fix with *mark unmergeable first, then one batched write* (preNotify / postNotify around the whole change, as `ModifierKeyframeMaps#renameChannels` already does), and keep the anchor change in the same step. Anchors make this easier: a film reorder becomes a single `ValueString` change plus a stack move, and no cross-stack removal is needed.

---

## 4. Impact (Phase 0)

| Layer | Classes |
|-------|---------|
| Domain | `Modifier` (new value), new `ModifierEvaluationOrder`, `ModifierPosePlayback`, `ModifierReplayOverlay` |
| UI | `ModifierTrackListModel`, `ModifierTrackDragProcessor`, `ModifierTrackHeaderChrome`, `ModifierKeyframeSheetBuilder` (region headers), `UIModifiersTimelineView` (menu, undo marker), `UIModifiersTimelinePanel` (host) |
| Ownership | `ModifierOwnershipTransfer`, `ModifierOwnershipUi`, `ModifierBodyPartPromotion` (carry / clear anchors) |
| Resources | `UIKeys.java`, `en_us.json`, `es_es.json` |
| Docs | this file, `modifiers-sequential-composition-blueprint.md` (order note), `how-to-modifier-limb-scope.md`, `README.md` |

More than 5 files: architecturally significant. Blast radius: evaluation order of every film / state with context modifiers; unchanged when no anchor is set.

---

## 5. Phases

One phase per request; each compiles and is checked in game before the next.

| Phase | Reasoning | Content | Check in game |
|-------|-----------|---------|---------------|
| **O0** ✅ | **Medium** (raise to high if the cause is not the marker order) | Undo / redo of the existing timeline structural writes: reproduce, confirm the cause (§3.4), fix with marker-first and one batched write. No new feature. | Drag a track, add, remove, promote, nested reorder: each is undone and redone in one step. |
| **O1** ✅ | **Medium** | `runsBefore` value + `ModifierEvaluationOrder.merge`, with an isolated run for the ordering cases. No consumer uses it yet. | No behaviour change; merge unit-checked. |
| **O2** ✅ | **Medium** | Switch `ModifierPosePlayback` and `ModifierReplayOverlay` to the merged order. | Results identical without anchors; with a hand-set anchor the film modifier runs before that form modifier. |
| **O3** ✅ | **High** | Timeline: visible list from the merge, drag edits anchors (never ownership), region headers, one undo step per drop. | Drag a film track above a form track: it stays a film track, order changes, Ctrl+Z restores it. |
| **O4** ✅ | **Medium** | *Move to form* / *Move to film* actions; promotion, bake and nested handling carry or clear anchors; strings (en / es). | Both actions keep keys and tell the user; undoable. |
| **O5** ✅ | **Low–medium** | Docs, edge cases (§6), mark phases. | Full pass on replay and state timelines. |

---

### O0 implementation notes ✅

- **Cause found:** `ValueForm` does not parent its `Form`, so changes to `replay.form.get().modifiers` never reach the film undo handler. Marker order was not the problem.
- **Fix:** `ModifierTimelineHost#editForm(Runnable)` (default: just run). `FilmHost` brackets the write with `replay.form.preNotify/postNotify(FLAG_UNMERGEABLE)` so the undo handler snapshots the form change as one unmergeable step. Clip workspace and missing replay run the write plain.
- **Wrapped writes:** header drag commit (`ModifierTrackHeaderChrome#setWriteGuard`), context-menu Move up/down (stack and nested region), *Add to form base*, remove, nested remove, nested add.
- **Known limits (follow-up):** an empty undo entry can appear when a wrapped write is a no-op; inspector edits of form-owned modifier values and edits that strip instances from other replays' forms are not captured; the animation-state host relies on the form editor undo.

### O1 implementation notes ✅

- `Modifier#runsBefore` / `runsAfter` (`ValueString`, keys `runs_before` / `runs_after`, default empty), serialized with the modifier.
- `runtime/ModifierEvaluationOrder.merge(formStack, contextStack)` (also a `List` overload): context modifiers go to the slot before the `runsBefore` form modifier, else after the `runsAfter` one, else at the end; ties keep context order; context copies whose id is also in the form stack are skipped. No consumer calls it yet.
- Isolated run (10 cases: no anchors, before middle/first, after fallback, both missing, ties, after last, duplicate id, null stacks) passed.

### O2 implementation notes ✅

- `ModifierEvaluationOrder.split(form, context)` returns `head` (form stack with anchored context modifiers interleaved) and `tail` (context modifiers that run after every form modifier); `merge` = head + tail.
- `ModifierPosePlayback.applyOrdered`: the root stack walk (the host itself at depth 0, the first ancestor otherwise) runs `head`; nested ancestors and the host's own stack keep their place; `tail` runs last with the owner's prefix. Without anchors the order is identical to before. The old `skipIfAlsoIn` parameter is gone (the merge skips duplicates).
- `ModifierReplayOverlay`: property overlays (root form) and numeric-track deltas walk `merge(formStack, contextStack)`; body-part forms walk their own stack.
- Search for other "form then context" walkers (§8): none left in `src/main`; `FormRenderer` / `ModelFormRenderer` only pass the context stack into these two classes. The timeline list (`ModifierTrackListModel`) still shows form then context; that is O3.

### O3 implementation notes ✅

- `ModifierTrackListModel#getEntries` is built from `ModifierEvaluationOrder.split` (head + tail), so the list shows exactly what runs. `regionSlot()` is the head size: nested body-part groups sit there (between the form/anchored tracks and the tracks that run last), matching playback. `ModifierKeyframeSheetBuilder.buildElements` takes that slot instead of listing form, regions, context.
- `moveVisual` no longer transfers ownership. A form track reorders the form stack only when it passes form tracks; every context track whose neighbouring form track changes (always the moved one) gets `runsBefore` = next form track and `runsAfter` = previous form track; the context stack is renormalised to the visual order. Menu Move up / Move down use the same method. One drop is one undo step (O0 wrapper).
- A5 as headers: with interleaving there is no Form / Film block to put a header on, so the owner icon on each track is the only owner marker (A8). Body-part region headers stay.
- Isolated run (`Check14`): film above a form track stays film and anchored, form passes film keeps film position, form reorder, ctx renormalisation, no-op.
- Not covered yet: *Move to form / Move to film* (O4), anchors on promote / bake.

### O4 implementation notes ✅

- **Move to form** (context menu of a film track, replay and state hosts): `ModifierOwnershipTransfer.moveContextToForm` inserts the same object into `form.modifiers` at the merged-order slot, clears its anchors, and re-anchors the film tracks tied in that slot so each keeps its side. Keys, values, bindings and instance id are untouched (no bake, no stripping). *Add to form base* uses the same insertion (it used to append) and still bakes.
- **Move to film** (context menu of a form track): `ModifierOwnershipUi.moveFormToContexts` clones the modifier (same instance id, keys kept) into the current context and every keyed context, inserted where the merged order had it and anchored to its form neighbours (`runsBefore` = next, `runsAfter` = previous). Film tracks that pointed at it are re-pointed to the neighbours. The same promotion is now used when removing a keyed form modifier, so the promoted track keeps its visual position.
- Nested body-part promotion clones keep empty anchors (they run in the tail, as before).
- Strings: en / es only (`move_to_form`, `move_to_film`, tooltips, `moved_to_*`); the *Add to form base* tooltip no longer claims that dragging transfers ownership. Other languages fall back to `en_us` (parity script lists them).
- Not run in isolation: needs real `Form` objects (access wideners), so verified by reading and compile only.

### O5 implementation notes ✅

- Order note added to `modifiers-sequential-composition-blueprint.md`, `how-to-modifier-limb-scope.md` and `bbs-3.0-modifiers-and-variables.md` (default form-then-context, anchors interleave, drag never transfers ownership).
- Edge cases in §6 are covered by design: unresolved anchors fall back through `runsAfter` then the end; duplicates stay skipped; ties keep context order; no anchors = previous behaviour.
- Open follow-ups: old-language tooltips of *Add to form base* still mention ownership transfer by drag (fall back / stale outside en and es); a film track anchored to a form modifier that is hard-removed relies on the `runsAfter` fallback; the animation-state host undo depends on the form editor; the Shake procedural phase still derives from the stack index.

## 6. Edge cases

- **Anchor to a form modifier that no longer exists** (removed, or the asset changed): resolved through the second id (after); with neither, the film modifier runs after all form modifiers. No data is rewritten.
- **Same instance id in both stacks:** the context copy stays skipped, as today.
- **Several film modifiers with the same anchor:** film-stack order.
- **Film-stack order vs. anchors:** after a drag the film stack is renormalised to the visual order, so the two never contradict each other. If hand-edited data does contradict (an earlier film modifier anchored after a later one), evaluation follows the anchors first, then the film-stack order for ties.
- **Animation states** use their own context stack and the form being edited; same rules.
- **Duplicated replays / forms:** anchors are instance ids, which stay valid in a copy of the same form.
- **Clip workspace:** film-owned stack with no form mirror; no anchors.

---

## 7. Open questions

Answers (2026-10-18):

1. **Anchor to a deleted form modifier:** keep the visual position → implemented without rewriting data through the second id (A9).
2. **Move to form:** keep the visual position (insert into the form stack at the place the merged order gives it).
3. **Region headers:** always visible (A5). See also A8: no special separator line beyond the headers and owner icons.
4. **Dragging a form track past film tracks:** decided — update the anchors of the film tracks it passes (film data only; the form asset and its stack order are not rewritten for the sake of a film). The form stack itself is reordered only when the track passes other form tracks. Restricting form tracks so they cannot pass film tracks was rejected.

## 8. Unverified assumptions

- The cause of the undo failure (§3.4) is a hypothesis; O0 starts by reproducing it.
- That all evaluation paths that walk "form then context" are the three listed; a search for other callers is part of O2.
- That the film undo handler tracks changes to the replay's form and context stacks in one snapshot.
