# Framebuffer form: PBR for what is drawn inside (emission first) — blueprint

> **Status:** **Blueprint, nothing implemented.** FP0 ⬜, FP1 ⬜, FP2 ⬜, FP3 ⬜, FP4 ⬜, FP5 ⬜, FP6 ⬜. One phase per request; each phase is marked ✅ here when it lands.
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

## 5. Phases

**FP0 — Spike (read and prove, no feature).** (a) Give the buffer of a framebuffer form a wrapper and a constant specular texture with a known alpha, with a throwaway code path, and see whether Complementary blooms the quad. (b) Check that a holder created for a pooled texture id behaves when the buffer is reused (`PBRTextureManager#onDeleteTexture`). (c) Read how the model shader draws the parts offscreen (`OffscreenScope`, `BBSRendering#renderOffscreen`) to know where a material mode fits. **Output:** a yes/no and the notes in section 6 of this file. **Nothing of the spike stays in the code.**

**FP1 — The holder.** `FramebufferPbrTexture` (the wrapper of the color buffer, with the specular and normal textures that point at the material buffer) registered in `IrisUtils#setup`; tracking of the pooled buffer id; the lifetime of the pair (see risk R1). The setting (P-FP4) and its strings. Result: the quad has a specular texture, filled with the default.

**FP2 — Emission of model forms (the first visible result).** The material pass (P-FP1..P-FP3, P-FP6): the model parts are redrawn into the material buffer with their `_s`; the skip rules of P-FP2. The shader flag in `model.fsh` / `model.json`. Result: the emissive texels of a model inside a framebuffer bloom under Complementary.

**FP3 — The rest of the contents.** What is not a model form writes its emission too: luminous outline and luminous paint inside the buffer (emission 1, as outside), the glow of the color modifiers, labels, billboards, items and blocks with their own `_s` where they have one.

**FP4 — Roughness and metalness.** The red and green channels of the same buffer, checked and tuned (the intensity tracks of the materials, the default values per channel).

**FP5 — Normals.** A third buffer with the normal map. The view of the buffer is orthographic and fixed, so its view space is the local space of the quad: the normal of each pixel is written in it and encoded as LabPBR expects. Needs the tangent frame of each face in the material shader (derivatives of the UV).

**FP6 — Closure.** Performance (the cost of the second and third draw, the skip rules measured), the lifetime in deferred draws (R1), the documentation of limits, the strings reviewed in every language.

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
