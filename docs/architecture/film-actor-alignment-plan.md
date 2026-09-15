# Film actor / onion — alignment plan (`UIFilmController` / control)

> **Purpose:** Roadmap to bring film **actor control, puppeteer, and onion-adjacent controller glue** into compliance with BBS CML 3.0 orchestrator / LOC rules, as **F7c** of the film-shell track ([`film-shell-alignment-plan.md`](film-shell-alignment-plan.md)).
>
> **Not in scope:** F7d Iris / FPS Phase D; rewrite of `ActorEntity` domain; onion math already in `FilmEditorController`. No `PROJECT-STRUCTURE` entry until the developer asks.

**Normative references:** FEATURE-RULES Part 1–2, [`code-organization.md`](code-organization.md), [`film-shell.md`](film-shell.md). Spec semantics: [actor-mode.md (2.2)](https://github.com/ElGatoPro300/BBS-CML-EDITION/blob/master/docs/architecture/actor-mode.md).

**Prerequisite:** Film shell F0–F6 + F7a/F7b landed. Reuse `FilmEditorController`, `UIOnionSkinContextMenu`, `ValueOnionSkin`, `OrbitFilmCameraController`.

---

## 1. Goal

Keep **actor dual-rep / puppeteer UX and onion settings** while restructuring so that:

1. `UIFilmController` shrinks toward an orchestrator (progressive ≤ ~800–1000 LOC).
2. Control / mouse modes / stick state live in a focused collaborator.
3. Recording session, stencil/gizmo/HUD, and POV glue peel in later A-waves.
4. Onion stays on `FilmEditorController` + `UIOnionSkinContextMenu` unless a later wave forces a tiny move.

**Non-goals:** Domain `ActorEntity` rewrite; Iris; PROJECT-STRUCTURE map entry unless asked.

---

## 2. Current gap summary (A0 inventory)

| Area | Status (pre-A1) | Target |
|------|-----------------|--------|
| `UIFilmController` | ~1072 LOC; owns control + recording + POV + stencil + HUD | Orchestrator + collaborators |
| Character control / puppeteer | Inline (`toggleControl`, mouse modes, sticks, keyboard) | **A1 → `FilmActorControl`** |
| Recording session | Inline (`start`/`stop`/countdown/groups) | A2 → `FilmRecordingSession` |
| Stencil / gizmo / pick / HUD | Inline on controller | A3 |
| POV / first–third person | Partially via `OrbitFilmCameraController` | A4 polish |
| Onion render + menu | Already in `FilmEditorController` + `UIOnionSkinContextMenu` | Keep; touch only if needed |
| `ValueOnionSkin` / `ActorEntity` | Small / separate | Leave |

### A0 method clusters (`UIFilmController`)

| Cluster | Approx. methods / glue | Wave |
|---------|------------------------|------|
| Actor control | `toggleControl`, `getControlled` / `isControlling`, mouse mode/stick, `canControl*`, `updateControls`, mouse look in `renderFrame` | **A1** |
| Recording | `startRecording` / `stopRecording` / `handleRecording` / `pickRecording` / insert-frame groups | **A2** |
| Input / pick | `subMouse*` / `pickEntity` / stencil gate when controlling | A3 (partial stay wired via A1) |
| POV / camera | `setPov` / `toggleOrbitMode` / `handleFirstThirdPerson` | A4 |
| HUD / world | `renderHUD` guides + recording badge; `renderStencil` | A3 |
| Onion keybind | Toggle via settings; render in editor controller | Keep |

---

## 3. Alignment waves

```mermaid
graph TD
    A0["A0: Guardrails & inventory"] --> A1["A1: Actor control / puppeteer"]
    A1 --> A2["A2: Recording session"]
    A2 --> A3["A3: Stencil / gizmo / HUD"]
    A3 --> A4["A4: POV / camera glue"]
    A4 --> A5["A5: Docs optional"]
```

### Wave A0 — Guardrails & inventory

- Freeze new feature logic into `UIFilmController` control cluster except bugfixes until A1 lands (or extract in same PR).
- Inventory: control, recording, POV, stencil/HUD, onion hooks.

**DoD:** Written inventory (this file); no behavior change required alone.

### Wave A1 — Actor control / puppeteer (**first landing**)

- Extract controlled entity, mouse modes/sticks, cursor disable, toggle control (incl. server player replace), `canControl` / keyboard absorb, `updateControls`, stick HUD guides, mouse-look / stick update from `renderFrame`.
- Introduce thin `FilmActorControl.Host` so the collaborator does not reach private controller fields.
- Keep public facades on `UIFilmController` (`getControlled`, `isControlling`, `toggleControl`, …) for preview / mixins / editor.
- Do **not** move recording session or onion math.

**DoD:** Behavior parity for toggle control, mouse modes 1–6, ESC exit, stick guides; `./gradlew compileClientJava` clean.

### Wave A2 — Recording session

- Peel `start` / `stop` / countdown / groups / `handleRecording` / pick overlay wiring into `FilmRecordingSession`.

### Wave A3 — Stencil / gizmo / HUD

- Peel pick/stencil/gizmo and remaining HUD chrome if still oversized.

### Wave A4 — POV / camera glue

- Thin POV / first–third helpers if residual LOC pressure; keep orbit controller.

### Wave A5 — Docs optional

- Extend [`film-shell.md`](film-shell.md) / README with F7c outcomes.
- Mark F7c closed on [`film-shell-alignment-plan.md`](film-shell-alignment-plan.md).
- **PROJECT-STRUCTURE** entry only if developer asks.

**DoD:** Status tables + shell deep-dive reflect A1–A4; no code change required. **Met** (A5 landed with this close-out).

---

## 4. Per-wave DoD (common)

- [ ] Phase 0–2 for non-trivial PRs (unless developer skips planning).
- [ ] Behavior parity for touched control / recording surfaces; `runClient` smoke when UI lands.
- [ ] No gradle config edits; no god-file paste from 2.2.
- [ ] Prefer extending `FilmEditorController` / existing onion menu over parallel onion engines.
- [ ] UI strings stay on `IKey` / `UIKeys`.

---

## 5. Suggested PR slicing

| PR | Wave | Notes |
|----|------|-------|
| PR-A0/A1 | A0 + A1 | Plan + actor control peel |
| PR-A2 | A2 | Recording |
| PR-A3 | A3 | Stencil / HUD |
| PR-A4 | A4 | POV polish |
| PR-A5 | A5 | Docs |

---

## 6. Status

| Wave | Status |
|------|--------|
| A0 Inventory | Done (with A1) |
| A1 Actor control / puppeteer | Done (`FilmActorControl` + Host; facades on `UIFilmController`) |
| A2 Recording session | Done (`FilmRecordingSession` + Host; insertFrame stays on controller) |
| A3 Stencil / gizmo / HUD | Done (`FilmPickingController` + Host; chrome HUD + pick/gizmo) |
| A4 POV / camera glue | Done (`FilmPovController` + Host; orbit controller kept separate) |
| A5 Docs optional | Done (plans + `film-shell.md` / README; no PROJECT-STRUCTURE map entry unless asked) |

Update this table when waves merge.

---

## 7. Agent / contributor workflow

1. Read this file + [`film-shell-alignment-plan.md`](film-shell-alignment-plan.md) §F7c + FEATURE-RULES Part 1–2.
2. Confirm which **A-wave** is in scope.
3. Run Phase 0–2 before coding.
4. Do not add PROJECT-STRUCTURE actor entry unless asked.

---

## Related

- Film shell plan: [`film-shell-alignment-plan.md`](film-shell-alignment-plan.md)
- Film shell deep-dive: [`film-shell.md`](film-shell.md)
- Replays (F7a): [`film-replays-alignment-plan.md`](film-replays-alignment-plan.md)
- Clips (F7b): [`film-clips-alignment-plan.md`](film-clips-alignment-plan.md)
- Structure: [`code-organization.md`](code-organization.md)
