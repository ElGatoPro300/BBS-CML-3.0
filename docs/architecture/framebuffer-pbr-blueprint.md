# Framebuffer form: PBR for what is drawn inside (emission first) — blueprint

> **Status:** **Blueprint, nothing implemented.** FP0 ✅, FP1 ✅ (compiled, not tested in game), FP2 🔶 (billboard, extruded and, for model forms, luminous paint, glow and luminous outline done, compiled, not tested; the rest pending, sections 11 and 12), FP3 ⬜, FP4 ⬜, FP5 ⬜. One phase per request; each phase is marked ✅ here when it lands.
> Related: [outline-geometry-all-forms-blueprint.md](outline-geometry-all-forms-blueprint.md) (the framebuffer under a pack, sections 14 to 227), [color-modifiers-blueprint.md](color-modifiers-blueprint.md) (the emission boost, `PackEmission`).

## 1. Problem

A framebuffer form draws its parts into an offscreen buffer (one RGBA color texture, from `FramebufferPool`) and then shows that buffer as a quad (`FramebufferFormRenderer`, `TexturedQuadPass`). Under a shader pack the pack lights the quad with **one** albedo (the buffer) and finds **no** normal or specular texture for it, so everything the parts have in their `_n` / `_s` textures is lost: **emission (and with it the bloom of the pack)**, roughness, metalness and normal maps. The author wants the PBR of the contents to survive, emission first.

## 2. What already exists (read in the code)

| Fact | Where |
|---|---|
| BBS registers a PBR loader with Iris: `PBRTextureLoaderRegistry.INSTANCE.register(IrisTextureWrapper.class, ...)`, and `TextureTracker.INSTANCE.trackTexture(texture.id, new IrisTextureWrapper(...))` ties a GL texture id to a wrapper | `IrisUtils#setup`, `IrisUtils#trackTexture` |
| The loader gives each wrapper a normal and a specular texture (`_n.png`, `_s.png`, with the Iris defaults when the file is missing); the wrapper resolves its GL id **when it is bound** (`getGlId`) | `IrisTextureWrapperLoader`, `IrisTextureWrapper` |
| The entity programs of the pack are patched so the reads of `normals` and `specular` go through intensity uniforms (`bbsMaterialActive`, `bbsMaterialIntensity`); a model form sets them per draw from its materials | `MaterialShaderTransformer`, `MaterialUniformScope`, `ModelFormMeshPass` |
| The pack's emission boost is already patched for Complementary (`bbsEmission`) | `PackEmissionAdapter`, `PackEmission` |
| The buffer of a framebuffer form is **not tracked** by Iris, so no holder exists for it. The pool hands out buffers by size and takes them back right after the draw | `FramebufferPool`, `FramebufferFormRenderer#renderBodyParts` |

So the hard part (making Iris look for PBR textures of a texture BBS owns) is the **public loader mechanism BBS already uses**, not an internal of Iris. The framebuffer is one more texture that needs a wrapper.

## 3. The idea, and why a mask is not enough

A mask picks zones but carries no value per pixel. Emission, roughness, metalness and normals are **values per pixel**. The way that works for every channel is the same: **a second buffer with the PBR of the contents**, drawn like the color buffer but with the `_s` (and later `_n`) texture of each part instead of its albedo, and given to Iris as the specular (normal) texture of the quad. Emission is the alpha channel of that specular buffer (LabPBR), so the first phase is that buffer with only its alpha doing something; roughness and metalness (the other channels) come almost free after it.

## 4. Proposals to confirm

| # | Proposal | Why |
|---|---|---|
| P-FP1 | **A second pooled buffer, apart from the color one** (`getMaterialFramebuffers`, same size, no depth sharing with it), filled in a **material pass** that redraws the parts with their `_s`. | The color programs write one attachment; a different texture per pixel needs a different draw. |
| P-FP2 | **Skip the pass when nothing needs it**: no shader pack, PBR off in the pack, or none of the parts inside has an `_s` texture. | The cost is a second draw of the contents; a form without PBR must pay nothing. |
| P-FP3 | **Alpha test from the albedo, data from the `_s`.** The material draw reads the albedo only to discard the transparent texels and writes the `_s` texel as it is (no blending: the alpha is data). One flag in the model shader of BBS, not a new program. | The alpha of the `_s` is emission, so it cannot also be the coverage. |
| P-FP4 | **A setting** (modifiers/rendering section), on by default, to turn the material pass off. | A safety valve and the way to compare. Strings in all 22 languages. |
| P-FP5 | **Models first.** Only the model forms (cubes, BOBJ) inside the framebuffer write a material at first; the rest write the default (no emission). | They are the forms that have `_s` textures today. |
| P-FP6 | **The intensities of the materials of the form** (`materials.normal()`, `materials.specular()`) apply in the material pass too. | The same look as outside the framebuffer. |

## 5. Phases (reordered after FP0)

**FP0 ✅ — Spike (closed, section 8).** Result: Iris binds a specular texture we give to the buffer, and the pack **reads it for roughness and metalness** (seen in game), but the **emission of that specular did not show** (LabPBR and SEUS tried in Complementary 5.9.3). The spike code is deleted. Consequences: the specular route (holder) is **valid for roughness, metalness and normals**; the **emission goes by another route** (the additive redraw with `PackEmission`, which the outlines already use).

**FP1 ✅ (compiled; not tested in game; section 10) — Emission, the additive redraw.** The material pass writes an **emission buffer**: the model parts are redrawn into a second pooled buffer with the color of each texel multiplied by its emission (the `_s` of the part: the alpha in LabPBR, the blue in SEUS), coverage from the albedo (P-FP3). The quad is then drawn again over the first draw with that buffer as texture, additive blend and `PackEmission` (`bbsEmission`) as the luminous paint does (`TexturedQuadPass#drawQuad`, `FlatQuadGlow`), so each emissive texel blooms in its own color. The skip rules (P-FP2), the setting (P-FP4) and its strings in all the languages. The shader flag in `model.fsh` / `model.json`. Result: the emissive texels of a model inside a framebuffer bloom.

**FP2 🔶 (section 11) — The rest of the contents for emission.** What is not a model form writes its emission too: luminous outline and luminous paint inside the buffer (emission 1, as outside), the glow of the color modifiers, labels, billboards, items and blocks with their own `_s`.

**FP3 — The holder: roughness and metalness.** `FramebufferPbrTexture` (the wrapper of the color buffer whose specular texture is a second buffer, red and green of the `_s` of each part), registered in `IrisUtils#setup`, tracked when the buffer is created; the lifetime with the pool (Iris already drops the holder when the GL texture is deleted, `MixinGlStateManager`). The pass writes red (smoothness) and green (reflectance); **alpha and blue stay at 0** so the pack does not also read an emission from them. The intensities of the materials of the form apply (P-FP6).

**FP4 — Normals.** A third buffer with the normal map, through the same holder. The view of the buffer is orthographic and fixed, so its view space is the local space of the quad: the normal of each pixel is written in it and encoded as LabPBR expects. Needs the tangent frame of each face in the material shader (derivatives of the UV).

**FP5 — Closure.** Performance (the cost of the extra draws, the skip rules measured), the lifetime in deferred draws (R1), the documentation of limits, the strings reviewed in every language, a test with a second pack (R2).

## 6. Risks and open questions

| # | Risk | Plan |
|---|---|---|
| R1 | **Lifetime.** The pool takes the buffer back right after the draw (`renderBodyParts`), but a soft or post-composite draw is replayed **later**; the material buffer has the same problem, and a reused buffer would show another form's PBR. | FP0 checks what the replay does with the color buffer today; the material buffer is held and released together with it. |
| R2 | **Only Complementary is patched** for the emission boost; the PBR textures themselves are read by any pack that supports LabPBR, so FP2 may work with more packs than the boost does. | Test with at least two packs in FP6. |
| R3 | **Cost.** One more draw of the contents per framebuffer form per frame. | P-FP2 skips the pass whenever nothing in it has `_s`; measured in FP6. |
| R4 | **Alpha as data.** Any blending or premultiplication in the material pass destroys the emission value. | P-FP3: no blending, coverage from the albedo. |
| R5 | **Normals** (FP5) are the hardest channel: tangent frames per face and the orientation of the quad. | Left for last, and only if FP2 to FP4 prove the mechanism. |
| R6 | **Not testable without the game.** There is no automated test; the GLSL of the patches is read by the game when it loads. | Each phase ends with a list "to test in game". |

## 7. To test in game (every phase, with a pack with LabPBR support)

A framebuffer form (as a body part and on its own) holding a model form with an emissive `_s`: the texels glow and bloom as the same model does outside the buffer; with the setting off, no change; without a pack, no change; a framebuffer with no PBR content: no extra cost; two framebuffer forms of the same size at once, each with its own emission.

## 8. FP0 findings (read from the Iris 1.8.8 classes; the in-game test is pending)

**Read from the bytecode of Iris (`PBRTextureManager`, `TextureTracker`, `PBRTextureHolder`):**

1. **The holder is cached by the GL id of the albedo.** `getOrLoadHolder(id)` asks `TextureTracker` for the `AbstractTexture` tracked under that id; if there is one and a loader is registered for its **exact class** (`getLoader(texture.getClass())`), it runs the loader and caches the holder. With no tracked texture the holder is the default one. So the buffer of a framebuffer form only needs `TextureTracker.trackTexture(id, wrapper)` and a loader for the wrapper's class, which is what `IrisUtils` does for the textures of BBS.
2. **The textures of the holder are bound by their own `getGlId()` when the pack draws**, which is why `IrisTextureWrapper` can point at a texture that changes. A wrapper whose `getGlId()` returns the **current** material buffer works with a holder that is created once.
3. **`onDeleteTexture(id)` closes the textures of the holder** (`AbstractTexture#close` then `clearGlId`). A wrapper that never owns a GL id (it overrides `getGlId`) is not harmed; a texture it does own would be deleted. The pooled buffers are deleted by `FramebufferPool` without telling Iris: the holder of a deleted id stays, and a new texture that gets the same GL id would inherit it (**new risk R7**, to close in FP1: untrack the texture when the buffer is deleted).
4. **The loader gets no information about the draw**: it runs once per id. Anything that changes per frame (which material buffer belongs to which color buffer) has to live in the wrapper, not in the loader.

**From the code of BBS:** the contents are drawn by `BBSRendering#renderOffscreen`, which turns the world flags off and goes through `IrisUtils#renderOffscreen`, so they are drawn with the programs of BBS (`model.fsh`) and not with the pack. That is the place for a material mode: `model.fsh` has one sampler (`Sampler0`) and one `discard` on the alpha of the albedo, so the flag needs a second sampler for the `_s` and keeps that `discard` on the albedo (P-FP3).

**The throwaway test (deleted when FP0 was closed, see section 9):** `FramebufferPbrSpike` (`utils/iris`) and one hook in `FramebufferFormRenderer#renderFramebuffer`. With `-Dbbs.fbpbr.spike=true` and a shader pack, the color texture of every framebuffer form gets a wrapper whose specular texture is constant (the alpha is the emission, `-Dbbs.fbpbr.alpha=N`, 0 to 254, default 200). The log `BBS/FbPbrSpike` says whether the holder took it.

**Pass criteria for FP0:** (1) the log line says `holder specular is the spike texture = true`; (2) the quad blooms under Complementary (a more or less glowing framebuffer form, depending on the alpha); (3) two framebuffer forms of different size at once both bloom; (4) with the property off nothing changes. If (1) is true and (2) is not, the pack does not read the emission of the specular for that program and the plan changes (the additive overlay with `PackEmission` that the first answer proposed).

## 9. FP0 closed: what the game showed

Run on Complementary Reimagined (r5.9.3 and r5.8.1 are in `run/shaderpacks`), with LabPBR and with SEUS, a constant specular given to the color buffer of the framebuffer forms:

| Observation | Meaning |
|---|---|
| The log said the holder of every buffer had the spike texture, and in the draws inside the world (`isRenderingWorld=true`, program `entities_translucent`) the specular that Iris was about to bind was the spike texture | The mechanism works: a texture of BBS can be given a specular texture through the public loader. Iris only binds it when the pack uses PBR (`shouldBindPBR`) and it is rendering the world; the draws of the editor preview outside the world get the default |
| With red and green at 255 (smoothness and reflectance) the quad looked metallic | The pack **reads the specular** for this program: roughness and metalness work through the holder |
| With the alpha (LabPBR) or the blue (SEUS) at 254 the quad did not glow, in either mode | The emission of the specular is **not usable for this quad** in this pack, whatever the cause (a pack setting, the program, the translucent path). Complementary only reads it when its custom emission intensity is above 0, and the author did not find a setting that made it work |

**Decision:** emission goes by the additive redraw with `PackEmission` (FP1 and FP2), which the luminous paint and the outlines already use and which does not depend on how the pack reads the emission of a specular. The holder stays for roughness, metalness and normals (FP3 and FP4). **R7** is mostly closed by Iris itself (it drops the holder when a GL texture is deleted).

**Limits of this finding:** it is one pack (Complementary, two versions). Another pack that reads the emission from the specular for translucent entities could make the holder route work for emission too; that is a later optimization, not a need.

## 10. FP1 notes: the emission pass (compiled; not tested in game)

**What was built.**
- `FramebufferEmission` (`forms/renderers/emission`): the state of the pass. `run(draw)` turns on the `EmissionMode` uniform of the model program and the flag that every renderer reads; `bind(link)` is called by `TextureManager#bindTexture(Link, 0)` while the pass runs and puts the `_s` of the texture (found with `PbrLinks`, cached, a miss believed for 1 s) in the slot 4, or nothing when it has none. It also remembers whether any `_s` was met (`found()`), which decides if the pass is worth drawing.
- `model.fsh` / `model.json`: `Sampler4` and `EmissionMode`. In that mode the program writes the color of the albedo and, as alpha, the emission of the `_s` (the alpha of LabPBR; 255 means none); the transparent texels of the albedo are discarded as always.
- `ModelFormDrawPipeline#renderGeometry`: while the pass runs, a model form draws only its body (`renderEmission`: no blending, depth on) with the model program, and returns before the soft draw, the color effects, the outline, the glint and the equipment. `FormRenderer#render` leaves out `render3D` of every form that does not `drawsEmission()` (only the model form does), the group silhouette and the outline scope of the form, so nothing else is drawn into the buffer; a framebuffer form inside the pass draws nothing.
- `FramebufferFormRenderer`: after the color fill, when the setting is on, a shader pack draws the world and the quad is shaded (`wantsEmission`), the parts are drawn again into a buffer of the same size from a pool of its own (`FramebufferManager#getMaterialFramebuffers`); if no texture had an `_s` the buffer is released and the form is not probed again for 2 s (`emissionRetryAt`), so a form with no PBR pays one failed pass every 2 s and nothing else.
- `TexturedQuadPass#drawEmission`: the buffer drawn over the quad, added (`SRC_ALPHA, ONE`: the alpha of each texel is its emission), with the entity program of the pack and `PackEmission` at 1, no depth write, polygon offset toward the camera.
- The setting `framebuffer_emission` (modifiers, on by default) and its strings in the 22 languages; `PbrLinks` is the one place that builds the `_n` / `_s` links (the Iris loader uses it too).

**Limits (known).**
1. **LabPBR only.** The emission is the alpha of the `_s`; the blue of the SEUS format is not read.
2. **Models only.** Billboards, items, blocks, labels, luminous outlines and glows inside the buffer write nothing (FP2).
3. **Slot 4 and the bones with their own texture.** The slot is set when a texture is bound by link; a group that restores the texture of the form (`setShaderTexture(0, original)`) keeps the `_s` of the group drawn before it. Only a model whose bones have different textures and `_s` can show it.
4. **The overlay is drawn at once**, even if the first draw of the quad was queued (soft or after the frame); being additive and with no depth write it should look right, but the order against other soft forms is not guaranteed.
5. **The emission is not scaled by the strength**: the boost of the pack is fixed at 1 and the alpha of the texel only weights the blend.
6. **Not verified:** the GLSL is read by the game when it loads (a compile error shows in the log as a failed program); the look under Complementary and other packs; the cost with several framebuffer forms.

**To test in game (shader pack with LabPBR, a model with an `_s` whose alpha has emission):** the model inside a framebuffer form (as a body part and on its own) blooms where the `_s` says, in its own color; the same model outside the framebuffer looks alike; the setting off: no bloom and no extra cost; a model with no `_s`: nothing changes; two framebuffer forms of the same size; a framebuffer inside a framebuffer; the form at 50 % opacity; no shader pack: nothing changes.

## 11. FP2 notes: flat images in the emission pass (compiled; not tested in game)

**Done.** The billboard (and the video, which extends it) and the extruded image write their emission in the pass, like the model form: both bind the image by its link, so `TextureManager#bindTexture(Link)` puts its `_s` in the slot 4, and they draw with the program of the model in its emission mode.
- `BillboardFormRenderer#renderModel`: while the pass runs it calls `TexturedQuadPass#drawEmissionSource` (the quad of the image, no blending, depth on) instead of the usual `submit`; `drawsEmission()` is true.
- `ExtrudedFormRenderer#renderModel`: the same early branch (`renderEmission`: the geometry of the image through `ModelVAORenderer` with the model program).
- `FramebufferEmission#bind` returns whether the texture has an `_s`; an image with none draws nothing in the pass.

**Not done (left for FP2b, in this order of value):**
1. **Luminous paint, luminous outline and glow of what is inside the buffer** (emission 1, in their own color). They are drawn by passes of their own (`ModelSurfaceColorPass`, `OutlineGeometryRenderer`, `GlowRenderer`) that the emission pass cuts off; each needs a flat emission draw with the color and the intensity of the effect.
2. **Labels** (text has no `_s`; only its glow and outline matter, same as 1).
3. **Items, blocks and structures** (their textures are atlas sprites, whose PBR companions live in the atlas, not in a link of BBS): needs a way to find the `_s` of a sprite.
4. **The video** has no link (its frames are a texture of the player), so it never has an `_s`.

**To test in game (shader pack with LabPBR, a billboard or an extruded image with a `_s` that has emission):** inside a framebuffer form, the emissive texels of the image bloom; an image with no `_s` does nothing; the setting off: no bloom.

## 12. FP2b notes: luminous paint, glow and luminous outline of model forms (compiled; not tested in game)

**What was built.** After the body is written (the emission of its `_s`), `ModelFormDrawPipeline#renderEffectEmission` draws over it what the effects of the form emit, so a luminous effect blooms inside a framebuffer without any `_s`:
- **Luminous paint** (`Kind.LUMINOUS`): the body again in a flat color, `EmissionMode` 2 (`model.fsh`: the color of the vertices, which are not lit while a framebuffer form is filled), the alpha being the intensity of the paint.
- **Glow** (`Kind.GLOW`, positive only): the body again as the albedo times the tint of the glow, `EmissionMode` 3, the alpha being the intensity (capped at 1).
- **Luminous outline (Geometry):** the layers that are luminous or have a glow are redrawn with `OutlineGeometryRenderer#redraw` (`Redraw.PAINT`) with the model program in mode 2, as the outline goes through the effects without a pack; the alpha of each layer is its strength.
- `FramebufferEmission#mode(int)` switches the mode between the draws and `markFound()` tells the form that the pass has something to show (otherwise a form with no `_s` would drop its buffer).

**Limits.**
1. Only **model forms**. A luminous outline or glow on a billboard, an extruded image, a label, an item or a block inside the buffer is not written (it needs the same flat draw in the code of each family).
2. Only effects that **no mask and no limb restricts**; the ones with a mask are skipped (the emission pass has no spatial masks yet).
3. The strength is the **alpha of the blend** and the boost of the pack is fixed at 1, so the intensity above 1 of a glow (and the positive glow of an outline layer as a boost) does not make it brighter than 1.
4. The outline redraw may **blend** over what is already in the buffer (its own passes set the blend), so where an outline layer is translucent the color and the strength mix with the body emission under it instead of replacing it.
5. A **negative glow** (darkening) is ignored.
6. **Not verified in game**, in particular how the shells of the outline behave with the model program in mode 2.

**To test in game (shader pack, no PBR needed):** a model form inside a framebuffer form with a luminous Paint (no mask), a Glow, and a luminous Outline (Geometry), each alone: it blooms under the pack as it does outside the buffer, in its own color; with the setting off nothing blooms; a plain model with none of those: no extra pass after the first probe.
