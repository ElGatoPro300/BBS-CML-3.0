# Shader modifiers — research note

> **Status:** research only (2026-12-03, last updated 2027-01-02). No blueprint and no phases yet; the technique was tried in game with a throwaway spike (section 14.11). **Section 14 is the current design for effects on forms** (redraw over the lit form, the clip-position bridge for holes and their shadows, and the screen colour for effects that replace the base colour); mode D is rejected. Where an earlier section disagrees with section 14, section 14 wins. It gathers what other Minecraft rendering projects do with custom and prefabricated shaders, so the design of the **Shaders** category of modifiers (`ModifierUiCategory.SHADERS`, empty today) starts from proven ideas instead of guesses.
> **Purpose and rule:** the projects listed in section 2 were studied to learn their **architecture and ideas**, not to take their code. **No code is copied from them**: the 3.0 system is written from scratch on its own contracts (Domain / Adapter split, capabilities, zero-UI domain). Studying how others already solved the same problems cuts the design work and, above all, the research, the spikes and the in-game testing: it avoids inventing from zero what has already been proven to work (or proven not to). Some of the studied projects carry non-commercial licenses, which is one more reason to take concepts only. Credit for each idea goes to its project.
> Related: [modifier-effects-architecture-blueprint.md](modifier-effects-architecture-blueprint.md) (capabilities, `ICopyDrawEffect`), [shader-pack-patches.md](shader-pack-patches.md) (what already depends on pack patches), [framebuffer-pbr-blueprint.md](framebuffer-pbr-blueprint.md), [how-to-modifier.md](how-to-modifier.md).

## 1. Goal of the future series

1. A **Custom shader** modifier whose keyframes point to shader files supplied by the user, with its parameters animatable like any other modifier parameter.
2. **Prefabricated** shader modifiers shipped by the mod, built on the same system.
3. Room for a **node-based shader editor** in a later update, without redesigning 1 and 2.
4. Working under Iris shader packs **without a patch per pack** wherever possible.

## 2. What was studied

| Project | Kind | License | What it showed |
|---|---|---|---|
| [Photon](https://github.com/Low-Drag-MC/Photon) | Node-based VFX mod (particles, timeline, shader graphs, post-processing graphs, Unity-style; NeoForge) | CC BY-NC-SA 4.0 | The most complete reference: a single interface for hand-written and node-built shaders, compile targets, variant caching, a per-frame request stack for post effects, a pass graph compiled to a flat plan, and compositing over a shader pack. Its node graph and compiler come from separate libraries (LDLib2, KilaGraph). |
| [KilaGraph](https://github.com/Low-Drag-MC/KilaGraph) | Node graph and shader graph library used by Photon (MC 26.1, built on LDLib2) | MIT | Shader graphs that compile to render types, and a **pack-agnostic injection** of each material's surface into the shader pack's own gbuffers programs, so the pack lights it (section 9). |
| [LDLib2](https://github.com/Low-Drag-MC/LDLib2) | UI and node graph toolkit under KilaGraph and Photon | LGPL-3.0 | The node editor canvas, graph model and shader holders (variants by defines). The large UI piece a node editor needs. |
| [BBS Photon Addon](https://github.com/ElGatoPro300/bbs-photon-addon) | Addon that exposes Photon effects as a form | MIT (with credit) | Post effects driven from a form: effect id + parameters + weight submitted every frame. Confirms the request-stack model maps well onto forms and keyframes. |
| [BBS VFX](https://github.com/xavineditor/BBSVFX) | Cinematic VFX addon (blend modes per form and per bone, impact frames, dissolve, volumetrics) | MIT | The main reference for **per-form shader effects under any shader pack without patches** (section 4). |
| [IRLights](https://github.com/quaIett/bbs-irlights-addon) | Dynamic lights addon | MIT | Deep pack integration done through declarative patch files: 2,600–3,400 lines **per pack**. Shows the real cost of patching packs. |
| [BBS dof](https://github.com/123-123-A/bbsdof) | Depth of field addon | MIT | A full-screen pass on the world framebuffer that stands down (and logs once) when the pack leaves no readable depth. |
| [BBS Curve Fixer](https://github.com/quaIett/bbs-curvefixer-addon) | Makes every float option of a shader pack animatable | MIT | GLSL only needs **integers** as compile-time constants (array sizes, loop bounds); a float can always be a per-frame uniform. |

None of these projects, nor any addon listed on MC百科 (MCMOD) or Bilibili, loads **user-written** GLSL on forms, and none offers a set of **prefabricated material shaders** (hologram, fresnel, toon, distortion...) that can be assigned to any existing form:

- BBS VFX only applies **blend modes** (whole form or per bone: the form is drawn as usual and then composited over the scene with a blend shader) and a **dissolve** used by its smear copies; its other shaders (explosion, beam, dome, smoke, cracks) belong to **new forms** of its own, not to effects on existing forms. It is the reference for *how* to run under shader packs (section 4), not for the material system.
- BBS Photon Addon draws Photon effects as one more form, with Photon's own materials; it does not apply them to models or other BBS forms.

The material side of the design (prefabricated and custom surface shaders) therefore only has Photon (its modular Kila material and its custom shader material) and its library KilaGraph as references. Section 9 studies how both keep custom materials working with and without a shader pack, and with transparency.

## 3. Concepts to reuse

### 3.1 One shader source interface

Hand-written shaders and node-built shaders are interchangeable **sources**. Each source yields GLSL plus a **parameter schema**, and the schema is read from the shader itself:

- every sampler becomes a texture input;
- every float / vec uniform becomes an animatable parameter (integers only where the author marks them);
- a fixed list of **engine-managed uniform names** (matrices, viewport, camera, time, scene colour, scene depth, weight) is reserved: bound by the engine, never shown as parameters.

A node editor later is just another source that emits GLSL. This is the seam that keeps goal 3 open.

### 3.2 Compile targets and a versioned include

The generic part (nodes, or the user's code) never reads raw vertex attributes. It reads them through a **versioned include** that the mod owns (a struct of position, normal, UV, colour, light, object/world spaces). The mod can change its internal vertex layout without breaking user shaders. The include also declares the coordinate spaces, so "object", "world" and "view" mean the same in every render path.

### 3.3 Two families of shader

- **Surface / material** shaders: run while a form is drawn.
- **Full-screen** shaders: post passes over the scene, globally or restricted to a mask.

### 3.4 Variants and failures

- A prefabricated "uber" shader with switchable modules (`#define`s) compiles one **variant per set of enabled modules**, cached by a structure hash.
- A shader that fails to compile falls back to a safe program and shows its error in the inspector. Global defines must be cleared on both sides of a build, or they leak into the next program.

### 3.5 Per-frame request stack for full-screen effects

Every frame, each source calls `submit(effect, params, weight)`. Requests to the same effect are blended by weight (Volume-style: ascending-weight lerp, non-lerpable values take the highest weight), sorted by effect priority, executed once, and **dropped at the end of the frame** if nobody renews them. A modifier fits this as it is: its evaluation submits, its weight and parameters are keyed channels.

### 3.6 Pass graph compiled to a flat plan

A multi-pass effect is a small DAG of passes. It compiles to a topologically ordered list with transient render targets (first / last use), so a pool can alias them. Version 1 only needs single passes and short chains; the DAG matters once nodes arrive.

## 4. Running under shader packs without patches

Every studied project that works under any pack does the same thing: it **draws after the pack's composite** (at the end of the world render), where a mod's own program is visible, instead of inside the pack's gbuffer programs.

How BBS VFX does it for a form:

1. A hook intercepts the top-level form draw and **cancels it** in the main camera pass (the shadow pass is left alone, so the form still casts a shadow).
2. The complete world depth is captured at the last world-render event, the only point where it is reliable both with and without a pack.
3. At the end of the world render the form is **re-rendered alone** into an offscreen buffer (colour + coverage in alpha), depth-tested against the captured depth.
4. A composite shader blends it over the scene.
5. Per-bone variant: the affected bones are hidden in the normal draw and composited per group (same mode and strength).
6. Translucent effect geometry uses weighted blended order-independent transparency after the pack, with opaque depth captured before water and clouds, so those show through.

Its own notes list the costs:

- The re-render takes the **no-pack path**, so the form **loses the pack's lighting, received shadows and PBR**.
- The form is drawn twice.
- Translucent world geometry does not occlude it.
- Several GL-state traps: Minecraft's cached GL state not matching the real one, the Iris attribute layout of the model buffers, and the bound framebuffer at the capture point being the empty backbuffer on some versions.

## 5. Execution modes for a shader modifier

### 5.1 The modes at a glance

A mode is **how** an effect is drawn. It is internal: the user picks an effect, not a mode.

| Mode | What it does, step by step | Light on the form | Can open holes | For what | Status |
|---|---|---|---|---|---|
| **A** | BBS draws the form once, with the effect inside its own shader | BBS only | Yes | Effects without a shader pack | Replaced by F. Its hook in `model.fsh` would only return for L4 |
| **B** | The form is taken out of the scene, drawn alone in its own buffer, and put back with the effect | The one of the game, not the pack's | Yes | What leaves the silhouette: flames, halos, turbulence | **Planned**, second delivery |
| **C** | The form is drawn as always; then a filter runs over the pixels it covers | Kept | No | What moves or mixes pixels: Pixelate | **Planned**, first delivery |
| **D** | The effect is written inside the shaders of the pack | The pack's | Yes | — | **Rejected**: it depends on the source of each pack |
| **E** | The form is drawn with a shader of the mod into a layer that is handed to the pack | The one of the shader, not the pack's | Yes | Particles and materials of Photon | Out of the core, in the Photon addon |
| **F** | The form is drawn as always; then it is drawn again on top with the effect, which reads the colour already lit | Kept | Only with the bridge | What changes or adds to the look: hologram, fresnel, scan lines, glow, tints | **Main route**, second delivery |
| **Bridge** | The pack's program says where it puts each vertex; the holes are cut there before the pack draws | Kept, and light goes in through the holes | **Yes, with their shadow** | Dissolve, cuts, invisible zones. It works together with F and G | **Planned**, third delivery |
| **G** | The new colour of the form is drawn into a screen-size buffer, and the pack uses it as the texture of the form | The pack lights the new colour | Only with the bridge | What replaces the look: marble, gold, a Photon material | **Planned**, third delivery |

Global effects (the whole screen) are not in the table: they are passes over the finished picture and draw no form.

### 5.2 Details and references

| Mode | How | Under a shader pack | Reference |
|---|---|---|---|
| **A. In-pipeline** (replaced by F) | A hook function in the mod's model program (`model.fsh`), one compiled variant per shader | Only without a pack, and in the post-composite (No shading) queue, which already draws with the BBS model program | Photon's modular particle material (Kila); the current colour / PBR path of 3.0 |
| **B. Deferred replacement** | Cancel the form, re-render it alone after the pack, composite with the shader | Always works; **loses the pack's lighting** | BBS VFX (section 4) |
| **C. Filter over the form's coverage** | The pack draws the form normally; its coverage mask is captured; a full-screen pass applies the shader to the scene colour inside the mask | Works and **keeps the pack's lighting**; cannot show what is behind the form (dissolve, see-through) | Photon's mask groups; the glow and outline masks of 3.0 |
| **D. Injected surface** (**rejected**, 2026-12-23) | The material's surface function is injected into the pack's own entity gbuffers programs, gated by a per-draw id; the pack lights it | Depends on the source of each pack; costs a pack recompile when a new shader appears | KilaGraph (section 9.2) |
| **E. Own programs, handed back to the pack** | The form is drawn with the mod's programs into a premultiplied layer that is composited into the pack's translucent layer (or after the pack's final pass) | Works with any pack; **the pack's bloom, fog and tonemap apply**, its lighting and shadows do not | Photon particles and models (section 9.1) |
| **F. Redraw over the lit form** (**main route**) | The form is drawn as always; then a program of the mod redraws the same geometry over it, **reading the colour that was already lit** | Works without touching the pack; **keeps the pack's lighting and received shadows**, and its bloom, fog and tonemap where the pack lights before its translucents (section 14.2) | Photon's materials that read the scene colour (section 14.1) |
| **Clip-position bridge** (companion of F) | The clip positions the pack's own program computes are captured, and holes are cut in the depth with them (section 14.3) | Exact holes, on screen and in the pack's shadow | Own idea, tested outside the game |
| **G. Screen colour** (companion of F) | The effect's new base colour is drawn into a screen-size buffer, and the pack draws the form with that buffer as its texture (section 14.8) | **The pack lights the new colour itself**, with its reflections, fog and shadows | Own idea, tested outside the game |

Proposal: the mode is a **property of each effect**, and the user does not pick it. Effects on the surface of a form use F, with the bridge when they cut holes and G when they replace the base colour; effects that move pixels inside the form use C; effects that leave the silhouette use B. Global full-screen effects (camera clips) use the request stack of 3.5 directly.

## 6. What 3.0 already has

- `ModifierUiCategory.SHADERS` (empty), `RegisterModifierTypesEvent` (addons can register types), the capability pattern (`IGlintModifier`, `IColorModifier`, `IMaterialModifier` write into a per-form table) and the `ICopyDrawEffect` hook on `InstanceDrawState`. A future `IShaderModifier` follows the same shape.
- Render infrastructure: scene depth capture and `PostCompositeDepth`, glow / outline / body masks, the half-float buffer of the framebuffer PBR series, the pack patch adapters listed in `shader-pack-patches.md`.
- **Debt this system can absorb:** `EffectsClip` (553 lines of fixed keys) and seven hand-written post shader classes in `ui/film/effects` (one class per effect, uniform locations by hand, in a UI package). They can become prefabricated effects of the new system.

## 7. Feasibility

| Piece | Feasibility | Note |
|---|---|---|
| Custom + prefabricated full-screen effects (global or masked) | High | Most infrastructure exists; the risk is the contract of the include and the reserved names. |
| Effects on the surface of forms | Medium-high | Mode F, one route with and without a pack (section 14), with B and C for what it cannot do. No pack source is touched. Confirmed in game on cubic models (section 14.11). |
| Node editor | Later, large | The compiler is the smaller part; the **node canvas UI** is the large one. Doing 3.1 and 3.2 right now keeps it additive. |

## 8. Open decisions (before a blueprint)

1. ~~Scope of version 1.~~ **Closed:** three deliveries, each useful by itself (section 14.6).
2. ~~Format of a user shader.~~ **Closed:** one file with a header of directives, where the user writes a function (section 13.4).
3. ~~Default behaviour under a pack for surface shaders.~~ **Closed:** mode F with the clip-position bridge; D is rejected (section 14).
4. ~~Migrate `EffectsClip` and the seven fixed shader classes inside this series or in a separate one?~~ **Closed:** inside it, in the second delivery.
5. ~~Is a pack recompile acceptable for a new surface shader?~~ **No longer applies:** it only concerned mode D. An effect never recompiles the pack.

## 9. Deeper study: with and without shader packs, and transparency

Photon's custom materials look right with and without a shader pack, on particles and on custom models. Photon and its library KilaGraph reach that by **two different routes**, both without a patch per pack. Both are worth taking as ideas.

### 9.1 Photon: own programs, handed back to the pack (mode E)

- Photon always draws its effects with **its own programs**, never with the pack's. Lighting comes from the lightmap and Photon's own dynamic lights (an include any shader can import), so a material looks the same with or without a pack.
- With a pack, the draws go into a **transparent-black HDR premultiplied layer** instead of the scene. That layer is then handed back to the pack:
  - The pack's particle-stage target is found by **probing the bound framebuffer with GL** (draw buffers, attachments, formats), not by trusting the pack's directives or special-casing packs.
  - Three pack architectures are told apart by the pack's own `blend.<program>` declaration and the target format: draw buffer 0 is the scene colour (composite now); it is a premultiplied translucent accumulator (composite now, the pack merges it later); or it holds packed material data, a fixed-point format or several targets (hold the layer back and composite it after the pack's final pass). When nothing safe can be resolved, Photon skips drawing rather than corrupting the frame.
  - In the first two cases the **pack's bloom, depth of field, fog and tonemap apply to the effects**, so they look like part of the pack's image. In the third they miss them, a trade Photon accepts and reports.
- The pack's depth texture is attached to Photon's layer, so effects are occluded by the world. The shadow pass is skipped entirely: Photon effects cast no pack shadows.
- Capabilities a pack prevents are **reported once per pack** (a "degradation" list shown in a command and in the editor), so a limit never looks like a bug.

### 9.2 KilaGraph: the surface injected into the pack's programs (mode D)

> **Rejected for 3.0** (author's decision, 2026-12-23): effects must not depend on the source of the shader packs. Kept as a record of what was studied.

KilaGraph's shader graphs for blocks and entities keep their custom shading **inside the shader pack's own gbuffers programs**, so the pack lights, shadows and post-processes them like any entity:

1. Iris compiles **one program per kind of geometry** (all entities share one). The injected code is therefore **conditional**: a `uniform int` surface id is non-zero only while the mod's geometry is drawn and reset to 0 after it; at 0 the pack behaves bit for bit as before.
2. The injection is **generic, not per pack**: every read of the pack's base colour sampler (`gtexture`, `tex` or `gcolor`, whichever the program samples) is replaced by a helper that returns the material's surface when the id is set. The program carries every live surface as one function each, plus a dispatch by id.
3. The surface fills a small struct (albedo, alpha, tangent normal, smoothness, metallic, emission, AO, height, porosity, SSS). Normal and specular values are **encoded as LabPBR texels** and fed through the pack's normal and specular sampler reads, so a pack that supports LabPBR shades them with its own PBR.
4. Vertex displacement works the same way on the pack's vertex program (attribute reads hijacked, gated by the id).
5. The draw is routed to the pack's entity program (solid, cutout or translucent by the material) and also to the **shadow program**, so the material casts pack shadows. The cutout path uses the pack's own alpha test, not the material's cutoff.
6. Safety: each new surface is **compiled alone first** (a failing one is rejected and draws through the pack unchanged), and the whole injected program is validated before Iris compiles it (any failure hands Iris the untouched source). A kill switch disables the integration.
7. Cost: a new surface needs the pack programs **recompiled** (debounced, so a burst of new materials triggers one reload; surfaces are cached for the session by content hash, so reopening one costs nothing).
8. Limits it states: only the entity vertex format is routed; packs that do not use one of the standard sampler names keep their own shading for that program; the surface's normal uses the pack's `normal` varying when the pack declares it, a constant otherwise.

KilaGraph targets Minecraft 26.1 and its new render pipeline API, so its Java routing does not port to 1.21.1 as it is. The **GLSL-level technique** (gated surface id, sampler hijack by name, LabPBR encoding, validation and passthrough) does not depend on that API.

### 9.3 Transparency

| Topic | Photon | KilaGraph | Lesson for 3.0 |
|---|---|---|---|
| Blend | Presets (alpha, additive, premultiplied, multiply, opaque, custom). In a premultiplied layer the alpha channel must carry **coverage**; blends that read the destination (multiply, min, max) cannot be reproduced there and are approximated as additive under a pack, with a reported degradation | Translucent materials go to the pack's translucent entity program; the pack decides the blend | A material declares its blend; each mode knows which blends it can honour and reports the rest |
| Order | Per-quad distance sorting; **back faces first** (a second pass) for closed transparent meshes such as shields or orbs; no order-independent transparency | Whatever the pack does with translucent entities | 3.0's soft queue already sorts per draw and per cube; back-faces-first is a cheap per-material option worth keeping |
| Water and clouds | A "late" mode depth-tests against an **opaque-only depth snapshot** taken before translucent terrain and composites after clouds and weather, so effects are not cut by water or painted over by clouds | — | The same snapshot idea BBS VFX uses for its translucent volumes |
| Soft edges | Soft particles: fade against the scene depth near opaque surfaces | Scene depth node (reads the pack's `depthtex1`) | A depth-fade input for surface shaders |

### 9.4 How this maps onto 3.0

- **Every form, with and without a pack:** mode F (section 14). It takes from Photon the materials that read the scene colour, and the way it finds where a pack can take colour.
- **No shading forms:** the post-composite queue already draws them with the BBS model program after the pack, so an effect on them goes in that same draw.
- **Translucent forms:** the soft queue already replays them after translucent terrain; the redraw goes right after each one, in the same order.
- **What 3.0 already patches in the packs** (`ColorMaskShaderTransformer`, `MaterialShaderTransformer`, `PackEmissionAdapter`, see `shader-pack-patches.md`) stays as it is. The shader API adds nothing to it.
- **Traps worth knowing beforehand** (from both libraries): never write into a multi-attachment pack framebuffer with a single-output shader (use a private single-attachment framebuffer); do not bind Minecraft's main target while compositing under Iris (it re-arms Iris' colour and depth lock); after a pack reload GL reuses program ids, so every cache keyed by program id must be dropped; keep the mod's samplers and uniform blocks on high units and binding points so they do not collide with the pack's; Iris matches vertex formats by identity, so a structurally equal but different format silently misses its attribute layout.

## 10. First prefabricated effect: Pixelate

A pixelation ("censor") modifier is the proposed first effect of the series: it runs in mode C (a full-screen pass inside the coverage mask of what the modifier reaches), so it works the same with and without a shader pack, keeps the pack's lighting, needs no injection, and respects the scopes (form, limbs, body parts) through the mask. Once it works, every other effect of that mode is "one more shader" on the same runtime.

A Photon shader the author had at hand (a shockwave material with a pixelation part) was studied for this. It has two modes:

- **Screen space:** the screen UV is snapped to a grid (`(floor(uv * grid) + 0.5) / grid`) and the scene colour is read at the centre of each cell. Stable at any angle, since the grid is fixed to the screen. This is the basis to keep.
- **Mesh UV:** the mesh UV is snapped to cell centres and the UV offset is turned into a screen offset with a matrix built from `dFdx` / `dFdy`. It only looks right when the surface faces the camera: the UV-to-screen mapping is projective, so a linear step in screen space is only valid near the fragment; each fragment of a cell computes its own centre from its own derivatives, so a cell is not one flat colour; and at grazing angles the UV matrix is nearly singular. The fix, if ever needed, is to take the linear step in object or world space (where the position is exactly affine in the UV inside a triangle: `P + dP/dUV · Δuv`) and project that point exactly. **Out of scope:** the mesh UV mode is left to a separate custom shader or a later effect; a form made of many cubes with separate UVs would be pixelated face by face anyway.

What the Pixelate modifier should do:

- **Grid in pixels** (block size in screen pixels: `floor(gl_FragCoord.xy / size)`), not a cell count per screen, so cells stay square at any aspect ratio.
- **Average of the cell, not its centre:** reading one point per cell makes the blocks flicker when anything moves. Downsample the masked image to the grid resolution with a box filter, then upsample with nearest filtering.
- **Blocky silhouette:** a cell is pixelated as soon as any of its pixels is in the mask, so the outline of the form is pixelated too and does not give its shape away (what a censor needs). An option can keep the exact silhouette instead.
- **Occlusion:** the mask respects depth, so a wall in front of the form is not pixelated.
- **Optional anchor to the form:** shift the grid by the projected centre of the form, so the blocks do not swim while the form moves.
- **Keyed parameters:** block size, edge mode, padding, strength. A later "glitch" option can vary the block size by regions through a texture, as the studied shader does.
- No geometry shader is needed.

## 11. Rough estimate

Everything discussed except the node editor, with a minimal seam for it. **Updated 2026-12-23** for section 14: mode D is gone. Wide margins: blocks 8 and 9 carry most of the uncertainty until the in-game spike. Measured against the repository at beta-11: about 490,000 lines of Java, 9.5 MB of compressed classes (about 19 bytes per line), a 15.3 MB jar; the modifiers code is about 73,000 lines, the outline family about 24,000, the Glint series (G0–G12) about 4,700.

| # | Block | Phases | Difficulty | Java lines | Other |
|---|---|---|---|---|---|
| 1 | Domain contracts: effect descriptor, parameter schema, reserved names, modes, `IShaderModifier`, per-form table, request stack logic, user shader header parser; tests | 3–4 | Medium | 1,500–2,500 | — |
| 2 | Runtime: loader that reads the shader's uniforms, variant cache and fallback, pass executor, pooled targets, request stack, engine uniforms, hot reload | 4–6 | High | 2,000–3,000 | — |
| 3 | Mask service by scope (form, limbs, body parts, depth, with and without a pack), reusing the outline and glow masks | 2–4 | Medium-high | 800–1,500 | — |
| 4 | **Pixelate** (mode C, section 10) | 2–3 | Medium | 600–1,000 | 150–250 GLSL |
| 5 | **Custom shader** modifier: keyed file, versioned include, picker, errors in the inspector | 3–5 | Medium-high | 1,200–2,000 | 200–400 GLSL |
| 6 | Global full-screen effects on the same request stack (camera or film clip) | 1–2 | Medium | 500–900 | — |
| 7 | Migration of `EffectsClip` and the seven fixed shader classes | 3–5 | Medium | +1,500 new, about −2,500 removed | **net negative** |
| 8 | **Mode F**: the redraw across the four ways forms are drawn, the moment before translucents, the detection of where the pack takes colour | 6–10 | High | 2,000–3,500 | 200–400 GLSL |
| 9 | **Clip-position bridge and screen colour**: a spike in game first (1), then capture, depth cut, shadow pass, fallbacks (4–7), and mode G with the Lighting option (2–3) | 7–11 | High | 2,100–3,600 | 100–200 GLSL |
| 10 | ~~Mode E~~ out of the core (section 13.1); its target detection moves to block 8 | — | — | — | — |
| 11 | Mode B (an isolated form), for effects beyond the silhouette | 2–3 | High | 1,000–1,800 | 100–200 GLSL |
| 12 | **Minimal node seam** (below) | 1–2 | Low-medium | 400–800 | — |
| 13 | Pure-Java checks, guides, series closures | 3–5 | Low | 800–1,500 | — |

Plus about 150–250 new string keys in the 22 languages (about 3,500–5,500 lines of JSON).

**Totals:** about **40–60 phases** (the blocks add up to 37–60) and roughly **15,500–27,000 lines** of new code, closer in size to the outline family than to a single series.

**Weight in the jar** (calculated for the first version of this table, so an upper bound): classes +0.35–0.6 MB compressed; strings about 0.35–0.55 MB uncompressed, 0.08–0.12 MB in the jar; GLSL 80–150 KB uncompressed, 25–45 KB in the jar. In all about **+0.4–0.8 MB** on 15.3 MB (3–5 %); about 4–6 % more source code.

**Minimal node seam (block 12),** so that a future addon can add a node editor without touching the core:

- an `IShaderSource` interface (GLSL plus parameter schema); the hand-written shader is its first implementation;
- a registration event for sources, like `RegisterModifierTypesEvent`;
- an "Edit…" hook in the modifier panel that a source fills when it has its own editor;
- the versioned include and the reserved names as a public, documented contract (`docs/ADDONS.md`).

A node addon then only compiles its graph to GLSL that meets that contract and brings its own canvas.

**Deliveries** (they replace the former tiers; section 14.6):

- **First** (blocks 1–6 and 12): about 16–26 phases. Pixelate, custom full-screen and masked shaders, global effects and the node seam. Moderate risk.
- **Second** (blocks 7, 8 and 11): about 11–18 phases. Effects on the surface of a form, isolated forms, and the migration.
- **Third** (block 9): about 7–11 phases. Exact holes and their shadows, and new base colours lit by the pack. Its spike runs before the first delivery.
- Block 13 is spread over the three.

A read-only spike of what the masks and the current post shaders let the runtime reuse would narrow the figures of the first delivery.

## 12. Photon materials as surfaces, and transparency by zones

### 12.1 Routes to apply a Photon material to a BBS form

Goal: a "Photon material" modifier (roadmap line L4) that keeps the form's lighting with and without a pack.

| Route | Without a pack | With a pack | Materials | Integration with BBS |
|---|---|---|---|---|
| **(a)** Feed the form's geometry to Photon's CPU path | Lightmap and Photon's dynamic lights, not BBS lighting | The pack's bloom and tonemap, **not its lighting** (mode E) | **All** (graph, hand-written custom shader, Kila, sprite) | Poor: geometry capture per form family; loses the soft queue, the BBS effects and picking |
| **(b)** A full program compiled for BBS forms | Whatever lighting the graph does, without the BBS effects | Not lit by the pack; Iris can mask the writes of a program it does not manage | Graphs only | Medium |
| **(c)** **The material as a surface** | **BBS lighting and every BBS effect** | **Open again:** it relied on mode D, now rejected (see below) | Graphs, and Kila through Photon's Kila-to-graph exporter | **Best**: BBS draws its own geometry |

**Under a pack, route (c) has to be studied again** (2026-12-23). A material that only adds to the lit form (scan lines, emission, fresnel) fits mode F as it is. One that **replaces the base colour** does not get the pack's lighting from it, because the redraw reads a colour that is already lit (section 14.5). **Mode G (section 14.8) is the candidate to solve it**: the material's albedo would go through the screen colour and the pack would light it. To confirm with the spike and close before the L4 blueprint. Without a pack the route needs a surface hook in `model.fsh`, which mode F does not build, so that hook becomes part of L4.

Route (c) is still the preferred one. The graph is compiled into a function that returns albedo, alpha and emission (normal and PBR where available) instead of a full program; the lighting built into the graph is removed through the compiler's seams (`litVertexColor()`, `blockVertexColor()`); per draw only the material's uniform block, samplers and the film time are bound. Photon-only nodes (particle data, custom data, dynamic lights) degrade to defaults on a form. Route (a) stays as a fallback for materials that are not graphs and for emissive effects.

**KilaGraph versions:** the 26.x branches already produce the surface as a function (`buildInjectionSnippet()`, with the full PBR struct). The 1.21 branch (Photon 1.21.1, BBS 3.0) does not: its fragment output is only base colour, alpha, emission and a cutoff (`FragmentOutputs`), and the final assembly (`assembleFragment`) is private, while the input seams (attributes, spaces, scene samplers, vertex inputs and prologue) are protected. On 1.21.1 the options are an upstream seam or backport, assembling the function from the generated fragment source, or a later port to 26.x.

### 12.2 Transparency or invisibility by zones

A surface returns **alpha**, so a shader can hide or fade parts of a form by any rule the shader computes: a noise dissolve, a plane or sphere cut, a gradient along the object, a texture mask, a mask driven by keyed parameters. The same applies to user custom shaders on a form, not only to Photon materials. Whole limbs do not need a shader: the Limb scope already reaches them; the shader is for zones **inside** a limb or across limbs.

| Case | Without a pack | With a pack | What it needs |
|---|---|---|---|
| **Invisible zones** (alpha 0, cutout) | Exact: the depth is cut first and the form is drawn where it matches | Exact, on screen and in the pack's shadow, through the clip-position bridge (section 14.3) | The effect declares that it cuts holes |
| **Partly transparent zones** (0 < alpha < 1) | Must go through the **soft queue** (sorted, after translucent terrain) | The same queue: the redraw mixes the lit form with a copy of what was behind it | The effect must **declare** that it may be translucent: today the soft queue decides from the form's opacity known on the CPU (`SoftOpacityPolicy`), and a per-pixel alpha computed in the shader is invisible to that decision. Drawn in the opaque path it would write depth and show the wrong things behind it |

Notes:

- The material's alpha multiplies with the form's own opacity (Color Alpha, soft transparency) instead of replacing it.
- In a shadow a zone is a hole or it is solid. Partial transparency keeps using the existing shadow dither of translucent forms.
- Mode C (a filter over the form's coverage) cannot do this, since it cannot show what is behind the form; mode B can, but without the pack's lighting.
- Zones defined in object space need the object-space position as an input of the surface; the BBS compile target provides it.

## 13. Later decisions and clarifications (2026-12-04)

> Updated 2026-12-23 where mode D was mentioned. The current route for effects on forms is section 14.

### 13.1 Scope changes

- **Mode E leaves the core.** The premultiplied layer handed back to the pack (section 9.1) is very heavy (about 5–7 very hard phases, 2,000–3,500 lines) and is mainly the fallback of the "Photon material" modifier for materials that are not graphs. Photon already has that pipeline, so it stays in the Photon addon. **One part comes back** (2026-12-23): detecting where a pack can take colour, which mode F needs.
- **Mode B (an isolated form)** goes in the second delivery: several effects need it (turbulence, effects beyond the silhouette, break-apart dissolves) and it is moderate. The closed-source addon BBS Aura confirms the approach on 1.20 / 1.21 under Iris (a local study note keeps the details).
- **Out of the core:** the node editor (future addon), the "Photon material" modifier and mode E (Photon addon), a procedural effect form (separate idea, below). Large effect libraries are **data, not code**: once the user shader format exists, a prefabricated effect is a shader file with its header, shared like any asset.
- **First phase of L3:** the per-instance parameter schema (finding F3 of [modifiers-audit.md](modifiers-audit.md)), so that tracks and panel rows are generated from a schema instead of per-type string lists and hand-built panels.

### 13.2 Procedural effects: what the shader API covers

| Wanted | Shader API alone? | Route |
|---|---|---|
| Procedural look on the form (noise, scan lines, hologram, dissolve, fresnel) | Yes | Mode F, with the clip-position bridge when it cuts holes |
| Procedural deformation (wobble, inflate, shake) | Yes, to confirm | The geometry is moved **before** the pack draws it, so body and shadow agree (section 14.5) |
| Effects beyond the silhouette (flames, halo, tentacles, rising blocks) | Yes | Mode B with a coverage disc |
| Volumes without geometry anchored to a point or a form (dome, beam, smoke, shield) | Yes | Full-screen pass with depth, raymarching analytic shapes |
| **New geometry** (expanding rings, sparks, ribbons, bolts, grids) | **No**: a shader does not create triangles | A **procedural effect form** (like the closed-source BBS FX Toolkit), particles or Photon; it can then carry a material from the API |

The procedural form is a separate idea (its own form or an addon), not part of the shader API: the geometry gives the shape, the shader API the look.

### 13.3 Several effects at once

Not limited to one effect per form, provided composition is designed in from the first delivery:

- **Screen and mask effects** chain as passes in stack order (each reads the previous result).
- **Surface effects** compose inside the shader: each effect is a function that takes a surface and returns a surface, chained in stack order; each active combination compiles once as a cached variant (like Photon's Kila modules).
- **Isolated-form effects** share **one buffer per form** and run as passes on it (cost per form, not per effect).
- **Across families** the pipeline order is fixed: surface (right after the form is lit), isolation, mask and screen, then global; inside a family the stack order rules. Each modifier keeps its own scope.
- **Requests to the same global effect** blend by weight through the per-frame request stack.
- **Limits:** cost per pass and per isolated buffer (a warning or a configurable cap, like BBS Aura's); first-use compile of a new surface combination; two effects that both **replace** the same thing do not mix (the last one wins). Each effect therefore declares its family and whether it **modifies** or **replaces**.
- **Under a pack** nothing changes: the combination is a variant of the mod's own program, so the pack is never recompiled and there is no limit of slots.

### 13.4 Proposed base contract (step 0, to sign off before the L3 blueprint)

1. **The user writes a function, not a program.** The engine generates `main()`, the inputs and the outputs. Per family: `vec4 bbs_effect(BbsInput i)` for screen, mask and isolated effects; `void bbs_surface(inout BbsSurface s, BbsInput i)` (and an optional vertex counterpart) for surface effects. This one choice makes chaining (13.3), node-addon output and Photon materials (L4) fit the same contract. A surface effect also receives **the lit colour of the form** and says whether it cuts holes (section 14).
2. **One file with a header of directives**, parsed line by line and invisible to GLSL, for example:
   ```glsl
   #pragma bbs version 1
   #pragma bbs family surface
   #pragma bbs blend modifies translucent
   #pragma bbs param float strength 0.5 range(0, 1) group(main)
   #pragma bbs param color tint #00ffff group(main)
   #pragma bbs param texture mask none
   ```
   Parameter types: float, vec2–vec4, colour, bool and enum (as integers), texture (a `Link`, like texture modifiers). Every parameter is a uniform, so everything is keyable; no user `#define`s.
3. **A versioned include** (`bbs:shader_v1`): scene colour, scene depth, the scope mask, screen UV and pixel coordinates, resolution, **film time** (seconds and tick), a per-instance seed, object-space position and normal, the position and normal in the **reference pose** (section 14.12), view direction, plus helpers (noise, hue). A new version is added beside the old one; old files keep working.
4. **Reserved names:** the `bbs_` and `Bbs` prefixes belong to the engine. User parameters are renamed per slot by the engine (for example `s0_strength`), so chained effects never collide.
5. **Files** live in the BBS assets folder and are referenced by `Link`, with hot reload; a compile error shows in the inspector and the effect falls back to a pass-through.
6. **How to validate the contract before coding:** write three sample shaders against it (Pixelate as a mask effect, Hologram as a surface effect, a custom glitch as a screen effect) and check that a node graph and a Photon surface could compile to the same function signatures.

## 14. Effects on forms without touching the packs (2026-12-23)

Decided with the author: an effect must work on any form, with and without a shader pack, **without patches per pack and without depending on the source of any pack**. That rejects mode D. The effect is also not drawn into the form's texture as the normal route (section 14.7).

### 14.1 What Photon added on a second reading

Photon was read again (branch `1.21`, v2.2.14; ideas only, as section 2 says). Three things matter here:

- Its materials can **read the scene colour**, and under a pack that is the pack's own texture: already lit, before the tonemap. A material drawn on the geometry of a form can therefore change the lit form instead of replacing it.
- It hands its image back **before** the pack's final passes when the pack allows it, so bloom, fog and tonemap apply to it. When it cannot, it draws after them (section 9.1).
- The decision comes from asking OpenGL what the pack's target is, never from a list of packs.

### 14.2 Mode F: redraw over the lit form

1. The form is drawn as today, by BBS or by the pack.
2. Once the light is computed, the same geometry is drawn again with the effect's program, which receives the lit colour, the object position and normal, the UV, the depth and the film time.
3. The pack goes on with its own passes.

**When.** Iris runs the pack's deferred passes as translucents begin (`beginTranslucents`: it copies the depth without translucents, then runs them). The redraw of an opaque form goes **right after that and before the water**. BBS has no hook at that point yet: `SoftFlushScheduler` uses `AFTER_TRANSLUCENT` and `LAST`. For packs that light in their last passes, the existing post-composite queue is the place: the pack's lighting is kept and only its bloom and fog are missed.

**The installed packs** (one per family, 21 of 52 zips; found by reading their source, so it is an approximation; corrected after the spike):

| Where a form is lit | Packs | Effect drawn |
|---|---|---|
| In the entity program, into a float picture | 8: BSL 8, Chocapic13 V7, Complementary Reimagined and Unbound, Shrimple, Rethinking Voxels, Sildur's v1.172 and v1.18 | Before the water, in that picture |
| In the deferred passes | 3: Bliss, SEUS PTGI E7 and E9 | Before the water, in the scene |
| In the final passes, or into a picture that is not float | 10: BSL Standard, the two DOF packs, KUDA, Lagless, SEUS Renewed and v10.1, the two older Sildur's, Super Shaders | After the pack, and the pack itself draws the bright parts with full light (section 14.11) |

**The picture to use is the one the pack was drawing the form into**, asked to OpenGL at that moment (the first draw buffer of the bound framebuffer), and not always the scene: Sildur's v1.18 keeps its forms in a picture of its own and draws the water over it.

### 14.3 The clip-position bridge: exact holes and exact shadows

A redraw alone cannot open a hole: the pack already drew the whole form, and it draws the shadow in a pass of its own, with its own distortion of space. The bridge asks the pack's program where it puts each vertex, **without changing its source**:

1. **Capture.** The pack's program runs over the vertices of the form with the rasterizer off, and transform feedback returns its `gl_Position`. This needs one declaration (`glTransformFeedbackVaryings`) **before the program is linked**, a standard OpenGL feature, the same for every pack.
2. **Cut.** A program of the mod draws only depth at those positions and discards the holes.
3. **Draw.** The pack draws the form as always, with the depth test at `GL_EQUAL` and no depth writes: only the surviving surface passes.

It works the same in the shadow pass and in the main pass. The holes show what is really behind them (the inside of the form, another limb, the world), light goes in through them, and the pack keeps lighting an opaque form. The same positions serve the redraw of mode F, which then matches the pack's picture even when the pack shifts it for temporal antialiasing.

`BOBJGpuSkinning` already uses transform feedback, so its state handling is a reference.

### 14.4 Tests outside the game

A hidden OpenGL window with a made-up pack program and a player of six boxes, compared with the same effect written inside the pack program. RTX 3060, 1920×1080, shadow map of 2048. The scripts were throwaway.

| Test | Difference with the ideal result |
|---|---|
| Mode F, no holes | 0.05 / 255 on average |
| Mode F, no holes, picture shifted half a pixel | 16.7 / 255; **2.0** with a polygon offset of (-1, -1) |
| Mode F, holes in two passes (back faces, then front faces) | 1.6 / 255, and 6.4 when shifted: superseded by the bridge |
| **Bridge, shadow map with bent space** | **0 pixels** of 2.15 million |
| **Bridge, main view shifted half a pixel** | **0 pixels** of 305,000 |
| Control: the cut drawn at positions of our own | Almost every pixel is wrong, so the capture is what makes it work |

**Cost on the GPU:** mode F about 0.05–0.1 ms per form without holes. The bridge about 0.05 ms per form in the main view, and 0.37 ms in the shadow map with the form over half of it, far more than usual.

The game, Iris and real packs were tested later: section 14.11.

### 14.5 Limits

- **Packs with extra steps.** The capture is direct when the program has no geometry stage and does not write its own depth. Of the 19 packs with a shadow program, 16 are like that; SEUS PTGI E7, Shrimple and Rethinking Voxels have a geometry shader in the shadow (and E7 mentions `gl_FragDepth` there). In the entity program only Bliss mentions `gl_FragDepth`. Fallback: a whole shadow, or the two passes of section 14.4 on screen.
- **Replacing the base colour and keeping the pack's lighting** is not possible in mode F alone, since it reads a colour that is already lit. Mode G covers it (section 14.8).
- **Deformation.** The pack draws the form undeformed, so a deformed redraw would leave the original visible. The geometry has to be moved before the pack draws it. The base for geometry modifiers of [smear-frames-and-motion-lines-blueprint.md](smear-frames-and-motion-lines-blueprint.md) (section 7) is the natural place.
- **Colour.** Each pack keeps its image in its own range and colour space, so the same effect can vary a little between packs.
- **Resolution.** Some packs draw the world at a fraction of the screen; Photon reads that scale and mode F has to as well.
- **Little dependency on Iris.** The capture is declared where Minecraft links any program (`GlProgramManager.linkProgram`), which the entity programs of a pack go through too. Iris is only asked for its scene and depth textures. An update can move them, but they are the same for every pack.

### 14.6 Deliveries, and what goes in an addon

Three deliveries, each useful by itself, so the work can stop after any of them:

1. **Base:** Pixelate, the custom shader (masked and full-screen), global effects, the node seam.
2. **Effects on the form:** mode F (hologram, fresnel, scan lines, glow, tints), isolated forms, the migration of `EffectsClip`.
3. **Exact cut and new colours:** the bridge (dissolve, holes and their shadows) and mode G (materials that replace the base colour, with the Lighting option).

**A short spike in game comes before the first delivery**, with Complementary and a pack of another kind (one that lights in its final passes): the capture through Iris, `GL_EQUAL` in the main and shadow passes, the redraw before the water, a form drawn with a screen colour, and the combined case of section 14.9.

| In BBS | In addons |
|---|---|
| The runtime, modes F and G, the bridge, masks and scopes | The node editor |
| The Custom shader modifier | The Photon material modifier (L4) |
| Pixelate and a few basic effects | Large collections of effects (data files) |

**Why the base is not an addon:** the API lets one register modifiers (`RegisterModifierTypesEvent`, `ModifierCapabilities.register`) and run code around each form (`FormRenderEvents`), but not reach the geometry or change how it is drawn. An addon would need mixins into the inside of BBS and could break with any change there. Separating it later stays possible: the feature lives in a package of its own and **nothing else in the mod depends on it**.

**With the modifiers core:** `IShaderModifier` registers its own table as a `ModifierCapability` (SC4 of [modifiers-stack-core-blueprint.md](modifiers-stack-core-blueprint.md)). The four ways a form is drawn are the ones Smear Frames found (its section 16), so the access to the geometry should be shared and not written twice.

### 14.7 Kept for the future: "Render shader into the texture"

A value of the Lighting option (section 14.8), not a route of the system. The effect is evaluated into a texture of the form (each face in its own area), and the form is drawn as always with it, so BBS or the pack lights the result. In the same test it came within 3.4 / 255 at 16 pixels per texel, for about 0.03 ms.

Mode G now covers what it gave over mode F (a replaced base colour lit by the pack), so it is less needed. What it still offers is a **look**: the effect sticks to the pixels of the texture, and at a low resolution it is pixelated like the game. Its costs are a resolution tied to the texture and heavy textures on models with many faces (the 3D skins, with about 9,000, need 2048 to 4096 at that quality).

### 14.8 Mode G: a new base colour, lit by the pack

For effects that **replace** the look of a form (marble, gold, a Photon material) instead of changing the lit result.

1. The bridge captures the clip positions (section 14.3).
2. The effect's program draws the new colour of the form into a **temporary screen-size buffer**, at those positions divided by `w` (so `w` is 1).
3. The pack draws the form with that buffer as its texture; the UV of each vertex is its position on the screen. The pack lights the new colour as it lights any texture.

**Why `w` is 1.** The pack interpolates the UV with perspective, so a pixel does not read the texel right under it. Drawing with `w` = 1 interpolates the object position in the same warped way, and the texel that is read holds the right colour. No geometry has to be subdivided.

It is not the option of section 14.7: the texture of the form is not touched, no face needs an area of its own, the detail is the one of the screen, and one buffer can serve every form in turn.

**Tests outside the game** (RTX 3060, 1920×1080, a player of six boxes, a pack program with reflections, fog and tonemap), against the new colour written inside the pack program:

| Distance | Mean difference | Pixels off by more than 16 |
|---|---|---|
| 6 blocks | 3.0 / 255 | 5.7 % |
| 2.6 blocks | 1.9 / 255 | 2.9 % |
| 1.3 blocks | 1.1 / 255 | 0.8 % |

The difference is thin lines at the hard edges of the pattern. A shift of half a pixel (temporal antialiasing) changes nothing, and the cost is about 0.04–0.07 ms per form.

**Alternatives compared** (a calculation with simulated colours and light, not a render, so only a guide):

| Way | Good case | Bad case |
|---|---|---|
| Divide the lit colour by the colour of the texture | 0.2 (mid tones, plain light) | 33–79 (near-black originals) |
| Let the pack draw the form in white and multiply | 0.2 (plain light, read before the tonemap) | 24–45 (fog, reflections, or read after the pack) |

**The lighting mode.** Every modifier whose effect replaces the base colour has a **Lighting mode** selector in its panel (called the Lighting option in other sections); the names say what is seen and not how it is done:

| Value | Result |
|---|---|
| **Default** | Mode G: BBS or the pack lights the new material |
| **Own light** | The light of the game, without the pack's shadows on the form |
| **Unlit** | The plain colour, for energy, screens or neon |
| **Divide (approximate)** | The light is worked out by dividing the lit form by the colour of its texture, and the new colour is multiplied by it |
| **Render into the texture** (later) | The effect goes into the texture of the form, which is then lit as always (section 14.7) |

- It is a **stored** setting, not a track, like the `color_mode` of the outline: there is nothing between two modes, so a key would only make a jump. What each mode has of its own (the intensity of Own light, for example) can be keyed.
- The panel shows only the rows of the chosen mode, with `ModifierModeRows` ([how-to-modifier.md](how-to-modifier.md)).
- To change the light halfway through a scene: two modifiers with different modes and their strength keyed. How two lightings mix is for the blueprint.
- It is hidden for effects that only modify the lit form, where it changes nothing. A custom shader shows it only when its header says that it replaces the colour.
- When several effects on the same form ask for different lighting, the last one of the stack wins.
- **Divide** is offered because the author wants the choice to be the user's. Its label says it is approximate and its tooltip warns that dark or strong colours look wrong. It is also the automatic fallback for when mode G cannot run.
- **Render into the texture** is not in the menu until it exists.

**Limits**

- A triangle that passes behind the camera, leaves the screen or is very slanted has no good place in the buffer: its colour was stretched from very near. **Solved** in the spike with a cell of its own for each of them (section 14.11).
- The normal and specular maps of the form have to go through the same buffer as extra attachments, since the UV is no longer the one of the form.
- Where one part of the form covers another, a few pixels can read the wrong part (up to 139 of 497,000 were missing in the test).

### 14.9 Combining modes: a form that turns to gold and dissolves

The user never picks or combines modes. Each effect **declares** what it does (changes the lit form, replaces the base colour, cuts holes) and the engine builds one set of steps for the whole stack of a form. A "Gold" modifier followed by a "Dissolve" one gives:

| Step | Mode | Result |
|---|---|---|
| 1. Capture the positions, once per pass and shared by every effect | Bridge | Where the pack puts each vertex |
| 2. Cut the holes of every effect that has them | Bridge | Open on screen and in the shadow |
| 3. Paint the new colour, leaving out the same holes | G | Gold, also on the inside seen through the holes |
| 4. The pack draws the form | — | Gold with the pack's light |
| 5. Redraw | F | The bright edge of the holes |

- A single custom shader can do the same when its colour and its holes depend on each other: its header declares both. The header of section 13.4 therefore needs a word for "cuts holes".
- Holes of several effects add up. When several replace the base colour, the last one of the stack wins, and its strength mixes it with what is below.
- Each modifier keeps its own scope, parameters and keyframes (gold only on an arm, the dissolve on the whole body).

**Test case of the spike:** this one, since it needs the bridge, F, G and the shadow at once. The parts were tested separately outside the game; the combination was not.

### 14.10 Decisions closed by the author (2026-12-23)

| Topic | Decision |
|---|---|
| Spike in game | Before the **first** delivery, since it can change the base |
| Smear Frames | Its base for geometry modifiers comes before the second delivery, so both share the access to the geometry. The spike does not wait for it |
| Add menu | One modifier per effect, with the same code underneath, and "Custom shader" as one more |
| Order of the forms | Models first; then mobs, blocks, items and flat forms. Particles and trails stay out at the beginning |
| Copies of Trail and Array | They carry the effect, with a configurable limit for performance |
| Files of the user | Shared like the other BBS assets; check whether the asset sync that exists can carry them. A missing file draws the form without the effect and shows a notice |
| Colour modifiers together with a new base colour | The **stack** is respected: the ones above the effect colour it, the ones below are covered |
| Lighting | A mode selector in each modifier (section 14.8) |

**Technical questions left for the spike** (both answered yes, section 14.11):

1. Whether the bridge and mode G work with Iris and real packs.
2. Whether the order of the stack can be respected with the colour modifiers, which today act inside the draw of the pack.

### 14.11 Results of the spike in game (2026-12-23)

Run with Minecraft 1.21.1, Iris 1.8.8, an RTX 3060 and a window of 2560×1017: without a pack, with Complementary Reimagined r5.10.1, Sildur's v1.18 Extreme-VL and an older Sildur's Extreme (which lights in its last passes). Cubic models only. The code is on the branch `spike/shader-bridge`; it is **not** to be merged.

| Question | Result |
|---|---|
| Holes on screen, showing what is really behind | Yes, in every case |
| The same holes in the shadow of the pack | Yes |
| A new base colour lit by the pack (mode G) | Yes, with its shadows and at night |
| A bright edge over the lit form (mode F) | Yes; it gets the bloom of Complementary |
| The edge seen through the water | Yes, with both kinds of pack |
| Colour modifiers above and below the new colour | Yes, for effects of the whole form. The log confirms it without a pack |
| OpenGL errors, or programs that could not be captured | None |

**What was learned, to keep in the blueprint**

- **Cut with the alpha of the texture too.** The depth pass has to leave out the transparent texels, or the empty second layer of a skin hides what is under it.
- **Cells for difficult triangles.** The buffer has two halves: the lower one is the screen, the upper one gives a cell to each triangle that has no good place there. Outside the game the mean error went from 16.2 to 1.0 (almost touching) and from 11.0 to 0.8 (inside the body), over 255.
- **Paint one texel past every edge** (four shifted draws, then the depth is cleared and the real one goes on top). Without it a thin line showed along the diagonal of the faces, where the pack reads just outside a triangle.
- **Packs that light at the end:** the pack draws the bright parts itself, a second time, with the light of a full block and a buffer that is transparent everywhere else. So they are seen through the water, dimmer than the ones drawn after the pack.
- **Colours below the new colour** are worked out in the program that paints it, with the same GLSL include and the same uniforms as the model program (`bbs_color_mask.glsl`, `ColorLayerUniformScope`), so the formulas and the masks are the ones of BBS. The ones above stay in the program of the pack.

**Cost.** Median milliseconds of GPU for one form in one pass (the distance was not fixed, so only a guide):

| Form | Without a pack | With a pack |
|---|---|---|
| Plain | 0.01 | 0.04–0.08 |
| Holes | 0.15 | 0.14–0.17 |
| New colour | 2.17 | 0.77–0.87 |
| Colour, holes and edge | 1.18 | 0.88–1.11 |

Holes cost about 0.14 more in the shadow pass. The new colour is **too dear as the spike does it**, limb by limb: each one clears a buffer twice the size of the screen and changes the framebuffer. Measured outside the game for a form of 12 pieces:

| How the colour is painted | Cost per form |
|---|---|
| Limb by limb, clearing the whole buffer | 0.37–0.39 ms |
| Limb by limb, clearing only its rectangle | 0.26–0.31 ms |
| **Every limb together, then the draws of the pack** | **0.03–0.14 ms** |

**Rule for the blueprint:** capture every limb of a form first, paint them all in one go with a place of its own for each, and only then let the pack draw. To be confirmed in game.

**Not covered:** mobs, blocks, items, flat forms, BOBJ, transparency, colours by limb, glows and luminous paints together with a new colour, and packs with a geometry shader in the shadow.

### 14.12 Reference pose: the "Pose snapshot" of the Texture Transition (asked by the author, 2026-12-24)

An effect that starts at a place and spreads over the form (a wave, a dissolve from the hand, a cut by a plane) needs a position that is continuous over the whole form and does **not** move with the animation, or the pattern would slide while the character walks. The Texture Transition already solved it, and the shader modifiers take the same thing.

**What exists.** The keyed `pose_snapshot` track of the Texture Transition ([how-to-modifier-texture.md](how-to-modifier-texture.md)). A key made with **Capture pose here** takes the pose of the film at its tick and holds it until the next key; **Back to rest pose** keys the return; without keys it is the rest pose. `TexturePoseSnapshots` evaluates the film once per key on private copies, keeps the result until the film is edited, and gives, in the space of the owner form, where each body part stands and what takes each bone from its rest to that pose (`Pose(spaces, bones)`). The modifier can also take its origin from a replay (`origin_source`, `origin_replay`).

**What a shader gets.** Every surface effect can read the position in one of these, all in the space of the owner form:

| Position | What it is | For |
|---|---|---|
| Reference pose | The rest pose, or the one of the last capture | Patterns and waves that stay on the form while it moves |
| Live | Where the vertex is in this frame | Effects of the place (a plane that crosses the scene, a height) |

- The reference pose is one matrix per limb in a cubic model, set as a uniform when the limb is painted, so it costs almost nothing. A skinned mesh (BOBJ, FBX, glTF) needs a second set of positions, skinned with the bones of the capture and made once per key. Mobs go by the part that draws each face.
- It is needed in **every step that evaluates the effect** (the cut, the new colour, the redraw and the shadow pass), or the holes and their edge would part.
- Two arms and a body part share one pattern with no jump between them, which the position inside each limb cannot give.

**In the modifier**

- The same track, the same two buttons and the same names, in every shader modifier whose effect uses the reference pose. A custom shader says so in its header, and only then the track and the rows are shown.
- The origin of the effect works as in the Texture Transition too: numbers, or the position of a replay.
- A capture belongs to its modifier, so two effects can start from different poses.

**In the code:** `TexturePoseSnapshots` lives in the package of the texture tweens. It has to move to a place both can use, with the Texture Transition unchanged, instead of being written twice.

**Limits it brings:** captures work in films only (animation states use the rest pose); morph targets are not counted; a new capture in the middle of an effect moves the pattern at once, so it goes where the effect is not seen.

**When:** the reference pose is part of the versioned include, so the contract has it **from the first delivery**, with the rest pose. The capture arrives in the second, with the first effects on the form. It adds about 2 phases that the table of section 11 does not count.

**To decide in the blueprint:** whether an effect may blend from one capture to the next instead of jumping.

### 14.13 What changed in the mod since the spike (2027-01-02)

**The base for geometry modifiers exists** (`modifiers/geometry`, from the Smear Frames series), so the second delivery does not wait for anything.

**BBS has holes of its own now.** The dissolve of Smear Frames leaves out pixels in every form ([dissolve-mask-blueprint.md](dissolve-mask-blueprint.md), code in `client/rendering/holes`). It is not the bridge of section 14.3:

| | Dissolve of Smear Frames | Clip-position bridge |
|---|---|---|
| What leaves a pixel out | A picture with a texel for each block of a face | Any shader |
| How it reaches a pack | A discard added to the source of its programs by one generic patch (`PackHolePrograms`) | The pack's program is not changed; its clip positions are captured |
| Where it does not work | Programs with a geometry stage: the form is drawn whole | The same programs need a case of their own (section 14.5) |

The patch does not reopen mode D: it is one fixed test that serves that dissolve, while an effect of this system would have to put its own code in the packs.

**For the blueprint**

- A form can have both at once. The pass that cuts the depth has to leave out the pixels of the dissolve too: if it does not, it writes depth where the pack then draws nothing, and that hole hides what is behind it.
- The places of the blocks travel in the vertices, and mode G replaces their UV. Check that both fit in one draw.
- `ModelVAO` draws in another way since then (`draw`, with the holes, and several pieces in one call), so the code of the spike is a reference and does not fit as it is.

The code of the spike is on GitHub, on the branch `spike/shader-bridge`.
