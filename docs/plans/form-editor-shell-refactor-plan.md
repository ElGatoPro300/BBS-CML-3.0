# Form editor shell refactor — `UIFormEditor` orchestrator peel

Status: **R3 done** — R1–R3 peels landed; R4 skipped (editor ~867 ≈ target); R5 docs next when requested.  
Branch: **`master`**.  
Depends on: [`form-editor-dual-sidebar-plan.md`](form-editor-dual-sidebar-plan.md) (**done**).  
Structural model: film shell peels — [`../architecture/film-shell-alignment-plan.md`](../architecture/film-shell-alignment-plan.md), [`../architecture/code-organization.md`](../architecture/code-organization.md).  
Roadmap: Block **M** residual (shell hygiene), not Block I / gizmo toolbar.

### Baseline after foreign merges (2026-10-09)

`master` includes merge `21f84e7` bringing in:

| Commit | Topic | Overlap with this track |
|--------|-------|-------------------------|
| `2d9b6d2` | Color effects always on (drop experimental gate) | Touches `UIModelFormPanel` + locales + render passes — **not** `UIFormEditor` |
| `7751665` | Iris Complementary emission | `IrisColorMaskAdapter` only |

**Rule for R1–R3:** peel only `UIFormEditor` (+ new collaborator classes under `ui/forms/editors/`). Do **not** restyle or drive-by-edit `UIModelFormPanel` / color-effects / locale keys unless a compile break forces a one-line fix. Rebase/pull before each wave if `master` moves again.

---

## 1. Problem statement

`UIFormEditor` is ~**1420 LOC** after the dual-sidebar landing (soft limit ~600–800). It still mixes:

| Concern | Examples in class today |
|---------|-------------------------|
| Orchestration / lifecycle | `edit`, `finish`, `exit`, `switchEditor`, `accept` |
| Dual-sidebar layout | ctor mount, resizers, `loadSidebarSplits` / `persistSplit`, `updateLeftSplit`, `updateStatesEditorLayout`, `toggleSidebar` |
| Inspector mode chrome | `setInspectorMode`, mode buttons, keyframe container |
| Body-part CRUD + menus | `add`/`remove`/`move`/`copy`/`paste`, `createFormContextMenu`, `setupFace` |
| Viewport gizmo / pick | `clickViewport`, `startGizmo`, `buildGizmoDrag`, `ICursor` origins, `pickFormFromRenderer` |
| States timeline chrome | `statesEditor` mount, `plause`, `pickState`, `refillState` |
| Sampling / playhead | `preFormRender`, cursor, `applyStateForSampling` |
| Panel registry | static `panels` / `register` / `createPanel` |

`UIFormOutliner`, `UIFormUndoHandler`, and `UIFormEditorUndoKeys` already exist. Extractions must be **finished** (call sites migrated) — no parallel leftovers.

---

## 2. Goals / non-goals

### Goals

1. `UIFormEditor` becomes a true **orchestrator**: wire collaborators, visibility/mode, high-level edit lifecycle. Target **≤ ~800 LOC** after **R1–R3** (R4 only if still clearly over budget).
2. One cohesive role per new collaborator; methods stay under ~150 LOC.
3. **Behavior parity** with post–dual-sidebar UX (no intentional UX change).
4. Keep public touchpoints used by palette / form panels / renderer / states (`edit`, `finish`, `setInspectorMode`, `buildHotkeyDrag`, `ICursor`, etc.) as thin facades on the orchestrator.
5. Adapter/UI only; no Domain IK/physics changes; no new user-facing strings unless unavoidable (prefer existing `UIKeys`).
6. Close-out docs: this plan + roadmap + [`../architecture/form-shell.md`](../architecture/form-shell.md) + PROJECT-STRUCTURE feature-map entry.

### Non-goals

- Migrating form editor onto the **shared film dock** (`EditorLayoutNode` / `DockLayoutHost`) — **out of this track**.
- Form-editor **gizmo toolbar** overlay (Block M/K).
- Re-enabling IK / Physics tabs (Block I / `BBSFeatures`).
- Rewriting `UIModelIKFormPanel` / physics / per-form panels / color-effects panel.
- Copy-pasting 2.2’s monolithic `UIFormEditor`.
- Mass visibility/API cleanup of public fields outside what each peel needs.

---

## 3. Impact analysis (Phase 0)

1. **Subsystem:** Client form palette editor shell (`ui/forms/editors*`). Not Film dock; not Domain.
2. **Likely files (phased):**
   - Modify: `UIFormEditor.java` (shrink), possibly thin facades on `UIFormOutliner` / palette call sites.
   - Add (proposed names — finalize in Phase 2):  
     `UIFormEditorSidebars` (or `FormEditorSidebarLayout`),  
     `FormEditorBodyPartActions`,  
     `FormEditorGizmoController` (+ optional zero-UI `FormEditorGizmoMath` if drag math grows),  
     `UIFormEditorStatesChrome` (or keep states mount on editor if small after other peels),  
     optional `FormEditorPanelRegistry` for static map.
   - Docs: this plan; roadmap Block M note when peels land.
3. **Reuse first:** `UIFormOutliner`, `UIFormUndoHandler`, `UIFormEditorUndoKeys`, `EditorSidebarSizing`, `UICopyPasteController`, film-shell Host/collaborator pattern (not film dock).
4. **Blast radius:** Form palette edit mode only. Risk: package-visible methods (`pickForm`, `addBodyPart`, …) and public fields (`forms`, `formsList`, `bodyPartEditor`, …) consumed by outliner / body-part editor / renderer / states.
5. **Domain vs Adapter:** Pure Adapter/UI. Gizmo matrix math may move to a zero-UI helper still under client if it touches `UIPropTransform` / JOML — avoid `net.minecraft.*` in any “processor” peel.

---

## 4. Proposed collaborators (Blueprint)

Mirror film’s “orchestrator + focused peels”; keep **private dual-sidebar** geometry (already landed) inside a layout collaborator rather than inventing a second dock.

```text
UIFormEditor (orchestrator)
├── UIFormOutliner              [exists]
├── UIBodyPartEditor            [exists]
├── UIFormUndoHandler           [exists]
├── UIFormEditorUndoKeys        [exists]
├── UIPickableFormRenderer      [exists]
├── UIFormEditorSidebars        [NEW] layout + persist + left split + states insets + toggle
├── FormEditorBodyPartActions   [NEW] CRUD + context menu + setupFace + copy/paste suppliers
├── FormEditorGizmoController   [NEW] viewport click/gizmo/ICursor origins (+ math helper if needed)
└── (optional) FormEditorPanelRegistry / StatesChrome if still overweight after R1–R3
```

### Responsibility cuts

| Collaborator | Owns | Leaves on orchestrator |
|--------------|------|------------------------|
| **Sidebars** | Build/mount left+right rails, resizers, split load/persist, `updateLeftSplit`, `updateStatesEditorLayout`, `toggleSidebar`, sidebar background chrome | Mode buttons semantics (`setInspectorMode`); `edit`/`finish` visibility policy |
| **BodyPartActions** | add/remove/move/copy/paste, context menu actions, `setupFace` | `pickForm` orchestration (calls actions + sidebars + `switchEditor`) |
| **GizmoController** | `clickViewport`, `startGizmo`, `buildGizmoDrag` / hotkey drag, `getOrigin*`, space, body-part vs pose target | `isBodyPartGizmoMode` may stay as one-liner facade |
| **Orchestrator** | ctor wire, `edit`/`finish`/`exit`/`switchEditor`, inspector mode, states pick/plause, sampling/playhead, `IUIFormList` accept path, undo facades | — |

### Wiring style (decision: concrete first)

**Plain-language:** a “Host” is a small interface so a collaborator can call back into the editor without taking 15 constructor arguments. Film used Hosts heavily; here we **start simpler**.

| Approach | When |
|----------|------|
| **Default for R1–R3** | New class takes `UIFormEditor editor` (or a few package-private refs) and calls package-visible methods/fields — same pattern as `UIFormOutliner` today |
| **Introduce Host** | Only if a collaborator’s constructor/`editor.` surface gets messy (many unrelated callbacks) — then add a **narrow** package-local Host for that peel |

External callers (`UIFormPalette`, `UIForm`, `UIAnimationStateEditor`) keep using `UIFormEditor` public methods — **no API break** outside `editors`.

### Field visibility (decision: keep public for R1–R3)

Leave `forms` / `formsList` / `bodyPartEditor` / etc. **public** during peels to avoid churn and merge fights. Optional package-private tightening is a **post-R3** nicety only if cheap and conflict-free.

### LOC budget (indicative)

| Piece | Today (approx.) | After R1–R3 (target) |
|-------|-----------------|----------------------|
| `UIFormEditor` | ~1420 → ~1230 → ~1008 → **~867** (R3) | met soft band (~800); R4 skipped |
| Sidebars | **`UIFormEditorSidebars` ~287** | done (R1) |
| Body-part actions | **`FormEditorBodyPartActions` ~281** | done (R2) |
| Gizmo / pick | **`FormEditorGizmoController` ~226** | done (R3) |
| `UIFormOutliner` | ~208 | unchanged unless tiny follow-ups |

---

## 5. Implementation waves (recommended order)

Leaf peels first; lifecycle last. Each wave: compile green + form-editor smoke (open ModelForm, pick body part, resize rails, gizmo if touched).

```mermaid
graph TD
    R0["R0: Inventory freeze + this plan"] --> R1["R1: Sidebars / layout collaborator"]
    R1 --> R2["R2: Body-part actions + context menu"]
    R2 --> R3["R3: Gizmo / pick / ICursor collaborator"]
    R3 --> R4["R4: Optional states chrome + panel registry"]
    R4 --> R5["R5: Orchestrator thin + docs / roadmap close-out"]
```

| Wave | Work | Effort | Exit criteria |
|------|------|--------|---------------|
| **R0** | Blueprint + Phase 2 answers; freeze behavior | — | **Done** (decisions locked) |
| **R1** | Extract `UIFormEditorSidebars` (persist, left split, resizers, states insets, toggle, sizing) | Media | **Done** — editor ~1230; sidebars ~287 |
| **R2** | Extract `FormEditorBodyPartActions` (CRUD, clipboard, context menu, setupFace) | Media | **Done** — editor ~1008; body-part actions ~281 |
| **R3** | Extract `FormEditorGizmoController` (viewport pick, gizmo drag, origins/space) | Media | **Done** — editor **~867**; gizmo ~226; sampling/playhead stays on orchestrator |
| **R4** | **Skipped** — ~867 is near ≤800; further peels optional | — | n/a |
| **R5** | Imports; roadmap; write `docs/architecture/form-shell.md` + PROJECT-STRUCTURE entry | Small | DoD below |

Suggested commits: one wave per commit on **`master`** (R1; R2; R3; R5). Pull/rebase before each wave.

---

## 6. Risks and trade-offs

| Risk | Mitigation |
|------|------------|
| Host interfaces proliferate / over-abstract | Concrete `UIFormEditor` ref first (like `UIFormOutliner`); Host only if needed |
| Public fields keep editor “fat” by reference | Accept for R1–R3; no mass visibility rename mid-peel |
| Conflict with color-effects / panel work | Do not edit `UIModelFormPanel` / color pipeline in this track |
| Gizmo math entangled with UI | Extract controller first; peel zero-UI math only if method sizes demand it |
| Temptation to mount shared dock mid-refactor | Explicit non-goal; dual-sidebar collaborator only |
| Behavior regressions on undo/selection | Keep `refreshFormList` / `syncSelectionChrome` call sites; smoke each wave |

**Alternative considered:** Big-bang split of the whole class — rejected (hard review, high regression). Film-style incremental peels preferred.

---

## 7. Relationship to BBS CML 2.2

2.2 is a **functional** reference for editor behavior only. Do **not** paste its `UIFormEditor` structure. Prefer 3.0 film-shell collaborator patterns and the dual-sidebar layout already on master.

---

## 8. Verification (DoD for the track)

- [ ] `UIFormEditor` ≤ ~800 LOC; no method ≫ 150 LOC without reason
- [ ] Each new collaborator has one role; finished call-site migration
- [ ] Dual-sidebar + left body-part split + clipboard chrome unchanged
- [ ] Viewport pick / body-part gizmo / hotkey drag unchanged
- [ ] Undo/redo + form list refresh still update clipboard buttons
- [ ] `./gradlew compileJava compileClientJava` clean
- [ ] `python tools/organize_imports.py` on touched files
- [ ] In-game smoke: open form editor, select body part, resize rails, toggle sidebars, edit pose gizmo
- [ ] Roadmap Block M note updated when track closes
- [ ] `docs/architecture/form-shell.md` + PROJECT-STRUCTURE feature-map entry written at R5

---

## 9. Phase 2 — decisions locked

| # | Topic | Decision |
|---|-------|----------|
| 1 | LOC target | **R1–R3** sufficient if editor ≤ ~800; R4 only if still clearly over |
| 2 | Wiring / “Host” | **Concrete collaborators** taking `UIFormEditor` (same as `UIFormOutliner`); add a Host interface only if a peel’s callback surface gets messy |
| 3 | Public fields | **Keep public** during R1–R3; no aggressive visibility cleanup |
| 4 | Shared dock | **Out of scope** |
| 5 | Docs at close | Plan + roadmap + **`form-shell.md`** + **PROJECT-STRUCTURE** entry |
| 6 | Branch | **`master`** |

---

## 10. Research notes

Dual-sidebar track already extracted `UIFormOutliner` and gated IK/Physics. This plan is **shell hygiene only** — residual Block M organization debt called out in the dual-sidebar close-out.

Foreign `master` merges (color-effects always-on + Iris emission) are orthogonal; peels stay away from those files.
