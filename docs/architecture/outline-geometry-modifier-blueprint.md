# Outline (Geometry) modifier — blueprint

> **Status:** **Blueprint, decisions D-OG1 to D-OG14 signed off in conversation. OG0 ✅ (read-only and two spikes, section 10; D-OG8 mapping and the CPU question settled there). No code phase implemented yet.** Phases **OG0–OG10**. One phase per request; every phase ends with a check and a verification list for the user. Mark each finished phase with ✅ here.
> Related: [outline-modifier-blueprint.md](outline-modifier-blueprint.md) (the modifier that exists today: table, composition, renderer), [modifier-effects-architecture-blueprint.md](modifier-effects-architecture-blueprint.md) (capabilities), [how-to-modifier.md](how-to-modifier.md) (authoring contract), [how-to-modifier-limb-scope.md](how-to-modifier-limb-scope.md), [color-modifiers-blueprint.md](color-modifiers-blueprint.md) and [enchant-glint-modifier-blueprint.md](enchant-glint-modifier-blueprint.md) (redraw precedents), [mob-limb-scope-blueprint.md](mob-limb-scope-blueprint.md), [bobj-soft-transparency-blueprint.md](bobj-soft-transparency-blueprint.md) (bone filter over BOBJ draws).

## 1. Problem

The Outline modifier draws the outline as a **screen-space post-process**: the model is redrawn into a mask and three full-screen passes (occupancy tiles, horizontal, composite) build the halo. That gives a constant thickness in pixels, rounded corners and support for every form, and after the optimization of the series (tiles, per-zone radius, fused search) it costs about 1 ms of GPU per frame. Three things it cannot give:

- **Glow and shader-pack integration.** The halo is composited after the scene; it does not go through the geometry pipeline, so it cannot carry emission, PBR or the effects of other modifiers.
- **Fog and real depth.** It ignores fog (neither the mask nor the composite read it).
- **A "true outline" look of the model volume**, drawn in the world as geometry.

## 2. Idea

A second modifier, **Outline (Geometry)**, that builds the outline as **geometry in the world**: for every cube of the model, one extra closed box slightly inflated and turned inside out (a "negative volume"), so back-face culling leaves only the rim that peeks out past the silhouette. The existing modifier keeps its id and behavior and is renamed in the UI **Outline (Visual)**.

The idea (not the code) comes from the outline of an external BBS fork (branch `3.5`). See section 9 for what was read there.

## 3. Decisions

| # | Decision |
|---|---|
| D-OG1 | **Two modifiers, not a mode.** *Outline (Visual)* keeps the id `bbs:outline` and its data; only its display name changes (22 languages). *Outline (Geometry)* is a new type with its own id (`bbs:outline_geometry`), panel and renderer. Saved films are untouched. |
| D-OG2 | **Geometry is offered first** in the add-modifier menu ("default from now on"). New modifiers are Geometry; nothing existing changes type. |
| D-OG3 | **No fork code is copied.** The fork is LGPL-3.0-or-later and this repo is MIT; copying would make those files LGPL. The ideas are reimplemented here from scratch (cube shell, cached buffers, two passes, alpha mask). |
| D-OG4 | **Unsupported forms draw no Geometry outline**, with no fallback to Visual, for now. The panel shows a notice (the `syncFormNotice` route of the modifier panels). |
| D-OG5 | **Initial scope: cubic model forms and mob forms.** Billboard, label, BOBJ and emoticons wait for the final phases and only if the prototypes convince (section 8). For forms with geometry but no cubes: alpha mask (flat forms) and normal-extrusion hull in a vertex shader (BOBJ) are investigated, not promised. |
| D-OG6 | **Scopes** FORM and LIMB, the same selector as Visual. No Replay. Propagation as in Visual (D-O6): a Form-scope Geometry covers the subtree, nearest owner wins. |
| D-OG7 | **Colors are per modifier, not per limb or bone.** One main color (with alpha) for every limb of the scope, as in Visual. Different colors on different limbs come from stacking modifiers with Limb scope. |
| D-OG8 | **Per-face colors (orientation).** Six optional colors per modifier — front, right, back, left, top, bottom, in the local space of each cube — each one **follows the main color** until it is set, plus one "all follow main color" button. Hard color per face in v1. **Mapping settled in OG0 (section 10): by the physical side** — the shell face whose outward normal is the left of the cube takes the "left" color, and so on; the visible rim then shows the color of the side it lies on (left silhouette edge: left color), which is the look of the fork screenshot. Smooth blending (OG4b) is a vertex-color blend at the corners where two faces meet, decided after seeing the hard version. |
| D-OG9 | **Width in model space.** Geometry thickness is measured in the model (it gets thinner with distance). Visual keeps constant pixels. Different on purpose. |
| D-OG10 | **Nesting, Geometry.** Several Geometry modifiers on a form nest: one shell each, inflate accumulated in **stack order**; the first is **next to the form** and every following one wraps the previous. Reordering the stack changes the nesting. Drawn from the outermost to the innermost. |
| D-OG11 | **Nesting, Visual (change of the current behavior).** Several Visual outlines on the same limb start **both at the silhouette edge** and extend outwards; where they overlap, the one **lower in the stack is drawn on top**. No concentric bands. This replaces "last modifier wins per limb" (D-O3 of the Outline blueprint) with "all of them draw, stack order decides overlaps". The shader choice per pixel changes from "frontmost by depth, lowest id" to stack order among same-limb styles. |
| D-OG12 | **No mixed nesting.** Visual and Geometry never nest into each other: they draw independently (Geometry in the world, Visual composited after the scene, so Visual ends on top). The panels say so. |
| D-OG13 | **Parameters of the fork kept:** small-block filter (a cube fully enclosed by larger ones, below a size in model pixels, gets no shell; 0 disables), omitting inner faces between cubes (welds / face culling), alpha mask (no shell where the texture is transparent). Decal cubes are skipped. Exact names and defaults in OG1. |
| D-OG14 | **Glow is a later, separate phase (OG8)** and reuses the glow of this repo (`ModelGlowRenderer.capture` into a `GlowView`: HDR target, visibility filter, half-resolution separable blur, additive composite after the shader pack), not the LabPBR emission route of the fork. Render layers (color masks or glint only on outlines) are **out of this series**; the shell draw takes a shader supplier so a later series can reuse it. |

## 4. Parameters (Geometry)

| Parameter | Type | Default | Notes |
|---|---|---|---|
| `enabled` | bool (package row) | on | As every modifier. |
| `color` (r/g/b/a) | float, keyed | white | Main color; the keyed color of the Visual outline (D-O8). |
| `width` | float, keyed | decided in OG1 | Model pixels; a quarter-pixel step like the fork is the candidate. |
| `face_*` ×6 | color, optional | follow main | Front, right, back, left, top, bottom. Keying decided in OG1 (four float channels each would add 24 tracks; a per-modifier toggle is the alternative). |
| `min_block` | float | 0 | Small-block filter in model pixels; 0 off. |
| `omit_inner` | bool | on | Omit inner faces between cubes. |
| `alpha_mask` | bool | on | Respect transparent texture areas. |
| `glow` | float | off | OG8. |

The shared Limb-scope selector and the "?" catalog entry follow `how-to-modifier.md`.

## 5. Design

**Domain (main source set, zero `net.minecraft`).** `OutlineGeometryStyle` (resolved parameters of one layer), `OutlineGeometryTable` (limb to an **ordered list** of layers; unlike `OutlineTable` it keeps every contribution, in stack order), the cumulative-inflate rule of D-OG10 as pure functions, `OutlineGeometryModifier` + type, exposed variables, pure check `tools/check_outline_geometry.py`.

**Adapters (client).**
- `OutlineShellBuilder`: per cube, the inflated inverted box in model-root space with the cube/group transforms of the base pass (the same group matrices as `applyGroupTransformations`), per-face quads with the six colors, alpha-mask rectangles and the filters of D-OG13.
- `OutlineShellCache`: **one static shell VAO per group, in group space, built once per model** (cubes are rigid inside their group, so animation is only the group matrix, exactly like the body VAOs); keyed by the model, the style (width, filters) and, for the alpha mask, the texture. Nothing is rebuilt per pose (section 10).
- `OutlineShellPass`: two passes per layer — color (blend on, depth write off, depth test and back-face culling on, fog-aware program) and a depth-only pass afterwards so shader packs do not classify the rim as sky. Skipped in the Iris shadow pass and in picking.
- Executors per form family: cubic model (OG3), mob (OG7), others as decided (OG9). The draw goes before the base model of the form, like the Visual capture hooks (`captureModel` in `ModelFormDrawPipeline`, `captureLayer` in `RenderLayerMixin` and `FramebufferFormRenderer`).
- Panel (`UIOutlineGeometryModifierPanel`), client descriptor, notice for unsupported forms.

**Visual (OG6).** `OutlineTable` stops replacing the style of a limb: it keeps an ordered list per limb; the renderer assigns the layers an order and the composite picks, among the candidates of a pixel, the one with the lowest stack position (instead of the lowest id by depth). The cost of the pass must not rise; measured with the profiler recipe of the optimization series.

## 6. Phases

One phase per request. *Level* is the reasoning level advised for the phase.

| Phase | Level | Content | Done when |
|---|---|---|---|
| **OG0** ✅ | **Medium** | Read-only plus two spikes (results in section 10). Read: the structure of `Model` (cubes, groups, pivots, rotations, inflate), how cubic and mob forms are drawn, the hooks above, how the Iris shadow pass, picking and offscreen paths are skipped, which vanilla core program takes fog. Spikes (throwaway, not committed): (1) CPU cost of rebuilding the shell of an animated cubic model each frame; (2) the shell-face-to-color mapping on a rotated cube. Results written here. | Open questions of sections 7 and 8 answered and D-OG8 mapping settled. |
| **OG1** | **Medium** | Domain only: style, ordered table, cumulative inflate, the modifier and type (registered, serializable, no UI, no render), parameter ids and variables, pure check. | The check passes; a modifier can be created and saved. |
| **OG2** | **Medium** | The rename of the existing one in the UI ("Outline (Visual)"), the new type's descriptor and panel skeleton (color, width, six face colors), the menu order, and the strings in **22 languages** (reviewed per language). | Both modifiers appear and the old ones open unchanged. |
| **OG3** | **High** | Cubic model, FORM scope: shell builder, cache, the two passes, color, width, fog, skips. No nesting, no filters. | A Geometry outline on a cubic model next to a Visual one; with and without Complementary r5.8.1. |
| **OG4** | **High** | LIMB scope on cubic models; nesting in stack order (D-OG10); the six face colors (hard). **OG4b** (decided after seeing it): smooth blending by view angle. | Nested outlines change with the stack order; face colors follow the model when it rotates. |
| **OG5** | **Medium** | The filters of D-OG13: small-block filter, inner faces, alpha mask, decal cubes. | Filters visible and toggleable; no change when off. |
| **OG6** | **High** | Visual combination (D-OG11): ordered table per limb, composite pick by stack order, check and profile. | Two Visual outlines on one limb both draw; the lower one on top; cost not worse than before. |
| **OG7** | **High** | Mob forms (FORM scope; limb scope as the research of OG0 allows): shell from the vanilla model cuboids, drawn bone by bone like the Visual route. | A Geometry outline on a mob. |
| **OG8** | **High** | Glow of the shell through `GlowView`. | A glowing Geometry outline with and without a shader pack. |
| **OG9** | **Research** | Only if the prototypes convince: flat forms (alpha mask) and BOBJ / emoticons (normal-extrusion hull in a vertex shader over the existing VAO and bone filter). Decide per form: implement, limit or drop. | A decision per form recorded here. |
| **OG10** | **Low** | Closure: docs rows (README), how-to note, checklist verified. | Checklist verified. |

## 7. Verification (every phase adds its own)

- A Geometry and a Visual outline on the same model: both draw; Visual on top.
- Reordering the stack changes the nesting of Geometry outlines and the overlap of Visual ones.
- Width at different distances: Geometry thins, Visual stays constant in pixels.
- Fog: the Geometry outline fades with the fog.
- A form without support shows no outline and the notice.
- Picking and the Iris shadow pass draw nothing.
- Face colors on a rotating cube and on a rotated bone; "all follow main color".
- Language switching of every new label and tooltip.
- Cost: GPU and CPU of Geometry versus Visual on the same scene (the fork's rebuild per pose is the thing to watch).

## 8. Risks and open points

- **CPU of the shell:** settled by design in OG0 (section 10): a static shell per group, built once per model, drawn with the group matrices. What remains is the number of draw calls (two passes × groups × layers).
- **Face-color mapping:** settled in OG0 (by physical side). Note that in an orthographic or very distant view the whole rim comes from the far face (the back color shows all around); in a perspective view each edge shows its own side.
- **Cube-only.** Billboard, label, image, item, block, structure, BOBJ and emoticons have no cube shell. The alpha mask and the normal-extrusion hull are research (OG9), with the risk of gaps on hard normals.
- **Change of semantics in Visual (D-OG11):** old films with two Outline modifiers on the same limb currently show the last one only; they would show both. Accepted by decision; mention in the closure notes.
- **Stack order and independence (D-OG12):** a user may expect Visual and Geometry to nest; the panels say they do not.
- **Iris:** the two-pass depth write and the fog-aware program must be proved with a pack (OG3).
- **Translations:** every new key in the 22 languages with real translations; uncertain ones are reported.

## 9. What was read in the fork (external repository, branch `3.5`)

Read through the GitHub pages (README, `OutlineGeometry`, `OutlineRenderer120`), not by running it. Ideas used, no code:
- A closed inflated inverted box per cube, back-face culling leaves the rim; width as `0.25 × width / 16` blocks; no special corner logic.
- Buffers cached in model-root space, matrices applied at draw; invalidation by a geometry hash; two passes (color without depth write, then depth only); skipped in the Iris shadow pass.
- Alpha mask per face (rectangles), decal filter, welds by face name, small-block filter.
- Glow through the vanilla entity program with a 1×1 generated texture and LabPBR emission, only with Iris; otherwise a solid color. Not used here (D-OG14).
- Per-face colors: not in the README nor in `OutlineGeometry` of that branch. A screenshot supplied by the user shows an Outline section with enable, color, width (1), glow (254), a vanilla-glow toggle, face culling, a non-outlined block size (4), an overlay toggle and an advanced section with six color pickers (front, right, back, left, top, bottom) and an "all follow main color" button; in the scene the left rim is blue and the right one red. The labels were read from Chinese in the image and are the author's reading. The meaning of the "overlay outline" toggle is unknown and is not part of this series. The feature may not be pushed to the public repository yet.

## 10. OG0 findings ✅ (read-only and two spikes, November 2026)

Method: read of the cubic model data and renderers, `ModelFormDrawPipeline`, the Visual outline hooks, the mob renderer and its `ModelPart` mixin, the BBS shaders; plus a throwaway ray simulation (not committed) of which face of an inverted inflated box is visible at the rim. Nothing was run in game.

**Cubic model data.** A `ModelGroup` holds `cubes` (`ModelCube`: `origin`, `size`, `pivot`, `rotate` Euler applied Z then Y then X, `inflate`, six `ModelUV` faces) and `meshes` (`ModelMesh`, free-form). Group transforms are `ICubicRenderer#applyGroupTransformations` (offset, translate, pivot, rotate, scale), applied by `CubicRenderer#processRenderModel`. Groups carry `visible`, `color`, `lighting` and `piece`. A cubic model may also hold meshes and a third model type exists (`SceneModel`); **the shell covers cubes only**, a group with meshes only gets none, and `SceneModel` and BOBJ are unsupported (D-OG4).

**How a cubic model is drawn.** `ModelInstance#render` takes a shader supplier. When the model has no shape keys (and is not on the CPU path) every group has **its own static `ModelVAO`** (`getVaos()`), built once in `CubicVAOBuilderRenderer`, and `CubicVAORenderer#renderGroup` draws it with the group matrix. Otherwise a CPU `BufferBuilder` path draws the cubes. The existing Visual outline simply calls `model.render(..., BBSShaders::getOutlineMask, ...)` again (`ModelFormDrawPipeline`), restricting limbs with `ModelPoseSnapshot#restrictVisible`.

**Spike 1 — CPU cost: settled by design.** The fork rebuilds its shell when the pose changes. Here that is unnecessary: cubes are rigid inside a group, so the shell of a group is static in group space. Build **one shell VAO per group once per model** (36 vertices per cube) and draw it with the same group matrix through a second `ICubicRenderer`, independent of shape keys. Per frame the cost is the draw calls: two passes per layer and group, about twice the body draws of the model. If that proves too many for forms with many groups, batching the shells with per-vertex group matrices (the idea of `BOBJGpuSkinning`) is the later alternative; not needed to start. **To measure in OG3**, not here.

**Spike 2 — face-color mapping: settled.** Ray simulation of the inverted inflated box (offset 0.1) against the body cube, counting which shell face is visible at the rim:

| View | Faces at the rim |
|---|---|
| front, orthographic | back 100% |
| front, perspective (distance 8 or 3) | left, right, top, bottom 25% each; back 0% |
| turned 35°, orthographic | back 54%, left 46% |
| turned 35°, perspective | back 22%, left 27%, top 25%, bottom 25% |
| turned 35°, pitch 25°, perspective | back 35%, left 35%, bottom 30% |
| side 90° / back 180°, orthographic | left 100% / front 100% |

In perspective the far face margin hides behind the body, so each silhouette edge takes the color of the **side it lies on**; in an orthographic view the rim comes from the far face. Mapping by the physical side (the shell face with outward normal −x is "left", etc.) reproduces the fork screenshot (left edge in the left color, right edge in the right color). Hard colors per face already give a view-dependent look; the corners where two faces meet change color abruptly, which is what the optional vertex-color blend of OG4b would soften.

**Where the draw hooks in (cubic).** `FormRenderer#render` opens the outline scope for each form (`ModelOutlineRenderer#begin`, skipped for picking and for the Iris shadow pass); `ModelFormDrawPipeline#renderGeometry` draws the body (`meshDraw`, possibly through the soft queue) and then the Visual capture (`captureModel`, only when `stencilMap == null`). The Geometry color pass goes **before** the body and the depth-only pass **after** it, with the same skips (`stencilMap != null`, `isIrisShadowPass`). **Open:** a soft form or a No-shading form defers its body to a back-to-front queue (`softDraw.submit`); the shell must be queued the same way or skipped. OG3 starts with the plain path and records what the queues need.

**Mob forms.** The mob is drawn by the vanilla renderer; `ModelPartMixin` already links the `ModelPart` hierarchy (`MobModelPart`) and `MobSkeleton` finds the roots, and `MobFormRenderer` routes layers and limbs for the Visual outline (`route`, `captureLayer`, `MobLimbFilter`). The vanilla `ModelPart` holds `Cuboid`s with public bounds (to confirm in OG7) in a private list that needs an accessor. A mob shell is therefore emitted **per frame, immediately**, from the cuboids with the current matrix (a vanilla mob has few cuboids, so the cost is small), not cached. Layers that vanilla draws outside `ModelPart` (armor, held items) stay out of v1.

**Fog and shader packs.** BBS already has the fog include `bbs_model_fog.glsl` (`ViewRotationMat`, `FogShape`) used by `model.vsh`, so an own program with a position-color vertex and the fog of the include is straightforward without a pack. **Not verifiable by reading:** what a pack does with a custom BBS program and with the depth-only pass; the Enchant Glint audit (G5) chose vanilla programs under a pack for that reason. OG3 decides by testing with Complementary r5.8.1, and may use a vanilla position-color program under a pack.

**Alpha mask.** `ModelCube` has per-face `ModelUV`, and textures resolve per material (`ModelInstance` material textures, `BoneTextures#resolve`), so the mask is keyed by texture; deferred to OG5 as planned.

**Consequences for the plan.** D-OG8 mapping and the CPU question are closed. OG3 gains two explicit open items (soft/No-shading queues; behavior under a pack) and OG7 one (cuboid access). No decision of section 3 changes.
