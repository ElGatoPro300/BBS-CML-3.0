# Color modifiers — blueprint

> **Status:** **C0 pending.** Design signed off in conversation (decisions D-C1 to D-C17); nothing implemented. One phase per request; every phase ends with a check and a verification list for the user.
> Related: [master_color_masks_plan.md](master_color_masks_plan.md) (pass order, parity rules, Iris notes), [model-color-effects-plan.md](model-color-effects-plan.md) (the transitional `ColorEffects`), [outline-modifier-blueprint.md](outline-modifier-blueprint.md) (the template of this migration), [how-to-modifier.md](how-to-modifier.md) (authoring contract, migration pattern), [modifier-effects-architecture-blueprint.md](modifier-effects-architecture-blueprint.md) (capabilities and the draw-effect hook), [soft-transparency-iris-improvements-blueprint.md](soft-transparency-iris-improvements-blueprint.md), [cml2-to-cml3-port-roadmap.md](../plans/cml2-to-cml3-port-roadmap.md) (blocks **J** and **B**, phase **P11**).

## 1. Problem

Paint, glow, grade and the spatial masks are not stackable today:

- In 3.0 they are one composite value of `ModelForm` (`ColorEffects`, versions 1 to 3): four adjustments, one mask shared by the four, a `paint` and a `glow` input that each carry their own mask. Only model forms and body-part model forms have them. One track holds everything.
- The decision of the project (master plan section 0, roadmap blocks J and B) is that they become **modifier types** on the stack: several instances, scopes form and limb, keyed in the modifier timeline.
- The 2.2 behaviour is the functional spec: paint, glow, tint, grade and masks on Block, Item, Structure, Model, Billboard, Label, Shape, Trail and Extruded forms, with a mask per channel, three shapes and per-bone overrides. 2.2 also has known faults that this design must not carry over (section 3).

## 2. What exists today (read in the code, October 2026)

| Piece | Where | Note |
|---|---|---|
| Domain | `effects.color.ColorEffects`, `SurfaceColor`, `mask.SpatialColorMask` (box / ellipsoid, position, rotation, size, softness), `ColorMaskEvaluator`, `ColorMaskCodec` | Immutable, zero Minecraft. Mask coordinates are blocks in the posed model-root space (the feet are the origin). |
| Render | `ModelColorEffectsPass`, `MaskedModelColorPass`, `ModelSurfaceColorPass`, `ModelGlowRenderer` + `GlowView` + `GlowCompositePass` (halo with radius), `ColorMaskUniformScope`, `PaintUniformScope` | Grade and paint act on the **albedo before lighting** (`model.fsh` calls `bbsApplyColorMask(texture(...))` and lights afterwards). Glow is a second, fullbright draw (`surface_emission.fsh`), with mask and fog. |
| Shaders | `bbs_color_adjustments.glsl`, `bbs_color_mask.glsl`, `bbs_surface_color.glsl`, `surface_emission.*`, `color_effects.*` | Shared includes already exist. |
| Iris | `IrisColorMaskAdapter`, `ColorMaskShaderTransformer`, `ColorMaskTransformMixin` | AST injection on the albedo, allowlist Complementary Reimagined r5.8.1 (also IRLights). |
| Wiring | `ModelFormDrawPipeline` (one call), `UIModelFormPanel`, `ColorEffectsKeyframeFactory`, `KeyframeFactories` | Only model forms. |
| Hook | `FormRenderingContext#drawEffects` | Exists, no renderer runs it yet. |

Differences with 2.2 that matter:

- **Paint:** 2.2 paints after lighting as a flat luminous colour ("strength 1 = no skin or texture visible"); 3.0 paints before lighting, so it is lit and shaded.
- **Masks:** 2.2 has a mask per grade channel (brightness, contrast, hue, saturation), one for paint, one for glow and one for the tint; shapes box, circle and triangle; the volume is sized relative to the form (at scale 1 a model mask is 2 blocks tall, anchored at the feet; structures and billboards use their own bases) so a shape **covers the whole form** by default. 3.0 has one shared mask plus one for paint and one for glow; shapes box and ellipsoid; the default size is 1x1x1 block centred on the feet, so it covers only the feet.
- **2.2 faults (master plan 4.1):** a masked glow lost the bloom of the shader pack (it became a deferred additive overlay drawn after composition), and masked overlays ignored fog and drew over it.
- **Not in 3.0:** `sync` of paint and glow, `paintOnly` of glow, `shaderShadow`, the glow centre / width / height, per-limb overrides (the Limb scope of a modifier replaces them), non-model forms.

## 3. Decisions

| # | Decision |
|---|---|
| D-C1 | **Six modifier types**, category Appearance: **Color Grade** (brightness, contrast, hue, saturation), **Color Tint** (RGB), **Color Paint** (RGB, intensity, `luminous`), **Color Glow** (RGB, intensity, radius), **Color Alpha** (alpha), and **Color Mask** (a spatial mask that other colour modifiers use). Every colour is four keyed floats (`<name>_r/g/b/a`, the Outline precedent D-O8). Scopes FORM and LIMB for the five effects (nested body parts through the same form tree as the Shake); the Color Mask has no render of its own. |
| D-C2 | **Masks live only in the Color Mask.** Grade, Tint, Paint and Glow have no mask of their own; the shared mask, the paint mask and the glow mask of `ColorEffects` disappear. An effect that no mask points at covers its whole scope. |
| D-C3 | **Targeting.** A Color Mask has an explicit list of the colour modifier instances it affects, edited in an **interaction mode** like the Replay bindings: picking a child track picks its parent modifier; a Color Mask cannot target a Color Mask or a Color Alpha (the picker shows them disabled with a tooltip). Hovering an entry of the list highlights it with the colour of its modifier, and highlights the associated track in the modifiers timeline. |
| D-C4 | **Several masks on one effect:** in stack order. The first mask defines the zone; every later one applies its operation to what is accumulated: **union**, **intersect** or **subtract**. Each mask also has **invert** and a **strength** (0 to 1). Only masks (their weights) combine; the mixing of colour comes from stacking the effects themselves. |
| D-C5 | **Shapes:** box, ellipsoid, triangle (front-facing, apex up, in the XY plane, thickness along Z, as in 2.2), each with the `anchor_bottom` option of 2.2. A fourth shape **Texture** comes last (D-C13). |
| D-C6 | **Spaces** (`space`, per mask): **FORM** (default): position and size in fractions of the **bounds of the form**, so 1x1x1 covers the whole form whatever it is (humanoid, block, structure, billboard); **MODEL**: blocks in the posed model-root space, what the saved `color_effects` use today, and what the migration writes; **WORLD**: blocks in the world, fixed while the form moves (own phase, section 7). A form scale of 2 makes a MODEL block 2 world blocks. A mask in a **Limb-scope** modifier uses the same three spaces and always the space of the **whole form**, never the bone. This corrects today's default, a small volume at the feet. |
| D-C7 | **Softness** is the existing inward fraction (0 hard edge, default 0). No visual parity with the blur of 2.2 is pursued. |
| D-C8 | **Paint luminous** (`luminous`, default off): without shader packs, a post-lighting branch in the model shader (cheap, no extra draw); with Iris, a second fullbright draw with alpha blending like the glow emission (one extra draw, only when the toggle is on). Default off keeps today's pre-lighting paint. |
| D-C9 | **Glow** keeps intensity (negative darkens) and the radius halo. The 2.2 `paintOnly` is obtained by pointing the same Color Mask at the paint and at the glow. |
| D-C10 | **Tint** multiplies by default; **add** and **replace** are options; RGB only, no alpha. The **base colour of the form stays a property** (unmasked, global, with its own track); the modifiers apply on top of it. |
| D-C11 | **Alpha** multiplies the opacity the form already has (**multiply**, default) or **sets** it (**set**). It is **never masked**: it covers the whole form (FORM) or the chosen limbs / body parts (LIMB), so Color Mask and Color Alpha are incompatible by design. It enters through the existing opacity routes (soft opacity, shadow, picking unchanged). Per-limb opacity exists in 2.2 (`ModelGroup.color`, `PoseTransform`) and 3.0 has the limb machinery (`ModelFormSoftDraw`, `ModelPoseSnapshot`); the wiring is checked in C0. |
| D-C12 | **Render rules for every form:** (1) pass order by kind is the one of the master plan (tint, paint, glow, grade); within a kind, stack order; (2) **no effect is a deferred overlay**: each is a redraw **inside the pass of the form**, so the bloom of the pack and the fog apply; (3) every effect shader includes the fog and the mask; (4) shadow and picking passes never run an effect; (5) Iris support stays limited to Complementary Reimagined r5.8.1, anything else renders the form unmasked. |
| D-C13 | **Texture mask** (after everything): any texture, read as luminance times its alpha (so a coloured PNG works as black and white), projected on the **front face (XY) of the mask volume** with thickness along Z, like the other shapes; outside the image the value is 0. It has its own texture track (the existing texture-track behaviour, including the numeric suffix that advances the image), grouped in a subgroup that opens when the shape is Texture and stays reachable but hidden otherwise. The meaning of softness for a texture is decided in its phase. |
| D-C14 | **Layers** (the same on every form, so a port to another game version touches the lowest one): **domain** (modifier data, mask volumes, the weight functions, the composition of masks; pure Java, testable); **planner** (version-agnostic: from the resolved modifiers of a form to a `ColorPassPlan`, an ordered list of passes with their masks); **executors** (one per form family: model, block / item, structure, flat, framebuffer; they own the draw and the GL state, through a thin render adapter); **shared GLSL includes**. Nothing monolithic: no `BlockEffectOverlayUniforms`-like god object, no state per renderer. |
| D-C15 | **Migration** of `color_effects` (versions 1 to 3, form and keyed tracks, model blocks, films, states) into modifiers with fixed ids (`legacy_color_grade`, `legacy_color_paint`, `legacy_color_glow`, `legacy_color_mask_<n>`), only for what was active, following the pattern of `how-to-modifier.md` (steps 1 to 6) and `OutlineMigration`. Masks are written in MODEL space and point at the modifiers they belonged to; keyed tracks move to the parameters; the old value, editor and strings are removed, reusing the already translated texts. |
| D-C16 | **Variables:** every parameter, mask component and the target list are declared variables (authoring contract item 12, checked by `ModifierTypeContractCheck`). |
| D-C17 | **Cost:** the planner skips an effect that cannot show, a mask volume that does not meet the bounds of the form skips the redraw, and the shader discards at weight 0 (phase C7). |

## 4. Parameters (working names, ids settle in C1)

| Type | Parameters (all keyed unless marked) |
|---|---|
| Color Grade | `brightness` 0, `contrast` 1, `hue` 0 (degrees, turns kept), `saturation` 1 |
| Color Tint | `color_r/g/b`, `mode` (multiply, add, replace; not keyed), `strength` |
| Color Paint | `color_r/g/b`, `intensity` (negative darkens), `luminous` (boolean) |
| Color Glow | `color_r/g/b`, `intensity` (negative darkens), `radius` |
| Color Alpha | `alpha`, `mode` (multiply, set; not keyed) |
| Color Mask | `shape`, `space`, `position_x/y/z`, `rotation_x/y/z`, `size_x/y/z`, `softness`, `strength`, `op` (union, intersect, subtract), `invert`, `anchor_bottom`, `targets` (list of instance ids, not keyed) |

All also have `enabled` (the package row) and the envelope when it makes sense, as the contract requires.

## 5. Phases

One phase per request.

| Phase | Level | Content | Done when |
|---|---|---|---|
| **C0** | **Low** | Read-only: the exact saved formats (form data, replay and state tracks, model block, versions 1 to 3 of `color_effects`); how `ModelFormDrawPipeline`, `ModelFormSoftDraw`, the Trail copies, picking, shadow and offscreen paths use the colour pass; where the form bounds are available for each form type; per-limb opacity in 3.0; the meaning of 2.2 `sync` and `shaderShadow` and what to do with them; the limit of masks per effect in a shader (proposal 4) and what happens beyond it. Results written into this document. | The unknowns of sections 2 and 7 are answered. |
| **C1** | **Medium** | Domain only: mask volume (shapes, spaces FORM and MODEL, softness), the weight functions and the composition of masks (union, intersect, subtract, invert, strength), the six modifiers and their types (data, registered, serializable, variables declared, no UI, no render). | A pure check covers the weights, the compositions and a round trip of every modifier. |
| **C2** | **High** | Capability and resolution: `IColorModifier` writing a per-frame table in the render context, the planner producing the `ColorPassPlan`, the mask uniforms for several masks, Color Grade and Color Tint on **model forms, FORM scope**, with their panels, the Color Mask panel with the interaction-mode target list and the hover highlight, the strings (22 languages). The old `colorEffects` keeps working, so the output can be compared. | Grade and Tint on a model form, masked by one and by two Color Masks. |
| **C3** | **High** | Color Paint (with `luminous`) and Color Glow (intensity, radius halo) on model forms, FORM scope; bloom and fog with masks. | Masked glow keeps the bloom and the fog; luminous paint works with and without shaders. |
| **C4** | **High** | LIMB scope of the effects (cubic and BOBJ models, restricted redraw as the Outline does) and **Color Alpha** (FORM and LIMB). | An effect on one limb; two effects on different limbs; alpha on a limb. |
| **C5** | **Medium** | Triangle shape and `anchor_bottom`; the form-relative default (FORM space) confirmed on non-humanoid models. | A mask covers the whole form by default. |
| **C6** | **High** | Migration of `color_effects` and removal of the old value, editor, keyed track and strings. | A form, a model block and a film saved with `color_effects` open with the modifiers and look the same. |
| **C7** | **Medium** | Cost: skip an effect that cannot show, skip the redraw when the mask volume misses the bounds of the form, discard at weight 0, restricted bone redraw when a mask covers few bones. | Measured frame time with a large form and a small mask is close to the form without the effect. |
| **C8** | **High** | Other forms, one phase each in this order: **Block and Item**, **Structure**, **flat forms** (Billboard, Label, Shape, Trail, Extruded), **framebuffer** (treated like a billboard: an image of an entity). Each adds its executor on the shared domain and planner. | Parity with 2.2 on that form, with and without shaders. |
| **C9** | **High** | WORLD space: a research phase first (does Iris give the shader the world position of a fragment? camera-relative precision?), then the implementation. | A mask fixed to a block colours a form that walks through it. |
| **C10** | **High** | Texture shape (D-C13): research (sampling, mipmaps, softness) then implementation and its track. | A heart texture masks a form like the box does. |

## 6. Verification (every phase adds its own to this list)

- Glow with a mask, with and without Complementary r5.8.1: the bloom exists only on the masked zone; the fog attenuates it at distance (the two faults of 2.2).
- Masked paint, tint and grade under fog and in the dark.
- Two masks on one effect (union, intersect, subtract, invert), and an effect with none.
- A mask on a scaled form (FORM, MODEL) and on a limb-scope effect.
- Shadow, picking, outline and soft opacity unchanged; Trail copies keep their effects.
- Old films and model blocks after the migration.
- Language switching of every new label.

## 7. Open points

- **WORLD space** depends on what Iris exposes (C9, research first).
- **Number of masks per effect** in one shader: proposal 4; the fallback beyond it is decided in C0 / C2.
- **The Texture shape:** the meaning of softness, sampling and mipmaps (C10).
- **Per-limb opacity** wiring in 3.0 (C0).
- **The 2.2 options** `sync` and `shaderShadow` (C0): to be dropped or mapped; none is promised.
- **Iris compatibility** is limited to Complementary r5.8.1 (accepted).
