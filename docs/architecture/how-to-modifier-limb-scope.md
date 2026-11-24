# How to use the Limb scope (Limbs / Miembros)

> **Status:** Landed (blueprint phases **Ph0–Ph5**).  
> **Design:** [modifiers-limb-form-tree-selector-blueprint.md](modifiers-limb-form-tree-selector-blueprint.md)  
> **Related:** [how-to-modifier.md](how-to-modifier.md) ·
> [how-to-modifier-shake-phase.md](how-to-modifier-shake-phase.md) ·
> [modifiers-sequential-composition-blueprint.md](modifiers-sequential-composition-blueprint.md)

Operator and author guide for the `LIMB` scope of any modifier that supports it
(today: Shake). The scope picks *which transforms* of a form tree the modifier
moves.

---

## Who sees the scope

The Limb scope is offered by the **modifier type** (`IModifierType#supportsScope`),
never by the form. Every form and replay can use it, including forms without a
pose (billboard, label, …): those expose their base transform as a single
pseudo-bone named `self` (UI label "Base transform").

---

## Picking targets

The Limbs section is split in two halves:

| Half | Content |
|------|---------|
| Left | Read-only tree of the **owner form** and its nested body-part forms (same shape as the form editor tree, optional thumbnails). Click a form to choose it. Scroll vertically, or horizontally with Shift + wheel / the bottom bar. |
| Right | The rows of the selected form: its `self` transform, then its model bones. Check the ones to move. |

- Checks on other forms are kept while you browse; only the rows on screen change.
- Adding, removing or reordering forms is done in the form editor, never here.
- A target whose bone, body part or form no longer exists stays stored and shows as a
  red row labelled "Not found" (in the right list of every form). Uncheck it to remove it.
- Setting: **Settings → Modifiers → Show form thumbnails in the Limbs scope tree**
  (default on).
- The owner is the form that holds the modifier (for film context modifiers, the
  replay's root form). Ancestors of the owner are never selectable.

---

## Target ids (`LimbTarget`)

```text
[bp/<partId>/]* limb/<bone>     bone of the form at the end of the chain
[bp/<partId>/]* self            base transform of the form at the end of the chain
```

- The chain lists `BodyPart#getUid()` values from the owner down; an empty chain is
  the owner form itself (`limb/head`, `self`).
- `self` of the owner moves its root transform; `self` of a nested form moves the
  transform of its body part.
- The chain uses each body part's **persistent id** (`BodyPart#getUid()`, saved with the form), so removing or reordering other parts does not change it. Parts saved before persistent ids existed get their old list position as id on load.
- Keyframe channels carry the same id: `targets/<id>` (weights) and
  `phase/limb/<id>` (per-target phase extra, works for `self` too).
- Unticking a bone in the timeline inspector clears its `targets/<id>` keys and the bone's weight track disappears at once (an emptied channel is not listed as a track, even though it stays in memory until reload).
- Text shown on the film timeline uses names: `Sword › head`, `Sword › Base transform`.

---

## How it plays

For the form being drawn, the modifiers apply in this order:

1. the stacks of its ancestors, outermost first;
2. its own stack;
3. the film/state context stack (owned by the root form).

Each modifier composes on top of the previous result in the local frame, so the
**stack order matters** wherever composition is not commutative (rotation, scale,
translation after a rotation). Translation-only Shakes add up, so swapping them
looks the same.

- A modifier moves a nested form's bones only through targets that include the chain
  (`bp/3/limb/head`). A bare `limb/head` addresses the owner's own bones.
- Form scope and the owner's `self` belong to the owner form only.
- The same modifier gives the same wave on every bone it reaches (the angle depends
  only on time, speed, phase and the per-target extra).

---

## Modifiers stored in a body part (film / state timeline)

A modifier can live in a nested body-part form (created in the form editor on that form, or from the timeline). The Modifiers timeline shows it in its own collapsible group, named after the body part, between the root form's tracks (with the film tracks anchored among them) and the film tracks that run last. That order is the evaluation order: root form, then body parts, then the remaining film/state tracks.

The modifiers inside a body-part group are drawn with the same grey hierarchy guide lines as the bone trees (only between modifier tracks, not inside a modifier's own parameter tracks).

- **Keys and inspector.** Its channels are keyed like any other (keys live in the replay or animation state, by instance id). The inspector opens rooted at that body part, so its Limbs selector and its Replay binding picks are relative to it.
- **Reorder.** Drag the handle, or Move up / Move down, **inside the group** only; a body-part track never moves to the root, the context or another group.
- **Add.** Timeline menu "Add to a body part…" (only when the form has body parts) picks the body part, then the modifier type. It creates a **film / state** modifier (like any other Add) in Limb scope aimed at that body part, so it appears among the film tracks, not in the body-part group. *Move to form* then sends a track aimed at a single body part into that body part's form (into the base form otherwise), and *Move to film/state* on a track inside a body-part group does the reverse. Keys and instance id are kept both ways.
- **Remove.** Without keys it is deleted. With keys it is **promoted** to the film / state context, retargeted so it keeps moving the same things: Form scope becomes Limb with the body part's `self`, Limb targets get the body-part prefix, keyed target weights and phase extras are renamed, Replay bindings get the body part's path as prefix. Entity-channel bindings (player / action tracks) are dropped with their keys. Scope keys that cannot be represented (a keyed Form + Limb crossfade, a keyed Form weight on a Replay or Limb modifier) are dropped and the user is told. The promoted modifier goes to the end of the context stack, so the evaluation order can change.
- **Replay bindings.** A binding of a body-part modifier stores a path relative to its owner, with persistent body-part ids; picking a track outside the owner's subtree (or an entity channel) is refused. Context-stack bindings use paths from the root form and are applied once, at the root.
- Duplicated or pasted body parts get fresh modifier instance ids, so their keys stay independent.

---

## Known limits

- Replay bindings address nested properties by list position (`0/transform`) until the stable-path phase lands; the replay's own base tracks stay position-keyed even then.
- Text for old or unresolved ids falls back to the raw id.
- A body part deleted and re-created gets a new id, so targets and bindings that pointed at the old one show as "Not found". Re-link them: right-click the red row in the Limbs list with the new body part selected in the tree (one row, or all the orphans of that body part), or press the refresh icon on an orphan Replay binding and pick the property again. Only the body part changes: a bone or property with a different name is not mapped and stays an orphan.
- After removing or reordering body parts, the replay's own base tracks (position-keyed) can move to another part while modifier bindings keep following the right one.
- Only English and Spanish strings exist for the selector and the setting; other
  languages fall back to English.
