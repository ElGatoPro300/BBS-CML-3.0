# Form / shared gizmo modes + gizmo toolbar (2.2 → 3.0)

Status: **G7 done** — form + film gizmo strips landed (G0–G7).  
Branch: current feature / master as agreed when coding starts.  
Functional spec: [BBS CML Edition 2.2](https://github.com/ElGatoPro300/BBS-CML-EDITION) `Gizmo.Mode`, form gizmo toolbar, translate cones.  
Structural base: keep 3.0 FS-derived `ui/utils/Gizmo*` (not 2.2 monolith).  
Deep-dive: [`../architecture/form-shell.md`](../architecture/form-shell.md), [`../architecture/film-shell.md`](../architecture/film-shell.md).  
Roadmap: Block **M** form strip ✅; Block **K** film gizmo strip ✅ (viewport/timeline toolbars still open).

---

## Decisions (locked — G0)

| # | Decision |
|---|----------|
| Q1 | Arrow tips are **visual mesh only**; keep current 3.0 axis/box hit + drag math. |
| Q2 | **Hybrid draw-mode + hotkey cycle** (see [Hotkey hybrid](#hotkey-hybrid-grs) below). |
| Q3 | Include **TOP** (trackball) in form toolbar v1. |
| Q4 | **TARGET** like 2.2 — cycle form-transform vs pose/body-part gizmo; wire to existing outliner / `FormEditorGizmoController` body-part toggle (not a second parallel state). |
| Q5 | Persist toolbars + related prefs in **`BBSSettings`**. |
| Q6 | **Form + shared core first** (G1–G6); film strip = **G7** later (reuse Values/menus/mode). |
| Q7 | `GizmoDrawMode` filters handles; `gizmoShow*` remain master element toggles (especially under Combined). |
| Q8 | Port **`gizmoTranslateSpeed`** + toolbar context menu with the rest of the prefs. |

### Hotkey hybrid (G/R/S)

Verified facts:

- **2.2:** first G/R/S that *changes* `Gizmo.Mode` only switches draw mode (no axis edit yet); further presses while already in that mode cycle **X → Y → Z** and run the modal edit (`UIPropTransform.enableMode`). Free/screen move is a separate path (`enableFreeTranslation`), not the 4th G in that cycle. Separate **C** key sets Combined draw mode.
- **3.0 today:** `TransformGesture.enableMode` already cycles `HotkeyTarget` — for translate with ray: **SCREEN → X → Y → Z** (so the first G feels like “all / screen” move). No `GizmoDrawMode` yet.

**Locked 3.0 behavior (developer preference + 2.2 hybrid):**

1. Pressing G / R / S when the current `GizmoDrawMode` is *not* that op’s mode → **`setMode` only** (switch visible handles; no new axis edit). Matches 2.2 first-press.
2. Further presses of the same key while already in that draw mode → cycle gesture targets with **axes first**, special last:
   - **G (translate):** X → Y → Z → **SCREEN** (screen / “all axes at once” — today’s first-G feel, moved to 4th press).
   - **S (scale):** X → Y → Z → **ALL** (uniform) — same “axes then special” order (today starts with ALL).
   - **R (rotate):** X → Y → Z → VIEW → SPHERE (when ray allows) — axes first; view/sphere after.
3. Implement by reordering `HotkeyTarget.steps(...)` and coupling `enableMode` to `Gizmo.setMode` / `GizmoDrawMode` (do not grow a second parallel key path).
4. Add **`TRANSFORMATIONS_COMBINED` (C)** → set Combined draw mode (toolbar Combined button uses the same API).

---

## Product goal

Bring missing **2.2 gizmo UX** into 3.0 while **keeping** the current FS-based gizmo (cleaner structure, fixed bugs, working move logic):

1. **Draw modes** — exclusive / combined display of translate / rotate / scale handles (and Combined / Trackball-Top), switchable like 2.2.
2. **G / R / S (+ C)** — hybrid: first press switches draw mode; repeats cycle axes then special target (see Decisions).
3. **Translate axis style** — shaft + cone/arrow tips from 2.2, without changing 3.0 axis drag / hit math.
4. **Form-editor gizmo toolbar** — configurable strip (order / hide), mode buttons, size / thickness / translate-speed menus, TARGET (body-part vs form transform), customize overlay.

**Out of scope for this plan’s first land (unless Phase 2 expands):**

- Full Block **K** film chrome (viewport toolbar, timeline toolbar docks). Film **gizmo** bar may reuse shared pieces in a later wave.
- Blind port of 2.2 `Gizmo.java` (~1893 LOC) or `ui/utils/gizmo/*` ray stack.
- Full 2.2 `gizmoStyle` style matrix (0/1/2 labyrinth) — prefer one clean arrow style + optional later polish.
- Shared-dock migration for form editor.

---

## Gap summary (verified)

| Area | 2.2 | 3.0 today |
|------|-----|-----------|
| Core gizmo | Monolithic `Gizmo` + modes | FS `Gizmo` + `GizmoHandleLayout` / `GizmoDrag` / `GizmoInteraction` (~1163 LOC already) |
| Display policy | `Gizmo.Mode` {TRANSLATE, SCALE, ROTATE, COMBINED, TOP} via `setMode` | Per-element flags `gizmoShowTranslate/Scale/Rotate/ViewRotate/Sphere` (all-on combo) |
| G / S / R | `enableMode` → `setMode` then axis cycle X→Y→Z | Keys → `HotkeyTarget` cycle (translate starts **SCREEN** first); no draw-mode coupling yet |
| Combined hotkey | `TRANSFORMATIONS_COMBINED` (C) | **Missing** |
| Translate mesh | Shaft + `Draw.cone` tips | Bars / boxes in `GizmoHandleLayout` (no `Draw.cone`) |
| Form toolbar | `ValueFormEditorGizmoToolbar` + buttons + overlay + mount in `UIFormEditor` | **Absent** (outliner has body-part gizmo toggle only) |
| Film toolbar | `ValueGizmoToolbar` + strip | **Absent** (Block K) |
| Toolbar chrome | `IIconToolbarValue`, `UIIconToolbarOrderEditor` | **Absent** |
| Prefs | `gizmoDefaultMode`, `gizmoStyle`, `gizmoTranslateSpeed`, horizontal flag | Partial FS prefs only (size/thickness/opacity/show-*) |
| Form wiring | Inline toolbar on monolith `UIFormEditor` | `FormEditorGizmoController` (R3); orchestrator must not re-inflate |

Strings for film/form gizmo tooltips exist in 2.2 (`bbs.ui.film.gizmo.*`, form toolbar hint); 3.0 has transform keys but **not** the gizmo-toolbar `UIKeys` / locale set yet.

---

## Design principles

1. **Per-wave 2.2 → 3.0 port method (mandatory)** — each implementation wave starts by **reading the matching 2.2 sources** (local clone / GitHub), extracting the behavior, math, settings, and UI contracts to reuse. Prefer **adapting and refactoring** that logic into 3.0’s FS gizmo / orchestrator shape over inventing parallel algorithms. Fix inconsistencies when 2.2 and 3.0 disagree (document the choice in the wave notes). **Do not** paste whole 2.2 god-files; **do not** ignore 2.2 and rewrite from scratch “for cleanliness” when a clean lift+split exists.
2. **2.2 = functional + structural seed** — UX, mode rules, toolbar Values, cone tips, menus, and key hybrid come from 2.2; class boundaries follow 3.0 (`GizmoHandleLayout`, collaborators, soft LOC).
3. **Separate gesture vs draw mode** — `TransformOp` (modal drag) ≠ `GizmoDrawMode` (which handles are drawn when idle). Wire them carefully so FS drag stays intact.
4. **Panel = orchestrator** — new `FormEditorGizmoToolbar` (or similar) collaborator; thin facades on `UIFormEditor`.
5. **Peel visuals** — cone/arrow mesh and mode filter must not grow `Gizmo.java` further; extract helpers / policy (often by peeling 2.2 draw helpers into 3.0 pass/layout classes).
6. **Value + IKey** — toolbar order/hidden via `Value`; all labels through `UIKeys` + full locale parity (port strings from 2.2 locales where they already exist, then fill gaps).
7. **Share with film later** — mode enum, cone tip helper, size/thickness/speed menus, and generic toolbar value/editor are Block K reusable pieces.

### Per-wave research checklist

Before coding a wave, list 2.2 paths + 3.0 insertion points (short bullets in the PR / wave note):

| Wave | 2.2 seeds (start here) | 3.0 land |
|------|------------------------|----------|
| **G1** | `Gizmo.Mode`, `setMode` / `getMode`, `gizmoDefaultMode` | FS `Gizmo` + `GizmoHandleLayout` filter + `BBSSettings` |
| **G2** | `UIPropTransform.enableMode` + first-press early-return; `Keys.TRANSFORMATIONS_*` | `TransformGesture` + `HotkeyTarget.steps` reorder + Combined key |
| **G3** | `Draw.cone`, translate shaft/tip draw in `Gizmo` | `Draw`/`GizmoMesh` + move tips in `GizmoHandleLayout` only |
| **G4** | `ValueGizmoToolbar`, `ValueFormEditorGizmoToolbar`, `IIconToolbarValue`, size/thickness/speed menus + prefs | `settings/values/ui/*`, `BBSSettings`, shared context menus |
| **G5** | `UIFormEditor` gizmo toolbar mount, `FormEditorGizmoToolbarButtons`, overlay, TARGET cycle | New form collaborator(s); do **not** re-inflate orchestrator |
| **G6** | — (docs) | Roadmap + `form-shell.md` |
| **G7** | Film `GizmoToolbarButtons` + film controller strip | Film shell reuse of G4 Values |

---

## Proposed architecture

### Shared (adapter / client utils)

| Piece | Role |
|-------|------|
| `GizmoDrawMode` | Enum: TRANSLATE, SCALE, ROTATE, COMBINED, TOP (names align with 2.2 UX; implement on FS core) |
| Mode filter | Policy used by `Gizmo` / `GizmoHandleLayout`: mode ∩ `gizmoShow*` flags ∩ `Mask` |
| `Gizmo` API | `getMode` / `setMode` / default from `gizmoDefaultMode` (new setting) |
| Arrow tip draw | Port `Draw.cone` (or dedicated `GizmoMesh`) + use in **move** handle layout only; keep existing stencil indices / drag projection |
| Context menus | `UIGizmoSizeContextMenu`, `UIGizmoThicknessContextMenu`, `UIGizmoTranslateSpeedContextMenu` (shared film/form) |
| Toolbar data | `IIconToolbarValue`, `ValueGizmoToolbar`, `ValueFormEditorGizmoToolbar` (+ TARGET + legacy migration) |
| Order UI | `UIIconToolbarOrderEditor` + form/film overlay panels |

### Form editor

| Piece | Role |
|-------|------|
| `FormEditorGizmoToolbar` (collaborator) | Build strip, rebuild on Value callback, active-state from `GizmoDrawMode`, RMB customize, anchor next to left rail |
| `FormEditorGizmoToolbarButtons` | Icon / tooltip map |
| `UIFormEditorGizmoToolbarOverlayPanel` | Customize overlay |
| `FormEditorGizmoController` | Optional: TARGET cycle stays coordinated with outliner body-part gizmo toggle |
| `UIPropTransform` / `TransformGesture` / `HotkeyTarget` | G0 hybrid: `setMode` on first press; reorder steps axes→special; add Combined key |

### Explicitly do **not** port

- Entire 2.2 `Gizmo.java` draw switch / style labyrinth as one blob.
- 2.2 `ui/utils/gizmo/GizmoController` / `GizmoRayFrame` stack if superseded by 3.0 FS interaction.
- Mounting toolbar logic as hundreds of lines back into `UIFormEditor`.

---

## Implementation waves

| Wave | Work | Depends | Effort (guide) |
|------|------|---------|----------------|
| **G0** | Lock Phase 2 answers; update this plan “Decisions” | — | **Done** |
| **G1** | `GizmoDrawMode` + `setMode` filter on FS handles; setting `gizmoDefaultMode`; wire **C** → Combined | G0 | **Done** |
| **G2** | Hotkey hybrid: couple `enableMode` ↔ draw mode; reorder `HotkeyTarget.steps` (axes→special) | G1 | **Done** |
| **G3** | `Draw.cone` (or helper) + translate arrow tips in `GizmoHandleLayout`; hitboxes unchanged | G1 | **Done** |
| **G4** | Shared Values + `IIconToolbarValue` + size/thickness/**translate-speed** menus + prefs | G0 | **Done** |
| **G5** | Form collaborator strip (incl. TOP + TARGET) + overlay + i18n + dual-sidebar anchor | G2–G4 | **Done** |
| **G6** | Docs: Block M rows + `form-shell.md`; note film twin for Block K | G5 | **Done** |
| **G7** | Film `ValueGizmoToolbar` strip reuse | G4–G5 | **Done** |

Suggested coding order: **G1 → G2 → G3 → G4 → G5 → G6 → G7**. Plan complete for form+film gizmo strips; remaining Block K = viewport/timeline toolbars (separate).

### G1 wave notes

- 2.2 seeds: `Gizmo.Mode` / `setMode` / lazy `gizmoDefaultMode` apply; C → `setMode(COMBINED)`.
- 3.0 land: `GizmoDrawMode` + `Gizmo.getMode`/`setMode`; filter via `Element.isVisible()` ∩ mode; setting under `gizmos` category.
- Inconsistency: default mode **Combined (3)** so existing 3.0 all-handles UX is preserved; 2.2 defaulted to Translate (0).

### G2 wave notes

- 2.2 seeds: `UIPropTransform.enableMode` early-return when `setMode` changes mode; axis cycle while editing.
- 3.0 land: `TransformGesture.enableMode(op)` calls `Gizmo.setMode(fromTransformOp)` first; `HotkeyTarget.steps` = axes then SCREEN/ALL/VIEW·SPHERE.
- Cancel/ESC does **not** revert draw mode (stays on last G/R/S/C choice). Handle-drag overloads unchanged.

### G3 wave notes

- 2.2 seeds: `Draw.cone`, translate tip length 0.35 / 0.18 with scale cubes, tipRadius = axisOffset×2.4.
- 3.0 land: `Draw.cone` + `HandleSink.cone` (default no-op); visual sink draws cones; stencil stays boxes only.
- Tip shorter when Combined shows move+scale to reduce cube overlap.

### G4 wave notes

- 2.2 seeds: `IIconToolbarValue`, `ValueGizmoToolbar`, `ValueFormEditorGizmoToolbar` (TARGET + legacy body_part/transform migrate), `UIGizmoSize/Thickness/TranslateSpeedContextMenu`, `gizmoTranslateSpeed` pref + drag `/5` multiplier.
- 3.0 land: same Value classes under `settings/values/ui/`; menus under `ui/film/controller/` (shared film/form); `GizmoTranslateSpeed.multiplier()` wired into `TranslateDrag` / `ScreenTranslateDrag` / additive scroll in `UIPropTransform`; prefs registered on gizmos category (`gizmo_translate_speed`, `gizmo_toolbar`, `form_gizmo_toolbar`).
- Adaptations: `resetToDefault` → `BaseValue.reset()` + `isDefault()`; drop `UILabel.wrapping()` (absent in 3.0); config key path `bbs.config.gizmos.*` (not 2.2 `axes`); OrderEditor / strip mount deferred to **G5**.
- Locales: ported `bbs.ui.film.gizmo.size|thickness|translate_speed` + config speed keys; fixed MT “translate=language” contamination on several config titles/comments.

### G5 wave notes

- 2.2 seeds: inline `UIFormEditor` gizmo strip + `FormEditorGizmoToolbarButtons` + `UIFormEditorGizmoToolbarOverlayPanel` + `UIIconToolbarOrderEditor`; TARGET cycle FORM/POSE with model-settings hooks.
- 3.0 land: `FormEditorGizmoToolbar` collaborator (modes → `GizmoDrawMode`, prefs menus, RMB overlay); `UIIconToolbarOrderEditor` under `settings/ui/`; thin mount on `UIFormEditor` + layout hook in `UIFormEditorSidebars.updateStatesEditorLayout`; anchor `forms.x(1F, 8).y(8)`.
- TARGET adaptation (Q4): toggles shared `UIFormOutliner.bodyPartGizmo` (`toggleBodyPartGizmo`) — not a parallel FORM/POSE enum / modelSettingsEditor path (absent in 3.0 dual-sidebar shell). Icon/tooltip: body-part → pose, else transform.
- Locales: `FILM_GIZMO_POSE|TARGET|TRANSFORM`, `FORMS_EDITOR_GIZMO_TOOLBAR_HINT`, `bbs.config.gizmos.form_gizmo_toolbar(+-comment)`.

### G6 wave notes

- Updated [`form-shell.md`](../architecture/form-shell.md): gizmo toolbar in scope + responsibility table; residual = film twin G7 / Block K.
- Updated [`cml2-to-cml3-port-roadmap.md`](cml2-to-cml3-port-roadmap.md) Block M strip/overlay ✅; Block K shared menus/Values annotated for G7 reuse (film mount still 🔳).
- `PROJECT-STRUCTURE` form-shell blurb refreshed (toolbar no longer “deferred”).

### G7 wave notes

- 2.2 seeds: `UIFilmPreview` inline gizmos strip + `GizmoToolbarButtons`; `editorGizmoToolbar` + `editorGizmoToolbarHorizontal`; settings UI OrderEditor (no dedicated film RMB overlay in 2.2).
- 3.0 land: `FilmGizmoToolbar` collaborator + thin mount on `UIFilmPreview` (top-left `x(4).y(4)`); `GizmoToolbarButtons`; `UIFilmGizmoToolbarOverlayPanel` (RMB customize — G5 parity); `editorGizmoToolbarHorizontal` in `BBSSettings`.
- Reuse: G4 Values/menus/`GizmoDrawMode`; G5 `UIIconToolbarOrderEditor`. No TARGET on film strip.
- Adaptations: peel out of preview (2.2 was monolith-inline); half-transparent idle icons like 2.2 letterbox style.

---

## Phase 0 — Impact (short)

1. **Subsystem:** shared client gizmo utils + form shell (Block M); foundation for Block K.
2. **Likely files:** `Gizmo*`, `Draw`, `BBSSettings`, new `settings/values/ui/*`, new form toolbar collaborators, `UIPropTransform` / `Keys` / `UIKeys` + all locales, form-shell + roadmap docs.
3. **Reuse:** existing `gizmoShow*`, `FormEditorGizmoController`, outliner body-part gizmo toggle, FS drag pipeline.
4. **Blast radius:** all editors using `Gizmo.INSTANCE` (form, film pose, model blocks). Mode + mesh changes are global; toolbar mount is form-first.
5. **Domain vs Adapter:** Values / mode enum = pure Java where possible; draw + UI = adapter/client.

---

## Phase 2 — resolved

See [Decisions (locked — G0)](#decisions-locked--g0). No open product questions for the form+shared track; film strip deferred to G7.

---

## Test plan (when implementing)

- First G/R/S from another draw mode only changes visible handles; repeats cycle **X→Y→Z→special** (SCREEN / ALL / VIEW·SPHERE).
- Mode buttons + **C** set Combined; TOP shows trackball-focused handles.
- Arrow tips on translate axes; picking/dragging axes unchanged vs pre-port 3.0.
- Toolbar: reorder / hide / restore; TARGET cycles form vs pose/body-part; size / thickness / **translate speed** menus persist in `BBSSettings`.
- Film / model-block gizmos: no regress from shared mode default + HotkeyTarget reorder (verify film pose G cycle).
- Locale parity for every new key.

---

## Related

- [`form-shell.md`](../architecture/form-shell.md)
- [`cml2-to-cml3-port-roadmap.md`](cml2-to-cml3-port-roadmap.md) — Block M / K rows
- [`form-editor-shell-refactor-plan.md`](form-editor-shell-refactor-plan.md) — R3 gizmo controller already landed
- 2.2 refs: `Gizmo.Mode`, `UIFormEditor` gizmo toolbar mount (~L589+), `ValueFormEditorGizmoToolbar`, `Draw.cone`
