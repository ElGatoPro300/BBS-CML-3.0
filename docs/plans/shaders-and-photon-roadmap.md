# Shaders and Photon — roadmap

> **Status:** roadmap only (2026-12-03). No phase is started. Each line below gets its own blueprint (with phases, difficulty and checks) when its work begins; this file only fixes the **order**, the **dependencies** and the rough **size** of each line.
> **Research behind it:** [shader-modifiers-research.md](../architecture/shader-modifiers-research.md) (studied projects, execution modes, the Pixelate effect, the estimate by blocks and tiers). As there, the other projects are studied for their architecture and ideas only; no code is copied.

## 1. The four lines

| # | Line | Repository | Size (rough) | Depends on |
|---|---|---|---|---|
| L1 | Audit and refactor of the modifiers code | BBS CML 3.0 | Audit: 1–3 read-only phases; refactor: decided after the audit | Ideally after the pending in-game checklists of the recent series |
| L2 | Material tracks in the Photon addon | [BBS Photon Addon](https://github.com/ElGatoPro300/BBS-Photon-Addon) | About 4–8 phases | Nothing (independent) |
| L3 | Shader modifiers API (Tiers 1, 2, 3) | BBS CML 3.0 | About 45–65 phases, 18,000–32,000 lines (research note, section 11) | L1 (cleaner seams); L2 is a useful UX prototype but not required |
| L4 | "Photon material" modifier | BBS Photon Addon | To estimate after L3 Tier 1 | L3 (shader source seam, surface modes) and L2 (tracks of material uniforms) |

**Order:** L1 (audit, then a bounded refactor) → L3. L2 can run in parallel at any time. L4 goes last.

## 2. L1 — Audit and refactor of the modifiers code

**Why first:** the shader API adds a new capability, keyed parameter tracks, per-target parameters, panel chrome and per-form walks on top of the same code the modifiers already use. After many consecutive fixes (about 490 files, about 350 "fix" commits since October), cleaning those seams first lowers the cost of L3. It is the only one of the earlier lines whose result L3 reuses directly.

**How:**

1. **Audit (read-only)** by category: keyframe core and paths (`ModifierKeyframePaths`, `ModifierKeyframeMaps`), timeline and tracks (`UIModifiersTimelineView`, `ModifierTimelineAnimatableSink`, the sheet builder, the dope sync), panel chrome (`UIModifierPanel`, scope / limb / binding chrome), runtime walks (`ModifierReplayOverlay`, per-frame evaluation), then the modifier types by family. Output: a prioritized list of duplications, dead code and hot spots, each with its cost.
2. **Refactor** in phases that keep the behaviour identical, checked like the X0–X4 series (golden comparisons where possible).

**Expectations:**

- A modest reduction of the modifiers code (roughly 5–10 % in the duplicated areas), not a rewrite.
- Performance gains only where **measured** (allocations in per-frame walks are the likely place); no claim without a measurement.

**Risk:** many recent series are implemented but not verified in game (MI1–MI7, TX1–TX8, OV, MR, Array...). A refactor on top of them makes a later bug hard to attribute. Prefer to pass at least the checklists of those series first.

## 3. L2 — Material tracks in the Photon addon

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
- **Tier 3:** surface shaders and materials under shader packs (modes D, E, B); a series of its own that starts with a spike.

**Decide before the L3 blueprint:** the format of a user shader and the versioned include (research note, section 8, decisions 2 and 5). They are the only choices that are hard to change later, because user files will depend on them.

**To investigate when L3 reaches it:** whether the "silhouette only" mask mode of Pixelate is needed at all, and whether it is viable; the blocky silhouette may be enough.

**Ideas kept for later prefabricated effects:** analytic volumes raymarched in screen space after the pack (shields, auras, beams, local fog), as BBS VFX does; they fit the full-screen family of the runtime with the captured depth.

## 5. L4 — "Photon material" modifier

Apply a Photon material (picked from Photon's materials folder) to any BBS form, with its uniforms exposed as tracks like in L2.

- A Photon material is compiled against **Photon's vertex contract** (`photon:particle.glsl`, `getParticleData()`, the BLOCK format and its instancing defines), while BBS forms draw with the BBS model program in the entity format (and BOBJ skins in its vertex shader). Swapping the program is not enough.
- What the Photon editor does is apply materials to **its own mesh particles**, not to arbitrary entities.
- Two possible routes, to study when L4 starts:
  - **(a)** feed the form's geometry to Photon's CPU path every frame and let Photon draw it; under a pack it goes through Photon's premultiplied layer (mode E): the pack's bloom and tonemap apply, its lighting does not. The most direct.
  - **(b)** a "BBS form" compile target for Photon graphs: cleaner, much more expensive, and tied to the KilaGraph and LDLib2 versions.
- With L3 in place, the addon registers "Photon material" as one more **shader source** through the node seam, and reuses the material tracks of L2.
