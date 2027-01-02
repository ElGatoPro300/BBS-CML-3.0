# Shaders and Photon — roadmap

> **Status:** roadmap (2026-12-03, last updated 2027-01-02). **L1 and L2 are done; L3 is next**, starting with its blueprint; L4 goes last. Each line gets its own blueprint (with phases, difficulty and checks) when its work begins; this file only fixes the **order**, the **dependencies** and the rough **size** of each line.
> **Research behind it:** [shader-modifiers-research.md](../architecture/shader-modifiers-research.md) (studied projects, execution modes, the Pixelate effect, the design for effects on forms, the estimate by blocks). As there, the other projects are studied for their architecture and ideas only; no code is copied.

## 1. The four lines

| # | Line | Repository | Size (rough) | Depends on |
|---|---|---|---|---|
| L1 | Audit and refactor of the modifiers code | BBS CML 3.0 | **Done: R0–R7 ✅** ([modifiers-audit.md](../architecture/modifiers-audit.md)) | — |
| L2 | Material tracks in the Photon addon | [BBS Photon Addon](https://github.com/ElGatoPro300/BBS-Photon-Addon) | **Done: P0–P9 ✅** (10 phases), in-game verification pending; blueprint in the addon: `docs/architecture/photon-material-tracks-blueprint.md` | Nothing (independent) |
| L3 | Shader modifiers API (three deliveries) | BBS CML 3.0 | About 40–60 phases (research note, sections 11 and 14) | L1 (cleaner seams); L2 is a useful UX prototype but not required |
| L4 | "Photon material" modifier | BBS Photon Addon | Open: about 6–10 phases was the figure of the surface route, whose half under a pack has to be studied again (section 5) | L3 second delivery (effects on the form) and third (the bridge and mode G), the shader source seam, and L2 (tracks of material uniforms) |

**Order:** L1 ✅ → L2 ✅ → L3 → L4.

## 2. L1 — Audit and refactor of the modifiers code

**Why first:** the shader API adds a new capability, keyed parameter tracks, per-target parameters, panel chrome and per-form walks on top of the same code the modifiers already use. After many consecutive fixes (about 490 files, about 350 "fix" commits since October), cleaning those seams first lowers the cost of L3. It is the only one of the earlier lines whose result L3 reuses directly.

**Audit done (2026-12-03):** [modifiers-audit.md](../architecture/modifiers-audit.md) (findings F1–F8, proposed phases R0–R7).

**How:**

1. **Audit (read-only)** by category: keyframe core and paths (`ModifierKeyframePaths`, `ModifierKeyframeMaps`), timeline and tracks (`UIModifiersTimelineView`, `ModifierTimelineAnimatableSink`, the sheet builder, the dope sync), panel chrome (`UIModifierPanel`, scope / limb / binding chrome), runtime walks (`ModifierReplayOverlay`, per-frame evaluation), then the modifier types by family. Output: a prioritized list of duplications, dead code and hot spots, each with its cost.
2. **Refactor** in phases that keep the behaviour identical, checked like the X0–X4 series (golden comparisons where possible).

**Expectations:**

- A modest reduction of the modifiers code (roughly 5–10 % in the duplicated areas), not a rewrite.
- Performance gains only where **measured** (allocations in per-frame walks are the likely place); no claim without a measurement.

**Risk:** many recent series are implemented but not verified in game (MI1–MI7, TX1–TX8, OV, MR, Array...). A refactor on top of them makes a later bug hard to attribute. Prefer to pass at least the checklists of those series first.

## 3. L2 — Material tracks in the Photon addon

> **Status:** implemented (P0–P9 ✅, 2026-12-04) in the addon's `master`; the in-game checklist is section 9 of the addon's blueprint. Lessons for L3: the per-instance copy behind a runtime slot, a decorator that sets the shader time around each draw (the draw's default uniforms overwrite `GameTime` otherwise), append-only entries because keyed tracks address list entries by index, and writing values only when their kind matches what the material declares.

The addon already has, per its runtime features document: animated per-object parameters (colour, emission, start speed, gravity, particle budget, custom GPU data), a film clock (opt-in sync, resimulation when seeking back, bounded catch-up), object anchors, signals and post-processing with animated parameters.

**What is missing (the goal of L2):** the **variables of each material** used by a Photon form (shader graph exposed variables, custom shader uniforms, Kila parameters) exposed as keyed tracks **grouped by material**, with live preview in films, like the Photon editor does.

- It is an extension of the addon's existing parameter bindings, not a new system: Photon already stores shader graph variable overrides by name and builds the editable fields of a custom shader from its uniforms.
- **Film time:** Photon drives the `GameTime` its material shaders read from the particle time, not the world time. With film sync on, shaders should already follow the film (including seeking back, which resimulates). To verify in game; without film sync each effect keeps its own clock.
- Runs only where the addon runs (NeoForge through Connector).
- No code is shared with 3.0, but the UX lessons (uniforms → grouped tracks → live preview → film time) feed L3.

## 4. L3 — Shader modifiers API

The design is in the [research note, section 14](../architecture/shader-modifiers-research.md#14-effects-on-forms-without-touching-the-packs-2026-12-23). Its rule: an effect works on any form, with and without a shader pack, **without patches per pack**. Mode D (injecting code into the packs) is rejected. What each mode (A to G) does is in the [table of modes](../architecture/shader-modifiers-research.md#51-the-modes-at-a-glance).

Three deliveries, each useful by itself, so the work can stop after any of them:

1. **Base** (about 16–26 phases): domain contracts, starting with the per-instance **parameter schema**; runtime of passes, mask service by scope, the **Pixelate** modifier, the **Custom shader** modifier (full-screen and masked), global full-screen effects, and the **minimal node seam** (`IShaderSource`, a registration event, an "Edit..." hook, the versioned include as a public contract).
2. **Effects on the form** (about 11–18 phases): **mode F**, which redraws the form with the effect over what the pack or BBS already lit (hologram, fresnel, scan lines, glow, tints); the **Pose snapshot** track of the Texture Transition, so that an effect can start from a captured pose (about 2 phases more; research note, section 14.12); isolated forms (mode B); the migration of `EffectsClip` and the seven fixed post shaders.
3. **Exact cut and new colours** (about 7–11 phases): the **clip-position bridge**, which asks the pack's program where it puts each vertex and cuts the holes there (dissolve and holes, with their shadows); and **mode G**, which gives the pack the new base colour of the form in a screen-size buffer so that the pack lights it. Effects that replace the colour get a **Lighting mode** selector: default (BBS or the pack lights the new colour), own light, unlit, or divide (approximate); render into the texture may come later.

Checks, guides and closures add 3–5 phases spread over the three.

**Spike in game: done** (2026-12-23, three packs and no pack, cubic models). The holes with their shadow, mode F, mode G and the order of the stack with the colour modifiers work without touching any pack. The new colour has to be painted for every limb together, since limb by limb it cost too much. Results, costs and what was not covered: research note, section 14.11. The code is on the branch `spike/shader-bridge`, not to be merged. **Next:** the blueprint of the first delivery.

**Decisions closed by the author** (menu, order of the forms, copies, files, stack, lighting mode): research note, section 14.10. The base for geometry modifiers of Smear Frames, which comes before the second delivery, **is done**.

**To settle in the blueprint (2027-01-02):** the dissolve of Smear Frames now leaves out pixels with a system of its own, which a form can have together with the holes of the bridge (research note, section 14.13).

**In BBS or in an addon:** the runtime, modes F and G, the bridge and a few basic effects stay in BBS, in a package of their own that nothing else depends on. The node editor, the Photon material and large collections of effects go in addons. Reasons in the research note, section 14.6.

**Decided:** the format of a user shader and the versioned include (research note, section 13.4). They are the only choices that are hard to change later, because user files will depend on them: the blueprint validates them with three sample shaders before any code.

**Kept for the future:** "Render shader into the texture", as one more lighting mode (research note, section 14.7). Mode G makes it less needed.

**To investigate when L3 reaches it:** whether the "silhouette only" mask mode of Pixelate is needed at all, and whether it is viable; the blocky silhouette may be enough.

**Ideas kept for later prefabricated effects:** analytic volumes raymarched in screen space after the pack (shields, auras, beams, local fog), as BBS VFX does; they fit the full-screen family of the runtime with the captured depth.

## 5. L4 — "Photon material" modifier

Apply a Photon material (picked from Photon's materials folder) to any BBS form, with its uniforms exposed as tracks like in L2. Details and the comparison of routes: [research note, section 12](../architecture/shader-modifiers-research.md#12-photon-materials-as-surfaces-and-transparency-by-zones).

**Chosen route: the material as a surface.** The Photon material does not draw the form; it only provides its **surface** (albedo, alpha, emission; normal and PBR where available). BBS keeps drawing its own geometry with its own program, so its lighting and every BBS effect (colour modifiers, glint, outline, framebuffer PBR, soft queue, picking) keep working:

- **Without a pack:** BBS draws the form with that surface and lights it. This needs a surface hook in `model.fsh`, which L3 no longer builds (mode F does not use it), so it becomes part of L4.
- **With a pack: open** (2026-12-23). It relied on mode D, which is rejected. A material that only adds to the lit form fits mode F of L3. One that replaces the base colour could go through mode G, so that the pack lights it. The spike of L3 confirmed mode G with a colour of its own; a Photon material has not been tried. To close before the L4 blueprint (research note, sections 12.1 and 14.8).
- The graph is compiled in a **surface mode**: a function that returns the surface instead of a full program. Its built-in lighting is removed through the compiler's seams (`litVertexColor()` / `blockVertexColor()` return the unlit vertex colour), so the material does not light itself twice.
- Per draw only the material's uniform block, samplers and the film time are bound; no geometry capture is needed.
- Supported materials: shader graph materials, and Kila materials through Photon's own Kila-to-graph exporter (with the limits it lists). Photon-only nodes (particle data, custom data, dynamic lights) degrade to defaults on a form.

**Main obstacle — the KilaGraph version.** The surface-as-a-function output already exists on the 26.x branches of KilaGraph (`buildInjectionSnippet()`, with the full PBR surface struct). The 1.21 branch (the one Photon 1.21.1 and BBS 3.0 use) does not have it: its fragment output is only base colour, alpha, emission and a cutoff, and the final assembly is private. For 1.21.1: ask upstream for a seam or a backport, assemble the function from the generated fragment source (fragile but deterministic), or wait for a 26.x port (the addon already builds for 26.1.2).

**Fallback route: Photon's CPU path** (feed the form's geometry to Photon every frame; mode E under a pack). The only route for materials that are not graphs (hand-written custom shaders written against Photon's particle vertex format) and fine for emissive effects where the pack's lighting does not matter. It needs geometry capture per form family and loses the BBS effects.

**Discarded: a full program compiled for BBS forms** (the former route (b)): the form would be lit by the graph instead of BBS, lose the BBS effects, and stay unlit (or masked by Iris) under a pack. Its useful part, a compile target of our own, becomes the surface mode above.

**Size (rough), with L3 in place:** about 6–10 phases for the surface route, plus 5–8 if the CPU fallback is added. To estimate again once the route under a pack is closed; the rest of the margin depends on how the surface mode is solved on 1.21.
