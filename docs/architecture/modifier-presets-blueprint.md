# Modifier presets (and folded tracks in the film layout preset) — blueprint

> **Status:** **Draft for sign-off (2026-12-12). MP1 ✅ (domain and its plain-Java check, `tools/check_modifier_preset.py`), MP2 ✅ (storage type and validation), MP3 ✅ (the "Add preset" action) MP4 ✅ (the marking mode to save) and MP5 ✅ (warnings; promotion decided against); MP6 ✅ (texts and docs) and MP7 ✅ (folded tracks in the film layout preset); in-game verification of MP3–MP5 and MP7 pending.** Phases **MP1–MP7**, one per request (MP7 is independent of the others). Written from a read of the code, nothing run in game.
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
| D-7 | The **film layout preset** also saves which tracks and groups are **folded**; nothing saved for a track means it is unfolded. The user's reason: it saves closing the same tracks again in every film. The layout presets that already exist (the default ones included) are **not rewritten**: a preset with no fold data folds nothing, which is today's behaviour. |
| D-9 | **Saving a preset with a name that already exists overwrites it** (modifier presets, MP2). `PresetManager.save` already writes over the file, and the presets overlay already asks to confirm before it (`PRESETS_OVERWRITE_*`), so nothing new is needed for it. |
| D-8 | **Precedence of the folds of a layout preset (MP7):** the preset wins when it is applied over the fold a track already has, and a fold the user makes afterwards wins over the preset. |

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

One phase per request; each compiles, its checks pass, and it is checked in game before the next. Level: **L** low / **M** medium / **H** high / **VH** very high. The reasoning is why that level.

| Phase | Level | Claude effort | Reasoning | Content | Done when |
|---|---|---|---|---|---|
| **MP1** ✅ | **H** | high | The only phase with real design risk: it has to rename every path, key and reference of a modifier consistently (D-4), and any one it misses leaves a copy that shares keys with the original or points at nothing. No UI, so it can be checked as plain Java. | **Domain**, zero-UI: capture a set of modifiers (with folders, channels, expressions, folds) into the format; apply it into a `ModifierStack` with the renames of D-4, the folder merge (a name that exists is reused), the filter of D-3, and a report of what was skipped. | Plain-Java check: capture, apply twice into one stack, no id repeated, every path renamed, a type that does not fit is reported, one undo step. |
| **MP2** ✅ | **L** | medium | Reuses the presets overlay and `PresetManager` as the other types do; the cost is wiring one more type through the list, rename and delete paths. | **Storage**: `PresetManager.MODIFIERS`, list / save / load / delete / rename through the existing presets overlay; a save under a name that exists overwrites it (D-9). | A preset saved is listed, renamed and deleted like the others; saving under the same name replaces the old one. |
| **MP3** ✅ | **M** | high | Small UI, but it writes into live stacks: one undo step, the padlock, the film lock, and the report of what was skipped have to be right. | **Apply UI**: an "Add preset" entry in the add menu of the modifiers timeline: picks a preset and puts it at the end of the stack (or below the selected modifier), lists what was skipped. | One undo step; the padlock and the film lock refuse; the red marks show what is missing. |
| **MP4** ✅ | **H** | high | A new interaction mode with its own marks over the rows, a folder-selects-children rule that can be undone per child, and it must not break the other modes or the drag of the timeline. | **Save UI**: a mode with checkboxes beside each modifier and folder row; marking a folder marks its modifiers, each can be unmarked; confirm and name. | Escape leaves the mode; a folder with one modifier unmarked saves the rest. |
| **MP5** ✅ | **M** | high | The warnings need a list of which dependencies each type has and which already show red; the promotion between the form and the film reuses `ModifierOwnershipTransfer` but has its own edge cases. | **Warnings and promotion**: tell the user, when applying, which dependencies do not exist where it lands (list the gaps of the red marks); and, if it pays off, promote or demote form ↔ replay with `ModifierOwnershipTransfer`. | A preset from the form applied in a replay either promotes or lists why not. |
| **MP6** ✅ | **L** | medium | Mechanical: strings in the 22 languages and a paragraph of docs. The cost is checking the translations. | **Texts and docs**: strings in the 22 languages, a paragraph in `how-to-modifier.md` (a type with a reference to another modifier by id has to be renamed on apply), index of this blueprint. | `tools/organize_lang.py --parity` clean for the new keys. |
| **MP7** ✅ | **H** | high | The folds live in several places with different keys (section 6), and a standing default has to be told apart from a fold the user made afterwards (D-8). The read-only pass first is what keeps it from guessing. | **Folded tracks in the film layout preset** (D-7): see section 6. A read-only pass listing where each fold lives, then record the folded roles when a layout preset is saved and bring them back when it is applied. | Save with some groups folded, apply in another film: those are folded and the rest are not; a preset saved with none folded unfolds nothing it was not asked to. |

## 6. Folds in the layout preset (MP7)

The film layout preset is made by `FilmLayoutController.presetData` (the dock tree and what goes with it, like the docks of the timeline toolbar). Today it has no fold state.

What is folded lives in more than one place, and **most of the keys are tied to something that does not travel to another film**:

| Folded thing | Where it is kept | Portable? |
|---|---|---|
| A modifier and its companion groups | `ValueEditorLayout#modifierTrackFolds`, key = the instance id (`id`, `id/masks`, `id/limbs`, `id/bindings`, `id/phase`) | **No:** the id is of one modifier of one film. Save the **role** instead: modifier type id + suffix. |
| A modifier folder | same map, key `folder/<prefix>/<name>` | Yes, by name. |
| Region of a body part | same map, key `region/<chain>` | Only by chain of body parts; save it if the chain exists. |
| Groups of tracks of a replay (categories, pose and action groups) | collapse maps in the replay editor (`ReplayActionTrackLayout`, `ReplayCategoryAnimator`) | By id of the group (category, family): yes. |

So a layout preset stores a **sparse list of folded roles** (a type + suffix, a folder name, a category id), never raw instance ids. Applying it sets those as the fold the user would have had by default: a modifier of that type that appears later in any film starts folded too, and the ones already there are folded now. Which wins when a track already has a fold of its own (the preset or the user)? Decided (D-8): the preset wins when it is applied, and a fold the user makes afterwards wins over it.

The same pieces serve the fold state of the modifier presets (D-1): there it is copied by id and renamed with the modifier (MP1); here it is by role, with no id. Keep both separate.

### What MP2 landed

- `PresetManager.MODIFIERS` (`presets/modifiers`): list, load, save, rename, delete and folders come from `PresetManager` and the presets overlay as they are for the other types.
- `ModifierPreset.isPreset(data)`: tells a preset of modifiers apart from other data (another preset type, a hand-edited file, one saved by a newer version), for the list to use when it is wired in MP3 / MP4.
- Not checked by `tools/check_modifier_preset.py`: `PresetManager` asks the game for the settings folder when it loads, so the check cannot use it without launching the game. The save / overwrite / rename / delete paths are the ones of the other presets.

### What MP3 landed

- An **Add preset** entry in the context menu of the modifiers timeline (first group, with the other ways to add): it opens the presets overlay on `PresetManager.MODIFIERS`; double click or the apply button puts the modifiers at the **end** of the stack of the host (the context stack: replay, state or clip).
- The apply goes through `host.editForm` (one step for the film undo) and uses the type filter of the host (the Clip workspace also needs clip support); in the Clip workspace a modifier that did not come from a clip stack gets the Clip scope and its fold policy, as the ones added from the menu do.
- What did not fit is told: an info with how many went in and a warning with how many were left out and which types.
- The overlay shows no Save row yet (`canCopy` is off): saving, and with it rename / delete / overwrite of the list, come with MP4, since the overlay ties them to being able to save.
- Not done: "below the selected modifier" (the end of the stack only), and the padlock / film lock use what the Add menu does today (it checks neither).

### What MP4 landed

- A **Save as preset** entry in the same context menu starts a mode of the timeline (`ModifierPresetMarkInteraction`, a `TimelineInteraction` as the toolbar modes are). The row the menu was opened on is marked from the start.
- While it is on, each modifier row and each folder row has a **checkbox** at the right of its label (`ModifierTrackHeaderChrome`, drawn with the other extras; a folder is full when all its modifiers are marked and half when some are) and a wash over the row. A click on the label of a row, or anywhere on its track, marks or unmarks it (a folder marks what is in it; each modifier can be unmarked after).
- **Enter** makes the preset from the marked modifiers (`ModifierPreset.capture(kind, ordered, …)`, in the order of the timeline, as saved from the kind of stack of the host, with the folders of both sides) and opens the presets overlay with the Save row on: the name, the folders, favourites and the **overwrite confirmation** are the ones of the other presets (D-9). **Esc** or a right click leaves the mode with nothing saved.
- The overlay opened from "Add preset" keeps the Save row off, so the same overlay does both jobs.
- Shared pieces touched: `TimelineInteraction#keyPressed` (a mode can take a key; Escape stays the controller's), `TimelineInteractionController#isActive(mode)`, and the dope sheet now asks a chrome with `onHeaderSelect` on the label of a **group** before it folds it (default: nothing).
- Limits: only the form and the film side of the timeline are saved with their folders (the folders of the nested body-part regions are not read: a folder there is saved as a plain one); there is no button for Enter, only the hint.

### What MP5 landed

- **Warnings** (`ModifierPresetGaps`, zero-UI): after an apply, what the modifiers that went in point at that is not in the host: **limb targets** that do not resolve in the form (`ModifierLimbTreeFiller.resolveTree`), **variables** named by field expressions and by the rules of a Variables modifier that the timeline does not have (`VariableReferences.unknown`), and **properties** that a Replay / Properties binding reads and the form lacks. The timeline says each kind in a warning (up to five names and "..."); nothing is changed or dropped (D-2), and the panels keep marking the same things in red.
- **Promotion between the form and the film: decided against.** A preset saved from the timeline is saved as the kind of stack of the host and the form-owned modifiers it shows go in with it; applying it adds them to the context stack, which is already what a promotion does for a modifier with no keys. The filter by kind of stack (D-3) covers film ↔ animation state ↔ clip. Putting a preset into the stack of a form (from the form editor) is not part of this series; if it is wanted, the entry point is `ModifierPreset.apply` with `Form#modifiers` and `ModifierOwnershipTransfer`.
- Not checked: the properties and limbs of the nested body-part forms (only the root form of the host is looked at), the origin replay of a Texture Transition and other types that point at a replay by uid.

### What MP6 landed

- Strings: 15 keys in the 22 languages (the setting `parent_inspector_on_tracks` and its comment belong to the side panel work; the rest to MP3–MP5), with the same number of `%s` as English and none left as an English copy. The translations of Arabic, Persian, Hebrew, Urdu, Thai, Azerbaijani, Hungarian and Vietnamese are the ones to have a native speaker read.
- `how-to-modifier.md`: a section on what a type has to keep so a preset carries it (values, channel and fold keys under the instance id, references by id, checkable dependencies, `supportsStack`).

### What MP7 landed

The read-only pass found these places that keep a fold in the film editor:

| Where | Kept how | Persisted | Done in MP7 |
|---|---|---|---|
| Modifier rows, their companion and phase subgroups, the folders of the film side | `ValueEditorLayout#modifierTrackFolds`, key = instance id (+ suffix) or `folder/<prefix>/<name>` | Yes | Yes, by role |
| Folders and regions of nested body parts (`folder/<chain>/…`, `region/…`) | the same map | Yes | No: the chain is of one film |
| Pose / texture sub-tracks of a modifier (`part.foldKey()`) | the same map | Yes | No |
| Groups of tracks of the replay editor (categories, families, curve categories) | `UIReplaysEditor#collapsedTrackGroupsByReplay`, by replay | **No** (a session, cleared on another film) | Yes, by group id, the ones that are not of a body part |
| Groups of the replay list | `UIReplayList#collapsedGroups`, by replay-group path | No | No: the path is of one film |

- **Format** (`track_folds` in the film layout preset): `{ "modifiers": { "<role>": true }, "groups": { "<group id>": true } }`, only the folded ones, and nothing at all when nothing is folded. A preset with no `track_folds` (the ones that exist, the default ones included) leaves every fold as it is.
- **Roles** (`ModifierFoldRoles`): the id of a modifier type (`bbs:shake`), with a suffix for a subgroup (`bbs:shake/masks`), or `folder/<name>` for a folder of the film. They are kept in `ValueEditorLayout#foldRoles` and `#trackGroupRoles` (persisted, sparse) and consulted by the timeline after the fold the user made on that track and before the default of the code (`isModifierTrackFolded(key, role, default)`), so a modifier added later in any film starts folded too.
- **Precedence (D-8):** when a preset is applied the explicit folds of the instances its roles reach are forgotten, and the groups of the replay editor take the preset's value; a fold made by hand afterwards is stored on that track and wins over the role.
- **Saving:** the roles come from the folds the user has made in the film on screen (instances mapped to their type through the film), on top of the roles the layout already had; when two modifiers of a type disagree the folded one wins.
- Limits: only what is folded is saved, so a type that is folded by default and was opened by hand comes back folded; the pose and texture sub-tracks of Overlay modifiers and the replay list are not reached; the subgroups of a modifier do not make the timeline rebuild by themselves (the rows do, through their fold in the timeline fingerprint), so a preset that only changes a subgroup shows when the timeline is rebuilt next.

## 7. Open points

1. **References by instance id.** Today only `runs_before` / `runs_after` point at another modifier by id. A new type that does so needs a hook (`IModifierType#remapReferences`) or the rename leaves it pointing at nothing. Decide in MP1 whether to add the hook now or document the rule.
2. **Companion tracks already folded by scope.** The setting `auto_fold_companion_groups` already folds the Masks / Limbs / Bindings groups by scope. Check, before MP5, whether the user's need ("closed but not hidden") is met by it; the fold state of the preset is still worth keeping for the rest of the tracks.
3. **Form ↔ film.** D-3 filters; whether MP5 promotes or leaves it to the user depends on how often a preset crosses.
4. **Keyframes in absolute ticks.** D-1 keeps the ticks as saved. A preset applied at another point of a film keeps the same ticks; offsetting them to the playhead is possible later.
5. **Collab.** The files are local like the other presets; an apply into a film goes through the usual lock and undo.
6. **Where each fold lives.** MP7 starts with a read-only pass that lists every place that keeps a fold in the film editor (the table above is what was found, not a complete audit) and says which are persisted across sessions.
7. **Folded by default or applied once.** Whether the roles of a layout preset become a standing default (new modifiers start folded) or are applied only to what is there when the preset is applied. The user's reason points to the standing default.

## 8. In-game checklist (when implemented)

- [ ] Save one modifier, a folder and a part of a folder; apply each in an empty stack: same look, same values, same keys.
- [ ] Apply the same preset twice: two independent copies, no shared keys, edits to one do not move the other.
- [ ] The tracks folded in the source come back folded, and the visible ones visible.
- [ ] A preset with a Variables modifier, a replay binding or a limb target applied where they are missing: red marks, no crash.
- [ ] Apply a form preset in a replay and in an animation state: the types that do not fit are listed.
- [ ] Undo applies and removes the whole preset in one step; a locked stack refuses.
- [ ] Save a film layout with some modifier groups and replay groups folded; apply it in another film: the same kinds of tracks are folded, the others are open.
