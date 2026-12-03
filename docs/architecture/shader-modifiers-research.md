# Shader modifiers — research note

> **Status:** research only (2026-12-03). No blueprint, no phases, no code. It gathers what other Minecraft rendering projects do with custom and prefabricated shaders, so the design of the **Shaders** category of modifiers (`ModifierUiCategory.SHADERS`, empty today) starts from proven ideas instead of guesses.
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

| Mode | How | Under a shader pack | Reference |
|---|---|---|---|
| **A. In-pipeline** | A hook function in the mod's model program (`model.fsh`), one compiled variant per shader | Only without a pack, and in the post-composite (No shading) queue, which already draws with the BBS model program | Photon's modular particle material (Kila); the current colour / PBR path of 3.0 |
| **B. Deferred replacement** | Cancel the form, re-render it alone after the pack, composite with the shader | Always works; **loses the pack's lighting** | BBS VFX (section 4) |
| **C. Filter over the form's coverage** | The pack draws the form normally; its coverage mask is captured; a full-screen pass applies the shader to the scene colour inside the mask | Works and **keeps the pack's lighting**; cannot show what is behind the form (dissolve, see-through) | Photon's mask groups; the glow and outline masks of 3.0 |
| **D. Injected surface** | The material's surface function is injected into the pack's own entity gbuffers programs, gated by a per-draw id; the pack lights it | Works with any pack that uses the standard sampler names; **keeps the pack's lighting, shadows and PBR**; costs a pack recompile when a new shader appears | KilaGraph (section 9.2) |
| **E. Own programs, handed back to the pack** | The form is drawn with the mod's programs into a premultiplied layer that is composited into the pack's translucent layer (or after the pack's final pass) | Works with any pack; **the pack's bloom, fog and tonemap apply**, its lighting and shadows do not | Photon particles and models (section 9.1) |

Proposal: the mode is a **property of each effect**. A prefabricated or custom shader declares which modes it supports, and the modifier picks the right one depending on whether a pack is active. With a pack, D is the first choice for surface shaders (the form still looks lit by the pack), E for emissive or effect-like materials that the pack would light wrongly, and B / C as fallbacks. Global full-screen effects (camera clips) use the request stack of 3.5 directly.

## 6. What 3.0 already has

- `ModifierUiCategory.SHADERS` (empty), `RegisterModifierTypesEvent` (addons can register types), the capability pattern (`IGlintModifier`, `IColorModifier`, `IMaterialModifier` write into a per-form table) and the `ICopyDrawEffect` hook on `InstanceDrawState`. A future `IShaderModifier` follows the same shape.
- Render infrastructure: scene depth capture and `PostCompositeDepth`, glow / outline / body masks, the half-float buffer of the framebuffer PBR series, the pack patch adapters listed in `shader-pack-patches.md`.
- **Debt this system can absorb:** `EffectsClip` (553 lines of fixed keys) and seven hand-written post shader classes in `ui/film/effects` (one class per effect, uniform locations by hand, in a UI package). They can become prefabricated effects of the new system.

## 7. Feasibility

| Piece | Feasibility | Note |
|---|---|---|
| Custom + prefabricated full-screen effects (global or masked) | High | Most infrastructure exists; the risk is the contract of the include and the reserved names. |
| Surface shaders on forms | Medium-high | Mode A without a pack; under a pack mode D (generic injection, no per-pack patch) or E, with B and C as fallbacks. 3.0 already rewrites the pack's entity programs (section 9.4), so D builds on existing infrastructure. |
| Node editor | Later, large | The compiler is the smaller part; the **node canvas UI** is the large one. Doing 3.1 and 3.2 right now keeps it additive. |

## 8. Open decisions (before a blueprint)

1. Scope of version 1: full-screen only (global and masked), or surface shaders too?
2. Format of a user shader: Minecraft's core-shader trio (json + vsh + fsh) or one `.fsh` with a parameter header (type, range, colour, label)? User labels are data, not localized strings.
3. Default behaviour under a pack for surface shaders: D (injection) with E, B or C as fallbacks, or a smaller set?
4. Migrate `EffectsClip` and the seven fixed shader classes inside this series or in a separate one?
5. Is a pack recompile (a few seconds) acceptable the first time a new surface shader is used under a pack (mode D), or should D only offer shaders known at load time?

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

- **Opaque forms with a pack:** mode D. 3.0 already rewrites the pack's entity programs with an AST transformer, gated by uniforms (`ColorMaskShaderTransformer` for albedo, `MaterialShaderTransformer` for the normal and specular reads, see `shader-pack-patches.md`). A surface hook is the general form of those two patches; its sampler-by-name approach would also lower the dependency on recognizing a pack's structure.
- **Soft (translucent) forms with a pack:** they are replayed back to front after translucent terrain, still through the pack's entity programs, so mode D should reach them too (to be verified in a spike). Materials that read the destination colour fall back to E or B.
- **No shading forms:** the post-composite queue already draws them with the BBS model program after the pack, which is mode A.
- **Without a pack:** mode A everywhere.
- **Emissive or effect-like materials** (holograms, energy, glows) that a pack would light wrongly: mode E, with the pack's bloom and tonemap still applied.
- **Traps worth knowing beforehand** (from both libraries): never write into a multi-attachment pack framebuffer with a single-output shader (use a private single-attachment framebuffer); do not bind Minecraft's main target while compositing under Iris (it re-arms Iris' colour and depth lock); after a pack reload GL reuses program ids, so every cache keyed by program id must be dropped; keep the mod's samplers and uniform blocks on high units and binding points so they do not collide with the pack's; Iris matches vertex formats by identity, so a structurally equal but different format silently misses its attribute layout.
