# Film replays — alignment plan (`UIReplayList` / process / editor)

> **Purpose:** Roadmap to bring film **replays UI** into compliance with BBS CML 3.0 orchestrator / LOC / Domain–Adapter rules, as **F7a** of the film-shell track ([`film-shell-alignment-plan.md`](film-shell-alignment-plan.md)).
>
> **Not in scope here:** F7b (`UIClips*`), F7c (actor / onion), F7d (Iris). No `PROJECT-STRUCTURE` deep-dive until the developer asks.

**Normative references:** FEATURE-RULES Part 1–2, [`code-organization.md`](code-organization.md), [`film-shell.md`](film-shell.md).

**Prerequisite:** Film shell F0–F6 landed (`UIFilmPanel` orchestrator + collaborators). `ReplayBatchProcessor` already exists — reuse; do not re-inline batch math into overlays.

---

## 1. Goal

Keep **replay list UX and batch-process math** while restructuring so that:

1. `UIReplayList` stops owning nested process-overlay monoliths; target progressive shrink toward ≤ ~800 LOC.
2. Process overlay + views live under `ui.film.replays.process` and call `ReplayBatchProcessor`.
3. List CRUD / categories / context menu stay on the list until later R-waves peel them.
4. Domain replay models stay free of new UI imports.

**Non-goals:** Full rewrite of `UIReplaysEditor` keyframe sheets in R0; PROJECT-STRUCTURE map entry; clip/actor/Iris tracks.

---

## 2. Current gap summary

| Area | Status | Target |
|------|--------|--------|
| `UIReplayList` | ~2240 LOC; nested `UIProcessReplaysPanel` + views + `NormalOperation` | List ≈ list + CRUD; process peeled |
| Process overlay | Nested private classes (~1.1k LOC inside list) | `replays.process.*` package |
| Batch math | `ReplayBatchProcessor` already extracted | Keep; UI only validates + notifies |
| Session process prefs | Static `PROCESS_STATE` on list | Package-local state in process package |
| Categories / context / CRUD | Still on list | Later R-waves |

---

## 3. Alignment waves (recommended order)

```mermaid
graph TD
    R0["R0: Guardrails & inventory"] --> R1["R1: Peel process overlay"]
    R1 --> R2["R2: Optional process view split / polish"]
    R1 --> R3["R3: List CRUD / category helpers"]
    R3 --> R4["R4: Replays editor sheet collaborators"]
    R4 --> R5["R5: Docs optional"]
```

### Wave R0 — Guardrails & inventory

- Freeze “no new feature logic into `UIReplayList` except bugfixes” until R1 lands (or extract in the same PR).
- Inventory: process overlay, offset-time overlay, from-model-block, category CRUD, copy/paste, render.

**DoD:** Written inventory (this section + status table); no behavior change required.

### Wave R1 — Peel process overlay (**F7a first landing**)

- Move `UIProcessReplaysPanel`, normal/advanced views, `NormalOperation`, and process session state into `ui.film.replays.process`.
- Introduce a thin `ProcessReplaysHost` so the overlay does not reach into private list fields.
- Keep `ReplayBatchProcessor` as the only batch mutator; move `collectProcessChannelIds` next to the overlay.
- Wire `UIReplayList.processReplays()` to the extracted panel.

**DoD:** Behavior parity for Process replays (normal + advanced); `UIReplayList` loses nested process types; `./gradlew compileClientJava` clean.

### Wave R2 — Process polish (optional)

- Further split if any process class > ~800 LOC; extract ground-provider adapter if desired.
- Only if R1 leaves residual size pressure.

### Wave R3 — List CRUD / category helpers

- Peel category overlays, add/dupe/remove, offset-time, from-camera / from-model-block into focused collaborators.
- Keep list as selection + render orchestrator.

### Wave R4 — Replays editor sheets

- Decompose `UIReplaysEditor` / overlays (`UIKeyframeSheetFilterOverlayPanel`, etc.) only after list is thinner.
- Prefer zero-UI processors for sheet construction.

### Wave R5 — Docs optional

- Extend [`film-shell.md`](film-shell.md) / README links with F7a outcomes.
- Mark F7a closed on [`film-shell-alignment-plan.md`](film-shell-alignment-plan.md).
- **PROJECT-STRUCTURE** entry only if developer asks.

**DoD:** Status tables + shell deep-dive reflect R1–R4; no code change required.

---

## 4. Per-wave Definition of Done (common)

- [ ] Phase 0–2 for non-trivial PRs (unless developer skips planning).
- [ ] Behavior parity for touched process / list surfaces; `./gradlew runClient` smoke when UI lands.
- [ ] No gradle config edits; no god-file paste from 2.2.
- [ ] Prefer extending `ReplayBatchProcessor` over parallel batch engines.
- [ ] UI strings stay on `IKey` / `UIKeys`.

---

## 5. Suggested PR slicing

| PR | Wave | Notes |
|----|------|-------|
| PR-R0/R1 | R0 + R1 | Inventory + process peel (typical F7a ship) |
| PR-R2 | R2 | Optional |
| PR-R3 | R3 | List CRUD peel |
| PR-R4 | R4 | Editor sheets |
| PR-R5 | R5 | Docs |

---

## 6. Status

| Wave | Status |
|------|--------|
| R0 Inventory | Done (with R1) |
| R1 Peel process overlay | Done (`ui.film.replays.process.*`; list wired via `ProcessReplaysHost`) |
| R2 Process polish | Skipped (no LOC pressure after R1) |
| R3 List CRUD helpers | Done (`ReplayListActions` + `ReplayCategoryController` + shared Host) |
| R4 Replays editor sheets | Done (`ReplayChannelSheetBuilder`; viewport/gizmo stays on editor) |
| R5 Docs optional | Done (plans + `film-shell.md` / README; no PROJECT-STRUCTURE map entry unless asked) |

Update this table when waves merge.

---

## 7. Agent / contributor workflow

1. Read this file + [`film-shell-alignment-plan.md`](film-shell-alignment-plan.md) §F7 + FEATURE-RULES Part 1–2.
2. Confirm which **R-wave** is in scope; do not start R3 while R1 is unfinished unless explicitly ordered.
3. Run Phase 0–2 before coding.
4. Reuse `ReplayBatchProcessor`; never re-copy batch math into UI.
5. Do not add PROJECT-STRUCTURE replays entry unless asked.

---

## Related

- Film shell plan: [`film-shell-alignment-plan.md`](film-shell-alignment-plan.md)
- Film shell deep-dive: [`film-shell.md`](film-shell.md)
- Structure: [`code-organization.md`](code-organization.md)
