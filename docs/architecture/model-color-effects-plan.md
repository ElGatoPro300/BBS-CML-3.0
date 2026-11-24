# Model color effects: CML 3.0

Status: global effects and shared spatial masks are always available. The former
`color_effects.enabled` setting has been removed; legacy values no longer gate
rendering or editor controls. The developer confirmed global effects visually with Iris
and Complementary Reimagined r5.8.1 IRLights. Mask runtime validation is described
below; compatibility is deliberately limited, not universal.

**Long-term direction (designed in [`color-modifiers-blueprint.md`](color-modifiers-blueprint.md)):** paint, glow, grade, and spatial color masks are planned as
**modifier types** on the shared modifier stack (each instance with its own color
transform), not as permanent standalone form properties. See
[`master_color_masks_plan.md`](master_color_masks_plan.md) §0 and
[`bbs-3.0-modifiers-and-variables.md`](bbs-3.0-modifiers-and-variables.md)
(Color masks as modifiers). This document remains the spec for the **transitional**
ModelForm `ColorEffects` peel until those modifier types land; do not extend it as
the final architecture.

## Agreed scope

Global brightness, contrast, hue and saturation apply to the model texture before
lighting. The second stage adds one mask shared by all four adjustments. This is a new format;
there is no 2.x importer. The old repository supplied behavioral reference only.

The implementation follows the [architecture rules](../../.agents/rules/feature-rules-architecture.md),
[pass boundaries](code-organization.md#24-renderers-as-pipelines-of-passes), and
[Iris alignment](iris-sodium-alignment-plan.md). No universal pass executor was added.

## Responsibilities and integration

| Component | Responsibility |
| --- | --- |
| `effects.color.ColorEffects` | Immutable, finite domain configuration; neutral detection |
| `effects.color.ColorEffectsKeyframeFactory` | Versioned persistence, copying and stateless interpolation |
| `effects.color.ValueColorEffects` | Existing composite Value integration |
| `effects.color.render.ModelColorEffectsPass` | Scoped pre-lighting texture pass, bypass and cleanup |
| `effects.color.render.ColorTextureSampling` | Preserve filtering, wrapping, border, LOD and anisotropy settings |
| `effects.color.ui.UIColorEffectsEditor` | Shared controls for forms and keyframes |
| `effects.color.ui.UIColorEffectsKeyframeFactory` | Existing keyframe editor integration |

`ModelForm` only declares and registers `colorEffects`. `ModelFormDrawPipeline`
wraps the mesh draw with one adapter call to `MaskedModelColorPass`. `UIModelFormPanel` mounts and binds the
standalone controls. The existing factory registries register the new value type.
`Color`, the RGBA picker, `ModelVAORenderer`, `FormUtils`, and `FormProperties`
retain their existing responsibilities and were not changed.

A plain `ValueGroup` was considered during planning, but current `FormUtils`
property paths do not traverse arbitrary nested groups. A composite keyframe
value integrates with the existing timeline without adding effect-specific path
handling. The four controls therefore share one keyframe track.

## Format and behavior

The Value/factory system serializes this payload:

```json
{
    "color_effects": {
        "version": 2,
        "brightness": 0.0,
        "contrast": 1.0,
        "hue": 0.0,
        "saturation": 1.0,
        "mask": {
            "enabled": false,
            "shape": "box",
            "position": {"x": 0.0, "y": 0.0, "z": 0.0},
            "rotation": {"x": 0.0, "y": 0.0, "z": 0.0},
            "size": {"x": 1.0, "y": 1.0, "z": 1.0},
            "softness": 0.0
        }
    }
}
```

- Brightness: additive offset, any finite float including negatives, neutral 0.
- Contrast: multiplier around RGB 0.5, any finite float including negatives, neutral 1.
- Hue: HSV hue rotation in degrees, -3600 to 3600, neutral whole turns.
- Saturation: multiplier relative to RGB luminance, any finite float including negatives, neutral 1.
- Order: hue, saturation, contrast, brightness, then clamp RGB to 0..1.
- Operations use sampled texture RGB; no additional gamma conversion is introduced.
- Alpha is preserved. Existing model/group RGBA tint and lighting apply afterward.
- Missing controls use neutral defaults. Nonfinite values use the corresponding
  neutral value. Only hue retains its documented range; brightness, contrast and
  saturation are not clamped in the data, keyframe editor or model controls.
- Version 1 keeps its four adjustments with the mask disabled. Version 2 includes
  the mask. Unknown format versions decode to neutral; do not use this version to edit
  future-format data expecting lossless preservation.
- Interpolation preserves authored hue turns rather than choosing the shortest
  circular path. Results are immutable snapshots, not shared mutable scratch data.

Effects belong to each model independently. They do not implicitly propagate to
attached forms, items, or armor. Picking and Iris shadow passes bypass grading;
outline capture uses the original texture and alpha.

## Render adapter and portability

The selected approach grades a temporary texture before the existing model draw.
Minecraft/Iris still select their normal entity shaders and own lighting. This global path does not modify shader-pack sources; the separately scoped mask
adapter below does. This avoids a BBS-only fragment
uniform implementation that would disappear under Iris's entity shader path.

The pass uses the existing `BBSRendering.renderOffscreen` guard, followed by a
normal mesh draw with the temporary albedo in sampler 0. `RenderPassState` restores
both actual GL bindings and Minecraft state, including exceptional exits. The
source texture is never overwritten. Neutral, disabled, picking and shadow paths
perform no offscreen work.

The old outline state snapshot was moved to `graphics.RenderPassState`, and its
clip-space quad draw was extracted to `graphics.FullscreenPass`. Outlines and color
effects use those shared components rather than duplicating GL cleanup or draws.
The existing `outline_screen.vsh` is reused as the clip-space vertex stage. Color
math exists in one fragment shader; a shared include is only needed when another
shader consumes it.

`FramebufferManager` owns a separate color-target pool using the existing
`FramebufferPool` implementation with depth allocation disabled. The default pool
constructor still creates depth buffers for existing callers. Idle retention is
bounded to 8 targets / 128 MiB with conservative mip-chain accounting. Reloaded or
animated textures are processed on each active draw, without stale texture caches.
Targets are released in `finally` and destroyed with the framebuffer manager.

Trade-offs: each affected draw adds a texture-sized pass and may regenerate
mipmaps. Output is RGBA8, and mipmaps are regenerated from the graded base image.
Large textures and many affected actors require measurement. Spatial masks use the separate geometry-aware adapter described below.

## Editing color effects

Open **Colors** in the model editor. The adjustment controls appear below the
RGBA picker; the `color_effects` track has the same controls and a reset button.
Controls and rendering are always available, including in new installations and
instances with a previously disabled `color_effects.enabled` setting. Removing
this preference does not change saved form or keyframe payloads. Neutral effects,
picking and shadow passes still bypass unnecessary processing.

All new labels are present in the 22 UI language files currently in the repository.
Gradle configuration has not been changed.

## Validation

Reproducible checks (JDK 21+, after compiling):

```text
gradlew compileClientJava
python tools/check_color_effects.py
python tools/check_color_effects.py --gpu
python tools/organize_lang.py --parity
gradlew build
gradlew runClient
```

The GPU check uses cached LWJGL dependencies and a hidden OpenGL context. It executes
the shipped shaders and verifies neutral identity, hue rotation, desaturation,
contrast, brightness, unchanged alpha, and preservation of the original texture.
The domain check runs without Minecraft on its classpath and covers persistence,
defaults, invalid input, interpolation, copies and runtime overrides.

An additional temporary render-thread probe in the launched Minecraft client
verified the actual adapter: graded pixels, mipmaps, wrapping, repeated use of a
shared source, sampler/state restoration, exception cleanup, neutral/picking bypass
and the former feature-gate bypass (historical check). This was an adapter smoke check with shader packs disabled;
it is not a substitute for visual model or shader-pack validation.

Additional validation cases:

- Visual preview/world/first-person checks, including CPU/shape-key, cubic VAO,
  and BOBJ models.
- Iris shader packs ON and OFF, including shadows, transparency, and outlines.
- Keyframe authoring/playback and undo through the UI.
- Attached forms/equipment and multiple differently graded actors in one frame.
- Resource reload/world transitions and measured draw cost with large textures.

No claim of completed shader-pack visual parity is made by this first stage.


## Stage 2: shared spatial mask

The developer selected one volume shared by all four adjustments and required
Iris support before exposing controls. They subsequently authorized an isolated
Iris shader adapter, revising the initial exclusion of shader source intervention.
The installed Iris 1.8.8 API has no public pre-lighting albedo extension, so this
adapter has explicit version and shader-family boundaries.

### Components and integration

| Component | Responsibility |
| --- | --- |
| `effects.color.mask.SpatialColorMask` | Immutable box/ellipsoid transform, enabled state and softness |
| `ColorMaskEvaluator` | Pure Java reference weights, with no Minecraft or graphics dependency |
| `ColorMaskCodec` | Nested mask payload used by the existing color Value factory |
| `ColorMaskInterpolation` | Continuous channels, full rotation turns and discrete shape/enable switching |
| `UIColorMaskEditor` | Shared form/keyframe controls mounted inside the color editor |
| `MaskedModelColorPass` | Select global grading or scoped masked geometry draw; bypass unsupported passes |
| `ColorMaskUniformScope` | Upload and restore parameters on the actual compiled program, including nested draws |
| `ColorMaskShaderTransformer` | AST recognition of entity albedo, POM resampling and paired position varying |
| `IrisColorMaskAdapter` | Installed Iris version/shader-family boundary, with recognition failure fallback |
| `ColorMaskTransformMixin` | Thin delegate at `TransformPatcher.patchVanilla` return |

ModelForm still has one composite `colorEffects` Value. No mask fields or math
were added to forms, FormUtils, FormProperties, ModelVAORenderer or BOBJ renderers.
The draw pipeline changes only its effect-pass call. No Gradle configuration was
changed and no new dependency was introduced: the AST library was already present.

### Coordinates and behavior

Coordinates use posed model-root space before shader-pack vertex displacement.
Actor movement carries the mask; bone poses move surfaces through that volume.
Position and full dimensions use blocks, not cube pixels. Rotation is in degrees,
with `T * Rz * Ry * Rx * S`, where S uses half-extents. Negative dimensions normalize
to absolute values in data; the UI authors nonnegative dimensions.

Box radius is the maximum absolute normalized coordinate; ellipsoid radius is
its Euclidean length. A hard edge includes radius 1. Softness is an inward
fraction from 0 to 1: cubic smoothstep reaches 0 at the outer surface and 1 at
`radius <= 1 - softness`. This is not a constant world-distance bevel. Disabled
masks leave global grading unrestricted; enabled zero-size masks affect nothing.
Nonfinite channels are sanitized and singular/nonfinite draw transforms bypass
mask application. Interpolation retains authored rotation turns; enabled state
and shape switch at the destination key.

The fragment operation mixes original and fully adjusted albedo by mask weight,
then preserves source alpha. Shared `bbs_color_adjustments.glsl` holds color math
for global and masked paths. `bbs_color_mask.glsl` is shared by the native model
shader and the Iris AST injection. No geometry or UV coordinates are rewritten,
so overlapping source UVs can receive different weights on different surfaces.

### Iris adapter contract

The initial allowlist is Complementary Reimagined **r5.8.1**, including the tested
IRLights variant. Programs must have Iris entity keys (`entities_*`), vertex and
fragment stages only, and the recognized initial `color = texture(tex, texCoord)`
declaration in main. Iris inserts its own statements before that declaration;
it need not be the first statement. POM assignments from `textureGrad(tex, ...)`
into `color` are also wrapped so they cannot overwrite masked albedo later.
Normal/specular texture reads retain their original expressions and sampling.

Recognition uses the existing GLSL syntax-tree library, not regex or substitutions
across arbitrary texture reads. Original source maps are copied, preserving Iris's
cached inputs. Failure leaves both original shader stages unchanged. Shadow,
terrain, deferred, composite and tessellated/geometry programs are excluded.
Only the BBS model draw enables the new uniforms; defaults and cleanup disable
them for ordinary entities. There is no active-form or active-mask global state.

A recognized shader is not a promise that arbitrary pack edits work. Unsupported
world shaders render the original model without the masked adjustment. Global
adjustments still work when the mask is disabled. UI text explains this limited
compatibility. Other packs need explicit recognition and validation before they
can be added; first-person, special material overrides and shader-displaced
vertices remain acceptance cases to examine.

### Trying the controls

Open **Colors** in the model editor.
Below the four adjustments, enable **Shared color mask**, choose box or ellipsoid,
and edit position, rotation, full size and soft edge. Vector fields are X/Y/Z.
For a player-sized model, start at position `(0, 1.25, 0)`, size `(2, 0.8, 2)`
and hue `160` to affect a horizontal band across the torso. Reset restores the
four neutral adjustments and disables the mask. Keyframes use the same editor.

Restart the development client to load the new mixin; a running old client cannot
pick up Java changes merely by reloading its shader pack.

### Validation and limits

`tools/check_color_effects.py --gpu` exercises the shipped shared GLSL through
an AST-transformed fixture. It verifies overlapping-UV isolation, unchanged alpha,
normal-sampler preservation, unsupported-pattern rejection, nested uniform scopes
and exception cleanup. Pure Java tests cover geometry, transforms, softness,
codec, version-1 compatibility, version-2 persistence and composite interpolation.

A separate client under `build/color-mask-run` uses a copy of the configured pack
and settings. A render-thread probe compiles and links the real opaque/translucent
Complementary entity sources with active mask uniforms. This alone is not visual
acceptance. World comparisons were also run: two instances of `player/alex`, one
neutral and one with a soft torso-band mask. Captures in `build/color-mask-world`
show localized grading and isolation of the neighboring actor with Iris ON/OFF.
The same comparison was repeated through the CPU mesh path, temporarily bypassing
VAOs in the isolated test client; captures are in `build/color-mask-ui-smoke`.
CPU normals are already transformed, so the native masked pass starts NormalMat
at identity; VAO draws replace it with their own matrix as usual.

The shared editor was opened in-client and checked for preservation of mask data
while editing a negative brightness value. A UI capture and the check report are
in `build/color-mask-ui-smoke`. The original run directory and user world were
not modified. The configured pack reports existing unknown-variable warnings
(`BIOME_PALE_GARDEN`, `endFlashIntensity`); this is not a clean-pack validation claim.

Further validation includes animated shape-key and BOBJ parity,
preview/arms, keyframe authoring and undo, PBR/parallax variants, transparency,
outlines, shadow/picking bypass, reloads and performance across multiple actors.
Do not claim universal shader-pack compatibility from these checks.

### Surface colors (October 2026)

`ColorEffects` version 3 extends the same composite value with immutable `paint`
and `glow` inputs. Each input contains RGB, intensity and an independent spatial
mask. Versions 1 and 2 decode with both inputs disabled. The Colors editor uses
shared surface controls for ModelForms and bodypart ModelForms. Positive paint
blends toward its RGB color; negative paint multiplies the source. Texture alpha
is preserved. `ModelSurfaceColorPass` draws the graded/painted base and an
additional fullbright emission pass, excluding selection and Iris shadows.
Native emission/darkening use separate blend descriptors and restore render state.

The Iris adapter boundaries still apply; color effects no longer require opt-in. Surface
emission does not recreate CML 2's glow-radius halo, paint-only/sync options,
per-limb surface settings or non-model forms. A shader pack's bloom is separate
from this geometry redraw. Legacy migration is not implied by payload compatibility.
