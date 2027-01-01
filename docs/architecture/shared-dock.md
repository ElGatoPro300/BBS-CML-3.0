# Shared dock / layout

Canonical layout for **dockable editors** (film first). Domain tree + one client applier/controller; no second splitter engine in dashboard overlays.

## Domain vs adapter

| Layer | Type | Role |
|-------|------|------|
| Domain | `settings.values.ui.EditorLayoutNode` | Splitter / panel / stack tree, ratios, `computeBounds`, persistence via `ValueEditorLayout` |
| Client | `ui.dock.EditorLayoutApplier` | Normalized cells → `UIElement` flex |
| Client | `ui.dock.FilmDockLayout` | Splitter handles, stack tabs, panel drag/drop, setup/update |
| Client | `ui.dock.DockLayoutHost` | Editor callbacks (panels map, lock, layout root, icons, resize) |
| Client | `DockStackInfo`, `DockStackCollector`, `DockStackTabs` | Stack leaf model + tab strip |

Film: `UIFilmPanel` implements `DockLayoutHost` and keeps film-specific glue (`ensureFilmLayoutPanels`, presets, main/edit visibility). Timeline/replays/gizmos are **not** part of this dock subsystem.

**Models:** `ModelDock` implements it for the two model editors, the one of the dashboard and the one over a form ([model-editor-tabs-blueprint.md](model-editor-tabs-blueprint.md)).

**Particles:** `UIParticleSchemePanel` implements `DockLayoutHost` and uses `FilmDockLayout` (same stack as film). Legacy `UIDockLayout` removed (shell hygiene Dock B).

## API (client)

```text
EditorLayoutApplier.apply(root, parent, panels)
EditorLayoutApplier.apply(root, parent, panels, topInsetPxByPanel)

FilmDockLayout.setup(resize)
FilmDockLayout.installDragHandles()
FilmDockLayout.cycleDockStackTab(offset)
```

## Rules of thumb

- Mutate layout with `EditorLayoutNode.copyWith*` + `ValueEditorLayout`; do not hand-edit widget XY for dock cells.
- New dockable editors should implement `DockLayoutHost` and reuse `FilmDockLayout` (or a thin sibling), not copy splitter math into the panel.
- Dashboard home/open-asset must **not** grow film-like docking privately.
- `UIFilmPanel` may still exceed ~800 LOC until a later film wave — do not treat remaining size as unfinished dock work.

## Merged Actors + Properties (film)

Opt-in setting `editor.merge_replay_properties` (default off). When on, `replayProps` is not a dock panel: `FilmDockRequiredPanels.ensure(..., merged, placement)` strips it from every layout (stored tree, preset, layout undo, reset) and `UIReplayPanelsMerged` hosts it under the `replaysList` panel (list on top, persisted divider). `PanelPlacement` remembers where Properties sat so turning the setting off puts it back. Details and phases: [`replay-panels-merge-blueprint.md`](replay-panels-merge-blueprint.md).

## Smoke

Film editor: unlock layout → drag splitters → drag panel to edge/center (split/stack) → cycle stack tabs → lock layout → preset reset.

Film editor, merged mode: toggle the setting live → list over properties with a draggable divider → toggle off → Properties returns to its previous spot (also with hidden panels, stacks, presets saved in the other mode).

Particle editor: same gestures against `ValueEditorLayout.PARTICLE` panels (general / emitter / particle / appearance / molang / preview). Layout undo (Ctrl+Alt+Z) and maximize (Ctrl+Space) use `FilmDockLayout` on film and particles.

**Shell hygiene (closed):** particles migrated off `UIDockLayout`; 2D placement gizmo peeled (`PlacementGizmo2DSnapEngine`, `UIPlacementGizmo2DContextMenu`); 3D handle geometry in `GizmoHandleLayout`. Historical commit notes: [`shell-hygiene-plan.md`](shell-hygiene-plan.md).

## Related

- Shell hygiene (closed): [`shell-hygiene-plan.md`](shell-hygiene-plan.md)
- Alignment plan Waves 6–7: [`ui-shell-alignment-plan.md`](ui-shell-alignment-plan.md)
- Code organization (unified dock): [`code-organization.md`](code-organization.md)
- Dashboard shell (non-dock layouts): [`dashboard-shell.md`](dashboard-shell.md)
