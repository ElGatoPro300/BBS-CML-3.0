# What depends on concrete patches of shader packs

The features of the mod that work only where a shader program is recognized (by structure, by name, or by the version of Iris), and fall back when it is not. Each has a fallback that keeps the form drawing without the feature. Kept apart from the outline blueprint (`outline-geometry-all-forms-blueprint.md`) so it can be found and grown on its own: add a row when a feature gets a patch of a pack program.

**Tested pack:** Complementary Shaders (Reimagined / Unbound) 5.8.1, the one of the author. Other packs are untested unless a row says so.

| Feature | Patch | Where | Fallback when not recognized |
|---|---|---|---|
| Color masks, tint, paint, grade of the color modifiers on the entity | the albedo, the position and the POM resampling of the entity program (`entities_*`) | `IrisColorMaskAdapter`, `ColorMaskShaderTransformer` | the effects are drawn as passes of the mod, or left out under a pack |
| Color effects on the text of a label | the text program (`text`) | `ColorMaskShaderTransformer#transformText` | the emission alone (`emissionOnly`), no masks |
| Pack emission boost (bloom of the outline and of the glows) | the `emission` of the lighting of the entity program | `PackEmission`, `PackEmissionAdapter` | no boost: the glow is a redraw of the mod, and a pack of 8 bit gbuffers cuts a color past 1 |
| Body mask of the outline under a pack | a sampler of the silhouette of the body in the entity program | `PackBodyMask`, `OutlineBodyMask` | the outline is not hidden by the body mask |
| Scene depth after the frame (No shading, post-composite draws, the depth prepass of the soft billboards) | the depth texture of the pack, copied back | `PostCompositeDepth`, `IrisDepthBridge` | the draws go without a depth test (the setting `postCompositeDepth` turns it off) |
| **Mask by alpha of the glint of a pack (planned: section 134 of the outline blueprint, phases GM0 to GM4)** | the glint programs (`armor_glint`, `entities_glint`, to confirm in GM0) | `GlintAlphaMask`, an adapter in `iris/` | the glint of the pack with no mask: on a model with flat bones or a mob it leaks over the cut-out texels |

## Programs seen in Complementary 5.8.1 (GM0)

To fill from the log `BBS/GlintMask` (temporary logger in `IrisColorMaskAdapter#patch`): the name and the stages of every program Iris hands over, and the declarations of the glint ones.

| Program | Stages | Inputs / outputs of interest |
|---|---|---|
| _(pending the log)_ | | |
