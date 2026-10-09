# Form editor dual-sidebar + clipboard chrome (2.2 → 3.0)

Status: **done** — Phases 0–5 complete (IK/Physics gated; outliner+clipboard; dual-sidebar; left body-part split; verified).  
Branch: **`master`**.  
Functional spec: [BBS CML Edition 2.2](https://github.com/ElGatoPro300/BBS-CML-EDITION) `UIFormEditor` / `UIModelForm`.  
Roadmap: Block **M** (form editor UX) in [`cml2-to-cml3-port-roadmap.md`](cml2-to-cml3-port-roadmap.md). IK / Physics suite rewrite stays Block **I** (deferred).

## Product goal

Restore the 2.2 form-editor shell ergonomics in 3.0:

1. **Dual sidebars** — left hierarchy / outliner (+ body-part props under the tree), center preview, right form/keyframe inspector.
2. **Visible body-part clipboard icons** — ADD / COPY / PASTE / REMOVE on the outliner header (keep context menus + hotkeys).
3. **Hide Form Editor IK + Physics Chains tabs** for now (bugs / unfinished; full IK/model-suite work is later, toward an FS-coherent design under Block I).

**Out of scope (separate follow-ups):**

- Configurable form-editor **gizmo toolbar** (`ValueFormEditorGizmoToolbar`, overlay) — Block M/K.
- IK solver rewrite / parity with BBS FS / model-suite `UIModelIKPanel`.
- Re-enabling Physics Chains with Block I secondary-physics work (`MODEL_FORM_PHYSICS_UI`).
- Further `UIFormEditor` LOC extraction past soft limit (still oversized; `UIFormOutliner` landed).
- Porting changes onto `feature/modifiers-and-variables` (later merge/cherry-pick).

## Agreed decisions (developer + research)

| Topic | Decision |
|-------|----------|
| Layout | True dual-sidebar like 2.2, not the current single right stack |
| `bodyPartEditor` | **Left** column under outliner split (2.2 ergonomics; can view body-part props + form inspector at once) |
| Right inspector modes | **FORM** + **KEYFRAME** (`BODY_PART` remapped to FORM; selection drives the left split) |
| Header icons (left) | ADD, COPY, PASTE, REMOVE, plus keep 3.0 **body-part gizmo** toggle |
| Sidebar toggle | One control toggles **both** left + right (2.2 behavior); optional discrete toggles later |
| Layout persistence | `BBSSettings.editorLayoutSettings` split keys (below) |
| Class size | `UIFormOutliner` extracted; further splits still desirable (`UIFormEditor` ~1400 LOC) |
| IK | Gate via `MODEL_FORM_IK_UI`; **keep** `UIModelIKFormPanel` source for Block I |
| Physics Chains | Gate via `MODEL_FORM_PHYSICS_UI`; **keep** `UIModelPhysicsFormPanel` source |
| Gizmo toolbar | Explicitly deferred |

Persisted split keys:

- `form_editor.tree_width`
- `form_editor.inspector_width`
- `form_editor.outliner_split`

## Landed outcome

| Area | Result |
|------|--------|
| Sidebars | Left `forms` + right `rightSidebar`; `EditorSidebarSizing` on both |
| Body part UI | Left bottom split under tree; `updateLeftSplit()` |
| Clipboard | Header icons + context/keys; enablement via `UIFormOutliner` |
| IK + Physics tabs | Hidden via `MODEL_FORM_IK_UI` / `MODEL_FORM_PHYSICS_UI` |
| Gizmo toolbar | Still missing (out of scope) |

## Impact analysis (Phase 0) — archive

1. **Subsystem:** Client form palette / form editor shell (`ui/forms/editors`), `UIModelForm` panel registration, layout prefs on `ValueEditorLayout`.
2. **Files touched:** `UIFormEditor.java`, `UIFormOutliner.java` (new), `UIModelForm.java`, `BBSFeatures.java`, this plan, roadmap Block M / I.
3. **Reuse:** `UICopyPasteController`, context menu, `EditorSidebarSizing`, `editorLayoutSettings`, existing `FORMS_EDITOR_CONTEXT_*` keys (no new locale keys).
4. **Domain vs Adapter:** Pure Adapter/UI. Domain IK/physics data untouched.

## Implementation phases

| Phase | Work | Status |
|-------|------|--------|
| **0** | This plan + roadmap notes | Done |
| **1** | `BBSFeatures.MODEL_FORM_IK_UI` (+ later `MODEL_FORM_PHYSICS_UI`) gate in `UIModelForm` | Done |
| **2** | Extract `UIFormOutliner` + clipboard icon row | Done |
| **3** | Dual-sidebar mount, dual resizers, persist splits, states bounds, toggle-both | Done |
| **4** | Left body-part split; right FORM \| KEYFRAME only | Done |
| **5** | Compile + imports + lang parity + in-game smoke + doc close-out | **Done** |

## Verification (DoD)

- [x] `./gradlew compileJava compileClientJava` clean
- [x] Form editor: left tree + right inspector; preview center
- [x] Body-part selection shows props in **left** split; form props remain on **right**
- [x] Header ADD / COPY / PASTE / REMOVE enable correctly; context + hotkeys still work
- [x] Body-part gizmo toggle still works
- [x] Both sidebars resize; widths/split survive via `editorLayoutSettings`
- [x] Toggle hides/shows both sidebars; states timeline does not draw under rails
- [x] ModelForm tabs: Pose / Actions / defaults — **no IK / Physics Chains**
- [x] Undo/redo refreshes form list + clipboard button enablement; viewport pick → `pickForm` → `syncSelectionChrome`
- [x] `python tools/organize_imports.py` on touched Java files; `organize_lang.py --parity` clean (no new keys)
- [x] In-game smoke (developer): dual rails, body-part left split, Physics/IK tabs hidden; dashboard NPE fixed (`formsList` ctor guard)

## Risks (remaining)

- `UIFormEditor` still over soft LOC limit — further extraction optional follow-up.
- Dual min-widths can crush the viewport at low resolution / large GUI scale — mitigated via `EditorSidebarSizing`.
- Gating UI must not strip serialized IK/physics data from forms (domain untouched — verified by design).

## Relationship to other docs

- Port checklist Block M / I: [`cml2-to-cml3-port-roadmap.md`](cml2-to-cml3-port-roadmap.md)
- Longer-term IK/processors vision: [`../architecture/cml2-to-cml3-feature-gap-study.md`](../architecture/cml2-to-cml3-feature-gap-study.md) (Domain processors / FS-style suite — **not** this ticket)
- Structure rules: [`../architecture/code-organization.md`](../architecture/code-organization.md)

## Research notes

CLI mode (`agy` + Gemini) was used selectively for layout/IK critique on earlier phases. Cursor remained authoritative for FEATURE-RULES and final plan text.
