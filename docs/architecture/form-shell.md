# Form editor shell

Orientation for the form palette editor after dual-sidebar UX + shell peels R1–R3: `UIFormEditor` is an **orchestrator**; dual-rail layout, body-part CRUD, and viewport gizmo/pick live in focused collaborators. Shared film dock is **not** used here (private dual sidebars by design).

Plans: [`../plans/form-editor-dual-sidebar-plan.md`](../plans/form-editor-dual-sidebar-plan.md) (**done**), [`../plans/form-editor-shell-refactor-plan.md`](../plans/form-editor-shell-refactor-plan.md) (R1–R3 **done**, R4 skipped, R5 docs).

## Scope

| In | Out |
|----|-----|
| `UIFormEditor` orchestration + dual-sidebar layout | Migrating onto shared `EditorLayoutNode` / `DockLayoutHost` |
| `UIFormOutliner`, sidebars, body-part actions, gizmo controller | Form-editor gizmo **toolbar** overlay (Block M/K) |
| IK / Physics tab gates (`BBSFeatures`) | Block I IK/physics suite rewrite; re-enabling gated tabs |
| Undo handler + undo keys | Per-form panel rewrites (`UIModelFormPanel`, etc.) |

## Size gate (post R3)

| Metric | Approx. LOC |
|--------|-------------|
| `UIFormEditor` | ~867 (was ~1420 after dual-sidebar; soft ~800 — R4 skipped) |
| `UIFormEditorSidebars` | ~287 |
| `FormEditorBodyPartActions` | ~281 |
| `FormEditorGizmoController` | ~226 |
| `UIFormOutliner` | ~208 |

## Layout of responsibilities

| Piece | Type | Role |
|-------|------|------|
| Orchestrator | `UIFormEditor` | Wire collaborators; `edit` / `finish` / `switchEditor`; inspector mode; states playhead/sampling; panel registry |
| Outliner chrome | `UIFormOutliner` | Tree list, ADD/COPY/PASTE/REMOVE + body-part gizmo toggle, button enablement |
| Dual sidebars | `UIFormEditorSidebars` | Split persist, left outliner/body split, rail resizers, states insets, toggle-both, `EditorSidebarSizing` |
| Body-part actions | `FormEditorBodyPartActions` | CRUD, clipboard controller, context menu, setup-face |
| Gizmo / pick | `FormEditorGizmoController` | Viewport click, gizmo/hotkey drag, origins/space; public facades on editor |
| Undo | `UIFormUndoHandler`, `UIFormEditorUndoKeys` | Value undo stack + key bindings |
| Preview | `UIPickableFormRenderer` | Stencil pick + gizmo viewport bridge |
| Body-part props UI | `UIBodyPartEditor` | Left-rail props when a part is selected |
| States timeline | `UIAnimationStateEditor` (+ overlay) | Bottom states chrome; still mounted from orchestrator ctor |

## Dual-sidebar geometry (not shared dock)

Left `forms` (tree + optional body-part split) and right `rightSidebar` (FORM \| KEYFRAME inspector). Widths / outliner split persist via `BBSSettings.editorLayoutSettings`:

- `form_editor.tree_width`
- `form_editor.inspector_width`
- `form_editor.outliner_split`

One toggle hides/shows **both** rails. States timeline insets between rails when open.

## Feature gates

| Flag | Default | Effect |
|------|---------|--------|
| `BBSFeatures.MODEL_FORM_IK_UI` | `false` | Hides Form Editor ModelForm IK tab; class kept for Block I |
| `BBSFeatures.MODEL_FORM_PHYSICS_UI` | `false` | Hides Physics Chains tab; class kept for Block I |

## Wiring style

Concrete collaborators take `UIFormEditor` (same pattern as `UIFormOutliner`). Thin public facades on the orchestrator keep `UIFormPalette`, `UIForm`, `UIPickableFormRenderer`, and outliner call sites stable. No Host interfaces required for R1–R3.

## Residual / follow-ups

- Optional further peel of states chrome / ctor mount if the orchestrator grows again.
- Gizmo toolbar overlay — Block M/K.
- Shared-dock migration for form editor — separate track if ever desired.
- Re-enable IK/Physics UI under Block I with FS-coherent design.

## Related

- Structure rules: [`code-organization.md`](code-organization.md)
- Film orchestrator analogue: [`film-shell.md`](film-shell.md)
- Port checklist Block M / I: [`../plans/cml2-to-cml3-port-roadmap.md`](../plans/cml2-to-cml3-port-roadmap.md)
