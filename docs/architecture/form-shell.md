# Form editor shell

Orientation for the form palette editor after dual-sidebar UX + shell peels R1–R3 + form gizmo toolbar (plan G1–G5): `UIFormEditor` is an **orchestrator**; dual-rail layout, body-part CRUD, viewport gizmo/pick, and the configurable gizmo mode strip live in focused collaborators. Shared film dock is **not** used here (private dual sidebars by design).

Plans: [`../plans/form-editor-dual-sidebar-plan.md`](../plans/form-editor-dual-sidebar-plan.md) (**done**), [`../plans/form-editor-shell-refactor-plan.md`](../plans/form-editor-shell-refactor-plan.md) (R1–R3 **done**, R4 skipped, R5 docs), [`../plans/form-gizmo-toolbar-port-plan.md`](../plans/form-gizmo-toolbar-port-plan.md) (G0–G6 **done**; film twin = G7 / Block K).

## Scope

| In | Out |
|----|-----|
| `UIFormEditor` orchestration + dual-sidebar layout | Migrating onto shared `EditorLayoutNode` / `DockLayoutHost` |
| `UIFormOutliner`, sidebars, body-part actions, gizmo controller | Film gizmo strip mount (Block K / plan G7) |
| Form gizmo toolbar strip + customize overlay (`FormEditorGizmoToolbar`, OrderEditor) | Full Block K viewport / timeline toolbars |
| IK / Physics tab gates (`BBSFeatures`) | Block I IK/physics suite rewrite; re-enabling gated tabs |
| Undo handler + undo keys | Per-form panel rewrites (`UIModelFormPanel`, etc.) |

## Size gate (post R3 + G5)

| Metric | Approx. LOC |
|--------|-------------|
| `UIFormEditor` | ~870 (soft ~800 — R4 skipped; thin gizmo-toolbar mount only) |
| `UIFormEditorSidebars` | ~290 |
| `FormEditorBodyPartActions` | ~281 |
| `FormEditorGizmoController` | ~226 |
| `FormEditorGizmoToolbar` | ~235 |
| `UIIconToolbarOrderEditor` | ~327 (shared with future film strip) |
| `UIFormOutliner` | ~220 |

## Layout of responsibilities

| Piece | Type | Role |
|-------|------|------|
| Orchestrator | `UIFormEditor` | Wire collaborators; `edit` / `finish` / `switchEditor`; inspector mode; states playhead/sampling; panel registry |
| Outliner chrome | `UIFormOutliner` | Tree list, ADD/COPY/PASTE/REMOVE + body-part gizmo toggle, button enablement |
| Dual sidebars | `UIFormEditorSidebars` | Split persist, left outliner/body split, rail resizers, states insets, toggle-both, `EditorSidebarSizing`; notifies gizmo toolbar on states layout |
| Body-part actions | `FormEditorBodyPartActions` | CRUD, clipboard controller, context menu, setup-face |
| Gizmo / pick | `FormEditorGizmoController` | Viewport click, gizmo/hotkey drag, origins/space; public facades on editor |
| Gizmo toolbar | `FormEditorGizmoToolbar` (+ buttons / overlay / `UIIconToolbarOrderEditor`) | Draw-mode strip, size/thickness/speed menus, TARGET ↔ outliner body-part gizmo, RMB customize; anchored next to left rail |
| Undo | `UIFormUndoHandler`, `UIFormEditorUndoKeys` | Value undo stack + key bindings |
| Preview | `UIPickableFormRenderer` | Stencil pick + gizmo viewport bridge |
| Body-part props UI | `UIBodyPartEditor` | Left-rail props when a part is selected |
| States timeline | `UIAnimationStateEditor` (+ overlay) | Bottom states chrome; still mounted from orchestrator ctor |

Shared gizmo foundation (not form-only): `GizmoDrawMode`, translate cones, `gizmoTranslateSpeed`, `UIGizmo*ContextMenu`, `ValueFormEditorGizmoToolbar` / `ValueGizmoToolbar` in `BBSSettings` — see plan G1–G4. Film strip reuses these in **G7**.

## Dual-sidebar geometry (not shared dock)

Left `forms` (tree + optional body-part split) and right `rightSidebar` (FORM \| KEYFRAME inspector). Widths / outliner split persist via `BBSSettings.editorLayoutSettings`:

- `form_editor.tree_width`
- `form_editor.inspector_width`
- `form_editor.outliner_split`

One toggle hides/shows **both** rails. States timeline insets between rails when open. Gizmo toolbar sits just right of the left rail (`forms.x(1F, 8).y(8)`); may go two-column when the states strip constrains viewport height.

## Feature gates

| Flag | Default | Effect |
|------|---------|--------|
| `BBSFeatures.MODEL_FORM_IK_UI` | `false` | Hides Form Editor ModelForm IK tab; class kept for Block I |
| `BBSFeatures.MODEL_FORM_PHYSICS_UI` | `false` | Hides Physics Chains tab; class kept for Block I |

## Wiring style

Concrete collaborators take `UIFormEditor` (same pattern as `UIFormOutliner`). Thin public facades on the orchestrator keep `UIFormPalette`, `UIForm`, `UIPickableFormRenderer`, and outliner call sites stable. No Host interfaces required for R1–R3 / G5.

## Residual / follow-ups

- Optional further peel of states chrome / ctor mount if the orchestrator grows again.
- Film gizmo toolbar strip (Block K / plan **G7**) — reuse G4 Values + menus + OrderEditor patterns; do not re-inflate `UIFilmPanel`.
- Shared-dock migration for form editor — separate track if ever desired.
- Re-enable IK/Physics UI under Block I with FS-coherent design.

## Related

- Structure rules: [`code-organization.md`](code-organization.md)
- Film orchestrator analogue: [`film-shell.md`](film-shell.md)
- Port checklist Block M / K / I: [`../plans/cml2-to-cml3-port-roadmap.md`](../plans/cml2-to-cml3-port-roadmap.md)
- Gizmo toolbar port plan: [`../plans/form-gizmo-toolbar-port-plan.md`](../plans/form-gizmo-toolbar-port-plan.md)
