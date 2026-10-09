# Form editor dual-sidebar + clipboard chrome (2.2 → 3.0)

Status: **in progress** — Phases 1–4 landed (IK gated; outliner+clipboard; dual-sidebar; left body-part split).  
Branch: `**master**`.  
Functional spec: [BBS CML Edition 2.2](https://github.com/ElGatoPro300/BBS-CML-EDITION) `UIFormEditor` / `UIModelForm`.  
Roadmap: Block **M** (form editor UX) in `[cml2-to-cml3-port-roadmap.md](cml2-to-cml3-port-roadmap.md)`. IK full rewrite stays Block **I** (deferred).

## Product goal

Restore the 2.2 form-editor shell ergonomics in 3.0:

1. **Dual sidebars** — left hierarchy / outliner (+ body-part props under the tree), center preview, right form/keyframe inspector.
2. **Visible body-part clipboard icons** — ADD / COPY / PASTE / REMOVE on the outliner header (keep context menus + hotkeys).
3. **Hide Form Editor IK + Physics Chains tabs** for now (bugs / unfinished; full IK/model-suite work is later, toward an FS-coherent design under Block I).

**Out of scope (separate follow-ups):**

- Configurable form-editor **gizmo toolbar** (`ValueFormEditorGizmoToolbar`, overlay) — Block M/K.
- IK solver rewrite / parity with BBS FS / model-suite `UIModelIKPanel`.
- Re-enabling Physics Chains with Block I secondary-physics work (`MODEL_FORM_PHYSICS_UI`).
- Porting changes onto `feature/modifiers-and-variables` (later merge/cherry-pick).

## Agreed decisions (developer + research)


| Topic                 | Decision                                                                                                           |
| --------------------- | ------------------------------------------------------------------------------------------------------------------ |
| Layout                | True dual-sidebar like 2.2, not the current single right stack                                                     |
| `bodyPartEditor`      | **Left** column under outliner split (2.2 ergonomics; can view body-part props + form inspector at once)           |
| Right inspector modes | **FORM** + **KEYFRAME** (drop `BODY_PART` as a right-sidebar mode; selection of a body part drives the left split) |
| Header icons (left)   | ADD, COPY, PASTE, REMOVE, plus keep 3.0 **body-part gizmo** toggle                                                 |
| Sidebar toggle        | One control toggles **both** left + right (2.2 behavior); optional discrete toggles later                          |
| Layout persistence    | Reuse `BBSSettings.editorLayoutSettings` `getSplitSize` / `setSplitSize` keys (no new `uiLayoutPreferences` type)  |
| Class size            | Extract collaborator(s) so `UIFormEditor` does not grow further past ~800 LOC soft limit (already ~1100–1360)      |
| IK                    | Gate via `MODEL_FORM_IK_UI`; **keep** `UIModelIKFormPanel` source for Block I                                      |
| Physics Chains        | Gate via `MODEL_FORM_PHYSICS_UI` (same deferral); **keep** `UIModelPhysicsFormPanel` source                        |
| Gizmo toolbar         | Explicitly deferred                                                                                                |


Suggested split keys (names illustrative):

- `form_editor.tree_width`
- `form_editor.inspector_width`
- `form_editor.outliner_split`

## Current vs target


| Area              | 3.0 after Phase 4                                       | Notes                                             |
| ----------------- | ------------------------------------------------------- | ------------------------------------------------- |
| Sidebars          | Left `forms` + right `rightSidebar`                     | Done (Phase 3)                                    |
| Body part UI      | Left bottom split under tree                            | Done (Phase 4); `BODY_PART` mode remapped to FORM |
| Clipboard         | Header icons + context/keys                             | Done (Phase 2)                                    |
| IK + Physics tabs | Hidden via `MODEL_FORM_IK_UI` / `MODEL_FORM_PHYSICS_UI` | Done (Phase 1 + follow-up)                        |
| Gizmo toolbar     | Missing                                                 | Still out of scope                                |


## Impact analysis (Phase 0)

1. **Subsystem:** Client form palette / form editor shell (`ui/forms/editors`), `UIModelForm` panel registration, layout prefs on `ValueEditorLayout`. Not Film dock; not Domain IK math.
2. **Likely files:**
  - Modify: `UIFormEditor.java`, `UIModelForm.java`
  - Add: `UIFormOutliner.java` (and optionally a thin `UIFormEditorSidebars` / layout helper if needed)
  - Add: `BBSFeatures.java` (or client-side equivalent) with `MODEL_FORM_IK_UI = false`
  - Docs: this plan; roadmap Block M / I notes
  - Locales: only if new tooltips are required (prefer existing `FORMS_EDITOR_CONTEXT_*` keys)
3. **Reuse:** `UICopyPasteController`, existing context menu, `EditorSidebarSizing`, `editorLayoutSettings` split map, `UIKeys.FORMS_EDITOR_CONTEXT_`*.
4. **Blast radius:** Form palette edit mode only. Animation state bottom bar bounds must span between sidebars. Viewport picking / undo must refresh clipboard button enablement.
5. **Domain vs Adapter:** Pure Adapter/UI. No Domain IK changes.

## Proposed approach

### A — Extract outliner collaborator

Create `UIFormOutliner` (orchestrator child of `UIFormEditor`):

- Owns outliner header, `formsList`, vertical splitter, optional `bodyPartEditor` host.
- Owns ADD / COPY / PASTE / REMOVE / body-part-gizmo icons and `updateBodyPartListButtons()`.
- Hosts left resize handle; reports width changes to editor for persistence.
- `UIFormEditor` remains mode/visibility orchestrator + right inspector + preview + states timeline.

Do **not** copy-paste 2.2’s ~2200 LOC `UIFormEditor`.

### B — Dual-sidebar mounting

- Left: `x(0).w(treeWidth).minW(~160)`.
- Right: `x(1F).w(inspectorWidth).minW(~180).anchorX(1F)` — `formEditor` + `keyframeEditorContainer` only.
- Apply `EditorSidebarSizing` to both.
- `updateStatesEditorLayout()`: left bound = left sidebar `ex()` when visible; right bound = right sidebar `x` when visible.
- Floating `toggleSidebar`: show/hide both rails together.

### C — Hide Form Editor IK

Introduce `mchorse.bbs_mod.BBSFeatures` (compile-time gates, 2.2 pattern):

```java
/** Form-editor ModelForm IK tab. Off until Block I (FS-coherent IK / model suite). */
public static final boolean MODEL_FORM_IK_UI = false;
```

In `UIModelForm`:

```java
if (BBSFeatures.MODEL_FORM_IK_UI)
{
    this.registerPanel(new UIModelIKFormPanel(this), UIKeys.FORMS_EDITORS_MODEL_IK, Icons.IK);
}
```

Keep `UIModelIKFormPanel.java` on disk. Leave Physics registered.

## Implementation phases


| Phase | Work                                                                                                    | Effort          |
| ----- | ------------------------------------------------------------------------------------------------------- | --------------- |
| **0** | This plan + roadmap notes                                                                               | Done (research) |
| **1** | Add `BBSFeatures.MODEL_FORM_IK_UI = false` and gate `UIModelForm` IK registration                       | **Done**        |
| **2** | Extract `UIFormOutliner` + clipboard icon row + button enablement (still single sidebar OK for compile) | **Done**        |
| **3** | Split left/right mounting, dual resizers, persist splits, fix states-editor bounds + toggle-both        | **Done**        |
| **4** | Remove/repurpose `InspectorMode.BODY_PART` on the right; wire selection → left body-part split          | **Done**        |
| **5** | In-game verification + imports                                                                          | Auto            |


Suggested commit granularity: Phase 1 alone; then 2; then 3–4; then polish.

## Verification (DoD)

- [ ] `./gradlew compileJava compileClientJava` clean
- [x] Form editor: left tree + right inspector; preview center (Phase 3 compile; in-game smoke recommended)
- [x] Body-part selection shows props in **left** split; form props remain on **right** (Phase 4 compile; in-game smoke recommended)
- [x] Header ADD / COPY / PASTE / REMOVE enable correctly; context + hotkeys still work (Phase 2 compile; in-game smoke recommended)
- [x] Body-part gizmo toggle still works (Phase 2; in-game smoke recommended)
- [x] Both sidebars resize; widths/split survive restart via `editorLayoutSettings` (Phase 3 compile)
- [x] Toggle hides/shows both sidebars; states timeline does not draw under rails (Phase 3 compile)
- [x] ModelForm inspector tabs: Pose / Actions / defaults — **no IK / Physics Chains tabs** (`MODEL_FORM_IK_UI` + `MODEL_FORM_PHYSICS_UI`)
- [ ] Undo/redo + viewport pick refresh clipboard buttons
- [ ] `python tools/organize_imports.py` on touched Java files
- [ ] Smoke at high GUI scale / narrow window (viewport still usable)

## Risks

- `UIFormEditor` already over soft LOC limit — extraction is mandatory, not optional polish.
- Dual min-widths can crush the viewport at 854×480 / large GUI scale — clamp via `EditorSidebarSizing`.
- Leaving `BODY_PART` mode on the right would duplicate editors — remove that mode from the right rail.
- Gating IK UI must not strip serialized IK data from forms (domain untouched).

## Relationship to other docs

- Port checklist Block M / I: `[cml2-to-cml3-port-roadmap.md](cml2-to-cml3-port-roadmap.md)`
- Longer-term IK/processors vision: `[../architecture/cml2-to-cml3-feature-gap-study.md](../architecture/cml2-to-cml3-feature-gap-study.md)` (Domain processors / FS-style suite — **not** this ticket)
- Structure rules: `[../architecture/code-organization.md](../architecture/code-organization.md)`

## Research notes

CLI mode (`agy` + Gemini 3.8 Flash) was used for critique of layout extraction and IK gating. Cursor remains authoritative for FEATURE-RULES and final plan text.