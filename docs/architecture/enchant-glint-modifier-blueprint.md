# Enchant Glint modifier — blueprint

> **Status:** **Blueprint, signed off in conversation (decisions D-G1 to D-G14). G0 ✅ (read-only, section 10), G1 ✅ (domain, section 11), G2a ✅ (route, section 12), G2b ✅ (panel and setting, section 13), G2c ✅ (equipment, section 14), G3 ✅ and the fix of the first in-game test (section 15), G4 ✅ (own program and the form mapping, section 16), G5 ✅ (shader pack audit, section 17), G6 ✅ (Block, Item, Structure, section 18), G7 ✅ (flat forms, section 19), G8 ✅ (colour limits, section 20), G9 ✅ (research of mobs and label, section 21), G10 ✅ (Mob and Label, section 22), G11 ✅ (equipment of the Limb scope, section 23), G12 ✅ (closure, section 24). All phases are implemented; the in-game verification of the series is pending.** Phases **G0–G12**. One phase per request; every phase ends with a check and a verification list for the user. Mark each finished phase with ✅ here.
> Related: [color-modifiers-blueprint.md](color-modifiers-blueprint.md) (the closest render precedent: redraws, limb draws, per-family executors), [outline-modifier-blueprint.md](outline-modifier-blueprint.md) (per-limb table, composition), [procedural-poses-and-soft-armor-blueprint.md](procedural-poses-and-soft-armor-blueprint.md) (the only glint code today: `SoftArmorLayers`, `soft_armor_glint`), [how-to-modifier.md](how-to-modifier.md) (authoring contract), [modifier-effects-architecture-blueprint.md](modifier-effects-architecture-blueprint.md) (capabilities).

## 1. Problem

The enchantment glint exists in BBS only as part of vanilla armor, elytra and held items, and as the soft-armor variant (`SoftArmorLayers`). A form, a body part or a limb cannot be given a glint, with its speed, size, color or strength changed, or several glints stacked.

## 2. Idea

A modifier **Enchant Glint** (category Appearance, scopes **FORM** and **LIMB**, no Replay) that draws the glint layer **on top of the geometry** of the form or limb, the way vanilla draws it over an enchanted item: a base model, then one more pass of the same geometry with the glint texture. With the default values it must look **exactly** like the glint of an enchanted item.

It is **not** part of the colour family: no `ColorPassPlan`, no Color Mask targeting, no shader steps. It is its own small capability with its own table.

Spanish UI name: "Brillo de encantamiento". Id `bbs:enchant_glint`.

## 3. What exists today (read in the code, October 2026)

| Piece | Where | Note |
|---|---|---|
| Soft armor glint | `SoftArmorLayers#glint` / `#irisGlint`, `soft_armor_glint.vsh/fsh`, `ArmorGlintMesh`, `SoftArmorPolicy#glintFactor` | The only own glint. Without a pack: a BBS program that samples the armor texture as a mask, depth less-or-equal. With a pack: the vanilla armor glint program, whole cube, no mask. |
| Vanilla glint layers | `RenderLayer.getArmorEntityGlint`, `getEntityGlint`, `getGlint`, `getGlintTranslucent` | Registered in the pre-allocated buffers of `FormUtilsClient`. Texturing `ENTITY_GLINT_TEXTURING` (scale 0.16) or `GLINT_TEXTURING` (scale 8). |
| Redraw executors | `ModelSurfaceColorPass`, `ColorLimbDraw`, `VanillaFormColorPass`, flat-form renderers | The glow and luminous paint are redraws inside the pass of the form; the model is redrawn for a cubic or BOBJ limb with `restrictVisible` / a bone filter. |
| Walk and table | `ModifierStackWalk`, `OutlinePlayback`, `OutlineTable`, `LimbReach` | Same stacks, order and per-modifier tick; limb sets through `ModifierTargetWeights#resolve`. |
| Keyed link | `LinkKeyframeFactory`, `ColorMaskModifier#texture` (C10b) | A `ValueLink` that is animatable but not a variable. |
| Iris | `IrisArmorHooks`, `BBSRendering#isIrisShadersEnabled` | A pack replaces the vanilla glint program by its own. |

**Vanilla glint (1.21.1, verified in G0, section 10; the details below are the first sketch, the corrections are in section 10):** texture `enchanted_glint_item.png` (items, blocks) or `enchanted_glint_entity.png` (entities, armor), colour baked in the PNG; texture matrix = translation `(-f, g)` with `f = (ms * speed * 8 % 110000) / 110000` and `g = (ms * speed * 8 % 30000) / 30000`, rotation 10 degrees about Z, scale 8 (item layers) or 0.16 (entity and armor layers); the glint strength option goes in as the `GlintAlpha` uniform; blend `SRC_COLOR, ONE` (additive, colour squared); depth test equal, no depth write; not lit by the lightmap (fullbright); fog applies. `speed` and strength come from the accessibility options (defaults 0.5 and 0.75).

## 4. Decisions

| # | Decision |
|---|---|
| D-G1 | **Own capability, not the colour family.** A new type with an `IGlintModifier` capability and a `GlintTable`, collected by a `GlintPlayback` on `ModifierStackWalk`. Masks of the Color Mask do not apply to it. |
| D-G2 | **Scopes** FORM and LIMB. No Replay (nothing to bind). |
| D-G3 | **Two render paths.** *Without a shader pack:* the vanilla glint layer while every parameter has its vanilla value, and an own program (the `soft_armor_glint` precedent) when `darkness`, `blend` or the alpha mask need it. *With a shader pack:* always the vanilla glint layer, so the program is the pack's and the glint glows (or not) as an enchanted item does in that pack. The own program is never used with a pack. |
| D-G4 | **Defaults equal vanilla.** A new modifier draws the glint of an enchanted item: same texture, matrix, blend, depth and fullbright. The texture, scale and layer follow the **family of the form**: item layers (scale 8) on Block and Item forms, entity layers (scale 0.16) on models and the rest. |
| D-G5 | **Parameters** in section 5. `speed` and `intensity` are **multipliers** (default 1) over the accessibility options of the player while the setting `glint_follow_player_options` is on (default **on**). With it off they are absolute: vanilla defaults 0.5 and 0.75 times the parameter. |
| D-G6 | **Clock (`deterministic`).** An animatable boolean, **off by default**. Off: the glint uses the wall clock like vanilla and keeps moving with the timeline paused. On: it uses the tick of the modifier, so scrubbing and export are reproducible and a pause freezes it. Toggling mid-timeline can make the pattern jump (the two clocks have different phases); documented, not hidden. |
| D-G7 | **Stacking, no cap.** Several Glint modifiers on a form or limb each draw their own pass, in stack order, with their own texture, speed, colour. No limit by design: the user accepts the cost. The table keeps every contribution. |
| D-G8 | **Form-scope propagation (`geometry_only`).** A checkbox in the FORM scope, **on by default**: the glint covers only the limbs that have geometry (cubes, meshes). The limbs that only position items, armor or similar (no geometry) get none, so an enchanted armor does not receive a second glint. Off: it also propagates to those limbs. The equivalent option for the LIMB scope waits for the new bone-tree options of all modifiers (G11). |
| D-G9 | **Vanilla glint is the user's choice.** There is no "keep or replace vanilla glint" parameter. A user who does not want a double glint does not apply the modifier to an enchanted item or body part (or leaves `geometry_only` on). |
| D-G10 | **Soft forms.** Depth test less-or-equal instead of equal (the precedent of the soft armor), and the glint follows the opacity of the form with the cut-off of `SoftArmorPolicy` (`glintFactor`). |
| D-G11 | **Forms.** Models (cubic and BOBJ), Block, Item, Structure, Billboard, Extruded and Framebuffer. **Mobs** (FORM scope only) and **Label** come last, after a research phase that may find them infeasible (G9). **Trail** is out (not a solid form). Equipment and armor of a model are reached only through limbs without geometry (D-G8). |
| D-G12 | **Pack limits are shown.** `darkness` and `blend` are marked with a leading `*` and a tooltip "Only if the shader pack supports it" (22 languages). With a pack they have no effect (the pack decides emission and blend); `speed`, `scale`, `angle`, `color` and `intensity` go through the texture matrix and the colour modulator and may be ignored by a pack. Iris support stays limited to Complementary Reimagined r5.8.1, as in D-C12. |
| D-G13 | **Variables.** Every animatable parameter is a declared variable (contract item 12), except `texture` (a link), as in C10b. `blend`, `geometry_only` are not keyed. No rainbow parameter: a Variables rule on `color_r/g/b` already gives a hue cycle. |
| D-G14 | **Raise the colour caps (G8).** The limit of 4 glows and 4 luminous paints (planner only) is removed. The limit of 4 shader effects per group and 4 masks per effect (arrays in the shader, D-C19) becomes a setting `color_effect_limit`, minimum 4 (nothing saved exceeds 4, since the UI refused a fifth), maximum to be set by the measurement of G8. |

## 5. Parameters

| Parameter | Type | Default | Notes |
|---|---|---|---|
| `enabled` | bool (package row) | on | As every modifier. |
| `intensity` | float, keyed | 1 | Multiplier of the glint strength. |
| `speed` | float, keyed | 1 | Multiplier of the scroll speed. |
| `scale` | float, keyed | 1 | Multiplier of the family scale (8 or 0.16). |
| `angle` | float (degrees), keyed | 10 | Rotation of the pattern, as vanilla. |
| `phase` | float, keyed | 0 | Offset of the clock. |
| `color_r/g/b/a` | float, keyed | 1 | Tint on the texture (the Outline precedent D-O8). |
| `deterministic` | bool, keyed (hold) | off | D-G6. |
| `darkness` * | float 0 to 1, keyed | 1 | 1 = not lit, like vanilla; 0 = lit by the light of the form. |
| `blend` * | enum, not keyed | vanilla | Vanilla (squared additive), additive, screen. |
| `texture` | link, keyed, not a variable | vanilla | Another glint image; its layer is cached per image. |
| `geometry_only` | bool, not keyed | on | FORM scope only (D-G8). |

`*` only without a shader pack. `envelope`: decided in G1 (honoured only if it is meaningful for `intensity`).

## 6. Layers

- **Domain (main, zero `net.minecraft`):** `GlintModifier` + type, `GlintStyle` (the resolved parameters of one layer), `GlintTable` (limb to a list of styles, order kept, no limit), `GlintClock` rules (wall vs tick, phase, the multipliers as pure functions), the capability `IGlintModifier`, `GlintPlayback` (walk).
- **Adapters (client):** `GlintLayers` (the vanilla layers by family, texture and depth variant, cached), `GlintPass` (the texture matrix and colour for a layer, the redraw of a form or limb), `GlintLimbDraw` (the split by limb, reusing the machinery of `ColorLimbDraw`), the own program `enchant_glint` (no pack), one executor call per form family, panel and descriptor.
- **Settings:** `glint_follow_player_options` (default on) and `color_effect_limit` (G8).
- **Order and Trail:** the table is a snapshot taken when the form is submitted to draw (soft and No-shading queues), as in D-C20; Trail copies keep the glint with the opacity of the copy.

## 7. Phases

| Phase | Level | Content | Done when |
|---|---|---|---|
| **G0** ✅ | **Low** | Read-only. Verify the vanilla glint values in the sources (matrix, scales, blend, depth, options, `GlintAlpha`). Which Iris program each layer (item, entity, armor) reaches and whether the colour modulator and alpha arrive. How a vanilla layer is drawn over BBS geometry with depth equal, and in the soft queue. How Item and Block forms draw their own glint today. Where `deterministic` finds its tick in the form editor. Results written here. | The unknowns of sections 3 and 4 are answered and D-G3 is confirmed or corrected. |
| **G1** ✅ | **Medium** | Domain only: `GlintModifier` and type (registered, serializable), `GlintStyle`, `GlintTable`, `GlintClock`, the capability and the walk, the exposed variables, strings of types and variables (22 languages), pure check. | The check covers the table (order, no limit), the clock (wall, tick, phase, multipliers, settings on/off) and a round trip. |
| **G2a** ✅ | **High** | Route and format decision (section 12) with a minimal slice: a Form-scope Glint with the default values on a cubic model, drawn with the vanilla glint program. No panel, no setting, no limb scope. | A default Glint on a cubic model looks like an enchanted item next to it, with and without Complementary r5.8.1 (to verify in game). |
| **G2b** ✅ | **Medium** | The setting `glint_follow_player_options`, the descriptor and the panel (colour, intensity, speed, scale, angle, phase, deterministic), the editor clock and the soft queue (section 13). | The parameters work from the panel, in a film and in the form editor. |
| **G2c** ✅ | **High** | `geometry_only` on a model form: the glint on the armor, held items and head item that the limbs without geometry carry, when the option is off (it needs the glint on the vertex-consumer layers of vanilla with the texture matrix, tint and strength of the style: own layers or a hook on `setupGlintTexturing`, plus the soft armor variants). The `geometry_only` toggle joins the panel here. | With the option off, a non-enchanted armor, item and head item get the glint; with it on (default) an enchanted armor keeps a single glint. |
| **G3** ✅ | **High** | LIMB scope (cubic and BOBJ) through the limb machinery; several modifiers stacked. | A glint on one limb; two glints with different styles on different limbs; stacked glints on one. |
| **G4** ✅ | **High** | Own program without a pack: `darkness`, `blend`, the alpha mask, `texture` (keyed link), soft forms with less-or-equal depth and opacity. The `*` marker and tooltip. | Each parameter shows its effect without shaders; defaults still use the vanilla layer. |
| **G5** ✅ (audit) | **High** | Shader packs: the vanilla layer under Complementary r5.8.1; compare with an enchanted item in the same pack, including a pack that makes the glint glow. | Same look as an enchanted item with and without glow; limits of ignored parameters recorded. |
| **G6** ✅ | **High** | Block, Item and Structure (`VanillaFormColorPass` pattern, item layers and scale 8). | Parity with an enchanted item on each. |
| **G7** ✅ | **Medium** | Billboard, Extruded and Framebuffer. | A glint on each, with and without shaders. |
| **G8** ✅ | **High** | Raise the colour caps: remove the planner limit of glows and luminous paints; measure the cost of 8 and 16 in the shader arrays, then add `color_effect_limit` (minimum 4), the Iris AST adaptation and the strings. | More than 4 glows and, with the setting raised, more than 4 shader effects and masks work; saved content is unchanged. |
| **G9** ✅ | **Medium** | Research: glint on mob forms (the `captureLayer` route of the Outline) and on Label (text drawn by vanilla). Feasibility, cost, limits. | A decision per form recorded here (implement, limit or drop). |
| **G10** ✅ | **High** | Mob (FORM scope) and Label, as G9 decides. | As decided in G9. |
| **G11** ✅ (sections 15 and 23) | **Medium** | The LIMB-scope option equivalent to `geometry_only`, once the new options of the bone tree of all modifiers exist. | Works with the new tree. |
| **G12** ✅ | **Low** | Closure: docs rows, the how-to note, checklist verified. | Checklist verified. |

## 8. Verification (every phase adds its own to this list)

- Default Glint next to an enchanted item of the same family: same texture, speed, scale, colour, fullbright, with and without a shader pack.
- Timeline paused with `deterministic` off (the glint keeps moving) and on (it freezes; scrubbing is reproducible).
- Speed and intensity with `glint_follow_player_options` on and off, and with the accessibility options changed.
- An enchanted armor on a model form with `geometry_only` on (one glint) and off (two).
- Several stacked glints; a glint on a soft form fading with the opacity; Trail copies.
- Picking and the Iris shadow pass draw no glint.
- With a pack: `darkness` and `blend` marked with `*` and without effect; the rest through the pack.
- Language switching of every new label and tooltip.

## 9. Risks and open points

- **Depth equal over BBS geometry:** the pass must repeat the geometry with the exact transforms of the base pass; soft forms use less-or-equal (D-G10). G0 and G2 prove it.
- **Which Iris program a layer reaches** and whether a pack honours colour and alpha: unverified until G0 and G5.
- **Cost of unlimited stacks:** one extra pass per glint on each covered limb; accepted by D-G7. Limb-scope glints redraw only their limbs.
- **Clock switch:** toggling `deterministic` mid-timeline jumps the pattern (D-G6).
- **Mobs and Label** may turn out infeasible (G9).
- **G8** touches the colour shader and the Iris AST adapter, the riskiest piece of the colour work; it goes after the glint is working.
- **Translations:** every new key in the 22 languages with real translations, reviewed per language; uncertain ones are reported.

## 10. G0 results ✅ (read-only, October 2026)

Method: the vanilla shaders extracted from the 1.21.1 client jar, the bytecode of `RenderPhase`, `RenderLayer` and `GameOptions` (disassembled with `javap` on the Loom cache, yarn names), the classes of Iris 1.8.8 for 1.21.1 (`MixinGameRenderer`, `ShaderKey`, `ShaderCreator`), and the BBS renderers. No code was changed.

### 10.1 Vanilla glint, verified

- **Shaders.** The five programs (`rendertype_glint`, `_glint_translucent`, `_entity_glint`, `_entity_glint_direct`, `_armor_entity_glint`) have identical `.vsh` and `.fsh`. Vertex: `Position` and `UV0` only, `texCoord0 = (TextureMat * vec4(UV0, 0, 1)).xy`, fog distance. Fragment: `color = texture(Sampler0, texCoord0) * ColorModulator`, `discard` when `color.a < 0.1`, `fragColor = vec4(color.rgb * fade, color.a)` with `fade = linear_fog_fade(...) * GlintAlpha`. There is **no lightmap, no vertex colour and no normal**: the glint is unlit by construction, so a dark surface never darkens it; this is the vanilla "glows in the dark" behaviour.
- **Texture matrix** (`RenderPhase#setupGlintTexturing(scale)`): `l = (long)(Util.getMeasuringTimeMs() * glintSpeed * 8.0)`, `f = (l % 110000) / 110000`, `g = (l % 30000) / 30000`, matrix = `translation(-f, g, 0)`, then `rotateZ(0.17453292)` (10 degrees), then `scale(scale)`. The clock is the wall clock, as assumed.
- **Scale and texture per layer.** `glint` and `glint_translucent` (items, blocks): item texture, scale **8** (`GLINT_TEXTURING`). `entity_glint`: entity texture, scale **0.16** (`ENTITY_GLINT_TEXTURING`). `armor_entity_glint` and `entity_glint_direct`: entity texture, scale 0.16; the armor layer also has the view-offset-Z layering, the direct one does not. All of them: colour write only, culling off, depth test equal.
- **Blend** (`GLINT_TRANSPARENCY`): `blendFuncSeparate(SRC_COLOR, ONE, ZERO, ONE)` (additive, source colour squared), as assumed.
- **Options.** `glintSpeed` default **0.5**, `glintStrength` default **0.75**. The strength lives in `RenderSystem.shaderGlintAlpha` (`setShaderGlintAlpha`), read by the programs as `GlintAlpha`; the speed is read from the option at every `setupGlintTexturing`.
- **Consequence for `speed` / `intensity` (D-G5):** with `glint_follow_player_options` on, the draw multiplies the option values by the parameters (speed into the clock, intensity into `GlintAlpha`); off, the vanilla defaults 0.5 and 0.75 are used times the parameter.

### 10.2 Shader packs (Iris 1.8.8, 1.21.1)

- `MixinGameRenderer#iris$overrideGlintShader` replaces **all seven** vanilla glint program getters (`getRendertypeGlint`, `GlintDirect`, `GlintTranslucent`, `ArmorGlint`, `EntityGlintDirect`, `EntityGlint`, `ArmorEntityGlint`) with `ShaderKey.GLINT`, which is `ProgramId.ArmorGlint` (`gbuffers_armor_glint` of the pack), alpha test non-zero, per-vertex fog, lightmap lighting model.
- **Consequence:** the program is chosen by the **program phase of the layer**, not by its name. Every glint layer built with a vanilla glint program reaches the same pack program, items and entities alike. This confirms open item 3 of S0 of the soft-armor blueprint and removes the worry that item glint and entity glint end in different programs. A layer built with a BBS program (like `soft_armor_glint`) is **not** overridden and is never the pack's program, so D-G3 stands (own program only without a pack).
- **Uniforms the pack's program receives:** the compatibility shader json of Iris declares `iris_TextureMat`, `iris_ColorModulator` and `iris_GlintAlpha`. So the texture matrix (speed, scale, angle, phase) and the glint alpha reach the pack; whether the pack's own `.fsh` uses the colour modulator is the pack's decision. Unverified until G5 with Complementary r5.8.1.
- Whether a pack makes the glint emissive is decided inside `gbuffers_armor_glint` of that pack, which BBS cannot see; with the vanilla layer it is the same as an enchanted item in that pack (D-G12).

### 10.3 How BBS draws, and what it means

- **Models are not drawn through render layers.** `ModelInstance#render` sets a `ShaderProgram` with `RenderSystem.setShader`, builds the mesh with `Tessellator` in `POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL` and calls `BufferRenderer.drawWithGlobalProgram` (VAO renderers keep prebuilt entity-format buffers). The vanilla glint programs are declared with `POSITION_TEXTURE`. **A vanilla glint program cannot be fed the entity-format buffer directly**: attribute locations are bound by the format of the program, so the UV0 of the glint program would read the colour of the buffer. This is the main finding of G0. Ways out, to settle at the start of G2: (a) draw the geometry a second time in a `POSITION_TEXTURE` format (cubic and mesh paths; BOBJ VAOs are prebuilt, so it does not fit them); (b) create the glint program with the entity format (the `soft_armor_glint` precedent) and, with a pack, route through the pack program as armor and items already do; (c) a vertex-consumer route like `SoftArmorPass`. Candidate (b) is the cheapest for models and keeps D-G3; it must be proved with a pack in G5.
- **Depth.** Outside a world the colour redraws (`ModelSurfaceColorPass#redraw`) already note that another program does not give the exact depth of the first draw and use a polygon offset. The glint of vanilla uses depth **equal**; for BBS geometry use **less-or-equal with the same offset technique** in every case, not only for soft forms.
- **Item form.** It draws with `ItemRenderer#renderItem(...)` through `FormUtilsClient.getProvider()`, so an **enchanted stack already shows the vanilla glint** (item layers, scale 8). A Block form uses `renderBlockAsEntity` and has **no glint**. Forcing glint on a stack with the `enchantment_glint_override` component would give a vanilla glint, but vanilla's `setupGlintTexturing` rewrites the texture matrix on every draw, so no parameter would apply. The modifier therefore needs **its own layers** (clones of the vanilla ones with the same program, texture, blend, depth and layering, but a texturing phase of ours).
- **Own layers are possible.** `RenderPhase.Texturing` has a **public** constructor `(String, Runnable begin, Runnable end)`. A layer with the vanilla glint program and a Texturing that sets the matrix of the current style (`RenderSystem.setTextureMatrix`, reset at the end) works for the vertex-consumer routes (Item, armor-like) and under packs. Because layers are shared and cached, the texturing runnable reads the style of the draw in progress from a small render-scoped holder, set and cleared around the draw (no other mutable static state).
- **The clock in the editor.** `ColorModifierPlans#clientTick` returns `player.age + tickDelta`, or 0 with no player, so a tick-driven glint would freeze in the form editor preview. With `deterministic` on, the form editor should use the preview clock of [form-modifier-preview-clock-blueprint.md](form-modifier-preview-clock-blueprint.md) when it exists. With `deterministic` off (default) the wall clock is used everywhere, as vanilla.
- **Pass order.** The colour redraws run inside `ModelSurfaceColorPass`; the glint is not part of the colour plan (D-G1), so its pass is a separate call right after `meshDraw` in `ModelFormDrawPipeline#renderGeometry` (and in the soft and No-shading queue entry, with a snapshot of the table like the colour plan), before equipment, held items and armor are drawn, so the glint of a limb never lands on top of the vanilla glint of the armor it carries.

### 10.4 Changes to the blueprint

- D-G3: **confirmed**; with a pack the layer must use a vanilla glint **program phase** (the pack's program is picked by that, not by name).
- D-G10: **generalised**: less-or-equal depth plus the polygon offset of `redraw()` for every form, not only soft ones.
- G2 starts with the vertex-format decision of 10.3 (candidates a, b, c); it is **High** and may be split in two requests (format and route first, then the rest).
- G4: the own program is declared with the entity vertex format, as `soft_armor_glint` is.
- G6: the Item form needs the own-layer route above; nothing to suppress (D-G9).
- New risk: **layers cache** (one layer per texture and depth variant); the Texturing holder must be cleared on every exit path.

### 10.5 Not verified (for G2 and G5, in game)

- That the pack program really uses `iris_ColorModulator` for the colour tint and that `GlintAlpha` scales the pack glint.
- That candidate (b) of 10.3 gives the pack's program for a model drawn through the BBS route.
- Visual equality with an enchanted item at the default values, with and without Complementary r5.8.1.

## 11. G1 implementation notes ✅ (domain only)

- **Package `modifiers.glint` (main, zero `net.minecraft`):** `GlintStyle` (the resolved parameters of one layer, clamped; `DEFAULT` is the glint of an enchanted item; `faded(opacity)` scales the intensity with `SoftArmorPolicy#glintFactor`, since the glint is added light and its alpha does not fade it), `GlintBlend` (vanilla, additive, screen), `GlintFamily` (base scale 8 for items and blocks, 0.16 for entities), `GlintClock` (the arithmetic of `setupGlintTexturing`: clock in ms, speed factor and strength from the player's options or the vanilla defaults, cycle, offsets, rotation), `GlintLayer` and `GlintTable` (every contribution is a layer in stack order, no limit; `stylesOf(limb, hasGeometry)` applies `geometry_only`), `GlintVariables`, `GlintModifier` and `GlintModifierType` (id `bbs:enchant_glint`, Appearance, scopes Form and Limb), registered in `BuiltInModifierTypes`.
- **Capability and walk:** `IGlintModifier#contributeGlint(GlintTarget, ModifierEnv)` and `GlintPlayback#collect` on `ModifierStackWalk`, the same pattern as the Outline; the reach goes through `LimbReach`, so the limb target of a rule and the keyed per-limb weights work.
- **Parameters** as in section 5: keyed `intensity`, `speed`, `scale`, `angle`, `phase`, `color_r/g/b/a`, `deterministic`, `darkness` and the image `texture` (a link, keyed but not a variable); not keyed `blend` and `geometry_only`. `enabled` is the package row. `envelope` is not supported (`supportsEnvelope()` stays false). The style carries the tick it was evaluated at, which `GlintClock` uses when `deterministic` is on.
- **Strings (22 languages):** 9 new keys per language: the type name, the name `var.glint.darkness` (shown as "Glow in the dark": the id is `darkness`, 1 means not dimmed) and 7 descriptions (intensity, speed, scale, angle, phase, deterministic, darkness; the last one says "only if the shader pack supports it"). The other labels **reuse existing keys already translated**: intensity (`var.color.intensity`), speed and phase (`var.shake.*`), scale (`bbs.ui.transforms.scale`), angle and deterministic (`bbs.ui.camera.panels.*`), colour channels (`var.color.color_*`, `var.outline.color_a`), the channel and enabled descriptions. The leading `*` on `darkness` and `blend` goes in the panel labels (G2/G4), not in these strings. Not reviewed by native speakers (least certain: ur, th, fa, he, az, ar). The parity report still lists 226 keys missing in 18 languages that are unrelated to this change (iris improvements and the like); none of them is a glint key.
- **Checks:** `tools/check_glint.py` (`GlintCheck`): clamping and defaults, fading, blends and families, the clock against the formula of vanilla (cycle, offsets, the rotation of 10 degrees equal to `0.17453292F`, options followed or not, wall or tick, phase), the table (stacking order, 200 layers, `geometry_only`, empty and invisible contributions, clear), the type and its scopes, the keyed list and the variables, a save and load round trip, the contribution by scope (owned and nested forms, limb prefixes, `self`, muted), rules (intensity, a colour channel, the clock switch, `enabled`, another modifier untouched) and two modifiers stacking. It passes with `check_outline.py`, `check_color_modifiers.py` and `check_modifier_type_contract.py` (which now walks the new type); `compileClientJava` passes.
- **Visible side effect:** the type is registered, so the Add modifier menu lists "Enchant Glint" under Appearance with the generic icon; adding it stores the modifier, which does nothing until G2 (no descriptor, panel or renderer yet).
- **Not verified in game:** adding and saving the modifier from the menu.

## 12. G2a decision and implementation notes ✅ (route and vertex format)

**Decision: the program of the game, fed with position and texture only.** Of the three ways of section 10.3, none of the three as written. G2a found a fourth that needs no new program: the glint is drawn with the glint program the game itself would use (`GameRenderer#getRenderTypeArmorEntityGlintProgram`; Iris returns its own program for it), and the geometry is built in the `POSITION_TEXTURE` format that program declares. At the default values the look is the one of vanilla by construction, with or without a pack; the pack decides the glow in the dark.

What made it cheap (found in the code):
- `BufferBuilder` (1.21.1) **ignores the elements its format does not have** (`beginElement` returns -1), so the cubic renderers, which write position, colour, texture, overlay, light and normal, can fill a `POSITION_TEXTURE` builder unchanged.
- `ModelVAO` already had a second VAO with the layout position at 0 and texture at 1 (`vao2`), chosen by the format of the program. Only the choice under a shader pack needed a case.
- `ModelVAORenderer#setupUniforms` already sets `TextureMat` from the render system, so the matrix of the style reaches the program as in a vanilla draw.

Changes outside the glint package (all narrow, and neutral for every other program):
- `ModelInstance#render`: the immediate path builds the mesh in the format of the program when it is `POSITION_TEXTURE` (`formatOf`), the entity format otherwise.
- `ModelVAO#render`: a `POSITION_TEXTURE` program uses `vao2` even with a shader pack on; the two Iris-only attribute arrays are enabled only on the entity layout (they have no buffer in `vao2`).
- `ModelVAORenderer#setupUniforms`: a program with a `GlintAlpha` uniform gets it from `RenderSystem` and takes its `ColorModulator` from the shader colour (every other program keeps the white modulator).
- `ModelSurfaceColorPass#redraw` is public (the glint is a redraw: no fog outside a world, depth less-or-equal with a polygon offset), and `ColorModifierPlans#clientTick` is public (the glint reads the same client tick).

New code: `effects/glint/render/GlintModifierPlans` (the table of a form for the frame, like the colour plans) and `GlintModelPass` (per layer: the texture matrix from `GlintClock`, the glint texture of the family with the filter of vanilla, the blend `SRC_COLOR, ONE, ZERO, ONE`, no depth write, no culling, `GlintAlpha` and the tint, all restored after). `ModelFormDrawPipeline` reads the table next to the colour plan and draws the glint inside the same mesh draw, after the colour passes and only in the normal pass (not picking, not the shadow pass); a form with a glint is not sorted cube by cube in the soft queue (as one with colour effects); the glint draws with no per-bone textures so its sampler stays on the glint image.

**Scope of the slice:** a Form-scope modifier on a **cubic model** (immediate and VAO paths), the default family (entity), speed and strength relative to the options of the player (a constant for now; the setting is G2b), wall or tick clock, tint, scale, angle, phase and intensity read from the style, the fading of a soft form. Limb-scope layers are ignored until G3; `darkness`, `blend` and the image do nothing until G4; `geometry_only` has nothing to leave out on the mesh of a model (the limbs without geometry are drawn by the armor and item renderers, which G2b handles).

**Not covered:** BOBJ models (their single VAO has the entity layout only; G3 gives it the same second layout), Block, Item and the flat forms (their own phases), per-bone textures in the glint draw (deliberately off).

**Checks:** the build passes and the glint, outline, colour and contract checks are unaffected. This is render code: it can only be proved in game.

**Verify in game (G2a):**
1. Add Enchant Glint to a cubic model form (Form scope, defaults): the model shows the glint, side by side with an enchanted item it looks the same (colour, speed, size, direction).
2. The glint keeps moving with the timeline paused (wall clock), stays inside the silhouette of the model, and fades with the opacity of the form.
3. The same with Complementary Reimagined r5.8.1; if the pack makes the glint glow in the dark, the form's glint glows like the item's.
4. Nothing else changes: a model with no Glint, one with colour modifiers, the outline, picking and the shadow draw look as before; a model with several cubes per limb and one with per-bone textures still draw correctly.
5. In the editor preview and in the world, with a VAO-rendered model and with one that is not.

## 13. G2b implementation notes ✅ (setting, panel, editor clock, soft queue)

- **Setting `glint_follow_player_options`** (category `modifiers`, boolean, **on** by default; `BBSSettings#glintFollowPlayerOptions`). `GlintModelPass` reads it: on, `speed` and `intensity` multiply the Glint Speed and Glint Strength options of the player; off, they multiply the vanilla defaults (0.5 and 0.75). Name and comment in the 22 languages (not reviewed by native speakers; least certain: ur, th, fa, he, az, ar).
- **Descriptor and panel** (`modifiers/types/glint`): `GlintModifierClientDescriptor` (Appearance, four-star icon, violet accent, labels of the keyed parameters) registered in `ModifierClientDescriptors`, and `UIGlintModifierPanel` with the colour (with alpha), `intensity`, `speed`, `scale`, `angle`, `phase` and the `deterministic` toggle, written through the animatable sink in a film or a state and stored on the modifier in the form editor. **No new strings were needed**: the section title is the name of the type and every label reuses an existing translated key (the same ones the variables use). `darkness`, `blend` and the image get their controls, and the `*` marker, in G4, when they have an effect; `geometry_only` gets its toggle in G2c.
- **Editor clock:** nothing to add. The form editor arms the playback frame of the form with the time of its preview clock (`UIFormEditor` through `form.modifierPlayback`), so `GlintPlayback` already evaluates the modifier at that tick: with `deterministic` on the glint follows the play, pause and restart of the preview; off, it follows the wall clock.
- **Soft and No-shading queue:** the glint is part of the mesh draw the queue replays, with the same `geometry` wrapper the colour passes use (so a per-bone soft draw restricts it the same way), the table is the snapshot taken when the form is submitted, and a form with a glint is not sorted cube by cube. Read in the code, not proved in game.
- **Split:** the propagation of `geometry_only` to armor, held items and the head item needs the vanilla layers of those draws to take the style (their `setupGlintTexturing` rewrites the texture matrix on every draw) and the soft armor variants; it is its own phase, **G2c**.
- **Checks:** `check_glint.py` and the contract check pass; the project compiles. The panel and descriptor are compile-verified.
- **Verify in game (G2b):** add Enchant Glint from the menu and see its section with the colour, intensity, speed, scale, angle, phase and deterministic; changes reflect live in the form editor and key at the playhead in a film; `deterministic` on in the preview follows play, pause and restart; the setting appears under Modifiers in the config and turning it off changes the default speed and strength to the vanilla defaults; a soft (translucent) form fades its glint; language switching of the setting.

## 14. G2c implementation notes ✅ (`geometry_only` on armor, held items and the head item)

**Route: a glint-only redraw of each equipment draw, through a glint layer of our own.** Vanilla draws these through vertex consumers, so the glint is a render layer, not a program swap. For each style of a whole-form layer with `geometry_only` off, the three equipment draws of the model pipeline (held items, armor and elytra, head item) are run again with a **layer substitute** on the shared `CustomVertexConsumerProvider`: every layer the draw asks for is replaced by the glint layer, so what is drawn is the glint alone, over the geometry already drawn.

- **`GlintLayers`:** two cached layers built like the vanilla ones (item: program `GLINT_PROGRAM`, item texture, scale 8; entity: armor glint program, entity texture, scale 0.16, view-offset layering), additive glint blend, colour write only, culling off, and depth **less-or-equal**. The program phase is the vanilla glint program, so a shader pack replaces it by its own exactly as for an enchanted item. The texturing phase of each layer calls `GlintContext`.
- **`GlintContext`:** the render-scoped holder of the style being drawn (set by `run` for the length of a draw, restored in `finally`). When the layer begins to draw (at the flush of the consumers) it sets the texture matrix of the style (`GlintUniforms`, the same arithmetic as the model pass), the glint strength and the tint, and puts back what it changed when the layer ends.
- **`CustomVertexConsumerProvider#setLayerSubstitute`:** maps a requested layer to another, or to `null` to drop its vertices. `GlintEquipmentPass` maps the **vanilla glint layers to `null`** (identified as glint layers other than ours), so the glint of an enchanted stack is not drawn a second time and the glint of the modifier **mixes** with it (D-G9) instead of doubling it.
- **`GlintEquipmentPass`:** per style, items and head item with the item layer, armor and elytra with the entity layer. It does nothing in the Iris shadow pass and for a form that is not fully opaque (below 0.999): those draws go through the soft queues, which a redraw does not reach; inside the redraw, `renderArmor` also skips a slot whose own armor opacity is soft (`GlintContext.isActive()`), so nothing is queued twice.
- **Pipeline:** the three equipment draws of `ModelFormDrawPipeline#renderGeometry` became runnables (`held`, `worn`, `head`), run as before and handed to the pass.
- **Domain/UI:** `GlintTable#equipmentStyles()` (whole-form layers with `geometry_only` off), checked in `check_glint.py`; the `geometry_only` toggle (not keyed, stored on the modifier) joins the panel with 2 new strings (label and tooltip) in the 22 languages (not reviewed by native speakers; least certain: ur, th, fa, he, az, ar).
- **`geometry_only` on (default):** nothing changes: the model's own geometry gets the glint and the equipment keeps only its own vanilla glint. The mesh pass is unchanged by the option.

**Limits (documented, not hidden):** a soft form (opacity below about 1) gets no glint on its equipment; dyed leather armor is drawn as two shells (base and overlay), so the glint is added twice where both cover; a custom block-entity item (shield, banner, trident) glints over everything it draws; the glint of the equipment is not sorted with the soft queues; the Limb scope option waits for G11.

**Checks:** `check_glint.py` (the new table accessor), the contract check, outline and colour checks pass; the build passes. The rest is render code that only runs in the game.

**Verify in game (G2c):**
1. A model form wearing non-enchanted armor, with a Glint at its defaults: the armor has no glint (`geometry_only` on). Turn the toggle off: the armor, the held item and the head item get the glint, like an enchanted piece.
2. An enchanted piece with the toggle off: its vanilla glint and the glint of the modifier mix (no doubled brightness at the defaults).
3. Speed, scale, angle, tint and intensity of the modifier change the glint of the equipment as they change the model's.
4. A film: two Glint modifiers stack on the equipment too.
5. With Complementary r5.8.1: the equipment glint glows like an enchanted piece.
6. Translucent form: the model glint fades and the equipment gets none, without duplicated armor or items. The elytra, a spyglass in use and a skull on the head do not break.

## 15. Fixes after the first in-game test, and G3 (Limb scope) ✅

**What the test found:** (1) the Limb scope did nothing (G3 was not implemented: the pass only drew whole-form layers); (2) `geometry_only` was a toggle of the Form scope, while the intent was a **button under the bone tree** that checks the limbs with geometry; (3) the glint showed as an **overlay a few pixels larger than the skin**.

**(3) Cause and fix.** The glint redraw tested depth less-or-equal with a polygon offset. The first draw of a model discards the transparent texels of its skin (the outer layer of a player skin is an inflated shell, mostly transparent) and writes **no depth** there, so a less-or-equal glint drew over those invisible shells: the glint grew past the skin. Vanilla avoids it with a depth test of **equal**. The model pass now uses equal (the BBS model shader and the glint program compute `gl_Position` with the same expression and the same matrices, as vanilla relies on), without the pull toward the camera (`ModelSurfaceColorPass#redraw(draw, pull)`), and `GlintLayers` (equipment) use equal as well. A form that is not fully opaque writes no depth and keeps less-or-equal (the same limit as soft armor: its transparent shells can still show the glint). Not proved in game; if a pack or a model shows no glint at all, the depth match is the first suspect.

**G3 (Limb scope), done:**
- `GlintModelPass` now walks the layers of the table in stack order: a whole-form layer draws everything, a Limb-scope layer draws only the limbs it names, with the machinery of the colour limbs: `ModelPoseSnapshot#restrictVisible` for a cubic model and the bone filter of the VAO for a BOBJ model. Several glints stack on one limb, and different styles on different limbs.
- **BOBJ models** now take the glint: when the program is the glint one (`POSITION_TEXTURE`), `BOBJModelVAO` points the slot of the colour at its texture buffer for that draw and puts it back after (its single VAO has the entity layout only).

**Button under the tree (G11 in part):** `UIModifierPanel` gained a footer hook below the bone tree (`setLimbFooter`), a `selectLimbs(predicate)` helper that checks the limbs of the shown node that the predicate accepts and writes the targets the usual way (form editor or keyed weights), and accessors for the form and prefix of the node. The Glint panel uses it for the button "Select limbs with geometry": cubic groups with cubes or meshes, BOBJ bones that deform the mesh (have weights). 2 new strings in the 22 languages. The Form-scope toggle "Only limbs with geometry" stays (it decides whether the glint of the Form scope also covers what the limbs without geometry carry) and is hidden in the Limb scope. The other options the user plans for the bone tree of all modifiers are still to come.

**Limits:** the Limb scope does not reach the equipment (armor, items, head item) of a limb; the glint of a limb on a model made only of non-cubic, non-BOBJ parts (scene models, mobs) does nothing.

**Checks:** glint, outline, colour and contract checks pass; the build passes.

**Verify in game:**
1. A player-skin model with the Form scope: the glint stays inside the visible skin, with no expanded shell around the outer layer; the same on a model with transparent texels.
2. Limb scope: add limbs from the tree; only they glint. Two modifiers with different styles on different limbs; two on the same limb stack.
3. The button under the tree checks the limbs with geometry (and, on a BOBJ model, the bones with weights); the toggle of the Form scope disappears in the Limb scope.
4. A BOBJ model (emoticon) with the Form and the Limb scope.
5. With Complementary r5.8.1, the cubic model, a limb and the BOBJ model.
6. A film: keyed limb weights and the button in the timeline panel.

## 16. G4 implementation notes ✅ (own program, `darkness`, `blend`, image, and the form mapping)

**Correction asked with G4: one pattern over the whole form, in both scopes.** The glint of vanilla reads its texture in the UV of the model, so each face of a skin (and so each limb) gets its own piece of the pattern and the glint restarts on every face. The glint now reads its texture in the **space of the whole form** (the posed model, the origin at its feet), the same for every limb: the Form scope shows it everywhere and the Limb scope shows the same pattern only on the limbs it names (a mask, not a separate pattern per limb). The new parameter `mapping` (not keyed; `form` by default, `uv` for the vanilla look) chooses; it is stored on the modifier, shown in the panel and tested in `check_glint.py`. This replaces the earlier idea of "same look as an enchanted item by default" for models: the **texture, speed, scale, angle, tint and blend** are still those of vanilla, only the space the texture is read in changed.

- **Program `enchant_glint`** (entity vertex format, `shaders/core/enchant_glint.*`, `BBSPrograms#getEnchantGlint`): the fragment shader is the glint of vanilla (texture times modulator, `discard` under alpha 0.1, fog, `GlintAlpha`) plus: (1) a **mask by the alpha of the model texture** (second sampler), so the glint only shows on the opaque texels of the skin and never on the transparent shell of an outer layer, whatever the depth test says; (2) `Darkness`: the glint color is multiplied by `mix(lightmap, 1, darkness)`, so `darkness` 1 is the unlit glint of vanilla and 0 dims it with the light of the form (the lightmap read as the model shader does); (3) `Mapping`: in the form space the texture is read by three projections blended by the normal (no face is stretched), with `ViewToForm` = the inverse of the model view times the stack of the form, one repeat of the image covering about three blocks at the default scale. The same matrix, strength and tint of the vanilla pass reach it.
- **`GlintModelPass`:** without a shader pack it draws with the own program (depth less-or-equal with the pull of the redraw, the model texture in slot 1, the glint image in slot 0, the blend of the style: vanilla `SRC_COLOR, ONE`, additive `SRC_ALPHA, ONE`, screen `ONE_MINUS_DST_COLOR, ONE`); with a pack it keeps the program of the game and depth equal (G2a, G3), so `darkness`, `blend`, `mapping` and the mask do nothing there (the pack decides; D-G12). The image applies on both routes. The model texture is the one bound when the mesh draw began.
- **Image (`texture`, keyed link):** the picker of the Texture section, written at the playhead in a film or a state and stored in the form editor, like the image of the Color Mask. The image repeats (its wrap is set to repeat when it is used as a glint). There is no control to go back to the vanilla image once one is chosen (clear the keyed channel, or add a new modifier).
- **Panel:** a closed section with the image button, `Mapping`, `* Glow in the dark` (trackpad) and `* Blend`; the starred controls carry the tooltip "Only if the shader pack supports it". 10 new strings in the 22 languages (not reviewed by native speakers; least certain: ur, th, fa, he, az, ar). The descriptor labels `darkness` with the starred text and `texture` with the Texture label.
- **Limits:** the equipment (armor, held items, head item; G2c) still reads the UV of the model (it is drawn by vanilla layers); the per-bone textures of a model are masked by the main texture of the form only; a form that is not fully opaque keeps the less-or-equal test and the alpha mask (the pack route has neither); `blend` and `darkness` are the only parameters whose effect differs with a pack.
- **Checks:** `check_glint.py` covers the mapping (default, ids, round trip, not keyed); the contract check and the other modifier checks pass; the build passes. The shader cannot be compiled outside the game: **it is proved when the client starts** (a GLSL error shows in the log and the glint falls back to nothing).

**Verify in game (G4):**
1. A model with the Form scope and defaults: the glint flows as one pattern across the arms, legs and body, without restarting on each face; the transparent shell of a skin shows no glint.
2. Limb scope on two limbs: they show the **same** pattern, continuous as if the rest of the form were hidden. Turn `Mapping` to Model UV: the vanilla look, per face.
3. `Glow in the dark` at 0 in a dark place dims the glint with the light of the model; at 1 it stays bright. `Blend` additive and screen change how it mixes. A custom image repeats over the form.
4. With Complementary r5.8.1: the glint draws with the program of the pack (UV mapping, no mask, no darkness or blend), with the custom image if one was chosen.
5. The log has no shader compile error for `enchant_glint`.

## 17. G5 audit notes ✅ (shader packs; nothing could be run, so this phase is a reading of Iris 1.8.8 and a list of what to see in game)

**Answer to the question of the mask.** The glint is limited to what the model draws, as the glint of an enchanted armor is: with the own program by the alpha of the model texture (a transparent texel of the skin shows no glint), and with a pack by the depth test equal against what the first draw wrote (the vanilla mechanism). Armor and held items (G2c) use the vanilla mechanism in both cases.

**What the audit of the pack route found consistent (reading the bytecode of Iris, no change needed):**
1. *The program.* Iris replaces the seven glint program getters with `ShaderKey.GLINT`, which is `gbuffers_armor_glint` with the vertex format `POSITION_TEXTURE` (section 10.2). `GlintModelPass` asks for the program through the same getters, so it gets the one of the pack; `RenderSystem#setShader` on it is the call a vanilla layer makes.
2. *The attribute layout.* `MixinShaderInstance#iris$redirectBindAttributeLocation` binds each attribute at the index it has in the format of the program (and its `iris_` twin), so a `POSITION_TEXTURE` program reads the position at slot 0 and the texture at slot 1, which is what the second VAO of `ModelVAO`, the texture-at-the-color-slot of `BOBJModelVAO` (G3) and the `POSITION_TEXTURE` builder of `ModelInstance` (G2a) provide. The identity test `shader.getFormat() == VertexFormats.POSITION_TEXTURE` holds for the Iris program (its key declares `VertexFormats.POSITION_TEXTURE`).
3. *The uniforms.* The shader json Iris builds declares `iris_TextureMat`, `iris_ColorModulator` and `iris_GlintAlpha`; no Iris class sets them itself, so they are the ones of the vanilla fields (`textureMat`, `colorModulator`, `glintAlpha`) that the render system fills, which is what the pass sets (matrix, tint, strength) and what `ModelVAORenderer#setupUniforms` forwards on the VAO paths. The same inputs make a vanilla enchanted item scroll in a pack.
4. *The depth.* A model drawn under a pack goes through the entity program of the pack and the glint through the glint program of the pack, the same pair vanilla relies on for an enchanted armor, so depth equal should hold; if a pack computes the two positions differently the glint would not show.

**What stays unverified until it is seen in game, with Complementary Reimagined r5.8.1 (the only supported pack):**
- The glint of a cubic model, a limb and a BOBJ model with a pack: that it shows, at the position of the skin, and glows in the dark if the pack makes the armor glint glow.
- The tint, strength, speed, scale and angle with a pack (they pass through the colour modulator, the glint alpha and the texture matrix; a pack may ignore any of them).
- The image of the Texture section with a pack.
- The equipment glint (G2c) with a pack.
- That the form editor preview and the inventory (no world) use the own program with a pack installed.

**Known differences with a pack, by design:** no mask by the texture alpha, no `darkness`, no `blend`, no form mapping (the glint reads the UV of the model); the glow in the dark and the blend are the pack's.

**Decision for the doubtful cases:** if the glint does not show under a pack, the first suspect is the depth test equal (try less-or-equal in `GlintModelPass#vanilla`, at the cost of the glint on transparent shells); if it shows but the tint or the strength do not apply, the pack ignores the modulator and the alpha of the glint, and it is documented as a limit of that pack.

**No code changed in G5.**

## 18. G6 implementation notes ✅ (Block, Item and Structure forms)

**Route.** These forms are drawn by vanilla through the shared vertex consumer provider, so the glint reuses what G2c built for the equipment of a model: the form is drawn again with every layer it asks for replaced by the glint layer, and the vanilla glint layers (an enchanted stack's own) are left out so the glint of the modifier mixes with it instead of doubling it. The shared part is now `GlintVanillaPass` (`render(table, opacity, family, soft, draw)` for a form, `redraw(provider, family, soft, draw)` for one layer replacement; `GlintEquipmentPass` calls the second), and `GlintLayers` has a depth variant per family: equal (as vanilla) when the form writes depth, less-or-equal for a form drawn by the soft queues (`SoftDrawMode#queued`).

**Where.**
- **Item form** (`ItemFormRenderer#drawItem`) and **Block form** (`BlockFormRenderer#drawBlock`): after the colour passes, in every draw mode except No shading (the form is then drawn after the pack composed the frame, where the glint of the pack has nothing to draw on); the table is read in `render3D` (none when picking) and travels with the draw, so the queued soft replays use the snapshot. Both use the item layers (scale 8), the family vanilla uses for items and for a block carried as an item.
- **Structure form** (`StructureFormRenderer#render3D`): after the blocks, on the live path, with `BakedStructure#render` again under the substitution. The block entities (chests, signs) get no glint. A soft structure (drawn by `StructureSoftDraw`) gets none either.

**Shader packs (the request: more than Complementary).** The route is the one that does not depend on a pack: the glint program of the game, which Iris replaces for **every** pack by its `gbuffers_armor_glint` (section 10.2). The colour modifiers needed an injection per pack (so only Complementary r5.8.1); the glint needs none, so any pack that draws the armor glint draws this one, with its own glow in the dark and blend. The limits are the pack's: it may ignore the tint or the strength, and it cannot be told to read the form space.

**Same as vanilla, by design.** These forms read the UV of the model (blocks and items: the block atlas, which is already continuous per block), the vanilla blend and the glint image of vanilla. `mapping`, `darkness`, `blend` and the image of the modifier are for the own program of a model; `speed`, `scale`, `angle`, `phase`, `intensity`, the tint, `deterministic` and the stacking of several glints work here. The Limb scope has nothing to name on these forms (only a layer that reaches the whole form is drawn).

**Limits:** no glint with No shading, none on a soft structure, none on the block entities of a structure, none in the form editor preview of these forms; the UI preview does not draw the glint of the modifier (it flushes the provider itself).

**Checks:** the glint, colour and contract checks pass and the project compiles; this is render code that only runs in the game.

**Verify in game (G6):**
1. A Block form and an Item form with a Glint at the defaults: they glint like an enchanted item; a non-enchanted item gets the glint it did not have; an enchanted item mixes both glints with no doubled brightness.
2. Speed, scale, angle and tint change the glint; two modifiers stack.
3. A translucent Block or Item form fades its glint (and keeps it) and a sorted soft one still draws.
4. A Structure form glints over all its blocks; chests and signs do not.
5. With Complementary r5.8.1 and with another pack you have: the glint appears and glows as the pack's enchanted items do.
6. Picking, the shadow pass and No shading draw no glint and nothing breaks.

## 19. G7 implementation notes ✅ (Billboard, Extruded and Framebuffer forms)

**Route.** These forms draw their own quad or mesh with `RenderSystem.setShader` and a BBS or vanilla program, not through the provider, so they use the pass of the models, not the layer replacement: the glint is one more draw after the colour passes, with the same `GlintModelPass` (no model to restrict, so only the layers that reach the whole form draw). Without a shader pack it uses the own program (mask by the alpha of the image, `darkness`, `blend`, `mapping`, the image of the modifier); with a pack it uses the glint program of the game, which any pack replaces by its own, with depth equal and the UV of the image. The mask texture is the image of the form (billboard and framebuffer: the texture of the quad; extruded: the image the mesh was extruded from).

- **Billboard (and Video, which draws through it) and Framebuffer:** `drawGlint` / `drawGlintQuad` redraw the same two-sided quad in the format of the program (`POSITION_TEXTURE` for the glint of the game, the entity format for the own program: the vertex writer already ignores the elements a format lacks). No texture of the form is bound by it and the blend is the one the glint pass set. The glint runs inside the `draw` runnable, so a soft quad replays it from the queue like the rest.
- **Extruded:** `drawGlint` draws the extruded VAO with `ModelVAORenderer` and the glint program (the `POSITION_TEXTURE` layout and the glint uniforms were added in G2a).
- **Form mapping.** In the form space of a flat form the origin is the quad (or the extruded mesh) and its plane is XY, so the pattern is read in blocks over the image, continuous across the face.
- **Opacity:** the glint fades with the opacity of the form like the other forms, and a soft form uses less-or-equal depth.

**Limits:** none with No shading (the form is drawn after the pack composed the frame), none in the form editor preview of these forms, none on the Trail or the Label (outside the scope); under a pack there is no mask by the alpha of the image, so a billboard whose transparent texels write depth in that pack can show glint over them; the Video form draws its frames as a billboard, so the glint follows them.

**Checks:** glint and contract checks pass and the project compiles. Render code: it is proved in game.

**Verify in game (G7):**
1. A Billboard with a transparent PNG (a cut-out character, say): the glint covers only the opaque part, scrolls and follows the speed, scale, angle and tint; `Mapping` Form vs Model UV changes the pattern.
2. A Billboard translucent, and a soft one sorted behind another form.
3. An Extruded form (a flat item sprite as an extruded mesh) and a Framebuffer form: they glint.
4. `Glow in the dark` and `Blend` have effect without a shader pack; with one, the pack decides.
5. Complementary r5.8.1 and another pack: the glint appears.
6. Picking and No shading draw no glint and nothing breaks.

## 20. G8 implementation notes ✅ (the colour limits)

**What changed.**
- **Glows and luminous paints have no limit.** `ColorTable#plan` stopped counting them: each is a redraw of the form and the user decides the cost. (`ColorPassPlan.MAX_STEPS` stays as the default size of the shader arrays.)
- **The effects of the shader (tint, paint, grade) and the masks per effect are a setting.** New setting `color_effect_limit` (category Modifiers, integer 4 to 16, default 4, so nothing changes by default), named "Color effects per form and masks per effect" in the 22 languages (not reviewed by native speakers; least certain: ur, th, fa, he, az, ar). One number sizes both, since the arrays are `effects x masks`.
- **`ColorLimits` (domain, `modifiers.color`)** holds the two sizes, clamps the setting to 4..16 and holds it back to what the card can take: `of(requested, GL_MAX_FRAGMENT_UNIFORM_COMPONENTS)` leaves 256 four-component uniforms for the rest of the program and counts 7 per mask (its matrix, shape, half extents and operation), so the limit never exceeds `floor(sqrt(budget / 7))` and never goes below 4. `patch(source)` writes the sizes into the include. `ColorLimits.compiled()` mirrors the sizes the loaded shaders were compiled with (set by `BBSPrograms#setup`; a mirror of the state of the compiled programs, not a setting).
- **The include is written with the limits when the shaders load.** `bbs_color_mask.glsl` declares `BBS_FX` and `BBS_FX_MASKS` as constants, and the factory that loads the BBS programs (`BBSPrograms.ProxyResourceFactory`) returns the include with those two numbers replaced. The Iris adapter (`ColorMaskShaderTransformer`) injects the same patched text, so the shader packs get the same sizes (it is rebuilt when the pack loads).
- **The plan, the uniforms and the UI use the compiled sizes**: `ColorModifierPlans` passes them to `ColorPlayback#collect` (new overload with `ColorLimits`), `ColorLayerUniformScope` sizes its arrays and strides by them (it already clamped to the arrays), and the hint of the Color Mask panel shows the number of masks of the compiled limit. `ColorMaskComposer` no longer limits (it evaluates the masks it is given; `DEFAULT_MASKS` is the old constant).
- **A change of the setting applies when the shaders reload** (F3 + T) or after a restart, because the sizes are compiled in; until then the plan keeps using the sizes of the loaded shaders, so the arrays and the plan never disagree.

**What happens to saved content:** nothing is lost. The UI never allowed more than 4 masks per effect or let a fifth effect through, so no saved data exceeds the minimum; a higher limit only lets more of what is saved draw, and the minimum of 4 means the setting can never leave content out that drew before.

**Cost.** Not measured in the game. By construction: the loops of the shader exit at the runtime count, so a form pays for the effects it has, not for the size of the arrays; the size costs uniform space (7 four-component vectors per mask: 4 x 4 = 112 at the default, 448 at 8, 1792 at 16) and compile size on every program that includes the file (the model shader, the emission and capture shaders, the text shaders). That is why the maximum of the setting is clamped to the card (a card with 4096 uniform components gets at most 10).

**Checks:** `check_color_modifiers.py` (the planner with the default and with a higher limit, the glows without a limit, the clamp of the setting and of the card, the patch of the include) and `check_color_migration.py` pass; **`check_color_effects.py --gpu` compiles and draws the real shader at the default size and again at 8 x 8**, with all its expectations (tints, grades, shapes, operations, strength, invert), and passes on this machine's card; the project compiles.

**Not verified in game:** the setting in the config screen and its tooltip, more than 4 shader effects and more than 4 masks on one effect after raising it and reloading the resources, and a shader pack (Complementary r5.8.1) after reloading it with a higher limit; the frame time of a form with many effects.

## 21. G9 research results ✅ (Mob and Label forms; read-only, plus one small fix)

**Verdict: both are feasible with the route of G2c and G6 (redraw the form with every layer replaced by the glint layer), so G10 implements them.** Neither needs a new program or a change of vertex format.

### Mob form (`MobFormRenderer`)
- The mob is drawn by the vanilla `EntityRenderDispatcher#render` into the shared provider (`renderEntity`), so a replay under `GlintVanillaPass` gives the glint of the whole mob, its layers (outer skin layers, armor, held items) included. The outer layer of a player skin is masked as in vanilla by the depth test equal (the first draw writes no depth on its transparent texels).
- **Order matters.** The vertices are written inside the animation scope (`MobAnimationRenderScope`, `MobPoseRenderContext`) but the layers are drawn when the provider is flushed, which today happens after the scope closes. The glint redraw has to run **inside** the scope (the pose and the animation values are only valid there) and after a flush of the first draw, or the glint layer would be drawn before the geometry it must match.
- **Layers to leave out of the redraw:** the vanilla glint layers (so the glint of an enchanted armor is not drawn twice and mixes with the modifier's), and also the shadow of the entity, the name tag and debug lines (`shadow`, `text`, `lines` layers), which `EntityRenderDispatcher#render` would otherwise draw too. `GlintLayers#isVanillaGlint` is widened to that set (the shadow is the one that would visibly go wrong).
- **Texture hijack.** The mob form binds its texture from a per-layer hook; `GlintVanillaPass#redraw` clears hooks before the replay, which is what the glint needs (its sampler must stay on the glint image).
- **Translucent mobs** (sorted faces or depth-only passes) are left out, as the equipment of soft forms was. Picking and the shadow pass draw no glint. The family is the entity one (scale 0.16, the armor glint program), which is what vanilla uses on mobs. `geometry_only` has no meaning (a mob has no limbs): the whole mob, armor included, gets the glint. The scope is Form only, as agreed.
- **Cost:** the entity is rendered twice per glint (animation values are read, not advanced, by the render, so the second pass cannot drift).

### Label form (`LabelFormRenderer`)
- The text is drawn by `TextRenderer#draw` into the shared provider with the vanilla text layers; the glyph quads write depth only on the pixels the text shader keeps (it discards the transparent ones), so the glint layer with depth equal lands **on the letters**, not on the quads, exactly like the glint on an armor.
- The replay re-runs the `draw` of the main text only (not its shadow text or the background plate, which the form draws separately), after the text was flushed. The family is the item one (scale 8): a glyph covers a small piece of the font atlas, so a larger pattern scale gives each letter a visible piece of the glint.
- The UV is the one of the font atlas, so the glint shimmers per glyph and `mapping`, `darkness`, `blend` and the image of the modifier do not apply (as for Block and Item). No glint with the colour effects that redraw the text (the redraw of a glow replaces its program) in the same pass; no glint in picking.

### Found while reading: a fix applied now
`RenderLayerMixin` hands every drawn buffer to the outline capture, so a **glint redraw of a form that also has an Outline** (the equipment of G2c, Block, Item, Structure of G6, and the mob and label to come) was captured into the silhouette mask in a format it does not expect. The capture is now skipped while a glint draw is in progress (`GlintContext#isActive`). Compiles; not seen in game (an outlined form with a glint on its equipment is the case to look at).

### What G10 does
Mob (Form scope, not translucent, with the order above) and Label (main text), each with the widened layer filter and the outline fix; verification in game with an outlined mob and a label with a shadow.

## 22. G10 implementation notes ✅ (Mob and Label forms)

**Mob form** (`MobFormRenderer`, Form scope).
- `MobDraw` carries the glint table (read in `render3D`; none for picking or for a translucent or tinted-translucent mob). In `drawMob`, in the plain branch (not the sorted or depth-only translucent ones), after `renderEntity` the new `drawGlint` runs **inside the animation and pose scope** of the draw: it flushes the first draw (`consumers.draw()`), then `GlintVanillaPass` replays `renderEntity` with the entity glint layer (scale 0.16, the armor glint program, which a pack replaces by its own) and flushes again.
- The replay leaves out the vanilla glint layers (so an enchanted armor of the mob is not drawn twice and its glint mixes with the modifier's) and **what is not geometry**: `GlintLayers#isNotGeometry` (the shadow of the entity, the name tag text, the debug lines, the leash, debug layers). `GlintVanillaPass` takes the layers to drop as a predicate (the Block, Item, Structure and equipment passes keep dropping only the glint).
- The per-layer hook of the mob that binds the skin is cleared by the replay (as every pass), which keeps the glint image in the first sampler. The whole mob, armor and held items included, gets the glint; the cost is a second render of the entity per glint layer.

**Label form** (`LabelFormRenderer`, Form scope).
- `drawGlint` replays the **main text** (the same `TextRenderer#draw` call, glyph colour irrelevant) as the item glint layer (scale 8: a glyph covers a small piece of the font atlas) and flushes it; the shadow text and the plate are not replayed. Both the single-line and the wrapped (several lines, with their anchoring) paths do it. The glyph quads write depth only on the pixels the text shader keeps, so the glint of depth equal lands on the letters.
- It reads the UV of the font atlas, like Block and Item: `mapping`, `darkness`, `blend` and the image of the modifier do not apply. No glint in picking.

**Limits.** Mob: none for a translucent mob (sorted faces), none in the Iris shadow pass; the `geometry_only` option has nothing to say. Label: a label drawn with the redraw of a glow or a luminous paint is not specially handled (the glint replays the plain text); the text of a label with the colour effects that change the program of the text keeps its own program and the glint is drawn over it.

**Checks:** the glint, colour and contract checks pass and the project compiles. Render code: only the game proves it.

**Verify in game (G10):**
1. A Mob form (a zombie, a player model, a skeleton): at the defaults it glints over its whole body; a player-model mob shows no glint on the transparent shell of its outer layer; its shadow on the floor, if drawn, has none; a mob with an enchanted armor keeps its own glint and mixes with the modifier's.
2. Speed, scale, angle and tint change it; two modifiers stack; a translucent mob has none and nothing breaks.
3. An outlined mob with a glint: the outline is the same as without the glint.
4. A Label with a glint: the letters (not boxes) shimmer, with their shadow and plate unchanged; a wrapped label with several lines, anchored differently.
5. With Complementary r5.8.1 and another pack: the glint appears on both.

## 23. G11 implementation notes ✅ (the Limb scope and the equipment a limb carries)

**State of the bone tree.** Nothing new had landed in the tree of the modifiers when this phase ran, so G11 is closed with what exists: the button under the tree ("Select limbs with geometry", section 15) was the option of the Limb scope, and this phase adds what was missing for the Limb scope to match the Form scope: the equipment that a limb carries.

**The rule.** A Limb-scope Glint reaches the armor, held items and head item that a limb **carries** when that limb has **no geometry of its own** (a bone that only places them) and is checked in the tree. Selecting a limb with geometry glints its mesh only: the equipment hosted by a geometry limb (armor is usually anchored on `body` or `head`) is not touched, which is what keeps the button, that checks the limbs with geometry, from putting a second glint on an enchanted armor. To glint a piece of equipment from the Limb scope, check the bone that carries it (the tree shows the bones without geometry as ordinary rows). The Form scope keeps its toggle (`geometry_only` off reaches all the equipment).

**How.**
- `GlintContext` holds which hosts the redraw in progress is for (`run(style, host, draw)`, `acceptsHost(bone)`; always true outside a glint redraw).
- `GlintEquipmentPass.render` now walks the layers of the table in stack order: a whole-form layer with `geometry_only` off redraws all the equipment; a Limb-scope layer redraws the equipment whose host bone it names and that has no geometry (`ModelFormDrawPipeline#hasGeometry`: cubes or meshes for a cubic model, weights on the mesh for a BOBJ one).
- The equipment draws honour the host: `renderItems` skips the slots hosted by other bones, `renderArmor` skips the armor anchored elsewhere, the head item is drawn only when the head bone is accepted (and the spyglass held at the eye with it).

**Limits:** a spyglass in use, drawn at the head bone, can glint with the head item when the Limb scope names the hand that holds it and not the head (the known edge of the spyglass path); the equipment of a soft form still gets no glint (G2c); the options the user plans to add to the tree for all modifiers are not part of this phase.

**Checks:** glint, colour and contract checks pass and the project compiles. Render code; only the game proves it.

**Verify in game (G11):**
1. A model with armor and a held item, Limb scope on a bone **with** geometry (the arm): the arm glints, the held item and the armor do not.
2. Check the bone that carries the held item (a bone without geometry): the held item glints and the arm does not (unless it is checked too).
3. The button "Select limbs with geometry" leaves the equipment alone; an enchanted armor keeps a single glint of its own.
4. Two Limb layers, one on the arm and one on the item bone, with different styles.
5. A BOBJ model with a held item: the same with weights.

## 24. G12 closure ✅

**What shipped.** An **Enchant Glint** modifier (Appearance, `bbs:enchant_glint`, scopes Form and Limb, no Replay) with the parameters `intensity`, `speed`, `scale`, `angle`, `phase`, `color_r/g/b/a`, `deterministic`, `darkness`, `texture` (keyed) and `blend`, `mapping`, `geometry_only` (stored), every keyed one a declared variable but the image; stacking without a cap; the setting `glint_follow_player_options`; and, riding on it, the colour limits (glow and luminous paint without a limit; the setting `color_effect_limit` for the shader).

| Form | Route | Notes |
|---|---|---|
| Model (cubic, BOBJ), Form and Limb | Own program without a pack (mask by skin alpha, glow in the dark, blend, form mapping, image); the glint program of the game with a pack | G2a-G4 |
| Armor, held items, head item of a model | Layer replacement on the shared provider | Form with `geometry_only` off, or a Limb layer on the bone that carries them (G2c, G11) |
| Block, Item, Structure | Layer replacement | G6 |
| Billboard, Video, Extruded, Framebuffer | Second draw with the same pass as the models | G7 |
| Mob, Label | Layer replacement (inside the animation scope; main text only) | G10 |
| Trail | Out of scope (not a solid form) | |

**Where it differs from a vanilla enchanted item, by decision:** on models the glint reads the space of the whole form (`mapping` Form, the default) so it flows across limbs; with `Model UV` or with a shader pack it reads the UV of the model as vanilla does. A shader pack always draws its own glint program (glow in the dark and blend are its own, `darkness` and `blend` have no effect there). Blocks, items, structures, mobs and labels always read the UV of their model.

**Known limits (collected).** No glint with No shading; none on the equipment of a soft form, on a soft structure, on the block entities of a structure, on a translucent mob; none in the editor preview of the Block, Item, Structure, Billboard, Extruded and Framebuffer forms; the image of the modifier is not used on the equipment; the per-bone textures of a model are masked by its main texture; a spyglass in use can glint with the head item under the Limb scope; dyed leather armor glints twice where its two shells overlap; changing `color_effect_limit` applies after reloading the resources.

**Translations.** Every string is in the 22 languages; none was reviewed by a native speaker (least certain: ur, th, fa, he, az, ar). The parity report still lists keys missing in other languages that are not from this series.

**Checks that pass:** `check_glint.py`, `check_modifier_type_contract.py`, `check_outline.py`, `check_color_modifiers.py`, `check_color_migration.py`, `check_color_effects.py --gpu` (the real colour shader at the default and at an 8 x 8 size), and `compileClientJava`.

### Final in-game checklist (everything is unverified in game)
1. **Start-up:** no GLSL error for `enchant_glint` or the colour shaders in the log; the modifier appears in the menu under Appearance with its icon.
2. **Model, Form scope:** a player skin shows the glint inside the visible skin only, flowing across limbs; `Mapping` Model UV restarts it per face; speed, scale, angle, phase, intensity, tint, `deterministic` (play, pause, restart) and the image behave; `Glow in the dark` and `Blend` change it without a pack.
3. **Model, Limb scope:** the same pattern on the checked limbs only; the button "Select limbs with geometry"; a BOBJ model; two layers stack; a limb that carries an item or armor (G11) and the toggle "Only limbs with geometry" of the Form scope (G2c).
4. **Other forms:** Block, Item (with and without an enchanted stack), Structure, Billboard (with a transparent PNG), Video, Extruded, Framebuffer, Mob (with an outline too) and Label (single and wrapped).
5. **Shader packs:** Complementary Reimagined r5.8.1 and at least one more pack: the glint shows, glows as the pack's enchanted items do, and nothing is drawn twice.
6. **Soft and queued draws:** a translucent form fades its glint; picking, the shadow pass and No shading draw none and break nothing.
7. **Settings:** `glint_follow_player_options` (speed and strength of the player's accessibility options against the vanilla defaults) and `color_effect_limit` (more than 4 effects and masks after F3 + T; a shader pack reloaded with it).
8. **Languages:** switch the language and read the labels, tooltips and settings of the series (the `*` marker on `Glow in the dark` and `Blend`).

## 25. Fix: the glint changed with the viewing angle (form mapping)

**Symptom (in game):** looking at a form from the side, the glint of the own program stretched into lines instead of keeping its pattern, unlike the vanilla glint.

**Cause.** The form mapping blends three projections by the normal of the surface. The normal reaches the program in the space of the stack of the form (`NormalMat` is the normal matrix of the stack, which carries no view rotation), but `enchant_glint.vsh` treated it as a view-space normal and took it to the form with the rotation of `ViewToForm`, which includes the inverse of the camera. The normal was therefore rotated by the camera, so the blend of the three planes changed as the camera turned and, at some angles, put all the weight on a projection that is edge-on to the surface: lines. The position was right (`ViewToForm` takes a view position to the form space whatever the camera); only the normal was wrong.

**Fix.** The normal is taken to the form space by undoing the stack of the form only: new uniform `RootNormalInv` (the inverse of the normal matrix of the stack of the form, set by `GlintModelPass` with an identity fallback if it is singular), used as `formNormal = RootNormalInv * (NormalMat * Normal)`. The pattern now depends on the surface and not on the camera, which is what the vanilla glint does. The same program serves the models and the flat forms, so the fix covers both. Compiles; the GLSL is compiled when the game starts.

**Verify in game:** turn around a form with the Form mapping and look at it from every side and from above: the glint keeps its pattern; compare with `Mapping` Model UV.

## 26. Fixes and improvements after the in-game test (UX round)

**Glint.**
- **Remove the texture:** an X icon next to "Pick texture" in the Texture section. In the form editor it clears the stored image; in a film or a state it keys "no image" at the playhead, which is the image of vanilla.
- **Hue and rainbow:** three new keyed parameters, all declared variables (3 new descriptions in the 22 languages; the names reuse the Color Grade "Hue" and the Outline "Rainbow" and "Speed" labels). `hue` turns the hue of the tint in degrees and is circular, so animating it from 0 to 360 goes through the whole spectrum instead of blending the two colors (the effect of the hue of the Color Grade); a grey or white tint has no hue to turn. `rainbow` (held between keys) replaces the tint by a full-saturation hue that goes through the spectrum `rainbow_speed` times a second (default 0.25) and keeps the alpha of the color, on the clock of the glint (wall or tick). The pure math is `GlintColor`, tested in `check_glint.py`.
- **No limits in the UI:** intensity, speed, scale, angle and phase are free trackpads with no `limit`, and the style no longer clamps them (only the glint cannot be negative and the scale cannot be zero; the hue and the phase keep a very large bound). The stored parameters use the full float range.

**Bone tree of every Limb-scope modifier (the widget `UIModifierLimbSelector`, now measuring itself, so there are no gaps).**
- **Eye above the list, right half:** closed by default ("Show hidden bones"), open lists the bones the form hides in its configuration (the `body` of the player form, for example) so they can be checked. Closing it again does not uncheck them: their targets stay and only the rows are left out.
- **Four icons below, sharing the width in equal parts:** select all bones, deselect all bones, select limbs with geometry (a BOBJ model: with weights) and deselect limbs with geometry (red tint). They work on the rows shown now (so hidden bones only when the eye is open), are additive (the geometry buttons add or remove only the geometry limbs; the `self` row of the form and lost targets are not touched by the "all" buttons) and write the targets the usual way (stored in the form editor, keyed weights in a film). They replace the glint's own button, whose strings were removed; the geometry test moved to the base panel (`hasGeometry`).

**Scroll jump.** Checking a bone sent the inspector to the top. The exact trigger was not reproduced here; the panel now remembers the scroll of its scroll view before a change of the bone tree (a check, the focus of a row, the new buttons, the eye, the choice of a form of the tree) and puts it back right after and once more on the next frame (`keepScroll`), which covers a layout pass that clamps it while the content is measured again. If the jump still happens in some case, the case is what is needed to find the real cause.

**Console error with the first keyframe of a modifier track.** `latest.log` showed `IllegalStateException: Property by path .../modifier_keyframes/instances/<id>/expanded/enabled can't be found!` on the server thread: the client sends the new value of a channel it has just created and the server copy of the film does not have that channel yet. `ActionPlayer#syncData` now ignores a path the server does not have (the channel reaches the server whole with the next save); nothing changed in the game, only the error is gone.

**Checks:** `check_glint.py` (new limits and the tint), the contract, outline and colour checks pass; the project compiles.

**Verify in game:** the X next to the texture (stored and keyed); hue from 0 to 360 between two keys goes through the spectrum; the rainbow toggle and its speed; typing large values in intensity, speed, scale and angle; the eye on the player form shows `body` and its check survives closing the eye; the four icons (evenly spaced, tooltips, additive behavior); selecting bones keeps the scroll of the panel; adding a keyframe to an empty Shake track writes nothing to the console.

## 27. Second UX round: the X of the textures, the intensity, the "Limbs" section

**Why the X did nothing in the film.** The timeline sink ignored a write of `null` (a track of images cannot hold it), so removing the image of a keyed track wrote nothing.

**The X of an image, now (Glint and Color Mask, in the parent keyframe panel).** In the form editor it clears the stored image. In a film or a state the sink's new `clearLink(param)` acts on the key at the tick of the panel: if that key is the **only** one of the texture track it is **removed** (the track has no keys and falls back to the default image); if other keys remain it becomes a key with the **"default image" value** (`ModifierLinks.NONE`, `bbs:default_image`), which the resolution turns back into `null` (the glint of vanilla, no image for a mask), so the key stays and the animation around it is not broken. Undo and redo go through the same cache and submit as any other edit of the timeline.

**The same X on the child keyframe of the texture track.** The editor of a link key (`UILinkKeyframeFactory`) shows an X beside "Pick texture" when the track belongs to the modifiers timeline (`UIKeyframes#defaultLink`, set by `UIModifiersTimelineView`); it never deletes the key, it changes its image to the default one. The editors of image tracks elsewhere (form textures, clips) are unchanged. The string of the tooltip is shared now (`modifiers.clear_texture`), and the Color Mask texture row has its X too; any future modifier with an image picks up the key of the track and the editor for free and only needs the X in its panel.

**Intensity.** The trackpad has a minimum of 0 and no maximum (the stored value and the style already clamped below 0). A glint with intensity 0 is not visible for the table (`GlintStyle#isVisible`, `GlintTable#contribute`), so no layer, no pass, no redraw is made; it needed no change. The scroll of the glint is a function of the clock (wall or tick), not an accumulation, so when the intensity goes up again the pattern is where the time says it is, in both modes.

**The "Limbs" section.** The bone tree widget (forms, bones, the eye and the four icons) is wrapped in a foldable section titled like the scope (`UIModifierPanel#limbSection`, the same `UISection` of the other groups, remembering open or closed), so the title no longer floats away from the widget and the zone can be collapsed. The Shake panel, which adds a row after the tree, and the weight row follow the section.

**Checks:** `check_glint.py` (the key with no image), the contract, outline, colour and migration checks pass; the project compiles.

**Verify in game:** in a film, a texture track with one key: the X removes it and the glint goes back to the default image; with two keys: the X leaves the key with the default image and the other key unchanged; the X in the keyframe editor of the child track changes that key to the default image; the same in the Color Mask; intensity cannot go below 0 and accepts large values, and bringing it from 0 up shows the pattern where the clock is; the "Limbs" section folds, titled and with no gap.

## 28. Animatable scope (like the Shake)

**Problem.** The scope of the glint was one stored value, so changing it in one parent keyframe changed it in all of them.

**Fix.** `GlintModifierType#supportsKeyedScopeWeights()` is now true, so the panel keys the scope in a film as the Shake does (the `scope/form` and `scope/limb` channels). `GlintModifier#contributeGlint` reads both weights with `ModifierScopeWeights`: each one above the epsilon contributes its own layer, with a `LimbReach` read as that scope (new overload `LimbReach.of(modifier, env, prefix, scope)`) and the intensity scaled by the weight (`GlintStyle#weighted`). A form to limb change is a crossfade; both at once reach the form and its limbs. Without keys (form editor, `maps == null`) the stored scope is read as before.

**Verify in game:** in a film, key Form in a parent keyframe and Limb in another and play through them; the form editor keeps the stored scope.

## 29. Keys hold backward (every modifier)

**Problem.** Before its first key a keyed scope (`scope/form`, `scope/limb`) went back to the stored default, while every other channel holds its first key backward. A lone key therefore applied only from its tick on.

**Cause.** `ModifierScopeWeights#resolveScopeChannel` and the pre-first branch of `ModifierAmountScopeMti` returned the fallback before the first key (a rule written so a lone Form key would not force Form on earlier Limb-only ticks). Both are shared by every modifier with a keyed scope (Shake, Color, Outline, Glint...), so the fix is global.

**Fix.** Both read the channel as is: the first key holds backward and only a second key makes the value change. The parameters (intensity, color, enabled...) already behaved like this.

**Verify in game:** one key on any parameter or scope of a modifier in a film changes the whole timeline, before and after the key; a second key interpolates between them.

## 30. Common key header on an expanded parent key

**Problem.** With the track expanded, the parent (package) key showed only the modifier inspector: tick, forced duration, interpolation and the rest of the common header of a key were gone.

**Fix.** `UIModifiersTimelineView#createKeyframeEditor` now builds the usual key factory for the package key too (value field hidden, as in the collapsed track) and puts the common-chrome inspector inside its scroll. Applies to every modifier, not only the Glint.

**Verify in game:** expand a track, select the parent key: tick, duration and interpolation are editable and the inspector is below them.

## 31. Timeline polish (labels, menus, undo, selection)

- **Long names:** the title of a group row is cut with an ellipsis before the icons at the right (fold arrow, ownership icon, eye and padlock). New `IKeyframeTrackHeaderChrome#trailingWidth`, implemented by `ModifierTrackHeaderChrome`; `UIKeyframeDopeSheet#renderGroupLabel` limits the label as the sheet labels already were.
- **"Edit track":** the context entry shows the name the timeline shows (`sheet.title`) instead of the path with the instance id.
- **Red "Remove":** `ColorfulContextAction` kept the alpha of the color it was given (`Colors.RED` is opaque), so the layers that OR their own alpha were painted solid. It keeps only the RGB now, which also fixes the other menus that pass an opaque color.
- **Undo of "Clear keys":** an undo swaps the channel objects, and the sheets kept the old ones until the track was folded. `ModifierKeyframeMaps#channelIdentityDigest` goes into the fingerprint of the view, so the sheets are rebuilt at once.
- **Select left/right:** `KeyframeSelection#after` tolerates float noise between the keys of one column (0.001 tick) and `UIKeyframes` snaps the cursor to a key column when it is within 4 pixels, so the keys of the column under the cursor are included. Applies to every keyframe view.

**Verify in game:** a long modifier name (ellipsis, no overlap with the icons, with the eye/padlock on); right click on a child track (short name); "Remove" with the red bar and gradient; Clear keys then Ctrl+Z (keys back without folding); select left/right with the cursor on a key column.

## 32. The scope button follows the keyed scope

**Problem.** The scope button and the chrome it drives (bone tree, component mask) read the stored scope, which is one value for the whole modifier, so in a film every parent key showed the scope last written even though the keyed weights (`scope/form`, `scope/limb`) were different.

**Fix.** `UIModifierPanel#displayedScope` returns, for a type that keys its scope on a keyed host, the scope the weights give at the playhead (Limb when its weight is above the epsilon and not below the Form one, Form otherwise); the label, the chrome and the cycle start from it. The form editor and the types that do not key their scope keep showing the stored one. Shared panel, so it applies to every type with `supportsKeyedScopeWeights()` (Glint, Shake, Variables).

**Other modifiers.** Color, Outline and Trail offer Form and Limb but do not key the scope (no mask options, so `supportsKeyedScopeWeights()` is false and their reach reads the stored scope): changing it in one key changes it everywhere, as the Glint did before section 28. Not changed here.

## 33. Scroll of the inspector kept for good

**Cause found.** Checking a bone writes a target channel, which changes the fingerprint of the timeline view; the view then rebuilds the sheets and mounts a **new** side panel for the same key (`pickKeyframe`), and a new panel starts at the top. The `keepScroll` of section 26 only fixed the scroll of the panel that was being changed, so it could not help once the panel was replaced (which is why it worked on some checks and not on others).

**Fix.** `UIModifiersTimelineView#keepInspectorScroll` reads the scroll of the mounted side panel every frame and, when a new panel of the same modifier is mounted, puts it back for six frames (the content is measured after the first one and would clamp it). `UIKeyframeEditor#getEditPanel` exposes the panel. The panel's own `keepScroll` now also holds for six frames instead of two (form editor).

**Verify in game:** in a film and in the form editor, scroll the inspector down, check bones one after another and use the eye and the four icons: the scroll stays.

**Follow-up (one frame at the top).** The new panel was drawn once before the scroll took hold, because it was clamped against content not yet measured. `keepInspectorScroll` now calls `panel.resize()` when it detects the new panel and also sets the scroll again from the `preRender` callback of the scroll view (right before it draws, after the frame has laid the content out), for the same six frames.

**Follow-up (weight row for one frame).** The side panel that replaces the old one after a check has no focused bone, so the weight row seen on the clicked bone disappeared and the bone lost its focus. The view now remembers the focused bone of the panel that is about to be replaced (`mountedInspectorFocus`, read when the sheets are rebuilt) and gives it to the new panel of the same modifier during the same six frames (`UIModifierPanel#restoreFocusedLimb`), so the clicked bone stays focused and its weight stays shown.

## 34. The scope button shows the scope chosen at the key

Section 32 compared the blended weights at the playhead (Limb when it was not below Form), which could not show a Form scope chosen on purpose. `UIModifierPanel#displayedScope` now takes the scope key that holds at the playhead (the last one at or before it, or the first one when the playhead is before all of them, as the keys hold backward) and reads the scope written there: one weight on gives that scope; both on, both off, or no keys keep the stored scope. The button writes exactly one weight on, so each parent key shows what was chosen on it. The stored scope is still needed (it is what the form editor, the rules and the types that do not key their scope read), so the change of section 32 was kept and only its rule was replaced.

## 35. Scroll adopted when the panel is mounted

Choosing another key mounts the new side panel in the middle of a frame (after `keepInspectorScroll` already ran for it), so the panel was drawn once at the top and only the next frame gave it the scroll. `UIKeyframeEditor` now calls a `mountListener` right after it mounts and lays out a panel, and `UIModifiersTimelineView#adoptInspectorPanel` gives it the scroll (and the bone focus when it is the same modifier) there, before anything is drawn. It applies when both panels show the same inspector (a modifier of the same type); the per-frame check stays as a fallback and keeps the scroll for six frames.

**Verify in game:** scroll the inspector, then select a key of another modifier of the same type (and another key of the same one): no frame at the top.

## 36. Title and description on the inspector row of a modifier

The row of the inspector that held only the "?" now has, at its left, the icon of the modifier (with its accent color), its name and ` · ` plus the first 8 characters of its id, as the stack list shows them (`UIModifierTitle`, mounted by `UIModifierInspectorFrame`; the id is cut first and then the name when the row is narrow). Hovering the title shows a 2-3 line summary of the type: `IModifierClientDescriptor#getDescription` (default: the key `bbs.ui.forms.editors.modifiers.type_descriptions.<typeId>`), so every descriptor, present and future, gets it by adding one string. Eleven descriptions (Color Alpha, Glow, Grade, Mask, Paint, Tint, Enchant Glint, Outline, Shake, Trail, Variables) in the 22 languages.

**Verify in game:** the title in the parent key inspector of every modifier, the tooltip, a narrow panel (cut with an ellipsis), the language switch. Translations were written by the assistant and not reviewed by native speakers; the ones to look at first are Thai, Urdu, Persian, Hebrew, Azerbaijani, Hungarian and Vietnamese.

**Follow-up (section 36).** The title row is drawn like the colored entries of the context menus: a bar at the left and a gradient of the accent color along the whole row (stronger on hover), and the icon is white instead of tinted (`UIModifierTitle` is now the full row; the "?" sits over it). New setting `modifiers.inspector_title_on_top` (`BBSSettings#modifiersInspectorTitleOnTop`, **on by default** for now, as a trial): the row is mounted before the inspector instead of after it; read when the frame mounts, so a change shows in the inspectors opened afterwards. Name and comment in the 22 languages (unreviewed by native speakers, like section 36).

**Follow-up (film editor).** In the side panel of a key the inspector goes under the generic header (tick, forced duration, key color...), so the title row was in the middle of the panel. With `inspector_title_on_top` on, `UIModifiersTimelineView#addInspectorToFactory` takes the row out of the frame (`UIModifierInspectorFrame#detachTitleRow`; the "?" keeps swapping the content of the frame) and prepends it to the scroll of the key panel, above the header. The form editor keeps the row at the top of its inspector, which was already right.

## 37. Alt + hover shows a cut track name in full

In the dope sheet, holding Alt with the cursor on a row, **inside the column of the names**, and with its name cut by an ellipsis, draws that row again from the left edge to the right until the whole name fits (an opaque background with the color bar and gradient of the track, over the keys), as long as Alt is held. It does nothing for a name that is not cut or when the cursor is over the keys. `UIKeyframeDopeSheet#markExpandedLabel` records the row while the labels are drawn (sheets and groups) and `renderExpandedLabel` draws it last, in `postRender`, unclipped. The icons at the right of the row are hidden under it while it is open. It lives in the shared dope sheet, so every timeline that uses it (replays, channels, modifiers) has it.

**Verify in game:** a modifier with a long name, Alt over its row in the name column (the name shows in full), Alt over the keys (nothing), Alt released (back to normal), a group row and a child row.

**Follow-up (icons stay visible).** The expanded row was a plain background plus the name, so every icon of the row was hidden under it. `renderExpandedLabel` now draws an opaque base and then draws the **same row** with the same code (`renderSheetLabel` / `renderGroupLabel`) with a wider label strip, so the left icons, the fold arrow, the ownership and state icons and the track icon are all drawn, the right ones at the new right edge. The wider strip is only a drawing: the clicks still use the normal width, so the icons that moved to the right edge are not clickable while Alt is held (the ones in the normal column still are).

## Trail copies and the wall clock of the glint

By default a glint runs on the wall clock, so every copy of a Trail showed the same scroll, rotation and rainbow. Now a copy puts that clock back by how far its Glint modifier is behind the tick of the original (`realTick - env.tick()`, in seconds): the delay goes into the phase of the style (`GlintStyle#delayed`), applied per layer when the table is collected (`GlintPlayback`, `GlintTable#delayFrom`). The frames of the copies carry the tick of the original (`ModifierPlaybackFrame#realTick`, set by `TrailCopies.ShiftedFrames` in live forms and by `FilmModifierPlayback#setRealTick` in films). A Glint after the Trail reads the current tick, so it has no delay. The deterministic mode is not touched (it already reads the tick of the copy). Not verified in game.

## Structure forms and the Form mapping

A structure was drawn only through the glint layer of vanilla, which reads the UV of the atlas: every block got its own tiny piece of the pattern whatever the mapping. `GlintAtlasPass` now draws a style with the Form mapping through the own program of the glint (the one of the models, `GlintModelPass#layer`, family ENTITY), with the structure replayed under the layers it asks for and the program, the glint image, the atlas (mask) and an identity `NormalMat` put on each layer by `GlintAtlasPass#setup` (the vertices are already in the space of the stack). A style with the UV mapping, a shader pack, or no own program keeps the vanilla layer. The structure is drawn once per style, so a double glint was not found in the code; the stronger look came from sampling the glint texture with atlas UVs. Compiled, not verified in game.

The same pass (renamed `GlintAtlasPass`) now serves the block form (`BlockFormRenderer`), which drew only the vanilla layer too. A tall plant or a door is two block forms (one state each, `renderBlockAsEntity` draws one half), so the Form mapping covers the half the form is; the two halves are separate forms and each has its own space. Compiled, not verified in game.

The UV mapping of structure and block forms now uses the ENTITY family (scale 0.16, the entity glint layer), like the models, instead of ITEM (scale 8), so both mappings and all forms with limbs share the scale of the pattern. The polygon offset of the own program is (-1, -5). Not verified in game.

## Size of the UV mapping

The pattern of the UV mapping had a size that depended on the UV of each surface (a sliver of an atlas for blocks, the whole image for a billboard or an emoticon, a face for a skin), so changing the mapping changed the scale drastically. The fragment shader of the own program (`enchant_glint.fsh`) now reads how many units of the form one unit of UV covers from the derivatives of both (`dFdx`/`dFdy` of the form position and the UV), and scales the UV by it: the UV mapping keeps its per-face pieces but has the same size per block as the Form mapping. The structure and block forms use the own program for both mappings (the atlas width factor of `GlintAtlasPass#uvScaled` only remains for a shader pack, which uses the layer of vanilla). The item, label and mob forms draw through the layers of vanilla and are not changed. Not verified in game.

The shimmer of the UV mapping on structure and block forms was not a depth problem (it only happened with the UV branch of the same program and the same offset as the Form mapping): the size factor read from the derivatives has about one percent of noise per pixel (differences of UV values far from zero), multiplied by the coordinate. The factor is now put on a grid of 1/8 octave. Not verified in game.

The own program drawn over structure and block forms culls back faces (`GlintAtlasPass#setup`), as the first draw does; with culling off, the glint showed on the hidden faces of the leaves seen through the holes of their texture. Not verified in game.

The outline of the glint on the edge of the texels of the leaves (UV mapping only) came from the size factor of the UV mapping: it was read from the derivatives after the discard of the transparent texels, and the derivatives of a pixel next to a discarded one are not defined. They are now read at the start of `main`. Back faces were already culled in that mapping (the cull is set by `GlintAtlasPass#setup` for both). Not verified in game.

## Form mapping under a shader pack (structure and block forms)

Iris does not run the own program of the glint in its world passes (the glint disappeared), so with a pack the glint stays on the layer of vanilla, which the pack replaces by its own and which only reads the UV. For the Form mapping, `GlintAtlasPass` wraps the buffer of that layer in `GlintFormUvConsumer`, which replaces the UV of every vertex by its position in the space of the form (the stack of the form inverted), projected on the plane of the dominant axis of its normal, two units per block as in the shader. Faces take one projection each (no blend between axes). The UV mapping keeps the atlas factor of `uvScaled`. Other forms (models, billboards, emoticons, items) keep the UV of the pack. Not verified in game with a pack.

The glint of the models, billboards, emoticons and the rest of the forms drawn by `GlintModelPass` under a shader pack (layer of vanilla, UV as it comes) is sized by `GlintUvScale`: the scale is multiplied by the width of the texture over 8 (16 pixels per block), the estimate of what the own program reads from the derivatives. Both mappings read the UV there (the Form mapping of those forms is not possible under a pack), so a form whose texture does not follow 16 pixels per block only gets an approximation. `GlintAtlasPass` uses the same helper. Not verified in game with a pack.

Billboard and extruded forms give the Form mapping under a shader pack too: when the layer of the game draws their glint with the Form mapping (`GlintModelPass#isFormUv`, only inside `supportingFormUv`), the billboard writes the position on its quad as the UV and the extruded form draws `ModelVAO#formUv()` (the same geometry with `ModelVAOData#withFormUv()` as UV, kept by the extruder and made on first use). Positions are the local ones of the mesh, projected on the plane of the dominant axis of the normal, two units per block. Models and emoticons (BOBJ/cubic VAOs with skinning and per-limb spaces) are not done: they keep the UV, sized by the texture. Not verified in game with a pack.

BOBJ models (the emoticons) give the Form mapping under a shader pack too: `BOBJModelVAO` uploads on first use a buffer with the rest-pose positions of the mesh as UV (`ModelVAOData#formUv`, dominant axis of the normal, two units per block) and the glint draw reads it instead of the UV when `GlintModelPass#isFormUv` (the model form wraps the glint in `supportingFormUv` for a BOBJ model). All the limbs share the space of the armature, so the pattern is continuous between them, but it is attached to the mesh and does not follow the pose. Cubic models are not done (each limb has its own space). Not verified in game with a pack.

## Limbs with geometry in a BOBJ model

"Select limbs with geometry" counted a BOBJ bone with any weight, so the anchor of an emoticon (a parent with stray weights between 0.01 and 0.04 on a few vertices) was selected. The modifiers category of the settings has now `geometry_min_weight` (default 0.05, 0 to 1): a bone counts as a limb with geometry when some vertex takes at least that weight from it (`BOBJModel#boneHasWeightOf`, the strongest weight of each bone is computed once). `UIModifierPanel#hasGeometry` reads the setting; `boneDeformsMesh` is unchanged for the IK and the armor anchors. Not verified in game.

## Mob forms

A mob form draws a vanilla entity through vertex consumers and the layer of the game, which reads the UV: both mappings looked like the UV one (a piece of the pattern per part). `MobFormRenderer#drawGlint` now wraps the buffer of the layer in `GlintFormUvConsumer` for a Form mapping (`GlintContext#isFormMapping`): the vertices get their place in the space of the form (the stack the entity is drawn from, inverted), projected on the plane of the dominant axis of the normal. The glint layer is the soft one (less-or-equal) because the entity layer is pulled toward the camera. The UV mapping is as it was. Not verified in game.

The glint of a mob form is also drawn when the mob is translucent (the copies of a Trail, a form with opacity), in the sorted and the depth-first paths and in the queued draw, faded by the opacity (`MobFormRenderer`): before, a translucent mob had no glint. Not verified in game.

## Mob forms: custom image and the own program (limits)

The glint of a mob form is drawn with the own program of the glint when it is available (`MobFormRenderer#drawOwnGlint`, `GlintAtlasPass#renderOwn`): every layer of the mob is replayed with it, the mask is the texture that layer binds, and what is not geometry and the vanilla glint of the armor are dropped. So the image of the modifier (custom texture), the Form mapping with the blend of three projections, the blend and the darkness work as on the models. With a shader pack the layer of vanilla is used (UV only, no custom image).

**Limits (all forms alike).** The glint on the **wall clock** (the default, not deterministic) is not held by a Step on any form: it has no tick to step. Only the **deterministic** glint reads the stepped tick of the modifier. Not verified in game.

## The wall-clock glint and the Step Interpolation

The limit written above (the wall-clock glint is not held by a Step) is lifted. The wall clock has no tick, so the glint is put back by how far the time of its modifier is behind the real one: `reference - env.tick()` seconds (`reference` is the tick of the original for a Trail copy, the tick of the frame otherwise), through the same phase delay the copies use (`GlintPlayback#collect`, `GlintStyle#delayed`). `env.tick()` is the tick after the Steps that come *before* the glint in the stack (`StepTimeline#formTime`: the Pose and Properties groups), so the order of the stack decides, as for every modifier: a Step after the glint does not hold it, and with no Step the delay is zero and nothing changes. The glint then advances with the step, at the rate of the ticks, and the deterministic glint is untouched. It is the same code for every form type (model, mob, billboard, block, structure...). Not verified in game.

**Paused film and scrubbing (limit of the wall-clock glint).** The wall-clock glint follows a Step only while the time of the film moves: the delay it gets is `reference - env.tick()`, a function of the film tick, and the wall clock keeps running. With the film paused the tick (and so the delay) is constant and the glint keeps moving at its own speed; when the film is scrubbed the glint does not follow. That is what "not deterministic" means, on every form alike (checked in a film with a Step before the glint). A glint that has to pause and scrub with the film is the **deterministic** one, whose time is the tick of the modifier. Making the wall clock stop with the film would turn it into the deterministic one.

## The glint over translucent forms and limbs under a shader pack (fixed)

**Symptom.** Under a shader pack (every Complementary version seen, Euphoria Patches included) the glint drawn over a translucent surface (a form under full opacity, a limb with an opacity of its own, a translucent Geometry outline, a translucent billboard) came out dark, or with its pattern in what looked like inverted colors, and the darkness grew with the intensity of the glint. Without a shader pack, and over opaque surfaces, the glint was right.

**Cause.** Iris holds the blend while the programs of the pack are applied: `BlendModeStorage#overrideBlend` and also `#overrideBufferBlend` (the `blend.<program>.colortexN=off` lines of Complementary, which every entity and glint program has) set `blendLocked`, and a mixin of Iris on `GlStateManager` leaves the calls that change the blend with no effect while it is set; `ExtendedShader#clear` lets it go. In a translucent pass the hold came with alpha blending, so the `RenderSystem.blendFuncSeparate(SRC_COLOR, ONE, ZERO, ONE)` of the glint did nothing: the glint was drawn with alpha blending and replaced the color under it by its own alpha (the strength of the glint reaches the pack as the alpha of its color), hence the darkness growing with the intensity. Releasing the hold before the glint (`BlendModeStorage#restoreBlend` in `GlintModelPass#vanilla`) did not help: the hold is taken again when each draw binds its program, after the scope of the glint.

**Fix.** `GlintModelPass#beforeDraw` and `#afterDraw`, around each draw of the glint with the program of the game (while `layerOfGame` is set): the additive blend is set with the call of OpenGL itself, which the hold does not reach, right before the draw and after the bind of the program, the blend is switched on in case the hold left it off, and both are given back after the draw (so the cache of `GlStateManager` stays true). The VAO of the mod call them around their draws (`ModelVAO`, `BOBJModelVAO`), and the draws of the game (quads of the flat forms, meshes, layers) get them from `GlStateManagerMixin`. The glint fades with the alpha of each limb (cubic) and of each bone (BOBJ), and the glint of a translucent flat form is cut by its image (`GlintAlphaMask`, with the matrix of its quad for the Form mapping).

**What was tried before the cause was found** (all reverted): a fade in the glint program of the pack; closing the other draw buffers of the glint; the own program of the glint in the pass of the pack (Iris locks the color of the programs that are not its own, `DepthColorStorage`, and the target bound is the one of the game); the entity program of the pack with the emission boost (dark translucent billboards); the own program after the pack composed the frame (commit `ed790a9f7`, reverted in `444d8254d`: it worked for limbs, with no light nor bloom of the pack); turning the color of the glint around (it was not an inversion: the result depended on the surface).

**Limits.** The override by buffer of a pack that gives the glint program a blend mode of its own for a buffer (not only `off`) is replaced by the global blend of the glint for the length of its draw; no pack seen does it.
