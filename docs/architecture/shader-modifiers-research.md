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
| [BBS Photon Addon](https://github.com/ElGatoPro300/bbs-photon-addon) | Addon that exposes Photon effects as a form | MIT (with credit) | Post effects driven from a form: effect id + parameters + weight submitted every frame. Confirms the request-stack model maps well onto forms and keyframes. |
| [BBS VFX](https://github.com/xavineditor/BBSVFX) | Cinematic VFX addon (blend modes per form and per bone, impact frames, dissolve, volumetrics) | MIT | The main reference for **per-form shader effects under any shader pack without patches** (section 4). |
| [IRLights](https://github.com/quaIett/bbs-irlights-addon) | Dynamic lights addon | MIT | Deep pack integration done through declarative patch files: 2,600–3,400 lines **per pack**. Shows the real cost of patching packs. |
| [BBS dof](https://github.com/123-123-A/bbsdof) | Depth of field addon | MIT | A full-screen pass on the world framebuffer that stands down (and logs once) when the pack leaves no readable depth. |
| [BBS Curve Fixer](https://github.com/quaIett/bbs-curvefixer-addon) | Makes every float option of a shader pack animatable | MIT | GLSL only needs **integers** as compile-time constants (array sizes, loop bounds); a float can always be a per-frame uniform. |

None of these projects, nor any addon listed on MC百科 (MCMOD) or Bilibili, loads **user-written** GLSL on forms, and none offers a set of **prefabricated material shaders** (hologram, fresnel, toon, distortion...) that can be assigned to any existing form:

- BBS VFX only applies **blend modes** (whole form or per bone: the form is drawn as usual and then composited over the scene with a blend shader) and a **dissolve** used by its smear copies; its other shaders (explosion, beam, dome, smoke, cracks) belong to **new forms** of its own, not to effects on existing forms. It is the reference for *how* to run under shader packs (section 4), not for the material system.
- BBS Photon Addon draws Photon effects as one more form, with Photon's own materials; it does not apply them to models or other BBS forms.

The material side of the design (prefabricated and custom surface shaders) therefore only has Photon (its modular Kila material and its custom shader material) as a reference.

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

## 5. Three execution modes for a shader modifier

| Mode | How | Under a shader pack | Reference |
|---|---|---|---|
| **A. In-pipeline** | A hook function in the mod's model program (`model.fsh`), one compiled variant per shader | Only without a pack, or through a pack patch (as the colour effects do today) | Photon's modular particle material (Kila); the current colour / PBR path of 3.0 |
| **B. Deferred replacement** | Cancel the form, re-render it alone after the pack, composite with the shader | Always works; **loses the pack's lighting** | BBS VFX (section 4) |
| **C. Filter over the form's coverage** | The pack draws the form normally; its coverage mask is captured; a full-screen pass applies the shader to the scene colour inside the mask | Works and **keeps the pack's lighting**; cannot show what is behind the form (dissolve, see-through) | Photon's mask groups; the glow and outline masks of 3.0 |

Proposal: the mode is a **property of each effect**. A prefabricated or custom shader declares which modes it supports, and the modifier picks the right one depending on whether a pack is active. Global full-screen effects (camera clips) use the request stack of 3.5 directly.

## 6. What 3.0 already has

- `ModifierUiCategory.SHADERS` (empty), `RegisterModifierTypesEvent` (addons can register types), the capability pattern (`IGlintModifier`, `IColorModifier`, `IMaterialModifier` write into a per-form table) and the `ICopyDrawEffect` hook on `InstanceDrawState`. A future `IShaderModifier` follows the same shape.
- Render infrastructure: scene depth capture and `PostCompositeDepth`, glow / outline / body masks, the half-float buffer of the framebuffer PBR series, the pack patch adapters listed in `shader-pack-patches.md`.
- **Debt this system can absorb:** `EffectsClip` (553 lines of fixed keys) and seven hand-written post shader classes in `ui/film/effects` (one class per effect, uniform locations by hand, in a UI package). They can become prefabricated effects of the new system.

## 7. Feasibility

| Piece | Feasibility | Note |
|---|---|---|
| Custom + prefabricated full-screen effects (global or masked) | High | Most infrastructure exists; the risk is the contract of the include and the reserved names. |
| Surface shaders on forms | Medium | Mode A without a pack; under a pack choose between B (loses lighting), C (filters only) or a pack patch. |
| Node editor | Later, large | The compiler is the smaller part; the **node canvas UI** is the large one. Doing 3.1 and 3.2 right now keeps it additive. |

## 8. Open decisions (before a blueprint)

1. Scope of version 1: full-screen only (global and masked), or surface shaders too?
2. Format of a user shader: Minecraft's core-shader trio (json + vsh + fsh) or one `.fsh` with a parameter header (type, range, colour, label)? User labels are data, not localized strings.
3. Default behaviour under a pack for surface shaders: B, C, or patches?
4. Migrate `EffectsClip` and the seven fixed shader classes inside this series or in a separate one?
