# Modifiers timeline — folders (groups of modifiers)

> **Status:** **Design signed off (2026-11-17).** One phase per request; mark each ✅ when it lands. **M1 ✅, M2 ✅, M3 ✅, M4 ✅ (series closed; in-game checklist pending).**
> **Related:** [modifiers-order-anchors-blueprint.md](modifiers-order-anchors-blueprint.md) (evaluation order, anchors, `moveVisual`, timeline undo),
> [modifiers-nested-body-part-tracks-blueprint.md](modifiers-nested-body-part-tracks-blueprint.md) (regions),
> [variables-timeline-blueprint.md](variables-timeline-blueprint.md) (groups of variables: the model, the drop zones, the drag line and the undo fix this port reuses).

---

## 1. Problem and goal

The variables timeline has folders of tracks that can be created, renamed, coloured, locked in place, dragged, deleted and undone, with a drop line indented like its container. The modifiers timeline has none: every row is a modifier (a `ModifierTrackGroup` with its inner tracks), plus region headers. Port the folders so modifiers can be organised the same way.

A folder in the modifiers timeline is **not only visual**: it is a contiguous stretch of the evaluation order, so moving a folder moves every modifier inside it (they run in a different order).

---

## 2. Terms

| Term | Meaning |
|------|---------|
| **Folder** | A named group of modifiers shown as a foldable row above its modifiers. One level only (no subfolders). |
| **Row** | For dragging, a modifier is one row (folded or not): its inner tracks (`enabled`, dope, companion tracks) always move with it. |
| **Stack** | The form stack (`Form#modifiers`), the context stack of the replay (film) or of an animation state, or the stack of a body-part region. |
| **Member** | A modifier whose `group` names the folder. |
| **Side** | Where a folder definition is stored: the form side or the film side. |

---

## 3. Decisions (signed off)

| # | Decision |
|---|----------|
| F1 | **Folders order the evaluation.** A folder is a contiguous stretch of the merged evaluation order; moving a folder moves all its members as one undo step. |
| F2 | **Mixed owners allowed.** A folder may hold form modifiers and film modifiers. Moving it re-anchors the film members and reorders the form stack for the form members, reusing the reorder logic of the order-anchors series (A1: ownership never changes). |
| F3 | **Body parts keep their own hierarchy.** Each region has its own folders, which only contain and see the modifiers of that region's stack. They are never mixed with the base form or the film. |
| F4 | **Membership is stored on each modifier:** `Modifier.group` (a name, written only when not empty), as `VariableTrack.group`. It works for form, film and region modifiers alike. |
| F5 | **A folder definition** (name, colour, lock, and an anchor when empty) is stored per side (form side / film side), joined by name. Where both sides define it, **the film side wins**. Editing a folder from the film writes only to the film; the form asset is never touched (to verify in M1: the replay form is a copy inside the film). |
| F6 | **Empty folders are allowed.** An empty folder stores an anchor like a context modifier does: `runsBefore` = instance id of the modifier right below it, `runsAfter` = the one right above it (fallback); if neither resolves it sits at the end. When it receives its first modifier the anchor is no longer used. |
| F7 | **Lock.** A folder has a padlock like a modifier. A locked folder cannot be dragged. Its members can still be dragged and reordered **inside** it; no modifier can be dropped into it or taken out of it while it is locked. |
| F8 | **Lock rules between modifiers stay.** A folder can always be moved whole, even with locked members, but it cannot land between two locked modifiers outside it (`ModifierLockRules`). |
| F9 | **Removing a folder** follows a setting in a new *Modifiers* group of options (as *Variables* has): default **removes the folder and its modifiers** (with a confirmation that counts them); off: the modifiers stay, outside any folder, in the same place. **Locked modifiers are removed too.** |
| F10 | **Contiguity.** A modifier dropped between two members of a folder becomes a member. A drop line that would split a folder (outside it, between two of its members) is not offered. |
| F11 | **No subfolders.** A modifier is in one folder or at the root. |
| F12 | **Drop line, zones and colour** as in the variables timeline: the line is indented as its container, the middle of a folder row means *into it* and the colour is the primary colour of the UI. A modifier is one row for the zones; "after an unfolded modifier" is drawn under its last inner track. |
| F13 | **Undo / redo:** every folder edit (create, rename, colour, lock, move, remove, membership) is one undo step and notifies the owner whose data holds both the modifiers and the definitions (as in the variables undo fix). |
| F14 | **UI strings** in the 22 languages in the same change, reviewed per language. |
| F15 | **Not in scope now:** folders in the modifiers panel of the form editor (a list, not the timeline), and the folders of a form following a rename into a film that uses the form. Kept as an optional later series (§8). |

---

## 4. Design

### 4.1 Domain (pure Java, zero UI)

- `Modifier.group` (`ValueString`, default `""`, sparse).
- A folder store per stack side (the owner adds it next to the stack, so it is saved and undone with it): a list of definitions `{name, colour, locked, runsBefore, runsAfter}` in order; sparse, absent when empty (old data loads as before).
- A pure *folder layout* over the merged evaluation order (`ModifierEvaluationOrder`): rows are folders and loose modifiers; the modifiers of a folder are contiguous; an empty folder is placed by its anchor. Same role as `VariableTracks.rootOrder()`.
- Positional edits like `VariableTracks.insertTrack` / `insertGroup`: *insert modifier into folder at gap*, *insert folder at gap of the root*. They rewrite the stacks and anchors through the existing move logic, as one undo step.
- The drop zones: reuse `VariableDropZones` as is (rows: loose modifier, folder, modifier in folder).

### 4.2 Adapter / UI

- Build the folder rows in the sheet builder through a **new small class** (`UIModifiersTimelineView` has 3277 lines and `ModifierKeyframeSheetBuilder` 1068: do not grow them).
- A folder header class like `VariableGroupHeader`; menu: *Add folder*, *Move to folder*, *Remove from folder*, rename, colour, lock, remove.
- Drag: `ModifierTrackHeaderChrome` / `ModifierTrackDragProcessor` get the zone finder and the overlay (`renderDragOverlay` already exists in `IKeyframeTrackHeaderChrome`).
- Settings: a `BBSSettings` option under `modifiers` for the removal behaviour.

### 4.3 Relationship to the variables series

Variables is the model: `group` on the item, definitions apart, order by slots, `insert*` by gap, zones by pure arithmetic, the overlay drawn after the rows, undo through the owner. Here the order of the folders comes from the evaluation order instead of slots.

---

## 5. Phases

One phase per request; each compiles (`./gradlew compileClientJava`), its checks pass, this blueprint is updated and the phase marked ✅, then **stop**. No commits by the agent.

| Phase | Reasoning | Scope | Verification |
|-------|-----------|-------|--------------|
| **M1** ✅ | **Very high** | Domain: `Modifier.group`, definitions per side, folder layout over the evaluation order, contiguity, anchors of empty folders, positional insert, move of a whole folder (form + film members), remove with or without its modifiers, lock rules (F7, F8); verify that the replay form is a copy. | New check (`tools/checks`), existing modifier checks, `compileClientJava`. |
| **M2** ✅ | **High** | View in the film timeline: folder rows in a new builder class, fold state, context menu (add, move, remove from, rename, colour, lock, remove), the regions with their own folders. | Compile; in game. |
| **M3** ✅ | **High** | Drag: zone finder, line with indent, outline *into*, primary colour; drop of modifiers and folders; locked folders. | Compile; check of the zones with modifier rows; in game. |
| **M4** ✅ | **Medium** | *Modifiers* option for the removal behaviour, confirmation, strings ×22, undo review. | `organize_lang.py --parity`, placeholders; in game. |

---

## 6. Edge cases to cover in M1

- A film modifier anchored (`runsBefore`) to a form modifier that moves into a folder or out of it.
- A folder with form and film members when the form modifier is deleted or reordered from the form side.
- Two sides defining the same folder name with different colour or lock (film wins).
- A member whose folder definition does not exist (shown as a folder with the default look, as variables do).
- An empty folder whose anchor no longer resolves (goes to the end).
- Region stacks: a folder of a region never gets a modifier of another stack.
- Instance ids that exist on both stacks (existing skip rule).

---

## 7. Verification checklist (in game, by the last phase)

Create a folder; add a form and a film modifier to it; fold it; drag it above and below other modifiers and check the playback order changed with it; lock it and try to drag it, to drop in, to take out, to drag a member inside; undo / redo each; remove it with the option on and off; the same inside a body-part region; reload the film.

---

## 8. Optional / future

- Folders in the modifiers panel of the form editor, with the same organisation (its own drop line in `UIModifierList`).
- The folders of a form following a rename or a reorder into the films that use the form (today an edit in the film never changes the form, and the reverse is not planned).
- Subfolders (together with the same in variables).

---

## 9. Phase notes

### M1 implementation notes ✅

- **Verified:** `Replay.form` is a `ValueForm` inside the replay's own data, so the form of a replay is a copy inside the film. An edit made from the film may write both sides of the replay (its context side and the form copy) and never touches the form asset. F5 is refined: **edits are written on every side that has the folder; a new folder is written on the film side** (the form side when there is no context stack, as in a region or the form editor).
- **Data:** `Modifier.group` (`group`, written only when not empty). `ModifierFolders` (new, `modifiers/folders`) holds the definitions `{name, color, locked, runsBefore, runsAfter}` of one side; it is registered next to the stack by `Form` (`modifier_folders`, form side; regions are forms too), `Replay` and `AnimationState` (`context_modifier_folders`, film side), written only when not empty and cleared on load when the key is absent (as the variables groups). Old data loads as before.
- **Rows:** `ModifierFolderLayout.rows(order, folders)` turns the evaluation order into rows (folder header, loose modifier, modifier in a folder). A folder sits where its first modifier is and gathers the rest after it; an empty folder is placed before the modifier its `runsBefore` names, else after the one `runsAfter` names, else at the end.
- **Edits:** `ModifierFolderEditor` (create, create with a modifier, rename, colour, lock, remove with or without its modifiers, `moveModifier(modifier, folder, gap)`, `moveFolder(name, gap)`; gaps as in the variables timeline). Each edit builds the rows it wants and `ModifierOrderWriter` writes them: the form stack is reordered, the film modifiers are re-anchored to the form modifiers around them (as the drag does) and the context stack is reordered, so no modifier changes owner. New `ModifierStack.reorder(order)` reorders a stack as one change without the lock rules; the editor applies them: F7 (a locked folder does not move and takes or gives no modifier, its members can be reordered inside), F8 (a folder moves whole, also with locked members, but not between two locked modifiers outside it), and `ModifierLockRules` for a single modifier. Removing a folder removes locked modifiers too; the caller can pass its own remover (M2 passes the one that also cleans keyframes).
- **Undo:** each public edit is bracketed by `preNotify` / `postNotify` of the `root` the caller gives (the owner whose data holds the stacks and the folders: the replay, or the form of a region), so it is one undo step. The check runs with no root; the undo itself is checked in game in M2.
- **Checks:** new `tools/check_modifier_folders.py` (`ModifierFoldersCheck`: rows, empty folders and anchors, moves with form and film members, owners unchanged, lock rules, rename / colour / both sides, remove with and without modifiers, regions, sparse data). `check_modifier_stack_gate`, `check_modifier_type_contract` and the variables checks pass; `compileClientJava` passes. `check_color_modifiers` fails with "the Limb scope is for the effects, not the mask" with or without these changes (existing, not from M1); `check_java_fixture` and `check_model_fog_textures` need arguments / PIL.
- **Not covered yet:** anything visible (M2), the drop zones over modifier rows (M3), the settings and strings (M4). `UnknownModifier` rows get the same `group` handling as any modifier.


### M2 implementation notes ✅

- **Reused from the variables series:** the shape of the actions (prompt for a name, confirm for a removal, the usual colour picker, one write = one undo step, the strings *Rename group*, *Change color*, *Move to group*, *Remove from group*, the name prompt and the taken-name error). The colour picker is now shared: `UIMouseColorPicker` (new, `ui/framework/elements/input/color`), and `VariableTrackActions` uses it instead of its own copy.
- **Rows:** `ModifierFolderHeader` is a foldable group (like `ModifierRegionGroup`) that holds the `ModifierTrackGroup` of its members; `ModifierFolderArranger` turns what the sheet builder made into loose groups and folder headers from `ModifierFolderEditor.rows()`, and does the same inside each nested region with the region's own editor and folders. Regions stay where the builder put them (after `regionSlot` modifiers), outside the folders. `UIKeyframeGroup` got an optional `icon` (drawn left of the fold arrow): a locked folder shows the padlock.
- **Hosts:** `ModifierTimelineHost.getContextFolders()` (film replay: `Replay.contextFolders`; animation state: `AnimationState.contextFolders`; the Clip workspace has none, so it has no folders). `ModifierFolderEditors` builds the editor of the film (form stack + context stack, the form copy's folders and the film's) or of a region. Every write runs inside `host.editForm` and rebuilds the timeline, as a reorder does.
- **Menu:** right click on a folder row: rename, colour, lock / unlock, remove (with the modifiers; a confirmation when it has any). On a modifier: move to a folder, move to a new folder, remove from its folder. Empty area: *Add modifier group*. *Move up* / *Move down* now go through `ModifierFolderEditor.moveStep` (new, with `removeFromFolder`; one row inside the container, a whole folder at the root); the old reorder stays as the fallback when the host has no folders. Removing a folder uses the timeline's own removal of a modifier (its keys; a nested one is promoted when keyed).
- **Strings:** 6 keys `bbs.ui.forms.editors.modifiers.folder.*` (`add`, `add_with`, `lock`, `unlock`, `remove`, `remove_message`) in the 22 languages, using each language's existing word for *group* and *modifier*; placeholders checked. Languages without a native reviewer (th, ur, fa, he, az, hu, vi) are to be read by a speaker.
- **Fold state:** kept in the editor layout under `folder/<region prefix>/<name>` (`ModifiersConstants.modifierFolderFoldKey`), like the regions: shared by every film that uses the same folder name, not film data.
- **Limits, by design until M3:** the drag handle of a modifier still reorders by visual index (`moveVisual`); with folders its heights are flattened so it keeps working, but it does not know folders (a drop can hop over a folder or land inside the stretch of one and the layout heals it). M3 replaces it with the zones and the line. The panel of a modifier and the list in the form editor do not show folders (later series).
- **Limit:** a timeline with no modifier shows no folders (the sheets are not built when the track model is empty), so an empty folder made then appears with the first modifier.
- Checks: `check_modifier_folders` (now also `moveStep` and `removeFromFolder`), `check_modifier_stack_gate`, `check_modifier_type_contract`, variables checks pass; `compileClientJava` passes. **Not checked in game** (the view, the menu, fold, undo, regions).


### M3 implementation notes ✅

- **Reused from the variables series:** `VariableDropZones` as is (the zones: upper / lower half of a row, three zones over a folder, the mouse x under the last row of an open folder, a folder never goes into a folder) and the line drawn after every row in the primary colour. The drawing is now shared: `UIDropZoneOverlay` (new, `ui/framework/elements/input/keyframes`), used by `VariableTrackHeaderChrome` (its own copy is gone) and by the modifiers chrome. The drop is the same idea as `insertTrack` / `insertGroup`: `ModifierFolderEditor.moveModifier(modifier, container, gap)` and `moveFolder(name, gap)`.
- **Drag:** `ModifierFolderDrag` (new, client) starts on the handle of a modifier group or of a folder header, finds the zone under the mouse on every move, and on release writes it inside `host.editForm` (one undo step). A modifier is one row with all its inner tracks (the whole expanded block is the row, so the upper half is "before" and the lower half "after"). The places of the rows come from the dope sheet's geometry (`measureElementHeight`, the same walk as the draw), the order of the rows from `ModifierFolderEditor.rows()`; a modifier with no group (no channels) or folded away is a row with no height so the gaps still match the editor's.
- **Regions:** a modifier or a folder of a nested region is dragged only inside its region (its own editor and rows); the line is shifted one level. Region headers are not drop targets.
- **Locks:** a locked modifier or a locked folder does not show a handle / start a drag; the editor refuses the rest (a locked folder takes and gives no modifiers; a folder cannot land between two locked modifiers outside it). A folder header with a handle also gets room for its padlock (`trailingWidth`).
- **Chrome:** `ModifierTrackHeaderChrome` uses the new drag whenever the host has folders; the old index-based drag stays as the path of the Clip workspace (no folders). A drop outside the timeline drops nothing. The mouse counts as indented from 28 px right of the left edge (as in variables).
- **Check:** `ModifierFoldersCheck` now has the reported cases of the variables series for modifiers (two empty folders: above the first, between them, under the last, into one) and the owners never change; the zones are those of `check_variables_drop`. Compile passes. **Not checked in game**: the drag handle of folders, the line in the film, regions, locked folders, undo / redo of a drag, the 28 px threshold.


### M4 implementation notes ✅ (series closed)

- **Setting:** `BBSSettings.modifiersRemoveFolderDeletesModifiers` (`remove_folder_deletes_modifiers`, default on) in the existing *Modifiers* category, as the *Variables* one. On: removing a folder removes its modifiers too (locked ones as well), asking first when it has any (a count). Off: the modifiers stay where they are, outside any folder, with no confirmation. `ModifierFolderActions.remove` reads it; the domain does not.
- **Strings:** 2 keys (`bbs.config.modifiers.remove_folder_deletes_modifiers` and its `-comment`) in the 22 languages; the words for *group* and *modifier* are each language's own. The category title already existed. Not reviewed by native speakers: th, ur, fa, he, az, hu, vi.
- **Undo:** every edit (create, rename, colour, lock, move, remove, membership) runs inside `host.editForm`, as the reorder does, so the film undo sees the folders and the stacks of the replay (and the form copy) as one step; the domain edits themselves notify nothing. To check in game: undo and redo of a drag, a folder move with form and film members, a rename, a colour (several steps while the picker moves, as in variables), a removal with and without modifiers, and the same in a region.
- **Series checklist (in game):** the one of section 7 plus the setting page, the confirmation text with a count, and the language switch of the new texts.

### Change after testing: *Move to group* is a submenu

- The menu of a modifier no longer has one *Move to group: name* entry per folder. It has one entry, *Move to group* (key `bbs.ui.forms.editors.modifiers.folder.move_to`, 22 languages), that opens a cascading submenu (`UISubmenuAction`, the one the creator menus use) listing the other folders of the container, each as an entry with its name, its colour bar and its gradient (`ColorfulContextAction`; the automatic colour of a folder is `ModifierFolderHeader.colorOf`). *Move to a new group* and *Remove from group* stay as they were. The submenu needs a cascading root list: `ModifierFolderActions.cascadeRoot` uses the one the manager has or sets a new `UIDropdownList` at the mouse. Not checked in game (look of the root menu, the cascade, a long list).

### Fixes after testing: the submenu of *Move to group*

- **Stayed open:** `UISubmenuAction` opened its submenu on hover and nothing closed it when the mouse left. It now closes when the mouse is neither over its row nor inside the submenu chain (`UIDropdownList.isInsideChain` is public for that). This also applies to the other menus that use `UISubmenuAction` (the creator menus), which had the same behaviour.
- **Margin:** the folder names started 22 px from the left edge (room for an icon the rows do not have). `ContextAction.withoutIcon()` (new, opt-in) draws no icon and starts the label at 8 px (the colour bar and gradient are unchanged) and the row is 12 px narrower; the folder entries use it. Other menus are unchanged. Not checked in game.

### Detail: folder icon

- The folder row shows a folder icon left of the fold arrow (`UIKeyframeGroup.icon`) and, when locked, the padlock as `UIKeyframeGroup.badge` next to it; the room for them is part of `trailingWidth` of the folder header. The variables timeline got the same icon and the hierarchy line (see its blueprint). Not checked in game.

### Series: folders in the modifiers list of the form editor (E1-E4) ✅

Done after the film series, as the optional item of section 8 (decisions of the developer: **E3** the Add button adds at the end of the stack, outside any folder; **E4** selecting a folder empties the inspector and Remove deletes the folder as the *Modifiers* option says; **E5** the fold is kept apart from the film's). Nothing a form edits here reaches a film: a replay uses its own copy of the form (F5), so a rename here does not rename there. The editor is `ModifierFolderEditor(form.modifiers, null, form.modifierFolders, null, null)`, as for a region. No new strings (the ones of the timeline are reused). Not documented as a signed-off blueprint; this is the record of what was built.

- **E1, rows:** `UIModifierList` is now a list of `ModifierListRow` (a folder header or a modifier, with `folder`, `definition`, `collapsed`, `members`, `last`), built from `ModifierFolderEditor.rows()`. A header has the colour bar and gradient, the name, and at the right the padlock, a folder icon and the fold arrow; the modifiers of a folder are indented with a hierarchy line. The fold key is `folder/form/<name>` (`ModifiersConstants.modifierFolderFoldKey("form", name)`), so it does not fold the film's. The panel works in modifiers, not rows: `getSelectedModifier`, `getSelectedStackIndex`, `pickModifier` (by stack index or by modifier), `getSelectedFolder`, and `setSource(stack, folders)` (`setStack` keeps a list with no folders, as the hidden list of the timeline view). Selecting a header selects no modifier. A form with folders but no modifiers shows the list.
- **E2, menu and Remove:** right click on the list: on a folder rename, colour, lock / unlock, remove; on a modifier *Move to group* (the cascading submenu), *Move to a new group*, *Remove from group*; always *Add modifier group*. `ModifierFolderActions` is public for this (`fillFolder(menu, editor, name, color, locked)`, `removeFolder(editor, name)`). The Remove button deletes the selected folder: with `modifiersRemoveFolderDeletesModifiers` on it removes the modifiers too (locked ones as well, as the Remove button does: promoted into the contexts when keyed) after a confirmation with a count; off, they stay outside any folder.
- **E3, drag:** `.sorting()` / `handleSwap` are gone. A press on a row that moves 4 px becomes a drag (not on the scrollbar; not for a locked modifier or folder); the place is found with `VariableDropZones` over the rows of the list, drawn with `UIDropZoneOverlay`, and written on release with `moveModifier` / `moveFolder` (the lock rules apply). A header folds on release when there was no drag.
- **E4, review:** every folder edit (menu or drag) is its own undo step (`markUndoUnmergeable` before the write, the same hook the form editor already wires); after an edit the selected modifier or folder stays selected; the list scrolls by itself while a row is dragged near its top or bottom edge (the list shows six rows).
- **Fixes after testing:** the list no longer jumps to the top when a folder is selected (`refreshFromStack` keeps the scroll; a new stack starts at the top), and a bar under the list resizes it (3 to 30 rows; the height is kept while the game runs, not saved).
- **Open:** folders have no eye and no hover padlock button (the padlock is only set from the menu; a folder has no mute of its own). Not checked in game beyond the developer's own testing.

### Series: eye and padlock of folders (G1 domain and runtime ✅)

Decisions of the developer: the folder gets an eye (its modifiers stop being applied while it is off; their own eye is kept) and a padlock button; the *Lock group* entry of the menu goes; the children's eyes show at about 50 % while the folder's eye is off, the children's padlocks do not change; it is for the **film editor** only (the form editor's list has no eye / padlock logic for modifiers, so none for folders there); the hover icon of a track uses the primary colour of the UI. Phases: G1 domain and runtime, G2 the film timeline UI, (the list of the form editor is left out).

- **Data:** `ModifierFolders.Folder.muted` (key `muted`, written only when true).
- **Runtime:** `Modifier.isMuted()` is the eye of the modifier or the one of its folder (`ModifierFolderMute.inMutedFolder`, found from the modifier: its stack and the owner of the stack, a form, a replay or an animation state; a replay also looks at its form copy, the film side first). All 15 reads of `muted.get()` in the playback (`array`, `color`, `glint`, `outline`, `outlinegeometry`, `overlay`, `runtime`, `step`, `trail`, `shake`, `variables`, `CopyAdapters`) now read `isMuted()`; the UI still reads the modifier's own `muted` for its own button.
- **Edit:** `ModifierFolderEditor.setMuted(name, muted)` writes the folder on both sides when the host has both (a modifier of the form only sees the folders of its form).
- **Check:** `check_modifier_folders` (`checkMute`: eye of a folder mutes form and film modifiers and no others, their own eye is kept and comes back, both sides written, a modifier taken out is applied again, a form on its own, save and load, no key when on). The check registers `BBSSettings` and uses an `AnimationState` as the owner of the context stack (a `Replay` needs Minecraft classes the check does not have). Not checked in game: each modifier type under a muted folder.

#### G2 the film timeline UI ✅

- **Buttons:** a folder header has an eye and a padlock on hover, as a modifier does (`ModifierTrackHeaderChrome`: `extraButtons`, `extraButtonIcon`, `extraButtonActive`, `onExtraButton` for `ModifierFolderHeader`); they write `setMuted` / `setLocked` through `host.editForm` (one undo step) and rebuild the timeline. When on, the eye-off and the padlock show at the right, left of the folder icon, without hover (the old `badge` lock of the header is gone; `ModifierFolderHeader.muted` is new).
- **Dimmed eyes:** `IKeyframeTrackHeaderChrome.extraButtonDimmed` (new, default false): the eye of a modifier in a folder whose eye is off is drawn at half strength, in its button and in the state icon at the right; the padlock of a child is unchanged. The eye of the child still works and keeps its own state.
- **Menu:** the timeline menu of a folder has no lock entry any more (`ModifierFolderActions.fillFolder` has a `withLock` flag; the list of the form editor passes true, since it has no padlock button there).
- **Primary colour:** the dope sheet draws the active (selected) icon of a row's buttons in the primary colour of the UI instead of the fixed blue (`UIKeyframeDopeSheet`), for every timeline that has such buttons.
- **Left out by decision:** the list of the form editor has no eye or padlock button for folders or modifiers. Not checked in game: the buttons and their hover, the icons at the right with a long name, a muted folder with each type of modifier, undo / redo of the eye and the padlock, a region.
