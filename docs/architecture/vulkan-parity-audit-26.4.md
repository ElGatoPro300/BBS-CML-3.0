# Vulkan parity audit (26.4)

Audit of the `GlState.isOpenGl()` branches on `26.4` (2026-12-19): 291 occurrences in 126 files.
The OpenGL branch is treated as the specification; a gap is something the OpenGL branch does that the
Vulkan (RenderPearl) branch silently skips or loses.

## Method

Every branch was classified with a script:

| Kind | Count | Meaning |
|---|---|---|
| Vulkan early return | 62 | `if (!isOpenGl()) return ...;` |
| OpenGL-only guard | 19 | `if (isOpenGl() && program invalid) return;` |
| Ternary | 18 | `isOpenGl() ? glQuery : fallback` |
| Other | 192 | Two full implementations side by side |

Every branch was read: the 62 early returns and the 18 ternaries in the first pass, the 192 "other"
branches in the second one (same day), grouped by subsystem (models and forms, color effects, glint,
outlines, UI and film, capture and Iris, textures and framebuffers).

## Confirmed gaps

### 1. Image overlay blend modes do nothing on Vulkan (fixed)

`ui/film/UIImageRenderer.configureBlendMode` returns on Vulkan, and `BBSShaders.imageOverlayPipeline`
is built with `BlendFunction.TRANSLUCENT` only. The fragment shader `image_overlay.fsh` premultiplies its
output for the fixed-function blend that OpenGL sets (Multiply, Screen, Add, Saturation, Incrustation,
Exclusion, Overlay, Color Dodge), so on Vulkan modes 1-8 draw as plain alpha blending, with colors
prepared for another blend.

Fixed: on Vulkan each mode goes through `GlState._blendFuncSeparate`, which sets the blend override that
`RenderPearlDraw.applyBlendOverrides` turns into a pipeline variant; the previous override is put back after the
overlay. OpenGL keeps its own `glBlendFunc` call.

### 2. Cull state captured as "off" on Vulkan, then restored (fixed)

These sites save the cull state with `GlState.isOpenGl() && GL11.glIsEnabled(GL_CULL_FACE)`, which is
always `false` on Vulkan, to restore it after their draw (checked in `ModelFormDrawPipeline`, whose
`finally` calls `GlState._disableCull()`; the others follow the same save/restore shape):

- `client/rendering/soft/SoftFlatDraw.java` (46, 68, 99, 124, 169)
- `cubic/model/scene/SceneModel.java:226`
- `cubic/render/CubicTextureRenderer.java:78`
- `cubic/render/vanilla/SoftArmorDeferred.java:225`
- `cubic/render/vanilla/SoftArmorPass.java:47`
- `forms/FormUtilsClient.java:346`
- `forms/renderers/ExtrudedFormRenderer.java:77`
- `forms/renderers/model/ModelFormDrawPipeline.java:81`
- `forms/renderers/model/SoftFaceReplay.java:30`

`RenderPearlDraw` (line 261) reads `GlState.isCullEnabled()` to pick the double-sided pipeline variant,
so after any of these draws every following RenderPearl draw is double-sided until something enables
culling again: back faces show through translucent models, flat bones show their far face, and overdraw
increases. Other sites already do it right
(`isOpenGl() ? glIsEnabled(...) : GlState.isCullEnabled()`: `BillboardFormRenderer`,
`FramebufferFormRenderer`, `OutlineMobLayersDraw`, `OutlineRecordedHulls`, `TexturedQuadPass`).

Fixed: `GlState.queryCullEnabled()` holds that ternary and every site above, the correct ones included, uses it.
(`SoftArmorDeferred` only logged the value.) The raw `glIsEnabled(GL_CULL_FACE)` calls left are on OpenGL-only paths.

### 3. Bone picking of BOBJ/FBX models (fixed)

Fixed in `1ad6306ce`: the RenderPearl path now passes the per-vertex bone index as UV2.

## Second pass: confirmed gaps

### 4. GlState overrides leak on Vulkan (fixed)

On Vulkan the state calls of `GlState` (`_enableDepthTest`, `_depthFunc`, `_enableBlend`,
`_blendFuncSeparate`, `_cullFace`...) set thread-local overrides that `RenderPearlDraw` applies to every
later draw (`applyBlendOverrides`, line 381 for depth). Nothing clears them per frame: only
`RenderPassState` saves and restores them (its `Depth` does it right, from line 498). Several "save then
restore" helpers save fixed values on Vulkan instead of the overrides, so their restore leaves an override
that was not there:

- `OutlineGlState.capture` returns `blend = true, depthTest = true, depthFunc = CLOSER_OR_EQUAL,
  depthMask = true`; `restore()` then sets those overrides. Used by most outline passes.
- `SoftEntryRunner.run` saves `depthTest = true` and restores it with `_enableDepthTest()`.
- `UIItemEditorPreview` saves `depthTest = false` and `depthFunc = CLOSER_OR_EQUAL`, then disables the
  depth test on restore.
- `OutlineFlatPass`, `OutlineLayerPaint` (two passes) and `OutlineMobMesh` save the blend only on
  OpenGL (`blend = openGl ? ... : null`), so on Vulkan the multiply / add / screen blend they set stays.

Effect, unless an outer `RenderPassState` restores them: a depth test or depth func override turns
pipelines built with `ALWAYS_PASS` (UI, overlays, fullscreen passes) into depth-tested ones; a leftover
blend override changes the blend of later draws.

Fixed: `GlOverrides` takes a snapshot of every override (depth test and func, blend and its function,
polygon offset, culling and its face, forced double-sided) and gives it back. `OutlineGlState` uses it on
Vulkan (which also gives back the blend of `OutlineFlatPass` and `OutlineLayerPaint`), as do
`SoftEntryRunner` and `UIItemEditorPreview`; `OutlineMobMesh` gives back its blend function.
`GlOverrides.reset()` clears every override at the start of each frame (`GameRendererMixin.render`), so a
pass that still leaks one only affects the rest of that frame.

### 5. Front-face culling only works for model meshes

`GlState._cullFace(GL_FRONT)` is emulated on Vulkan only by `RenderPearlModelMesh` (line 175), which
reverses the winding. `RenderPearlDraw` ignores the cull face, so every other draw culls back faces.
The inverted-hull outline shells (`OutlineGeometryRenderer`, `OutlineRecordedHulls`,
`OutlineRecordedHullEffects`, `OutlineMeshShellDraw`, `OutlineBobjHull`) and `SoftFaceReplay` rely on
front culling; the shells drawn through `ModelVAORenderer` are fine, the others are not.

Fix: apply the cull face in `RenderPearlDraw` (reverse the index order, or a front-cull pipeline variant
if RenderPearl offers one).

### 6. Translucent models skip the back-then-front face passes

`SoftFaceReplay.cull` draws back faces then front faces on OpenGL (a translucent shell shows its
interior in order), and only the back faces when the camera is inside a piece. On Vulkan it draws once
with the current culling. Two-sided translucent models lose their interior or sort wrong, and a camera
inside a piece sees the front faces. Depends on 5.

### 7. Blend constant missing (outline texture "mix" mode)

`OutlineLayerPaint` and `OutlineMobMesh` blend the outline texture with `CONSTANT_ALPHA` and set the
constant with `glBlendColor` only on OpenGL. RenderPearl has no blend constant in this code, so on Vulkan
the mix amount is undefined.

Fix: give the mix through the vertex or uniform alpha and blend with `SRC_ALPHA`.

### 8. Negative glow of labels drawn as a positive glow

`LabelGlowPass` (lines 109 and 124) tells the darkening pass apart by reading `GL_BLEND_SRC_RGB == ZERO`
on OpenGL. On Vulkan it always assumes the additive pass, so a negative glow on a label brightens.

Fix: a `GlState` helper that reads the source factor from the blend override on Vulkan.

### 9. Mipmaps are never generated on Vulkan

`Texture.generateMipmap` only calls `glGenerateMipmap` on OpenGL, and textures are allocated with one
level. The mipmap option (image overlays, model textures) does nothing on Vulkan: minified textures
alias and shimmer.

Fix: allocate the full chain and build the levels (CPU downscale on upload, or a blit pass).

### 10. Rope thickness ignores offscreen targets (minor)

`RopeMesh` (line 328) uses the window size as viewport on Vulkan, not the viewport of the target, so the
thread width is off in previews and framebuffer forms. `UIUtils` (line 104) already uses
`GlState.getViewport()`.

## Second pass: risks to check in game

- Iris extended attributes: on OpenGL `ModelVAO` and `BOBJModelVAO` feed `at_tangent` and
  `mc_midTexCoord` from their own buffers; on Vulkan `RenderPearlModelMesh` only writes the standard
  elements and relies on Iris filling the extended ones. Check normal maps and POM of a PBR pack on BBS
  models.
- `supports()` of `ColorLayerUniformScope`, `ColorMaskUniformScope`, `PackBodyMask`, `PackEmission` and
  `GlintAlphaMask` returns `true` on Vulkan. On OpenGL a pack program that did not get the patch falls back
  (a grade of the texture, no mask); on Vulkan the effect would silently do nothing.
- `GizmoGeometryPass` clears the whole depth buffer on Vulkan instead of the depth-range trick of OpenGL;
  anything drawn in that target after the gizmo loses the scene depth.

## Second pass: checked and fine

Models (`ModelVAO` face colors and UV overrides, `BOBJModelVAO`, `EmoticonArmorVAO`, `FormRenderer`
picking target), color effects (layers, masks, glow composite), glint (every blend mode, MIN / MAX /
REVERSE_SUBTRACT included), outline targets, fields, silhouettes and text alpha, HUD and subtitles,
thumbnails, POV depth, detached windows, video recording (staging buffers), Iris depth bridge, picking
readback, framebuffers, render buffers, texture upload, filtering and wrapping.

## Performance gaps (no missing feature)

- `BOBJGpuSkinning.create` returns `null` on Vulkan: BOBJ/FBX skinning always runs on the CPU.
- `ModelVAO.upload` and `BOBJModelVAO.initBuffers` do nothing on Vulkan; every draw goes through
  `RenderPearlModelMesh.drawTriangles`, which allocates a `ByteBufferBuilder` and repacks every vertex
  each draw. Heavy models and many-limb scenes cost far more than with the persistent VAOs of OpenGL.
  Persistent GPU buffers for static attributes (UV, normals, picking) would remove most of it.

## Risks (not confirmed)

- `ShaderDrawScope.readProjection` returns an identity matrix on Vulkan when the projection slice is
  not in `ProjectionCache`. Today every known upload is recorded (`BBSRendering:591` and
  `ProjectionMatrixBufferMixin`), but a projection set by another path would make
  `RenderBackend.ProjectionState` restore the identity.
- `GlintModelPass.beforeDraw` forces the additive glint blend on OpenGL to work around Iris holding the
  blend state; on Vulkan it relies on the pipeline blend. Worth checking the glint under an Iris pack.

## Checked and fine

The OpenGL branch only adds a raw uniform after writing the UBO (`BBSUniforms`), or the Vulkan branch has
its own implementation:

- Shadow dither (`ShadowCasters`), `bbsFxLate` (`OutlineMobEffects`), material uniforms
  (`MaterialUniformScope`), particle mask (`ParticleColorPass`), glint mask (`GlintAlphaMask`; the
  sampler goes through `IrisShaderBridge`).
- Every name passed to `BBSShaders.uniform*` (28) is declared in a `BBSUniforms` block, so the
  `withProgram` fallback, which does nothing on Vulkan, never loses a value.
- Emission MRT (`FramebufferEmission`), post-process color and depth capture (`PostProcessShaderHelper`,
  `EffectsDepthCapture`), detached windows (`DetachedWindowPresenter` uses the GPU surface), picking
  readback (`StencilFormFramebuffer.readRenderPearlRegion`), cubic picking (per-limb draw index).

