# Particle form and modifiers — blueprint

> **Status:** **P0 ✅ (read-only research, section 9). P1 ✅ (blend and advisory notice, section 10 and 10.1; in-game verification pending). P2 ✅ (read-only, section 11). P3 ✅ (Step, section 12; in-game verification pending). P4 ✅ (colour on the CPU, section 13; in-game verification pending). P5 ✅ (mask by centre, section 14; in-game verification pending). P6 ✅ (glow and luminous, section 15; in-game verification pending). P5b ✅ (texture masks on the CPU, section 16; in-game verification pending). P7 ✅ (masks inside each particle, section 17; in-game verification pending). P8 ✅ (glint, section 18; in-game verification pending). P9 ✅ (closure, section 19). Every phase is implemented and compiled; none has been run in game.** Written from a design conversation and a read-only pass over this repo and over BBS CML Edition 2.2 (`ElGatoPro300/BBS-CML-EDITION`, `master`). The 2.2 facts come from reading its `ParticleEmitter` and `ParticleFormRenderer` through a summarising fetch: treat each 2.2 line as "to confirm in P0", not as a quote.
> Related: [how-to-modifier.md](how-to-modifier.md) (authoring contract), [modifier-effects-architecture-blueprint.md](modifier-effects-architecture-blueprint.md) (capabilities), [step-interpolation-modifier-blueprint.md](step-interpolation-modifier-blueprint.md) (Step, live hold), [color-modifiers-blueprint.md](color-modifiers-blueprint.md) (Tint, Grade, Paint, Glow, Color Mask), [enchant-glint-modifier-blueprint.md](enchant-glint-modifier-blueprint.md) (Glint and its mapping), [modifiers-instances-variables-trail-blueprint.md](modifiers-instances-variables-trail-blueprint.md) (Variables, Trail).

## 1. Problem

A `ParticleForm` can carry modifiers in the data, and the picker lets the user add any of them, but **none acts on it**: `ParticleFormRenderer` never reads the colour plan, the glint or the Step hold that Billboard, Label, Mob and the other forms read. The user sees a modifier that does nothing. The goal is to make the modifiers that make sense for a particle effect work, to block the ones that cannot, and to say why.

## 2. What exists today

### 2.1 In 3.0 (this repo)

| Piece | Where | Why it matters |
|---|---|---|
| Form | `ParticleForm`: `effect`, `paused`, `texture`, `user1..user6` (float properties). No pose, no rig. The base `Form` has `hitbox`, `hitboxWidth`, `hitboxHeight` (invisible in the UI, default 0.5 x 1.8). | Variables can bind to the six floats. The hitbox gives the FORM bounds for masks. |
| Renderer | `ParticleFormRenderer`: `ensureEmitter`, `render3D` (matrix, camera, `emitter.render(...)`), `tick` (`emitter.update()`). | The single place to hook every modifier. It is `ITickable`, so it has a per-tick clock. |
| Emitter | `ParticleEmitter.render`: every particle of the emitter goes into **one** `BufferBuilder` of triangles, then one `BufferRenderer.drawWithGlobalProgram`. Per particle: `setEmitterVariables`, `setParticleVariables`, then each `IComponentParticleRender`. | No per-particle `RenderLayer`, no vertex consumer: modifiers must act on the per-particle colour/light or on a second buffer. |
| Colour of a particle | `ParticleComponentAppearanceTinting` (sorting index -10) writes `particle.r,g,b,a` before the billboard component writes the quad. | The place to apply a colour modifier: after the tint, before the billboard. |
| Blend | `ParticleEmitter.render` calls `RenderSystem.disableBlend()` before the draw. `git log -L` shows the line **since the first commit** of this repo (the later fix only wrapped the draw in `endNullable`). No commit explains it. | A particle with alpha below 1 does not mix with what is behind it. The Alpha modifier would show nothing. |
| Sorting / soft queue | None. Particles are drawn in the order of `emitter.particles` (spawn order); `ParticleFormRenderer` does not use `SoftFlatDraw`. (`getSortingIndex` orders **components**, not particles.) | Decision D-P2. |
| Colour plan | `ColorModifierPlans.planOf(form)` (`effects/color/render`), used by Billboard, Label, Mob, Block, Item... `ColorMaskVolume.weight(x, y, z, bounds)` is pure Java. | Reusable as is for the plan and for the CPU mask weight. |
| Step | `StepLiveHold` holds position and angles of an entity; `StepClock` (pure) gives the stepped tick; S6 to S8 hold mobs and models. | The clock is reusable; the hold of a particle emitter is new (section 5, P3). |
| Compatibility gate | `FormCapabilities(formTypeId, hasBoneRig, hasBodyParts, limbs)` built by `FormCapabilitiesBuilder`; `IModifierType.evaluateCompatibility` returns OK by default and no type overrides it. | The gate exists and is empty: P1 fills it. |

### 2.2 In 2.2 (functional spec, read-only; confirm in P0)

| Piece | What 2.2 does | Consequence for 3.0 |
|---|---|---|
| Blend | `enableBlend()` + `defaultBlendFunc()` before the draw, `disableBlend()` after. | Restore it (D-P1). |
| Sorting | None: particles are iterated in insertion order, no depth mask calls, no queue. | We would not regress by not sorting (D-P2). |
| Glow | After the main draw, `renderGlowOverlay` draws the particles **again** in `POSITION_TEXTURE_COLOR` with `getPositionTexColorProgram` and the blend left on; the form's `glowSettings` and `context.color` alpha feed it. Gated on intensity > 0 and on the scheme having a billboard component. | A precedent for P6 (second pass, no halo). The combination of intensity and alpha lives in `FlatGlowOverlayPass`, not read yet. |
| Trail ("Illusions") | `emitterForTrail(trailInstance)`: one **independent emitter per trail copy** (`syncIllusionEmitters`, cap `MAX_INDEPENDENT_EMITTERS = 48`, catch-up of the age of a late copy up to 40 steps, `spawnRateScale = 1 / siteCount` when distributed), opt-in by an "independent particles" option. | Out of scope now; recorded as a follow-up (section 8). |
| Colour | `ParticleFormRenderer` reads only `context.color` (for the glow); the rest is inside the emitter. | No precedent for Tint, Grade, masks or Step: ours to design. |

## 3. Decisions

| # | Decision |
|---|---|
| D-P1 | **Restore the blend of 2.2** in `ParticleEmitter.render` (`enableBlend`, `defaultBlendFunc`; restore the state after). Needed by the Alpha modifier and by soft forms seen through particles. |
| D-P2 | **No sorting for now.** With the blend, a particle behind a soft form is seen (the soft form mixes over it). If a particle in front of a soft form is cut, a per-form option is added later (section 8): first one soft-queue entry per emitter (`SoftFlatDraw.tryDefer`, distance to the emitter), then, only if needed, a sort of the particles inside the emitter. |
| D-P3 | **Compatibility is advisory, never a block** (revised after P1, section 10.1). A form that does not show a modifier type does not stop it from being added, because the modifier may act on a body part of that form that does support it. Instead the inspector shows a notice that depends on the scope and on the form: in the Form scope, that the form cannot show it (and whether it has body parts that could); in the Limb scope, that the form selected in the tree cannot. |
| D-P4 | **Step holds what is drawn and keeps the real age.** The simulation (`emitter.update()`, age, lifetime, Molang curves) keeps running every tick. The drawn state of every particle is the one it had at the last step. A particle born after the last step appears at the next one. |
| D-P5 | **Colour effects are applied on the CPU, per particle**, on `r,g,b,a` after the tint. Grade acts on the colour of the particle, not on the texture of the sprite (an approximation, documented in the UI note). |
| D-P6 | **Colour Mask on particles has two modes**, a new option of the Color Mask modifier, **default "by centre"**: the weight is read once at the centre of the particle (`ColorMaskVolume.weight`) and the whole particle is tinted by it. The mode "by vertex" (a gradient inside the sprite) comes after, in a shader (P7). |
| D-P7 | **Mask bounds.** FORM = the box of the hitbox (`hitboxWidth` x `hitboxHeight`, centred, feet on the origin). MODEL does not apply to this form (disabled with a reason). WORLD works as for the other forms. |
| D-P8 | **Glow and Paint luminous** are a first attempt without the halo (P6), judged in game and kept only if they look right. |
| D-P9 | **Glint** uses a world-space (or screen-space) mapping so the shimmer crosses the particle field continuously; "Form" and "Model" mappings are disabled for this form. A new mapping, not a port. |
| D-P10 | **Variables and Shake** are supported; Shake acts on the base transform only (the same rule as other forms without a pose). |
| D-P11 | **Trail (Illusions) is out.** When it comes back, the user decides the number of copies; this project adds no cap of its own (a warning in the UI instead). |
| D-P12 | One phase per request, each one marked ✅ here when it lands (the project rule). Every new UI string goes in the 22 languages in the same change. |

## 4. Compatibility matrix

| Modifier | Verdict | Mechanism | Phase |
|---|---|---|---|
| Variables | Works as on any form (corrected in P2, section 11) | Its rules target the parameters of other modifiers, not form properties: it cannot bind to `user1..6`. | P2 |
| Shake (FORM scope) | Supported, base transform only | Moves the emitter matrix; affects relative-space particles. Also bound to `user1..6` and `paused` through the Properties scope (section 11). | P2 |
| Step | Supported | Held list of particle states (D-P4). | P3 |
| Colour Tint, Alpha, Grade, Paint | Supported (CPU) | Post-tint adjustment per particle. | P4 |
| Colour Mask | Supported | CPU weight at the centre; per-vertex later. | P5, P7 |
| Colour Glow, Paint luminous | Experimental | Second pass as in 2.2 / full-bright light; no halo. | P6 |
| Glint | Experimental | Second pass with a world-space mapping. | P8 |
| Trail | Out (follow-up); notice on the form | Needs one emitter per copy. | Section 8, P1 notice |
| Outline | No effect on the form itself; notice | No closed geometry to outline; a body part with geometry can still carry it. | P1 notice |
| Deform and every LIMB-only type | Do not exist as types yet | They would use the same `evaluateFormSupport` notice. | P1 notice |
| Draw Order | To decide with its own blueprint | Concerns soft part ordering. | Not here |

## 5. Phases

Each phase says **what exists** (3.0 and 2.2) and **what is new from our side**.

| Phase | Level | Content | Done when |
|---|---|---|---|
| **P0** ✅ | **Low** | Read-only. Confirm: the exact 2.2 render path (`ParticleEmitter`, `FlatGlowOverlayPass`); whether the particle draw writes depth (`depthMask`) and what the blend needs there; the vertex formats and programs used with and without Iris (`getParticleProgram` / entity translucent, and the picker programs); the API of `ColorPassPlan` (what tint, alpha, grade and paint expose per frame); where `ParticleForm` gets its `formTypeId`; which modifiers the picker lists for it today. Results written here as section 9. | A table of confirmed points and a decision per open one. |
| **P1** ✅ | **Low-Medium** | Blend restored in `ParticleEmitter.render` (state restored after). Compatibility: first a picker gate, **replaced in 10.1 by an advisory notice in the inspector** (`evaluateFormSupport`, three strings in the 22 languages). | Alpha below 1 on a particle shows through; soft forms behind particles look right; Trail and Outline on a particle form show the notice and can still be added. |
| **P2** ✅ | **Low** | Verify Variables on `user1..6` and Shake on the base transform; fix only what does not work. | A rule changes `user1` live; a Shake moves the emitter. |
| **P3** ✅ | **High** | Step: the held list. At each step change the renderer snapshots, per live particle, the fields the draw reads (position, previous position, rotation, previous rotation, age, colour); the draw swaps them in and restores them after (the pattern of `StepLiveHold.Frame#restore`), with the transition fixed. Dead particles are kept in the held list until the next step. Uses `StepClock` for the index; the state lives on the renderer, not global. Interaction with `paused`. | A particle effect moves in jumps of N ticks, lives and dies at its real time, and a one-tick step shows no change. |
| **P4** ✅ | **Medium** | Colour on the CPU: Tint, Alpha, Grade, Paint from `ColorModifierPlans.planOf(form)`, applied to `particle.r,g,b,a` after the tint component. | Each effect changes the colour of the particles; Alpha needs P1. |
| **P5** ✅ | **Medium-High** | Colour Mask by centre: the new option on the Color Mask (default "by centre", button to switch, 22 languages), FORM from the hitbox, WORLD; weight per particle from `ColorMaskVolume.weight`. Mask combination as in the other forms (`ColorMaskComposer`). | Particles crossing a mask are tinted whole, by the weight at their centre. |
| **P5b** ✅ | **Medium** | Texture masks (and animated ones) in the by-centre mode: sample the image of the mask on the CPU at the centre of the particle (the same `u, v` on the front face of the box that the shader uses, luminance times alpha times the edge weight), pick the frame of an animated texture, (no panel notice was needed: it works). Research first: how to read the pixels of a texture on the CPU and which frame is current. Added after P5, before P7. | A Texture mask tints particles by the shape of its image; an animated one follows its frames. |
| **P6** ✅ | **Medium** | Glow and Paint luminous, first attempt: Paint luminous as full-bright light on the vertex; Glow as a second additive draw in the spirit of 2.2's overlay. | Judged in game; kept, limited or dropped, written down. |
| **P7** ✅ | **High** | Colour Mask by vertex: a small `.vsh`/`.fsh` program for particles with the mask include and `discard`, its uniforms and picker variant; the Iris side researched first (does the existing AST injection reach the particle program, does the fragment have a world position). | A mask cuts the gradient inside a sprite without shaders; with Iris, supported or documented as not. |
| **P8** ✅ | **High** | Glint with a world-space mapping: research first (what the mapping needs from a point cloud), then the second pass. | The shimmer crosses the field continuously; Form and Model mappings are disabled with a reason. |
| **P9** ✅ | **Low** | Closure: README row, the how-to note, the verification checklist, the follow-ups kept in section 8. | Checklist verified. |

### Reasoning per phase

- **P1.** 3.0 has the line `disableBlend()` since its first commit with no recorded reason, and 2.2 enables the blend, so this restores the 2.2 behaviour. The gate is a hole in 3.0: the interface and the capability snapshot exist and no type uses them. Nothing new is invented; the reason keys are new strings.
- **P2.** The six user floats are ordinary form properties, so the binding machinery of 3.0 should already see them. Shake follows the rule other pose-less forms use. Verification only.
- **P3.** 2.2 has no Step, and 3.0's hold is for entities (position and angles) and for poses, not for a particle system. The clock and the "swap and restore" pattern are reused; the **snapshot of particle states is new**. It costs O(live particles) at each step change and a list kept between steps. The simpler "fix the transition" alternative was rejected: it only snaps to whole ticks, which is not a step of N ticks.
- **P4.** Neither version has colour modifiers for particles. The plan and the pure maths exist (3.0 colour modifiers); the place to apply them, between the tint and the billboard components, and the **per-particle adjustment pass are new**. Grade on the colour only is an approximation we state in the UI.
- **P5.** The mask volume is pure Java and already evaluates a point, so the weight at a centre needs no shader. The **"by centre" mode, the option on the Color Mask and the hitbox bounds are new**. It is first because it does not depend on Iris.
- **P6.** 2.2 draws the glow as a second pass with the vanilla position-texture-colour program, which is the precedent; 3.0's Glow depends on a halo and on fog and bloom that the particle buffer cannot give. Hence experimental, after the safe phases.
- **P7.** 3.0 does the mask in `model.fsh` with includes that exist; **a particle program with those includes is new**, as is any extension of the Iris transformer (today allow-listed for specific packs and for model/entity programs).
- **P8.** The glint of 3.0 is a pass over solid forms with mappings Form and Model; neither version has a mapping for a cloud of quads. **The world-space mapping is new** and the most uncertain; it goes last.

## 6. Verification (every phase adds its own)

- Alpha 0.5 particles in front of and behind a soft form and over another particle effect (P1).
- The picker with a particle form selected: Trail, Outline, Deform and LIMB-only types disabled with a reason; a stack saved earlier still loads (P1).
- Step: step 1, 2, 4; a long-lived particle; a burst spawned between two steps; pause and resume; scrubbing in a film (limits written down, the simulation is not reversible) (P3).
- A mask in FORM (hitbox) and in WORLD; a particle entering, crossing and leaving; softness; invert; two masks (P5).
- With and without Iris (Complementary r5.8.1): every phase above (P1 to P8).
- Picking draw unchanged (the form editor selection of a particle form).

## 7. Risks and open points

- **Depth and blend (P1).** If the particle draw writes depth, a particle in front of a soft form can cut it even with the blend. Check in P0; the answer decides when the per-form option of section 8 is needed.
- **Iris (P1, P7).** The particle program under a pack is the pack's translucent entity program; the vertex format changes (`POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL`). Any per-vertex effect must be tested there.
- **Step cost (P3).** Snapshots per step on a large emitter. Measure with a few thousand particles before accepting it.
- **Scrubbing.** The emitter is incremental; a film scrub backwards does not reproduce particles (as for the physics today).
- **Grade (P4).** Colour-only; a strongly textured sprite will not match a model.

## 8. Follow-ups (not in this blueprint's phases)

1. **Trail as in 2.2's "Illusions":** one emitter per copy, catch-up of the age, distributed spawn rate; user-decided count with a warning, no project cap (D-P11).
2. **Sorting as an option of each particle form:** a soft-queue entry per emitter by distance first; a per-particle sort inside the emitter only if still needed.
3. **Per-fragment effects under more Iris packs,** as the transformer allow-list grows.

## 9. P0 results ✅ (read-only, October 2026)

Marks: **[read]** read in this repo, **[2.2]** read in 2.2 through a summarising fetch (confirm before relying on a detail), **[not verified]** deduced, to check in game.

### 9.1 The 2.2 render path

- **[2.2]** `ParticleEmitter.render` builds one `TRIANGLES` buffer with the `format` it is given, then calls `setShader(program)`, `enableBlend()`, `defaultBlendFunc()`, `disableCull()`, draws, then `renderGlowOverlay(...)`, `enableCull()` and `disableBlend()`. **No `depthMask` or `depthFunc` call anywhere in the file.** This confirms the blend of D-P1.
- **[2.2]** Glow: `renderGlowOverlay` returns early if the intensity is 0 or less, if there are no glow settings, or if the scheme has no billboard component. Otherwise it builds a second buffer in `POSITION_TEXTURE_COLOR`, sets `GameRenderer::getPositionTexColorProgram`, and asks the billboard component to write each particle with the glow colour. The blend left on is the default one.
- **Not read:** `FlatGlowOverlayPass` (how intensity and alpha combine). The guessed paths returned 404 and the fetch cannot search the repo. The 3.0 plan `master_color_masks_plan.md` lists that class among the 2.2 flat passes that the 3.0 executors absorb, so it is **not a 3.0 piece to port**. P6 follows the 3.0 glow semantics instead (9.4).

### 9.2 Depth

- **[read]** Nothing in the 3.0 particle path (`ParticleEmitter`, `ParticleFormRenderer`, the components) touches the depth mask or the depth function, so the draw **inherits** whatever the caller left. The soft entries set it explicitly (`SoftEntryRunner`: `depthMask(spec.depthWrite())`).
- **[not verified]** In the usual world pass the mask is on, so a particle writes depth, including the semi-transparent texels the particle program does not discard (the picker program of this repo discards below 0.1 alpha; the vanilla one is expected to do the same). Consequence if so: a particle **in front of** a soft form can cut it, while a particle **behind** one is seen through it. This is test T1 below; its result decides whether the per-form option of section 8 is needed.

### 9.3 Formats and programs

| Case | Format | Program | Source |
|---|---|---|---|
| No shader pack | `POSITION_TEXTURE_COLOR_LIGHT` | `GameRenderer::getParticleProgram` | [read] `ParticleFormRenderer#render3D` |
| Iris shaders on | `POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL` | `getRenderTypeEntityTranslucentProgram` | [read] same |
| Picking, no pack | the draw format above | `BBSShaders.getPickerParticlesProgram` (`picker_particles`) | [read] |
| Picking, Iris | the Iris format above | `BBSShaders.getPickerBillboardProgram` | [read] |

- **[read]** `picker_particles.json` declares the attributes `Position, Color, UV0, UV2` (`POSITION_COLOR_TEXTURE_LIGHT`, colour before texture), while the draw without a pack uses `POSITION_TEXTURE_COLOR_LIGHT` (texture before colour). **[not verified]** Whether this order difference is harmless (attributes bound by name) or breaks the picking of a particle form without a pack. It matters for P7: a new particle program must exist in the formats of the table, and the picker variant must match.
- **[read]** The billboard component writes by the `format` it receives, so a per-particle effect can live in the component loop for every format.

### 9.4 What the colour plan gives

- **[read]** `ColorModifierPlans.planOf(form)` returns an immutable `ColorPassPlan`: `steps` of `Kind` `TINT, PAINT, GRADE` (run in the shader before lighting), `GLOW, LUMINOUS` (redraws), `ALPHA` (opacity, not a redraw). A `Step` carries `a..e` (rgb and strength in `a..d`; grade: brightness, contrast, hue in degrees, saturation; alpha: opacity in `a`), a `TintMode` (multiply, add, replace), the `masks` and the `limbs`. `shaderSteps()`, `passes(kind)`, `alphaOfForm(alpha)` and `visibleIn(bounds)` already cut what cannot show. At most 4 steps per group.
- **[read]** There is **no CPU maths for a single colour**. `ColorEffects` and `SurfaceColor` are data records; the arithmetic lives in GLSL (`bbs_color_adjustments.glsl`: hue shift, gray mix for saturation, contrast around 0.5, brightness; `bbs_surface_color.glsl`: paint mixes toward the tint by the strength, negative strength darkens by multiplying; luminous is the flat tint with the intensity as opacity). So P4 starts with a **small Java port of those formulas** (new, pure, checkable against the GLSL).
- **[read]** `ColorMaskComposer.weight(layers, x, y, z, bounds)` and `ColorMaskVolume.weight(...)` are pure and give the weight at a point: P5 needs nothing new there. `ColorMaskComposer.canShow(...)` can skip a whole emitter whose bounds do not meet the mask.
- **[read]** 3.0 Glow (`ModelSurfaceColorPass`): a redraw with `depthMask(false)`, `depthFunc(LEQUAL)`, blend `SRC_ALPHA, ONE` for a positive intensity (and `ZERO, ONE_MINUS_SRC_ALPHA` to darken for a negative one), the colour scaled by the intensity, light at the maximum. A luminous paint: blend `ONE, ONE_MINUS_SRC_ALPHA` (premultiplied) or `SRC_ALPHA, ONE_MINUS_SRC_ALPHA` under a pack. These are the states P6 reuses for the second pass of the particles, wrapped in `RenderPassState`.

### 9.5 The gate and the picker

- **[read]** `ParticleForm` is registered as `Link.bbs("particle")` and `Form#getFormId()` returns `BBSMod.getForms().getType(this).toString()`, so `FormCapabilities.formTypeId` is **`bbs:particle`** (the blueprint text says `particle` as a short name). `VanillaParticleForm` is a **different** form (`bbs:vanilla_particles`) and is out of this blueprint.
- **[read]** `IModifierType` has `evaluateCompatibility(FormCapabilities)` (default `OK`) and **no type overrides it**, so today the picker lists every modifier enabled for a particle form. `UIModifierPickerMenu#addTypeAction` already disables a row and shows a red tooltip: the descriptor's `getIncompatibilityTooltip(compatibility)` or the fallback `UIKeys.FORMS_EDITORS_MODIFIERS_INCOMPATIBLE`. `ModifierCompatibilityReason` has `OK`, `INCOMPATIBLE_FORM_TYPE`, `NO_VIABLE_SCOPE`, `REQUIRES_BODY_PARTS`. P1 needs the reasons `INCOMPATIBLE_FORM_TYPE` per type and a tooltip key saying why (no geometry for Outline, no copies for Trail, no rig for Deform).
- **[read]** `FormCapabilitiesBuilder` fills `hasBoneRig` only for `ModelForm` and always sets `hasBodyParts` to false; neither matters for a particle form, which has no rig.
- **[read]** Scopes: Variables and Color Mask support the FORM scope only; the other colour types, Step, Trail, Outline and Glint support FORM and LIMB. **[not verified]** Whether the inspector offers Limb for a form with no rig; P1 checks it.

### 9.6 Decisions and corrections for the phases

| # | Change |
|---|---|
| R1 | P1 stays as written; the form type id in the gate is `bbs:particle`. |
| R2 | P4 gains a first step: the Java port of tint, paint and grade for one colour (the GLSL is the reference), plus a pure check against known values. |
| R3 | P6 reuses the 3.0 glow and luminous blend states, not a port of 2.2's `FlatGlowOverlayPass`. |
| R4 | P1 includes a check of the picking draw of a particle form without a pack (9.3). |
| R5 | `vanilla_particles` is out of scope; a note in P9 if it should get its own blueprint. |

### 9.7 Tests that need the game

- **T1.** An Alpha-0.5 particle effect in front of and behind a soft form, with the blend restored (D-P1). Result decides section 8, item 2.
- **T2.** The picking of a particle form without a pack, today (9.3), before any change.
- **T3.** With Complementary r5.8.1: the vertex format and the translucent program for a particle form with the blend on (feeds P1 and P7).

## 10. P1 implementation notes ✅ (blend and gate; in-game verification pending)

**Blend.** `ParticleEmitter#render` now calls `enableBlend()` and `defaultBlendFunc()` before the draw and `disableBlend()` after it (as 2.2 does), so the state left behind is the one the old code left. The UI preview (`renderUI`) is unchanged. No sorting (D-P2) and no depth call was added.

**Gate (first version, replaced by 10.1).** `ModifierCompatibility.rejectFormType(form, formTypeId)` (domain, pure) returns an `INCOMPATIBLE_FORM_TYPE` result for the form type it is given; `FormCapabilities.PARTICLE_FORM_TYPE_ID` is `bbs:particle`. `TrailModifierType` and `OutlineModifierType` override `evaluateCompatibility` with it, and their descriptors return a tooltip for that reason (`FORMS_EDITORS_MODIFIERS_TRAIL_INCOMPATIBLE_PARTICLE`, `FORMS_EDITORS_MODIFIERS_OUTLINE_INCOMPATIBLE_PARTICLE`). The picker already draws a disabled row with a red tooltip, so no UI code changed. A stack that already holds one of these types is untouched in the data (the gate only controls the add menu).

**Not blocked, on purpose.** Deform and the LIMB-only types the blueprint named do not exist as types in this repo today, so there is nothing to block. The other types stay enabled, including those that do nothing on a particle form yet (Step, the colour types, Glint, Shake, Variables): each one starts working in its own phase.

**Strings (first version, replaced by 10.1).** Two keys in the 22 languages (`bbs.ui.forms.editors.modifiers.trail.incompatible_particle` and `...outline.incompatible_particle`). Translations written for each language; **less confident in ar, fa, he, th and ur** (the wording of "particle" and of the closed-geometry idea should be reviewed by a native speaker). The key set is present in all 22 files and the JSON parses; the parity script still reports the older mismatches of other keys that the project already tolerates.

**Checked.** `compileClientJava` passes and `organize_imports.py` changed nothing. Not run in game.

**Pending in game.** T1 (alpha over and behind a soft form), T2 (picking without a pack, now with the blend on: the picker program writes alpha 1, so it should be unaffected), T3 (Iris), and the picker with a particle form selected: Trail and Outline disabled with the tooltip, every other type enabled. R4 (the format-order question of 9.3) stays open until T2.

### 10.1 Revision of P1: a notice, not a block ✅

**Why.** A form that cannot show a modifier may still carry body parts that can (a model form inside a particle form, say), and the Limb scope reaches them. Disabling the type in the picker would forbid that. So the picker is back to listing every type enabled, and the inspector says what is going on.

**Domain.** `IModifierType#evaluateFormSupport(FormCapabilities)` (default OK) is the advisory question "does the form itself show this type?". `TrailModifierType` and `OutlineModifierType` answer it with `ModifierCompatibility.rejectFormType(form, FormCapabilities.PARTICLE_FORM_TYPE_ID)`; their `evaluateCompatibility` overrides and the descriptor tooltips of the first version were removed. `FormCapabilitiesBuilder` now fills `hasBodyParts` from `form.parts` (it was always false).

**Inspector.** `UIModifierPanel` keeps a `UIText` notice (orange, wrapped) at the top of the column, mounted only when there is something to say and recomputed when the scope changes, when the modifier is bound and when another node is picked in the Limb tree:

| Scope | Form | Notice |
|---|---|---|
| Form | does not show the type, has body parts | `notice.form_with_parts`: it cannot show it by itself; switch the scope to Limb to apply it to the body parts that can |
| Form | does not show the type, no body parts | `notice.form_no_parts`: it cannot show it and has no body parts; it would only work on a body part that supports it |
| Limb | the form picked in the tree does not show the type | `notice.limb_form`: pick a body part that can |
| Form or Limb | shows the type | none |
| Clip, Replay | any | none (not about the form) |

Not shown for a modifier stored in a nested body-part form (the owner is not the panel's form); a follow-up if it matters.

**Strings.** The two first-version keys were removed from the 22 files and three generic ones added (`bbs.ui.forms.editors.modifiers.notice.form_with_parts`, `.form_no_parts`, `.limb_form`): sentences without placeholders, so no translated fragment is joined to another. They use each language's existing words for Form, Scope, Limb and Body part. **Less confident in ar, fa, he, th and ur.**

**Form scope that still reaches body parts (review after P2).** Looking for options where the Form scope is partly useful on a form that does not show the type:

| Type | What it does in the Form scope | Result |
|---|---|---|
| Outline | Covers the whole subtree of its form, body parts of any kind (D-O6 of its blueprint; `ModelOutlineRenderer#begin` runs for every form and a model of a body part joins the entry of the form). | Useful: a particle form with a model body part gets that body part outlined. |
| Trail | The `propagate` option (Include body parts, on by default) makes the copies draw the body parts too. | Partly useful. The copies also redraw the particle root from the same emitter, so the particles themselves are duplicated, not copied (a known limit, section 8). |
| Colour, Glint, Step, Shake, Variables | Act on the form itself (each in its phase) or do not depend on the form type. | Nothing to say. |

So `IModifierType#reachesBodyPartsInFormScope(Modifier)` (default false; Outline always true; Trail when `propagate` is on) picks a fourth notice, `notice.form_reaches_parts`: "This form can't show this modifier itself, but in the Form scope it also applies to its body parts." It replaces the "switch to Limb" text in that case. The notice is recomputed when the scope or the node changes, **not** when the Include body parts switch of a Trail is toggled (it updates the next time the panel is refilled). The key is in the 22 languages; ar, fa, he, th and ur are the least verified.

**Checked.** `compileClientJava` passes; `organize_imports.py` reordered the imports of the panel. Not run in game.

**Pending in game.** A Trail on a particle form: Form scope shows the notice (with and without a body part added); switch to Limb and pick the particle form node (notice) then a model body part (no notice); the picker lists every type enabled.

## 11. P2 results ✅ (read-only: nothing needed fixing)

- **Shake, Form scope.** `FormRenderer#render` applies `createTransform()` for any form, and that applies the Form-scope Shake with no form-type check, before `render3D` runs. `ParticleFormRenderer#render3D` builds its matrix from `context.stack.peek()` after that, so `emitter.lastGlobal` and `emitter.rotation` follow the shake: particles are spawned at the shaken place and relative-space particles move with it. A particle already in world space does not follow after it was spawned (as with a moving form today).
- **Shake, Limb scope.** `FormRenderer#bodyPartTransform` applies the Limb-scoped Shake to the transform of each body part of any form, so the body parts of a particle form shake. A particle form has no rig, so there are no bones of its own to pick.
- **Shake bound to a property (Replay / Properties scope).** `ModifierReplayOverlay#applyPropertyOverlays` writes the result with `setRuntimeValue`, and `BaseValueBasic#get` returns the runtime value, so `ParticleFormRenderer` (which reads `form.user1.get()`) sees it. `user1` to `user6` (visible floats) and `paused` (boolean) can be bound; `texture` (a link) cannot, because no modifier exposes a link parameter. **The overlay runs in a film, in an animation state and in the form editor preview** (`UIFormEditor`, `StatePlayer`); **not on a form drawn live in the world with no film or state.**
- **Variables (correction to the blueprint).** The rules of a Variables modifier target the animatable parameters of other modifiers and the writable instance variables of generators, not form properties, so it **cannot** drive `user1..6`; a Variables modifier on a particle form works exactly as on any other form (it can drive a Shake on that form), and only where rules run: films and animation states. The earlier row of the matrix (Variables bound to the user floats) is replaced by the previous point: the way to move `user1..6` with a modifier is a Shake bound to the property.
- **Possible follow-up (not planned):** exposing the variables of the modifiers to the Molang of the particle scheme, so a rule could feed an effect without a property.
- **Pending in game.** A Shake in Form scope on a particle form moves the effect; the same bound to `user1` in the Properties scope changes a Molang `variable.emitter_user_1` in a film and in the editor preview.

## 12. P3 implementation notes ✅ (Step; in-game verification pending)

**What it does (D-P4).** A Step Interpolation that covers the **Procedural** group in the scope that reaches the form (Form weight on) holds what a particle form *draws*. The simulation does not change: `emitter.update()` keeps running every tick, so particles are born, age and die at their real time and the Molang curves read their real age. At each step the state of the live particles is copied; until the next step the emitter draws the copies, at the partial tick of the frame that took them. A particle born after a step appears at the next one; one that died in between is still drawn until then. Several Steps in a stack compose in order (the second steps the already stepped time), as everywhere else.

**Why Procedural.** The groups of the Step are Movement, Pose, Procedural, Physics, Transform, Properties, Textures and Clip. A particle effect has no keyed pose; its animation is the simulation, which is what Procedural names ("the animation that is not keyed"). It is on by default, so adding a Step to a particle form already works with no setup. The other groups keep their meaning (Transform and Properties still step the keyed form transform and the properties that are keyed).

**Pieces.**

| Piece | Where | Role |
|---|---|---|
| `ParticleStepClock.steppedTime(Form)` | `modifiers/step` (client) | Reads the stack like the other renderers (the armed playback frame of a film or a state, or the form defaults on `LiveModifierClock`), asks `StepTimeline.proceduralCovered` and `proceduralTime`. Returns `NaN` when nothing holds the form. |
| `ParticleStepHold` | `particles/emitter` | The copy: per particle position, previous position, rotation, previous rotation, speed, facing direction, the 3x3 matrix, the age and a copy of the local variables (only when it has any); plus the transition and the emitter age of the moment. Arrays are reused, so a refresh does not allocate once warm. |
| `ParticleEmitter#hold` and `renderParticles` | `particles/emitter` | When `hold` is set, `render` draws the held list at the held transition, with the emitter age swapped for the draw. Each particle gets its held state **swapped in** before its components run and **swapped out** after (`finally`), so the live state is never lost. |
| `ParticleFormRenderer#render3D` | `forms/renderers` | Asks the clock, refreshes or clears the hold, sets `emitter.hold` for the draw only (cleared in a `finally`). The hold lives on the renderer, as the Trail and Step states do; no global state. |

**Choices.** A new copy is taken whenever the stepped time **or the emitter** changes (a changed scheme makes a new emitter). The copy is taken in the first frame after the step, so it can be up to one frame late. The Iris shadow pass is skipped as before. Picking uses the same hold, so what is picked is what is seen. The UI preview of the effect (`renderUI`) is not stepped.

**Cost.** One pass over the live particles at each step change (copy), and one swap per particle per frame while held. Nothing when no Step covers the form (`NaN`: the hold is cleared and the emitter draws live). With a step of 2 ticks the copy runs ten times a second.

**Limits.**
- The simulation is not reversible: scrubbing backwards in a film re-takes the copy from the *current* particles, not from the scrubbed time (as the physics do today).
- A Step with the Procedural group off leaves the particles smooth.
- The held list is per renderer: a form drawn at the same time in two views with different clocks shares it.
- The Step does not change when particles are *spawned*, only when they are drawn.

**Checked.** `compileClientJava` passes; `organize_imports.py` changed nothing after the last edit. A compile error on `Matrix3f.set(float[], int)` (no such overload in this JOML) was fixed by passing the nine values. Not run in game.

**Pending in game (add to the checklist).**
1. A particle form with a Step of 2 ticks (Procedural on): the particles jump every 2 ticks, still die at their real time; a step of 1 shows no change.
2. The same with the Procedural group off: smooth.
3. A long-lived particle (a smoke) and a burst spawned between two steps (it appears at the next step).
4. Pause and resume the form (`paused`); a changed effect (new emitter) does not show stale particles.
5. In a film and in the form editor preview; picking a stepped particle form.
6. With and without Iris (T3).

## 13. P4 implementation notes ✅ (Tint, Paint, Grade and Alpha on the CPU; in-game verification pending)

**What it does (D-P5).** The colour modifiers that reach a particle form change the colour of **every particle** on the CPU, right after the tint of the effect writes it and before the quad is written. Tint, Paint and Grade run in the order of the plan (`ColorPassPlan#shaderSteps`, the same order the shader gets), then the Alphas (`alphaOfForm`, multiply or replace). A form with no colour modifier pays nothing: the emitter gets no adjust.

**Pieces.**

| Piece | Where | Role |
|---|---|---|
| `ColorStepMath` | `main`, `modifiers/color` (pure Java) | The port the 9.4 result asked for (R2): tint (multiply, add, replace), paint (mix toward the tint; negative strength darkens), grade (hue shift in turns, saturation around the gray, contrast around 0.5, brightness, clamp), each mixed by a weight. A port of `bbsApplyEffects` / `bbsAdjustColor`; the two must stay in step. |
| `ParticleColorPass` | `effects/color/render` | Holds the steps that apply to a whole particle: the plan of the whole form (no limbs, `forLimb(null)`), the shader kinds, and **only the steps no mask restricts**. One instance per renderer, filled for each draw; clamps the result to 0..1 (the vertex colour is a byte). |
| `ParticleColorAdjust`, `ParticleEmitter#colorAdjust` | `particles/emitter` | The hook. The emitter applies it after the Tinting component (or before the first component when the scheme has none), and **puts `r, g, b, a` of the particle back after each one**, so a scheme with no tint cannot build the change up frame after frame. |
| `ParticleFormRenderer#render3D` | `forms/renderers` | Reads `ColorModifierPlans.planOf(form)` (not for a picking draw, as the other renderers), fills the pass, sets the hook for the draw only and clears it in a `finally`. |

**Choices.**
- Glow and Luminous are not part of it (P6).
- A step with masks is **skipped until P5** (the Color Mask modifier decides the weight per particle). Until then a masked effect shows nothing on a particle form, not a whole-form effect: it is the safer default.
- Alpha needs the blend of P1 to show as transparency; the form-level alpha `context.color` is still ignored by this renderer, as before.
- Grade moves the colour of the particle, not the texture of its sprite: an approximation (D-P5), to be written in the UI note when the colour panels get one.
- Works with the Step of P3: the colour is computed per draw from the held (swapped) particle.

**Checked.** `compileClientJava` passes. Not run in game. No strings were needed.

**Pending in game.**
1. A particle form with a Tint (multiply, add, replace), a Paint (positive and negative) and a Grade: each changes the particles; two effects in a stack apply in the plan order.
2. An Alpha below 1 (multiply and replace): the particles are see-through over a soft form (T1).
3. A scheme with no tint component and an effect on: the colour does not drift over time.
4. A Color Mask pointing at an effect: the effect shows nothing until P5.
5. With and without Iris, and a picking draw (the colour must not change the picking).

## 14. P5 implementation notes ✅ (Color Mask by particle centre; in-game verification pending)

**What it does (D-P6).** The effects of P4 that a Color Mask points at now work on a particle form. For each particle the masks of an effect are evaluated **once, at the centre of the particle**, and the weight they give there decides how much of the effect the **whole particle** takes (`rgb = mix(rgb, result, weight)`, as the shader does per fragment). A particle crossing a mask is tinted all at once; with a soft edge the weight fades from particle to particle, not inside one. The masks combine as for the other forms (first defines the zone; union, intersect, subtract; invert; strength).

**Where the centre is.** The same position the billboard draws the quad at (previous and current position at the draw transition, so a Step hold of P3 is honoured), in two spaces:
- *World:* a particle in the static space (relative position and rotation) is stored relative to the emitter, so it goes through `emitter.rotation` and `lastGlobal`; any other particle is already in the world.
- *Form:* the world point minus `lastGlobal`, through the inverse of `emitter.rotation` (the matrix of the form, scale included); a static particle is already there. These are blocks with the origin at the origin of the form.

Each layer reads the point of **its own space** (`ColorMaskComposer.weight(layers, local, world, bounds)`, new, pure; the old overload takes one point for all layers). The products are done in double precision (`Matrix3f#transform` takes a float vector, and world positions are large).

**Bounds (D-P7).** The Form space is relative to a box built from the hitbox of the form (`hitboxWidth` wide and deep, `hitboxHeight` tall, centred, standing on the origin). The hitbox properties are read even when the hitbox is switched off, so the box exists for every particle form.

**Changes against the plan (to confirm).**
1. **No new option on the Color Mask yet.** D-P6 put the "by centre / by vertex" button in P5, but with only one mode there is nothing to toggle. The option arrives in P7 **together with the mode it switches to**, the shader, so no control is shown that does nothing. For now a mask on a particle form always works by centre.
2. **The Model space is evaluated** (in the same blocks as the Form space's origin) instead of being disabled: it costs nothing and gives a usable result, so there is no reason string to add. Say so if you would rather block it.
3. **A Texture mask** had no image on the CPU and counted as the box it covers (replaced in P5b, section 16).

**Pieces changed.** `ParticleColorAdjust` now has `begin(emitter)` (called once per draw, to work the inverse matrix out once) and `apply(particle, transition)`; `ParticleColorPass#set(plan, bounds)` keeps the masked steps and does the evaluation; `ParticleFormRenderer` builds the bounds; `ParticleEmitter` calls `begin` and passes the transition.

**Cost.** Nothing for a form whose steps have no mask (the point is not even worked out). With masks: one position, one matrix product and one weight per layer per particle per frame.

**Checked.** `compileClientJava` passes (a first compile failed because `Matrix3f#transform(Vector3d)` does not exist in this JOML; replaced by a small double-precision helper). No strings were needed. Not run in game.

**Pending in game.**
1. A particle effect crossing a box mask in the Form space (the hitbox box, then moved and resized): the particles inside are tinted whole, the ones outside are not; with softness, the weight fades from particle to particle.
2. A World-space mask fixed on a block, the form moved through it, and a rotated or scaled form for the Form space.
3. A scheme in the static space (local space) against one in the world space.
4. Two masks on one effect (union, intersect, subtract, invert) and a mask with strength below 1.
5. With the Step of P3 on: the masked colour is the one of the held copy.
6. With and without Iris.

## 15. P6 implementation notes ✅ (Glow and Paint luminous, first attempt; in-game verification pending)

**What it does (D-P8).** The Glow and Paint luminous modifiers of the whole form now redraw the particles after the normal draw, as redraws do for the other forms, with no halo. Each effect is one redraw of the same particles (so the cost is one extra draw of the emitter per effect), in the order of the plan (glows, then luminous paints), after the colour changes of P4 and P5.

| Effect | Colour of the redraw | Blend | Source of the state |
|---|---|---|---|
| Glow, intensity above 0 | the particle times the tint, times the larger of 1 and the intensity (clamped to 1 by the byte); alpha times the intensity (up to 1) times the mask weight | `SRC_ALPHA, ONE` (adds) | `ModelSurfaceColorPass#glow` |
| Glow, intensity below 0 | the same | `ZERO, ONE_MINUS_SRC_ALPHA` (darkens) | same |
| Paint luminous | the tint (the sprite texture still multiplies it); alpha times the intensity (up to 1) times the mask weight | the default blend (`SRC_ALPHA, ONE_MINUS_SRC_ALPHA`) | `ModelSurfaceColorPass#luminous` (its "under a pack" variant, since the vertices are not premultiplied) |

Both redraws write no depth (`depthMask(false)`, `LEQUAL`, put back by `RenderPassState.Depth`) so they go over the first draw. Full-bright light needed nothing: `ParticleEmitter#lit` is true after `setScheme`, and the redraw sets it true for its length regardless. The masks of P5 give the weight per particle as for the other effects.

**Pieces.** `ParticleColorAdjust` gained `overlays()`, `select(int)`, `setState()` and `restoreState()`. `ParticleColorPass` holds the redraws (`passes(GLOW)` and `passes(LUMINOUS)` of the whole-form plan) and gives the colours of the selected one. `ParticleEmitter#renderParticles` was split: `drawBatch` writes the particles into a buffer and draws it (with the state of the redraw when it is one), and the renderer calls it once for the draw and once per redraw, restoring `lit` and the selection in a `finally`. The Step hold (P3) is swapped in and out inside `drawBatch`, so every redraw shows the held copy.

**Limits of this attempt.**
- **No halo and no bloom/fog:** it is the redraw only. Under a shader pack the glow is not seen by its bloom pass.
- **A luminous paint is not flat:** the particle program multiplies the tint by the sprite texture, so a textured sprite keeps its shading in the tint.
- **An intensity above 1 saturates:** the vertex colour is a byte, so the glow reaches full strength at 1; above that only the colour is pushed toward white. Several redraws could be used for more.
- **The radius is ignored.**
- A picking draw has no redraw (the plan is empty there).

**Checked.** `compileClientJava` passes (a first compile failed because `ColorPassPlan#passes` already returns the list). No strings were needed. Not run in game.

**Pending in game (decides whether it stays, is limited or is dropped).**
1. A Glow with a white tint at intensity 1 on a smoke and on a sparkle: brighter, additive; a negative one darkens.
2. A Paint luminous in red at intensity 0.5 and 1.
3. Both with a Color Mask: only the particles in the zone redraw (the others get alpha 0).
4. In the dark and under fog; with a soft form behind; with the Step of P3 on.
5. With Iris (T3): whether the redraw shows, and how it compares with the glow of a model form.

## 16. P5b implementation notes ✅ (Texture masks on the CPU; in-game verification pending)

**Research results.**
- The shader samples `bbsMaskTexture`, bound by `ColorLayerUniformScope` from `BBSModClient.getTextures().getTexture(link).id`. For an animated texture (`.mcmeta`), `TextureManager#getTexture(link)` returns **the `Texture` of the current frame** (`AnimatedTexture#getTexture(tick + tickOffset)`; each frame is its own GL texture), so the shader already reads the right frame and the CPU can ask the same way.
- A `Texture` keeps no pixels; `Texture.pixelsFromTexture` reads the GL texture back, but it binds and unbinds (to 0) the texture unit, which would break the sprite texture the emitter has bound. So the read is done once per texture, **before** the emitter binds its own, and puts the binding back.
- The shader's weight of a Texture volume: the edge weight of the box times the luminance of the texel times its alpha, read at `(x * 0.5 + 0.5, 0.5 - y * 0.5)` of the normalized point (the front face, the top at +y), nearest filter. A Texture volume with no usable image weighs **0** (`usable = false`), not the box.

**What it does.** The Texture shape of a Color Mask now weighs particles by its image: the weight at the centre of a particle is the edge weight times the texel at that point of the front face of the box. An animated image follows its frames (the frame of the moment is asked for every frame the form is drawn), and a mask with no image, or one that cannot be read, weighs 0, as in the shader. The notice planned for the panel was not needed.

**Pieces.**

| Piece | Where | Role |
|---|---|---|
| `ColorMaskVolume#weight(x, y, z, bounds, image)` and `TextureWeight` | `main`, `modifiers/color/mask` (pure) | The weight with an image: edge times `image.at(u, v)`, 0 with none. The old overload keeps the box behaviour. |
| `ColorMaskLayer#weight(..., image)`, `ColorMaskComposer#weight(..., images)` | same | The same through the layer (invert, strength) and the composition (a function from layer to image). |
| `ColorMaskImage` | `effects/color/render` | Reads a texture back once (luminance times alpha, one byte per texel, nearest, edge-clamped), kept in a `WeakHashMap` per `Texture`, so an animated image caches one array per frame and frees them with the texture. Limit of 4096 x 4096 texels. |
| `ParticleColorPass#readImages` | `effects/color/render` | Resolves the image of every Texture layer of the plan in `set`, which runs before the emitter binds its texture. |

**Limits.**
- The first time a frame of an animated image is used there is a read-back from the GPU (a small stall), then it is cached.
- The sampling is nearest and per particle centre, so a small image shows as blocks the size of a particle.
- Only the front face is read (as in the shader); the image does not turn with the particle.

**Checked.** `compileClientJava` passes. No strings were needed. Not run in game.

**Pending in game.**
1. A Texture mask with a heart or a gradient image on a particle effect: the particles take the effect by the brightness of the image where their centre is.
2. An animated image (`.mcmeta`): the zone follows the frames.
3. A Texture mask with no image set, or a missing file: no particle takes the effect.
4. With an inverted mask and one with strength below 1; in the Form and the World spaces.
5. That the sprite of the particles is not replaced by the mask image (the binding is put back).

## 17. P7 implementation notes ✅ (Color Mask inside each particle; in-game verification pending)

**Iris research (the first part of the phase).** Under a shader pack the particles are drawn with the pack's own translucent entity program, not with a program of ours, and the mask injection of `ColorMaskShaderTransformer` is an AST rewrite allow-listed for specific packs and written for the model programs (it patches the albedo of a model fragment shader). Making it reach the entity translucent program of a pack would be a separate, risky job with no way to verify it across packs. **Decision: the by-vertex mode is available without a shader pack only; under one, a mask keeps working in the by-centre mode** (the CPU path of P5), so nothing disappears, it just does not make a gradient. This is written in the tooltip of the option.

**The option (D-P6).** A new setting of the Color Mask: **Particle mode**, *Whole particle* (default, by the centre) or *Inside the particle* (a gradient across each sprite). It is stored as `particle_mode` in the modifier (not keyed), travels in `ColorMaskLayer#particleMode` (new component; the shorter constructors give the centre mode) and is a button in the "combine" section of the Color Mask panel with a tooltip that says it is for particle forms only and that shader packs use the whole-particle mode. Four strings in the 22 languages; the wording of "inside the particle" and the shader-pack sentence are the least verified in **ar, fa, he, th and ur**.

**How it draws.**

| Piece | Where | Role |
|---|---|---|
| `particle_mask.json / .vsh / .fsh` | `assets/bbs/shaders/core` | A copy of the vanilla particle program (format `POSITION_TEXTURE_COLOR_LIGHT`, lightmap and fog) whose fragment shader runs `bbsApplyEffects(texture * particleColor)` from `bbs_color_mask.glsl` before the light: the **same include and the same uniforms as the model shader**, so the tints, paints and grades and their masks (box, ellipsoid, triangle, texture; union, intersect, subtract; invert; strength; the Form, Model and World spaces) are evaluated per fragment exactly as for a model. `discard` below alpha 0.1 as the vanilla program does. |
| `BBSShaders#getParticleMaskProgram` | `client` | Registered last in `setup()` so a failure to compile it cannot take the other programs down; `null` then, and the draw falls back to the centre mode. |
| `ParticleColorPass#wantsShader`, `#useShader`, `#shaderPlan` | `effects/color/render` | The mode is chosen **per draw**: if any tint, paint or grade has a mask in the by-vertex mode, **all of the tints, paints and grades of the form go to the shader** (in their plan order; the CPU skips them), otherwise everything stays on the CPU. Alphas and redraws always stay on the CPU. |
| `ParticleFormRenderer#maskScope` | `forms/renderers` | Builds the `ColorLayerUniformScope` for the program: the view of a Form or Model mask is `particleView x offset of the form from the camera x linear part of the form`, and the world one is `camera x inverse of particleView` (in double precision). |
| `ParticleEmitter#redrawProgram` | `particles/emitter` | The redraws of P6 use the vanilla particle program, since the program of the draw already has the effects built in (they would be applied twice). |

**Choices and limits.**
- A form with a by-vertex mask and a by-centre one on **different effects** is drawn per fragment for both: the mode of the plan is all or nothing, so the order of the effects stays that of the plan.
- ~~The redraws (Glow, Paint luminous) read their masks by the centre of the particle in both modes.~~ Replaced: see "Glow and Paint luminous inside the particle" below.
- Not used for a picking draw, nor under Iris, nor when the program or the mask uniforms are not available.
- With the Step of P3 the shader reads the held positions as it reads the live ones (the vertices are those of the held copy).
- The uniform arrays have the sizes of the setting `color_effect_limit`, as for the models.

**Checked.** `compileClientJava` passes; the shader was **not compiled or run**: if it has a GLSL error the game prints it on start and the by-centre mode is used. 22-language key set added, JSON parses. Not run in game.

**Pending in game (the shader is the part most likely to need a fix).**
1. Start the game and read the log: `particle_mask` must compile (a GLSL error would show there).
2. A box mask in the *Inside the particle* mode over a large particle: a gradient across the sprite; a hard edge cuts the sprite in two; compare with *Whole particle*.
3. A Texture mask inside the particle: the image shows across a large sprite; a World-space mask and a rotated form.
4. Fog, the dark (the light multiplies after the effect), and a soft form behind.
5. With a shader pack: the mask works by the centre, no gradient and no error. Picking still works.
6. A stack with a Tint with no mask plus a Grade with a by-vertex mask: both apply in the plan order.

**Revision after P7: the mode is a keyed boolean.** The option is now `particle_vertex` (a boolean, **off = the whole particle by its centre, on = inside the particle**), keyed like `invert` and `anchor_bottom`: it is an animatable parameter of the Color Mask (declared in `ColorVariables.MASK`, so it is also an exposed variable that a rule can write), it has a track in the dope sheet, and the panel shows a toggle that writes a key at the playhead in a film or a state. The layer reads it with the keyed value of the moment (`flag(env, "particle_vertex", ...)`), so a mask can pass from one mode to the other during a film. The string `particle_mode` (and the two labels of its choices) was removed from the 22 languages, and the old label of "inside the particle" became the label of the toggle (`var.color.particle_vertex`); the tooltip stays. Nothing had been saved with the old string yet. Compiled, not run in game; to check: key the toggle in a film and see the mask change from one mode to the other.

## 18. P8 implementation notes ✅ (Glint with the world as its space; in-game verification pending)

**Research.** The glint of the 3.0 draws the geometry of the form again with the glint program of the game (the enchantment glint) or, without a shader pack, with the **own program** `enchant_glint`. That program reads the pattern in two ways: `Mapping` 0 (UV) in the UV of the surface sized to the form by the derivatives of the position, and `Mapping` 1 (Form) in the *position in the space of the form* (`ViewToForm x view position`), as **three planar projections (yz, xz, xy) blended by the normal**, so the pattern runs across the whole form. Its second sampler is the texture of the form, used only for its alpha: the glint is limited to the opaque texels of the sprite. The billboard forms already redraw their quad through the same entry (`GlintModelPass#render` with a draw callback), and the vertex writers ignore the elements a format lacks.

So no new shader was needed: for a particle form the "space of the form" is simply **the world**.

**What it does (D-P9).** Each layer of the Glint table of the form writes the particles again into the glint program, after the draw (and after the masked colour), limited by the alpha of the sprite, with the style (colour, intensity, speed, scale, angle, blend, darkness) as for any other form.
- **Form mapping:** the pattern is one continuous field in the world: a particle takes the part of the image where it is, and the shimmer crosses the whole effect.
- **UV mapping:** each sprite has its own piece of the pattern (the size is normalised against the world, as for a model).
- The Form and the Model mappings are **not** disabled in the UI (the first plan said they would be): "Form" is the world for this form, and nothing had to be blocked.

**Pieces.**

| Piece | Where | Role |
|---|---|---|
| `GlintModelPass#withViewToForm` | `effects/glint/render` | Runs a glint with a given matrix as the "form" of the own program (the view to that space) and no rotation of the normals, instead of the matrix of the stack of the form. Nothing changes for the other forms. |
| `ParticleFormRenderer#drawGlint` | `forms/renderers` | The matrix is `translate(camera mod 2048) x inverse(particle view)`: view to world relative to the camera, plus the remainder of the camera by a period of 2048 blocks, so the numbers stay small (a float at world coordinates would lose its precision) and the pattern stays fixed in the world. Calls `GlintModelPass.render` with a callback that renders the emitter into the program it is given. |
| `ParticleEmitter#glintPass`, `#textureId` | `particles/emitter` | While set, the emitter binds no texture (the glint image is bound already), does not set the blend or the cull (the glint pass set them) and writes the sprite texture id to the second sampler. |
| `ParticleComponentAppearanceBillboard` | `particles/components/appearance` | In the glint pass the normal of every quad is the constant (1, 1, 1) / sqrt 3, so the three planes weigh the same and the pattern **does not change as the camera turns** (the billboard faces the camera, so its own normal would change the blend all the time). |

**Choices and limits.**
- **Under a shader pack:** the pack's own glint program reads the UV, so each sprite gets its own piece of the pattern (the UV mapping with the size estimated from the sprite); no world field there. Without a pack, the own program.
- **The period of 2048 blocks:** the pattern jumps once when the camera crosses a multiple of 2048 in any axis (the scale of the style is not an integer divisor of the period). Not visible in practice.
- **Equal weights give a plaid of three planes:** it is continuous and stable but it is not an image projected on a plane. A "screen space" mapping was not made.
- **A picking draw has no glint;** the Step hold (P3) applies to the glint (it draws the held copy) and the colour effects (P4 to P7) are not applied to it.
- **Cost:** one more draw of the emitter per visible layer of the table.

**Checked.** `compileClientJava` passes. No new strings. Not run in game.

**Pending in game.**
1. A Glint on a particle effect with a fire or smoke sprite: the shimmer only on the opaque part of the sprites, and a pattern that flows across the whole effect (Form mapping), not one per sprite.
2. Turn the camera around the effect: the pattern must not change with the look direction. Move the effect: it must stay where it is in the world.
3. The UV mapping: a piece of the pattern in every sprite.
4. Intensity, scale, speed, angle, blend and colour of the style; two layers.
5. With a shader pack: a glint per sprite, no error. A soft form behind; the Step on.

## 19. P9 closure ✅

**What landed.** The README row, a section in [how-to-modifier.md](how-to-modifier.md) ("A form that cannot show a modifier: advise, do not block") and this document. No code in this phase.

**State by modifier on a particle form.**

| Modifier | State | Notes |
|---|---|---|
| Blend | restored (P1) | alpha below 1 mixes; no sorting (section 8) |
| Trail, Outline | not shown on the form itself; notice in the inspector | Outline and Trail (with Include body parts) still reach the body parts; Trail copies of the particles are the follow-up |
| Variables | as on any form | cannot drive `user1..6` (section 11) |
| Shake | works | Form scope (emitter matrix), Limb scope (body parts), Properties scope on `user1..6` and `paused` in films, states and the editor preview |
| Step | works (P3) | Procedural group; held copy; real age |
| Tint, Paint, Grade, Alpha | work (P4) | CPU per particle |
| Color Mask | works (P5, P5b, P7) | by centre (default), texture masks incl. animated, inside each particle without a shader pack (keyed boolean `particle_vertex`) |
| Glow, Paint luminous | first attempt (P6) | no halo; keep, limit or drop after the game test |
| Glint | works (P8) | world as the space of the pattern; per sprite under a pack |

**Consolidated verification checklist (all pending in game).** Order: the shader first, since a GLSL error would show on start.
1. **Start the game and read the log:** `particle_mask` compiles; no errors from the glint program.
2. **Picking (T2):** pick a particle form without a pack, with a colour effect on and off. The attribute order of `picker_particles` (colour before texture) versus the draw (texture before colour) was never checked (9.3).
3. **Blend (T1):** an Alpha-0.5 particle effect in front of and behind a soft form and over another effect. Decides whether the per-form sort option is needed.
4. **Picker and notices (10.1):** a Trail and an Outline on a particle form show the notice in the Form scope (with and without a model body part) and none in the Limb scope on a model body part; every type is listed enabled.
5. **Shake and properties (11):** a Form-scope Shake moves the effect; a Properties-scope Shake on `user1` changes `variable.emitter_user_1` in a film and in the editor preview.
6. **Step (12):** steps of 1, 2 and 4 ticks; long-lived particles; a burst between two steps; pause and resume; a changed effect; the Procedural group off.
7. **Colour (13):** Tint in its three modes, Paint (positive and negative), Grade, two effects in a stack; a scheme without a tint component (no drift).
8. **Masks (14, 16, 17):** a box mask in the Form space (the hitbox box) and in the World space; soft edge, invert, strength, two masks; a Texture mask, an animated one and one with no image (nothing takes the effect); the keyed `particle_vertex` toggle changing mode during a film; the gradient inside a large particle; no gradient and no error under a shader pack.
9. **Glow and luminous (15):** Glow white at 1 on smoke and sparkles, a negative one, a luminous red at 0.5 and 1, with a mask; decide whether to keep them.
10. **Glint (18):** Form mapping flows across the effect and stays put when the camera turns; UV mapping per sprite; two layers; under a pack a glint per sprite.
11. **Everything above** with a shader pack (Complementary r5.8.1) and with the Step on.
12. **Lost frames (16):** the first use of each frame of an animated mask reads the GPU back; if it shows, read the pixels from the PNG instead (option 2 of the note on that read).

**Known gaps and follow-ups.**
- **Trail ("Illusions") for particles:** one emitter per copy with a catch-up of the age and a distributed spawn rate, as 2.2 does; the number of copies in the hands of the user with a warning, no cap of ours.
- **Sorting as an option of each particle form:** first one soft-queue entry per emitter by distance, then a sort inside the emitter only if needed.
- **A mask inside the particle under a shader pack:** needs the Iris injection to reach the pack's translucent program.
- **A screen-space mapping of the glint,** and a flat luminous paint (needs a shader).
- **`vanilla_particles`** is another form (`bbs:vanilla_particles`) and has none of this.
- **The notice of a Trail** is only recomputed the next time the panel is filled when its Include body parts switch is toggled.
- **Phase deviations to confirm:** the by-centre option was moved to P7 together with the mode it switches (P5), the Model space is evaluated instead of disabled (P5), and the Form and Model glint mappings were not disabled (P8).

**Nothing is committed and nothing was run in game.** Commit when the checklist has been walked, per phase if the history should show them (P1 and P2 the gate and the documents, P3 Step, P4 to P7 colour, P8 glint).

**Glow and Paint luminous inside the particle (after P7).** The redraws of P6 follow the same toggle: a Glow or a Paint luminous whose Color Mask has `particle_vertex` on is redrawn with the `particle_mask` program, so its mask is read at every fragment. In that redraw the colour still comes from the CPU (the glow tint and strength, or the flat tint); the shader only multiplies the alpha by the weight of the masks of **that effect alone** (`bbsFxWeight(0)`), and the CPU does not apply the centre weight. The new uniform `bbsParticleRedraw` (0 in the draw, 1 in such a redraw) makes the fragment shader skip the plan effects in a redraw, which would apply them twice. A redraw with no vertex mask keeps the vanilla particle program and the by-centre weight. A form with any vertex mask, in a draw or in a redraw, takes the shader path (`ParticleColorPass#wantsShader`); the tints, paints and grades then go to the shader as before. `ParticleColorAdjust#redrawProgram` replaces the field the emitter had for the program of the redraws, and `ParticleColorPass#useShader` now takes the masked program, the plain one and a factory of uniform scopes. Limits: as before (no shader packs, no halo). Compiled, not run in game; to check: a Glow and a Paint luminous with a mask by vertex over large particles show the shape of the mask inside each particle, and the same effects by centre are unchanged.

## 20. P10 implementation notes (masks inside the particle under a shader pack; in-game verification pending)

**Why.** Under a shader pack the particles are drawn with the translucent entity program of the pack, which cannot take our masks, so the by-vertex mode (and with it every colour effect read inside the particle, Glow and Paint luminous included) fell back to the centre. The Iris injection route was discarded (section 17); this is the other route of that discussion: draw the effect again **after the pack composed the frame**, with a program of ours.

**What it does.** Only when there is a shader pack, the form is drawn in the world (not a preview, not picking, not the shadow pass) and some effect has a mask with `particle_vertex` on:
1. The pack draws the particles as before, with the colour effects by the **centre** (the CPU path), and without the redraws of Glow and Paint luminous (`ParticleColorPass#suppressRedraws`), which the next step repeats.
2. A copy of the draw goes to the **post-composite queue** (`SoftFlatDraw#deferPostComposite`, new: it needs only the frame conditions of `SoftDrawGate#canDeferPostComposite`, whatever the alpha). When the queue flushes, it draws the particles with `particle_mask` exactly as the no-pack path does (tints, paints and grades per fragment with their masks, then the redraws by vertex or by centre), over what the pack drew, with the matrices and fog of the moment of the submit.
3. Everything the draw reads is copied at the submit (the stack of the particles, the form matrix, the view, the camera, the position and rotation of the emitter, the camera angles it gave the billboards, the overlay and the partial tick) and the colour plan is read again inside it, so a later draw of the same form or a picking pass cannot change it. The Step hold (P3) is applied to it when it was applied to the first draw.

**Choices and risks (what the game test must show).**
- **Depth:** the particles redrawn are the same quads the pack drew, so the test against the depth of the frame would stipple. The draw runs with a polygon offset of (-1, -1) and no depth write. If it still stipples or misses behind-the-wall particles, the depth test or the offset is the knob.
- **Replacement, not addition:** the colour of the redraw already has the effect mixed in by the weight of the mask, and it is drawn over the pack's particles with the normal blend and the original alpha: where the alpha is 1 it replaces them; a translucent particle looks a little more opaque (the alpha stacks).
- **No pack lighting, fog or shadows** on these particles (the program of ours has the vanilla particle lightmap and fog). Particles are lit at full by default, so it should show little.
- **Cost:** the particles of a form with a vertex mask are drawn twice.
- **Draw order:** the post-composite queue sorts by the distance of the form, so an object in front of the form that the pack drew translucent may be covered.
- Without a shader pack nothing changes; with a pack and no vertex mask nothing changes either.

**Checked.** `compileClientJava` passes. Not run in game, and not tried with any shader pack.

**Pending in game (Complementary r5.8.1).**
1. Tint, Paint or Grade with a Color Mask by vertex on particles, shaders on: the shape of the mask shows inside each particle, as without a pack; with the toggle off it is by centre as before.
2. The same with Glow and Paint luminous.
3. No stippling or flicker on the particles; particles hidden by a wall stay hidden; the effect follows the form when it moves and the camera when it turns.
4. A Step on the form, a Texture mask, a World-space mask; two forms with the effect at the same time.
5. Cost with a few hundred particles; the glint on a form that also has a vertex mask (the glint is drawn once, in the pack pass).

**Fix after the first game test: the unmasked part lost the light of the pack.** The post-composite draw covered the whole particle with the colour of our program (no pack light), so the zones no mask reached looked unlit. It now draws **only where a mask reaches**: the uniform `bbsParticlePost` (1 in that draw, set with `ParticleColorPass#setPost`) makes the fragment shader multiply the alpha by the largest weight that any effect with a mask takes of the fragment, so where no mask reaches the alpha is 0 and what is seen is the particle the pack drew, with its own light. Where a mask reaches, the effect colour goes over it as before; at a soft edge the weight applies twice (once in the mixed colour, once in the alpha), which only narrows the transition. The effects with no mask are not what decides the coverage (the pack's draw already has them, by the CPU path). The discard of nearly transparent texels is done on the alpha before the coverage. Compiled, not run in game.

**Second change: modulate the pixel of the pack, do not paint it (replaces the coverage fix above).** The coverage fix left the affected zones lit by our program, not by the pack. The post-composite draw now **multiplies what the pack drew** by how much the effects change the colour of the particle:
- The fragment shader (mode `bbsParticlePost`) computes `effect = bbsApplyEffects(colour)` (each effect already mixed by the weight of its mask at the fragment) and writes `factor = effect / colour` per channel, clamped to 0..4, mixed with 1 by the alpha of the texel. A channel of the base below 0.02 keeps a factor of 1 (a texel too dark to tell is left as the pack drew it). Where no mask reaches, the factor is 1.
- The emitter draws it with the blend `DST_COLOR, ZERO` (alpha untouched), `ParticleEmitter#modulate`, so the result is `pixel of the pack x factor`: **the light, fog and tone of the pack are kept in the whole particle**, with no coverage trick and no unlit zone.
- To avoid applying an effect twice (the pack's draw has the CPU colour), in that draw the effects with a mask by vertex are left out of the CPU colour (`ParticleColorPass#skipVertexSteps`) and the shader plan of the post draw has only those effects (`shaderPlan()` under `setPost`). The effects without a vertex mask stay in the pack's draw.
- Glow and Paint luminous are unchanged: they are additive or mixing redraws with their own blend.
- **Limits:** a multiplier cannot light up a very dark texel or add a colour that the base does not have (a Paint toward white over black, an additive tint over a dark texel); those are limited by the 0.02 threshold and the clamp. Multiplicative tints and negative Paint are exact; Grade and a positive Paint are approximate.
- **Cost:** the same second pass of the particles; the fragment adds a division. A copy of the framebuffer (the other option studied) would have cost more. **A possible optimisation, not done:** draw again only the particles that a mask reaches (a cull by the position and size of each particle against the volumes), which needs the size of the billboard in the emitter and a test per layer shape.
- The tooltip of the toggle now says that with a shader pack the particles are drawn a second time over the pack's and that this costs more with many particles (22 languages; ar, fa, he, th and ur least verified).

Compiled, not run in game.

**Third change: the brightness of a Grade and other additions (an additive pass).** The multiplication cannot light up a dark texel: the brightness of a Grade is a sum (`+ brightness` after the contrast, then a clamp), so on a base of 0.05 it asks for a factor of 7, which the 0..4 clamp cuts, and on a base below 0.02 it asks for nothing. The draw over a shader pack now has a **second mode** of the same program: `bbsParticlePost` 2 writes `max(effect - colour * factor, 0) * alpha`, the part the multiplication leaves short, and the emitter draws it with the blend `ONE, ONE` (`ParticleEmitter#postMode`, which replaces the old `modulate` flag: 1 multiplies, 2 adds). It is drawn after the multiplying pass, with the redraws left out (they were drawn in the first one).
- **When:** only if some effect read inside the particle can brighten beyond a multiplication (`ParticleColorPass#needsAdditive`): a Grade with positive brightness, a Tint in the add or the replace mode, or a Paint toward a colour, each with a strength above 0. A plan with only multiplying effects costs two passes, not three.
- **The setting** `particle_mask_additive_pass` (category Iris improvements, on by default; 22 languages) turns that pass off. With it off those effects look weaker on dark particles, as before this change.
- The tooltip of the toggle now says that effects that brighten add a third pass that the setting can turn off.
- The light of that added residue is not the pack's (it is an addition of light, drawn after the composition).
- Compiled, not run in game; to check: the brightness of a Grade over dark and over black particles with a shader pack, with the setting on and off.

**Refinement of the condition of the additive pass.** `needsAdditive` no longer decides by the mode and a strength above 0. It asks how much light the effect can put on a dark texel, which is where a multiplication fails: the brightness of a Grade; the strength times the brightest channel of the colour for an additive Tint, a replacing Tint and a positive Paint. Under 0.02 (`ADDITIVE_MIN`) it counts as nothing, so a Tint that replaces toward black or toward a very dark colour, or a Grade with a brightness of 0.01, no longer costs the third pass. A replacing Tint toward a bright colour still does (it can light up a dark texel). Compiled, not run in game.

**Positive brightness as light of its own (after a game test with white-grey sprites).** A negative brightness worked and a positive one did not: the effects are measured against the colour of the particle, the brightness is clamped at 1, and a white-grey sprite is already near 1, so the residue was almost zero; but the pack draws that sprite darker than its colour, so nothing lit it. In the post-composite draw the program now splits the brightness: `particleEffects` (a copy of the loop of `bbsApplyEffects`) keeps a negative brightness in the multiplying pass and leaves the positive one out, and the additive pass (`bbsParticlePost` 2) adds `particleLift()`, the sum of the positive brightness of the grades by the weight of their masks, **whatever the colour of the particle is**, plus the residue of the other effects as before. A brightness of 0.4 therefore adds 0.4 of light on the pixel of the pack (unlit, additive), also over a white sprite. This differs from the no-pack draw, where the same brightness is clamped against the colour of the sprite. Compiled (resources), not run in game; to check: positive and negative brightness over white-grey and dark particles with a shader pack, and a mask that covers only part of a particle.

**Contrast over 1 and the whites (same cause as the brightness).** A contrast over 1 pushes a light colour past 1 and the effect is clamped, so against a white-grey sprite the multiplication adds nothing, while the pack draws that sprite darker than it is: the whites were lost, the blacks kept (a multiplication can darken). The additive pass now also adds `particleOverflow`: for each grade with a contrast over 1, what the contrast pushes above 1 on the colour of the particle (after the hue and the saturation), by the weight of its mask. The multiplication keeps handling what is under 1, so nothing is counted twice. `needsAdditive` also asks for the pass when the contrast of a grade is above 1.02. Limits: it is worked out on the colour of the particle, before the other effects of the stack; the light it adds is not the pack's. Compiled, not run in game.

**The rest of the parameters of the grade (the same failure, found by reading).** The multiplying pass cannot create a channel from zero, light up a black texel or push past white. Besides the brightness and the contrast over 1 (done), three more cases failed: a **contrast under 1** (the blacks are lifted toward 0.5: a black texel kept a factor of 1), a **saturation different from 1** and a **hue turned** on a coloured sprite (a red texel turned to green needs a green channel that it does not have). The additive pass already adds the residue `max(effect - colour * factor, 0)`, which for a channel of 0 is the whole effect, so the only thing missing was asking for the pass: `ParticleColorPass#gradeNeedsAdditive` now asks for it when a grade has a brightness above 0.02, a contrast further than 0.02 from 1, a saturation further than 0.02 from 1, or a hue turned more than 1 degree. Consequence: almost any grade with a mask read inside the particle now costs the third pass (the setting `particle_mask_additive_pass` turns it off). Tint (multiply: exact; add, replace: by the residue), Paint (negative: exact; positive: by the residue) and Alpha (CPU) have no further case. On white-grey sprites the hue and the saturation change nothing, as without a pack. Compiled, not run in game.

## 21. Glint on particles: two fixes after a game test (in-game verification pending)

**1. Z-fighting of the glint (no shader pack).** The glint redraws the quads the draw wrote with another program (the own program of the glint) and the depth function `LEQUAL`: two programs do not give bit-identical depth for the same quad, so the test passed and failed from pixel to pixel. A particle has a single face (the billboard writes one quad, no back face), so the cause is not the faces behind; it is the depth of the redraw against its own draw, and against another particle that is almost coplanar. `ParticleFormRenderer#drawGlint` now runs the redraw with a polygon offset of (-1, -1), as the post-composite draw does. It is not applied under a pack, whose glint layer tests for **equal** depth (an offset would make it fail). If a flicker is left between two particles that overlap at almost the same depth, it comes from the draw itself (they z-fight there too).

**2. Under a shader pack the Form and the UV mapping looked the same, and the pattern was repeated much more.** The glint of a pack is the layer of the game, which reads the UV as it comes, and for the Form mapping the form must write the position as UV; the particles did not, so both mappings read the sprite UV. On top of that `GlintUvScale` multiplied the size by the width of the texture over 8 (it assumes the density of a model, 16 pixels per block), which for the texture of a particle (a big atlas, with the sprite a small part of it) repeated the pattern many times too much. Now (`GlintModelPass#supportingExplicitUv`, only for the layer of the game; the own program is untouched):
- the estimated scale is **not** applied;
- the billboard writes the UV of the glint itself, in units of the pattern (two per block): for the **Form** mapping the position in the world, with a fixed projection `((x + z) * 0.7071 * 2, y * 2)` and the world position brought back by a period of 2048 blocks, so one pattern runs across the field; for the **UV** mapping the position on the sprite times its size in blocks, so each sprite has its own piece.

Limits: the Form mapping under a pack is one planar projection, not the three planes blended of the own program, so a sprite seen from the side shows a stretched pattern. The glint of a pack tests for equal depth against particles that the pack drew with another program, which may leave parts of it out; that is not changed. Compiled, not run in game.

**Stripes seen from above (Form mapping under a shader pack).** The fixed projection `((x + z) * 0.7071 * 2, y * 2)` has no height along a sprite that lies flat: seen from above, a particle has a constant `y`, so the pattern was stretched into lines. The billboard keeps the real normal of the sprite in the glint pass (`glintFacing`, before the constant one that the own program reads) and the UV of the Form mapping now drops the axis the normal points along: a sprite facing up projects on `(x, z)`, one facing along x on `(z, y)`, any other on `(x, y)`, always at two units per block. **Limit:** a sprite takes one plane, so the pattern is continuous inside a sprite but not between two sprites that face different axes. Compiled, not run in game.

**The pattern jumped when the camera turned (Form mapping under a shader pack); the own program after the composition.** The plane of the last change was chosen by the normal of the sprite, and a billboard faces the camera, so its normal follows the camera: when the dominant axis changed, the sprite changed plane and the pattern jumped. A camera-independent single plane always has directions in which a sprite is stretched, and the glint layer of a pack cannot blend planes. So under a shader pack the glint of a particle form is now drawn **after the pack composed the frame, with the own program of the glint** (`GlintModelPass#forcingOwnProgram`, new; `ParticleFormRenderer#deferGlint`, through `SoftFlatDraw#deferPostComposite`, copying what it reads as `deferMasked` does). The own program reads the world as the three planes blended with equal weights (the constant normal of the glint pass), so the pattern depends only on the position in the world: **it does not change with the camera and it is not stretched from above**. The sprite alpha limits it, the polygon offset avoids the z-fighting, and a step hold applies. It is queued after the masked draw. The explicit UV of the previous changes stays for the case in which the draw cannot be queued (a preview). **Limits:** that glint is not the glint of the pack (no pack light, no bloom: the style has darkness and blend of its own); it is drawn over the frame, so a translucent object in front of the particles may be covered. Compiled, not run in game.

**Z-fighting of the UV mapping (without a pack, and in the glint drawn after the composition).** The polygon offset of the first fix settled the glint of a sprite against its own draw, but not two particles that overlap at almost the same depth: they took turns to pass the `LEQUAL` test and flickered, which the Form mapping hides (both draw the same pattern at that point) and the UV mapping shows (each sprite has a piece of its own). Now the glint pass of the particles draws them **nearest first** (`ParticleEmitter#nearestFirst`, by the distance of each particle to the camera, only while `glintPass`) with **depth writes and the strict test `LESS`** (set in the draw callback, so the pass restores the state as it did). The first sprite that passes writes its depth (with the offset), and the ones behind it, or at the same depth, fail: only one glint per pixel. **Limits:** the glint writes its depth (shifted by the offset) into the depth buffer, a tiny amount, over the particles; the order is by the centre of the particle, so two sprites that cross each other are resolved by their centres, not pixel by pixel; the glint layer of a pack, if it ever draws live under a pack, is left with its own test (equal depth). Compiled, not run in game.

**Flicker of the UV mapping, second cause (the own program).** The depth order fixed the overlap of sprites, but the Form mapping (which was already clean) and the UV mapping share the whole depth path, so what was left in the UV mapping lay in its shader: the own program sized the pattern from the derivatives of the position and of the UV (`unitsPerUv`), and for a sprite of an atlas, whose UV is tiny and far from zero, that ratio is noisy; near an edge of its grid of steps neighbouring pixels (and frames, as the sprite changes size) took different steps, which looked like z-fighting. Now a form that writes the UV itself (`supportingExplicitUv`) gives the **own program** the UV mapping explicitly too: the pattern coordinate in UV0 (position on the sprite, in units of the pattern) and the place on the texture that limits the glint in the overlay (`UV1`, fixed point 15 bits), selected by the new uniform `ExplicitUv` (`GlintModelPass#own`; `isOwnExplicitUv`), so there is **no estimate from derivatives**. The deferred glint under a shader pack now also runs inside `supportingExplicitUv`. Models are untouched (`ExplicitUv` is 0 for them). **Limit:** the pattern is tied to the corner of each sprite and grows with it. Compiled, not run in game.

**Sorting and depth writes of the glint removed.** Once the explicit UV of the own program removed the flicker of the UV mapping, the nearest-first order (`ParticleEmitter#nearestFirst`) and the depth writes with `GL_LESS` of the glint callbacks were not needed, and went against the decision not to sort particles (soft particles behind soft particles are left to the blend). The glint is back to the order of birth, `LEQUAL` and no depth writes; the polygon offset stays. Compiled; the UV mapping was confirmed in game before this removal, the removal itself not yet.
