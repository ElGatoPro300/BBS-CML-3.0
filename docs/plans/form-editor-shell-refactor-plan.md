# Form editor shell refactor — `UIFormEditor` orchestrator peel

Status: **blueprint (awaiting sign-off)** — no implementation until Phase 2 answers + developer approval.  
Branch: **`master`** (same track as dual-sidebar).  
Depends on: [`form-editor-dual-sidebar-plan.md`](form-editor-dual-sidebar-plan.md) (**done**).  
Structural model: film shell peels — [`../architecture/film-shell-alignment-plan.md`](../architecture/film-shell-alignment-plan.md), [`../architecture/code-organization.md`](../architecture/code-organization.md).  
Roadmap: Block **M** residual (shell hygiene), not Block I / gizmo toolbar.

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

1. `UIFormEditor` becomes a true **orchestrator**: wire collaborators, visibility/mode, high-level edit lifecycle. Target **≤ ~800 LOC** (prefer ~600–700 if peels land cleanly).
2. One cohesive role per new collaborator; methods stay under ~150 LOC.
3. **Behavior parity** with post–dual-sidebar UX (no intentional UX change).
4. Keep public touchpoints used by palette / form panels / renderer / states (`edit`, `finish`, `setInspectorMode`, `buildHotkeyDrag`, `ICursor`, etc.) — either on the orchestrator as thin facades or documented host interfaces.
5. Adapter/UI only; no Domain IK/physics changes; no new user-facing strings unless unavoidable (prefer existing `UIKeys`).

### Non-goals

- Migrating form editor onto the **shared film dock** (`EditorLayoutNode` / `DockLayoutHost`) — separate, larger track.
- Form-editor **gizmo toolbar** overlay (Block M/K).
- Re-enabling IK / Physics tabs (Block I / `BBSFeatures`).
- Rewriting `UIModelIKFormPanel` / physics / per-form panels.
- Copy-pasting 2.2’s monolithic `UIFormEditor`.
- Populating `PROJECT-STRUCTURE` form deep-dive unless the developer asks after peels land.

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

### Public API / host pattern

Prefer **package-local Host interfaces** (film-style) when a collaborator needs many editor fields, instead of making every field public forever:

```text
FormEditorSidebarHost  → forms, rightSidebar, statesEditor, area, persist, resize hooks
FormEditorBodyPartHost → formsList, form, refreshFormList, pickForm, openFormList, …
FormEditorGizmoHost    → formsList, bodyPartEditor, editor (UIForm), renderer, ICursor bits
```

Orchestrator implements hosts (or a single package-local `FormEditorHosts` holder). External callers (`UIFormPalette`, `UIForm`, `UIAnimationStateEditor`) keep using `UIFormEditor` methods — **no drive-by API break** outside `editors` package unless Phase 2 opts into a wider cleanup.

### LOC budget (indicative)

| Piece | Today (approx.) | After peels (target) |
|-------|-----------------|----------------------|
| `UIFormEditor` | ~1420 | ≤ ~800 (stretch ≤ ~650) |
| Sidebars | ~250–350 inline | ~250–350 new class |
| Body-part actions | ~200–280 inline | ~200–280 new class |
| Gizmo / cursor | ~200–250 inline | ~200–250 new class |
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
| **R0** | Blueprint + Phase 2 answers; freeze behavior | — | Sign-off |
| **R1** | Extract sidebar layout/persist/left-split/states insets | Media | Editor ≤ ~1100; dual rails identical |
| **R2** | Extract body-part CRUD + menu + setupFace | Media | Outliner/actions still work; editor ≤ ~950 |
| **R3** | Extract gizmo/pick/cursor math | Media | Viewport pick + gizmo parity; editor ≤ ~800 |
| **R4** | Only if still over budget: states chrome / static registry | Small–Media | ≤ ~700 |
| **R5** | Imports, roadmap note, optional architecture deep-dive **if asked** | Small | DoD below |

Suggested commits: one wave per commit (or R1; R2; R3; R4–R5).

---

## 6. Risks and trade-offs

| Risk | Mitigation |
|------|------------|
| Host interfaces proliferate / over-abstract | Start with **concrete collaborator + package methods**; introduce Host only when ctor arg lists explode |
| Public fields keep editor “fat” by reference | Prefer package-private + accessors after peels; don’t mass-rename in R1 |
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

---

## 9. Phase 2 — open questions (block implementation)

Answers required before R1 code:

1. **Target LOC for this track:** stop at ~800 after R1–R3, or push R4 to try ≤ ~650?
2. **Host style:** package-local Host interfaces from R1, or concrete collaborators + package-private methods first (Hosts only if needed)?
3. **Public field cleanup:** keep `forms` / `formsList` / `bodyPartEditor` public for now, or tighten visibility inside `editors` as peels land?
4. **Shared dock:** confirm **out of scope** for this track (recommended yes)?
5. **Docs:** update only this plan + roadmap when done, or also ask later for a `docs/architecture/form-shell.md` + PROJECT-STRUCTURE entry?
6. **Branch:** continue on `master`, or a short-lived `refactor/form-editor-shell` branch?

---

## 10. Research notes

Dual-sidebar track already extracted `UIFormOutliner` and gated IK/Physics. This plan is **shell hygiene only** — residual Block M organization debt called out in the dual-sidebar close-out.
