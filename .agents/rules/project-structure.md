---
trigger: always_on
glob:
description: BBS CML 3.0 agent map — short feature orientation; populated as subsystems are documented.
---

# BBS CML 3.0 — agent map

You are an expert developer for **BBS CML EDITION 3.0**, the greenfield rewrite of BBS CML Edition (from 2.2). This file is a **short always-on map**. It starts mostly empty and is **populated over time** as subsystems are implemented and the developer asks to document them.

## How to use this document

1. Use any paragraphs below to recognize which subsystem a request touches.
2. **Before changing a documented area**, open the linked deep-dive under `docs/architecture/`.
3. For roadmap and structure (always): `docs/architecture/bbs-3.0-bootstrap-plan.md` and `docs/architecture/code-organization.md`.
4. Obey FEATURE-RULES Part 1 + Part 2 (`.cursor/rules/` or `.agents/rules/`).
5. BBS CML 2.2 is a **functional specification only** — never copy-paste monoliths into 3.0.

Operational checklists live in deep-dives — keep them out of this file.

## Populating this map (important)

- **Do not** invent feature-map entries or deep-dives on your own for unfinished work.
- Add a feature section **only when the developer explicitly asks** to document a concrete subsystem (usually while it is being implemented or after a first landing).
- For each new entry: a short orientation paragraph (2–4 lines) + `Detail: docs/architecture/<name>.md`, then create that deep-dive if missing.
- Keep this file a map, not a second bootstrap plan.

## Hard rules (always)

- UI strings use `IKey` / `UIKeys`; never hardcode user-facing text.
- Domain layer: pure Java, **zero** `net.minecraft.*` / engine imports; adapters own rendering, networking, mixins.
- Persistent data uses the `Value` system; registration prefers event/addon hooks.
- Editors share **one** docking/layout system — no private splitter/tab engines per panel.
- Panels orchestrate; layout geometry belongs in the shared dock; heavy logic in zero-UI processors.
- No god-file paste from BBS CML 2.2; class ~600–800 LOC, methods ~150 LOC (see Part 2).
- Unfinished UI stays behind feature gates when applicable.

Details:

- Bootstrap / order → `docs/architecture/bbs-3.0-bootstrap-plan.md`
- Structure patterns → `docs/architecture/code-organization.md`
- UI shell alignment (post-dashboard refactor) → `docs/architecture/ui-shell-alignment-plan.md`
- Film shell alignment (`UIFilmPanel` orchestrator) → `docs/architecture/film-shell-alignment-plan.md`
- Folder index → `docs/architecture/README.md`

---

## Feature map

### Dashboard shell

Post-`9d8dabc` CML dashboard: menu bar, home entry, overlays, shared listing chrome, project trail routing. Do not re-grow god-files or a private dock engine on the dashboard.

Detail: `docs/architecture/dashboard-shell.md`

### Home / selection

Film home orchestrator (`UISelectionScreen`) plus `panels.selection.*` (CRUD, listing, banner, card chrome). Trail persistence is domain `ProjectTrail`; `RecentProjects` is gone.

Detail: `docs/architecture/home-selection.md`

### Asset browser

Open Asset overlay and `openasset.*` collaborators (sources, mosaic/list, drag, chrome). Shares `ListingChrome` with home/select-folder via surface styles.

Detail: `docs/architecture/asset-browser.md`

### Shared dock

Canonical editor layout: `EditorLayoutNode` (domain) + `EditorLayoutApplier` / `FilmDockLayout` / `DockLayoutHost` (client). Film mounts it; dashboard must not fork splitters.

Detail: `docs/architecture/shared-dock.md`

### Film shell

Film editor orchestrator (`UIFilmPanel`) after F0–F6: collaborators for sizing, modes, lifecycle, actions, tick/session, tab visibility, Host wiring. Dock host glue stays on the panel; deeper replays/clips deferred (F7).

Detail: `docs/architecture/film-shell.md`

### Form shell

Form palette editor orchestrator (`UIFormEditor`) after dual-sidebar UX + R1–R3 peels + form gizmo toolbar (G1–G5): `UIFormOutliner`, `UIFormEditorSidebars`, `FormEditorBodyPartActions`, `FormEditorGizmoController`, `FormEditorGizmoToolbar`. Private dual rails (not film dock); IK/Physics tabs gated. Film gizmo strip (`FilmGizmoToolbar` on `UIFilmPreview`) = plan G7.

Detail: `docs/architecture/form-shell.md`

Suggested future topics (do not pre-fill until asked): UI framework widgets, Values & registration, Clips, Forms / ModelForm (panels), Actor Mode, Keyframes, Keybinds, rendering / Iris.

---

## How-tos

- New modifier type → `docs/architecture/how-to-modifier.md`
- Modifier Replay / Properties scope (operators) → `docs/architecture/how-to-modifier-replay-properties.md`
- Shake Phase (operators) → `docs/architecture/how-to-modifier-shake-phase.md`
- Modifier track fold unify → `docs/architecture/modifiers-track-fold-unify-blueprint.md`
- Terminal-primary `agy` phases → `docs/architecture/how-to-agy-terminal-phases.md`

---

## Related docs

- `docs/architecture/bbs-3.0-bootstrap-plan.md` — phases, dependency order, DoD
- `docs/architecture/code-organization.md` — orchestrators, dock, processors, passes
- `docs/architecture/ui-shell-alignment-plan.md` — align dashboard/UI shell with 3.0 rules (Waves 0–8)
- `docs/architecture/dashboard-shell.md` / `home-selection.md` / `asset-browser.md` / `shared-dock.md` / `film-shell.md` / `form-shell.md` — shell deep-dives
- `AGENTS.md` — build, style, Domain vs Adapter overview
- `CONTRIBUTING.md` — contribution and style enforcement
- Functional spec (2.2): https://github.com/ElGatoPro300/BBS-CML-EDITION
- Structural benchmark (FS): https://github.com/Wemppy4/bbs-fs
