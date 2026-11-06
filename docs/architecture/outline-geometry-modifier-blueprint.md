# Outline (Geometry) modifier — blueprint

> **Status:** **Blueprint, decisions D-OG1 to D-OG24 signed off in conversation (D-OG18 to D-OG24 after the first test in game, section 23). OG0 ✅ (read-only and two spikes, section 10; the face-color mapping and the CPU question settled there), OG1 ✅ (domain and type, section 11), OG2 ✅ (panel, descriptor, track subgroups, rename, section 12), OG3 ✅ (cubic model shell, section 13), OG4 ✅ (limb scope, nesting, side colors, section 14); OG4c ✅ (Rainbow mode, section 15), OG5 ✅ (filters, section 16), OG5c ✅ (rainbow clock, section 17, with the `deterministic` toggle, section 18); nothing verified in game yet. OG5d ✅ (the clock while exporting, section 19), OG6 ✅ (Visual outlines in layers, section 20), OG7 ✅ (mob forms, section 21); fix of the shader packs (section 22); OG7a ✅ (interface cleanup, section 24); OG7b ✅ (outline texture, section 25); OG7c ✅ (luminous, section 26); OG7d read-only part ✅ (effects on the shell, section 27: the work is split into OG7d1 to OG7d4, waiting for the decisions of that section); not verified in game after that fix.** Phases **OG0–OG10**. One phase per request; every phase ends with a check and a verification list for the user. Mark each finished phase with ✅ here.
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
| D-OG8 | **Color modes.** A stored parameter `color_mode` with three values: **Solid** (one color with alpha, the default), **Faces** (one color per side of the cube: front, right, back, left, top, bottom, in the local space of each cube, so they turn with the bone) and **Rainbow** (animated, with the alpha of the main color; by default **one color for the whole outline that changes only with the time**, even if nothing moves; with the keyed option *gradient across the model* the hue also changes over the model, measured in the model and not on the screen, so it follows the model when it moves; plus a keyed *phase*; revised after OG4c, section 15). The modes are exclusive. **Face mapping settled in OG0 (section 10): by the physical side** — the shell face whose outward normal is the left of the cube takes the "left" color, and so on; the visible rim shows the color of the side it lies on, which is the look of the fork screenshot. Hard color per face in v1; smooth blending (OG4b) is a vertex-color blend at the corners where two faces meet, decided after seeing the hard version. |
| D-OG9 | **Width in model space.** Geometry thickness is measured in the model (it gets thinner with distance). Visual keeps constant pixels. Different on purpose. |
| D-OG10 | **Nesting, Geometry.** Several Geometry modifiers on a form nest: one shell each, inflate accumulated in **stack order**; the first is **next to the form** and every following one wraps the previous. Reordering the stack changes the nesting. Drawn from the outermost to the innermost. |
| D-OG11 | **Nesting, Visual (change of the current behavior).** Several Visual outlines on the same limb start **both at the silhouette edge** and extend outwards; where they overlap, the one **lower in the stack is drawn on top**. No concentric bands. This replaces "last modifier wins per limb" (D-O3 of the Outline blueprint) with "all of them draw, stack order decides overlaps". The shader choice per pixel changes from "frontmost by depth, lowest id" to stack order among same-limb styles. |
| D-OG12 | **No mixed nesting.** Visual and Geometry never nest into each other: they draw independently (Geometry in the world, Visual composited after the scene, so Visual ends on top). The panels say so. |
| D-OG13 | **Parameters of the fork kept:** small-block filter (a cube fully enclosed by larger ones, below a size in model pixels, gets no shell; 0 disables), omitting inner faces between cubes (welds / face culling), alpha mask (no shell where the texture is transparent). Decal cubes are skipped. Ids and defaults fixed in OG1 (section 4): `min_block`, `omit_inner`, `alpha_mask`. |
| D-OG14 | **Glow is a later, separate phase (OG8)** and reuses the glow of this repo (`ModelGlowRenderer.capture` into a `GlowView`: HDR target, visibility filter, half-resolution separable blur, additive composite after the shader pack), not the LabPBR emission route of the fork. Render layers (color masks or glint only on outlines) are **out of this series**; the shell draw takes a shader supplier so a later series can reuse it. |
| D-OG15 | **What is keyed (decided in OG1, revised).** The main color, the **color of each of the six sides**, the width and the rainbow speed and scale are keyed (floats, four channels per color) and exposed as variables. The mode and the filters are stored values, not keyed. The six side colors are 24 more float tracks and 24 more variables; the track clutter is answered by D-OG17 and the strings by one shared description per channel (section 11). |
| D-OG16 | **Width unit and defaults (decided in OG1).** `width` is in **model pixels**, like `inflate` of a cube (1 pixel = 1/16 block); default **0.5**, range 0 to 8. The Visual thickness stays in screen pixels (D-OG9). The nesting adds widths (D-OG10). |
| D-OG17 | **Track subgroups, one per color.** In the timeline each color has its **own collapsible subgroup** under the modifier, folded by default: *Color* (the main color channels), *Rainbow* (speed, scale, gradient and phase) and one for each side (*Front*, *Right*, *Back*, *Left*, *Top*, *Bottom*, four channels each), so the user can fold away every color track and keep the rest. This is the existing companion subgroup mechanism (`ModifierCompanionTrackGroup`, a fold key per instance and subgroup) generalized to a family of params; whether subgroups can nest under one *Colors* parent is a research item of OG2. All the tracks of an open subgroup are always listed: hiding tracks by the value of another parameter (for instance the side colors outside the Faces mode) does not exist in the system and is **not** added in this series. |
| D-OG18 | **Tips on every option (after the first test).** Every option of a modifier gets a tooltip, except the very obvious ones; the rule is written in `how-to-modifier.md`. It applies to both outlines and to every new modifier; the other modifiers are audited and listed, and get tips only when the author agrees (many strings). An option that depends on the shader pack is marked with a leading `*` and its tip says what the pack changes (the convention of the Glint, D-G12). |
| D-OG19 | **The button "Main color on all sides" is removed**: it adds little and does not handle undo and redo. |
| D-OG20 | **A textured outline, by the UV of the opposite face.** Each face of the shell copies the UV of the **opposite** face of the cube, matching the corners by position, because the visible side of a shell face is the one that looks at the cube from the other side. This is how the layers of a player skin that sit over the base are outlined correctly, and it makes the transparency follow each texel (the limit of the face-wide filter of OG5 goes away). It needs one more per-vertex value, since the UV of the shell holds the index of the side today. |
| D-OG21 | **Texture modes.** A new stored option `texture_mode` says how the texture and the color of the outline combine: **Replace** (the color only, today's look), **Multiply**, **Texture** (the texture only), **Add**, **Screen** and **Mix** (with a keyed amount, 0 to 1). Under a shader pack only the modes the vanilla program can do (Replace, Multiply, Texture) work; the others are marked with `*` and fall back to Multiply there. |
| D-OG22 | **Texture of the outline.** A keyed link `texture`, not a variable, with a button "x" that puts it back, as the custom texture of the Glint; empty means the texture of the form. It has the layout of the texture of the model (the UV are normalized and reused). |
| D-OG23 | **Luminous.** An on/off option that decides whether the outline is **luminous** (not lit, an emissive paint) or **lit** (shaded by the light and by the side, as the model), working with every color mode including the sides. It is implemented with the machinery of the luminous paint of the color modifiers, so it looks the same. With a shader pack that machinery depends on the pack (today only Complementary Reimagined r5.8.1): where it cannot work the option is marked with `*` and its tip says so. How far it can go with shaders is to be found out in its phase. |
| D-OG24 | **Effects on the shell.** The Glint, the color modifiers and their masks (and the render effects to come) apply to the Geometry outline **as if it were part of the model**, since each effect is a redraw of the geometry of the model. It needs the textured shell first (the glint takes the alpha of the texture as its mask, the color masks read it). The separation of effects by layers or scopes (an effect only on the outline, only on the base) is **not** part of this series: it is a later plan of the author that will touch every modifier that draws. |

## 4. Parameters (Geometry)

| Parameter | Type | Default | Notes |
|---|---|---|---|
| `enabled` | bool (package row), keyed | on | As every modifier. |
| `color_r/g/b/a` | float, keyed | white | Main color (the Solid mode, and the alpha of the Rainbow mode); the keyed color of the Visual outline (D-O8). Variable `color` is the packed color as a whole. |
| `width` | float, keyed | 0.5 | Model pixels, 0 to 8 (D-OG16). |
| `color_mode` | string (id), not keyed | `solid` | `solid`, `faces` or `rainbow` (D-OG8); an unknown id reads as Solid. |
| `face_<side>_r/g/b/a`, side = `front`, `right`, `back`, `left`, `top`, `bottom` | float, keyed | white | Faces mode (D-OG8): four channels per side, 24 in all, each side in its own subgroup (D-OG17). The panel has a button that puts the main color on all six sides (OG2). |
| `rainbow_speed`, `rainbow_scale` | float, keyed | 1, 1 | As in Visual (0 to 10, 0.1 to 10). The scale only matters with the gradient. |
| `rainbow_gradient` | bool, keyed (held) | off | Whether the hue changes over the model; off, the whole outline has one color that changes with the time. |
| `rainbow_phase` | float, keyed | 0 | Where the cycle starts, in cycles. No limit: only its fractional part matters. |
| `min_block` | float, not keyed | 0 | Small-block filter in model pixels, 0 to 16; 0 is off. |
| `omit_inner` | bool, not keyed | on | Omit inner faces between cubes. |
| `alpha_mask` | bool, not keyed | on | Respect transparent texture areas. |
| `glow` | float | off | OG8. |

The shared Limb-scope selector and the "?" catalog entry follow `how-to-modifier.md`.

## 5. Design

**Domain (main source set, zero `net.minecraft`).** package `mchorse.bbs_mod.modifiers.outlinegeometry`: `OutlineGeometryStyle` (resolved parameters of one layer), `OutlineGeometryColorMode`, `OutlineFace`, `OutlineFaceColors`, `OutlineGeometryLayer`, `OutlineGeometryTable` (limb to an **ordered list** of layers; unlike `OutlineTable` it keeps every contribution, in stack order, with the cumulative inflate of D-OG10), `OutlineGeometryModifier` + type, exposed variables, pure check `tools/check_outline_geometry.py` (all landed in OG1, section 11).

**Adapters (client).**
- `OutlineShellBuilder`: per cube, the inflated inverted box in model-root space with the cube/group transforms of the base pass (the same group matrices as `applyGroupTransformations`), per-face quads with the six colors, alpha-mask rectangles and the filters of D-OG13.
- `OutlineShellCache`: **one static shell VAO per group, in group space, built once per model** (cubes are rigid inside their group, so animation is only the group matrix, exactly like the body VAOs); keyed by the model and the distance from the cubes (a width, or the accumulated width of a nested layer; rounded to 1/64 of a model pixel, the last six kept) and, for the alpha mask, the texture. Nothing is rebuilt per pose (section 10); a width that is animated builds a new set when it changes (section 13).
- `OutlineShellPass`: two passes per layer — color (blend on, depth write off, depth test and back-face culling on, fog-aware program) and a depth-only pass afterwards so shader packs do not classify the rim as sky. Skipped in the Iris shadow pass and in picking.
- Executors per form family: cubic model (OG3), mob (OG7), others as decided (OG9). The draw goes before the base model of the form, like the Visual capture hooks (`captureModel` in `ModelFormDrawPipeline`, `captureLayer` in `RenderLayerMixin` and `FramebufferFormRenderer`).
- Panel (`UIOutlineGeometryModifierPanel`), client descriptor, notice for unsupported forms.

**Visual (OG6).** `OutlineTable` stops replacing the style of a limb: it keeps an ordered list per limb; the renderer assigns the layers an order and the composite picks, among the candidates of a pixel, the one with the lowest stack position (instead of the lowest id by depth). The cost of the pass must not rise; measured with the profiler recipe of the optimization series.

## 6. Phases

One phase per request. *Level* is the reasoning level advised for the phase.

| Phase | Level | Content | Done when |
|---|---|---|---|
| **OG0** ✅ | **Medium** | Read-only plus two spikes (results in section 10). Read: the structure of `Model` (cubes, groups, pivots, rotations, inflate), how cubic and mob forms are drawn, the hooks above, how the Iris shadow pass, picking and offscreen paths are skipped, which vanilla core program takes fog. Spikes (throwaway, not committed): (1) CPU cost of rebuilding the shell of an animated cubic model each frame; (2) the shell-face-to-color mapping on a rotated cube. Results written here. | Open questions of sections 7 and 8 answered and D-OG8 mapping settled. |
| **OG1** ✅ | **Medium** | Domain only: style, ordered table, cumulative inflate, the modifier and type (registered, serializable, no UI, no render), parameter ids and variables, pure check. | The check passes; a modifier can be created and saved. |
| **OG2** ✅ | **Medium** | The rename of the existing one in the UI ("Outline (Visual)"), the new type's descriptor and panel skeleton (mode selector, color, width, the six face colors, one collapsible track subgroup per color, D-OG17), and the remaining strings (the rename needs the word "Visual" in every language; see the translation note of section 11). | Both modifiers appear and the old ones open unchanged. |
| **OG3** ✅ | **High** | Cubic model, FORM scope: shell builder, cache, the two passes, color, width, fog, skips. No nesting, no filters. | A Geometry outline on a cubic model next to a Visual one; with and without Complementary r5.8.1. |
| **OG4** ✅ | **High** | LIMB scope on cubic models; nesting in stack order (D-OG10); the six face colors (hard). **OG4b** (decided after seeing it): smooth blending by view angle. | Nested outlines change with the stack order; face colors follow the model when it rotates. |
| **OG4c** ✅ | **Medium** | The **Rainbow** mode (D-OG8): the hue comes from the position in the model (a matrix per group to bring the position to the space of the form) and the time, with the speed and scale of the style; the alpha of the main color. Until then a style in Rainbow mode draws with its main color. | A rainbow outline that follows the model when it moves. |
| **OG5** ✅ | **Medium** | The filters of D-OG13: small-block filter, inner faces, alpha mask, decal cubes. | Filters visible and toggleable; no change when off. |
| **OG5c** ✅ | **Medium** | The clock of the rainbow of **both** outlines is the frame, not the wall clock: the tick of the modifier (the tick of the timeline in a film, the clock of the game in a live form), carried by the style, over 20. | A rainbow that stops with the timeline and is the same in every export. |
| **OG5d** ✅ | **Medium** | The clock of the effects that read the real clock (the Glint when it is not deterministic, and both rainbows with the toggle off) while a video is exported: a clock that advances by one frame of the video per recorded frame instead of by the time the frame took to render. See section 18. | An exported rainbow or glint on the real clock moves at the speed the video shows, whatever the speed of the render. |
| **OG6** ✅ | **High** | Visual combination (D-OG11): ordered table per limb, composite pick by stack order, check and profile. | Two Visual outlines on one limb both draw; the lower one on top; cost not worse than before. |
| **OG7** ✅ | **High** | Mob forms (FORM scope; limb scope as the research of OG0 allows): shell from the vanilla model cuboids, drawn bone by bone like the Visual route. | A Geometry outline on a mob. |
| **OG7a ✅** | **Low** | **Interface cleanup** (D-OG18, D-OG19). Remove the button of the main color on all sides and its string; a tip on every option of both outlines, the `*` and the tip of the gradient, of the color mode and of the sides section (they are reduced to one color with a shader pack); the rule of tips in `how-to-modifier.md`; an audit of the other modifiers listed for the author. *Why first:* it is small, it removes something that does not work well (undo) and sets the convention that the next phases follow, so the options they add already have their tips. | The button is gone, both panels explain their options, the how-to has the rule, and the list of modifiers with options without a tip is given. |
| **OG7b ✅** | **High** | **Texture of the outline** (D-OG20, D-OG21, D-OG22). The shell gets real UV, copied from the opposite face with the corners matched by position, and one more per-vertex value for the side; the texture modes; the keyed texture with its "x"; the program samples the texture and discards by its alpha (and the face-wide transparency filter of OG5 is superseded by the texel one); under a shader pack the form texture (or the own one) is bound in place of the white one and the vertex color multiplies it. *Why before the effects:* an outline that is textured is the base the effects need (the glint samples the alpha of the texture, the color masks read it), and it is what the author wants from the fork that inspired the series. Mobs get it later (their UV come from the vanilla cuboids and their texture must be bound again when the scope closes). | An outline that shows the texture of the form (the overlay layers of a skin included), in every mode, with and without a pack, and a texture of its own that can be keyed and cleared. |
| **OG7c ✅** | **High** | **Luminous** (D-OG23). First a read-only look at how the luminous paint of the color modifiers works with and without a shader pack and with the sides mode; then the option and its `*` where it cannot work. *Why after the texture:* the luminous paint redraws the geometry with the texture, so the textured shell is its base. | A luminous and a lit outline, in every color mode, and a clear list of what a pack allows. |
| **OG7d** | **High** | **Effects on the shell** (D-OG24), read-only part ✅ (section 27). The change is split in the four phases that follow, one effect at a time. | The findings and the order are written down and the author has decided the open points. |
| **OG7d1** | **Medium** | The shell goes through the same `Draw` callback the effects use, in the same place of the pipeline (the shell stops being a separate pass), and the opacity of a single limb (Color Alpha on a limb, a pose) reaches it. No other visible change. | Same outline as before, and a limb that fades fades its outline. |
| **OG7d2** | **High** | The luminous paint and the glow redraw the shell. | A paint or glow of the form also paints or glows the outline. |
| **OG7d3** | **High** | The Enchant Glint covers the shell (the depth of the shell is written before the glint; the Form mapping needs the shell to keep its source). | A glint of the form shows on the outline, with the UV and Form mappings. |
| **OG7d4** | **High** | The color effects that run in the first draw (tint, paint, grade, with their masks) reach the shell. | A tint or grade of the form changes the color of the outline too. |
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

## 11. OG1 implementation notes ✅ (domain and type, November 2026)

**What landed.** Package `mchorse.bbs_mod.modifiers.outlinegeometry` (main source set, no `net.minecraft`): `OutlineFace` (the six sides and the id of each channel of their color, `face_<side>_<channel>`), `OutlineGeometryColorMode` (by id, unknown reads as Solid), `OutlineFaceColors` (six packed colors, `get`, `uniform`, `withOpacity`, `isVisible`), `OutlineGeometryStyle` (clamped record: color, width, mode, faces, rainbow, filters; `withOpacity`, `isVisible`), `OutlineGeometryLayer` (style and accumulated inflate, `inner()`), `OutlineGeometryTable`, `OutlineGeometryModifier`, `OutlineGeometryModifierType` (`bbs:outline_geometry`, scopes FORM and LIMB, APPEARANCE, rejects particle forms) and `OutlineGeometryVariables` (nine variables). Registered in `BuiltInModifierTypes` **before** the Visual outline, so the picker lists it first (D-OG2).

**The table.** `contribute(style, limbs, form)` keeps every contribution in order; a style that draws nothing, or a Limb scope that names no limb, contributes nothing and adds no width. `layersOf(limb)` returns the contributions with Form scope plus the ones that name the limb, innermost first, each with its accumulated inflate; `formLayers()` only the Form ones; `drawOrder(limb)` the same reversed (outermost first, D-OG10). There is no capability and no walk yet (they arrive with the renderer, OG3), so nothing feeds the table at runtime.

**Check.** `tools/check_outline_geometry.py` (with `tools/checks/OutlineGeometryCheck.java`): modes and faces, clamping, visibility per mode, opacity, nesting and its order, what contributes nothing, save and load of every parameter, what is keyed (the 24 side channels included) and what is not, and a rule driving the width, a main color channel and one channel of one side. It passes, together with the existing `check_outline.py` and the contract check of every type (`check_modifier_type_contract.py`).

**Strings.** The eight variables shared with the Visual outline (the main color and its channels, enabled, the rainbow) with their descriptions, plus the width, are copied from the already translated Visual outline keys (`var.outline.*`) into `var.outline_geometry.*` in **all 22 languages**; the width takes the word of "thickness". The 24 names of the side channels ("Front side red" and so on), the four descriptions they share (one per channel, `face_color_<channel>.description`), the description of the width, the type name "Outline (Geometry)" and its description are written in **English and Spanish only**; the other languages fall back to English until a contributor translates them (no English copies were added to them, following the translation fallback agreed for this work). The rename of the Visual outline in OG2 needs the word "Visual" in every language and will follow the same rule.

**What a user sees now.** The type is registered but has no client descriptor, panel or renderer, so the add-modifier menu lists "Outline (Geometry)" with the fallback icon and a modifier can be added and saved, but it shows no parameters and draws nothing. Everything else is OG2 onwards.

**Decisions taken here** (D-OG15 to D-OG17 above): every color is keyed, the six sides included; the unit and defaults of the width; one track subgroup per color. The first version of OG1 stored the side colors as unkeyed values to spare the tracks and variables; it was changed at the request of the author, who prefers keyed colors and answers the clutter with the subgroups.

## 12. OG2 implementation notes ✅ (panel, descriptor, track subgroups, rename, November 2026)

**Track subgroups (D-OG17), generic.** `IModifierType#getDopeParamGroups()` (new, default none) returns `DopeParamGroup(id, params)` records; the timeline builder (`ModifierKeyframeSheetBuilder`) skips the grouped params as plain children and adds one `ModifierCompanionTrackGroup` per group after the plain tracks, **folded by default**, with the fold state remembered per modifier instance and group (fold key `group.<id>`, the same store of the other subgroups, which already persists for any companion group). The title comes from the new `IModifierClientDescriptor#getDopeParamGroupLabel`. `ModifierTypeContractCheck` now checks every type's groups (unique ids, tracks that are child rows, no track in two groups). The Geometry type declares eight groups: `color`, `rainbow` and `face_front`, `face_right`, `face_back`, `face_left`, `face_top`, `face_bottom`; the width stays a plain track. **Nesting under one parent "Colors" group was not done:** the existing mechanism has one level of subgroup under a modifier, and each color folds on its own.

**Descriptor.** `OutlineGeometryModifierClientDescriptor` (icon `BLOCK`, its own menu color, display name from the type key) labels the tracks inside a group with the channel only (Red, Green, Blue, Alpha, existing strings of the Visual outline) because the group title already says which color it is, and the width track with the name of the variable (a string every language has).

**Panel.** `UIOutlineGeometryModifierPanel`: *Outline (Geometry)* section with the color mode (a circulate: Solid, Faces, Rainbow, stored), the main color, the width and the rainbow speed and scale; a *Side colors* section with the six pickers and a button that puts the main color on all sides; a *Filters* section with the minimum block size, omit inner faces and follow texture transparency (stored). In a film or state the colors, the width and the rainbow are keyed through the animatable sink (the four channels of a color together), as in the Visual outline; in the form editor they are stored. The button replaces the planned automatic start of the Faces mode from the main color (a heuristic on "still white" would guess wrong).

**Rename.** The display name of the Visual outline is "Outline (Visual)" in English and "Contorno (Visual)" in Spanish (the key `types.bbs:outline`); the other 20 languages still show their word for "Outline" until a contributor adds the word "Visual". The id and the data do not change.

**Strings.** Eighteen new keys under `bbs.ui.forms.editors.modifiers.outline_geometry.*` (mode and its three values, width, the six sides, the three section titles, the faces button, the three filters, the rainbow group) in **English and Spanish only**; the rest fall back to English. The track labels reuse strings every language has.

**Check.** `check_outline_geometry.py` now also checks the eight groups; `check_modifier_type_contract.py` and `check_outline.py` pass.

**To verify in game (not done by the author of the change).** The add-modifier menu lists "Outline (Geometry)" with the block icon and "Outline (Visual)" below it; the Geometry panel shows its three sections; in a film each color has its own folded subgroup and opening one lists Red, Green, Blue, Alpha; folding persists after reopening; changing the mode, a color or a filter and reloading keeps them; the Visual outline looks and behaves as before. Nothing is drawn yet (OG3).

## 13. OG3 implementation notes ✅ (cubic model shell, November 2026)

**Not verified in game.** The author asked to test only at the end of the series. What was checked here: the project compiles, the existing checks pass and a new numeric check of the shell geometry passes (`tools/check_outline_shell.py`, below). **The shader was never compiled by the game** (a boot check was started and stopped before it finished), so a GLSL error would only show when the client starts. Nobody has seen the outline drawn yet.

**What landed.**
- *Walk (domain).* `IOutlineGeometryModifier`, `OutlineGeometryTarget`, `OutlineGeometryPlayback` (the walk of `ModifierStackWalk`, as the Visual outline) and `OutlineGeometryModifier#contributeOutlineGeometry` (muted and enabled, the reach of its scope through `LimbReach`, then `table.contribute`).
- *Shell (client, package `forms.renderers.outline.geometry`).* `OutlineShellBuilder` makes, for every group that has cubes, a `ModelVAO` of the closed inverted box of each cube, in the space of the group, with the pivot and rotation of the cube exactly as the body applies them; `OutlineShellSet` keeps the sets per distance (6 at most) inside the `ModelInstance` and deletes them with it; `OutlineGeometryModifiers` reads the table of a form; `OutlineGeometryRenderer` draws.
- *Program.* `outline_geometry` (vertex, fragment, json; registered in `BBSShaders`): position and color, **not lit**, with the fog of `bbs_model_fog.glsl` and `linear_fog`, so the outline fades with the fog (the thing the Visual outline does not do). The VAO is the generic model VAO, so no custom GL code was written.
- *Hook.* In `ModelFormDrawPipeline#renderGeometry`: the color pass before the body (blend, depth test less-or-equal, **no depth write**, back-face culling on), the depth pass after it (no color, depth write, outermost shell only). Skipped while picking (`stencilMap != null`) and in the Iris shadow pass.
- *Nesting.* The table already nests, so every Form-scope layer is drawn, outermost first, at its accumulated inflate; this is the nesting of OG4 for the Form scope and is to be verified with it.

**A change from the plan.** The shell is **baked at a width**, not inflated in the shader: a vanilla program (the one a shader pack would use) cannot inflate, and baking keeps one path for both. The cost is that an animated width builds a new set of VAOs when it changes (and discards the oldest beyond six); a constant width builds once per model.

**What does not draw yet** (by plan): the Faces and Rainbow modes (every style is drawn with its main color; the face index is already in the geometry, UV0 x), the Limb scope (only the layers of the Form scope are drawn), the filters, mob forms and every non-cubic form. A form that has no cubes draws nothing and shows no notice yet (the panel notice of D-OG4 is still to do).

**Known limits and open items.**
- *Shader packs.* The program is the own one in every case. Under a shader pack it writes the first color attachment only and is not lit by the pack, so the look there is unknown until it is tested with Complementary r5.8.1; the fallback is a vanilla program with a baked white texture (OG3 follow-up, only if the test shows a problem).
- *Soft and No-shading forms.* A soft form draws its body later, back to front; its color pass is drawn before that and its depth pass is skipped. To be tested.
- *Mirrored forms.* The shell relies on the winding of the cubes; a form scaled with a negative axis flips the winding for the culling and would show the near side. The body disables culling per model; the shell does not.
- *Cost.* Every model form now reads its Outline (Geometry) table each frame (a walk of its modifiers and a small table), like the Visual outline does; two shell draws per group and layer when there is one.
- *Subtree.* The table of a form includes what its ancestors' Form-scope modifiers reach (the walk), so each form of a subtree draws its own shell; the shells of neighbouring forms can show a rim where they overlap (OG5 filters).

**Check `tools/check_outline_shell.py`** (`tools/checks/OutlineShellCheck.java`, run on the compiled client classes, no graphics context): for a cube without rotation and one with pivot, rotation and its own inflate, the corners of the shell at inflate 0 are those of the body with the same transform; every triangle faces into the box and the stored normal is the one of the triangle; at a width the box stands that width plus the inflate of the cube away on every side; the six vertices of each face carry the index of their side.

## 14. OG4 implementation notes ✅ (limb scope, nesting, side colors, November 2026)

**Not verified in game**, like OG3. Checked: compiles; `check_outline_geometry.py` (now with the walk), `check_outline_shell.py`, `check_outline.py` and the contract check pass. The shader changes of this phase were not compiled by the game either.

**Limb scope.** The renderer now walks the groups of the model (`ICubicRenderer`, the same traversal as the body, so hidden groups are skipped and the matrices are the body's) and asks the table for the layers of each one: `table.layersOf(LimbTarget.boneId(group.id))`, which is the Form-scope contributions plus the ones that name that limb, in stack order. A group that nothing reaches draws nothing; a Limb-scope modifier alone outlines only its limbs. For each layer the group draws its own shell at the accumulated inflate of that layer (the set of shells of that distance is built for all groups on first use). The depth pass draws, per group, only its outermost layer.

**Nesting.** Per group, the layers are drawn from the outermost to the innermost, each at the sum of the widths up to it, so changing the order of the modifiers changes the nesting (D-OG10). Verified numerically in the table check; to see in game.

**Side colors (Faces mode, hard).** The shader takes `Mode` (0 the color of the draw, 1 the color of the side) and six `FaceColor` uniforms; the vertex shader passes the side of each face (x of the UV, in the order front, right, back, left, top, bottom, which is the order of `OutlineFace` and of the corners table of the builder) as a flat varying. The colors are set per layer before each draw, and the opacity of the form is the alpha of the draw, so the alpha of a side color times the opacity of the form is what shows. The mapping is by physical side (section 10). OG4b (smooth blending at the corners) is still undecided.

**Check additions.** The walk: a Form-scope modifier contributes to its own form and not to a nested one; a Limb-scope one reaches the limbs it names, relative to the form, in a nested form only its own; `self` outlines the whole form; a muted one contributes nothing; the id of a group of the model finds the layers of its limb; a Form-scope and a Limb-scope modifier nest in stack order.

**Still not drawn:** the filters (OG5), mob forms, every non-cubic form (the Rainbow mode landed in OG4c, section 15). The open items of section 13 (shader packs, soft forms, mirrored forms) stand.

## 15. OG4c implementation notes ✅ (Rainbow mode, November 2026)

**Not verified in game**, and the shader was not compiled by the game. Compiles; the existing checks still pass (nothing numeric is new: the rainbow lives in the shader).

**What it does.** In Rainbow mode the shell takes its color from the shader: the hue is the dot product of the position **in the space of the form** with a fixed vector, times the scale, minus the time times the speed (a quarter cycle per second at speed 1, as in the Visual outline), and the alpha is the one of the main color times the opacity of the form. The pattern is about one cycle per two blocks at scale 1 and moves with the time, but it is measured in the model, so it follows the model when it moves (unlike the Visual outline, whose rainbow is tied to the screen). The color of the six sides is not used in this mode.

**How.** The vertex shader gets `GroupToModel`, the matrix that takes a position of a group to the space of the form: the renderer keeps the matrix the stack holds before any group transform (the form's) and, for each group in Rainbow mode, sets `inverse(form) × (stack of the group)`; the fragment shader reads the interpolated model position, `Seconds` (a wall clock counted from the first use, the same choice as the Visual outline, so it is not tied to the film timeline) and `Rainbow` (speed, scale). The other modes do not read these uniforms. A rainbow with no visible alpha draws nothing.

**Limits.** The time is the wall clock: in an exported film the rainbow moves with real time, not with the frame, as the Visual outline's does. The direction of the cycle (a fixed diagonal of the model space) is not configurable.

### Revision of the Rainbow mode (after OG4c)

The first version of the Rainbow mode always varied the hue over the model. It was changed at the request of the author: the rainbow now **changes only with the time by default**, so the whole outline has one color that cycles even if nothing moves; the variation over the model is an option.

- **Parameters.** `rainbow_gradient` (bool, keyed, held between keys, **off** by default) and `rainbow_phase` (float, keyed, 0, **no limit** since the author asked for none; only the fractional part reaches the shader). Both are rows of the Rainbow track subgroup, declared variables and shown in the panel (a toggle *Gradient across the model* and a *Rainbow phase* row); the style carries them (`rainbowGradient`, `rainbowPhase`, clamped, a non-finite phase is 0).
- **Shader.** `Rainbow` is now (speed, scale, gradient, phase): hue = (gradient ? position in the model times the scale : 0) + phase - time times the speed times a quarter. `GroupToModel` is only computed and sent when the gradient is on. The scale has no effect without the gradient.
- **Strings.** The panel labels and the two variables (names and descriptions) are in English and Spanish only, like the rest of the series.
- **Checks.** The data check covers the new parameters (save and load, default, clamping, a rule driving both) and the counts of tracks, variables and group members; all checks pass. Not compiled by the game, not seen.

## 16. OG5 implementation notes ✅ (filters, November 2026)

**Not verified in game**, and the shaders were not compiled by the game. Compiles; `check_outline_shell.py` (now with the filters), `check_outline_geometry.py`, `check_outline.py` and the contract check pass.

**Where.** `OutlineFaceSelection` (pure, no graphics) chooses, for every cube of a group and each of its six faces, whether the shell face is made; `OutlineShellBuilder` makes only those faces. `OutlineShellFilters(minBlock, omitInner, texture)` is part of the key of a set of shells (`OutlineShellSet`, now up to 12 sets, keyed by the distance and the filters), so two layers with different filters have their own geometry. The filters are read from the style of each layer; the renderer passes the texture of the form (`form.texture`, else the texture of the model).

**The three filters, as approximations (each limit is by design):**
- *Minimum block size* (`min_block`, model pixels, 0 is off): a cube whose largest side is below the size **and** whose eight corners lie inside a larger cube **of the same group** gets no shell. A larger cube is one with a larger largest side, so equal cubes never remove each other.
- *Omit inner faces* (`omit_inner`, on by default): a shell face is left out when its center, at the distance of the shell, lies strictly inside another cube **of the same group**: the joints between cubes. **Joints between cubes of different groups are not found** (the groups move apart when the model is animated, and the shell is built once), so the shoulder, for instance, keeps its rim where the arm meets the torso.
- *Follow texture transparency* (`alpha_mask`, on by default): the visible side of a shell face is the one that looks at the cube from the other side, so each shell face follows the **opposite face** of the cube: when the texels of that face (its UV rectangle, scaled to the real size of the texture) are all transparent (alpha below 0.1, as the body shader discards them), or the face has no UV (nothing drawn), the shell face is left out. **Only a face that is entirely transparent is found:** a face that is partly transparent keeps its whole shell face, which can show as a flat color behind the holes. Cutting the shell face into the opaque rectangles (what the fork does) is a possible follow-up. The texture is read from the asset (a `MultiLink` or an unreadable texture means no filter); bone textures and material overrides are not looked at.

**Decal cubes are not special-cased.** A flat cube (one zero side) is outlined like any other; the fork skips its decals by a rule that was not read here.

**Cost.** The selection is quadratic in the number of cubes of a group and runs once per set of shells; the texture is decoded once per set that uses the transparency (and freed). A new combination of distance and filters builds a new set.

**Check.** The selection is tested with the data of cubes and an array-backed texture (no native library): the buried small cube, the one that is not buried, the equal twin, the filter off; the two cubes that meet at a joint (the two meeting faces out, the other ten kept; off keeps all; a lone cube keeps all); the transparency with a texture at the pattern size and at twice that (only the back face of the shell survives when only the front face of the cube is opaque), an opaque texture, a cube without UV, and no texture.

## 17. OG5c implementation notes ✅ (rainbow clock, both outlines, November 2026)

**Not verified in game**, and the shaders were not compiled by the game. Compiles; all the outline checks and the contract check pass.

**Why.** The first versions of both rainbows moved with the wall clock: with the timeline paused, or in an export, they kept moving as real time passed, which looks like a bug. The author asked for the clock of the frame.

**What changed.**
- *The clock.* The modifier already evaluates its keys at a tick: the tick of the film when a film plays, the clock of the game (`LiveModifierClock`, the age of the player or of the entity that wears the form plus the partial tick) otherwise. That tick now travels in the style: `OutlineGeometryStyle#tick` and `OutlineStyle#tick`, set by `style(keyContext, maps, tick)` of each modifier. The shaders get it over 20 as seconds, so a speed of 1 is still a quarter of a cycle per second **of game time**.
- *Normalization.* The tick is only kept when the style has a rainbow (the Rainbow mode of the Geometry outline, the `rainbow` flag of the Visual one) and is 0 otherwise, so two styles that look the same stay equal (the Visual table groups by distinct style) and a static outline is untouched.
- *Geometry renderer.* `Seconds` is `style.tick() / 20`; the epoch of the wall clock is gone.
- *Visual renderer.* The composite shader has one `Seconds` per view, so the view takes the clock of the rainbow of its styles (`OutlineView#useRainbowTime`, the last style with a rainbow sets it) and falls back to the wall clock only when no style has one (the value is then unused). Two outlines of one view with rainbows at **different** ticks (two live forms of different ages in the same world frame) share the clock of the last one.

**Consequences.** A paused film freezes the rainbow; scrubbing the timeline moves it; an export is reproducible. In the form editor, with no film playing, the clock of the player moves it with the game ticks; with no player (the main menu) it does not move. There is **no switch** to go back to the wall clock; adding one later would be a new parameter on each modifier.

**Checks.** Both data checks: the tick is carried only with a rainbow and kept by the opacity, it is 0 otherwise and for a non-finite value, and the style of a modifier takes the tick it is asked for only with a rainbow.

## 18. The clock toggle (after OG5c) and the clock while exporting (OG5d, planned)

**The toggle (done).** Both outlines have a keyed boolean `deterministic` (held between keys), the same id as the one of the Glint, in the Rainbow track subgroup of the Geometry outline and next to the rainbow of the Visual one, a declared variable, a toggle *Frame clock* in the panel. **On by default** (the other way round from the Glint, whose default is the wall clock), so a rainbow stops with the timeline and an export is the same every time. **Off**, the rainbow runs on the real clock, read as the Glint reads it (`Util.getMeasuringTimeMs()`), and keeps moving with the film paused. The style carries the choice; the tick only counts when the rainbow is on the frame clock, and outside a rainbow the choice is normalized so equal looks stay equal. In the Visual outline a view has one clock: a style on the frame clock wins over one on the real clock. English and Spanish strings only. Not verified in game.

**What the code says about exporting (read, not measured).** While a video is recorded BBS already replaces two clocks with the clock of the video: `RenderTickCounterMixin` advances the game tick by `20 / frame rate` per recorded frame, and `SystemTimeUniformsTimerMixin` advances the `frameTimeCounter` of Iris by `1 / frame rate`. `Util.getMeasuringTimeMs()` is **not** replaced, so everything that reads it (the non-deterministic Glint, and the rainbows with the toggle off) advances by the real time each frame takes to render. If the render takes longer than a frame of the video, as it usually does, the effect moves **faster** in the video than it should; if it renders faster than real time, slower. Frames held for the motion blur add more real time to the same video frame. Nobody has exported a video to confirm it.

**OG5d (planned).** One small clock for the client: the real clock outside a recording and, while `VideoRecorder#isRecording`, a virtual one equal to `counter * 1000 / frame rate` (`getCounter` counts the recorded frames, `BBSRendering#getVideoFrameRate` already includes the motion blur factor, as in the Iris mixin). The three readers of the wall clock (`GlintUniforms`, the Geometry renderer, the Visual renderer) call it instead of `Util.getMeasuringTimeMs()`. A pure check of the arithmetic, and a manual export to confirm the speed.

## 19. OG5d implementation notes ✅ (the clock while exporting, November 2026)

**Not verified in game.** Compiles; the pure check of the arithmetic (`tools/check_render_clock.py`) and the outline checks pass. Nobody has exported a video with it, and nobody has measured how fast the Glint ran before.

**What landed.** `RenderClock` (client, package `client`): `measuringTimeMs()` is `Util.getMeasuringTimeMs()` outside a recording and, while `VideoRecorder#isRecording`, `videoMs(counter, frame rate)` = `round(frames * 1000 / frame rate)`, where the counter is the recorded frames (`VideoRecorder#getCounter`) and the frame rate is `BBSRendering#getVideoFrameRate`, which already includes the factor of the motion blur (the same figure the Iris mixin uses). It keeps **no state**: the time is computed from the counter each time, so the rounding does not drift and the clock never goes back. The three readers of the real clock call it: `GlintUniforms` (the pattern and the rainbow tint of a Glint that is not deterministic), the Geometry renderer and the Visual renderer (a rainbow with the *Frame clock* toggle off). No other code reads `Util.getMeasuringTimeMs()`.

**Consequences.**
- *Export.* A recording starts at time 0, so every export starts these effects at the same phase, and the effect advances exactly one frame of the video per recorded frame, whatever the render took (faster or slower than real time). Frames that are held (the motion blur) do not advance it.
- *Paused film.* A rainbow or a Glint on the real clock still moves with the film paused: the counter advances per recorded frame, not with the timeline.
- *Outside a recording.* Nothing changes.
- *The start.* The clock jumps when a recording starts and when it ends (from the real value to 0 and back); an effect on the real clock shows a jump at those moments, which no frame of the video contains.

**To verify by hand.** Export a short clip with a Glint that is not deterministic (and a rainbow outline with the frame clock off) and check that the pattern moves at the speed of the preview and not faster; before this phase the code predicts it moved with the time the render took.

## 20. OG6 implementation notes ✅ (Visual outlines in layers, November 2026)

**Not verified in game**, and not profiled. Compiles; `check_outline.py` (the table section rewritten for the new rule), the geometry checks, the migration check and the contract check pass.

**The rule (D-OG11).** Several Outline (Visual) modifiers that reach the same limb now **all draw**: each outline starts at the edge of the silhouette and extends outwards, and where they overlap the one that is lower in the stack is on top. This **replaces** "the last modifier that touches a limb decides its style" of D-O3 of the Outline blueprint (that doc carries a note). A form with a Form-scope modifier and a Limb-scope one over it draws the form and, on top, the limb. Old films with two Outline modifiers on the same limb now show both.

**How.** The mask of a view holds one id per pixel, so two styles on one limb cannot share it; each gets its own pass. `OutlineTable` keeps every contribution and puts it in a **layer**: the layer after the last one that holds a contribution that reaches any of the same limbs (a Form scope reaches every limb), or layer 0. Modifiers that reach **different** limbs share a layer, so they cost one pass, as before; only an overlap opens another. `layers(opacity)` gives, per layer, the parts to draw (a layer with Form scope has one part that covers the form and the vanilla layers drawn inside it; the others draw only their limbs; identical styles on different limbs are one part; a layer that shows nothing is dropped). The renderer (`ModelOutlineRenderer`) keeps one mask view per layer: in the world a list of views that is reused from frame to frame and grows on demand (`finishWorld` composites them in order, each over the previous); in a preview each scope takes views from the pool and returns them. Every entry captures into the view of its layer, so the limb restriction, the mob routing and the vanilla layers work as they did. A form nested in an outlined root adds its layers to the views of the root.

**Cost.** Every extra layer is another full pipeline of the outline (the mask, the tiles, the two passes and a composite): about what one outline cost in the profile of the optimization series, per layer, and only where there is an overlap. Nothing changes for an outline without overlaps.

**Limits.**
- Two styles on the same limb are drawn over each other with ordinary alpha blending, so a translucent top outline shows the one under it, and a thick opaque one on top covers a thinner one under it completely.
- The Geometry outline does not take part: it nests in its own way (D-OG10) and the two kinds never nest into each other (D-OG12).
- The clock of the rainbow of a view is still one per view (section 17): layers have their own views, so styles in different layers can have different clocks.

## 21. OG7 implementation notes ✅ (mob forms, November 2026)

**Not verified in game, and the least certain piece of the series:** the mob renderer is the most intricate code of the project (deferred draws, groups of bones, steps, translucency), and this phase hooks into it without having seen it run. Compiles; the cubic checks still pass; nothing numeric is new.

**How.** A mob is drawn by the vanilla renderer, so there is no model of cubes to build a shell of once. The mixin that already wraps each cuboid a `ModelPart` draws (`ModelPartMixin#bbs$renderCuboid`) now also hands the cuboid and the matrix of the part to `OutlineMobShells`. `MobFormRenderer#render3D` opens a scope around the whole draw of the form (`render3D` now delegates to `renderMob`, the old body) and, when it closes, the scope draws the shell of every collected cuboid: for each layer of the Form scope, outermost first, the box of the cuboid grown by the inflate of the layer and turned inside out, built again every frame (a mob has a few cuboids) into a temporary buffer and drawn with the same `outline_geometry` program, in **one pass after the body** with depth test and depth write (a rim pixel gets its color and its depth together; the body covers the rest). The cuboids are kept once each (a cuboid can be drawn several times for one form: the silhouette of a queued draw, a group of bones). The vanilla armor, which draws with model parts too, is collected and outlined with the mob. A mirrored matrix (negative determinant) turns the winding of the shell.

**Shared with the cubic path.** The corner and normal tables of `OutlineShellBuilder`, the uniforms and the color of a layer (`OutlineGeometryPaint`: solid, sides, rainbow) and the saving of the GL state (`OutlineGlState`) are now shared by both; the renderer of the cubic model was refactored to use them (the checks pass).

**Limits (by design or not handled).**
- Only the layers of the **Form scope** are drawn; a Limb-scope modifier on a mob draws nothing. The route of the Visual outline (`route`, bone by bone) is not reproduced.
- The **Rainbow has no gradient** on a mob (there is no space of the model to measure it in; the shader reads positions in the space of the draw); it is one color that changes with the clock. The **Faces mode** uses the local axes of each cuboid in the convention of the vanilla models, so "front" and "top" are not necessarily what the mob shows.
- The **filters** (minimum block size, inner faces, transparency) are not applied to a mob.
- A mob that is drawn **later** (translucent, no shading, the soft queues) is replayed after the scope closed and is not outlined. Picking and the Iris shadow pass collect nothing. The **UI previews** of the form list (another draw path, `renderInUI`) are not outlined.
- Cuboid bounds come from `minX` to `maxZ` of the cuboid, which leave out the `extra` inflate some parts have.
- Shader packs: as the cubic path (the program is not lit and writes the first attachment only); untested.
- The scope is a static pointer on the render thread, like `MobPoseRenderContext` and `MobCapture`.

## 22. Fix: the Geometry outline under a shader pack (November 2026)

**The bug.** Reported after the first test in game: without shaders everything worked, with a shader pack on the Geometry outline disappeared. As the open item of OG3 predicted, a shader pack (Iris) only routes the vanilla programs through its own pipeline; the own program `outline_geometry` was drawn outside it and nothing showed.

**The fix.** Under a shader pack (`BBSRendering#useIrisWorldEntityShader`, the same test the body of the model uses) the shell is drawn with the **vanilla program the body uses**, `GameRenderer::getRenderTypeEntityTranslucentCullProgram`, which the pack substitutes with its own entity program, and with a white texture (`textures/misc/white.png`, bound to sampler 0 for the pass and put back after it, since the body is drawn with the texture it had). The geometry is the same VAO (cubic) or buffer (mob): the vertex format is the one of the entity programs. As that program has none of the uniforms of the own one, the color is the one of the vertices, computed on the CPU (`OutlineGeometryPaint#flat`): the same for the Solid mode, the Rainbow as one color that changes with the clock (the same function as the shader, no gradient), and for the Faces mode the first side that has some color. Both passes of the cubic path (the color before the body, the depth after it) and the single pass of the mob use it. Without a pack nothing changed.

**Consequences under a shader pack.** The outline goes through the pack, so **its lighting applies to it** (a unit normal and full-bright light coordinates are given, but the pack decides: at night or in shade it can look darker than the color chosen), and the Faces mode and the gradient of the rainbow are reduced to one color. This is the same approach as the path with shaders of the fork that inspired the series (an entity program and a generated white texture).

**Not verified in game after the fix.** The author must test it with a pack: that the outline shows, that its color is the chosen one, and how the lighting of the pack changes it. If it still fails, the next suspects are the substitution of the program by the pack for a draw outside the entity phase, and the depth pass.

## 23. Plan after the first test in game (November 2026)

**What the author found.** With the prototype in game: without a shader pack everything worked; with one the outline disappeared (fixed, section 22); with the fix, everything works except the **gradient** of the rainbow, which is reduced to one color under a pack (a limit of the vanilla program, now to be marked with `*` and a tip); the **glow** does not exist yet (OG8, which the author agreed to wait for until the faults of the prototype are corrected); the **Glint does not show on the outline** (it is a redraw of the geometry of the model and the shell is not part of it, so it is a consequence of the design, not a decision: D-OG24 makes it a phase); and the button of the main color on all sides is not useful and does not handle undo (D-OG19). The author also noticed that the fork lets the outline use the texture of the form, which here needed a white texture only as a vehicle for the vanilla program.

**What the fork does (read in its public branch `3.5`, not run).** Its outline is a flat color: it makes a 1×1 texture per color and glow and serves it to the PBR loader of Iris with companion `_s` and `_n` textures for the emission; it never reads the texture of the model. A textured outline is therefore something this series does that the fork, as read, does not.

**Reasoning of the order.** (1) OG7a first because it is small, removes a defect and fixes the convention of tips before more options are added. (2) OG7b next: the texture is the base for everything that follows and the thing the author asked for. (3) OG7c, luminous, needs the textured shell as its base and a look at how the luminous paint works under a pack. (4) OG7d, the effects, is the widest change and needs the previous ones; it starts with a read-only phase. (5) Then OG8 (glow, after the faults of the prototype are corrected), OG9 and OG10.

**Out of this series.** The render layers (effects by layers or scopes, such as a color mask or a glint only on the outline): the author will define the system and its place in the interface later; it will touch every modifier that draws. Until then the effects of D-OG24 cover the outline and the base together.

**Strings.** The new texts (tips, the options of the texture and of luminous) are in English and Spanish only, as in the rest of the series.

## 24. OG7a: interface cleanup (November 2026)

**Done.** (1) The button "Main color on all sides" is gone, with its field, string and `UIKeys` constant (D-OG19). (2) Every option of the Geometry panel (mode, color, width, rainbow speed, scale, gradient, phase, deterministic, the six side colors, minimum block, omit inner, face-wide alpha mask) and of the Visual panel (color, thickness, rainbow, speed, scale, deterministic) has a tip, in two `KeyCollection`s of `UIKeys` (`FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_TIP` and `FORMS_EDITORS_MODIFIERS_OUTLINE_TIP`, ids under `...tip.<id>`). (3) The options that a shader pack reduces are marked with `* ` in the panel label and their tips say so: **Color mode**, **Side colors** (section label) and **Gradient across the model**; the gradient has its own panel-only label key (`rainbow_gradient_label`) because `rainbow_gradient` is also the label of the track. (4) The rule of tips is in `how-to-modifier.md` (D-OG18). Strings in English and Spanish only.

**Checks.** Outline, Geometry, Shell and Modifier type contract checks pass and `compileClientJava` builds. Not verified in game (the tips on hover, the stars and the missing button).

**Audit of the other modifiers.** Delivered to the author in the conversation; no tips were added to modifiers other than the two outlines.

## 25. OG7b: the texture of the outline (November 2026)

**Done.** (1) **UV of the shell** (D-OG20): each face copies, corner by corner, the UV of the **opposite** face of the cube (the corners are matched by position along the normal, `OutlineShellBuilder#MATCH`), so the side of the shell that is seen shows what the body shows there; a cube with no UV on the opposite face falls back to its own, and one with none gets (0, 0). The index of the side no longer travels in the UV: the own program reads it from the **u**, which carries twice the side on top of the real u (`u + 2 * side`; the shader decodes `floor((u + 0.5) / 2)`), and the shells of a shader pack (`OutlineShellFilters#plainUv`, part of the key of the cache) carry the plain u, which the vanilla program reads as is. The shells of mobs carry `2 * side` in the same way (they are not textured yet). (2) **Texture modes** (D-OG21): `OutlineTextureMode` Replace (the color only, the default: the look from before), Multiply, Texture, Add, Screen and Mix, stored in `texture_mode`; the amount of the Mix is the keyed `texture_mix` (0 to 1, also a variable of the modifier). Add, Screen and Mix are marked with `*`. (3) **Image of the outline** (D-OG22): the keyed link `texture` with the picker and the X of the Glint; without one the outline reads the texture of the form (its own texture or the one of the model). The mode, the mix and the image are in a section "Texture" of the panel and in a group of tracks of their own, after the sides. (4) **Own program**: samples `Sampler0` with the UV of the shell, combines by `TextureMode`, multiplies the alpha of the color by the one of the texel in every textured mode, and discards the texels below 0.1 when the filter "Follow texture transparency" is on (that filter is now texel by texel; the face-wide one of OG5 stays as a cheap first cut). The depth pass only discards, so the depth follows the same texels. (5) **Under a shader pack**: the vanilla program, with the image bound in slot 0 instead of the white one for the modes Multiply and Texture (Texture asks for white vertices, so only the image shows); Replace keeps the white one; Add, Screen and Mix behave as Multiply there (their `*` and tip say so). In the Replace mode the texel filter is not available under a pack (it would need to read the image without showing it), so only the face-wide one works there.

**Limits.** Mobs are not textured yet (their UV come from the vanilla cuboids; later). The shells ignore the textures of single bones that the body of the model may have. A nested layer reads its own image or the one of the form. Spanish names of the modes (Reemplazar, Multiplicar, Textura, Sumar, Trama, Mezclar) are to be read by the author; "Trama" for Screen follows the Spanish image editors.

**Checks.** The shell check proves that every vertex has the UV of the opposite face at the same place, and that the side decodes from the u; the Geometry check covers the new values (saving and loading, clamping, the group of tracks, the variable) and the contract check the strings. Not verified in game: the look of the six modes with and without a pack, the image of its own and its X, the transparency of a skin with overlay layers, and the keyed mix.

## 26. OG7c: luminous (November 2026)

**What the luminous paint does (read first, no code).** A luminous paint of the color modifiers (`ModelSurfaceColorPass#luminous`) is a *redraw* of the form over what is already lit: the form is drawn again with full-bright light coordinates and a flat color, in the "mode 3" of the surface shaders (`bbs_surface_color.glsl`: the color of the tint, with the opacity of the intensity, ignoring the texture), blended over the first draw. Without a shader pack it runs in the program `surface_emission` of the mod, with premultiplied alpha. With a pack it runs in the program of the pack, which the mod patches (`ColorMaskShaderTransformer`) to take the uniform `bbsSurfaceMode`; that is only done for some packs, so every use checks the program at run time (`MaskedModelColorPass#supportsRedraw`) and draws nothing if it cannot. Facts about the outline before this phase: without a pack the shell was drawn by its own program, which never lights it (so it was already luminous); with a pack it went through the vanilla program, lit by the pack.

**Done.** (1) A stored option `luminous` (D-OG23), on by default (it keeps the look the outline had without a pack), not keyed: an on/off switch of the modifier, in the main section, marked with `*`. (2) **Lit** (off), no pack: the own program lights the shell like the model, with the light coordinates the form is drawn with (`drawColor` takes them now), the two light directions of the game and the normal of the shell, which points into the box and so is the normal of the face of the body that the shell covers; it works with every color mode and the texture modes, since the light multiplies the final color. The depth pass never lights. (3) **Luminous** under a shader pack: the shell goes through the redraw of the luminous paint with its flat color whenever the program of the pack takes it; if it does not, or the outline is textured (the redraw is one flat color and would lose the texture), the shell is drawn lit by the pack as before. With a pack, lit uses the real light coordinates instead of the full-bright ones. (4) The shell of a mob stays luminous without a pack and pack-lit with one: the option does not reach it yet. Strings: label and tip in English and Spanish.

**Checks.** The Geometry check proves the value is stored, survives saving and loading, is not keyed and is on in a new outline. The new GLSL (the light in the vertex shader, the `Lit` uniform, the sampler of the lightmap) compiles only in game, so it is not checked here. Not verified in game: that the program still loads, that a lit outline darkens at night and shows the shade of each side, that luminous stays bright, and what a pack does with each case (the only pack the luminous paint is known to patch is Complementary Reimagined r5.8.1).

## 27. OG7d: effects on the shell, read-only part (November 2026)

No code was changed in this part. What was read, and what it means for the shell.

**How the effects reach a form.** `ModelFormDrawPipeline#meshDraw` builds one callback, `Draw (program, tint, light)`, that draws the geometry of the model with the program it is given. Every effect works by calling it:

| Effect | Where it runs | What it needs from the geometry |
|---|---|---|
| Tint, paint, grade (with masks) | **Inside the first draw** of the body: `ModelSurfaceColorPass#render` → `MaskedModelColorPass`, with the program of the model (`BBSShaders.getModel()`, or the program of the pack, patched) and its uniforms for the layers; limbs with different effects are split by `ColorLimbDraw` | Be drawn by that program, in that call |
| Luminous paint, glow | **Redraws** after the body (`renderAddedPasses`): the same `Draw` with the emission program, full-bright light, a flat color; the glow also captures the geometry to the halo target | The same positions, entity vertex format |
| Enchant Glint | A **redraw** with the glint program, additive, depth test **equal** (it only shows where the first draw wrote depth), limited by the alpha of the model texture, with the UV of the model or the Form mapping (positions as UV, `ModelVAO#formUv`) | Depth already written by the same geometry, a texture alpha, UV |
| Color Alpha (whole form) | The alpha of the draw colour: **already reaches the shell** (`opacity`) | – |
| Color Alpha / pose opacity of a single limb | Written into `group.color.a` by `ColorLimbAlpha` | The shell does not read it: **it does not reach the shell today** |
| Soft forms and No shading | The body is **queued** (`ModelFormSoftDraw`) and drawn later | The shell is drawn at once; its depth waits (known limit of OG3) |

**Why none of them reaches the shell.** The shell is drawn from its own two passes (`drawColor` before the body, `drawDepth` after it) with its own program, outside `meshDraw` and outside the `Draw` callback. Everything the effects do is a call to that callback, so the cheap way in is to let the shell be drawn **through the same callback**: the effects then get the shell for free, with the program, tint and light they bring. The cost is per effect: every redraw is one more draw of the shell.

**Findings that shape the plan.**
1. **Order.** The glint needs the depth of the shell written before it runs; today the depth pass comes after the whole `meshDraw` (glint included). The depth pass of the shell has to move before the redraws.
2. **Nested layers.** Only the outermost layer of a group writes depth, so a glint (depth equal) would show on the outermost layer only. A paint or glow does not have this limit (depth less-or-equal).
3. **Tint, paint and grade run in the program of the model**, whose uniforms the own program of the shell does not have (the mask code is a large GLSL include). Two ways: put the shell through the program of the model while a color effect is on (it then draws like the route under a shader pack: a vertex color and a texture, so Faces and the gradient of the rainbow are reduced to one color and Add, Screen and Mix to Multiply, and the light is the one of the model), or copy the color layers into the own program (heavy, duplicates the include). The first is far smaller and is the recommendation.
4. **The mask of the glint is the texture**: with OG7b the shell has the UV of the opposite face, so the alpha of the model texture works as it does for the body. The Form mapping needs the shells to keep the data of the VAO (`keepFormUvSource`), as the body does.
5. **Shader packs.** The glint and the redraws already have a route for a pack (the vanilla program, or the patched program, checked at run time); the shell's route under a pack is the vanilla program with a white texture, and it would have to follow them. Only the packs that the mod patches are known to work with the luminous paint (Complementary Reimagined r5.8.1).
6. **Out of reach for this series:** soft and No-shading forms (their body is queued; the effects of a queued body are replayed with it, and the shell would have to be queued too), mobs and BOBJ models (no shell of cubes).

**Order proposed.** OG7d1 first (the restructure, the limb opacity and nothing else visible: it is what the three that follow stand on), then OG7d2 (luminous and glow: the simplest effects, and the glow was the missing piece of the author's first test), OG7d3 (glint, which needs the depth reordered) and OG7d4 (color effects, the one with a decision). Each one ends with a check and a list to verify in game.

**Decisions needed from the author before OG7d1.** (a) The glint on nested layers: only the outermost (what depth equal gives) or all of them (a more invasive change). (b) For tint, paint and grade: the route through the program of the model with the reductions of finding 3, or leave the color effects out of the series. (c) Soft and No-shading forms stay without effects on the shell for now.
