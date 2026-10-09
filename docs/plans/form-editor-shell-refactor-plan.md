# Form editor shell refactor — `UIFormEditor` orchestrator peel

Status: **done** — R1–R3 peels + R5 docs; R4 skipped (~867 LOC ≈ soft ~800).  
Branch: **`master`**.  
Depends on: [`form-editor-dual-sidebar-plan.md`](form-editor-dual-sidebar-plan.md) (**done**).  
Deep-dive: [`../architecture/form-shell.md`](../architecture/form-shell.md).  
Structural model: film shell peels — [`../architecture/film-shell-alignment-plan.md`](../architecture/film-shell-alignment-plan.md), [`../architecture/code-organization.md`](../architecture/code-organization.md).  
Roadmap: Block **M** shell hygiene closed for this track; gizmo toolbar / Block I remain separate.

---

## Outcome

| Piece | Approx. LOC |
|-------|-------------|
| `UIFormEditor` | ~867 (was ~1420) |
| `UIFormEditorSidebars` | ~287 |
| `FormEditorBodyPartActions` | ~281 |
| `FormEditorGizmoController` | ~226 |
| `UIFormOutliner` | ~208 (pre-existing) |

Orchestrator keeps: ctor mount (states/icons/renderer), `edit`/`finish`/`switchEditor`, inspector mode, states playhead/sampling, panel registry. Public facades preserve palette / form panel / renderer APIs.

---

## Waves

| Wave | Work | Status |
|------|------|--------|
| **R0** | Blueprint + Phase 2 decisions | Done |
| **R1** | `UIFormEditorSidebars` | Done |
| **R2** | `FormEditorBodyPartActions` | Done |
| **R3** | `FormEditorGizmoController` | Done |
| **R4** | States chrome / panel registry | **Skipped** (diminishing returns) |
| **R5** | Plan + roadmap + `form-shell.md` + PROJECT-STRUCTURE | **Done** |

---

## Decisions (locked)

| # | Topic | Decision |
|---|-------|----------|
| 1 | LOC | R1–R3; R4 only if clearly ≫ 800 → skipped at ~867 |
| 2 | Wiring | Concrete collaborators + `UIFormEditor` ref; no Hosts |
| 3 | Fields | Public fields kept during peels |
| 4 | Shared dock | Out of scope |
| 5 | Docs | Plan + roadmap + form-shell + PROJECT-STRUCTURE |
| 6 | Branch | `master` |

---

## Verification (DoD)

- [x] `UIFormEditor` near ≤ ~800 (~867; R4 skipped by agreement)
- [x] Collaborators one role each; call sites migrated / facades
- [x] Dual-sidebar + left body-part + clipboard unchanged (by design)
- [x] Gizmo/pick facades preserved for renderer / form panels
- [x] Undo/redo refreshes form list + clipboard enablement
- [x] Compile + organize_imports on peel waves
- [x] Roadmap Block M shell rows updated
- [x] `docs/architecture/form-shell.md` + PROJECT-STRUCTURE (+ `.agents` twin) + architecture README

In-game smoke of peels remains recommended when convenient (dual rails, body-part left split, gizmo).

---

## Non-goals (still open elsewhere)

- Form-editor gizmo toolbar (Block M/K)
- Shared-dock migration for form editor
- Re-enable IK/Physics tabs (Block I / `BBSFeatures`)
- Further ctor/states peel unless orchestrator grows again
