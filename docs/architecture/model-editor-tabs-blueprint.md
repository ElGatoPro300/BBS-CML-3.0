# Tabs in the model editor of the forms — blueprint (MT1 to MT2)

> **Status:** approved (2026-12-31). MT1 ✅ written, not checked in the game. MT2 is next.

## Problem

There are two model editors. The one of the dashboard (`UIModelSettingsPanel`) has its pages in a dock with tabs. The one that opens over a form (`UIFormModelSettings`) had two fixed columns and two buttons, with little room for the model, and no geometry. Their pages were the same classes already.

## Approach

Both use the shared dock ([shared-dock.md](shared-dock.md)). What their docks have in common is in one class, and each editor only says which panels it has and where.

| Class | Role |
|---|---|
| `ModelDock` (new) | The saved layout, the lock, the names and icons of the panels, the menu of the layout |
| `ModelSettingsDock` | The one of the dashboard: the settings and the geometry |
| `FormModelDock` (new) | The one over a form, with a layout of its own (`model.form.tabs.v1`) |
| `UIFormModelSettings` | Bar with the model, the layout and the save icon; below it, the dock |

**Kept from the editor over a form:** it covers the form editor, starts with its view, saves on close and with Ctrl+S, and has no documents nor menus of the dashboard.

## Phases

| Phase | What | Status |
|---|---|---|
| **MT1** | The tabs: General, Equipment and Animations next to the preview | ✅ written |
| **MT2** | The geometry as one more tab, with UV and Hierarchy. `UIModelGeometryEditor` asks a host and not the panel of the dashboard. Closing with geometry that is not saved **asks first**: its file is the one of every form with that model | planned |

## To check in the game (MT1)

- [ ] The three tabs, an undo and a save in each one; the armor is on the model only with Equipment in front.
- [ ] Layout: unlock, drag the splitter, split and stack panels, maximize (Ctrl+Space), undo of the layout (Ctrl+Alt+Z), reset. The icons of the form editor follow the preview.
- [ ] The layout is kept after closing, and the one of the dashboard does not change.
- [ ] The dashboard editor: tabs, the geometry and back, lock and reset of its layout.
- [ ] From a model block and from a film; with the first person page.
