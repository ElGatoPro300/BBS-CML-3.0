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
- The glint of the outline of a soft form under a pack disappeared as soon as the form went soft. The silhouette mask was right (dumped as a picture: the body, nothing more); the cause was a **clash of texture units**. The glint program of a pack reads two masks by screen or texel: the mask by alpha of the model (`GlintAlphaMask`, last unit) and the silhouette of the body (`PackBodyMask` with `below = 1`, the unit before). The redraw of the outline (`OutlineGeometryRenderer#redraw`) also sets the mask it is given as an argument through a `PackBodyMask` with `below = 0`, the last unit, so the silhouette replaced the texture of the model there and the program discarded the glint wherever that texture was transparent, which is almost everywhere. Under a pack the redraw of the glint over the shells gets 0 as its mask and the silhouette comes only through the scope `GlintModelPass.withBodyMask` (`ModelFormMeshPass#renderShellGlint`). Without a pack the own program keeps the argument.

## CPU meshes

Models built on the CPU (shape keys, or a config that keeps them off the VAOs; the parts of OBJ files often bring shape keys) draw through `FramebufferEmission.drawCpuMesh` and `BufferRenderer`, which ends in `GlStateManager._drawElements`: the blend fix already covers them through the mixin hook. The alpha of a limb did not reach the glint, because the glint program has the format `POSITION_TEXTURE` (no color) and the whole model is one buffer, which cannot carry a strength per group. While a glint with the program of the game is drawing, `ModelInstance` draws the mesh one group at a time (`CubicGroupDrawRenderer`) and `CubicTextureRenderer` fades each of its group draws, both through `GlintModelPass.fadedByLimb(group.color.a, ...)` around the whole draw (the uniform is uploaded when the buffer is drawn). Without a pack nothing changes: the own program fades by the alpha of the vertices. Cost: one draw per group while a glint is drawn.

## Known limitation

With a shader pack, the outline of a soft BOBJ limb (alpha above 0, below 1) stays fully opaque around the limb: the **color of the outline** does not take the alpha of the limb, and the glint over it does not fade per bone either. It is left open on purpose, as a limitation. What was tried without effect: a fade of the glint strength per run of a bone in `OutlineBobjHull#drawRun` (twice: before and after the fix of the clash of texture units). Not tried: logging the opacity and the alpha that the shells of the hull of that limb are drawn with, to see whether the alpha of the bone reaches `OutlineBobjHull#draw` (`armature.get(range.bone()).alpha`) at all under a pack, or the draw goes through another route (the soft queues, `ModelFormShellPass`). It might be a limit of the BOBJ with packs.

## Mobs and forms of vanilla (blocks, items)

Mobs, blocks and items draw their glint through `GlintVanillaPass` and `GlintContext`, not through `GlintModelPass.vanilla()`, so `layerOfGame` is never true for them and the blend hook did not act. `GlintContext.isDrawing()` is true between the `begin` and the `end` of a glint layer (they are the texturing phase of the layer, around its draw), and `GlintModelPass.beforeDraw` acts when either is true. The fade by limb stays tied to `layerOfGame`: a mob already fades per group of bones, because the tint of each group carries the alpha of its limbs (`MobMotionSync` computes `plan.alphaOfLimb`), and `MobEffectDraw#drawGlint` reads `draw.tint().a`.

## Soft items and blocks

A soft form writes no depth where the glint could find it, so its glint layer tests less or equal, and on an item that covered the whole quad, transparent texels included. The glint of a soft item is drawn through `GlintLayers.withMasks` (`ItemFormRenderer`): the layers carry the mask by alpha of the texture of the item. Under a pack the mask is the one of the pack program (`GlintAlphaMask`); without a pack `GlintLayers#buildSoftItem` builds a layer with the program `soft_armor_glint` of BBS, which samples the texture of the item in the second sampler as a mask, with the blend, the matrix (item family) and the strength of the glint of vanilla, so the pattern and the intensity match the opaque item.

**Tried and dropped:** the own program of the glint (the one of the models) for the soft item without a pack, through `GlintAtlasPass`. It read the form space, where the scale of the item family made the pattern far too dense, and with the entity family the intensity and the pattern did not match the opaque item (the own program has another blend and another pattern than the layer of vanilla). Blocks and structures keep that route (`GlintAtlasPass`): the own program without a pack, the masked layers with one.

**Held items:** `renderHeldItem` passes a null root stack, so anything that needs it has to fall back to the stack of the item (a crash came from there).

## Structure forms

They draw the glint through `GlintAtlasPass` like blocks, so they get the same fixes; checked in game.

## Labels: the bloom of the pack on the glint (fixed)

Under a pack the glint of a label used to be drawn after the frame was composed, with the own program of the glint (`OutlineTextGlint`, through `SoftFlatDraw.deferPostComposite` and `forcingOwnProgram`). The bloom of a pack is made by its composite passes from what the frame holds, so a draw made after them can never bloom, while the other forms draw their glint with the program of the pack inside the pass. The deferral existed because the vanilla glint layer has no mask of its own and stayed on the letters only by the depth test for an equal value, and the two programs round a vertex differently, so some pixels failed at random.

`LabelOutlinePass#drawGlint` now draws the glint in the pass: `OutlineTextGlint.draw` without forcing the own program, inside `GlintModelPass.withModelMask`, so the program of the pack discards by the alpha of the atlas of the glyphs (the patch of `GlintAlphaMask`) instead of relying on the depth test. Seen in game: the glint blooms and stays on the letters.

**A label with No shading** is drawn after the frame (`OutlineAfterComposite`), where `usesPackProgram()` is false: that case goes through the branch of "no pack", which did not force the own program, so under Iris the glint was drawn with the program of the pack with no frame to draw in and came out where it did not belong. `afterFrame` (a pack active in the world and the draw after the frame) forces the own program there, as the screen projection does.

## Not covered yet

Recorded block/item hulls (`OutlineRecordedHulls`: by reading the blend is covered, the silhouette mask could cut the glint as it did on the BOBJ), text with geometry (`OutlineTextGeometry`) and extruded images with outline (`ExtrudedFormRenderer`, `OutlineFlatWalls`): not checked in game. The hull of a BOBJ mesh (`OutlineBobjHull`) is not faded per bone: a fade of the glint there (`GlintModelPass.fadedByLimb` around `renderRange` in `drawRun`) was tried twice, the second time with the silhouette mask fixed, and changed nothing (see the known limitation).

## Dead ends, so they are not tried again

- Removing the silhouette mask only from the scope `withBodyMask` changes nothing: the redraw of the outline applied the mask by itself through its mask argument, in the unit of the mask by alpha (see the clash of texture units above). Two things that look like one mask were two settings of the same uniform.
- A depth test of `GL_ALWAYS` for the glint over the shells of a BOBJ did nothing: the cut was the mask, not the depth.
- A fade of the strength around the draw call alone does nothing where the uniform is uploaded earlier (`setupUniforms` and `bind`): it has to wrap them.

## Related

- `enchant-glint-modifier-blueprint.md`
- `how-to-soft-transparency.md`
