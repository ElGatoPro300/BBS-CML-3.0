# Shaders and Photon — roadmap

> **Status:** roadmap only (2026-12-03). No phase is started. Each line below gets its own blueprint (with phases, difficulty and checks) when its work begins; this file only fixes the **order**, the **dependencies** and the rough **size** of each line.
> **Research behind it:** [shader-modifiers-research.md](../architecture/shader-modifiers-research.md) (studied projects, execution modes, the Pixelate effect, the estimate by blocks and tiers). As there, the other projects are studied for their architecture and ideas only; no code is copied.

## 1. The four lines

| # | Line | Repository | Size (rough) | Depends on |
|---|---|---|---|---|
| L1 | Audit and refactor of the modifiers code | BBS CML 3.0 | Audit: 1–3 read-only phases; refactor: decided after the audit | Ideally after the pending in-game checklists of the recent series |
| L2 | Material tracks in the Photon addon | [BBS Photon Addon](https://github.com/ElGatoPro300/BBS-Photon-Addon) | **Done: P0–P9 ✅** (10 phases), in-game verification pending; blueprint in the addon: `docs/architecture/photon-material-tracks-blueprint.md` | Nothing (independent) |
| L3 | Shader modifiers API (Tiers 1, 2, 3) | BBS CML 3.0 | About 40–55 phases without mode E (research note, sections 11 and 13) | L1 (cleaner seams); L2 is a useful UX prototype but not required |
| L4 | "Photon material" modifier | BBS Photon Addon | About 6–10 phases (surface route), +5–8 with the CPU fallback | L3 Tier 2 (surface hook) and Tier 3 (pack injection), the shader source seam, and L2 (tracks of material uniforms) |

**Order:** L1 (audit, then a bounded refactor) → L3. L2 can run in parallel at any time. L4 goes last.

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

As described in the research note:

- **Tier 1:** domain contracts, runtime of passes, mask service by scope, the **Pixelate** modifier (first prefabricated effect, mode C), the **Custom shader** modifier (full-screen and masked), global full-screen effects, and the **minimal node seam** (`IShaderSource`, a registration event, an "Edit..." hook, the versioned include as a public contract) so a future addon can bring a node editor.
- **Tier 2:** migration of `EffectsClip` and the seven fixed post shaders; surface shaders without a pack (mode A).
- **Tier 3:** surface shaders under shader packs (mode D); a series of its own that starts with a spike. Mode B (an isolated form) moves to Tier 2.
- **Mode E is not part of the core** (decided 2026-12-04): the premultiplied layer handed back to the pack lives in the Photon addon (L4 fallback), which already has that pipeline. See research note, section 13.

**Decide before the L3 blueprint:** the format of a user shader and the versioned include (research note, section 8, decisions 2 and 5). They are the only choices that are hard to change later, because user files will depend on them.

**To investigate when L3 reaches it:** whether the "silhouette only" mask mode of Pixelate is needed at all, and whether it is viable; the blocky silhouette may be enough.

**Ideas kept for later prefabricated effects:** analytic volumes raymarched in screen space after the pack (shields, auras, beams, local fog), as BBS VFX does; they fit the full-screen family of the runtime with the captured depth.

## 5. L4 — "Photon material" modifier

Apply a Photon material (picked from Photon's materials folder) to any BBS form, with its uniforms exposed as tracks like in L2. Details and the comparison of routes: [research note, section 12](../architecture/shader-modifiers-research.md#12-photon-materials-as-surfaces-and-transparency-by-zones).

**Chosen route: the material as a surface.** The Photon material does not draw the form; it only provides its **surface** (albedo, alpha, emission; normal and PBR where available). BBS keeps drawing its own geometry with its own program, so its lighting and every BBS effect (colour modifiers, glint, outline, framebuffer PBR, soft queue, picking) keep working:

- **Without a pack:** the surface enters the surface hook of `model.fsh` (L3 Tier 2, mode A) and is lit by BBS.
- **With a pack:** the surface enters the injection into the pack's entity programs (L3 Tier 3, mode D) and is lit, shadowed and post-processed by the pack.
- The graph is compiled in a **surface mode**: a function that returns the surface instead of a full program. Its built-in lighting is removed through the compiler's seams (`litVertexColor()` / `blockVertexColor()` return the unlit vertex colour), so the material does not light itself twice.
- Per draw only the material's uniform block, samplers and the film time are bound; no geometry capture is needed.
- Supported materials: shader graph materials, and Kila materials through Photon's own Kila-to-graph exporter (with the limits it lists). Photon-only nodes (particle data, custom data, dynamic lights) degrade to defaults on a form.

**Main obstacle — the KilaGraph version.** The surface-as-a-function output already exists on the 26.x branches of KilaGraph (`buildInjectionSnippet()`, with the full PBR surface struct). The 1.21 branch (the one Photon 1.21.1 and BBS 3.0 use) does not have it: its fragment output is only base colour, alpha, emission and a cutoff, and the final assembly is private. For 1.21.1: ask upstream for a seam or a backport, assemble the function from the generated fragment source (fragile but deterministic), or wait for a 26.x port (the addon already builds for 26.1.2).

**Fallback route: Photon's CPU path** (feed the form's geometry to Photon every frame; mode E under a pack). The only route for materials that are not graphs (hand-written custom shaders written against Photon's particle vertex format) and fine for emissive effects where the pack's lighting does not matter. It needs geometry capture per form family and loses the BBS effects.

**Discarded: a full program compiled for BBS forms** (the former route (b)): the form would be lit by the graph instead of BBS, lose the BBS effects, and stay unlit (or masked by Iris) under a pack. Its useful part, a compile target of our own, becomes the surface mode above.

**Size (rough), with L3 in place:** about 6–10 phases for the surface route, plus 5–8 if the CPU fallback is added. The margin depends mostly on how the surface mode is solved on 1.21.
