# Dark glint on soft forms under a shader pack — root cause and fixes

Status: fixed for model forms (cubic), billboards/quads and the geometry outline of cubic models. Open: BOBJ models, CPU meshes, mobs, labels, recorded block/item hulls (see "Not covered yet").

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

## Not covered yet

BOBJ models (limb alpha is stored per bone and drawn by another renderer, so `fadedByLimb` is not applied), CPU meshes (`FramebufferEmission.drawCpuMesh`), mobs (vanilla layers), labels, and recorded block/item hulls. The draws that go through `_drawElements` or the two VAOs already get the blend fix; the limb fade is the open part. Verify each in game before closing.

## Related

- `enchant-glint-modifier-blueprint.md`
- `how-to-soft-transparency.md`
