# What depends on concrete patches of shader packs

The features of the mod that work only where a shader program is recognized (by structure, by name, or by the version of Iris), and fall back when it is not. Each has a fallback that keeps the form drawing without the feature. Kept apart from the outline blueprint (`outline-geometry-all-forms-blueprint.md`) so it can be found and grown on its own: add a row when a feature gets a patch of a pack program.

**Tested packs:** Complementary Shaders (Reimagined / Unbound) 5.8.1, the one of the author; Complementary Reimagined 5.9.3 (with the saved option `RP_MODE=2`); and **Euphoria Patches 1.9.3 over Complementary 5.8.1** (see its section below). Other packs are untested unless a row says so.

**How to check a pack against these patches.** Every program the mod patches is reported in the log, one line per program, by `PackPatchReport` (logger `BBS/PackPatch`, called from the mixins `ColorMaskTransformMixin` and `SolarTransformMixin`): the name of the program and which patches landed in it (emission boost, color effects, late order, body mask, material intensities, celestial rotation, glint mask). The same line for two packs, program by program, shows what one has that the other does not. A patch that did not land does not appear in its line; the adapters that fail on purpose also log a warning (`unavailable`).

| Feature | Patch | Where | Fallback when not recognized |
|---|---|---|---|
| Color masks, tint, paint, grade of the color modifiers on the entity | the albedo, the position and the POM resampling of the entity program (`entities_*`) | `IrisColorMaskAdapter`, `ColorMaskShaderTransformer` | the effects are drawn as passes of the mod, or left out under a pack |
| **Order of the effects on the outline (section 211 and 212 of the outline blueprint; the uniform `bbsFxLate`)** | in the same entity program, the effects also run **after** the multiplication by the color of the vertices while `bbsFxLate` is on: the pair `color = fx(sample); color *= glColor;` (Complementary writes it as two statements) becomes `color = bbsFxLate != 0 ? sample : fx(sample); color *= glColor; if (bbsFxLate != 0) { color = fx(color); }`, and an initializer that holds the sample inside a larger expression becomes `bbsFxLate != 0 ? fx(whole) : whole with the sample patched` | `ColorMaskShaderTransformer#lateVertexColor` and the branch of `transform`; the outline sets the uniform in `OutlineMobEffects#open` | the effects on the sample alone: on the outline (white texture, color in the vertices) a Paint, an Add, a Replace or a Grade give other colors than without a pack |
| Color effects on the text of a label | the text program (`text`) | `ColorMaskShaderTransformer#transformText` | the emission alone (`emissionOnly`), no masks |
| Pack emission boost (bloom of the outline, of the glows, of the luminous paints and of the **PBR emission of a framebuffer form**) | the single call `DoLighting(..., emission, ...)` of the entity program: the **variable `emission`, wherever it is among the parameters**, becomes `(emission + bbsEmission)`. It is the last parameter in Complementary and is followed by `purkinjeOverwrite, isLightSource, enderDragonDead` in Euphoria Patches | `PackEmission`, `PackEmissionAdapter.Complementary` | no boost: the glow is a redraw of the mod, and a pack of 8 bit gbuffers cuts a color past 1; the emission of a framebuffer form does not bloom |
| **Intensities of the materials of a form** (the normal and the specular maps scaled per material) | the reads of the samplers `normals` and `specular` in the entity programs (`entities_*`) are wrapped by `bbsMaterialNormal(...)` and `bbsMaterialSpecular(...)`, driven by `bbsMaterialActive` and `bbsMaterialIntensity` | `MaterialShaderTransformer`, `MaterialUniformScope` | the intensities have no effect on the pack |
| **PBR of the contents of a framebuffer form** (emission of the `_s`, roughness, reflectance and normals through extra attachments of the buffer; blueprint `framebuffer-pbr-blueprint.md`) | no patch of the pack program: the color texture of the buffer is given a specular and a normal companion through the public PBR loader of Iris (`FramebufferSpecularTexture`), and the program of the model of the mod writes the attachments. The emission bloom uses the emission boost above. It **depends on the setting of the pack**: roughness, reflectance and normals are read only where the pack reads custom materials (Complementary: the resource pack support in LabPBR or SEUS, `RP_MODE` 2 or 3; with its default, the integrated PBR (`RP_MODE` 1), the entity program ignores the `_s` and the `_n` of every entity) | `FramebufferEmission`, `FramebufferSpecularTexture`, `IrisUtils#trackFramebufferSpecular` | the pack gets the default specular and normal textures of Iris: no PBR from the inside of the buffer |
| Body mask of the outline under a pack (the silhouette of the **whole group** of a form and its body parts, see the section below) | a sampler of the silhouette in the entity program (`bbsBodyMask`, `bbsUseMask`) | `PackBodyMask`, `OutlineBodyMask`, `OutlineGroupShells#premask`, `OutlineGeometryPaint#groupMask` | the outline is not hidden by the mask (the shells of the cubic forms and of the mobs are then hidden by depth only; the flat shells too) |
| Scene depth after the frame (No shading, post-composite draws, the depth prepass of the soft billboards) | the depth texture of the pack, copied back | `PostCompositeDepth`, `IrisDepthBridge` | the draws go without a depth test (the setting `postCompositeDepth` turns it off) |
| **Mask by alpha of the glint of a pack (sections 134 to 140 of the outline blueprint, GM0 to GM4 done; setting `glintAlphaMaskWithPack`, on by default; BOBJ models are phase OB5 of part C)** | the program `glint` (one in Complementary 5.8.1) | `GlintAlphaMaskAdapter` in `iris/`, `GlintAlphaMask` | the glint of the pack with no mask: on a model with flat bones or a mob it leaks over the cut-out texels |

## Programs seen in Complementary 5.8.1 (GM0)

To fill from the log `BBS/GlintMask` (temporary logger in `IrisColorMaskAdapter#patch`): the name and the stages of every program Iris hands over, and the declarations of the glint ones.

| Program | Stages | Inputs / outputs of interest |
|---|---|---|
| `glint` (the only program with that name; the others are the standard set of Iris) | VERTEX, FRAGMENT (no geometry or tessellation) | See the reading below. |

**The glint program of Complementary 5.8.1, as Iris hands it over (GM0 done; the temporary logger was removed).**
- Vertex inputs: `iris_Position` and `iris_UV0` only. Uniforms: `iris_TextureMat`, `iris_ModelViewMat`, `iris_ProjMat`, `iris_GlintAlpha`, `iris_ColorModulator`, fog, and the settings and samplers of the pack.
- Vertex `main`: `iris_FogFragCoord = 0.0f; gl_Position = ftransform(); texCoord = (iris_TextureMat * vec4(iris_UV0, 0.0f, 1.0f)).xy; glColor = vec4(iris_ColorModulator.rgb, iris_ColorModulator.a * iris_GlintAlpha);`
- Fragment `main`: `vec4 color = texture(tex, texCoord); color *= glColor; color.rgb *= glColor.a; iris_FragData0 = color; if (!(iris_FragData0.a > iris_currentAlphaTest)) { discard; }`. One output, `tex` is the glint image.
- So the program is as small as the vanilla one: no light, no normal, no overlay, no mask by alpha. The only coordinate of the model it receives is `iris_UV0`.

**Reading for the mask.** The texel of the model texture is `iris_UV0` before `iris_TextureMat` (the UV mapping, and the cubic models under a pack, which only mirror the matrix). The patch is textual and short: in the vertex shader `out vec2 bbsTexel;` and `bbsTexel = iris_UV0;` after the `texCoord` line; in the fragment shader `in vec2 bbsTexel; uniform sampler2D bbsMask; uniform int bbsMaskOn;` and, first in `main`, `if (bbsMaskOn != 0 && texture(bbsMask, bbsTexel).a < 0.1) discard;`. In the Form mapping of a mob (and BOBJ) the mod rewrites UV0 as a coordinate of the form, so the texel is not there: no mask in that case.

## The silhouette of the body in the glint program (section 168 of the outline blueprint)

`GlintAlphaMaskAdapter#fragment` also declares `uniform sampler2D bbsBodyMask; uniform int bbsUseMask;` in the fragment shader of the `glint` program and puts `if (bbsUseMask != 0 && texelFetch(bbsBodyMask, ivec2(gl_FragCoord.xy), 0).a > 0.01) { discard; }` after the line that makes `bbsCoord`: the same uniforms and the same test that `ColorMaskShaderTransformer` gives the entity programs, so `PackBodyMask` sets them for either. Off (0) it does nothing. Used by the glint over the outline of a translucent form, whose hidden faces have no glint.

## The order of the effects on the outline (sections 211 and 212 of the outline blueprint)

Without a pack the program of the outline (and the model program of BBS) computes `color = base * vertexColor * ColorModulator` and then `color = bbsApplyColorMask(color)`: the effects act on the color of the outline. The patch of the entity programs of a pack puts the effect on the **texture sample**, before the program multiplies by the color of the vertices; for the body of a form (texture with the colors, vertices with the light) that is the same order as the model program of BBS and it stays so (`bbsFxLate` is 0). For the outline, whose texture is white (or the silhouette of the atlas) and whose color is the color of the vertices, it made the effect act on white, and the color was multiplied afterwards: a Paint gave `paint * color`, an Add `(1 + tint) * color`, a Replace `tint * color`, a Grade nothing; only Multiply was the same. `bbsFxLate` is declared in the patched fragment shader and set to 1 by `OutlineMobEffects#open` for the length of the layers of the outline.

**What the patch needs of the pack program:** the sample of the albedo (`color` or `albedo`) and, either the multiplication by the color of the vertices as the next statement (`color *= X;`: Complementary 5.8.1) or the sample inside the initializer of the albedo. A program with neither keeps the effect on the sample (the outline then differs from the one without a pack for those effects). The shaders must be reloaded (F3+R) for a change of the patch to take effect.

## The silhouette of a group of forms under a pack (outline body parts, section 6 of `outline-body-parts-union-blueprint.md`)

What a pack changes in the making and in the use of the silhouette that the outlines of a form and its body parts are cut by (found with a probe of the mask, since removed; checked with Complementary 5.8.1):

| What | With a pack | What is done |
|---|---|---|
| The **picking draw** of a mob or of a billboard / framebuffer form, which makes the silhouette of the group | it does **not** reach the mask (the mob: coverage 0.73 % against 2.09 % without a pack; the billboard: only the player was in the mask) | the form contributes its own faces: the mob collects its cuboids (`OutlineMobShells#beginMask`, `FormRenderingContext#maskPass`) and draws them flat (`OutlineMobMask#drawInto`); a flat form draws its image, cut by its texels (`OutlineFlatPass#drawIntoMask`, when `picking && OutlineBodyMask.drawing()`) |
| The picking draw of a model form (cubic, BOBJ) | reaches the mask | none |
| The picking draw of an **item**, a **block** or a **structure** | expected not to reach it either (the same cause; seen in a picture: rings over blocks and chests) | the hull or the sprite is drawn flat by `OutlineRecordedHulls#drawIntoMask`, and the cuboids of a chest or a built-in item are collected by `OutlineMobShells#beginMask` |
| The **colors** of the shells of every family | the entity program of the pack discards where the mask is set (`PackBodyMask`; `OutlineLayerPaint`, the mob shells, and, for the flat shells, `OutlineGeometryPaint#groupMask`, which also gives it to a program that is not the own one of the outline) | an unpatched program: no hiding |
| The **depth** of the shells | the cubic forms write it in a pass of their own after the body (`shellDepth`); if that pass is not given the mask, the depth of a hidden ring **rejects what is drawn after it** (a body part behind it shows as a band of sky) | the depth pass takes the mask with a pack too; the other families write the depth in their color pass, which discards what is hidden |

What this needs of the pack program is only the discard at the start of `main` (`ColorMaskShaderTransformer`); a pack that is not patched hides by depth only. Not measured yet with a pack: items, blocks, structures, labels and extruded forms as body parts.

## Euphoria Patches 1.9.3 over Complementary 5.8.1

The pack `Outdated ComplementaryReimagined_r5.8.1 + EP_1.9.3_IRLights_2` was compared with the patches above by reading its programs and by the log of `PackPatchReport` (a world loaded with the pack; no `unavailable` warning appeared).

| What | In Euphoria Patches | State |
|---|---|---|
| The call `DoLighting` of the entity program (emission boost) | `DoLighting(color, shadowMult, playerPos, viewPos, lViewPos, geoNormal, normalM, 0.5, worldGeoNormal, lmCoordM, noSmoothLighting, noDirectionalShading, noVanillaAO, true, 0, smoothnessG, highlightMult, emission, purkinjeOverwrite, isLightSource, enderDragonDead)`: **`emission` is not the last parameter** | **was broken**; fixed: the adapter finds `emission` among all the parameters (`PackEmissionAdapter#emissionOf`) |
| Entity programs, patches that landed | in `entities_translucent`, `entities_solid`, `entities_solid_diffuse`, `entities_solid_bright`, `entities_cutout`, `entities_cutout_diffuse` and `entities_alpha`: emission boost, color effects (surfaces and paint), late order, body mask and material intensities. In `entities_eyes` and `entities_eyes_trans`: color effects, late order and body mask (no emission boost, no material intensities: those programs have no `DoLighting` call or no `normals` / `specular` reads) | works by the log; not checked in game one effect at a time |
| Text program | emission boost, color effects, late order, body mask | lands |
| Glint program | body mask, glint mask, glint form mapping | lands |
| Celestial rotation | lands in the sky, terrain, shadow and weather programs (the log lists them) | lands; not checked in game |
| Pattern `color = texture(...); color *= glColor;` of the entity program (late order) | the same two statements as in 5.8.1 (`gbuffers_entities.glsl`) | as in 5.8.1 |
| Reads of `normals` and `specular` (material intensities) | in `customMaterials.glsl`, `texture2D(normals, ...)` and `texture2D(specular, ...)` | as in 5.8.1 |
| Resource pack support | the saved options of the pack do not set `RP_MODE`: the default is 1 (integrated PBR) | roughness, reflectance and normals of the PBR of a framebuffer form have no effect until it is set to LabPBR or SEUS (the emission works either way) |

**Not checked yet:** the same log with plain Complementary 5.8.1, to compare line by line (the programs that Euphoria Patches changes would show as a difference); the effect of each patch in game (color masks, the order of the effects on the outline, the body mask of the groups, the glint mask) under this pack.
