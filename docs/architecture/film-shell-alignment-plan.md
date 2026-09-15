# Film editor shell — alignment plan (`UIFilmPanel`)

> **Purpose:** Plan how to bring `UIFilmPanel` (and its immediate film-shell collaborators) into compliance with BBS CML 3.0 orchestrator / LOC / Domain–Adapter rules, **after** the dashboard UI shell alignment track ([`ui-shell-alignment-plan.md`](ui-shell-alignment-plan.md) Waves 0–8).
>
> **Not in scope of this doc:** Implementing the extractions (follow-up PRs under FEATURE-RULES Phase 0–4). This file is the **roadmap + DoD** for that film-shell work.

**Normative references:** FEATURE-RULES Part 1–2, [`code-organization.md`](code-organization.md), [`bbs-3.0-bootstrap-plan.md`](bbs-3.0-bootstrap-plan.md) (Phase A film shell + Phase C feature boundaries), [`shared-dock.md`](shared-dock.md).

**Prerequisite:** Shared dock already extracted (`EditorLayoutNode`, `EditorLayoutApplier`, `FilmDockLayout`, `DockLayoutHost`). Do **not** re-open dock geometry in this track unless a film wave discovers a real dock bug.

---

## 1. Goal

Keep **film UX and math** (preview, transport, camera/replay/action editors, recording, flight, undo) while restructuring so that:

1. `UIFilmPanel` becomes a true **orchestrator** (wire + visibility + high-level lifecycle), target **≤ ~800 LOC** (soft; prefer thinner).
2. Layout stays on `ui.dock`; film-specific dock glue (`ensureFilmLayoutPanels`, presets, main/edit visibility) is isolated and thin.
3. Heavy logic stays in zero-UI processors / existing collaborators (`UIFilmController`, `UIFilmRecorder`, `UIReplaysEditor`, `UIClipsPanel`, undo handler) — finished extractions, no parallel god-files.
4. Domain film/replay/clip models remain free of new UI imports; adapters own MC/render.

**Non-goals for this track:**

- Full rewrite of every clip panel / replay list (~84 files under `ui/film/`).
- Phase D Iris/FPS project (only opportunistic wins).
- Dashboard shell rework (already aligned).
- Populating `PROJECT-STRUCTURE` film deep-dive until the developer asks after waves land.

---

## 2. Current gap summary

| Area | Status after shell Waves 0–8 | Target |
|------|------------------------------|--------|
| Dock geometry / splitters / drag | Extracted to `FilmDockLayout` | Keep; only thin host glue in film |
| `UIFilmPanel` size | ~1.5k LOC | Orchestrator ≤ ~800 |
| Preview size / export sizing | Inline (`applyPreviewSizeToBBS`, etc.) | Small collaborator or preview-owned helper |
| Lifecycle open/close/appear + flight | Inline in panel | Lifecycle / flight collaborator |
| Icon bar + panel switching + timeline viewport capture | Inline | Shell chrome / editor-mode collaborator |
| Context menu + film CRUD helpers | Inline | Actions / menu collaborator |
| Render tick / world render / updateLogic | Large methods on panel | Thin delegates into controller/preview |
| `UIFilmController` / replays / clips | Already partially extracted | Reuse; finish call sites; no second monolith |
| Localization | Mostly `UIKeys` | Fix any remaining product `IKey.raw` if found |

---

## 3. Alignment waves (recommended order)

Prefer dependency order: peel **leaf chrome** first, then lifecycle, then remaining glue. Do not start deep replay/clip refactors until the panel is an orchestrator.

```mermaid
graph TD
    F0["F0: Inventory & freeze"] --> F1["F1: Preview / export sizing"]
    F0 --> F2["F2: Icon bar & editor mode"]
    F1 --> F3["F3: Lifecycle & flight"]
    F2 --> F3
    F3 --> F4["F4: Menus, film CRUD helpers, keybind wiring"]
    F4 --> F5["F5: Tick / render orchestration"]
    F5 --> F6["F6: Orchestrator thin + optional docs"]
    F5 --> F7["F7 deferred track"]
    F7 --> F7a["F7a: Replays"]
    F7 --> F7b["F7b: Clips"]
    F7 --> F7c["F7c: Actor/onion"]
    F7 --> F7d["F7d: Iris"]
```

### Wave F0 — Guardrails & inventory (docs / checklist only)

- Freeze “no new feature logic into `UIFilmPanel` except bugfixes” until F1–F5 land (or require extraction in the same PR).
- Inventory method clusters (preview sizing, lifecycle, icon bar, menus, tick/render, dock host glue).
- List collaborators already good to **reuse** (`UIFilmPreview`, `UIFilmRecorder`, `UIFilmController`, `UIClipsPanel`, `UIReplaysEditor`, `UIFilmUndoHandler`, `FilmDockLayout`).

**DoD:** Written inventory (PR description or short note); no behavior change required.

#### F0 inventory (landed with F1)

| Cluster | Approx. methods / glue | Extraction wave |
|---------|------------------------|-----------------|
| Preview / export sizing | `applyExportSizeToBBS`, `restorePreviewSize`, `applyPreviewSizeToBBS`; callers in panel resize/dock, `UIFilmPreview`, `UIFilmRecorder`, `UIDashboard` | **F1 → `FilmPreviewSizing`** |
| Icon bar & editor mode | `showPanel`, `getPanelIndex`, `captureTimelineViewport`, `applyTimelineViewport`, panel list / icon registration in ctor | **F2 → `FilmEditorModeController`** (chrome + cycle; menu body deferred) |
| Lifecycle & flight | `open` / `close` / `appear` / `disappear`, `toggleFlight` / `setFlight`, `persistFlightFov`, `notifyServer`, `disableContext` | **F3 → `FilmLifecycleController`** (`updateLogic` flight / `entered` deferred to F5) |
| Menus / film CRUD helpers | `fillFilmContextMenu`, `dupeData` / `dupeCurrentFilmTo` / `createDuplicateFilm`, rename/delete film helpers, bulky keybinds in ctor | **F4 → `FilmShellActions` + `FilmKeybindRegistrar`** |
| Tick / render | `update`, `updateLogic`, `render`, `renderPanelBackground`, `startRenderFrame`, `renderInWorld`, icon/divider render | **F5 → `FilmEditorTickLogic` + Activity/Preview/Mode chrome** |
| Host wiring / tab visibility | Anonymous Host adapters; tab/selection chrome visibility | **F6 → `FilmPanelHostWiring` + `FilmTabVisibilityCoordinator`** |
| Dock host glue (keep thin) | `DockLayoutHost` impl, presets/lock, `onDockLayoutApplied` / splitter end | Stay on panel + `FilmDockLayout` (+ `FilmDockRequiredPanels`) |

**Reuse (do not duplicate):** `UIFilmPreview`, `UIFilmRecorder`, `UIFilmController`, `UIClipsPanel`, `UIReplaysEditor`, `UIFilmUndoHandler`, `FilmDockLayout` / `DockLayoutHost`, `UIFilmUndoHistoryOverlay`, `UIAudioRecorder`, selection overlay.

**Size snapshot at F0:** `UIFilmPanel` ~1.8k LOC. **Post-F6:** ~969 LOC (soft ≤800; residual documented in [`film-shell.md`](film-shell.md)).

### Wave F1 — Preview / export sizing

Extract `applyPreviewSizeToBBS`, `applyExportSizeToBBS`, `restorePreviewSize`, and resize-time coupling into a focused type (e.g. `FilmPreviewSizing` owned by preview or panel).

**DoD:** Panel no longer owns sizing math; smoke: resize dock, record/export size modes, restore after export.

### Wave F2 — Icon bar & editor mode switching

Extract showPanel / panel index / timeline viewport capture-apply / icon-bar registration into a shell collaborator (e.g. `FilmEditorModeController` or `FilmIconBar`).

**Scope chosen (option A):** full sidebar chrome — mode icons + gear + lock/presets + cycle keybind — but **not** the body of `fillFilmContextMenu` (stays on the panel until F4).

**DoD:** Camera / replay / action switching and timeline viewport restore parity; panel only calls into the collaborator.

### Wave F3 — Lifecycle & flight

Extract `open` / `close` / `appear` / `disappear` / flight toggle / FOV persist / runner notify glue into a lifecycle helper; keep dashboard hooks on the panel as one-liners.

**Scope chosen:** `FilmLifecycleController` owns lifecycle bodies + flight + `notifyServer`; `applyRecordedKeyframes`, `fillData` orchestration, and `updateLogic` flight/`entered` stay on the panel (F5 for the latter).

**DoD:** Enter/leave film, flight on/off, server notify parity.

### Wave F4 — Menus, film CRUD helpers, keybind wiring

- Peel `fillFilmContextMenu` and film-local dupe/create helpers into an actions/menu collaborator.
- Move bulky keybind registration blocks out of the constructor into a registrar (panel ctor stays wiring-only).

**Scope chosen:** `FilmShellActions` (menu + dupe + rename/delete) + `FilmKeybindRegistrar` (includes cycle via F2 controller). Gear button wiring stays on F2.

**DoD:** Context menu actions and keybinds unchanged; constructor/orchestrator thinner.

### Wave F5 — Tick / render orchestration

`update`, `updateLogic`, `render`, `renderPanelBackground`, `startRenderFrame`, `renderInWorld` become thin sequences that call preview / controller / recorder / overlays — no multi-hundred-line bodies left on the panel.

**Scope chosen:** `FilmEditorTickLogic` (loop/flight/rewind + deduped update); session/`entered` in `FilmEditorUserActivity`; menu blit on `UIFilmPreview`; loop icon + divider on `FilmEditorModeController`. Matrices stay on panel `renderInWorld`.

**DoD:** Playhead, overlays, world gizmo pass, activity tracking parity; methods under ~150 LOC.

### Wave F6 — Orchestrator thin + docs

- Confirm `UIFilmPanel` ≤ ~800 LOC (or document residual with justification).
- Optionally add `PROJECT-STRUCTURE` “Film shell” + `docs/architecture/film-shell.md` when the developer asks.

**Scope chosen (option C):** peel Host adapters (`FilmPanelHostWiring`) + tab visibility (`FilmTabVisibilityCoordinator`) + small dock/recording helpers; land `film-shell.md` + `PROJECT-STRUCTURE` map entry.

**Size gate:** ~969 LOC post-F6 (was ~1498 post-F5 / ~1.8k at F0). Soft ≤800 not met numerically; residual is dock host + fill/data + ctor bootstrap + facades — justified in [`film-shell.md`](film-shell.md).

**DoD:** Size snapshot + residual table; smoke checklist; deep-dive + map entry landed.

### Wave F7 — Deferred deeper tracks (separate plans)

Not required to call the film **shell** aligned:

| Item | Why deferred |
|------|----------------|
| Deep `UIReplaysEditor` / `UIReplayList` split | Own feature track; large UX surface |
| Clip panel factory / timeline canvas (`UIClips`) monolith reduction | Phase C clips track |
| Actor mode / onion / puppeteer | Separate roadmap item |
| Iris pass FPS | Phase D |

---

## 4. Approximate effort

| Estimate | Waves | Notes |
|----------|-------|-------|
| **Recommended** | **F0 + F1–F6 ≈ 6–7 waves** | Matches shell-track granularity; each PR reviewable |
| Aggressive merge | 4–5 PRs | Combine F1+F2 or F3+F4 if diffs stay coherent |
| Full film product | +F7 and beyond | Not part of “shell aligned” DoD |

Target end state: `UIFilmPanel` orchestrator ~400–800 LOC; dock host glue remains; no second layout engine.

---

## 5. Per-wave Definition of Done (common)

- [ ] Phase 0–2 for non-trivial PRs (unless developer skips planning for a trivial fix).
- [ ] Behavior parity for touched film surfaces; `./gradlew runClient` smoke.
- [ ] No gradle config edits; no god-file paste from 2.2.
- [ ] Prefer extending existing `ui/film/*` collaborators over parallel packages.
- [ ] Do not regress `FilmDockLayout` / `DockLayoutHost` contracts.

---

## 6. Suggested PR slicing

| PR | Wave | Notes |
|----|------|-------|
| PR-F0 | F0 | Inventory only |
| PR-F1 | F1 | Preview sizing |
| PR-F2 | F2 | Icon bar / editor mode |
| PR-F3 | F3 | Lifecycle / flight |
| PR-F4 | F4 | Menus / keybinds / film helpers |
| PR-F5 | F5 | Tick / render orchestration |
| PR-F6 | F6 | Size gate + optional docs |

---

## 7. Status

| Wave | Status |
|------|--------|
| F0 Inventory | Done (inventory table under Wave F0) |
| F1 Preview sizing | Done (`FilmPreviewSizing`; panel facades kept for call sites) |
| F2 Icon bar / editor mode | Done (`FilmEditorModeController`; full bar + cycle; menu body stays on panel) |
| F3 Lifecycle / flight | Done (`FilmLifecycleController`; facades on panel; flight tick/`entered` → F5) |
| F4 Menus / keybinds / helpers | Done (`FilmShellActions` + `FilmKeybindRegistrar`) |
| F5 Tick / render | Done (`FilmEditorTickLogic`; Activity/`entered`; Preview blit; Mode chrome) |
| F6 Orchestrator thin + docs | Done (~969 LOC; Host wiring + tab visibility; `film-shell.md` + PROJECT-STRUCTURE) |
| F7a Replays | **Done** (R0–R5) — [`film-replays-alignment-plan.md`](film-replays-alignment-plan.md) |
| F7b Clips | **Done** (C0–C4) — [`film-clips-alignment-plan.md`](film-clips-alignment-plan.md) |
| F7c Actor / onion | **Done** (A0–A5) — [`film-actor-alignment-plan.md`](film-actor-alignment-plan.md) |
| F7d Iris | **In progress** (I0–I3 done; I4 docs pending) — [`iris-sodium-alignment-plan.md`](iris-sodium-alignment-plan.md) |

Update this table when waves merge.

---

## 8. Agent / contributor workflow

1. Read this file + [`film-shell.md`](film-shell.md) + [`shared-dock.md`](shared-dock.md) + FEATURE-RULES Part 1–2.
2. Confirm which **F-wave** is in scope; do not start F5 while F1–F2 are untouched unless explicitly ordered.
3. Run Phase 0–2 before coding.
4. Prefer finished extractions into existing types (`UIFilmPreview`, controller, recorder) over new parallel helpers.
5. Film shell map entry exists — extend [`film-shell.md`](film-shell.md) when changing collaborator boundaries.

---

## Related

- Shell alignment (done): [`ui-shell-alignment-plan.md`](ui-shell-alignment-plan.md)
- Film shell deep-dive: [`film-shell.md`](film-shell.md)
- Film replays (F7a): [`film-replays-alignment-plan.md`](film-replays-alignment-plan.md)
- Film clips (F7b): [`film-clips-alignment-plan.md`](film-clips-alignment-plan.md)
- Film actor (F7c): [`film-actor-alignment-plan.md`](film-actor-alignment-plan.md)
- Iris / Sodium (F7d): [`iris-sodium-alignment-plan.md`](iris-sodium-alignment-plan.md)
- Shared dock: [`shared-dock.md`](shared-dock.md)
- Bootstrap: [`bbs-3.0-bootstrap-plan.md`](bbs-3.0-bootstrap-plan.md)
- Structure: [`code-organization.md`](code-organization.md)
