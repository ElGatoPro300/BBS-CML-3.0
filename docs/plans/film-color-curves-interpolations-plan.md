# Film colors, world curves and interpolation recovery

Approved scope: recover paint/glow in Colors, missing world curves and Akima,
TCB and NURBS. Custom/user-defined interpolations are excluded. VideoForm and
FluidForm follow later. CML 2 is a behavior reference, not an implementation source.

## Delivery order and contracts

1. Pure `SplineMath` implements legacy Akima, Kochanek–Bartels and rational
   uniform cubic B-splines. Separate `makima` and `monotone` identifiers offer
   improved authoring without changing imported curves. Existing `Interpolation`
   serialization retains its four arguments. A shared numeric keyframe adapter
   resolves neighbor weights and boundary flags for all numeric factories.
   TCB arguments are tension/continuity/bias. NURBS arguments are current/next/
   previous/following weights; zero means the legacy default. The UI uses the
   existing registry, graph, icons and localized argument tooltips.
2. Extend existing curve channels and world/render adapters for sun trajectory,
   shadow opacity and chroma sky. Restore settings after playback; avoid changing
   shader options permanently. Shader-specific behavior must remain guarded by
   installed Iris capabilities, with no Gradle changes.
3. Paint and glow data use immutable pure values, existing keyframe factories
   and shared spatial-mask math. Editors mount in Colors and are reusable by
   bodypart ModelForms. Rendering uses scoped passes with explicit parameters,
   bypassing picking, outlines and shadow capture. Recover legacy serialization
   through converter adapters. Keep the current color feature gate until visual
   shader validation succeeds. The UI location supersedes the roadmap's former
   modifier-only UI decision; do not introduce a second independent color engine.

## Impact and verification

Touches domain interpolation/color values, client editors, localized keys,
model render passes, shader/world adapters and converter migrations. Each stage
compiles separately. Math checks cover legacy reference samples, weights,
boundaries, monotonicity, persistence and independent sample contexts. Rendering
requires the client with Iris on/off, including bodyparts, shadows, outlines,
transparency and animated poses. All supported locales receive new keys.

Risks: legacy Akima uses a four-sample approximation; preserve that named mode
and distinguish the improved mode. NURBS is an approximating spline, not an
endpoint-interpolating curve. Shader bloom is pack-dependent; glow must not
promise an identical halo in every pack. Restoring complete paint/glow across
non-model forms requires adapters rather than copying CML 2 renderers.

## Implemented contracts

- `akima`, `tcb`, `nurbs`, `makima` and `monotone` are registered numeric
  interpolations. Existing interpolation IDs retain their behavior. Argument
  tooltips update on selection and paste. NURBS weights are finite and positive;
  invalid/automatic weights resolve to one. Four-sample outer-slope estimation
  distinguishes these implementations from global nonuniform spline solvers.
- `sun_path_rotation` is an angle in degrees. `sun_rotation` retains its existing
  time-of-day units. Sky matrices are copied; Iris celestial and shadow adapters
  apply the same trajectory without changing saved shader options.
- Color payload version 3 adds independently masked `paint` and `glow` values.
  Versions 1 and 2 remain readable with disabled surfaces. RGB, intensity and
  spatial masks interpolate within the existing composite color-effects track.
  Colors mounts shared editors for ModelForms, including bodypart ModelForms.
- Paint blends texture RGB toward its color for positive intensity and multiplies
  it for negative intensity, preserving alpha. Glow redraws fullbright geometry
  with additive blending (negative intensity darkens). This is surface emission;
  a bloom halo remains shader-pack dependent.

## Verification and remaining recovery

The focused spline checks pass 713 assertions. Domain color persistence and
actual GLSL pixel/mask/state checks pass. The full Gradle build passes. The client
links the native emission/darkening shaders and constructs both editors; runtime
language switching resolves the new labels in all 22 supported locales.

An isolated `runClient` world comparison renders neutral, painted and emitting
ModelForms with Iris off and Complementary Reimagined 5.8.1 on. Captures and GL
reports are under `build/film-recovery-check`; both render paths report no GL
errors. The pack retains its existing unknown-variable warnings for
`BIOME_PALE_GARDEN` and `endFlashIntensity`. This smoke check does not establish
animated/per-limb parity or universal shader compatibility.

The experimental model-color setting remains opt-in. Geometry-aware shader
masking retains the existing Complementary Reimagined 5.8.1 adapter boundary;
other packs do not gain unsupported mask or glow passes. Complete shader-pack
coverage, CML 2 per-limb paint/glow, legacy paint-only/sync/radius modes, converter
migrations and non-model forms remain separate recovery work. Shadow-opacity
and additional chroma controls have not been introduced in this increment.
VideoForm, FluidForm and custom interpolations are outside this delivery.

## Approved follow-up: high emission, BSL and compact mask controls

The former intensity limit of 16 is removed from both the immutable value and
the Glow editor. Finite float inputs persist; non-finite inputs resolve to zero.
Rendering bounds its color multiplier to the representable half-float HDR range
(65504) to avoid overflowing vertex/modulator values. Shader exposure and bloom
still determine the visible result; infinite radiance is not a representable value.

`IrisColorMaskAdapter` recognizes BSL 10.x entity programs as well as the previous
Complementary family. The shared AST transformer recognizes BSL's initial
`albedo` texture sample and later parallax assignment, preserving vertex color
multiplication and leaving material/normal samples untouched. Unsupported shader
contracts retain the original program. Picking and shadow exclusions remain.

`UIColorMaskTransform` adapts existing UITransform controls to the mask's three
vectors without exposing pivot or coordinate-space options. `UIColorMaskEditor`
mounts shape, transform and softness only while its toggle is enabled; detaching
the controls preserves their values. Both surface editors and grading reuse this
component. Existing localized hints now list BSL in every supported language.

Verification: domain tests cover high/invalid intensity. GPU checks cover BSL and
Complementary albedo recognition, independent masks and BSL parallax replacement.
Isolated in-world captures in `build/glow-bsl-check` compare neutral, masked paint
and masked Glow at intensity 80 with shaders off, BSL 10.1.3 and Complementary
Reimagined 5.8.1. Each reports GL error zero. Runtime UI checks round-trip intensity
1000, hide/re-enable mask options without losing vectors and capture the compact
editor. This establishes the tested packs, not every renamed or modified BSL pack.

## CML-owned halo pass (approved implementation)

Add optional screen-pixel radius to SurfaceColor (0 preserves legacy emission;
finite 0..128), its codec/interpolation and the shared surface editor. No separate
mutable form state. A GameRenderer-owned ModelGlowRenderer captures only emitting
model geometry, including independently configured bodyparts, into reusable HDR
buffers. GlowView owns capture; GlowTargets owns allocation; shared scratch targets
filter source visibility against final scene depth, then perform separable Gaussian
blur and additive composition after Iris, before outlines, hand and screen clips.
Preview captures finish immediately in their own viewport. OffscreenTextures
centralizes texture creation, framebuffer validation and scene-depth copying for
outline and glow. FullscreenPass/RenderPassState are reused. No shaderpack edits.

Capture groups with equal radii share targets, retaining per-radius behavior.
Inactive groups are released each frame; temporary filtering targets are shared.
Picking, shadow passes and disabled experimental color effects skip the pass.
Risk: extra geometry draws and framebuffer memory for distinct radii; blur uses
half-resolution intermediates and fixed taps. Source occlusion is filtered before
blur; optical bloom may spread onto adjacent foreground edges. Existing pack bloom
remains additive, so final appearance still depends on the pack and its settings.
Verify persistence/interpolation, hidden emission, mask/bodyparts, GL restoration,
resize and vanilla/BSL/Complementary in an isolated client; screen clips retain
their existing pipeline. CML2 supplies behavior only.

Halo verification completed: full Gradle build passed. Domain checks cover radius
round-trip, interpolation, legacy default 0 and invalid/bounded values. The hidden
GPU check executes shipped visibility/blur/composite shaders: occluded source
rejection, HDR preservation, finite output and different radius reach passed.
The isolated client compared shaders off, BSL 10.1.3 and Complementary Reimagined
5.8.1 with a masked parent at radius 48 and an independent bodypart at radius 24.
Both captures contained radiance; visibility retained the exposed source and GL
errors were zero in all three runs. The surface editor round-tripped radius 64
and intensity 1000; mask hide/re-enable retained its transform. All supported
languages resolved the new label during runtime switching. Evidence is under
`build/glow-bsl-check` (halo-pack-*.png, results.txt, halo-languages.txt).

Radius 0 keeps native emission/pack bloom only; a positive radius enables the CML
halo. This is a model post-process, not dynamic illumination of nearby blocks.
The global experimental model-color setting continues to gate both emission and
halo. No screen-clip properties, post-effects order or Gradle settings changed.
