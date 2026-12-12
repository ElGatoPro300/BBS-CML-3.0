# Modifier presets — blueprint

> **Status:** **Draft for sign-off (2026-12-12). Nothing implemented.** Phases **MP1–MP6**, one per request. Written from a read of the code, nothing run in game.
> Related: [how-to-modifier.md](how-to-modifier.md) (authoring contract), [modifiers-core-blueprint.md](modifiers-core-blueprint.md), [modifiers-body-part-add-as-film-blueprint.md](modifiers-body-part-add-as-film-blueprint.md) (ownership between the form and the film), [timeline-toolbars-blueprint.md](timeline-toolbars-blueprint.md) (the interaction modes MP4 reuses).

## 1. Problem

Keyframes, clips, poses, body parts, animation states and others have presets; modifiers do not. A user who builds a stack (for example a colour grade, an outline and a Trail, in two folders) rebuilds it by hand on every form and replay. A user also asked to keep the tracks of each modifier **folded but visible** (they never use the companion tracks), which today is rebuilt by hand too.

## 2. Decisions (from the request, 2026-12-12)

| Id | Decision |
|---|---|
| D-1 | A preset keeps **everything as is**: the data of each modifier, its keyframe channels and expressions, its folder, and the fold state of its tracks. What is brought back looks the same. |
| D-2 | **Dependencies are saved, not resolved.** What does not exist where the preset is applied (a replay, a limb, a variable) stays in the data and the interface marks it red as it already does. |
| D-3 | A preset records the **kind of stack** it was saved from (`ModifierStackKind`: form, replay, state, clip). Applying it into another kind **filters** (types that cannot live there are skipped and listed). Promoting between the form and the film is a later phase. |
| D-4 | Ids are **regenerated** on apply (`regenerateInstanceId`) and everything that points at an old id is renamed with it (channels, expressions, fold keys, `runs_before` / `runs_after`). |
| D-5 | A preset can hold **a modifier or a group of them** (folders). Marking a folder marks what is in it, and any of them can be unmarked after. |
| D-6 | Saving uses an **interaction mode with checkboxes** next to the rows of the timeline, like the modes of the timeline toolbar. |

## 3. What the code gives us

| Piece | Where | Use |
|---|---|---|
| Presets on disk | `PresetManager` (`presets/<kind>`), `UIPresetsOverlayPanel` | A new `PresetManager.MODIFIERS`; the overlay already has folders, favourites, search and rename. |
| The data of a modifier | `Modifier#toData`, `ModifierStack#toData/fromData`, `regenerateInstanceId()` | Whole modifiers, with their typed values; the id is already regenerated when a modifier is cloned (`ModifierOwnershipTransfer`). |
| Folders | `Modifier#group` (the name) + `ModifierFolders.Folder` (colour, lock, mute, anchors) | A preset carries the folders its modifiers name; on apply they merge by name. |
| Keyframes of a modifier | `ModifierKeyframeMaps`: paths `instances/<id>/…`, `forEachPath`, `renameChannels(Map)`, expressions | Copy the channels of the instance and rename them to the new id. |
| Which types fit which stack | `IModifierType#supportsStack(ModifierStackKind)`, `ModifierCompatibility` | The filter of D-3. |
| Fold state | `ModifiersConstants`: every key of a modifier is its `instanceId` or `instanceId/<suffix>`; folders use `folder/<prefix>/<name>` | Copy the entries that start with the id and give them the new one. |
| Red marks | Variables rules, the origin replay of Texture Transition, the name of a modifier with an invalid variable | Already how D-2 is told; list the gaps in MP5. |
| Interaction modes | `ClipPlacementInteractionState` and its siblings (timeline toolbar TB6–TB8) | The shape of the mode of D-6. |
| Locks | `ModifierLockRules`, collab per-asset locks | An apply respects the padlock of the target stack and the film lock. |

## 4. Format

```
{
  "version": 1,
  "kind": "form" | "replay" | "state" | "clip",
  "modifiers": [ <Modifier#toData>, ... ],        // in stack order, ids as they were
  "folders":   [ <ModifierFolders.Folder>, ... ], // only the ones the modifiers name
  "channels":  { "<path under the old id>": <channel data>, ... },
  "expressions": { "<path>": "<text>", ... },
  "folds": { "<key under the old id>": true|false, ... }
}
```

The old ids are kept in the file so every rename is one map `old id → new id`, built when the preset is applied. Nothing else is stored: no instance, no film path.

## 5. Phases

| Phase | What | Check |
|---|---|---|
| **MP1** | **Domain**, zero-UI: capture a set of modifiers (with folders, channels, expressions, folds) into the format; apply it into a `ModifierStack` with the renames of D-4, the folder merge (a name that exists is reused), the filter of D-3, and a report of what was skipped. | Plain-Java check: capture, apply twice into one stack, no id repeated, every path renamed, a type that does not fit is reported, one undo step. |
| **MP2** | **Storage**: `PresetManager.MODIFIERS`, list / save / load / delete / rename through the existing presets overlay. | A preset saved is listed, renamed and deleted like the others. |
| **MP3** | **Apply UI**: an "Add preset" entry in the add menu of the modifiers timeline: picks a preset and puts it at the end of the stack (or below the selected modifier), lists what was skipped. | One undo step; the padlock and the film lock refuse; the red marks show what is missing. |
| **MP4** | **Save UI**: a mode with checkboxes beside each modifier and folder row; marking a folder marks its modifiers, each can be unmarked; confirm and name. | Escape leaves the mode; a folder with one modifier unmarked saves the rest. |
| **MP5** | **Warnings and promotion**: tell the user, when applying, which dependencies do not exist where it lands (list the gaps of the red marks); and, if it pays off, promote or demote form ↔ replay with `ModifierOwnershipTransfer`. | A preset from the form applied in a replay either promotes or lists why not. |
| **MP6** | **Texts and docs**: strings in the 22 languages, a paragraph in `how-to-modifier.md` (a type with a reference to another modifier by id has to be renamed on apply), index of this blueprint. | `tools/organize_lang.py --parity` clean for the new keys. |

## 6. Open points

1. **References by instance id.** Today only `runs_before` / `runs_after` point at another modifier by id. A new type that does so needs a hook (`IModifierType#remapReferences`) or the rename leaves it pointing at nothing. Decide in MP1 whether to add the hook now or document the rule.
2. **Companion tracks already folded by scope.** The setting `auto_fold_companion_groups` already folds the Masks / Limbs / Bindings groups by scope. Check, before MP5, whether the user's need ("closed but not hidden") is met by it; the fold state of the preset is still worth keeping for the rest of the tracks.
3. **Form ↔ film.** D-3 filters; whether MP5 promotes or leaves it to the user depends on how often a preset crosses.
4. **Keyframes in absolute ticks.** D-1 keeps the ticks as saved. A preset applied at another point of a film keeps the same ticks; offsetting them to the playhead is possible later.
5. **Collab.** The files are local like the other presets; an apply into a film goes through the usual lock and undo.

## 7. In-game checklist (when implemented)

- [ ] Save one modifier, a folder and a part of a folder; apply each in an empty stack: same look, same values, same keys.
- [ ] Apply the same preset twice: two independent copies, no shared keys, edits to one do not move the other.
- [ ] The tracks folded in the source come back folded, and the visible ones visible.
- [ ] A preset with a Variables modifier, a replay binding or a limb target applied where they are missing: red marks, no crash.
- [ ] Apply a form preset in a replay and in an animation state: the types that do not fit are listed.
- [ ] Undo applies and removes the whole preset in one step; a locked stack refuses.
