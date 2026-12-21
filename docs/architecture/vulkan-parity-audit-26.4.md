# Vulkan parity audit (26.4)

Audit of the `GlState.isOpenGl()` branches on `26.4` (2026-12-19): 291 occurrences in 126 files.
The OpenGL branch is treated as the specification; a gap is something the OpenGL branch does that the
Vulkan (RenderPearl) branch silently skips or loses.

## Status: OpenGL removed (2026-12-21)

The OpenGL branches described below no longer exist. The client of `26.4` draws through RenderPearl only: no file imports
`org.lwjgl.opengl.*` or `com.mojang.renderpearl.backend.opengl.*`, and `GlState.isOpenGl()` is gone. The rest of this
document is the record of the audit that came before; the classes and lines it names may have been removed.

Gaps found while removing them, all fixed in code and still to be confirmed in game:

- `_depthMask` and `_colorMask` did nothing on Vulkan. The passes that relied on them now use `GlState.overrideWrites`
  (soft entries, depth stamps, hidden outline bodies, glow and luminous paints, armor trim, gizmos).
- `EmoticonArmor` bound its textures only when they were a `GlTexture`, so the armor drew without its own texture.
- `PovVanillaArmMesh.draw` had the same condition, so the vanilla arm of the POV hand editor was not drawn.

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

### 5. Front-face culling only worked for model meshes (fixed)

`GlState._cullFace(GL_FRONT)` was emulated on Vulkan only by `RenderPearlModelMesh`, which reversed the
winding; every other draw culled back faces, the inverted-hull outline shells included.

Fixed: RenderPearl pipelines can only cull back faces, so `RenderPearlDraw` turns the triangles of every
draw that asks for front faces (`FrontFaceWinding`): the indices of a mesh are reversed in place, quads and
plain triangles get reversed indices from the transient ring. `RenderPearlModelMesh` no longer reverses its
own, which would turn them twice.


### 6. Translucent models skipped the back-then-front face passes (fixed)

`SoftFaceReplay.cull` drew once on Vulkan with the current culling.

Fixed: it draws the same passes through the `GlState` cull face (now honoured, see 5). There is no front-face
winding to set, so a mirrored transform swaps the culled face instead.


### 7. Blend constant missing (outline texture "mix" mode) (fixed)

RenderPearl has no way to set the blend constant and its Vulkan backend never writes one, so
`CONSTANT_ALPHA` was 0 and the "mix" mode drew nothing of the image.

Fixed: on Vulkan `OutlineLayerPaint` and `OutlineMobMesh` give the mix as the alpha of the vertices and blend
with `SRC_ALPHA`. Difference left: where the image has alpha below 1 the alpha of the texture scales the mix
(the constant ignores it on OpenGL).


### 8. Negative glow of labels drawn as a positive glow (fixed)

`LabelGlowPass` read `GL_BLEND_SRC_RGB == ZERO` on OpenGL only and always assumed the additive pass on
Vulkan; `TextPassState.capture` gave back nothing there.

Fixed: `GlState.queryBlendSourceZero()` reads the blend override on Vulkan, and `TextPassState` gives back
the overrides through `GlOverrides`.


### 9. Mipmaps (not a parity gap)

`Texture` allocates one level on both backends (every `ensureAllocated` call asks for 1), so
`generateMipmap` never builds levels on OpenGL either. RenderPearl has no mipmap generation. If mipmaps are
wanted, it is a feature for both: allocate the chain and build the levels on upload (CPU downscale).


### 10. Rope thickness ignored offscreen targets (fixed)

`RopeMesh` measured the thread on the window on Vulkan. It now uses `RenderPearlDraw.targetSize()`: the
viewport when one is set, otherwise the target that is drawn into.


## Second pass: risks to check in game

- Iris extended attributes: on OpenGL `ModelVAO` and `BOBJModelVAO` feed `at_tangent` and
  `mc_midTexCoord` from their own buffers; on Vulkan `RenderPearlModelMesh` only writes the standard
  elements and relies on Iris filling the extended ones. Check normal maps and POM of a PBR pack on BBS
  models.
- `supports()` of `ColorLayerUniformScope`, `ColorMaskUniformScope`, `PackBodyMask`, `PackEmission` and
  `GlintAlphaMask` returns `true` on Vulkan (there is no `GlProgram` to ask). Checked in a Vulkan log: the
  patches land on every `entities_*` program of the pack (`BBS/PackPatch`), so it holds in practice. Low risk
  left: a pack whose programs refuse a patch gets no fallback on Vulkan. A real check would need the Iris
  program behind each pipeline.
- `GizmoGeometryPass` cleared the whole depth buffer on Vulkan (fixed): it now clears the depth under the
  handles only, as the depth range trick of OpenGL does, by drawing them with no color and a projection
  that puts them at the far plane.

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
  Phase 1 done: `RetainedModelMesh` keeps the packed vertices of `ModelVAO` and `BOBJModelVAO` in a GPU
  buffer (two variants a model) and packs again only when the arrays, their version, the format, the color,
  the light or the overlay change; the texture ranges of a BOBJ model share one upload.
  Phase 2 done: `ModelVertexPacker` writes the vanilla formats (entity, position-texture and its color and
  lightmap variants) straight into a reused scratch buffer, byte for byte what `BufferBuilder` writes, with no
  allocation a draw; the immediate path uploads it to the transient ring. The extended formats of Iris still
  go through `BufferBuilder`, which Iris hooks to fill the tangents and the middle of the texture.
- GPU skinning on Vulkan is not possible through RenderPearl (no compute, no transform feedback, no storage
  buffers); skinning in the vertex shader would need its own vertex format, which the pack programs of Iris
  do not read.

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

