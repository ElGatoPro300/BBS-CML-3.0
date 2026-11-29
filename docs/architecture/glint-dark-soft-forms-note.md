# Dark glint on soft forms under a shader pack — root cause and fixes

Status: fixed for model forms (cubic and BOBJ), billboards/quads and the geometry outline of both. Open: mobs, labels, recorded block/item hulls (see "Not covered yet") and one known limitation (see "Known limitation").

## Symptom

With a shader pack (reproduced with Complementary Reimagined), a soft form (Color Alpha below 1, or a limb with alpha) that has a Glint modifier turned dark, as if the glint were multiplied over the form instead of added. The darkness grew with the glint intensity from 0 up to 1, then saturated (the base texture stayed faintly visible). Without a pack the glint was fine. The glint of the geometry outline of soft limbs, when the glint layer had a limb scope, ignored the alpha of the limb.

## Root cause 1: Iris holds the blend, the glint blend never applied

The glint with the program of the game (`GlintModelPass.vanilla`) sets an additive blend, `blendFuncSeparate(SRC_COLOR, ONE, ZERO, ONE)` through `RenderSystem`. Iris keeps a lock on the blend (`BlendModeStorage.blendLocked`, set by `overrideBlend` and `overrideBufferBlend`) while it draws a program with a blend override of the pack (Complementary has `blend.gbuffers_entities.colortex9=off` and the like for the glint program). While the lock is on, a mixin of Iris on `GlStateManager` ignores every call that changes the blend. The lock is released in `ExtendedShader.clear()` and taken again whenever `ExtendedShader.bind()` runs.

So the call of the glint was ignored and the draw kept the alpha blend of the translucent pass (`SRC_ALPHA, ONE_MINUS_SRC_ALPHA`): the glint replaced the colour under it, weighted by its own alpha (the strength). That matches the symptom exactly: the replacement grows with the intensity, and it only shows over translucent pixels.

How it was proven (do not repeat the blind experiments): a `discard` as the first line of the fragment shader of `gbuffers_armor_glint` removed the darkness, so it came from what the glint program writes; logging the blend at every draw showed 770/771 (alpha blend) at the glint draw although the glint had set the sum.

### Why the fix has to sit between bind and draw

Every draw binds the program (`ShaderProgram.bind` / Iris `ExtendedShader.bind`), and the bind applies the overrides of the pack and takes the lock again. Anything done before the bind is overridden: releasing the lock with `BlendModeStorage.restoreBlend()` in `vanilla()` was tried and the bug came back. The only point that is not overridden is after the bind and right before the draw call, using the GL call itself (`GL14.glBlendFuncSeparate`), which the lock does not intercept because it only hooks `GlStateManager`.

### Fix

`GlintModelPass.beforeDraw()` / `afterDraw(saved)`: while `layerOfGame` is true (a glint with the program of the game is drawing), switch the blend on, set the sum with the raw GL call, and put the previous func and enable state back after the draw. They are called:

- in `ModelVAO.renderRange` and `BOBJModelVAO` around `glDrawArrays` (draws that go straight to GL);
- in `GlStateManagerMixin` at the head and the return of `_drawElements`, which covers what Minecraft draws through `BufferRenderer` (billboards, images, other quads).

## Root cause 2: the alpha of a limb never reached the glint strength

The glint takes its strength from one uniform (`iris_GlintAlpha`, `GlintUniforms.strength`, faded by the opacity of the whole form through `GlintStyle.faded`). The alpha a Color Alpha modifier with limb scope or a pose gives to a limb is written to `group.color.a` and only travels as the colour of the vertices, which the program of a pack does not use for the strength. The glint therefore ignored it. For the geometry outline it was worse: the glint over the shells is drawn with the opacity of the form (1), while the opacity of each limb is only known inside `OutlineGeometryRenderer`.

Fix: `GlintModelPass.fadedByLimb(opacity, draw)` multiplies the strength by `SoftArmorPolicy.glintFactor(opacity)` (square root, because the glint blend adds source times source) around the draw of one limb, and restores it. Used in `CubicVAORenderer.renderGroup` (body) and in the shell draws of `OutlineGeometryRenderer` (cubes, walls, BOBJ hull).

## Rules so this does not come back

1. Never trust a `RenderSystem` blend call made before the program is bound when a pack is active: Iris may hold the blend. Put the blend between bind and draw, with the GL call.
2. A new path that draws a glint with the program of the game must go through `beforeDraw`/`afterDraw` (a `glDrawArrays` of ours, or `_drawElements`, is already covered while `layerOfGame` is true). A path that draws with another GL call needs the same pair around it.
3. Any limb-level alpha must reach the glint through `fadedByLimb`; the form-level opacity goes through `faded`.
4. The own program of the glint (`own()`) is a plain `ShaderProgram`, not an Iris one; it is not affected by the lock and does not use these hooks.
5. Diagnose with the `discard` test on the glint program of the pack and a log of the blend at the draw before changing the pipeline.

## BOBJ models

- The blend fix already covers `BOBJModelVAO` (`beforeDraw`/`afterDraw` around its `glDrawArrays`).
- With a pack the program of the glint has the format `POSITION_TEXTURE`: no color slot, so the alpha of a bone never reaches it as vertex alpha. `BOBJModelVAO.drawTextures` draws the glint in runs of one bone (the ranges of `BoneTextureRanges`) and `drawRange` fades the strength with the alpha of the bone through `fadedByLimb`. The fade has to wrap `setupUniforms` and `bind()`: the uniform is uploaded there, a fade around the draw call alone does nothing.
- Without a pack the own program (`enchant_glint`) already fades by the alpha of the vertices, but `VertexAlpha` was only switched on for cubic models; it is on for BOBJ too (`cubicModel || bobjModel`).
- The glint over the shells of a BOBJ under a pack must not be cut by the silhouette mask of the body (`ModelFormMeshPass.glintMask`). With the mask the glint of the whole outline disappeared as soon as the form had a soft limb; without it the glint covers the outline. The cause of the mask failing there was not found (a resolution or coordinate mismatch with the pack is the suspect). Both places that apply the mask have to agree: the `withBodyMask` scope and the mask argument of `OutlineGeometryRenderer.redraw`; removing only the scope changes nothing, because the redraw applies it by itself.

## CPU meshes

Models built on the CPU (shape keys, or a config that keeps them off the VAOs; the parts of OBJ files often bring shape keys) draw through `FramebufferEmission.drawCpuMesh` and `BufferRenderer`, which ends in `GlStateManager._drawElements`: the blend fix already covers them through the mixin hook. The alpha of a limb did not reach the glint, because the glint program has the format `POSITION_TEXTURE` (no color) and the whole model is one buffer, which cannot carry a strength per group. While a glint with the program of the game is drawing, `ModelInstance` draws the mesh one group at a time (`CubicGlintFadeRenderer`) and `CubicTextureRenderer` fades each of its group draws, both through `GlintModelPass.fadedByLimb(group.color.a, ...)` around the whole draw (the uniform is uploaded when the buffer is drawn). Without a pack nothing changes: the own program fades by the alpha of the vertices. Cost: one draw per group while a glint is drawn.

## Known limitation

With a shader pack, the outline of a soft BOBJ limb (alpha above 0, below 1) stays fully opaque around the limb: the glint fades, the color of the outline does not. It was left open on purpose. It might be a limitation of BOBJ with packs; it needs its own investigation (log the opacity the shells of that limb are drawn with).

## Not covered yet

mobs (vanilla layers), labels, and recorded block/item hulls. The draws that go through `_drawElements` or the two VAOs already get the blend fix; the limb fade is the open part. The hull of a BOBJ mesh (`OutlineBobjHull`) is not faded per bone: a fade there was tried and did nothing. Verify each in game before closing.

## Related

- `enchant-glint-modifier-blueprint.md`
- `how-to-soft-transparency.md`
