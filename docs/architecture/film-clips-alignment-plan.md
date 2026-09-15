# Film clips timeline — alignment plan (`UIClips`)

> **Purpose:** Roadmap to bring the film **clip timeline canvas** (`UIClips`) into compliance with BBS CML 3.0 orchestrator / LOC rules, as **F7b** of the film-shell track ([`film-shell-alignment-plan.md`](film-shell-alignment-plan.md)).
>
> **Not in scope:** F7c actor/onion, F7d Iris; rewrite of every `UIClip*` property panel. No `PROJECT-STRUCTURE` entry until the developer asks.

**Normative references:** FEATURE-RULES Part 1–2, [`code-organization.md`](code-organization.md), [`film-shell.md`](film-shell.md).

**Prerequisite:** Film shell F0–F6 + F7a replays landed. `UIClipsPanel` (~350 LOC) already orchestrates; keep it thin.

---

## 1. Goal

Keep **timeline UX** (add/cut/paste, selection, drag, render) while restructuring so that:

1. `UIClips` shrinks toward an orchestrator (target progressive ≤ ~800–1000 LOC).
2. Clipboard / CRUD / convert / selection helpers live in focused collaborators.
3. Drag/snap and render peels follow in later C-waves.
4. Domain `Clip` / `Clips` stay free of new UI imports.

**Non-goals:** Per-type `UIClip` panels; Iris; PROJECT-STRUCTURE map entry unless asked.

---

## 2. Current gap summary

| Area | Status | Target |
|------|--------|--------|
| `UIClips` | ~1919 LOC monolith | Orchestrator + collaborators |
| `UIClipsPanel` | ~354 LOC | Keep thin |
| Per-clip UI | Already small (`UIClip*` ≤ ~276) | Leave |
| Renderers | `UIClipRenderers` exists | Reuse in C3 |

---

## 3. Alignment waves

```mermaid
graph TD
    C0["C0: Guardrails & inventory"] --> C1["C1: Actions / CRUD / selection"]
    C1 --> C2["C2: Drag / snap / grab"]
    C2 --> C3["C3: Render / chrome"]
    C3 --> C4["C4: Docs optional"]
```

### Wave C0 — Guardrails & inventory

- Freeze new feature logic into `UIClips` except bugfixes until C1 lands (or extract in same PR).
- Inventory: tools (add/paste/cut/convert), selection, drag/grab, render, embed.

**DoD:** Written inventory (this file); no behavior change required.

### Wave C1 — Actions / CRUD / selection (**first landing**)

- Extract add / paste / cut / convert / from-replay / shift / remove / toggle / select-* into `ClipTimelineActions` + `ClipTimelineHost`.
- Keep selection **storage** and pick helpers on `UIClips`; keep render/drag/snapping on canvas.
- Wire context menu + keybinds to Actions.

**DoD:** Behavior parity for add/cut/paste/convert/selection shortcuts; `./gradlew compileClientJava` clean; `UIClips` loses Tools block.

### Wave C2 — Drag / snap / grab

- Peel grab/move/resize/snapping math into a processor (zero-UI where possible).

### Wave C3 — Render / chrome

- Peel timeline paint loops / cursor helpers if still oversized.

### Wave C4 — Docs optional

- Extend [`film-shell.md`](film-shell.md) / README with F7b outcomes.
- Mark F7b closed on [`film-shell-alignment-plan.md`](film-shell-alignment-plan.md).
- **PROJECT-STRUCTURE** entry only if developer asks.

**DoD:** Status tables + shell deep-dive reflect C1–C3; no code change required.

---

## 4. Per-wave DoD (common)

- [ ] Phase 0–2 for non-trivial PRs (unless developer skips planning).
- [ ] Behavior parity for touched timeline surfaces; `runClient` smoke when UI lands.
- [ ] No gradle config edits; no god-file paste from 2.2.
- [ ] Prefer extending `UIClipsPanel` / existing renderers over parallel canvases.
- [ ] UI strings stay on `IKey` / `UIKeys`.

---

## 5. Suggested PR slicing

| PR | Wave | Notes |
|----|------|-------|
| PR-C0/C1 | C0 + C1 | Plan + actions peel |
| PR-C2 | C2 | Drag/snap |
| PR-C3 | C3 | Render |
| PR-C4 | C4 | Docs |

---

## 6. Status

| Wave | Status |
|------|--------|
| C0 Inventory | Done (with C1) |
| C1 Actions / CRUD / selection | Done (`ClipTimelineActions` + `ClipTimelineHost`) |
| C2 Drag / snap | Done (`ClipTimelineDragController` + `ClipTimelineDragHost`) |
| C3 Render / chrome | Done (`ClipTimelineRenderer` + `ClipTimelineRenderHost`; `UIClips.renderCursor` facade kept) |
| C4 Docs optional | Done (plans + `film-shell.md` / README; no PROJECT-STRUCTURE map entry unless asked) |

Update this table when waves merge.

---

## 7. Agent / contributor workflow

1. Read this file + [`film-shell-alignment-plan.md`](film-shell-alignment-plan.md) §F7b + FEATURE-RULES Part 1–2.
2. Confirm which **C-wave** is in scope.
3. Run Phase 0–2 before coding.
4. Do not add PROJECT-STRUCTURE clips entry unless asked.

---

## Related

- Film shell plan: [`film-shell-alignment-plan.md`](film-shell-alignment-plan.md)
- Film shell deep-dive: [`film-shell.md`](film-shell.md)
- Replays (F7a): [`film-replays-alignment-plan.md`](film-replays-alignment-plan.md)
- Structure: [`code-organization.md`](code-organization.md)
- Replays (F7a): [`film-replays-alignment-plan.md`](film-replays-alignment-plan.md)
