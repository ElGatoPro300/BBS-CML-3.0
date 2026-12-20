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

The 62 early returns and the 18 ternaries were read one by one. Of the 192 "other" branches, only the
ones in picking, culling and post-processing files were read; the rest still needs a pass.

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

## Next pass

The 192 "other" branches outside the files above (outlines, color effects, glint, framebuffers, Iris
bridge) are still to be compared one by one.
