# Timeline and viewport toolbars — blueprint

> **Status:** **TB1 ✅, TB2 ✅, TB3 ✅, TB4 ✅, TB5 ✅, TB6 ✅, TB7 ✅, TB8 ✅, TB9 ✅, TB10 ✅, TB11 ✅.** All phases implemented; in-game verification pending. Phases **TB1–TB11**, one per request. Decisions of section 3 signed off.
> Roadmap: Block **K** of [cml2-to-cml3-port-roadmap.md](../plans/cml2-to-cml3-port-roadmap.md).
> Related: [shared-dock.md](shared-dock.md), [film-shell.md](film-shell.md), [form-gizmo-toolbar-port-plan.md](../plans/form-gizmo-toolbar-port-plan.md).

## 1. Problem

2.2 puts a toolbar on the camera, action and replay timelines, with menus, interaction modes (preview, then click to confirm) and a dockable position; its viewport icon strip can be reordered and hidden. 3.0 has none of the timeline toolbar and a fixed viewport strip.

3.0 also has timelines 2.2 never had (modifiers, variables). They should get the same keyframe toolbar, as should the embedded keyframe views.

## 2. What 2.2 does (functional reference only)

### 2.1 Sections

| Timeline | Sections |
|---|---|
| Camera / action clips | Replay, Add, Edit, Select, Transform, History |
| Replays | Replay, Add, Edit, Select, Keyframes, Tracks, Actor, History |
| Embedded keyframe editor | As Replays, without Actor; Tracks keeps only edit / exit track |

- **Replay:** play, frame next / previous, jump, restart actions; clip navigation (camera and replays); looping submenu (clip timelines only, because `[` and `]` are keyframe previous / next).
- **Clips Add:** add at cursor / tick / on top, clip type groups, from player recording and microphone (camera).
- **Clips Edit:** copy, cut, paste, presets, maximize, split, shift, shift duration, enable, convert and reorganize (camera), remove.
- **Clips Select / Transform:** deselect, select before / after; fade in / out.
- **Keyframes Add:** insert (column or single track, at playhead or cursor), duplicate (cursor / playhead), presets.
- **Keyframes Edit:** copy, cut, paste (cursor / playhead), maximize, round, remove.
- **Keyframes Select:** all, left, right, same (all tracks / this track), previous, next, column.
- **Keyframes:** toggle and set interpolation, scale time, stack, spread, adjust values.
- **Tracks:** rename, filter, animation to keyframes, pose to limbs, edit track, exit track.
- **Actor:** add replay at a viewport point, move replay to a viewport point.

The Screen Node graph toolbar is out of scope (excluded by the roadmap).

### 2.2 Interaction modes

A mode shows a hint and a preview; left click confirms; Escape or right click cancels; only one is active.

1. Insert keyframe (column / single track, cursor / playhead)
2. Duplicate keyframes
3. Paste keyframes
4. Select same value (all tracks / one track)
5. Select previous / next when nothing is selected
6. Pick a track (rename, edit track, pose actions)
7. Place a clip
8. Place a loop marker
9. Pick a point in the viewport

Stack and scale time are existing modes that also show a hint when started from the menu.

### 2.3 Settings and persistence

- One setting, `timeline_toolbar.enabled`, with a warning when disabling: some actions only exist in the menus. Shortcuts keep working.
- Dock per panel (top, bottom, left, right), changed by dragging a handle; saved, part of layout presets, reset with the layout.
- Viewport strip: order and hidden set (`hide_overlays`, `onion_skin`, `toggle_shaders`, `playback`, `restore_blocks`, `teleport`, `flight`, `control`, `perspective`, `record_replay`, `record_video`, `render_queue`).

## 3. Decisions

| # | Decision | State |
|---|---|---|
| D1 | The logic of 2.2 (layout, menus, modes, maths) is **ported and refactored**, not reinvented. The big files (`TimelineToolbar`, `ToolbarMenu`, `TimelineToolbarWiring`, each over 1100 lines) are split on the way, never copied whole. | Signed off |
| D2 | An item is declared **with** its action and enabled condition. No lookup by label or shortcut afterwards. | Signed off |
| D3 | All modes implement one interface and one controller holds the active one. No pairwise cancel calls. | Signed off |
| D4 | Keyframe sections are built from a `UIKeyframes`, so every timeline reuses them; a host only adds its own items. | Signed off |
| D5 | Modifiers and variables timelines show Replay, Add, Edit, Select, Keyframes, History. Add also offers add modifier / folder, or add variable. No Actor, filter or pose items. | Signed off |
| D6 | Docks: one for replays (shared by embedded views, as 2.2), one for modifiers, one for variables, one per clip timeline. | Signed off |
| D7 | The animation state editor gets the keyframe toolbar too, with its own dock. | Signed off |
| D8 | Render queue button waits for Block H. | Signed off |
| D9 | Rename track and pose to limbs close the series (TB11); until then their toolbar items are left out. | Signed off |

## 4. State in 3.0

- Every target timeline is built on `UIKeyframeEditor` / `UIKeyframes`: `UIReplaysEditor`, clip editors through `UIClips#embedView`, `UIEnvelope`, `UIPovVisualClip`, `UIModifiersTimelineView`, `UIVariablesTimelinePanel`, `UIAnimationStateEditor`. The small curve editor of the Trail (`UITransitionCurvePanel`) gets no toolbar.
- Clip operations are already in `ClipTimelineActions`; keyframe operations in `KeyframesOperations`, `KeyframesContextAndKeys`, `KeyframesInputController` (duplicate and column select are mouse gestures today).
- Reusable: `UIIconToolbarOrderEditor`, `IIconToolbarValue`, the track pick visuals of the modifiers (`ModifierTrackPickVisuals`).
- Missing: `KEYFRAMES_DUPLICATE` and `KEYFRAMES_INSERT_INDIVIDUAL` key combos; the toolbar strings.
- **Pose to limbs** already exists: `UIReplaysEditorUtils#posesToLimbTracks`, offered by `ReplayKeyframeContextAndBg`. It only lacks a toolbar item.
- **Rename track** (Block N) does not exist for replay tracks. Modifiers (`ModifierTimelineContextActions#renameModifier`, `ModifierFolderActions`) and variables (`VariableTrackActions#rename`) already ask for names, and folders also take a colour.

## 5. Design

Each class below takes its behaviour and code from its 2.2 counterpart, reorganised to the 3.0 standards.

**Domain (`src/main`).** `TimelineToolbarDock` (enum), `ValueTimelineToolbarDocks`, `ValueViewportToolbar`, setting `timeline_toolbar.enabled`. Pure dock maths (content rectangle for a dock, nearest dock while dragging).

**Client, package `ui/film/toolbar`.**

| Class | Role |
|---|---|
| `ToolbarItem`, `ToolbarSection` | Declaration: label, icon, shortcut, action, enabled, disabled reason, children |
| `UITimelineToolbar` | Section buttons, overflow scrolling, labels collapsing to icons |
| `UIToolbarMenu` | Popup and submenus, dismiss by distance |
| `TimelineToolbarHost` | Mounts a toolbar around a content element, applies the dock |
| `TimelineToolbarDockDrag` | Drag handle and drop zones |
| `sections/*` | `ReplaySections`, `HistorySection`, `KeyframeSections`, `ClipSections`, `ActorSection` |
| `modes/*` | `TimelineInteraction` (interface), controller, one class per mode |

Contracts (names may change during the phase):

```java
public interface TimelineInteraction
{
    public IKey getHint();

    public void renderPreview(UIContext context);

    /** True when the click confirmed the mode, which then ends. */
    public boolean confirm(UIContext context);
}
```

`KeyframeSections.build(UIKeyframes keyframes, KeyframeToolbarOptions options)` returns the sections; the options say which host extras exist.

Where an action lives today inside a context menu lambda, move it to a method of the operations class so the menu, the key and the toolbar call the same code.

## 6. Phases

Each phase compiles, runs `tools/organize_imports.py`, adds its strings in the 22 languages (`tools/organize_lang.py --parity`) and ends with a commit message. In-game testing is done by the developer.

| Phase | Content | Done when | Difficulty |
|---|---|---|---|
| **TB1** ✅ | Dock enum, values, setting, warning on disable, pure dock maths with a check script | Values save and load; maths checked | Low |
| **TB2** ✅ | Items, sections, bar, menus, host; mounted on the replay timeline with Replay and History | Menus work on all four docks (set by value) | High |
| **TB3** ✅ | `KeyframeSections` (Add, Edit, Select, Keyframes, Tracks) with the actions that need no mode; missing key combos | Replay timeline covered without modes | Medium |
| **TB4** ✅ | Mount on embedded clip views, envelope, POV clips, modifiers, variables, animation states | Every timeline of section 4 has its sections | Medium |
| **TB5** ✅ | Clip sections for camera and action timelines, swapped with the embedded view | Clip toolbar complete without modes | Medium |
| **TB6** ✅ | Mode interface and controller; insert, duplicate, paste | Preview, confirm, cancel | High |
| **TB7** ✅ | Select same, previous / next, pick track, place clip, loop marker, hints for stack and scale time | All timeline modes | High |
| **TB8** ✅ | Actor section and viewport point mode | Add and move a replay from the viewport | Medium |
| **TB9** ✅ | Dock drag, layout presets, layout reset | Position kept across restarts and presets | Medium |
| **TB10** ✅ | Configurable viewport strip: order, hide, horizontal preference, hide overlays, restore blocks | Editable from settings and from the strip | Medium |
| **TB11** ✅ | Rename track (name and colour, saved per replay, from 2.2 `UIRenameSheetOverlayPanel` and the custom titles of `Replay`) and pose to limbs; toolbar item, context menu entry and track pick | Names and colours survive a reload; both work from toolbar and menu | Medium |

Difficulty is the effort of porting and adapting existing code: **Low** mechanical; **Medium** several known places to connect; **High** large 2.2 files to split, or input handling shared by every timeline.

## 7. Risks

- The toolbar covers part of the timeline: pointer events over it and its menus must not reach clips or keyframes behind (2.2 needed a dedicated pointer block).
- Embedded views are swapped often; the bar must drop the active mode on every swap.
- Modifier and variable timelines already put icons over the label column; check each dock against that header.
- Escape must cancel the mode before it closes anything else.
- Modifier timelines keep side data in step through `UIKeyframes` listeners; toolbar actions must go through the same operations so those fire.

## 8. Still to verify

- Whether the 3.0 pose to limbs matches 2.2 `convertToLimbs`, and whether the animation state editor needs it too (TB11).
- How rename should relate to the dialogs of modifiers and variables: share one name and colour prompt if it fits (TB11).

- How 2.2 lays out menus, overflow and tooltips (only skimmed so far; read at TB2).
- What "hide overlays" and "restore blocks" do in 2.2 (read at TB10).
- Which clip actions of section 2.1 have no 3.0 method (read at TB5).

## 9. Phase notes

**TB1.** `TimelineToolbarDock` and `TimelineToolbarLayout` (bar, content and drop edge, pure) in `ui/film/toolbar` of `src/main`; `ValueTimelineToolbarDocks`; setting `timeline_toolbar.enabled` with its category and warning; check `tools/check_timeline_toolbar.py`. 2.2 ships the warning text but no code shows it: 3.0 shows it when the setting is turned off, and closing the dialog without OK keeps the toolbars. The setting does nothing visible until TB2. Layout presets and reset stay in TB9; `ValueViewportToolbar` in TB10.

**TB2.** `ToolbarItem`, `ToolbarSection`, `UITimelineToolbar`, `UIToolbarMenu`, `TimelineToolbarHost`, `sections/ReplaySections` and `HistorySection` in `src/client` `ui/film/toolbar`; popup placement joined `TimelineToolbarLayout`. Mounted on `UIReplaysEditor`, so the POV timeline has it too, with the same dock. Key bindings and toolbar share `FilmTransportActions` and `UIFilmController#restartActions`.

Differences from 2.2:
- The host reads the dock and the setting every frame, so there is no counterpart of `TimelineToolbarDockSync`.
- Submenus are children of their menu; closing a root menu is deferred one frame.
- Instead of a pointer block checked by every timeline, the host parks the pointer while it is over a menu (risk 1 of section 7).
- Menus scroll vertically only, and use the surfaces and tooltips of 3.0.
- The drag handle stays in TB9. Until then the dock is only changed by editing the saved value.

**TB3.** `KeyframeActions` (keyframes package, `UIKeyframes#getActions`) holds what needs no pointer; key bindings and toolbar share it. `sections/KeyframeSections` builds Add, Edit, Select, Keyframes and Tracks from a supplier of the editor; the replay timeline adds insert at the playhead (`UIFilmController#insertFrame`, the same as its key) and the track filter.

Left for the mode phases, because 2.2 runs them as modes:
- **TB6:** insert at cursor and on a single track, duplicate, paste, and the two mouse key combos (`KEYFRAMES_DUPLICATE`, `KEYFRAMES_INSERT_INDIVIDUAL`), moved there from TB3.
- **TB7:** select same value, previous / next with nothing selected (disabled until then), scale time, stack, edit track.
- **TB11:** rename track, pose to limbs. Animation to keyframes needs the track pick of TB7.

For TB4: `UIKeyframes#getTick` is the pointer, only the film editors return the playhead.

**TB4.** `sections/TimelineSections` says which sections each timeline has. Mounted on `UIClipsPanel` (embedded editors of camera and action clips, envelopes and POV clips; dock of the replay timeline), `UIModifiersTimelinePanel`, `UIVariablesTimelinePanel` (`mountToolbar`, called by `FilmWorkspace`) and `UIAnimationStateEditor` (one bar for its three views, with the undo of the form editor and no Replay section).

- The clip panel bar only shows over an embedded keyframe editor; TB5 gives the clip timeline its own sections.
- `UIClips` asks its delegate, not its parent, for its panel: it now sits inside the content of the toolbar.
- Modifiers and variables have no Tracks section (D5), so exit track stays in their context menu.

**TB5.** `sections/ClipSections`: Replay (with the looping submenu), Add, Edit, Select, Transform and History for camera and action timelines; `UIClipsPanel` swaps them with the keyframe sections of an embedded editor, and the dock follows (camera, action or replay).

- Add by type, from a recording and microphone put the clip at the playhead (the recorder asks as before). **TB7** turns them into the clip placement mode and brings back "add at cursor" and "add at tick", which need it.
- Loop markers are set at the playhead; the marker mode is TB7.
- Clip types of 3.0 are grouped like 2.2; types in no group go to Extras (camera) or Other (action).
- Lock is a row 2.2 does not have.

**TB6.** `modes/`: `TimelineInteraction` (the contract of section 5), `TimelineInteractionController` (one per `UIKeyframes#getInteractions`), `KeyframeModes` (entry points) and the insert, column and placement modes; duplicate and paste are the same mode with another source. The hint is the card of the modifier track pick.

- Insert submenu: single track at the playhead or the cursor; the replay timeline adds the column ones (at the playhead it records, as its key; at the cursor it keys the current value of the position and rotation tracks, `ReplayKeyframes#insertInterpolated`, or of the pose bones).
- Duplicate submenu and, in Edit, Paste submenu. Several tracks "on the timeline" are placed at once, as in 2.2.
- A left click confirms, Escape or a right click cancels, middle button still pans; entering, stacking, scaling, editing a track or closing an embedded editor drops the mode.
- The Alt+click ghosts now come from the same placement as the modes.
- `Ctrl + LMB` and `Alt + LMB` are shown on their rows (`ToolbarItem#clickShortcut`) but are not `KeyCombo`s: they are mouse gestures nothing could rebind, and 2.2 defines them without registering them.
- Column insert at the cursor is disabled in categories without tracks to interpolate, with no reason text: the 2.2 one speaks of another editor.

**TB7.** Modes: select same value (all tracks or one), previous / next with nothing selected, pick a track (edit track, animation to keyframes), place a clip, add at cursor / tick, loop markers. Scale time and stack are rows of the Keyframes menu that show a hint.

- `UIClips` has its own `TimelineInteractionController`; its modes take clicks on the layers only, so the ruler still moves the playhead.
- Adding by type, from a recording and microphone places the clip with a click, which replaces the "at the playhead" of TB5.
- A scaling started from the menu measures from the last selected keyframe, and a right click gives up (2.2 measures from wherever the menu was).
- The loop keys still set the marker at the playhead at once.
- A keyframe mode is dropped when the rows are rebuilt, so it can't act on another actor or tab (limit left by TB6).

**TB8.** Actor section on the replay timeline (not on the POV one): add a replay or move the selected one by clicking the viewport (`ReplayActorSection`, `ViewportPointInteraction`). `UIFilmPreview` has its own controller; the ray is the one of the right click menu of the viewport (`ReplayViewportInput#traceWorld`), so Shift snaps to the block. A click on the sky keeps the mode. The rows are disabled, with the reason, while flying or without a visible viewport.

**TB9.** `TimelineToolbarDockDrag`: handle at the end of the bar, drop zones on the four edges while dragging, release to dock, Escape to give up. The film toolbars follow the layout lock of the film editor (unlocked by default since the series closed; locking greys the handle out); the animation state editor has no lock. Layout presets carry `timeline_toolbar_docks` (older ones leave the docks alone) and the layout reset docks every bar at the bottom.

**TB10.** `ValueViewportToolbar` (`editor.viewport_toolbar`), `FilmViewportStrip`, order editor in the settings and in an overlay (right click on the bare transport bar, or on the hide button). Default order is the one of 2.2, without the render queue (D8).

- Hide overlays: 2.2 hides the audio waveform and the actor name drawn over the viewport, which 3.0 does not have; here it hides the guides (thirds, center lines, crosshair), saved in `editor.film_overlay_visible`. Its menu hides the buttons and the gizmo bar, or the camera preview.
- Restore blocks: new `ActionState.RESTORE`, `ActionManager#restoreDamage` for the playbacks and the editor session.
- No horizontal preference: 2.2 has none for this strip, only for the gizmo bar.
- Playback by key and toolbar no longer clicks the strip button, which can now be hidden.
- Buttons addons add to the strip stay after the configured ones.

**TB11.** Rename track (name and color per replay, `ValueTrackTitles` / `ValueTrackColors`, saved under the 2.2 ids so its films keep them) and pose to limbs, in `ReplayTrackActions`, from the context menu and from the Tracks menu with a track pick.

- Only what was changed in the dialog is stored; an empty name gives the track back its own name and color (2.2 has no way to reset the color).
- The names are applied after the track filters, which keep going by the original ones.
- Pose to limbs is the 3.0 one that already existed; the animation state editor does not get it.
- Rename keeps its own dialog; those of modifiers and variables were left as they are.
