# Color modifiers — blueprint

> **Status:** **C0 ✅ (section 8), C1 ✅ (section 9), C2 ✅ (section 10), C2c ✅ (section 11), C3 ✅ (section 12), C4 ✅ (section 13), C5 ✅ (section 14), C6 ✅ (section 15), C7 ✅ in part (section 16), C8a ✅ Block and Item (section 17), C8b ✅ Structure (section 18), C8c ✅ flat forms in part (section 19), C8d ✅ Framebuffer (section 20); C8 is complete, C9 ✅ (section 21), C10a ✅ Texture shape (section 22), C10b ✅ texture track (section 23); the series is complete.** Design signed off in conversation (decisions D-C1 to D-C21); nothing implemented. One phase per request; every phase ends with a check and a verification list for the user.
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
| D-C8 | **Paint luminous** (`luminous`, default off): a second fullbright redraw in one flat colour with alpha blending, like the glow emission, with and without shader packs (one extra draw, only when the toggle is on and the intensity is positive). The post-lighting branch in the model shader that this decision first named for the no-shader case was dropped in C3: the native model shader cannot be compiled outside the game, so an untested edit of the lighting path was a worse risk than one extra draw. Default off keeps today's pre-lighting paint. | **Update (Outline series, OG14):** with a shader pack the luminous redraw is no longer drawn through the program of the pack but queued to the one drawn after the pack composed the frame, with the own programs, as 2.2 does with its frame-end paint overlay; see section 40 of [outline-geometry-modifier-blueprint.md](outline-geometry-modifier-blueprint.md).
| D-C9 | **Glow** keeps intensity (negative darkens) and the radius halo. The 2.2 `paintOnly` is obtained by pointing the same Color Mask at the paint and at the glow. |
| D-C10 | **Tint** multiplies by default; **add** and **replace** are options; RGB only, no alpha. The **base colour of the form stays a property** (unmasked, global, with its own track); the modifiers apply on top of it. |
| D-C11 | **Alpha** multiplies the opacity the form already has (**multiply**, default) or **sets** it (**set**). It is **never masked**: it covers the whole form (FORM) or the chosen limbs / body parts (LIMB), so Color Mask and Color Alpha are incompatible by design. It enters through the existing opacity routes (soft opacity, shadow, picking unchanged). Per-limb opacity exists in 2.2 (`ModelGroup.color`, `PoseTransform`) and 3.0 has the limb machinery (`ModelFormSoftDraw`, `ModelPoseSnapshot`); the wiring is checked in C0. |
| D-C12 | **Render rules for every form:** (1) tints, paints and grades run in stack order, whatever their kind (changed on 2026-12-23, see "Colours in the order of the stack" at the end; before, by kind: tint, paint, grade), then the glows and the luminous paints; (2) **no effect is a deferred overlay**: each is a redraw **inside the pass of the form**, so the bloom of the pack and the fog apply; (3) every effect shader includes the fog and the mask; (4) shadow and picking passes never run an effect; (5) Iris support stays limited to Complementary Reimagined r5.8.1, anything else renders the form unmasked. |
| D-C13 | **Texture mask** (after everything): any texture, read as luminance times its alpha (so a coloured PNG works as black and white), projected on the **front face (XY) of the mask volume** with thickness along Z, like the other shapes; outside the image the value is 0. It has its own texture track (the existing texture-track behaviour, including the numeric suffix that advances the image), grouped in a subgroup that opens when the shape is Texture and stays reachable but hidden otherwise. The meaning of softness for a texture is decided in its phase. |
| D-C14 | **Layers** (the same on every form, so a port to another game version touches the lowest one): **domain** (modifier data, mask volumes, the weight functions, the composition of masks; pure Java, testable); **planner** (version-agnostic: from the resolved modifiers of a form to a `ColorPassPlan`, an ordered list of passes with their masks); **executors** (one per form family: model, block / item, structure, flat, framebuffer; they own the draw and the GL state, through a thin render adapter); **shared GLSL includes**. Nothing monolithic: no `BlockEffectOverlayUniforms`-like god object, no state per renderer. |
| D-C15 | **Migration** of `color_effects` (versions 1 to 3, form and keyed tracks, model blocks, films, states) into modifiers with fixed ids (`legacy_color_grade`, `legacy_color_paint`, `legacy_color_glow`, `legacy_color_mask_<n>`), only for what was active, following the pattern of `how-to-modifier.md` (steps 1 to 6) and `OutlineMigration`. Masks are written in MODEL space and point at the modifiers they belonged to; keyed tracks move to the parameters; the old value, editor and strings are removed, reusing the already translated texts. |
| D-C16 | **Variables:** every parameter, mask component and the target list are declared variables (authoring contract item 12, checked by `ModifierTypeContractCheck`). |
| D-C18 | **Dropped from 2.2** (C0): `sync` of paint and glow ("Sync with model", a workaround for the deferred overlay following the pose) and `shaderShadow` (a constant, always 1). The redraw of 3.0 uses the same geometry and pose, and the shadow pass never runs an effect. |
| D-C19 | **At most 4 masks per effect**, enforced by the UI (the picker refuses a fifth with a tooltip). The shader evaluates an array of masks with a constant bound. **Superseded by the setting `color_effect_limit`** (4 to 16, held back by the card; the glows and luminous paints have no limit): see section 20 of [enchant-glint-modifier-blueprint.md](enchant-glint-modifier-blueprint.md). |
| D-C20 | **The plan is an immutable snapshot** taken when the form is submitted to draw: soft and No-shading forms are drawn later, from queues, after the form states are undone. |
| D-C21 | **Form bounds** are one small provider per form family (section 8.3); a mask in FORM space reads them. |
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
| **C0** ✅ | **Low** | Read-only: the exact saved formats (form data, replay and state tracks, model block, versions 1 to 3 of `color_effects`); how `ModelFormDrawPipeline`, `ModelFormSoftDraw`, the Trail copies, picking, shadow and offscreen paths use the colour pass; where the form bounds are available for each form type; per-limb opacity in 3.0; the meaning of 2.2 `sync` and `shaderShadow` and what to do with them; the limit of masks per effect in a shader (proposal 4) and what happens beyond it. Results written into this document. | The unknowns of sections 2 and 7 are answered. |
| **C1** ✅ | **Medium** | Domain only: mask volume (shapes, spaces FORM and MODEL, softness), the weight functions and the composition of masks (union, intersect, subtract, invert, strength), the six modifiers and their types (data, registered, serializable, variables declared, no UI, no render). | A pure check covers the weights, the compositions and a round trip of every modifier. |
| **C2** ✅ | **High** | Capability and resolution: `IColorModifier` writing a per-frame table in the render context, the planner producing the `ColorPassPlan`, the mask uniforms for several masks, Color Grade and Color Tint on **model forms, FORM scope**, with their panels, the Color Mask panel with the interaction-mode target list and the hover highlight, the strings (22 languages). The old `colorEffects` keeps working, so the output can be compared. | Grade and Tint on a model form, masked by one and by two Color Masks. |
| **C2c** ✅ | **Medium** | The interaction mode for the target list of a Color Mask (D-C3): pick the effects on the modifiers timeline (a child track picks its parent), the eligible tracks pulse, and hovering an entry of the list highlights it and its track. Replaces the plain checkbox list of C2. | Picking and highlighting work in the film modifiers timeline. |
| **C3** ✅ | **High** | Color Paint (with `luminous`) and Color Glow (intensity, radius halo) on model forms, FORM scope; bloom and fog with masks. | Masked glow keeps the bloom and the fog; luminous paint works with and without shaders. |
| **C4** ✅ | **High** | LIMB scope of the effects (cubic and BOBJ models, restricted redraw as the Outline does) and **Color Alpha** (FORM and LIMB). | An effect on one limb; two effects on different limbs; alpha on a limb. |
| **C5** ✅ | **Medium** | Triangle shape and `anchor_bottom`; the form-relative default (FORM space) confirmed on non-humanoid models. | A mask covers the whole form by default. |
| **C6** ✅ | **High** | Migration of `color_effects` and removal of the old value, editor, keyed track and strings. | A form, a model block and a film saved with `color_effects` open with the modifiers and look the same. |
| **C7** ✅ (part) | **Medium** | Cost: skip an effect that cannot show, skip the redraw when the mask volume misses the bounds of the form, discard at weight 0, restricted bone redraw when a mask covers few bones. | Measured frame time with a large form and a small mask is close to the form without the effect. |
| **C8** ✅ | **High** | Other forms, one phase each in this order: **Block and Item**, **Structure**, **flat forms** (Billboard, Label, Shape, Trail, Extruded), **framebuffer** (treated like a billboard: an image of an entity). Each adds its executor on the shared domain and planner. | Parity with 2.2 on that form, with and without shaders. |
| **C9** ✅ | **High** | WORLD space: a research phase first (does Iris give the shader the world position of a fragment? camera-relative precision?), then the implementation. | A mask fixed to a block colours a form that walks through it. |
| **C10** ✅ | **High** | Texture shape (D-C13): research (sampling, mipmaps, softness) then implementation and its track. | A heart texture masks a form like the box does. |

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
- **The Texture shape:** the meaning of softness, sampling and mipmaps (C10).
- **Per-limb opacity** is wired (8.4); C4 confirms how a pose modifier writes it.
- **The Iris AST injection with an array of masks** (D-C19) is the riskiest piece of C2: today it declares uniforms for two masks.
- **Iris compatibility** is limited to Complementary r5.8.1 (accepted).

## 8. C0 results (read-only, October 2026)

### 8.1 Saved formats

- `color_effects` is a `ValueColorEffects` (a `BaseKeyframeFactoryValue`) of `ModelForm`, registered in `KeyframeFactories` under `color_effects`. It is saved with the form (forms, model blocks, films and states embed the form data) and keyed as an ordinary form property track (path: the chain of body-part indices plus `color_effects`) in `Replay` and `AnimationState`.
- Payload (`ColorEffectsKeyframeFactory`): `version` 1 to 3; `brightness`, `contrast`, `hue`, `saturation`; version 2 adds `mask` (`enabled`, `shape` box or ellipsoid, `position`, `rotation`, `size` as `{x,y,z}`, `softness`); version 3 adds `paint` and `glow` (`r`, `g`, `b`, `intensity`, `radius`, and each its own `mask`). A version outside 1 to 3 decodes to the default; an unknown mask shape decodes to a disabled mask.
- Keyframes interpolate every channel, with the full hue turns and the discrete shape and enabled switch (`ColorMaskInterpolation`). The mask is expressed in **blocks of the posed model-root space**, so the migration writes `space = MODEL` (D-C6).
- The migration hook exists: `Form#fromData` already calls `OutlineMigration.migrateForm(this, map)` with the raw map, and the holders of tracks call the same pattern for `Replay` and `AnimationState` (how-to-modifier.md, "Turning a form property into a modifier"). C6 adds its own call there.
- Only `ModelForm` has the value; body-part model forms use their own. No other form type reads it.

### 8.2 Draw paths

- **One consumer:** `ModelFormDrawPipeline#renderGeometry` reads `form.colorEffects` and passes it to `meshDraw`, which calls `ModelSurfaceColorPass.render(effects, picking = stencilMap != null, ...)` around `ModelInstance.render`. Equipment, held items, armor and the head slot are drawn **without** effects; the outline capture uses the original texture.
- **Bypasses:** picking (`stencilMap != null`) and the Iris shadow pass (`BBSRendering.isIrisShadowPass()`) draw the plain mesh. `ModelColorEffectsPass`, `GlowView` and `GlowCompositePass` draw inside `BBSRendering.renderOffscreen`, which `ModelGlowRenderer` also reads (`isRenderingOffscreen`) to decide between a world capture and a preview one.
- **Soft and No-shading forms:** `ModelFormSoftDraw.Request` receives the mesh draw as a lambda and a flag (`effects.isNeutral()`: a limb with several cubes is not sorted cube by cube when the effects are not neutral, since they repeat per entry). The draws run later, from queues, after the form states are undone; the shape keys are therefore copied at submit time. The colour plan must be captured the same way (D-C20).
- **Trail copies** draw through the normal form path (`CopyRenderer`, `FormUtilsClient.render`), so they keep the effects of the form today. With modifiers, the colour table travels in the render context, is copied with it and is multiplied by the opacity of the copy, as the Outline does (D-O7).
- **Pose snapshots:** `ModelPoseSnapshot` saves and restores `group.color`, which is how limb opacity and the restricted redraws already work.

### 8.3 Form bounds (for the FORM space)

There is no bounds API for forms in 3.0 (only the entity hitbox, `StubEntity#getPickingHitbox`). Each family needs a small provider, read once and cached where it is static:

| Form | Source |
|---|---|
| Model (cubic) | Axis-aligned box of the cubes of `ModelInstance.model.getAllGroups()` at the rest pose (so the mask does not jitter while the model animates) |
| Model (BOBJ) | Box of the rest-pose vertices |
| Mob | The vanilla entity dimensions |
| Block, Item | Unit cube |
| Structure | `StructureFormRenderer`'s `data.size` (`Vec3i`) |
| Billboard, Label, Shape, Extruded, Trail | The quad / text / shape extents the renderer already computes |
| Framebuffer | Its quad from `width` and `height` (treated like a billboard) |

### 8.4 Per-limb opacity

Exists in 3.0: `PoseTransform.color` (alpha included) is copied to `ModelGroup.color` (cubic: `CubicCubeRenderer`, `CubicVAORenderer`) and to `BOBJModel` bone alpha (`bone.alpha = transform.color.a`); `BOBJVertexAlpha` spreads it over the vertices by skin weights; `ModelFormSoftDraw` and `SoftOpacityPolicy` classify each bone by `group.color.a`. `PoseTarget` already hands a pose modifier the `Pose` of the model, so a Color Alpha in LIMB scope can write `color.a` of the bones it covers (multiply or set), the way the Shake writes transforms. The FORM scope has no pose to write: it changes the alpha of the draw colour (`color.a` of `renderGeometry`) through the render hints of the form. Both enter the existing soft-opacity routes. C4 confirms that the pose a modifier receives is a copy, not the stored one.

### 8.5 The 2.2 options

- `shaderShadow` of `PaintSettings`: `resolveAutoShaderShadow` returns the constant `SHADER_SHADOW_DEFAULT` whatever the intensity; the real shadow control is the form's own `shaderShadow` and its opacity. Dead: dropped (D-C18).
- `sync` of paint and glow: the UI says "Change this option if there is a display problem"; in `ModelFormRenderer` it only makes the deferred overlay apply the pose snapshot (`applyPoseSnapshot = syncedGlow || glowHasSpatialMask`). It is a workaround of the deferred overlay path, which 3.0 does not have: dropped (D-C18).
- `paintOnly` of glow: kept as behaviour through the shared Color Mask targets (D-C9).
- The 2.2 merge of the overlays of the bones (`mergePaintSettings`: colours multiply, intensities add, `radius` is the maximum) is the reference for how several modifiers of one kind combine on one target: **colours multiply, intensities add**, to be confirmed in C2 / C3.

### 8.6 Masks per shader

Today the model shader evaluates two masks (`bbsColorMask*` for the shared one and `bbsPaint*`), uploaded by `ColorMaskUniformScope` and `PaintUniformScope`, and the Iris adapter injects the same two declarations by AST. The new design needs, per effect, a bounded array (D-C19): a constant loop of 4, with a `mat4` (from view), a `vec3` of shape / softness / validity and a packed operation / strength / invert per entry. Three effects in the main shader (Grade, Tint, Paint) use 12 entries at most, which is far under the uniform limit. A fifth mask on one effect is refused by the picker instead of falling back to extra passes (the weights of several passes cannot be combined without an offscreen target). The AST transformer has to declare the arrays and the loop: this is the main risk of C2 and gets its own check.

### 8.7 Consequences for the next phases

- C1 can start: nothing found changes the domain design.
- C2 must define the immutable `ColorPassPlan` (D-C20) and the bounds providers for model forms first (8.3).
- C6 has all the hooks it needs (8.1).

## 9. C1 implementation notes ✅ (domain only)

- **Mask domain** (`modifiers.color.mask`, zero Minecraft): `ColorMaskShape` (box, ellipsoid, triangle), `ColorMaskSpace` (FORM, MODEL; WORLD arrives with C9), `ColorMaskOp` (union, intersect, subtract, with `combine`), `ColorBounds` (the box of a form, `UNIT` when unknown), `ColorMaskVolume` (the weight at a point), `ColorMaskLayer` (volume, operation, invert, strength) and `ColorMaskComposer` (the masks of an effect in stack order, `MAX_MASKS = 4`).
- **Volume math** keeps the conventions of the saved masks: rotation in degrees, inverse of `T * Rz * Ry * Rx * S`, full-extent sizes, softness as an inward fraction with a smoothstep, a volume with no size affects nothing. In FORM space the position is a fraction of the bounds (0 is the centre) and the size a multiple of them; with `anchorBottom` the bottom face of the volume, not its centre, sits at the vertical position (in MODEL space at `position_y`). The triangle uses the metric `max(-y, 2|x| + y, |z|)` in normalized coordinates (apex up, base on y = -1, thickness along Z).
- **The six modifiers** (`modifiers.color`): `ColorGradeModifier`, `ColorTintModifier`, `ColorPaintModifier`, `ColorGlowModifier`, `ColorAlphaModifier`, `ColorMaskModifier`, each with its type (ids `bbs:color_grade`, `color_tint`, `color_paint`, `color_glow`, `color_alpha`, `color_mask`) registered in `BuiltInModifierTypes`. Data only: no capability, no render, no panel. Every parameter is keyed and a declared variable (`ColorVariables`), `enabled` is the package row. Not keyed: `mode` (tint, alpha), and the mask's `shape`, `space`, `op` and the target list `color_targets` (a set of instance ids; a different id from `targets`, the Limb bone set). The mask has the Form scope only; the effects have Form and Limb.
- **Neutral defaults:** a new modifier changes nothing (grade 0 / 1 / 0 / 1, tint white, paint and glow with intensity 0, alpha 1); a new mask is a plain union at full strength covering the whole form. Ranges: paint intensity -1 to 1, glow intensity -1 up, radius 0 to 128, hue +-3600, sizes non-negative.
- **Shared base:** `ColorModifierType` derives the animatable list, the child rows (without `enabled`), the variables and the scopes from the variable list of each type, so a type is a few lines.
- **Strings (22 languages):** 6 type names (`types.bbs:color_*`), 24 variable names (`var.color.<id>`, the colour channels and axes composed from a word and the letter) and 9 shared descriptions (`var.color.<kind>.description`). Not reviewed by native speakers (least certain: ur, th, fa, he, az, ar).
- **Checks:** `tools/check_color_modifiers.py` (`ColorModifiersCheck`): 8,000 random points against `ColorMaskEvaluator` (a MODEL volume gives the weights of the saved mask it comes from, box and ellipsoid, with rotation and softness), FORM space (corners, edges, anchor to the bottom, a shifted position, no bounds), the triangle, the ellipsoid, softness, the empty and invalid cases, the composition (none, one, union, intersect, subtract, invert, strength, first operation ignored, the limit of 4), enum fallbacks, and for the six types: registered, own type, scopes, a save and a load keeping every value, the mask's stored values and the target list. `ModifierTypeContractCheck` (extended in the variables plan) now walks the six new types: every parameter is a declared variable with its strings in `en_us.json`. Both pass, with the earlier modifier checks and `compileClientJava`.
- **Visible side effect:** the six types are registered, so the Add modifier menu lists them under Appearance with their names; adding one works (the stack panel handles a type with no client descriptor) but does nothing until C2. In C2 the descriptors, panels and timeline labels arrive.
- **Not verified in game:** adding one of the six to a stack and saving / loading a form with them.

## 10. C2 implementation notes ✅ (Grade and Tint on model forms, FORM scope)

- **Split of the phase.** C2 grew too large to be one request, so it was built in two steps and the interaction-mode picker became **C2c**: (a) the capability, the plan, the shader and the render; (b) the inspectors, descriptors and strings. The target list of the Color Mask is, for now, a plain list of toggles of the colour effects in the host stack; the interaction mode (pick on the timeline, hover highlight) is C2c.
- **Capability and walk:** `IColorModifier#contributeColor(ColorTarget, ModifierEnv)` (`modifiers.effects`), implemented by Grade, Tint and Mask. The walk that collects into a per-form table was extracted from `OutlinePlayback` into `ModifierStackWalk` (ancestors' stacks, the form's own, the context stack; each modifier at its own tick; the rules prepared once); `OutlinePlayback` and the new `ColorPlayback` use it, with no change of behaviour for the Outline. A colour modifier reaches the form only if it is not muted, its keyed `enabled` is on, its scope is Form and the stack is the form's own (`ColorModifier#reaches`); the Limb scope arrived in C4 (section 13). Keyed values go through `ModifierParamResolver`, so the Variables rules reach them.
- **Table and plan (domain):** `ColorTable` collects the effects and the masks of a frame; `plan()` gives the immutable `ColorPassPlan`: tints first, then grades (master plan order), stack order inside each kind (since 2026-12-23 plain stack order, see the end), effects that change nothing left out, at most 4 effects and 4 masks per effect. A mask applies to the effects whose instance id is in its `color_targets`; a mask that points at nothing, or is disabled, contributes nothing (an effect with no mask covers its whole scope).
- **Shader:** `bbs_color_mask.glsl` evaluates the plan: `bbsFxCount`, per effect its kind, values, tint mode and mask count, and per mask the matrix from view space, the shape (box, ellipsoid, triangle), softness, validity, operation, invert and strength, with the same composition as `ColorMaskComposer` (first mask defines the zone). It runs before the legacy path, so the old `ColorEffects` keep working next to the modifiers until C6. The Iris AST adapter injects the include as it is, so the Complementary path gets it with no change of its own.
- **Render:** `ColorModifierPlans.planOf(form)` reads the plan like the Outline reads its table; `ModelFormDrawPipeline` takes it (and the bounds from `ModelColorBounds`: the box of the cubes of a cubic model or the vertices of a BOBJ one, at rest, with a person-sized box as fallback) and `ModelSurfaceColorPass` / `MaskedModelColorPass` pass it on; `ColorLayerUniformScope` uploads it to the actual program for the length of the draw and restores the count on close. A non-empty plan forces the shader path (never the global texture pass); a program without the layer uniforms draws unmasked, never as a global adjustment. The soft-draw request counts the plan, so a form with colour modifiers is not sorted cube by cube. Picking and the Iris shadow pass still bypass every effect. `ColorMaskVolume#frame` gives the centre and half extents the matrix needs (`ColorMaskMatrices.fromView(volume, bounds, rootView)`).
- **UI:** `ColorModifierClientDescriptor` (name, icon, accent colour, parameter labels named like the variables, the panel) registered for the six types; panels for Grade (four trackpads), Tint (colour, strength, mode) and Mask (shape, space, operation, position / rotation / size as three trackpads each, softness, strength, invert, anchor to the bottom, and the list of targets), on a shared `UIColorModifierPanel` that writes through the animatable sink in a film or a state and to the stored value in the form editor. Paint, Glow and Alpha have a descriptor but no panel until C3 and C4 (the inspector shows its empty hint).
- **Strings:** 24 new keys per language (22): the section titles, the tint modes, the shapes, spaces and operations, the row labels and the two texts of the target list; the labels of the parameters reuse the `var.color.*` names. Not reviewed by native speakers (least certain: ur, th, fa, he, az, ar).
- **Checks:** `ColorModifiersCheck` now also covers the plan (order, values, masks per effect, neutral effects, disabled / muted / Limb-scope / nested modifiers, the limits of 4 and 4); `tools/check_color_effects.py --gpu` runs the new `ColorLayersShaderCheck` on the real transformed GLSL: unmasked tint, tint replaced and half strength, tint added, union, intersection, subtraction, invert, mask strength, triangle and ellipsoid masks, a grade with a mask, a tint and a grade together, and the count restored outside the scope; the earlier colour GPU checks (including the legacy mask on the same include) still pass. All the earlier modifier checks pass.
- **Known limits:** the plan covers Grade and Tint only (Paint and Glow in C3, Alpha in C4); the Limb scope is C4; a Grade or Tint without a mask on a shader pack that is not Complementary r5.8.1 draws unmasked (not graded) until the unmasked global texture pass is reused for it in C6; the bounds of a mob or a model made only of meshes are the person-sized fallback.
- **Not verified in game:** adding the modifiers from the menu, their inspectors, a Grade / Tint / Mask on a model form with and without shaders, the mask moving with the form, keyed values in a film, and the legacy colour effects next to them.

## 11. C2c implementation notes ✅ (interaction mode and hover highlight)

- **State (domain):** `InstancePickState` (`modifiers.interaction`, no UI): `begin(eligible, picked, ended)`, `pick(instanceId)`, `cancel()`, `highlights(instanceId)`, `hover` / `clearHover`. While the mode is active every click is consumed (no key is inserted) and an eligible instance is passed to `picked`; the mode stays active so several effects can be chosen; right click or Esc leave it. An instance is highlighted when it is eligible in the active mode or when it is hovered from a list.
- **Timeline:** `UIModifiersTimelineView` owns one `InstancePickState` and wires it to the existing track-pick hooks of its keyframes view (`trackPickHandler`, `trackPickHighlight`, `trackPickActive`, `trackPickCancel`), which are the same hooks the Replay bindings use in the replay editor. A click on any track of a modifier, child or package row, resolves to its instance id (`ModifierKeyframePaths.extractInstanceId`), so picking a child track picks its parent (D-C3). The eligible tracks pulse with their own modifier colour, stronger under the cursor, and a hint card says how to finish. `UIModifierPanel#setInstancePick` hands the state to the inspector; the form editor, which has no timeline, passes none and shows no button.
- **Inspector of the Color Mask:** a "Pick on timeline" button (it reads "Done" while the mode runs) above the list of the colour effects of the stack; clicking a track toggles that effect in `color_targets` and the list follows. Each row (`UIColorTargetToggle`) washes with the colour of its modifier when hovered and highlights the tracks of that modifier on the timeline. The mode ends when another modifier is shown or the inspector closes.
- **Strings:** 3 new keys per language (22): the button, "Done" and the hint. Not reviewed by native speakers (least certain: ur, th, fa, he, az, ar).
- **Check:** `ColorModifiersCheck` covers the state (inactive consumes nothing, eligible highlighted, every click consumed and only eligible ones chosen, stays active, cancel tells once, hover without the mode, clearing another instance keeps the hover). The wiring is compile-verified only.
- **Not verified in game:** picking on the film modifiers timeline (child and package rows, right click and Esc), the pulse and the hover highlight, and the button state.

## 12. C3 implementation notes ✅ (Paint, luminous paint and Glow on model forms, FORM scope)

- **Plan:** `ColorPassPlan.Kind` is now tint, paint, grade (run by the shader before lighting, `inShader()`), then glow and luminous (redraws of the form). `Step` gained `e` (the glow radius). `ColorTable` has `addPaint`, `addLuminousPaint` and `addGlow`; paint and glow with intensity 0 are left out; at most 4 effects per group (the shader's, the glows, the luminous paints). `shaderSteps()`, `passes(kind)` and `of(step)` split the plan for the renderer. The Paint modifier contributes a luminous step only when `luminous` is on and the intensity is positive; a negative intensity darkens before lighting whatever the toggle says.
- **Shader:** the effect loop knows a third kind, paint (positive blends toward the colour, negative multiplies, as the legacy surface mode 1). `bbs_surface_color.glsl` has mode 3, a flat colour whose alpha is the intensity and the weight. In a redraw (`bbsSurfaceMode` not 0) with a plan, `bbsApplyColorMask` takes the weight of the first effect from `bbsFxWeight(0)`, so a glow or a luminous paint is restricted by up to 4 masks; without a plan the legacy single mask still applies. The fog already attenuates the redraw (`surface_emission.fsh`, `glow_capture.fsh`), so a masked glow does not draw over it.
- **Render:** `ModelSurfaceColorPass` runs the main grading pass with the shader steps, then the legacy glow, then each glow of the plan and each luminous paint. A glow keeps the halo (`ModelGlowRenderer#capture` and `GlowView#capture` take the masks and the bounds, so the halo is also restricted to the masked zone) and the fullbright redraw with the HDR magnitude; a negative intensity darkens. The luminous paint draws with white tinted by the form opacity at full light, blending as premultiplied colour with the native shader and as straight alpha with a shader pack's program. `MaskedModelColorPass#renderSurface` takes the single-effect plan; mode 3 uses the same emission program.
- **UI:** panels for Paint (colour, intensity, luminous) and Glow (colour, intensity, radius), on the shared `UIColorModifierPanel`, which now also holds the RGB picker used by Tint, Paint and Glow. 2 new strings per language (the section titles; 22 languages). Not reviewed by native speakers (least certain: ur, th, fa, he, az, ar).
- **Checks:** `ColorModifiersCheck` covers the routing (paint, luminous, negative luminous, glow with colour and radius, masks reaching only what they point at, new paint and glow doing nothing, the limit of 4 glows); the GPU check `ColorLayersShaderCheck` adds paint at half and full intensity, negative paint, and the redraws: a luminous paint on the left with the weight in the alpha, without masks, and a glow on the right. All earlier checks pass.
- **Known limits:** with a shader pack the luminous paint is lit by the pack's program (at full light), so it is not guaranteed flat; the bloom of a masked glow with Complementary and the fog at distance have to be seen in game (the same redraw design as the legacy glow, now with masks); a Paint or Glow without a mask on a pack other than Complementary r5.8.1 draws unmasked as before; the Limb scope is C4.
- **Not verified in game:** Paint and Glow from the menu and their panels, the luminous paint with and without shaders, the halo restricted by a mask, bloom and fog (section 6 of this document), and the legacy `ColorEffects` next to them.


## 13. C4 implementation notes ✅ (LIMB scope of the effects and Color Alpha)

- **Reach:** `LimbReach` (`modifiers.runtime`) says what of the form a modifier with the Form or the Limb scope touches: the whole form, or some limbs (`limb/<bone>`, relative to the form drawn, so a nested form only sees its own limbs). It resolves the stored limbs, the ones keyed per limb and the ones a rule brings in (weight at or over the threshold), as the Outline does; `OutlineModifier` now uses it too. `ColorModifier#reach` and `limbsOf` give it to every colour modifier; a Color Mask still supports the Form scope only.
- **Plan:** `ColorPassPlan.Step` has `limbs` (empty means the whole form). `colorLimbs()` lists the limbs with an effect of their own, `forLimb(limb)` the effects that reach one limb (the rest of the form takes `forLimb(null)`), and `alphaOfForm` / `alphaOfLimb` / `hasLimbAlpha` resolve the opacity (multiply, or set; no alpha changes nothing).
- **Render:** `ColorLimbDraw` splits the geometry draw by the plan of each limb. For a cubic model it captures the pose and redraws with `ModelPoseSnapshot#restrictVisible` (the Outline precedent); for a BOBJ model it sets a bone filter on the VAO (`BOBJModelVAO#getBoneFilter` was added to restore the previous one). A form with no limb effect still draws once. Picking and the Iris shadow pass do not split. `ModelFormDrawPipeline#meshDraw` calls it around `ModelSurfaceColorPass`.
- **Alpha:** the alpha of the whole form multiplies or sets the alpha of the draw colour, and the alpha of a limb is written to `ModelGroup.color.a` / `BOBJBone.alpha` by `ColorLimbAlpha`, both in `ModelFormWorldDraw#render3D` after the pose is applied, so the soft-opacity routes of 8.4 take them. An alpha is never masked.
- **UI:** panel for Color Alpha (opacity, mode multiply / set) on the shared base; 1 new string per language (`section_alpha`, 22 languages).
- **Checks:** `ColorModifiersCheck` covers limb routing (`colorLimbs`, `forLimb`, the head and the arm, the rest of the form), form and limb alpha (multiply, set, untouched limb), a new alpha doing nothing and an alpha never being masked. All the other checks and the GPU check still pass.
- **Known limits:** a limb effect on a model that is not cubic or BOBJ (mobs without a model) is not drawn; each limb group is one more redraw of the form (cost work is C7); a glow on a limb has to be seen in game.
- **Not verified in game:** an effect on one limb, two effects on different limbs, a limb and the whole form together, alpha on a limb and on the whole form, the panel of Color Alpha, a BOBJ model and a cubic model, and that picking and shadows are not split.

## 14. C5 implementation notes ✅ (triangle, anchor to the bottom, form-relative default)

- **Audit:** the triangle shape and `anchor_bottom` were already in the domain (C1), the shader (shape 2, `ColorMaskVolume#frame`), the panel (shape selector and toggle) and the migration-free defaults (a new mask is the whole-form box in FORM space). C5 closes what had no proof: the GPU check now draws an anchored mask in MODEL space, a FORM mask that covers the whole form by default, a FORM mask moved by fractions of the bounds, the same mask on a wide, flat form (it follows the bounds, not a fixed size) and a FORM mask anchored to the bottom of the bounds (`ColorLayersShaderCheck`, run by `check_color_effects.py --gpu`).
- **Bounds of non-humanoid models:** `ModelColorBounds` now also counts the vertices of the meshes of a cubic model (relative to the origin of each mesh), so a model made only of meshes gets its own box instead of the person-sized fallback.
- **Known limits:** the box ignores the rotation of single cubes and meshes (the rest pose, not the posed model); mobs without a model, and BOBJ models whose mesh data is not loaded, still use the person-sized fallback.
- **Not verified in game:** a new mask on a dragon / vehicle / block-like model covering exactly the whole model, the triangle and the anchor toggle from the panel, and a mesh-only model.

## 15. C6 implementation notes ✅ (migration of `color_effects` and removal of the old editor)

- **Migration:** `ColorMigration` (`modifiers`, next to `OutlineMigration`, whose `copy` helper it reuses). `Form#fromData` hands it the raw data: the old value stays in `Form.legacy` and the effects that were on become a Color Grade (`legacy_color_grade`), a Color Paint (`legacy_color_paint`, not luminous) and a Color Glow (`legacy_color_glow`, with its radius), each with a Color Mask (`legacy_color_mask_0/1/2`) in the **MODEL space** when its mask was on, pointing at its effect, with shape, position, rotation, size and softness. Neutral values add nothing, and loading the same data twice adds nothing. Animation states are migrated from the same hook; `Replay#fromData` migrates the tracks of a film.
- **Tracks:** a `color_effects` track moves to the keyed parameters (grade: brightness, contrast, hue, saturation; paint and glow: colour, intensity, radius; mask: position, rotation, size, softness) with the ticks, values and interpolation of the keyframes. The switch of the old mask becomes the keyed `enabled` of its Color Mask. An effect or a mask is created only if some keyframe uses it, a mask the track alone had takes the shape of its first keyframe (the shape cannot be keyed), and two forms of one holder never share an id (the Outline rule). The old track leaves the properties; nothing is written back.
- **Removed:** `ModelForm#colorEffects` and `ValueColorEffects`, the editor in the model form panel and its parts (`effects/color/ui`), the keyframe editor of the track, 13 strings in 22 languages (the old section) and the legacy glow and grade of `ModelSurfaceColorPass` / `MaskedModelColorPass` (`ModelFormDrawPipeline` no longer reads an old value). `ColorEffects`, `SurfaceColor`, `SpatialColorMask` and the factory `color_effects` stay as the decoder of the old data and as the carrier of the global texture pass.
- **Unmasked fallback:** when the shader cannot take the layers (a pack that is not Complementary r5.8.1), the first grade and the first paint of the plan **with no mask** run as the global texture pass (`ModelColorEffectsPass`) instead of drawing ungraded; a masked effect, a tint, a glow and a luminous paint still draw without the effect there.
- **Checks:** `tools/check_color_migration.py` (`ColorMigrationCheck`): the static value (numbers, MODEL space, shapes, targets, no mask when it was off, idempotence, the plan the migrated modifiers make) and a track (keyed channels with their ticks, keyed `enabled` of the mask, effects created only when used). The other checks and the GPU check still pass.
- **Known limits:** colour channels above 1 of the old paint and glow are clamped to 1; the old paint intensity above 1 is clamped to 1; the legacy mask uniforms and shader code (`bbsColorMask*`, `bbsPaint*`) stay because the surface modes still use that scope (to be dropped with the shader work of C7); a body-part form track that does not resolve to a model form is dropped with a warning.
- **Not verified in game:** opening an old form, a model block, a film and a state saved with `color_effects` and seeing the same look as before (static value, a keyed colour, a keyed mask), the model form panel without the old section, and the unmasked fallback on a shader pack other than Complementary r5.8.1.

## 16. C7 implementation notes ✅ in part (cost)

- **Skip an effect that cannot show:** the planner already left out neutral effects and the ones beyond the limits (C2/C3). New: `ColorPassPlan#visibleIn(bounds)` drops the effects whose masks cannot reach the form, from the shapes alone (`ColorMaskVolume#mayMeet`, `ColorMaskLayer#canCover`, `ColorMaskComposer#canShow`). It is conservative: the volume is tested as its enclosing sphere, an inverted mask only drops out with no strength, a union can bring the zone in, an intersection with a mask that misses leaves nothing, a subtraction is never counted as removing. The bounds are the rest pose of the form and a limb can swing out of them, so the region is grown by half of its largest side. `ModelFormDrawPipeline` applies it right after the bounds are known, so a dropped glow or luminous paint costs no redraw and a dropped grade or tint costs no shader step.
- **Discard at weight 0:** `bbsApplySurfaceColor` (redraw modes 2 and 3: glow and luminous paint) now discards a fragment with no weight, so it neither writes nor blends. The GPU check expects the cleared pixel there instead of a colour with alpha 0 (the same result once blended).
- **Not done: restricted bone redraw.** Choosing the bones a mask touches needs the posed bounds of each bone (the rest-pose box of a group is wrong while it animates, and the margin trick of the form bounds does not work per bone). It stays out until posed bone bounds exist; the limb machinery of C4 (`ColorLimbDraw`) is where it would go.
- **Not measured:** the frame time with a large form and a small mask has not been measured (the done criterion of the row); this phase only removes the passes that provably show nothing.
- **Checks:** `ColorModifiersCheck` covers `mayMeet` (inside, far away, FORM space, margin), `canShow` (no masks, one mask, union, intersect, subtract, invert, no strength) and the trimmed plan (order kept, same plan when nothing drops, empty when nothing shows); the GPU check was updated for the discard.
- **Not verified in game:** a glow with a mask far from the form draws nothing and costs nothing, a mask on a limb that swings out of the rest bounds still shows, and the glow and luminous paint look the same as before.

## 17. C8a implementation notes ✅ (Block and Item forms)

C8 is four phases (Block and Item, Structure, flat forms, framebuffer); this is the first.

- **Executor:** `VanillaFormColorPass` (`effects/color/render`) is the executor of the forms that vanilla draws through a vertex consumer. It reuses the shared planner and passes (`ModelSurfaceColorPass`, `MaskedModelColorPass`, the glow halo and the luminous paint), with the BBS model shader, which is what No shading already uses for these forms. The layers of vanilla keep their own shader when nothing changes it (`PLAIN`); an effect draw sets the shader in the existing layer hijack of `BlockFormRenderer` / `ItemFormRenderer` (`VanillaFormColorPass#shaderOf`).
- **Bounds:** a block is the unit cube standing on the origin of the form (`ColorBounds.UNIT`, measured in the stack before the block moves its origin by half a block); an item is a cube of one block centred on its origin. The plan is a snapshot taken in `render3D`, so soft and No shading draws (queued) use it unchanged, with a copy of the root stack.
- **Alpha:** the Color Alpha of the form multiplies or sets the alpha of the tint before the soft and No shading decisions, so they see the final opacity. Picking draws no effect and no alpha.
- **Shader packs:** with a pack active in the world the effects of these forms are left out (the program the pack builds from a vanilla layer cannot be asked for here); the alpha still applies. The form draws as before.
- **Limits:** the Limb scope does nothing on these forms (they have no limbs; only the effects that reach the whole form are drawn); the bounds of an item are a fixed cube, so a FORM mask on a large or flat item measures against that cube; the form editor preview (`renderInUI`) draws no effect.
- **Checks:** none new (it is render code on the shared plan, which the earlier checks cover); the build and the existing checks pass.
- **Not verified in game:** a Block form and an Item form with a grade, a tint, a paint, a glow and a luminous paint, with a mask, with the alpha, soft and No shading variants, picking, and a shader pack (effects off, form unchanged).

## 18. C8b implementation notes ✅ (Structure form)

- **Executor:** the same `VanillaFormColorPass` as Block and Item. `StructureFormRenderer#render3D` takes the plan, applies the alpha to the tint (before the hidden and soft decisions) and draws the blocks once per pass. `StructureColor` (`forms/structure`) is the snapshot the soft queue replays: the plan, the bounds, a copy of the stack and the tint.
- **Bounds and space:** the bounds are the size of the structure from its corner, measured in the stack after the form centres it (`ColorBounds(0, 0, 0, size)`), so a FORM mask covers the whole structure by default and a MODEL mask is in blocks of the structure.
- **Layers:** the baked layers of the structure use terrain layers without a shader pack, whose vertex format the BBS model shader does not take. While a plan is active `BakedStructure#render` and `renderSoft` use the entity layers (the ones a shader pack and picking already use). The soft path (queue and No shading) runs the main pass through the effects and leaves the depth stamp plain.
- **Limits:** the block entities (chests, signs) are drawn plain; with a shader pack in the world the effects are left out (alpha still applies); a structure with effects is shaded by the model shader and entity layers, so its light can differ slightly from the plain structure; the editor preview does not draw effects.
- **Checks:** none new (render code on the shared plan); the build passes.
- **Not verified in game:** a structure with a grade, a tint, a paint, a glow, a luminous paint, masks and alpha, soft and No shading variants, picking, a hidden structure, and the look next to the same structure with no effects.

## 19. C8c implementation notes ✅ in part (flat forms)

- **Billboard (and Video, which draws through it) and Extruded:** full effects and alpha through `VanillaFormColorPass`. Each draw is now one call per pass (`drawEffects`); with no plan it is the one draw there was. The effect pass uses the entity vertex format and the BBS model shader, as No shading already does for these forms; a plain pass keeps the format and shader the form had. The plan is a snapshot taken when the form is drawn, so the soft and No shading queues replay it.
- **Bounds:** a billboard uses the corners of its quad with a slab of 0.02 blocks of depth (so a FORM mask has a depth to measure) in the stack after the billboard turn; an extruded form uses a cube of one block centred on its origin (the extruder gives no measure; refine if a mask on a large image is off).
- **Label:** the Color Alpha reaches the text, the shadow and the background. Tint, paint and grade with their masks reach the text and its shadow (see section 26); glow and luminous paint are drawn for the text too (section 27).
- **Trail:** nothing. It draws a coloured strip with a vanilla texture program and has no colour in the form to take an alpha from; left out until its renderer gets a colour of its own.
- **Shader packs:** as in C8a, with a pack active in the world the effects are left out and the alpha still applies.
- **Checks:** none new (render code on the shared plan); the build passes.
- **Not verified in game:** a Billboard (with a texture and with a video) and an Extruded form with grade, tint, paint, glow, luminous paint, masks and alpha, soft and No shading, picking; the alpha on a Label.

## 20. C8d implementation notes ✅ (Framebuffer form)

- **Treated like a billboard, as designed:** the effects act on the image the framebuffer form shows, not on the forms drawn into it. `FramebufferFormRenderer#renderQuad` takes the plan like `BillboardFormRenderer` does: the opacity goes to the colour, and the quad is drawn once per pass (`drawEffects`) through `VanillaFormColorPass`, with the quad corners and a thin slab as bounds. The soft and No shading queues replay the same snapshot.
- **The forms inside** keep their own colour modifiers (they are drawn into the framebuffer by their own renderers, before the image is shown).
- **Limits:** with a shader pack in the world the effects are left out (alpha still applies); picking draws no effect.
- **Checks:** none new (render code on the shared plan); the build passes.
- **Not verified in game:** a Framebuffer form with grade, tint, paint, glow, luminous paint, masks and alpha, soft and No shading, and a child form with its own effects inside.

## 21. C9 research and implementation notes ✅ (WORLD space)

**Research.**

- *Does Iris give the shader the world position of a fragment?* It is not needed. The mask matrices of every effect already take a **view-space** position (what the vertex stage of the model shader and the Iris-transformed programs have) to the space of the mask: `mask^-1 * rootView^-1`. A mask fixed in the world is the same chain with another middle link: `mask_world^-1 * viewToWorld`, where `viewToWorld` is the camera position plus the inverse of the model-view matrix of the draw. The shader, the AST adapter and the uniform names do not change.
- *Camera-relative precision.* The world coordinates (thousands of blocks) would not fit a float matrix next to a mask of one block. The chain is composed on the CPU in **double precision** (`Matrix4d`) and only the result is cast to float; it takes a view position to the unit space of the mask, so its numbers are the distance between the camera and the mask, small whenever the mask is on screen. No coordinate of the world reaches the GPU. Checked with a mask at world x 1000.
- *Where the camera is read.* `ColorWorldView#current` (camera of the game renderer plus the inverse of the current `RenderSystem` model-view matrix, the same one the root view uses). Outside the world render (editor preview) or inside an offscreen pass (a framebuffer form) the origin of the view counts as the origin of the world, so a WORLD mask there is fixed to that view, not to the world.

**Implementation.**

- **Domain:** `ColorMaskSpace.WORLD` (`"world"`): the frame is the position and half size as given, whatever the bounds; `mayMeet` never drops it (the bounds of a form move, the volume does not), so the planner keeps it.
- **Render:** `ColorMaskMatrices.fromView(volume, bounds, rootView, viewToWorld)` builds the matrix for a WORLD volume; `ColorLayerUniformScope` takes a supplier of the transform (read only when the plan has a WORLD mask) and `MaskedModelColorPass` / `GlowView` pass `ColorWorldView::current`. All form families get it, since they share the scope.
- **UI:** the Space selector of the Color Mask has a third entry, World (1 string, 22 languages).
- **Checks:** `ColorModifiersCheck` (the id, world coordinates against the bounds, outside, frame, never dropped); the GPU check `ColorLayersShaderCheck` draws a WORLD mask with a view 10 blocks from the origin and expects the right half of the quad.
- **Limits:** the position of a WORLD mask is absolute and typed by hand (no picker of a world point yet); a mask is not shown in the world while it is edited (no gizmo); the UI preview and framebuffer forms treat the view origin as the world origin.
- **Not verified in game:** a WORLD mask on a form that moves through it (the glow or the colour stays fixed in the world while the form crosses), far from the origin (a few thousand blocks), with a shader pack, and the Space selector with World.

## 22. C10a research and implementation notes ✅ (Texture shape; the animated texture track is C10b)

C10 is split in two: the shape and its image (this phase), then the keyed texture track.

**Research and decisions.**

- *Sampling.* The shader reads the image with `textureLod(..., 0.0)`: level 0 needs no derivatives, so it is valid in any program the include is injected into, and mipmaps are not used. The filter is the one the image already has in the texture manager (nearest by default), so pixel art stays crisp and a smooth image can be filtered from the texture editor; the mask never changes the filter.
- *Mapping.* The image is on the front face (XY) of the box of the mask: `u = x / 2 + 0.5`, `v = 0.5 - y / 2` over the unit box (the top of the image is +y), the thickness along Z is the box one, and outside the box the weight is 0. The weight is luminance (Rec. 709) times alpha, so a coloured PNG works as a grey one.
- *Softness.* For a texture, softness is the same inward fade of the box edges the other shapes have (it multiplies the image weight); the softness of the picture itself is the picture.
- *One image per draw.* The shader has one sampler. The first image the plan names is the one every Texture mask of the draw reads; a Texture mask of another image in the same draw, with no image, or in a program without the sampler, masks nothing (as an unsupported mask never turns into a global adjustment).
- *Texture unit.* `ColorMaskTextures#freeUnit` looks at the sampler uniforms the program has and takes the first unit after the ones they use (up to the limit of the driver), so the image never replaces what a shader pack samples. The scope restores the unit it used. Verified in the GPU check, not with a shader pack.

**Implementation.**

- **Domain:** `ColorMaskShape.TEXTURE` (fourth, as the shader reads it) and `Link texture` in `ColorMaskLayer` (a secondary constructor keeps the layers without one); `ColorMaskModifier#texture` (a stored `ValueLink`, saved with the modifier, not keyed). The volume of a Texture mask is its box for the planner (`mayMeet`, `canShow`).
- **Render:** `bbsMaskTexture` and the Texture branch in `bbs_color_mask.glsl`; `ColorLayerUniformScope` binds the image (resolved through `ColorMaskImages`, which needs the game, so the GL checks pass their own resolver).
- **UI:** the Shape selector has Texture, and a closed Texture section of the Color Mask holds the picker of the image (1 string, 22 languages; the picker button reuses the billboard one).
- **Checks:** `ColorModifiersCheck` (the shape, its order, save and load of the image and of a mask with none); the GPU check draws an image whose only white texel is the top-left one and expects only that pixel masked, and a Texture mask with no image masking nothing.
- **C10b, still to do:** the image as a **keyed track** with the behaviour of the texture tracks of the forms, including the numeric suffix that advances the frame (`LinkKeyframeFactory`). It needs a Link-valued parameter in the modifier keyed maps (a new value type for the variables, the timeline row and the rules), which is a change of the modifier system and not of the mask, so it is its own step. Until then a Texture mask has a fixed image.
- **Not verified in game:** the Texture shape from the panel with a real image (a heart over a model), its orientation on a model and on a block, softness, the section, and a shader pack.

## 23. C10b implementation notes ✅ (the keyed image of the Texture mask)

- **Not a new value type of the variables.** The timeline already takes the factory of a track from the `BaseKeyframeFactoryValue` of the parameter, and the image of the mask is a `ValueLink`, so its track is a channel of links with `LinkKeyframeFactory`: the same factory as the texture tracks of the forms, with the numeric suffix (`name_3.png`) that advances the frame between two keys of one source. No change to `ExposedVariable` was needed.
- **Keyed, but not a variable.** `ColorMaskModifierType` lists `texture` as an animatable parameter (so its row appears under the mask in the dope sheet, labelled with the Texture string) but not as an exposed variable: a rule or a formula has no way to write a link. `ModifierTypeContractCheck` exempts link-valued parameters from the rule that every animatable parameter is a declared variable.
- **Resolution:** `ModifierKeyframeResolver#resolveLink` / `ModifierParamResolver#resolveLink` (the channel at the tick, or the stored image; form defaults and missing maps give the stored image); `ColorModifier#link` for the modifier; `ColorMaskModifier` builds its layer with the image at the tick of the evaluation.
- **UI:** the picker in the Texture section keys the image at the playhead through the animatable sink (`writeLink` / `readLink`, defaults for hosts that are not timelines), and writes the stored image in the form editor.
- **Checks:** `ColorModifiersCheck` covers the resolution (first key, last key, the frame advancing between two keys, form defaults, no maps) and that the image is animatable but not a variable; the contract check passes with the exemption.
- **Limits:** the image of a track of keys still has one sampler per draw (C10a); a track that changes to an image of another source jumps instead of fading; no new strings.
- **Not verified in game:** keying an image in a film and in a state from the panel, the row in the dope sheet, an animation `frame_1`..`frame_n` playing in the mask, and the stored image in the form editor.

## 24. State of the series

Every phase of this blueprint (C0 to C10) is implemented. What is left is open points recorded in the notes of each phase: the bone-restricted redraw (C7), the effects of the Label and Trail forms and of any form with a shader pack in the world (C8), a picker for WORLD positions (C9), and everything marked "not verified in game", which is the user's to check.

## 25. Fixes after in-game testing

- **Edge noise on the faces that define the bounds** (head of a player model): a FORM volume is 0.1 % larger than the bounds, so a surface exactly on the edge no longer flips with rounding (`ColorMaskVolume#FORM_REACH`). MODEL and WORLD volumes keep the exact edge.
- **Softness no longer scales with the mask (supersedes D-C7 and the first definition of softness):** it is the width of the fade in blocks, 0 for a hard edge, up to 1 block. It is turned into the normalized fraction the shader fades over (`ColorMaskVolume#fade`, against the thinnest half extent), so the same value looks the same at any size. The migration converts the old fraction (`softness * smallest half size`), also on keyed tracks. A volume smaller than its softness fades over its whole thinnest axis.

- **Softness per axis (second fix):** measuring the fade against the thinnest half extent made it narrower on the sides that were longer (an X scale shrunk the fade against the Y one). The shader now gets the half extents of each volume (`bbsFxHalf`) and measures the distance inside the edge in blocks per axis for the box and the texture, along the ray for the ellipsoid, with the thinnest half for the triangle (`ColorMaskVolume#inside`, same in Java). A short side fades as wide as a long one. The migration still uses the smallest half size, so an old anisotropic mask with softness fades slightly differently; softness is capped at 1 block.

- **Transform editor and pivot:** the Color Mask panel uses the same editor as the pose (`UITransform` through `UIColorMaskTransform`): coloured axes, Space to move the three values of a row, uniform scale, copy / paste / reset menu, and a fourth row for the pivot. The volume has a pivot (`pivot_x/y/z`, keyed and declared as variables, 3 strings x 22 languages): it is a point measured from the centre of the volume, in the units of the position (a fraction of the bounds in FORM), and the rotation turns the volume around it (`T(centre) T(pivot) R T(-pivot) S`, in the domain, the matrices for the shader, and the WORLD branch). No pivot is the old behaviour. Checks: domain (turn around a pivot, FORM and MODEL units) and GPU (a turned box covers only the expected pixel).

## 26. L1 implementation notes (Label text: tint, paint, grade, masks)

- **Why not the model shader:** the text layers of vanilla carry only position, colour, UV and light (no normal, no overlay), so the entity-format model shader cannot read their buffers. `text_model` (`core/text_model.*`, registered in `BBSPrograms` with the text vertex format) is the same effects code (`bbsApplyColorMask`, the layer uniforms) behind the vertex and fragment stages of the text shader of vanilla, with its discard below 0.1 of final alpha.
- **Executor:** `TextColorPass` measures the box of the text (the same rectangle as the background, in blocks, with a thin slab) and runs `MaskedModelColorPass.renderText`, which fixes the shader to `text_model`. `LabelFormRenderer` wraps the draws of the shadow and of the text, and the flush of the provider, inside the pass; the hijack of the layer sets the shader, as the Item form does. Picking and a shader pack in the world keep the plain draw.
- **Bounds:** the stack is copied before the pixels are scaled to blocks, so FORM masks are fractions of the text box and MODEL / WORLD spaces behave as in other forms.
- **Left out:** the background quad (a flat `POSITION_COLOR` draw) takes the alpha but not the effects.
- **Not verified in game:** everything above. The GPU checks pass but do not compile `text_model`; the first run of the game does.

## 27. L2 implementation notes (Label text: glow and luminous paint)

- **Shader sets:** `ColorShaders` (ENTITY, TEXT) names the programs a colour pass draws with: the draw itself, the emission redraw and the glow capture. TEXT maps them to `text_model`, `text_emission` and `text_glow_capture` (text vertex format; the emission and capture programs reuse the fragment shaders of the entity ones, and the vertex stage does not read the lightmap). The darkening of a negative glow is the same program, since the blending is set by the pass. `ModelSurfaceColorPass.render` takes the set; `ModelGlowRenderer`/`GlowView` use it for the halo capture.
- **Colour of a redraw:** the text is queued white (alpha from the pass) and the colour goes through the colour modulator, which can exceed 1, as a vertex colour cannot. Consequences: a glow or luminous paint takes the colour of the form, not the `§` colours inside the text, and the shadow is drawn only by the base pass.
- **State:** the text layers set their own blending and depth state when they start drawing, after the pass set its own, so `TextPassState` reads the state before the text is queued and the hook of the layer puts it back.
- **Not verified in game:** glow (with and without radius), luminous paint, masks on them, negative glow, single and multi line, with and without a shader pack.

- **Fix after testing (soft masks on flat forms):** the softness is measured inside the edge along each axis, and a FORM volume on a flat form (a label, a billboard: a slab of 0.02 blocks) has a depth of a hundredth of a block, so any softness wider than that faded the whole mask. The depth the softness is measured against (`Frame.softHalfZ`, also sent as `bbsFxHalf.z`) is now the larger planar half extent when the bounds are thinner than 0.05 blocks; the mask shape and the hard edge are unchanged. Covered in `ColorModifiersCheck`. Not verified in game.

## Color Mask in the Limb scope

The Color Mask used to offer the Form scope only. It now offers the **Limb** scope too, and the scope can be chosen on any form: a form with no limbs or
body parts only gets a notice (`needsLimbsInLimbScope`, `notice.limb_scope_no_limbs`, 22 languages) saying the mask has nothing to cover there.

* A mask in the Limb scope carries the limbs it names (`ColorMaskLayer#limbs`, taken from `LimbReach` like the limbs of an effect; empty is the whole form).
* **It cuts the effects to those limbs:** `ColorPassPlan.Step#on(limb)` replaces the masks that do not name the limb being drawn with `silenced()` copies
  (strength 0), so the effect weighs 0 there; `ColorPassPlan#forLimb` applies it and `colorLimbs()` lists the limbs the masks name, so an effect of the
  whole form is drawn limb by limb where a mask asks. Renderers need no change (`ColorLimbDraw`, `VanillaFormColorPass`, `ParticleColorPass` already use these).
* A subtract mask that does not reach a limb subtracts nothing there; an intersect one empties it; a union one adds nothing.
* Variables stays in the Form scope. Compiled, not run in game; a mask in the Limb scope with no limb chosen contributes nothing (as any modifier with no target).
* **No limb chosen (fix).** A mask in the Limb scope with no limb chosen used to drop out of the table, so the effects it was aimed at covered the whole form and the
  shape of the mask was ignored. Now `ColorMaskModifier#contributeColor` adds it silenced (`ColorMaskLayer#silenced`, weight 0) when it is active and its scope is Limb but
  it names no limb in that stack, so those effects cover nothing until a limb is chosen (and `ColorPassPlan#visibleIn` leaves their passes out). `ColorModifier#active`
  is the muted/enabled check that `reach` already did. Compiled, not run in game.

## Luminous paint in the pass of the shader pack (November 2026, replaces the queue after the frame of OG14)

Since OG14 the luminous paint under a shader pack was queued to after the frame (flat, with no pack shading), where it was drawn over soft forms that stand in front of it. It is now drawn in the pass of the form, with the program of the pack at full light and the emission boost of the pack (`PackEmission`, `bbsEmission = 1`), for every family: `ModelSurfaceColorPass#luminous` (models, flat forms, labels, blocks, items) and `PackColorPasses` with `MobPackColorPass#emitting` (mobs, blocks, items, structures). The paint is sorted with the soft forms and the setting `luminous_pack_pass` of the prototype is gone. The deferral code of each family (`deferLuminous`, the overlay of the mob, `SoftReplay#luminousDeferred`, `VanillaFormColorPass#luminousAfterPack`) was removed; `VanillaFormColorPass#addedEffectsOf` gives the flat forms and the text their glows and luminous paints with a pack.

**Measured in game (Complementary 5.8.1).** A white paint is light (about 226 of 255) and the faces keep a small difference (about 7 percent in linear light, the diffuse light of each face): the emission adds light, it does not make the paint flat. A larger boost does not flatten it: with 4 and the colour divided by 16 the form came out grey (about 63 of 255), so the pack does not add the square of a large boost. For faces with no shading at all the author uses the Color Glow with full colour mix and a high intensity (it saturates, and it blooms).

**Limits.** Only Complementary 5.8.1 was tried. The text of a label draws its paint with the own emission program (the text program of the pack has no boost), so it is flat; a program with no boost leaves the paint lit by the pack. The BOBJ and mob routes were not checked in game. Not verified in game: luminous paints on every family with a pack, behind and in front of soft forms, masks on them, and no pack (unchanged).

## Colours in the order of the stack (2026-12-23, changes D-C12)

Tint, Paint and Grade run in the order they have in the stack: each one changes the colour the ones above it left. Before, every tint ran first, then every paint, then every grade, so moving a Grade above a Tint did nothing.

* **Plan:** `ColorTable#plan` writes the effects of the shader as they were contributed. The glows, the luminous paints and the alphas still come after them, by kind: the shader does not run them.
* **Limit:** the effects past `color_effect_limit` are the last ones of the stack, whatever their kind. `ColorLimitOverflow` marks the same ones in the editor.
* **Programs that cannot take the effects** (a shader pack that is not patched): the first grade and the first paint with no mask still change the whole texture, now in their order. `ColorTexturePasses` gives one pass when the paint is above the grade and two when it is below.
* **Particles over a shader pack:** the light that a grade adds (its brightness, and what its contrast puts above white) is changed by the tints and paints below that grade (`particleLight` in `particle_mask.fsh`).
* **Migration of the old `color_effects`:** the old shader painted first and graded the result, so the Color Paint is now put above the Color Grade. Old forms and films look the same.

**Films that change.** One saved with a beta or with the first candidate of 3.0, where a Grade or a Paint is above a Tint, or a Grade above a Paint. This includes the old forms that were migrated and saved again with those versions (their Grade was above their Paint). To have the old look back, put them in the order Tint, Paint, Grade.

**Limit.** In a particle form under a shader pack, an effect whose mask is read inside each particle runs after the ones that have no such mask, wherever it is in the stack. The pack draws the particle with the others already in its colour, and that effect goes over what the pack drew. To follow the order, the effects below it would have to go over the pack too, where they are only close to the real colour, on the whole particle.

**Checks:** `check_color_modifiers.py` (the six orders of the three effects, the limit, the passes of the texture), `check_color_migration.py` (the paint above the grade, in forms and tracks) and `ColorLayersShaderCheck` (both orders on the GPU). Not seen in the game.
