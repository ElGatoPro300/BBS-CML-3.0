# Dashboard / CML UI shell — alignment plan (post-`9d8dabc`)

> **Purpose:** Plan how to bring the recent dashboard / main CML UI work (notably commit `9d8dabc6` — *refactor: implement main CML UI and it's core*) into compliance with BBS CML 3.0 engineering rules, without freezing product UX that already landed.
>
> **Not in scope of this doc:** Implementing the extractions (that happens in follow-up PRs under FEATURE-RULES Phase 0–4). This file is the **roadmap + DoD** for that alignment work.

**Normative references (must obey):**

| Doc | Role |
|-----|------|
| `.cursor/rules/FEATURE-RULES-PROTOCOL.mdc` | Plan before code; no invented scope |
| `.cursor/rules/FEATURE-RULES-ARCHITECTURE.mdc` | Domain/Adapter, LOC limits, no static mutable state, IKey/Value |
| [`code-organization.md`](code-organization.md) | Orchestrators, unified dock, processors |
| [`bbs-3.0-bootstrap-plan.md`](bbs-3.0-bootstrap-plan.md) | Phases A–D; this work sits primarily in **Phase A** (shell), with small Domain spillover |

**Related review baseline:** Architecture review of `9d8dabc` (dashboard god-files, film-private layout, static globals, UI-coupled recent projects).

---

## 1. Goal

Keep the **visible UX** of the new shell (menu bar, home/selection, open-asset/folder overlays, chrome styling) while restructuring so that:

1. New/edited classes stay within ~600–800 LOC (methods ~150).
2. Panels **orchestrate**; layout/list/CRUD/render live in collaborators.
3. There is **one** shared docking/layout approach for editors (film first, then dashboard where applicable) — no permanent second layout engine.
4. Domain trail / folder IO stay engine-agnostic; UI only adapts.
5. No new `public static` mutable render/UI caches; localization stays on `IKey` / `UIKeys`.

**Non-goals for this alignment track:**

- Full film editor decomposition of `UIFilmPanel` (~2k LOC) in one go (tracked as a later wave).
- Phase D FPS work (Iris/passes profiling) — only opportunistic wins from less UI duplication.
- Populating `PROJECT-STRUCTURE` feature entries unless the developer explicitly asks after a wave lands.

---

## 2. Current gap summary

| Area | Status after `9d8dabc` | Target |
|------|------------------------|--------|
| `UISelectionScreen` (~1.6k LOC) | God-file: home + CRUD + mosaic + banner + render | Orchestrator + collaborators ≤800 each |
| `UIOpenAssetOverlayPanel` (~1.5k LOC) | God-file: layout + IO + mosaic + drag + render | Same |
| Shared list/overlay chrome | Duplicated across open / select-folder / selection | One shared listing chrome package |
| Unified dock | Film-only `EditorLayoutNode` + inline film splitter UI; dashboard uses ad-hoc flex | **Done (W6–7):** `EditorLayoutApplier` + `FilmDockLayout`; film hosts via `DockLayoutHost` |
| Static mutable state | `Cursors`, `Banners`, `UIHomeBackground` scratch | **Done (W5):** menu-owned cursor; explicit banner load; painter scratch |
| `RecentProjects` / `ContentType` | UI-coupled trail | **Done (W4):** `ProjectTrail` in `src/main`; client resolves via `ContentType` |
| Localization | Mostly `UIKeys` | Fix remaining `IKey.raw` product strings |
| `UIFilmPanel` | Pre-existing monolith; lightly wired | Separate later wave (see §5) |

---

## 3. Alignment waves (recommended order)

Do **not** merge “largest file first.” Prefer dependency order so each wave has a clear DoD and can ship without waiting for film rewrite.

```mermaid
graph TD
    W0["Wave 0: Guardrails & inventory"] --> W1["Wave 1: Split UISelectionScreen"]
    W0 --> W2["Wave 2: Split UIOpenAssetOverlayPanel"]
    W1 --> W3["Wave 3: Shared listing chrome"]
    W2 --> W3
    W3 --> W4["Wave 4: Domain trail + ContentType"]
    W0 --> W5["Wave 5: Kill static mutable UI state"]
    W3 --> W6["Wave 6: Shared dock foundation"]
    W6 --> W7["Wave 7: Film mounts shared dock"]
    W4 --> W8["Wave 8: Docs optional"]
    W5 --> W8
    W7 --> W8
```

### Wave 0 — Guardrails & inventory (docs / checklist only)

- Freeze “no new LOC into the two god-files except bugfixes” until Waves 1–2 land (or require extraction in the same PR).
- List duplicated methods across `UISelectionScreen`, `UIOpenAssetOverlayPanel`, `UISelectFolderOverlayPanel` (search/fade/mosaic/list background).
- Confirm which classes are already good extractions to **reuse** (`UIWindowOverlayPanel`, `UIAssetTile`, `UIDataPathList`, `ScrollFade`, `GridResizer`, `UIHomeBackground`).

**DoD:** Written inventory (can live as a short section in the PR description for Wave 1); no behavior change required.

### Wave 1 — Split `UISelectionScreen`

**Target shape:**

| Class / package (names illustrative) | Responsibility |
|--------------------------------------|----------------|
| `UISelectionScreen` | Orchestrator: visibility, mode, wiring |
| `*SelectionActions` / controller | New / dupe / rename / delete / clipboard |
| `*RecentProjectsPanel` or listing widget | Recent row UI only |
| `*SelectionMosaicView` / list view | Grid/list presentation |
| `*SelectionBannerHost` | Banner placement; uses `Banners` API |
| Keep `UIHomeBackground` as renderer | Called, not inlined |

**Rules:** No second tab/splitter engine. Prefer existing flex + shared chrome from Wave 3 if Wave 3 is partially ready; otherwise extract locally then merge into Wave 3.

**DoD:**

- [ ] `UISelectionScreen` ≤ ~800 LOC (prefer much thinner).
- [ ] No method ≫ ~150 LOC without justification.
- [ ] Behavior parity with current home (CRUD, recent, search, mosaic/list).
- [ ] All user-facing strings via `UIKeys`.
- [ ] Smoke: open dashboard home, create/rename/delete, open film from recent.

### Wave 2 — Split `UIOpenAssetOverlayPanel`

**Target shape:**

| Piece | Responsibility |
|-------|----------------|
| Overlay orchestrator | Source switching, open/cancel, high-level layout mount |
| Source adapters | Repo vs assets listing (keep IO behind small types; prefer `FolderManager` where paths are files) |
| Path / crumb / search chrome | Shared with Wave 3 when possible |
| Mosaic + name list | Presentation only |
| Drag-drop controller | Move/rename interactions |

**DoD:** Same size/parity/IKey/smoke pattern as Wave 1 (open model/audio, rename, move, delete, mosaic toggle).

### Wave 3 — Shared listing / overlay chrome

Extract **one** package used by open-asset, select-folder, and selection home where visuals match:

- List background / scroll fade / search field chrome / mosaic vs list toggle patterns.
- Prefer extending `UIWindowOverlayPanel`, `ScrollFade`, `UIDataPathList`, `UIAssetTile` over new parallel widgets.

**DoD:**

- [ ] Call sites migrated (no “utils as decoration”).
- [ ] Duplicated `renderSearch` / `renderFade` / mosaic scaffolding removed from the three consumers.
- [ ] Visual parity check on all three surfaces.

### Wave 4 — Domain trail & content routing

- Move recent-project persistence API to `src/main` (string content-type id + asset id; `Value` / settings backed).
- Keep `ContentType` UI factory on client as **adapter** mapping id → panel opener; domain must not import `UIDashboard`.
- `RecentProjects` ceases to be a UI-only utility that pulls Minecraft/dashboard types into the trail core.

**Landed shape (Wave 4):**

| Piece | Location |
|-------|----------|
| Trail API | `mchorse.bbs_mod.projects.ProjectTrail` (`src/main`) — `Entry(typeId, id)` |
| Persistence | unchanged `BBSSettings.recentProjects` (`typeId:assetId` CSV) |
| UI routing | client `ContentType.getType(typeId)` + `get(UIDashboard)` |

#### Porting note (BBS CML 2.2 → 3.0)

`mchorse.bbs_mod.ui.utils.RecentProjects` was **removed**. Code or patches from 2.2 that still import it will not compile.

| 2.2 / pre-Wave-4 | 3.0 |
|------------------|-----|
| `RecentProjects` | `mchorse.bbs_mod.projects.ProjectTrail` |
| `Entry(ContentType, id)` | `Entry(String typeId, String id)` |
| `add(type, id)` etc. | `add(type.getId(), id)` etc. at the UI boundary |
| `get()` yields `ContentType` | resolve with `ContentType.getType(entry.typeId())` (skip nulls) |

Do not reintroduce a client `RecentProjects` facade when porting; call `ProjectTrail` and resolve types at the edge.

**DoD:**

- [ ] Domain module: zero `net.minecraft.*` / UI imports.
- [ ] Menu “Open recent” still works.
- [ ] Trail survives restart via existing settings/`Value` path.

### Wave 5 — Eliminate static mutable UI/render state

| Current | Direction |
|---------|-----------|
| `Cursors.current` + handle map | Instance or window-scoped cursor service; no cross-screen static “current” if avoidable |
| `Banners.ready` / `started` | Explicit loader owned by dashboard/home lifecycle; immutable snapshot published to UI |
| `UIHomeBackground.GRID_ALPHA` static scratch | Instance buffer or thread-local/pass-local array |

**Landed shape (Wave 5):**

| Piece | Change |
|-------|--------|
| `Cursors` | `HANDLES` stay process-wide; `apply(cursor, applied)` — applied state on `UIBaseMenu.appliedCursor` |
| `Banners` | `ensureLoaded()` from `UISelectionScreen` ctor; `ready` remains volatile snapshot; no lazy start in `get()` |
| Aurora grid | `AuroraSurfacePainter` instance field `gridAlpha` (via package painter singleton for static call sites) |

**DoD:** No new/remaining `public static` **mutable** fields in these types for render/UI cache; behavior unchanged.

### Wave 6 — Shared dock / layout foundation

- Promote `EditorLayoutNode` (or a successor interface) into the **canonical** layout model for dockable editors.
- Add a thin **client adapter** that applies node trees to flex/widgets (film first consumer).
- Dashboard remains free to use simpler full-bleed layouts, but **must not** grow a second splitter/tab engine for film-like docking.

**Landed shape (Wave 6):**

| Layer | Type | Role |
|-------|------|------|
| Domain | `EditorLayoutNode` (`settings.values.ui`) | Canonical tree: splitter / panel / stack, ratios, `computeBounds`, persistence via `ValueEditorLayout` |
| Client adapter | `mchorse.bbs_mod.ui.dock.EditorLayoutApplier` | Applies normalized cells → `UIElement` flex under a parent; optional top insets for stack tabs |
| Film (incremental) | `UIFilmPanel` | Mounts panel bounds through the applier; splitter handles / drop zones / stack-tab widgets remain in film until Wave 7 |

**Public adapter API:**

```text
EditorLayoutApplier.apply(root, parent, panels)
EditorLayoutApplier.apply(root, parent, panels, topInsetPxByPanel)
EditorLayoutApplier.applyCells(parent, panels, cells, topInsetPxByPanel)
```

**DoD:**

- [x] Documented API: domain node tree + one client applier.
- [x] Incremental film mount via applier (panel bounds) without regressing layout chrome.
- [x] No new private splitter implementation in dashboard overlays.

### Wave 7 — Film mounts shared dock (follow-up)

- Peel splitter handle / drop-zone / stack-tab application out of `UIFilmPanel` into dock adapter + small collaborators.
- `UIFilmPanel` becomes orchestrator (preview, transport, selection wiring) — may still be large; set a **step budget** (e.g. remove layout geometry first, then replay chrome).

**Landed shape (Wave 7):**

| Piece | Location |
|-------|----------|
| Host contract | `ui.dock.DockLayoutHost` |
| Stack model | `DockStackInfo`, `DockStackCollector` |
| Stack tabs | `DockStackTabs` |
| Layout controller | `FilmDockLayout` (splitters, drag/drop, bounds via `EditorLayoutApplier`) |
| Film glue | `UIFilmPanel` implements host; keeps `ensureFilmLayoutPanels`, presets, editor visibility |

**Note:** `UIFilmPanel` remains large (~1.5k LOC) — full film decomposition is out of scope. Layout geometry / splitter drag are no longer inline.

**DoD (minimum for “aligned” film layout):**

- [x] Layout geometry / splitter drag not inline in `UIFilmPanel` (delegated to `FilmDockLayout`).
- [x] Class still may exceed 800 LOC until a later film wave — called out above.

### Wave 8 — Documentation (on request only)

When the developer asks:

- Add `PROJECT-STRUCTURE` paragraphs + deep-dives for: dashboard shell, shared dock, asset browser, home/selection.
- Update this plan’s “Status” section (see §7).

**Landed (Wave 8):**

| Map entry | Deep-dive |
|-----------|-----------|
| Dashboard shell | [`dashboard-shell.md`](dashboard-shell.md) |
| Home / selection | [`home-selection.md`](home-selection.md) |
| Asset browser | [`asset-browser.md`](asset-browser.md) |
| Shared dock | [`shared-dock.md`](shared-dock.md) |

Also mirrored in `.cursor/rules/PROJECT-STRUCTURE.mdc` and `.agents/rules/project-structure.md`.
---

## 4. Per-wave Definition of Done (common)

Every alignment PR must also satisfy FEATURE-RULES / bootstrap DoD where applicable:

- [ ] Phase 0–2 completed for non-trivial PRs (Impact + Blueprint + questions) unless developer skips planning for a trivial fix.
- [ ] Domain/Adapter respected for any logic moved to `src/main`.
- [ ] No god-file paste from 2.2; extractions have migrated call sites.
- [ ] `./gradlew runClient` smoke for touched surfaces.
- [ ] No gradle config edits.

---

## 5. Explicitly deferred

| Item | Why deferred |
|------|----------------|
| Full `UIFilmPanel` decomposition (timeline, replays, gizmos) | Separate Phase A/C track; don’t block dashboard alignment |
| Iris/render pass FPS project | Phase D |
| Copying 2.2 deep-dives wholesale into 3.0 | Spec stays in 2.2 until subsystems are reimplemented cleanly |
| Auto-porting alignment commits to MC version forks | Only when developer asks |

---

## 6. Suggested PR slicing

| PR | Wave | Notes |
|----|------|-------|
| PR-A | 0 + start 1 | Inventory + first selection extraction (actions or mosaic) |
| PR-B | finish 1 | Selection orchestrator thin |
| PR-C | 2 | Open-asset split |
| PR-D | 3 | Shared chrome migration |
| PR-E | 4 + 5 | Domain trail + static cleanup (can split if large) |
| PR-F | 6 | Dock foundation |
| PR-G | 7 | Film mounts dock (incremental OK) |

Keep each PR reviewable; prefer behavior-preserving refactors over mixed feature work.

---

## 7. Status

| Wave | Status |
|------|--------|
| 0 Inventory | Done (with Waves 1–3) |
| 1 SelectionScreen split | Done |
| 2 OpenAsset split | Done |
| 3 Shared chrome | Done |
| 4 Domain trail | Done (`ProjectTrail`; `ui.utils.RecentProjects` removed — see Wave 4 porting note) |
| 5 Static mutable cleanup | Done (Cursors on UIBaseMenu; Banners.ensureLoaded; AuroraSurfacePainter) |
| 6 Shared dock foundation | Done (`EditorLayoutApplier`; film panel bounds via applier) |
| 7 Film mounts dock | Done (`FilmDockLayout`; UIFilmPanel still large — layout chrome extracted) |
| 8 Docs (on request) | Done (feature map + deep-dives for shell / home / asset browser / dock) |

Update this table when waves merge.

---

## 8. Agent / contributor workflow for this track

When the developer asks to “align the dashboard UI with 3.0 rules” or to execute a wave:

1. Read this file + [`code-organization.md`](code-organization.md) + FEATURE-RULES Part 1–2.
2. Confirm **which wave** is in scope; do not start Wave 7 while Wave 1–2 are untouched unless explicitly ordered.
3. Run Phase 0–2 (Impact / Blueprint / questions) before coding.
4. Prefer extending existing extractions from `9d8dabc` over new parallel helpers.
5. Do **not** add `PROJECT-STRUCTURE` feature entries unless asked.

---

## Related

- Bootstrap roadmap: [`bbs-3.0-bootstrap-plan.md`](bbs-3.0-bootstrap-plan.md)
- Structure patterns: [`code-organization.md`](code-organization.md)
- Index: [`README.md`](README.md)
- Next track (film orchestrator): [`film-shell-alignment-plan.md`](film-shell-alignment-plan.md)
- Commit under review: `9d8dabc6f0cc10047e888848a287fffadcddcf1b`
