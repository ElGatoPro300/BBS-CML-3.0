# Framebuffer form: PBR for what is drawn inside (emission first) — blueprint

> **Status:** **Blueprint; the design changed after the spike of section 11.** FP0 ✅ (closed). FP1 (the second-pass emission, section 10) is committed but **superseded**: it is replaced by FP1m to FP3m below, which fill the buffer once with a second attachment. FP2 and FP2b (other forms, luminous effects in the second-pass design) were implemented and **reverted** (commits `6f5e62f52`, `f037dc90c` and their reverts). FP1m ✅ (compiled, not tested in game), FP2m ✅ (tested in game with a generated _s, section 13), FP3m ✅ (tested in game; section 14), FP4 ✅ (tested in game, section 15) (holder: roughness, metalness), FP5 ✅ (implemented; no visible effect could be verified, kept in the code, section 16) (normals), FP6 ✅ (compiled; test in game pending, section 17); the families other than the model form are done: FP7 (section 18), FP9a (section 19), FP9b (section 20) and FP9c (section 21); FP8 is not planned. **The series is closed.** Not covered and without a plan: particles, the block entities (chests, signs, banners), the luminous outline and the label inside the buffer. One phase per request; each phase is marked ✅ here when it lands.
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
| P-FP1 | ~~A second pooled buffer, apart from the color one~~ **Superseded (section 11):** the emission goes to a **second color attachment of the same pooled buffer**, written by the program of the model in the same fill; no second pass and no second pool.
| P-FP2 | **Skip the pass when nothing needs it**: no shader pack, PBR off in the pack, or none of the parts inside has an `_s` texture. | The cost is a second draw of the contents; a form without PBR must pay nothing. |
| P-FP3 | **Alpha test from the albedo, data from the `_s`.** The material draw reads the albedo only to discard the transparent texels and writes the `_s` texel as it is (no blending: the alpha is data). One flag in the model shader of BBS, not a new program. | The alpha of the `_s` is emission, so it cannot also be the coverage. |
| P-FP4 | **A setting** (modifiers/rendering section), on by default, to turn the material pass off. | A safety valve and the way to compare. Strings in all 22 languages. |
| P-FP5 | **Models first.** Only the model forms (cubes, BOBJ) inside the framebuffer write a material at first; the rest write the default (no emission). | They are the forms that have `_s` textures today. |
| P-FP6 | **The intensities of the materials of the form** (`materials.normal()`, `materials.specular()`) apply in the material pass too. | The same look as outside the framebuffer. |

## 5. Phases (the plan after the spike of section 11)

**FP0 ✅ — Spike of the specular route (closed, section 9).** Iris binds a specular texture given to the buffer and the pack reads it for roughness and metalness, but the emission of that specular did not show in Complementary. So the emission goes by the additive overlay with `PackEmission`; the holder stays for roughness, metalness and normals.

**FP1 — Second-pass emission: superseded.** Committed (`5f91863cd`, section 10): a second fill of the contents into a second pooled buffer, with branches in `FormRenderer`, `ModelFormRenderer` and `ModelFormDrawPipeline` and an `EmissionMode` in `model.fsh`. Judged too invasive for the other forms and replaced by FP1m. Its code was removed in FP1m; what is kept: the overlay (`TexturedQuadPass#drawEmission`), the setting `framebuffer_emission` with its strings and `PbrLinks`. The hook of `TextureManager#bindTexture(Link)` that found the `_s` was removed too and comes back in FP2m.

**FP2 and FP2b — reverted.** Emission for billboards and extruded images, and for luminous paint, glow and outline of model forms, in the second-pass design (sections 11 and 12 of the previous version of this file, in the history). They are not needed in the new design, where the other families are untouched.

**FP1m ✅ (compiled; not tested in game; section 12) — The second attachment, with no second pass.** `MrtEmissionSpike` becomes a real class: the second color attachment is owned by the pooled buffer (created with it, deleted with it); `glDrawBuffers(0, 1)` only during the fill; the **mask of the second attachment is opened only around each draw of the program of the model** (`ModelVAORenderer#render` and `#renderRange`, `BOBJModelVAO`) and closed after it and right after the clear (a mask left open lets every other program leave undefined values in it); every touch of a framebuffer saves and restores the draw **and** the read binding. The overlay draws that attachment over the quad. Removed: the second pool, `FramebufferEmission`'s active branches in `FormRenderer`, `ModelFormRenderer`, `ModelFormDrawPipeline`, the `EmissionMode` and the `Sampler4` of `model.fsh` that the second pass needed. The strength written is still constant in this phase (the emission of the `_s` comes in FP2m), so the phase is checked with a model with no PBR: it blooms as a whole, the other forms inside do not.

**FP2m ✅ (tested in game; section 13) — The `_s` in the program of the model.** The `_s` of the texture being bound goes to a sampler of the model program (the hook of `TextureManager#bindTexture(Link)`; a texture with no `_s` binds nothing); the alpha of the `_s` (LabPBR, 255 meaning none) is the strength written in the second attachment, the color being the albedo. A model with no `_s` writes 0, so it does not bloom and the buffer can be skipped when nothing in the form has an `_s` (the skip rules of P-FP2). Needs textures with an `_s` to test.

**FP3m ✅ (tested in game; section 14) — The luminous effects.** Luminous paint and glow derived from the uniforms the model program already receives for its color effects, written in the second attachment so they bloom inside the buffer without an `_s`. The luminous outline (Geometry) uses its own program and is a later step.

**FP4 ✅ (tested in game; section 15) — The holder: roughness and metalness.** `FramebufferPbrTexture` (the wrapper of the color buffer whose specular texture is a third attachment, the red and green of the `_s` of each part), registered in `IrisUtils#setup`; Iris drops the holder when the GL texture is deleted. Alpha and blue stay 0 so the pack does not also read an emission from them. The intensities of the materials of the form apply (P-FP6).

**FP5 ✅ (implemented; not verified visually; section 16) — Normals.** A further attachment with the normal map, through the same holder. The view of the buffer is orthographic and fixed, so its view space is the local space of the quad; the normal of each pixel is written in it and encoded as LabPBR expects. Needs the tangent frame of each face in the shader.

**FP6 ✅ (compiled; section 17) — Closure.** Performance, the lifetime in deferred draws (R1), the limits written down, the strings reviewed in every language, a test with a second pack (R2), and the models drawn through the immediate path of the model program (no VAO) that the mask window does not cover yet.

## 5b. Coverage by family of forms (what the plan does and does not give)

The design of section 11 writes the emission (and later the specular) from **the program of the model**, so only what is drawn with that program is covered. Everything else leaves the second attachment clean (checked in game with the spike), which means **no emission, no PBR**, not a wrong one.

| Family | Inside a framebuffer form | Phase | Notes |
|---|---|---|---|
| **Model form** (cubes, BOBJ) | **Covered** | FP1m to FP5 | Emission from the `_s` (FP2m), luminous paint and glow (FP3m), roughness and metalness (FP4), normals (FP5). Models drawn through the immediate path of the model program (no VAO) are not covered until FP6. |
| **Billboard** (and video) | **Covered** when the image has an `_s` or `_n` (FP7 ✅, section 18; the video never has one) | FP7 ✅ | They bind the image by its link and have an `_s`, so it is feasible: draw the quad with the model program in the fill, or give the program they use the same second output. The video has no link, so never an `_s`. |
| **Extruded image** | **Covered** when the image has an `_s` or `_n` (FP7 ✅, section 18) | FP7 ✅ | It already draws through `ModelVAORenderer`, with another program; it could draw with the model program during the fill. |
| **Label** | Not covered | FP8: **not planned** | Text has no texture of its own, so there is no PBR to pass on; only its glow and its outline could bloom, which is not worth a phase. |
| **Luminous outline (Geometry)** of any form | Not covered | FP8: **not planned** | Own program (`OutlineGeometryRenderer`). FP8 never meant reading `_s` textures in the outline: it was only the flat emission of its luminous layers and glow (as FP3m does for the paint and the glow of a model form), which has little use on its own. |
| **Item, block** | **Covered** when the atlas has PBR in the resource packs (FP9a ✅, section 19) | FP9a ✅ |
| **Structure** (the baked blocks) | **Covered** when the atlas has PBR in the resource packs (FP9b ✅, section 20; its block entities are not) | FP9b ✅ | Own hooks (`StructureFormRenderer`), not `VanillaMeshPass`. |
| **Item, block, structure (old row)** | see above | FP9 (old row) | Atlas sprites: the `_s` of a sprite lives in the atlas, not in a link of BBS, and the vanilla programs that draw them would need a second output. |
| **Mob and vanilla entities** | **Covered** when the texture of the entity has an `_s` or `_n` in the resource packs (FP9c ✅, section 21; not when the mob is translucent) | FP9c ✅ | Vanilla render layers with vanilla programs; the hardest family (patch or replace programs). |
| **Particles** | Not covered | Not planned | |

**Outside a framebuffer form** the PBR of a form is Iris's work, not this plan's: BBS registers a PBR loader and tracks its textures by link (`IrisTextureWrapper`, `IrisUtils#trackTexture`), so the forms with a texture of a link already get their `_n` and `_s` in the world.

**Order of value and feasibility if the series goes on after FP6:** FP7 (billboard, extruded), and FP9 only if the author wants it, since it means patching vanilla programs. **FP8 is not planned** (decision of the author: labels have no texture of their own and the glow of a Geometry outline has little sense by itself). Out of the plan too, but the one piece of FP8's area that would have a use: an **outline in texture mode that writes the `_s` of the texture of its form** inside the buffer (the outline program would open the mask of the attachments and read the `_s`; medium difficulty, little foreseen use). Outside a framebuffer form this already works: the outline in texture mode binds the texture of the form by link, which Iris tracks, and the pack applies its `_n` and `_s`. Each is one phase per request, with its own in-game test, and none changes what FP1m to FP6 build.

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

## 11. The chosen design: one fill with a second attachment (the spike passed)

**Why.** The emission pass of FP1 (and FP2 / FP2b, reverted) redraws the contents a second time and needs a branch in every family of forms. The alternative fills the buffer once with two color attachments and lets the program of the model write the second one, so the families that do not use that program are untouched.

**Spike (throwaway, `MrtEmissionSpike`, `-Dbbs.mrt.spike=true`).** The pooled buffer gets a second attachment (`Framebuffer#attach` and `#attachments` already support it), `glDrawBuffers(0, 1)` during the fill, `layout(location = 1)` in `model.fsh` (with `GL_ARB_explicit_attrib_location`) writing the albedo with a fixed alpha, and the color mask of the second attachment closed except while a draw uses the program of the model (`glColorMaski` in `ModelVAORenderer#setupUniforms`), because a program that does not write an output leaves it undefined. The second attachment was then drawn over the quad with the additive overlay of FP1.

**Result in game (Complementary, no PBR textures):** the framebuffer is complete, the shader compiles, and **the model inside the framebuffer form blooms as a whole**. So the path works: second attachment, write by the model program, overlay with the boost of the pack.

**Not yet verified:** (1) that forms drawn with other programs inside the same buffer (a billboard, a label) leave the second attachment clean; (2) that the normal color of the buffer is unchanged; (3) models drawn without the VAO path (the mask is only opened in `setupUniforms`); (4) the real emission: the spike writes a constant, a real version needs the `_s` of each texture in a sampler (the hook of `TextureManager#bindTexture(Link)` of FP1 serves) and the alpha of the `_s` as strength.

**If it goes on, what changes against FP1:** no second pass, no second pool, no `FramebufferEmission.active()` branches in `FormRenderer` and the renderers; what stays is the sampler for the `_s`, the mask control per program, and the overlay. The luminous effects would have to be derived from the uniforms of the effects of the program itself (to study).

**Update: the spike passed (all forms tried, Complementary, no PBR textures).** With the mask of the second attachment closed after every draw of the model program (`MrtEmissionSpike#afterDraw` in `ModelVAORenderer#render` and `#renderRange`, and in `BOBJModelVAO`) and closed again right after the clear, **only the model forms glow**; billboards, blocks, structures, mobs, particles, extruded, labels and items leave the attachment clean, the UIs are drawn whole and the buffer without shaders is unchanged.

Two mistakes of the spike that the real version must not repeat:
1. **A mask left open leaks.** The first version opened the second attachment when the model program set its uniforms and closed it only at the next model draw, so any form drawn in between with another program (immediate buffers, vanilla programs) left undefined values in it and glowed. The window must be opened and closed around each draw of the program of the model.
2. **Bindings.** Attaching the second texture and setting the draw buffers bound the buffer as draw and read framebuffer; restoring only one (or restoring after the fill had recorded them) left the main framebuffer wrongly bound and parts of the UIs disappeared with shaders. Every touch of a framebuffer saves and restores both bindings.

**The phases that implement it are FP1m to FP3m in section 5.**

**Open points:** models drawn through the immediate path of the model program (not the VAO) do not open the mask; the luminous outline (Geometry) uses its own program and is not covered; the model program is shared by everything BBS draws, so any change in `model.fsh` must stay inert outside the fill (the second output is written but masked).

## 12. FP1m notes: the second attachment (compiled; not tested in game)

**What changed against FP1.** The code of the second pass was removed (the files of the forms are back to what they were before FP1: `FormRenderer`, `ModelFormRenderer`, `ModelFormDrawPipeline`, `TextureManager`, `FramebufferManager`) and `FramebufferEmission` was rewritten as the real class of the second attachment; `MrtEmissionSpike` is gone.
- `FramebufferEmission`: `begin(framebuffer)` gives the pooled buffer its second attachment (once) and draws to both during the fill; `end` goes back to one attachment, opens the mask again and puts the strength at 0; `onProgram` opens the mask only for the program of the model and `afterDraw` closes it (called in `ModelVAORenderer#render`, `#renderRange` and `BOBJModelVAO`, and first thing in the fill after the clear); every touch of a framebuffer saves and restores the draw **and** the read binding. `wants(context)` is the condition: the setting is on, a shader pack draws the world, not picking or UI, and a strength above 0.
- `model.fsh` / `model.json`: the output `emissionColor` (`layout(location = 1)`, the extension `GL_ARB_explicit_attrib_location`) with the color of the albedo and the uniform `EmissionStrength` as alpha.
- `FramebufferFormRenderer`: `shading` is computed before the fill; when `emissive` the fill is bracketed by `begin` / `end` and the quad is followed by the overlay (`TexturedQuadPass#drawEmission`) of the second attachment.
- `FramebufferPool#getBytes` counts every color attachment.

**The strength is a test value in this phase.** The strength every model writes is 0 unless `-Dbbs.fbemission.strength=0.8` is given (FP2m replaces it with the emission of the `_s`). With the default the buffer has no second attachment, the overlay is not drawn and nothing changes (the shader writes the output, which is masked or has no buffer).

**Risks.** R8: `model.fsh` now needs `GL_ARB_explicit_attrib_location`; a driver without it would fail to compile the program every BBS form uses (it is core since GL 3.3). R9: a draw of the model program into a framebuffer with more draw buffers than one (a pack's) would write `emissionColor` into its second buffer; none was seen, the world draws with the programs of the pack.

**To test in game:** with `-Dbbs.fbemission.strength=0.8` and a shader pack, as the spike: only the model forms inside a framebuffer form bloom, the other forms and the UIs are as always, the buffer without shaders is unchanged; **without the property** nothing changes anywhere, with or without shaders.

## 13. FP2m notes: the emission of the `_s` (tested in game)

**What was built.**
- `model.json` / `model.fsh`: `Sampler4` (the specular texture of the albedo). The program writes `emissionColor = (albedo.rgb, emission * EmissionStrength)` where `emission` is the alpha of the `_s` (LabPBR: 255 means none, so it writes 0). `EmissionStrength` is now a plain scale, 1 during the fill.
- `TextureManager#bindTexture(Link, 0)`: while a framebuffer form is filled it calls `FramebufferEmission#note(link, texture)`, which looks the `_s` up (`PbrLinks`, cached, a miss believed for 1 s) and keeps it **by the GL id of the albedo**.
- `FramebufferEmission#onProgram` (before each draw, called by `ModelVAORenderer#setupUniforms`): puts in the slot 4 the `_s` of the albedo that is bound **now** (or none). Looking it up at the draw, not when the texture is bound, makes a group that restores the texture of the form (`setShaderTexture(0, original)`) find its own `_s`; this closes limit 3 of the old FP1.
- `FramebufferFormRenderer`: the quad draws the overlay only when the fill met some `_s` (`FramebufferEmission#found`); when it did not, the form goes on without the second attachment for 2 s (`emissionRetryAt`), so a form with no PBR pays one probe fill every 2 s and nothing else. The test strength of FP1m is gone.

**Limits.**
1. **LabPBR only** (the alpha); the blue of the SEUS format is not read.
2. A texture bound **without a link** (a raw id) has no `_s` found.
3. An extruded image binds its texture by link inside the fill, so it also marks the fill as having an `_s` although it writes nothing (it does not use the model program): harmless, it only keeps the second attachment on.
4. The emission is the alpha of the blend; the boost of the pack is fixed at 1.

**To test without PBR textures:** a generated specular texture was written next to the skin of the steve model, `run/config/bbs/assets/models/player/steve/El_Redstoniano skin 2025_s.png` (git-ignored): emission 200 on the head (base layer), none elsewhere. A model form that uses that skin, inside a framebuffer form, with a shader pack: only the head blooms. A model with another skin: nothing blooms. Without a shader pack or with the setting off: nothing changes. **Result in game (Complementary):** only the head of a model with that skin blooms inside a framebuffer form; models with another skin do not; the UIs are right. The generated file is **kept** as the test texture for the next phases (it is in `run/`, which is git-ignored).

## 14. FP3m notes: luminous paint and glow (tested in game)

**Finding.** The color effects do not go through the model program: a glow and a luminous paint are redraws of the form with the program `surface_emission`, whose fragment already computes what the effect adds (`bbsApplyColorMask(albedo) * vertexColor`, masks and fog included). So no uniform has to be re-derived: the same value is written in the second attachment.

**What was built.**
- `surface_emission.fsh`: the output `emissionColor` (`layout(location = 1)`) with that value clamped, premultiplied by its alpha. The darkening variant shares the fragment but its program is never opened for the second attachment.
- `model.fsh`: the second attachment now holds the color **premultiplied** by the emission (`color.rgb * e`, `e`), and the overlay blends with `ONE, ONE` (the same result as the straight color with `SRC_ALPHA, ONE` that FP1m to FP2m used, up to the gamma of the pack at low emission).
- `FramebufferEmission#onProgram`: the mask of the second attachment is open for the model program **and** for `getSurfaceEmission(false)`; right before each draw the blend of that attachment alone is set (`glDisablei` for the body, which replaces: the depth keeps the nearest; `glEnablei` with the over operator `ONE, ONE_MINUS_SRC_ALPHA` for an effect), so a luminous paint or a glow composes over the emission of the `_s`. A draw with the effect program also marks the fill as having something to show, so a form with a luminous paint and no `_s` blooms.

**Limits.**
1. The per-attachment blend needs **OpenGL 4.0** (`glBlendFuncSeparatei`); without it the global blend of the pass applies to the second attachment too, which is less exact (a translucent paint over a bright `_s` mixes the colors). R10.
2. The strength is the alpha of the effect (its intensity times its mask, clamped to 1): an intensity above 1 of a glow does not bloom more than 1.
3. A negative glow (darkening) writes nothing. The luminous outline (Geometry) has its own program and is not covered (a later step).
4. Only effects drawn with the program `surface_emission` through the VAO path (`ModelVAORenderer`, `BOBJModelVAO`) are covered.

**To test in game (shader pack, no PBR needed):** a model form inside a framebuffer form with a luminous Paint, then with a Glow: it blooms in the color of the effect; with a mask (e.g. a region) only inside it; on the steve model with the generated `_s`, paint plus `_s`: the head blooms and the paint blooms over it; without the effect nothing changes; the UIs and the buffer without shaders as always.

**Result in game (Complementary):** paint luminoso, glow, masks and the composition with the `_s` work. A **negative glow made the model transparent** inside the framebuffer: a color effect must change the color of the form and never its coverage, and the alpha of the buffer is the transparency of the quad; the factors a pass sets on the way to its program lowered it. Fixed: while a framebuffer form is filled (`FramebufferEmission#enterFill` / `#exitFill`), a draw with the program of the effects or of the darkening closes the alpha channel of the first attachment (`glColorMaski(0, ...)`) and `afterDraw` opens it again, whether or not the second attachment is used.

## 15. FP4 notes: roughness and metalness through the holder (tested in game)

**What was built.**
- A **third attachment** of the pooled buffer, written by the model program: `model.fsh` writes `specularColor = (specular.r, specular.g, 0, 0)` from the same `Sampler4` of FP2m, so the smoothness and the reflectance of the `_s` reach the buffer while the **blue (porosity) and the alpha (emission) stay 0**: the pack must not read an emission from here (the emission goes by the second attachment). Only the model program opens its mask (`glColorMaski(2, ...)`) and its blend is off (`glDisablei`): the channels are data, the nearest surface replaces what is there.
- `FramebufferSpecularTexture` (`utils/iris`), registered in `IrisUtils#setup` with its loader: a texture with no file whose **specular texture is the third attachment** while `valid`, and the default specular texture of Iris when it is not. `IrisUtils#trackFramebufferSpecular` tracks it by the GL id of the color texture when the attachments are created (once per pooled buffer); Iris drops the holder when that texture is deleted.
- `FramebufferEmission#publish`, called from `FramebufferFormRenderer` after each fill: `valid` is true only when the fill had the attachments and met some `_s`; a fill that left them out (a form with no PBR between probes) gives the pack the default specular texture, not an old picture. The normal texture of the holder is the default one (FP5).
- The quad needs nothing else: the pack binds the specular of the color texture when it draws the quad in the world (FP0 showed that Iris binds it and the pack reads it).

**Limits.**
1. **The intensities of the materials of the form** (`MaterialDrawSettings`, P-FP6) are not applied to this specular (they only exist in the programs of the pack).
2. The third attachment is **one more texture per pooled buffer** (memory, counted by `FramebufferPool`), created with the second one.
3. The soft or after-the-frame draws of the quad replay later, when `valid` may have changed (the flag is per buffer, not per draw).
4. A pack that reads the specular differently from Complementary may show other results; only Complementary was seen.

**Test texture.** The generated `_s` of the steve skin now also has the **torso (base layer) at smoothness 255 and reflectance 235** (a mirror-like metal; 235 is a predefined metal in LabPBR and 0.92 of metalness in SEUS; it was 255 at first), the head keeping its emission 200.

**To test in game (shader pack with LabPBR, the steve model with that skin inside a framebuffer form):** the torso looks metallic and reflective (as it did with the constant of the spike of FP0), the head still blooms, the rest as always; a model with another skin looks the same as before; the UIs and the buffer without shaders unchanged.

**Result in game (Complementary):** the torso of the generated `_s` looks metallic, the head still blooms, the rest and the UIs as always.

## 16. FP5 notes: normals through the holder (compiled; not tested in game)

**What was built.**
- A **fourth attachment**, written by the model program with the normal in the **tangent space of the quad** that shows the buffer. The view of the buffer is orthographic and fixed, so its view space is the local space of the quad: x to the right, y up, z to the viewer. `model.vsh` passes the normal of the vertex in that space (`bbsFillNormal`); `model.fsh` builds the frame of the surface from the derivatives of the position and of the UV (the cotangent frame; the bitangent is negated because the texture has v going down and the LabPBR map is green up), decodes the `_n` of the albedo (`Sampler5`, only when a `_n` is bound: `HasNormal`), takes the map to view space and writes it in the LabPBR format: x and y in red and green, the ambient occlusion and the height of the map in blue and alpha. Without a `_n` it writes the default normal (0.5, 0.5, 1, 1), so nothing changes for a model with no normal map.
- The `_n` of each texture is looked up like the `_s` (`companionOf`, `PbrLinks.NORMAL`, cached; a hit marks the fill as having something to show) and bound **right before each draw** by the albedo bound then (`NORMAL_BY_ALBEDO`, slot 5). `startFill` (first thing in the fill) clears the fourth attachment to the default normal, because the clear of the scope leaves 0, which reads as a normal leaning to the corner under every pixel that no model writes (other forms, the background).
- `FramebufferSpecularTexture` gets a normal texture too: the attachment while `valid`, the default of Iris otherwise.

**The orientation is the risk.** The mapping assumes that the tangent frame the pack builds for the quad is x right, y up, z to the viewer. If the lighting of a normal map looks inverted, `-Dbbs.fbnormal.flip=x`, `y` or `xy` flips the signs of the written normal without recompiling; the right value then becomes the default in code.

**Limits.** (1) The `_n` is read only in the model program (the same as the rest); (2) a model with a `_n` now also writes the **geometry normal of its faces** in the quad, so a 3D model inside is lit with the orientation of each face, which a model with no `_n` is not (it stays flat as before); (3) a fourth texture per pooled buffer (memory); (4) the height and the ambient occlusion are passed through, not recomputed; (5) only Complementary was seen.

**Test texture.** A generated `_n` next to the steve skin (`El_Redstoniano skin 2025_n.png`, git-ignored): default everywhere and the **torso (base layer) leaning to +x**.

**To test in game (shader pack with LabPBR, the steve model with that skin inside a framebuffer form, with the sun or another light well to one side):** the torso is lit as a surface leaning to the right (lighter or darker than the head depending on where the light comes from), and moving the light or turning the form changes it; if the light seems to come from the wrong side try `-Dbbs.fbnormal.flip=x` (and `y`). The torso metal and the head emission still work; another skin looks as before.

**Result in game (Complementary):** with the generated `_n` (the torso leaning to +x) **no visible change could be seen**, with or without `-Dbbs.fbnormal.flip`. The author accepts it as a technical limitation: the code stays in place (it compiles, the shader loads, nothing else is affected) in case someone sees a difference with real normal maps; it is **not verified** that the normal reaches the pack as intended.

## 17. FP6 notes: closure (compiled; test in game pending)

**Done.**
- **The intensities of the materials of the form** (P-FP6) now reach the buffer: `model.fsh` declares `bbsMaterialActive` and `bbsMaterialIntensity`, which `MaterialUniformScope` already sets around each group of a model, and scales the specular (red and green) and the normal (x and y towards 0.5) with them.
- **The setting `framebuffer_emission`** keeps its key (it is saved in the config) but its label and its comment now say what it does as a whole (emission, roughness, reflectance, normals, luminous paint and glow), in the 22 languages. The translations were written by meaning and have not been read by native speakers; the least certain are Urdu, Persian, Hebrew, Arabic, Thai and Vietnamese.
- A small allocation less per fill (`DEFAULT_NORMAL`).

**Cost (what a framebuffer form pays under a shader pack).** A form with nothing PBR inside pays one probe fill every 2 s with the four attachments (the extra attachments are written only by the model program, whose mask opens around its draws) and nothing else; a form with an `_s`, an `_n`, a luminous paint or a glow fills with four attachments every frame, and draws the emission overlay (one more quad). Memory: three extra textures of the size of the buffer per pooled buffer, counted by `FramebufferPool`. Without a shader pack or with the setting off: nothing.

**Limits, all of them.**
1. **Only the model forms** (cubes and BOBJ, through the VAO path of the model program) write PBR in a framebuffer form. Billboard, video, extruded image, label, item, block, structure, mob and particles write none (they leave the attachments clean: no emission, default specular and normal). Proposed, not planned: FP7 to FP9 of section 5b.
2. **Models drawn through the immediate path** of the model program (no VAO) do not open the mask and write no PBR; the tests used the VAO path.
3. ~~**LabPBR only**~~ **Closed (FP19, section 24):** the emission is the alpha of the `_s` in LabPBR and the blue in SEUS, chosen by the format of the active pack.
4. **The luminous outline (Geometry)** inside the buffer is not covered; neither a negative glow (it darkens, it emits nothing).
5. **Normals are not verified visually** (section 16).
6. **R1, deferred draws.** The `valid` flag of the holder and the attachments belong to the pooled buffer, not to a draw; a quad drawn later from a queue (soft form, after the frame) may find the buffer reused or the flag changed. Not seen in the tests; it is a risk, not a measured fault.
7. **OpenGL 4.0** is needed for the per-attachment blend of the luminous paint over an emissive texture (R10); without it the effect still works with the global blend, less exactly.
8. **`model.fsh` needs `GL_ARB_explicit_attrib_location`** (R8) and writes four outputs; a draw of the model program into a framebuffer with more draw buffers than one would write them (R9; not seen).
9. **Only Complementary Reimagined** was seen. Another pack that reads the specular or the normal differently may give other results. **The setting of the pack matters:** with `ComplementaryReimagined_r5.8.1_entity_fix`, whose saved options leave the resource pack support at its default (`RP_MODE` 1, integrated PBR), the torso did **not** turn metallic while the emission (which goes by the overlay and the boost, not by the specular) worked: with `IPBR` defined the entity program of the pack ignores the custom `_s` (`gbuffers_entities.glsl` reads `GetCustomMaterials` only in the branch where `IPBR` is not defined, that is `RP_MODE` 2 or 3). The tests that worked used `ComplementaryReimagined_r5.9.3_IRLights`, saved with `RP_MODE=2`. So the roughness and reflectance of the buffer (and the normals) need the pack to be set to read custom materials (LabPBR or SEUS); with the default of that pack they have no effect, as for any other entity.

**To test in game (shader pack; everything of the series once more, since the shader changed):** the generated skin of the steve model inside a framebuffer form: the head blooms, the torso is metallic; a luminous paint and a glow bloom; a negative glow darkens without making the model transparent; models with another skin, other forms inside, the UIs and the buffer without shaders as always; with the setting off nothing blooms or shines. **Second pack:** repeat it with `ComplementaryReimagined_r5.8.1_entity_fix` and `ComplementaryReimagined_r5.9.3_IRLights` (both are in `run/shaderpacks`).

**Euphoria Patches (1.9.3, over Complementary r5.8.1).** `PackEmissionAdapter.Complementary` required `emission` to be the **last** parameter of `DoLighting`; Euphoria Patches adds parameters after it (`purkinjeOverwrite, isLightSource, enderDragonDead`), so the emission boost (`bbsEmission`) was not injected and nothing that depends on it (the overlay of the framebuffer, the luminous outlines, the luminous paint and the glow) bloomed under that pack. The adapter now looks for the variable `emission` among all the parameters of the single `DoLighting` call, wherever it is. Detection is by the structure of the program, never by the name or the version of the pack. The other adapters (color masks, materials) were not checked against Euphoria Patches.

## 18. FP7 notes: billboards and extruded images (compiled; not tested in game)

**What was built.** A billboard (and the video that extends it, which never has a link) or an extruded image whose texture has an `_s` or an `_n` is drawn **with the program of the model** while a framebuffer form is filled with its attachments (`FramebufferEmission#hasCompanions` decides, so the images with no PBR keep the program they always had and look exactly as before):
- `BillboardFormRenderer#render3D` and `ExtrudedFormRenderer#render3D` swap the program for `BBSPrograms::getModel` (the billboard also the vertex format of the entity); the billboard tells `FramebufferEmission#note(link, texture)` which image it is drawing (it binds it by id, not by link) and `TexturedQuadPass#drawQuad` opens the mask of the attachments around the draw of the quad (`onProgram`, `afterDraw`), since its quad goes through `BufferRenderer` and not through `ModelVAORenderer`.
- The extruded image binds its texture by link and draws through `ModelVAORenderer`, so with the model program the hooks that models use already apply.
- Everything else of FP1m to FP6 is reused: the emission of the `_s`, the roughness and the reflectance, the normal, the intensities of the materials, the setting.

**Limits.** (1) The program of the model replaces the one of the form in those frames: with the Unlit flag of the fill the result should look the same as the plain program, but it is not measured; (2) the color effects of those forms (their luminous paint and glow) are not written in the attachments (the effect redraws of a flat form go through other draws of `TexturedQuadPass`); (3) the video has no `_s`; (4) not seen in game.

**To test in game (shader pack with LabPBR or SEUS):** a billboard form whose texture is the steve skin of the generated `_s` and `_n` (`models/player/steve/El_Redstoniano skin 2025.png`), inside a framebuffer form: the head of the image blooms and its torso is metallic, like the model form; the same with an extruded image; a billboard with another texture looks exactly as before; the model form of the earlier tests, the UIs and the buffer without shaders as always.

**Normals off by default (after FP7).** A flicker (z-fighting between the two faces of the quad of a framebuffer form) appeared wherever roughness or reflectance showed. The quad is drawn on both faces at the same depth; the pack lights each face with its own frame of the normal map, mirrored on the back one, so with a normal attachment the two faces were lit differently. The holder now gives the pack the default normal texture unless `-Dbbs.fbnormal.enabled=true` (`FramebufferSpecularTexture`); the attachment is still written. Roughness, reflectance and emission are not affected. If the flicker is gone with the default and comes back with the property, the normals were its cause.

## 19. FP9 split and FP9a: blocks and items (compiled; not tested in game)

**What FP9 turned out to be.** The families have nothing in common but one thing: the **atlas of the game has a PBR companion that Iris builds** (a specular and a normal atlas with the layout of the albedo one, from the `_s` and `_n` of the sprites in the resource packs), reachable by `PBRTextureManager#getOrLoadHolder(atlasId)` (`PBRAtlasTexture`). So the `_s` of a block or an item can be found; what is missing is a program that writes the attachments, and the vanilla layers use vanilla programs. The mod already draws vanilla meshes with its model program in one case (`SoftDrawMode.NOSHADING` in `VanillaMeshPass#drawLayers`), which is the way in. Split:
- **FP9a ✅ (this section): blocks and items**, which go through `VanillaMeshPass#drawLayers`.
- **FP9b (proposed): structures**, which have their own hooks and a baked mesh.
- **FP9c (proposed, the hardest): mobs and entities of the game**: layers of vanilla with entity textures; each layer would have to be drawn with the program of the model, and the textures are not an atlas.

**FP9a.** In the layer hook of `VanillaMeshPass#drawLayers`, while a framebuffer form is filled and no effect has chosen a program, if the atlas bound now has PBR (`FramebufferEmission#claimAtlas`, which asks `IrisUtils#atlasCompanions` and keeps the ids by albedo id, marking the fill as having something to show) the layer is drawn with `BBSPrograms::getModel`, prepared as a mesh program (`prepareMeshProgram`: lit by the normal, the normals of the vertices already turned) with the mask of the attachments open around it (`onProgram`, and `afterDraw` when the mesh is done). The roughness, reflectance and emission of the atlas then reach the buffer like those of a model. **Without PBR in the atlas nothing changes**: the layers keep their vanilla program.

**Limits.** (1) The program of the model replaces the layer of the game in those draws (lit by the normal like the layers, but not measured against them); (2) only the layers drawn through `VanillaMeshPass` (blocks and items, not the block entities of a chest or a sign drawn by their own renderers, nor the structures); (3) an animated sprite follows the atlas Iris builds; (4) the normals are off by default (see above); (5) not seen in game.

**Test resource pack** (`run/resourcepacks/BBS_PBR_TEST`, git-ignored): `gold_block_s.png` (smoothness 255, reflectance 235, a mirror-like metal) and `glowstone_s.png` (emission 200 in the alpha). Enable it in Options > Resource Packs, reload the shaders (F3 + R), and put a **block form** of a gold block, and another of glowstone, and an **item form** of a gold block, inside a framebuffer form, with a shader pack in LabPBR or SEUS mode: the gold block looks metallic and reflective, the glowstone blooms, a block with no `_s` (stone) looks as before; without the resource pack nothing changes.

## 20. FP9b notes: structures (compiled; not tested in game)

**What was built.** The baked blocks of a structure form are drawn by `StructureFormRenderer#drawBlocks` with their own layer hooks, not by `VanillaMeshPass`. While a framebuffer form is filled and no effect or pack pass has chosen a program, a hook is put on the layers: if the atlas bound by the layer has PBR (`FramebufferEmission#claimAtlas`, the same lookup as FP9a), the layer is drawn with the program of the model, prepared as a mesh program (`prepareMeshProgram`), with **`NoDiffuse` on** (the vertices of the baked mesh carry the shade of their faces already, as when an effect draws the structure: the lightmap stays and the diffuse is not applied a second time; `FramebufferEmission#setNoDiffuse`) and with the mask of the attachments open around the draw (`onProgram`, `afterDraw` after the mesh, and `NoDiffuse` back to 0). Without PBR in the atlas nothing changes.

**Limits.** (1) The block entities of a structure (chests, signs, banners) are drawn by `StructureBlockEntities` and are not covered; (2) the program of the model replaces the layer of the game, lit by the vertices and the lightmap as the effects do (not measured against the plain draw); (3) not seen in game.

**To test in game:** the resource pack `BBS_PBR_TEST` active and the shaders reloaded; a **structure form** that contains gold blocks and glowstone, inside a framebuffer form, with a shader pack in LabPBR or SEUS: the gold looks metallic and reflective, the glowstone blooms, the other blocks (stone, dirt) as before; the same structure with no resource pack looks as always.

## 21. FP9c notes: mobs and entities of the game (compiled; not tested in game)

**What was built.** A mob form draws the entity through the layers of vanilla with a hook on each layer (`MobEffectDraw#setupLayerHijack`). While a framebuffer form is filled, if no effect chose a program and the mob is not translucent, the hook asks `FramebufferEmission#claimTexture` about the texture bound by the layer: the texture of the mob that the form overrides (a texture of the mod, whose `_s` and `_n` the mod finds by its link) or the texture of the entity of the game, whose `_s` and `_n` **Iris keeps** (`IrisUtils#atlasCompanions`, now for any texture: what Iris gives a texture with no PBR is a single color texture, so a holder with something else has PBR). With PBR, the layer is drawn with the program of the model prepared as a mesh program (`prepareMeshProgram`) with the mask of the attachments open around it (`onProgram`; `afterDraw` once the mesh is drawn). Without PBR the layers keep their vanilla program. `claimAtlas` was renamed `claimTexture` (blocks, items and structures use it too).

**Limits.** (1) A **translucent** mob (tinted with an alpha) keeps the vanilla program; (2) the layers of the mob that draw other textures (armor, eyes, glint) go through the same hook, each with its own check; (3) the program of the model replaces the vanilla one, lit by the normal and the lightmap of the vertices (not measured against the plain draw); (4) a mob with no resource pack PBR looks exactly as before; (5) not seen in game.

**Test.** `BBS_PBR_TEST` also has `assets/minecraft/textures/entity/creeper/creeper_s.png`: the head with emission 200, the body (the part under the head) smoothness 255 and reflectance 235. With the pack active and the shaders reloaded (F3 + R), a **mob form of a creeper** inside a framebuffer form, in LabPBR or SEUS mode: the head blooms and the body looks metallic; another mob (a zombie) as before; without the resource pack nothing changes.

**Result in game (Complementary 5.9.3 and Euphoria Patches):** blocks, items, structures and a creeper inside a framebuffer form show the emission and the metallic reflection of the test resource pack; without PBR in the atlas or the texture nothing changes. **The blueprint is closed.**

## 15. FP10: no limit of 1 on the bloom of a glow

**Finding.** Outside a framebuffer form a glow of intensity above 1 is drawn with its color multiplied by the intensity into the HDR targets of the pack, so it blooms more. Inside, the second attachment was 8 bits and `surface_emission.fsh` clamped the color to 1, so the bloom stopped at 1.

**What was built.** The second attachment (only that one; the third and the fourth are data) is created as `RGBA_F16`, and `surface_emission.fsh` writes the color without the upper clamp of 1 (only the limit of the half-float, 65504). The strength (alpha) stays at most 1: it is the coverage, and the color premultiplied by it carries the brightness. The emission of a `_s` is at most 1 by its format (LabPBR 254), so it does not change.

**What had to follow (found in game, FP10 and after).** The half-float attachment alone was not enough: every kind of form that draws a color effect inside the buffer has to reach the attachment through the program of BBS. Rules for any form that is added or fixed:

1. **Inside a filled buffer the pack draws nothing.** `VanillaFormColorPass.usesPack()` is false while `FramebufferEmission.filling()`, so the glows and luminous paints of any form (mob, model, flat quad) take the native path with the programs of BBS (`surface_emission`, `surface_darkening`). The program of the pack (`rendertype_entity_translucent` and others) writes only the first attachment: a glow drawn with it paints the color and never blooms (seen in the log: fills with emission on and zero lit pixels).
2. **Every draw of an effect program must call `FramebufferEmission#onProgram` right before it, and `afterDraw` after it.** Draws that go through `ModelVAORenderer` already do; the vertex-consumer draws of a mob (`MobEffectDraw`, the layer hijack) and the quads (`TexturedQuadPass`) did not. `onProgram` opens the second attachment (only when the fill has it) and closes the alpha of the first one (`protectAlpha`).
3. **Call them with or without a second attachment.** `protectAlpha` is what keeps a negative glow (blend `ZERO, ONE_MINUS_SRC_ALPHA`) from lowering the alpha of the buffer, and the buffer is filled without a pack too, where there is no second attachment. Guarding the calls with `filling()` (true only with emission) left the negative glow emptying the buffer without shaders. And `afterDraw` has to run after each effect pass, or the alpha stays closed and the forms drawn next vanish.
4. **A render layer of vanilla sets its own blend when it starts** (the mob draws through layers): the blend of the darkening of a negative glow has to be set again in the hijack, after the layer started (`MobEffectDraw`).
5. **One pass, the whole brightness in the program.** The additive passes of `FlatQuadGlow` do not add up in the second attachment (its blend is "over" with premultiplied colors: a second pass replaces the first). A flat quad filled into the buffer draws its glow once, with the color scaled by the factor and the factor as the `ColorModulator` of the program (`TexturedQuadPass#drawQuad`).
6. **The strength (alpha) stays at most 1 and the brightness goes in the color premultiplied by it.** The emission of a `_s` is at most 1 by its format (LabPBR 254), so it is unchanged.

**Covered with these rules (tested in game, Complementary):** model forms (with and without `_s`), mob forms, billboards. **To review the same way:** extruded images (they share `TexturedQuadPass`), labels, blocks, items, structures, particles.

**Limits.** The overlay (`TexturedQuadPass#drawEmission`) still draws once with the boost of the pack at 1: if a pack saturates the emission it reads from a quad, a glow far above 1 may not bloom proportionally (not seen with Complementary).

**To test in game (shader pack):** a model form inside a framebuffer form with a Glow of intensity 1, 3 and 10: the bloom grows with the intensity; a luminous paint and the `_s` of the steve skin look as before; without a pack nothing changes.

## 16. Translucent forms inside a framebuffer form (partial, documented limit)

**What was built.** The soft transparency gate used to queue a translucent form for the frame of the world, outside the buffer: inside a framebuffer form it came out behind everything (a mob) or, drawn live, wrote depth as an opaque one and hid what was behind it (a structure). Now, while a framebuffer form fills its buffer, `SoftDrawGate#canDefer` answers true and the draws go to a queue of that buffer alone: `SoftDrawQueue#hold` sets aside what the world had queued, and when the buffer is filled `SoftFlushScheduler#flushNested` draws the translucent forms back to front into it, then `restore` gives the queue back. `canDeferPostComposite` is false there (nothing waits for the frame of the pack). With this the translucent mobs and structures order as in the world.

**Known limits (not solved).**
1. **A very low opacity makes the opaque form behind it look almost transparent** where both overlap. A measurement of the alpha of the buffer showed that the queue of the buffer does not change it (the same before and after the flush); the low alpha comes from draws made live, a translucent `ModelForm` at least. The blend of the game replaces the alpha (`ONE, ZERO`), and an attempt to make it accumulate (a mixin on `GlStateManager#_blendFuncSeparate`) had no visible effect and was removed. A scene with one opaque and one translucent form is the way to measure which draw lowers it.
2. **A translucent form with a glow loses its bloom** (seen with shaders). Not investigated: the draws of the queue go through `SoftEntryRunner`, which sets its own blend, depth and color state, and the emission of the second attachment has not been checked there.
3. The translucent mob drawn live (without the queue) had its faces inverted (only the back ones); with the queue it is not seen, but the cause was not found.
4. The cover of the emission under a translucent layer (`FramebufferEmission#coverOpacity`) takes the opacity of the whole form, not of each pixel.

## 17. Normals on again by default

By decision of the author the normal attachment is given to the pack again (`FramebufferSpecularTexture`; the option to turn them off and the test property of the orientation were removed, so the game never depends on a JVM argument), although it is still not verified that it has a visible effect. The risk is the one of section 14: the flicker (z-fighting between the two faces of the quad) wherever roughness or reflectance show. The flicker was fixed by drawing the quad with face culling when the buffer carries PBR (`FramebufferFormRenderer`), and the normals were confirmed to work in game.

## 18. Outline layers that vary over the model emit in their own colors

The luminous base of an outline layer used to be written in the second attachment as one flat color through a redraw with `surface_emission`; the overlay adds that attachment over the buffer, so for a layer with a gradient, the rainbow over the model or the sides of cubes (`OutlineGeometryPaint#varies`) it painted the whole outline with the first color (only with a shader pack: without one the buffer has no emission). Those layers no longer get that redraw. Instead the program of the outline writes the emission itself: `outline_geometry.fsh` has a second output, `emissionColor` (the final color times its alpha), written when the uniform `EmissionOut` is 1. `OutlineGeometryPaint#apply` sets it (and `FramebufferEmission#outlineEmits`, which makes `onProgram` open the second attachment for the program of the outline with the "over" blend) for a luminous layer that varies, inside a filled buffer, and `emissionOff` puts it back when a run of layers ends. The outline then blooms in the colors of its gradient.

The same goes for the **positive glow** of a layer that varies: it is no longer the flat redraw (a bloom of one color) but part of the strength of the emission the layer writes with its own colors: `0.5 * (luminous + glow)`. The negative glow keeps its darkening redraw. The mobs and the labels have no gradient (they take the first color), so they keep the flat redraw.

**Known limit: the model forms.** The emission with the own colors of the layer works for the flat forms (billboards, extruded images; the program of the outline writes it through `OutlineGeometryPaint#apply`), but not for the shells of a model form (`OutlineLayerPaint`): there the bloom of a rainbow or gradient outline came out white in the overlay with a large glow, and several attempts (a lower or capped strength, a squared or saturated color, a cap of the brightest channel, a unit tint with a gain, the fog, the pack programs inside the buffer) did not change it, so they were reverted. The shells of a model form do not write that emission: a luminous outline with a gradient or the rainbow over the model keeps its colors inside a framebuffer form but does not bloom there. Measured: with the overlay off the colors were right (the white was the bloom), and the emission written by the model form had a high average in all its channels.

**Measured in game (last attempt).** The outline of a model form inside a buffer is drawn by the own program, in its first draw (no tint), both in the fills with emission and in the ones without (the buffer alternates); the emission read back from the buffer had the colors of the rainbow (no pixel near white) and the colors of the main attachment were right (the overlay off showed the rainbow); the white bloom of the model forms with "Degradado por el modelo" on (with it off it works) was not found in any pixel of the buffer, so its origin stays unknown. The shells of a model form therefore write no emission of their own inside a buffer, and the flat forms keep it.

## 19. FP14 ✅: the model forms emit in the colors of their outline (tested in game)

**The cause of the white bloom.** The flag of the emission of the outline (`FramebufferEmission#outlineEmits`) and the uniform `EmissionOut` of the program of the outline were set by each painted layer (`OutlineGeometryPaint#apply`) and never put back after the shells of a model form. The flat forms reset them at the end of their run (`OutlineImmediateLayers`), the model forms did not. After the color of the shells the body is drawn, and then the **depth pass of the shells** (`OutlineGeometryRenderer#drawDepth`, from `ModelFormMeshPass#renderShellDepth`) draws the same geometry with the same program in its plain mode (`Mode` 0: white, at full light). With the flag still on, `onProgram` opened the second attachment for that draw although its color mask was closed, and with `EmissionOut` still above 0 it wrote white times the strength exactly over the visible outline (depth test `LEQUAL` on the same geometry). The pass runs only for an opaque outline, which is likely why one readback of the buffer showed no white.

**What was built.**
1. `FramebufferEmission#onProgram` takes the program of the outline as an emitter only while the first attachment takes color (`colorOpen`): a draw that writes the depth alone never writes emission.
2. `OutlineLayerPaint#paintLayer` lets a layer painted by the own program write its emission again (the `emissionOff` before the draw is gone), turns it off for the draws that did not paint it (the depth pass, the plain draws, a layer with nothing visible), and turns it off after every draw (`finally`).
3. `OutlineGeometryPaint#emission` touches the flag only for the program of the outline that paints the buffer: the capture of a halo (`getOutlineGeometryCapture`) no longer leaves it on.
4. `OutlineGeometryRenderer#drawColor` turns it off when the shells are done, as a safety net.

**Limits.** (1) A model form with a color effect of its own (tint, paint, grade) draws its shells through the program of the effect (`Redraw.FIRST`, the colors in the vertices): a layer that varies writes no emission there and gets no flat redraw, so it does not bloom. (2) The Faces mode on the mesh of a BOBJ model takes the colors from the vertices (plain mode) and does not bloom either.

**Result in game:** a model form inside a framebuffer form with a luminous rainbow outline over the model blooms in the colors of the rainbow, as a billboard does. **To test again after changes (shader pack):** a model form inside a framebuffer form with a luminous geometry outline in the gradient mode, and another in the rainbow with "Gradient over the model" on and off, with and without a positive glow: the bloom has the colors of the outline (no white); the same on a billboard as before; a translucent outline; the outline without shaders and outside the buffer as always.

## 20. FP15 ✅: the outline of a model form with a color effect blooms in its colors (tested in game)

**The limit (1) of FP14.** A model form with a tint, a paint or a grade draws its shells in the first draw of the color pass (`Redraw.FIRST`) with the program of the model (`ColorShaders#base`), the colors of a gradient or of the rainbow over the model in the vertices or in the gradient texture (`OutlineGradientPaint.Vertices`). That program wrote only the emission of the `_s` (none on the white image of the shell), and a layer that varies gets no flat redraw of its luminous base, so it did not bloom.

**What was built.** `model.fsh` has a uniform `OutlineEmission` (0 by default): above 0 it writes its color after the vertex color and the color modulator, before the light, times its alpha and that strength, in the second attachment (premultiplied, the alpha as the coverage). `OutlineLayerPaint#paintLayer` sets it (`OutlineGeometryPaint#modelEmission`, with the strength of FP13: the luminous base plus the positive glow) only for the first draw of a luminous or glowing layer that varies, inside a filled buffer, with the program of the model, and puts it back after the draw. `FramebufferEmission#noteEmission` marks the fill as having something to show (the program of the model does not, by itself). The emission then follows the tint, the paint and the grade, since it is the color the layer is drawn with.

**Limits.** (1) The Faces mode on the mesh of a BOBJ model (limit 2 of FP14) is not covered.

**To test in game (shader pack):** a model form inside a framebuffer form with a luminous gradient outline, and another with the rainbow over the model, each with a tint, then a paint and then a grade on the form: the bloom has the colors of the outline as the effect changes them; the same forms with no effect as in FP14; with a shader pack off, as always.

## 21. FP16 ✅: the Faces mode on the mesh of a BOBJ model, and a review of the BOBJ and emoticon forms (tested in game)

**The limit (1) of FP15.** The hull of a BOBJ mesh (an emoticon, a skinned model) has no sides in its UV, so the Faces mode gives its vertices the color of their side and the own program of the outline draws them in its plain mode (`OutlineLayerPaint#paintLayer`, the branch of the faces). That branch never called `OutlineGeometryPaint#emission`, and the layer varies, so it got no flat redraw either: no bloom inside a framebuffer form.

**What was built.** In that branch, when the own program draws the layer (no pack, no effect), the layer asks for its emission (`OutlineGeometryPaint#emission`) and counts as painted by the own program, so the emission is kept for its draw and turned off after it (FP14). `outline_geometry.fsh` writes the color it draws, which in the plain mode is the color of the vertices: the bloom has the color of each side.

**Review of the BOBJ and emoticon forms (no change needed).** The hull of a BOBJ mesh is drawn by the same `ShellRenderer` and `OutlineLayerPaint` as the shells of cubes, through `ModelVAORenderer#renderRange` (`onProgram`, `afterDraw`); the body of the mesh and the armor of an emoticon (`EmoticonArmorVAO`, a `BOBJModelVAO`) go through `ModelVAORenderer#setupUniforms`, so they write and cover the emission as the cubes do. FP14 (the depth pass), FP15 (a tint, a paint or a grade: the Faces mode of a BOBJ with an effect is in the vertex colors that `model.fsh` writes with `OutlineEmission`) and the gradient and rainbow over the model apply to them unchanged.

**The bloom of the solid and rainbow modes stood out of an emoticon (found in game).** A layer of one color (the solid mode, the rainbow with no gradient over the model) blooms through the flat redraw of its luminous base and glow (`Redraw.GLOW`, `surface_emission`). That redraw cut the hull to the texels only by the silhouette of a texture of the game (`OutlineLayerPaint#glowSilhouette`); for the hull of a BOBJ mesh, which is the whole mesh pushed out and is not cut by its geometry, it bound the white image, so it painted the layers the image leaves empty (the invisible overlays of an emoticon) and their bloom stood out of the mesh. Only with shaders: the color pass discards those texels (`TextureAlpha`). Now the redraw of a hull with the transparency asked (`alphaMask`) binds the silhouette of the image of the layer (`OutlineSilhouette#of`), which `OutlineBobjHull.BoneImages` swaps for the silhouette of the texture of each bone; `surface_emission.fsh` discards where it is transparent. The capture of the halo uses the same silhouette.

**Limits.** (1) Translucent BOBJ forms drawn by the soft queue (`BobjSoftDraw`) keep the limits of section 16.

**To test in game (shader pack):** an emoticon and another BOBJ model inside a framebuffer form with a luminous outline in the Faces mode (each side another color), with and without a positive glow, and with a tint: the bloom has the color of each side; the same with the gradient and the rainbow over the model; without a shader pack as always.

## 22. FP17 ✅: the holder of the buffer is made again when its attachments are tracked (tested in game)

**Seen in game.** The metal (roughness and reflectance) of what a framebuffer form holds worked in one world and not in another, while the emission (which goes by the overlay, not by the holder) always worked. A probe showed two buffers whose color texture was tracked with `FramebufferSpecularTexture` and marked valid, but the specular texture Iris gave the pack for one of them was its default single color texture, not the `Specular` of the holder.

**Cause.** `PBRTextureManager` keeps the holder of a texture once it was asked for it. The quad of a buffer can be drawn before `FramebufferEmission#begin` tracks its attachments (a fill without them: the first frames, the probe after a fill that found nothing, a pooled buffer drawn by a form with no PBR, a GL id that an earlier texture had): Iris then made and kept the default holder for that id, and the tracker entry added later was never read.

**What was built.** `IrisUtils#trackFramebufferSpecular` drops the holder Iris keeps for the id (`PBRTextureManager#onDeleteTexture`, as `untrackTexture` does) right after tracking, so the next draw of the quad makes it again from `FramebufferSpecularTexture`.

**To test in game:** a model form and a billboard with the metal of the test `_s` inside framebuffer forms, entering several worlds and leaving them, with the shaders turned off and on: the metal shows every time.

## 23. FP18 ✅: models drawn on the CPU (OBJ parts, shape keys) and the PBR variants of the Material modifier (compiled; test in game pending)

**Reported.** A composite model (a cubic model with OBJ parts) inside a framebuffer form showed neither the emission nor the metal of its `_s`.

**Cause (limit 2 of FP6).** A cubic model is drawn through VAOs only when it has no shape keys and its config does not keep it on the CPU (`ModelInstance#setup`); the OBJ parts often bring shape keys (`CubicModelLoader#fillShapes`), and then the whole model, cubes included, is built on the CPU and drawn with `BufferRenderer#drawWithGlobalProgram` (`ModelInstance#render`, and `CubicTextureRenderer` for the textures of the materials). That draw never called `FramebufferEmission#onProgram` and `afterDraw`, so the attachments stayed closed and the model wrote no emission, roughness, reflectance or normal, nor did its luminous paints and glows (they redraw the model through the same path).

**What was built.**
1. `FramebufferEmission#drawCpuMesh` draws a mesh built on the CPU with the hooks of the fill around it, as `ModelVAORenderer` does for the VAOs; inside a fill it also gives the program of the model an identity `NormalMat` (the vertices carry their normals turned already, and the matrix the last VAO left would turn them again). `ModelInstance#render` and `CubicTextureRenderer#renderGroup` use it for their CPU draws. Outside a fill the hooks do nothing more than for the VAOs.
2. **PBR variants of the Material modifier.** With PBR values in a Material modifier, `FormPbrBinder#bindResolved` binds a variant of the texture by itself (not by its link), so `TextureManager#bindTexture(Link)` never told the fill about it and its PBR was not found. Inside a fill the binder now claims the variant (`FramebufferEmission#claimVariant`): its specular is the one Iris keeps for it (`IrisPbrConstWrapper`, made from the values of the modifier), and its normal the `_n` of the texture it was made from, only when that one has it. Not the normal Iris keeps for the variant: for a texture with no `_n` it is a wrapper of the default normal, which `IrisUtils#atlasCompanions` counts as a normal, and the model would write its geometric normal instead of the flat one of a texture with no `_n` (its lighting would change only by having a Material modifier).

**Limits.** (1) The `_n` of a variant is the one of the texture as it is, without the relief of the modifier that Iris applies to it in the world. (2) Not seen in game (the author has no composite model; a build goes to the user who reported it).

**To test in game (shader pack, LabPBR or SEUS mode):** a model with shape keys (or OBJ parts) whose texture has the test `_s`, inside a framebuffer form: the emission blooms and the metal shows, as for a model drawn with VAOs; a luminous paint and a glow on it bloom; a model with a Material modifier with PBR values inside a framebuffer form shows those values; the same models outside the buffer and without shaders as always.

## 24. FP19: the SEUS format (the emission in the blue of the `_s`) (compiled; test in game pending)

**Reported.** A user with a shader pack in SEUS mode saw no emission from the models of a framebuffer form: `model.fsh` read only the alpha of the `_s` (LabPBR).

**What was built.**
1. `PackPbrFormat#current` (`utils/iris`) tells the format the active pack reads: the option `RP_MODE` of the Complementary family (2 is seuspbr, any other value is LabPBR or has no resource pack PBR), and, for a pack without that option, a name that contains "seus". No pack, or one not recognized, gives LabPBR as before.
2. `FramebufferEmission#begin` sets the new uniform `SpecularSeus` of the model program (0 again at `end`). With it, `model.fsh` takes the emission from the blue (0 to 255, 0 meaning none) instead of the alpha (0 to 254, 255 meaning none).
3. Roughness and reflectance (red and green) needed no change: they are copied as they are and the pack reads them in its own format; blue and alpha of the third attachment stay 0.

**Limits.** (1) Only the options of the Complementary family (`RP_MODE` and, with the integrated PBR, `IPBR_EMISSIVE_MODE`; see "The format of the specular textures" in `shader-pack-patches.md`) and the name are recognized; for any other pack the setting `framebuffer_pbr_format_fallback` (Modifiers; LabPBR by default, or SEUS) says the format, in the 22 languages. A pack that has `RP_MODE` is never overridden by it. (2) A Material modifier variant carries the format of the modifier, not the one of the pack. (3) Not seen in game.

**To test in game:** the test pack with `RP_MODE=2` and a model whose `_s` has the emission in the blue: it blooms; with `RP_MODE=3` and a LabPBR `_s` as before.


## 25. FP20: the emission of the `_s` goes through the holder, computed by the pack (compiled; test in game pending)

**Reported.** A billboard with an `_s` glowed less inside a framebuffer form than outside it (Complementary r5.9.3, `RP_MODE=2`).

**Cause.** Outside the buffer the pack computes `emission = e * 0.03 * CUSTOM_EMISSION_INTENSITY` (`customEmission.glsl`; 3e with the default 100) and adds `pow2(emission)` to the light of the texel (`mainLighting.glsl`), about 9e². Inside the buffer the overlay (`TexturedQuadPass#drawEmission`) wrote `albedo * e` and the pack added it with `bbsEmission = 1`, which is `pow2(1)`: linear in `e`, with no intensity of the pack. At e = 0.78 that is about 0.8x of the albedo against 5.5x outside.

**What was built.** `model.fsh` writes the emission of the `_s` in the third attachment (the one the holder gives the pack as its specular texture), in the channel the pack reads: the blue in SEUS, the alpha in LabPBR (`SpecularSeus`); 0 means none in both. The second attachment no longer holds the emission of the `_s`, only the luminous paints, glows and outlines, so nothing is added twice. The pack then lights the quad with its own formula and its own intensity, for any pack that reads custom emission from the specular texture of an entity.

**Why FP0 may have failed (section 9).** The pack may have been in `RP_MODE` 1 (integrated PBR), which ignores the custom `_s` (limit 9 of section 17). Not verified.

**Limits.** (1) A pack that does not read the emission of the specular texture for the entity program, or has its custom emission intensity at 0, shows no emission of the `_s` inside the buffer (as it shows none outside). (2) The overlay is still drawn when only a `_s` was found (it holds nothing then). (3) Not seen in game.

**To test in game (Complementary with `RP_MODE=2` or 3):** the same billboard with the `_s` inside and outside a framebuffer form: the same brightness; changing "Custom Emission Intensity" changes both; luminous paint and glow inside the buffer as before; if the head no longer glows inside the buffer at all, the pack ignores the holder for emission and the overlay has to come back.

## 26. FP21: the images inside a framebuffer form are flat albedo under a pack (compiled; test in game pending)

**Reported.** A billboard inside a framebuffer form looked slightly darker than the same billboard outside it, with shaders, at night, with or without an `_s`.

**Cause.** The contents of the buffer are meant to be flat albedo: the pack lights the quad that shows the buffer, and `OffscreenScope` sets the light of the contents to `MAX_LIGHT_COORDINATE`. Two things lit them anyway: (1) a billboard or an extruded image with no `_s` or `_n` was drawn with the vanilla entity program, which applies the lightmap at (15,15) (the warm tint of the block light, dimmer at night) and the diffuse; (2) one with an `_s` went through the model program, but `TexturedQuadPass#drawQuad` set its `Unlit` to 0 for every draw, so it applied the same lightmap and diffuse. The image was lit twice: once by the buffer, once by the pack.

**What was built.** Under a pack (`inFill` and `isFramebufferContentUnlit`) a billboard and an extruded image always draw with the program of the model, and `drawQuad` sets `Unlit` to 1 for that program while a buffer is filled. `FramebufferEmission#hasCompanions` was removed (nothing used it any more). Without a pack nothing changes.

**To test in game (shader pack, at night and by day):** the same billboard inside and outside a framebuffer form, with and without `_s`: the same brightness; an extruded image the same; without a pack as always.
