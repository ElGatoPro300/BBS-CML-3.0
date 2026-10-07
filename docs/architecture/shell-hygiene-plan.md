# Shell hygiene plan (dock unify + gizmo peels)

Short, temporary roadmap to close the **critical** organization inconsistencies left after the UI/film shell alignment waves and recent feature landings. Target: **4–5 commits**. Delete or archive this doc when the track closes.

**Not in scope:** `UIFormEditor` / keyframes / dope sheet peels, texture browser, relocating action types out of `src/main` Minecraft adapters, FPS / pass-pipeline executor.

---

## Why this track exists

| Inconsistency | Evidence |
|---------------|----------|
| Dual dock engines | **Resolved in Dock A/B:** particles on `FilmDockLayout`; `UIDockLayout` removed |
| Placement gizmo 2D god-file | `UIPlacementGizmo2D` ~1051 LOC; peel landed in `2da394a` then **reverted** in `17b999f` |
| 3D `Gizmo` size | ~1000+ LOC after overhaul |

Canonical dock is already documented in [`shared-dock.md`](shared-dock.md): **`FilmDockLayout` + `DockLayoutHost`**, not `UIDockLayout`.

---

## Rules note (i18n)

Mandatory **full multi-language parity** was dropped from FEATURE-RULES / `AGENTS.md`. UI strings still require `IKey` / `UIKeys` (typically keyed off `en_us`); other locales are **human contributor** work, not a per-PR DoD for agents. `tools/organize_lang.py --parity` remains available as an optional helper.

---

## Commit sequence

| # | Title | Intent | DoD |
|---|--------|--------|-----|
| **1** | Hygiene | `shared-dock.md` notes + this plan; drop mandatory lang-parity from rules | Docs/rules only |
| **2** | Dock A | `UIParticleSchemePanel` → `FilmDockLayout` + `DockLayoutHost` | Particle editor: lock / reset / presets / split / stack behave |
| **3** | Dock B | Delete `UIDockLayout` (+ orphan `ILayoutSource` if unused) | Grep clean; film + particles smoke |
| **4** | Gizmo 2D peel | Re-land SnapEngine + ContextMenu collaborators (shape of `2da394a`) | Overlay image/video/subtitle: drag, resize, snap, context menu, 75% fit |
| **5** | Gizmo 3D peel (min) | Extract **one** collaborator from `Gizmo.java` | Film/form gizmo drag/rotate/scale smoke |

### Direction (locked)

1. **Dock:** migrate particles → **`FilmDockLayout` (canonical)**; **delete `UIDockLayout`**. Do not reverse.
2. **Gizmo 2D:** prefer the previous peel shape; treat the revert as a regression risk (likely overlay/image-clip interaction) — smoke before calling the commit done.
3. **Commit 5:** minimal 3D gizmo peel (one collaborator), not docs-only.

### API gap (Dock A)

`UIDockLayout` exposes **maximize-under-cursor**, **layout undo stack**, and **frameless preview gutters** that `FilmDockLayout` does not. Film never used those on the shared dock path.

**Dock A choice:** migrate to `FilmDockLayout` with **lock / reset / presets / stack-tab cycle** parity (same as film). Maximize + layout-undo keybinds are **dropped or no-op** for particles unless time allows a small `ui.dock` collaborator port in the same commit. Frameless preview becomes normal dock chrome (acceptable visual delta).

Do not reintroduce a second engine to keep maximize.

---

## Commit 1 — Hygiene (detail)

**Touch:**

- `.cursor/rules/FEATURE-RULES-*.mdc`, `.agents/rules/feature-rules-*.md`, `AGENTS.md` — language count
- [`shared-dock.md`](shared-dock.md) — particles currently on `UIDockLayout`; target = shared dock; link here
- [`docs/architecture/README.md`](README.md) — index this plan
- This file

**No Java.**

---

## Commit 2 — Dock A (detail)

**Problem:** `UIParticleSchemePanel` owns `UIDockLayout` + `ILayoutSource` and registers panels via `addPanel(...)`.

**Approach:**

- Implement `DockLayoutHost` on the particle panel (or a thin host nested type), mirroring film’s wiring pattern without copying film-only glue (`ensureFilmLayoutPanels`, etc.).
- Construct `FilmDockLayout`, register the same logical panels (`general`, `emitter`, `particle`, `appearance`, `molang`, `preview`) into the host’s panel map.
- Keep `ValueEditorLayout.PARTICLE` as persistence key.
- Preserve icon-bar lock / reset / presets behavior.

**Risks:** API mismatch (`UIDockLayout` is a `UIElement`; `FilmDockLayout` is a controller). Expect layout parent / chrome differences — fix in this commit, not by forking splitters.

**Files (expected):** `UIParticleSchemePanel.java`, possibly small helpers under `ui.dock` if film-only assumptions block reuse; **no** new private dock engine.

---

## Commit 3 — Dock B (detail)

- Remove `ui.framework.elements.layout.UIDockLayout`.
- Remove `ILayoutSource` if nothing else references it.
- Grep for `UIDockLayout` / `ILayoutSource`.
- Update `shared-dock.md` smoke to include particles; mark dual-engine debt closed.

---

## Commit 4 — Gizmo 2D peel (detail)

**Baseline (updated post-merge):** HEAD after `07ab07c` hit-test fix + dock merge — **not** a blind re-apply of `2da394a`.

`2da394a` originally introduced:

- `PlacementGizmo2DSnapEngine`
- `UIPlacementGizmo2DContextMenu`
- thinned `UIPlacementGizmo2D`

**Revert:** `17b999f` (reason undocumented; suspect overlay/image-clip edit path).

**Remote fix to preserve:** `07ab07c` — top-most / layer hit-test, Alt+cycle overlapping, overlapping submenu, placeable `getIdentifier` / `getLayer` / `getRenderOrder`.

**Approach:** same modular boundaries as `2da394a`, peeled from the **current** monolith:

- Snap math → `PlacementGizmo2DSnapEngine`
- Cascading menus (incl. overlapping pick) → `UIPlacementGizmo2DContextMenu`
- Hit-test / selection / drag / render chrome stay on `UIPlacementGizmo2D` (orchestrator)

Keep `IPlaceable2D`, `ImageOverlayPlaceable`, `SubtitlePlaceable`, viewport clamp, 75% fit. Smoke **image / video / subtitle** + overlapping Alt+cycle after peel. If a bug appears, fix in-tree — do not leave a half-peel.

**Target:** orchestrator well under ~800 LOC soft limit (prefer ≤500–600 after peel with hit-test kept in-file).

---

## Commit 5 — Gizmo 3D (minimal peel)

Extract **one** clear collaborator from `mchorse.bbs_mod.ui.utils.Gizmo` (e.g. drag math, axis hit-test, or render chrome — pick the largest cohesive private block). Leave deeper gizmo rewrite for a later track.

**Landed:** `GizmoHandleLayout` — axis/plane/scale handle geometry + rotation ring layout (`collectHandles` / `collectRings`) shared by visual and stencil passes. Existing peels: `GizmoRings`, `GizmoPie`, `GizmoSize`.

**DoD:** existing film/form 3D gizmo interactions unchanged in smoke.

---

## Explicitly deferred

- Full `Gizmo` rewrite / plane-intersection TODOs
- Keyframe graph / dope sheet / `UIFormEditor` / `UITextureBrowser` peels
- Treating `actions/*` Minecraft types in `src/main` as a Domain violation to fix now (adapter island)
- Renaming `FilmDockLayout` → neutral `EditorDockLayout` (optional later rename; behavior first)

---

## Verification (per Java commit)

- [ ] `./gradlew compileClientJava` (or `runClient` smoke for UI commits)
- [ ] `python tools/organize_imports.py` on touched Java
- [ ] FEATURE-RULES size heuristics: no new god-file; peels reduce LOC

---

## Status

| Commit | Status |
|--------|--------|
| 1 Hygiene | Done (docs/rules; lang parity no longer mandatory) |
| 2 Dock A | Done (particles → `FilmDockLayout`) |
| 2b Dock UX | Done (`FilmDockLayout`: maximize + layout undo; keys on film + particles) |
| 3 Dock B | Done (`UIDockLayout` + `ILayoutSource` deleted) |
| 4 Gizmo 2D | Done (SnapEngine + ContextMenu; hit-test stays on orchestrator) |
| 5 Gizmo 3D min | Done (`GizmoHandleLayout`) |

**Track closed (2026-10-05).** Summary lives in `shared-dock.md` (dock) and this file (historical commit notes). README planning table entry marked closed.
