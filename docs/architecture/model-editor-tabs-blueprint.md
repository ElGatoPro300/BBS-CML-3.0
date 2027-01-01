# Tabs in the model editor of the forms — blueprint (MT1 to MT2)

> **Status:** approved (2026-12-31). MT1 ✅ and MT2 ✅ written, not checked in the game.

## Problem

There are two model editors. The one of the dashboard (`UIModelSettingsPanel`) has its pages in a dock with tabs. The one that opens over a form (`UIFormModelSettings`) had two fixed columns and two buttons, with little room for the model, and no geometry. Their pages were the same classes already.

## Approach

Both use the shared dock ([shared-dock.md](shared-dock.md)) through one class, and each editor only says where it goes and the ids its layouts are saved with.

| Class | Role |
|---|---|
| `ModelDock` | The panels of both editors, their two layouts (settings and geometry), the lock and the menu of the layout. It owns the geometry editor |
| `IModelSettingsHost` | What the pages, the dock and the geometry ask of the editor that holds them |
| `UIModelSettingsPanel` | The dashboard: `model.settings.tabs.v2` and `model.geometry.tabs.v3` |
| `UIFormModelSettings` | Over a form: `model.form.tabs.v2` and `model.form.geometry.v1`, under a bar with the model, the tools of the geometry, the layout and the save icon |
| `UISaveChangesOverlayPanel` | Save, discard or cancel; also the one of the textures |

**Kept from the editor over a form:** it covers the form editor, starts with its view, saves on close and with Ctrl+S, and has no documents nor menus of the dashboard.

## Phases

| Phase | What | Status |
|---|---|---|
| **MT1** | The tabs: General, Equipment and Animations next to the preview | ✅ written |
| **MT2** | The geometry as one more tab, with UV and Hierarchy | ✅ written |

## Rules of the geometry

- Its file is the one of every form with that model, so closing **asks first** (`FormEditorModelSettingsController#askClose`). Ctrl+S writes the geometry and the settings. What closes the form editor has to go through `askClose`.
- To discard also gives the bones their old names in the settings (`ModelBoneReferences`), which would point at bones that are not in the file.
- Each editor has sessions of its own. One with no changes is read again when something else wrote the file.
- What was saved is compared with the file as it is **read back**: the numbers come back as other types, and the second save was refused.
- The geometry is drawn in a space of its own, without the turn of the form.

## To check in the game (MT1)

- [ ] The three tabs, an undo and a save in each one; the armor is on the model only with Equipment in front.
- [ ] Layout: unlock, drag the splitter, split and stack panels, maximize (Ctrl+Space), undo of the layout (Ctrl+Alt+Z), reset. The icons of the form editor follow the preview.
- [ ] The layout is kept after closing, and the one of the dashboard does not change.
- [ ] The dashboard editor: tabs, the geometry and back, lock and reset of its layout.
- [ ] From a model block and from a film; with the first person page.

## To check in the game (MT2)

- [ ] Geometry tab over a form: UV and Hierarchy show, a cube moves with the gizmo and the clicks pick the right one, undo and redo.
- [ ] Ctrl+S twice with an edit in between; the form in the world changes.
- [ ] Close with changes from the icon, Escape and the close icon: save, discard and cancel. Discard after renaming a bone.
- [ ] A `.bbmodel`: it offers to make the native file, and to refuse goes back to General.
- [ ] Edit the same model in the dashboard and then over a form: the second one has the changes.
- [ ] First person hands: change to another item with geometry that is not saved.
- [ ] Textures: close one with changes (its dialog is the shared one).
