# Particle effects modifier and Particle group form — blueprint (PE0)

> **Status:** PE0 ✅ (this blueprint), PE1 ✅ (shared engine, section 11), PE2 ✅ (the modifier in film, Form scope, section 12), PE2b ✅ (Limb scope and editor preview, section 13), PE3 ✅ (actor gate, section 14), PE4 ✅ (colour by layers, section 15), PE5 ✅ (capture of potion swirls, section 16), PE5b ✅ (capture of status particles, section 17), PE6 ✅ (age variable and age ramp, section 18), PE6b ✅ (gradient by age, section 19), PE6c ✅ (emitters of the game, section 20), PE7a ✅ (the Particle group form, section 21), PE7b ✅ (the film plays a group, section 22), PE8 ✅ (capture of the packets of the server, section 23); PE8b ✅ (the panel folds the emitters, section 24); PE9 ✅ (closure, section 25); the series is closed. Decisions signed off in conversation (2026-12-17). Nothing was run in game; every
> claim marked **[bytecode]** was read from the Yarn 1.21.1 jar with `javap`, every claim marked **[read]** from this repo,
> **[not verified]** is a guess to confirm in its phase.
> Follows [how-to-modifier.md](how-to-modifier.md). Related: [rope-modifiers-blueprint.md](rope-modifiers-blueprint.md) (the
> template: Fishing line particles), [render-layers-blueprint.md](render-layers-blueprint.md),
> [modifiers-rule-time-blueprint.md](modifiers-rule-time-blueprint.md) (the `time` target),
> [mob-capture-blueprint.md](mob-capture-blueprint.md), [mob-data-tracks-blueprint.md](mob-data-tracks-blueprint.md),
> [color-modifiers-blueprint.md](color-modifiers-blueprint.md).
> **Continued by** [particle-presets-and-streams-blueprint.md](particle-presets-and-streams-blueprint.md) (series PS: lighter
> Particle groups, recorded streams, JSON presets).
> **Not to be confused with** [particle-modifiers-blueprint.md](particle-modifiers-blueprint.md), which is about modifiers
> acting *on* the BBS `ParticleForm`.

## 1. Problem and goal

A replay of a captured mob or player does not show the particles the game shows around the real one (poison swirls,
regeneration, hearts of a bred animal, angry-villager hearts, smoke). And particles that nobody owns (`/particle`, command
blocks, plugins) are not recorded at all (the POV capture only keeps an aggregated burst of what is near the recording player).

Goal, two deliverables over **one shared engine**:

1. **Modifier "Particle effects"** (`bbs:particle_effects`, name "Partículas de efectos" in Spanish): a parametric emitter
   that makes vanilla particles around the hitbox (or an own area) of a form, animatable, with render layers, colour
   effects, Variables and capture from mob capture. Particles do not copy the motion of the recorded ones: they are emitted
   as the original emitter would.
2. **Form "Particle group"**: a form that holds a variable number of particle emitters, each with its own tracks, to record
   world particles that have no owner (commands) and to author animated particles in the world.

## 2. What exists (reuse, do not duplicate)

| Piece | Where | Use |
|---|---|---|
| Film-level seeded playback of vanilla particles | `FishingParticlePlayback`, `FishingEmission` (`film`) | **The template.** Per replay and modifier, made, ticked and drawn apart from the world; history made again after a jump (100 ticks); cap 2048; drawn from `renderPovParticles`. |
| Isolated seeded engine | `VanillaParticleScope.seeded`, `IsolatedParticleHost#bbs$renderIsolated`, `VanillaParticleFactory`, `ManagedVanillaParticle` (`bbs$tint`, `bbs$saveColor`) | The engine. Drawn by the game's own `renderParticles`, so Iris/Sodium treat them as the game's. |
| Emitter with shapes | `VanillaParticleEmitter`, `VanillaParticleForm` (point, box, sphere, ring, cone, burst, count, frequency, velocity) | The parameters of one emitter; timeline mode with history and a live mode without. |
| POV capture | `PovParticleCapture`, `PovParticleManagerMixin` | Hooks `ParticleManager#addParticle`, keeps only an aggregated burst within 4.5 blocks. Must not duplicate what this series captures (section 9). |
| Particle packet hook | `FishingParticlePacketMixin`, `MobCaptureHooks#onParticlePacket` | Already marks the packet route. |
| Effect to text | `PovClientParticles#capture`, `VanillaParticleEffects#resolve` | Serialises any `ParticleEffect` (colour included) to the `ParticleSettings` string and back. |
| Per-replay particle precedent for actors | `FilmReplayMotionFx`, `ActorEntity#setSuppressSprintParticles` | Actor/non-actor rule for particles. |
| Render layers | `RenderLayerRole.SOURCE`, `RopeModifier.DEFAULT_LAYERS = of(1)` | Same default and role. |
| Colour on the CPU per particle | `ColorStepMath`, `ParticleColorPass`, `ColorMaskComposer#weight` (Particle form P4/P5) | Tint, Paint, Grade, Alpha and masks by particle centre. |
| Dynamic children as tracks | `ValueMaterials` (`materials/<key>/<prop>`), `FormUtils#collectPropertyPaths/getProperty` | The pattern for a variable number of tracks. Hardcoded to `ValueMaterials` and `ModelForm` today (lines 312, 365). |
| Own-time rule | `time` target, `var.copy.life`, `ModifierOwnTime` | The base for `var.particle.age`. |
| Gradient by age | `particles/components/appearance/colors/Gradient`, `UIGradientBar` | Stops plus an interpolant evaluated per particle each frame. |
| Header icons | `UIModifierInspectorFrame` (help + render layers, `icons` count) | Room for a third icon. |

## 3. What the game does (read from the 1.21.1 jar) [bytecode]

- **Potion swirls are not packets.** They come from two synced tracked data of `LivingEntity`: `POTION_SWIRLS`
  (`List<ParticleEffect>`) and `POTION_SWIRLS_AMBIENT`. `tickStatusEffects` on the client: `i = invisible ? 15 : 4`,
  `j = ambient ? 5 : 1`; if `random.nextInt(i * j) == 0`, `world.addParticle(randomOf(list), getParticleX(0.5),
  getRandomBodyY(), getParticleZ(0.5), 1, 1, 1)`. So the original emitter is a chance per tick (1/4, 1/20 ambient, 1/15
  invisible, 1/75 both) at a random point of the hitbox. The state (list, ambient, invisible) is what has to be recorded.
- **Hearts and villagers are entity routes.** `AnimalEntity#tickMovement` makes `HEART` on the client while in love and
  `handleStatus(18)` a burst; `VillagerEntity#handleStatus` 12, 13, 14 give `HEART`, `ANGRY_VILLAGER`, `HAPPY_VILLAGER`;
  `PassiveEntity#tickMovement` gives `HAPPY_VILLAGER` while growing.
- **Server particles are one packet** `ParticleS2CPacket(effect, longDistance, x, y, z, offset xyz, speed, count)`.
  `ClientPlayNetworkHandler#onParticle`: `count == 0` makes one particle with velocity `speed * offset`; `count > 0` loops
  `count` times with gaussians on position (times offset) and on velocity (times speed). The packet carries **no sender**:
  `/particle`, command blocks, plugins and some vanilla server mechanisms are identical. It reaches clients within 32 blocks
  (256 with long distance).
- **Particle routes into `ParticleManager#addParticle`:** (a) the packet, (b) the client tick of an entity, (c) entity status
  packets, (d) world events and block display ticks (torches, campfires).

## 4. Decisions

| # | Decision |
|---|---|
| D-PE1 | Id `bbs:particle_effects`, display name "Partículas de efectos" (English name to settle in PE2 strings). The blueprint file has its own name to avoid the existing Particle form blueprint. |
| D-PE2 | **One shared emitter specification** (`ParticleEmitterSpec`, pure Java: effect settings, shape, count or chance per tick, burst or continuous, velocity, area, seed, start tick) used by the modifier (one spec on a form), by the Particle group (N specs) and by capture. One shared engine (seeded, isolated, history, budget, draw hook); Fishing is migrated later, not forced. |
| D-PE3 | **Origin is a scope set at the entry points**, not a guess: packet, entity client tick, entity status, other. Capture takes a whitelist: packets, and entity routes of captured entities. Block display ticks and world events are ignored by default. `/particle` cannot be told from vanilla server particles; filters are the particle types chosen in the capture overlay, distance and area. |
| D-PE4 | **Entity routes go to the modifier; ownerless packets go to the Particle group.** The modifier has two modes: *continuous* (chance or count per tick) and *burst* (count keyed at a tick, hold). Capture infers the parameters from what it saw per entity and per effect. |
| D-PE5 | Potion effects are captured as **state** (tracked data `POTION_SWIRLS`, ambient, invisible) through a small accessor mixin, not as particles. |
| D-PE6 | **Scopes:** Form (default) and Limb. Area **Auto** = the hitbox (`Form.hitboxWidth/Height`, set by `MobSizes` for mob forms; invisible, default 0.5 x 1.8), or **Own area** (box or shape, offset). Limb uses the origin of the bone plus the own area; the bone's geometry box is a follow-up (needs `LIMB_WITH_GEOMETRY`). Capture writes Form scope. |
| D-PE7 | **Disable on actors**: a non-animatable boolean in the base `Modifier` (like `renderLayers`) plus a per-type flag that decides who shows it, as a third header icon next to Render layers. Off by default; **capture turns it on** when the recorded replay is an actor (or `fp`, since `ActionPlayer` treats `actor || firstPerson` as real) and the real entity receives the effect. Decided at playback with `replay.actor.get()`; `ActorEntity` is a real `LivingEntity`, so it ticks its own swirls. |
| D-PE8 | **Render layers:** `RenderLayerRole.SOURCE`, default included layers `{1}` (`redefineDefault`), as `RopeModifier`. |
| D-PE9 | **Colour on the CPU per particle** through `bbs$tint`: Tint, Paint, Grade, Alpha and Colour Mask **by particle centre only** (no by-vertex). Glow, glint and per-fragment masks are out (vanilla particle program). |
| D-PE10 | **Freeze at birth: one switch, on by default**, as vanilla particles keep their colour. On: the particle keeps the effect parameters **and the mask weight** it had at birth. Off: everything is live, parameters are read every frame and masks follow the position (a particle that leaves a zone loses the effect, one that enters gains it). |
| D-PE11 | **Time per particle.** `var.particle.age` (ticks since the particle was born; context variable of the modifier) is what a `time` rule on a colour modifier reads. Two ways, complementary: a **gradient by age** built into the modifier panel (stops plus interpolant, `UIGradientBar`, evaluated per particle each frame, no stack walk), and a **baked ramp** for the Variables `time` rule (D-PE12). |
| D-PE12 | **Baked ramp.** The whole stack (Variables, colour, masks combined) is walked once per age and stored as a gradient; each particle interpolates between two stops every frame (continuous, like the BBS particle editor). Sampled **every tick up to the maximum age, no cap**, and at the ticks of the keys of the tracks involved, so hold keys stay sharp. Recomputed on a change of the stack and, with freeze on, only on ticks where particles are born; with freeze off and rules that read `var.tick`, when that tick changes. A warning shows when the estimated cost is high; the user owns the cost. |
| D-PE13 | **Hosts.** Film replays and animation states (where rules have keyframe maps, D-T7 of the rule-time blueprint) **and the form editor preview**. In the preview the particles simply advance every tick, with no rewind support; rules and the baked ramp do not apply there (no maps). |
| D-PE14 | **History is rebuilt only in film** (a jump makes the particles again from the ticks before, reusing the shared engine); the editor preview and live forms do not rebuild. |
| D-PE15 | **No silent drops.** The playback caps (2048 per line in Fishing, 8192 in POV) are replaced by a high, configurable budget for this series, with a warning when it is reached. Capture merging of identical events never lowers a particle count; it only merges stored entries that repeat identically (a looped command becomes one continuous emitter). When in doubt, no merge. To investigate in PE9. |
| D-PE16 | **Presets** to start: Potion, Smoke, Hearts. Others (portal, villager) later. A preset knows whether the mob already emits it itself (blaze smoke, enderman portal: the mob form render entity ticks and emits); capture does not record those, to avoid doubling. |
| D-PE17 | **Particle group** is a form with a container of emitter entries (`ValueParticleEmitters`, children `emitters/<id>/<prop>`), not a camera clip and not a modifier. A camera clip was rejected: it has no transform, no modifiers, no render layers and floods the clip track; it stays possible later as an adapter over the same spec. The container needs `FormUtils` generalised with a small dynamic-container interface instead of the hardcoded `ValueMaterials` case. |
| D-PE18 | One phase per request, each marked ✅ here when it lands. Every new UI string in the 22 languages in the same change (the localization rule in force). Compile with `compileClientJava`; no game launch. |

## 5. The modifier

**Capability:** a new `IParticleEffectsModifier` that collects into a per-form table (as `IRopeModifier` and `RopeTable`), no
`instanceof` in walks or renderers. Playback hooked in `BaseFilmController` beside `fishingParticles` and `povParticles`;
the editor preview through the form renderer.

**Authoring contract**

- **Ids / category:** `bbs:particle_effects`; UI category Generate.
- **Scopes:** FORM (default) and LIMB. No REPLAY or CLIP at first. `supportsClipModifiers()` false.
- **Compatible forms:** all.
- **Keyed:** enabled, mode (continuous / burst), particle id and arguments (held text), chance or count per tick, burst count,
  area size and offset, velocity and spread, seed, preset-derived values, gradient stops (not keyed). Non-animatable: disable
  on actors, freeze at birth.
- **Variables:** every keyed numeric parameter is a rule target. Context variable `var.particle.age`. Colour is four float
  channels; a packed colour needs a declared variable.
- **Panel sections:** Source (preset, particle, arguments), Emission (mode, rate, count), Area (Auto / Own, shape, offset,
  Limb), Motion (velocity, spread), Colour (gradient by age, freeze), Render layers (the section of the inspector).
  A tip on every option, foldable sections, one action one undo step.
- **Compatibility:** a film without it does not change.
- **Order and generators:** each copy of an Array or Trail makes its own emitter (to confirm in PE3; the budget applies).

## 6. The Particle group form

- A form (`bbs:particle_group`) whose container holds N entries. An entry is a `ParticleEmitterSpec` with its own tracks:
  start tick, effect, shape, count, burst, velocity, offset, enabled. World position is relative to the form, so the user can
  move the whole group with its replay.
- Placed by a replay, so colour modifiers, render layers, Step, Shake, Variables and the particle gate reach it as any form.
- Renderer: reuses `VanillaParticleFormRenderer` ideas (position and rotation from the matrix, timeline mode, preview) for N
  emitters over the shared engine and budget.
- UI: a list of entries (folded), add, duplicate, delete, and the tracks of the selected entry in the timeline. Entries from
  capture are grouped and folded so hundreds do not flood the panel and the timeline.
- Risks: generalising `FormUtils` touches a central point (materials must not break); entry count in the timeline; renderer
  cost with many emitters.

## 7. Capture

- **Entity routes (modifier).** Per tick, for every captured living entity: read `POTION_SWIRLS`, ambient and invisible
  (accessor mixin, as `FishingBobberEntityAccessor`); key the modifier on change only. Entity-attributed particles from the
  tick and status routes become inferred continuous or burst entries (effect, region as a fraction of the hitbox, rate, one-shot
  counts). Option in the Conditions tab, on by default, as "Record ropes". Not recorded in co-op takes, as ropes.
- **Packet route (group).** The hook is `onParticle`: it stores the exact event (effect, position, offset, speed, count,
  long distance) and the take writes one entry per event with `burst`, a seed and a start tick. Filtered by the particle types
  chosen in the capture overlay, distance and area; fishing particles stay with the fishing line (`isRopeParticle`).
- **Duplicates.** `PovParticleCaptureHooks` skips what this capture takes (the same pattern as `isRopeParticle()`), using the
  origin scope.

## 8. Variables, colour and time

| Level | What | Cost |
|---|---|---|
| 0 | Rules drive the modifier's own keyed parameters; colour modifiers of layer 1 change all live particles together. | Free |
| 1 | Freeze at birth: the particle keeps parameters and mask weight from its birth. | One evaluation per birth |
| 2 | Gradient by age in the modifier. | Per particle, cheap (an expression and a lerp) |
| 3 | `time` rule on a colour modifier reading `var.particle.age`: baked ramp. | One stack walk per tick of age, once, not per particle |
| 4 | Non-spatial per-particle conditions. | Not planned (thousands of instances); spatial ones are the Colour Mask by centre. |

## 9. Phases

One phase per request. Difficulty: the risk and blast radius of the phase (tiers of [how-to-modifier.md](how-to-modifier.md)). Reasoning: the design judgement the work needs (high: no precedent in the repo or a central point at risk; medium: adapting an existing pattern; low: mechanical or documentation).

| Phase | Difficulty | Reasoning | Content | Done when |
|---|---|---|---|---|
| **PE0** ✅ | **Low** | low | This blueprint. | Signed off. |
| **PE1** ✅ | **High** | high | Shared engine and spec: `ParticleEmitterSpec` (pure), the seeded isolated playback with history in film only, a high configurable budget with a warning; the dynamic-container interface for `FormUtils` (no new form yet, materials checked). Check script for the pure part. | Fishing and POV unchanged; materials tracks unchanged. |
| **PE2** ✅ | **High** | high | Modifier: type, table capability, playback in film, continuous and burst modes, **Form scope**, Auto and Own area, presets Potion / Smoke / Hearts, default layer 1, panel, strings in the 22 languages. | A Poison swirl appears around a replay in film. |
| **PE2b** ✅ | **Medium-High** | high | **Split off PE2 (decided while building it):** the Limb scope (origin of a bone plus the own area; needs the bone matrices of the renderer, as `RopeAnchors`) and the editor preview (particles advancing every tick in the form editor). | Particles appear around a chosen bone, and in the form editor preview. |
| **PE3** ✅ | **Low** | medium | Disable on actors: base flag, per-type flag, third header icon. | An actor replay with it on shows no swirl. |
| **PE4** ✅ | **Medium** | medium | Colour by layers on the CPU: Tint, Paint, Grade, Alpha, masks by centre, freeze switch. | A colour modifier on layer 1 changes the particles; freeze keeps old ones. |
| **PE5** ✅ | **Medium** | high | **Split (decided while building it):** the option, the capture of the potion swirls as state, the actor switch set by the capture and the POV de-duplication of those swirls. | A captured poisoned mob shows swirls in film; no doubled particles. |
| **PE5b** ✅ | **High** | very high | **Split off PE5:** the origin scope at the other entry points (entity tick, entity status, packet) and the capture of the entity-attributed particles that are not swirls (hearts, angry villager, smoke) as inferred continuous and burst entries; the rest of the POV de-duplication. | A bred animal shows its hearts and a hit villager its cloud in film, from what the capture saw. |
| **PE6** ✅ | **High** | very high | **Split (decided while building it):** `var.particle.age` and the colour by the rules of the Variables modifier for each age (the `time` rule included). | A particle darkens with its own age; a form with no rules pays nothing. |
| **PE6b** ✅ | **Medium-High** | high | **Split off PE6:** the gradient by age built into the panel (stops, `UIGradientBar`), evaluated per particle each frame. | A gradient in the panel colours a particle by the fraction of its life. |
| **PE6c** ✅ | **Medium** | high | **Added after the totem research (section 18):** capture of the emitters of the game (`ParticleManager#addEmitter`: the totem, the critical hit) as one continuous modifier each. | A popped totem shows its particles in film, from the emitter and not from each particle. |
| **PE7a** ✅ | **High** | high | **Split (decided while building it):** the form `bbs:particle_group`, its container of emitters with their tracks, its editor panel and the editor preview. | Emitters can be made, copied, removed and edited in the form editor, and show in its preview. |
| **PE7b** ✅ | **High** | very high | **Split off PE7:** the film plays a group: emitters at their start ticks, the values of the tracks at each tick (also the ticks made again behind a jump), the budget. | A group placed by a replay gives its particles off in film, the same on every play. |
| **PE8** ✅ | **High** | very high | **Split (decided while building it):** packet capture to a Particle group on a replay of its own; filters (type, area); merging of exact repeats (D-PE15); a visible warning when the take is full. | A looped `/particle` becomes one emitter; no particle lost. |
| **PE8b** ✅ | **Medium** | medium | **Split off PE8:** fold the emitters of the panel of the group, so hundreds taken from packets do not flood it. | A group of hundreds of emitters is browsable in its panel. |
| **PE9** ✅ | **Low** | low | Closure: README row, how-to note, verification checklist. | Checklist walked in game. |

## 10. Risks and open points

- Iris/Sodium with the isolated draw: seen to work for Fishing; test each phase with and without a shader pack.
- Entity-route inference (rate, region) is an approximation; some emitters (portal, witch) are per-entity code and need presets.
- Mob forms that already emit (blaze, enderman): [not verified] whether the render entity ticks in every host; test before PE5.
- A `FormUtils` generalisation can break material tracks (PE1 check).
- Baked ramp: when rules read `var.tick` it is recomputed per tick change; measure in PE6.
- The packet carries no sender; command particles and vanilla server particles are told apart only by filters.
- Translations of ar, fa, he, th and ur are the least verified, as in the other series.
- Not compared with BBS CML 2.2 (this is not a port).

## 11. PE1 implementation notes ✅ (compiled and checked, not run in game)

**What landed.** The pure engine, the client set and the generalised container. Nothing draws or emits yet: the first consumer is the modifier of PE2, so the client set has no caller until then (on purpose; Fishing and POV are untouched).

| Piece | Where | Role |
|---|---|---|
| `ParticleEmitterSpec` (record) | `main`, `particles/emission` | The emitter as data: stored effect id and arguments, shape (the `VanillaParticleForm.SHAPE_*` ints), area, velocity and scatter, burst or continuous, count, frequency, chance, start tick, seed. Values are clamped in the constructor. |
| `ParticleEmission#spawns(spec, tick)` | same | What the emitter gives at a tick, relative to its origin, with a seed per particle. The same spec and tick always give the same list. Reuses `ParticleShapeSampler`. |
| `ParticleSeeds` | same | Scrambled seed per tick (the Java random of two close seeds starts alike, the cause of RP5c-fix2). |
| `ParticleTimeline` | same | `REBUILD` (film: new, jump back or jump forward makes the ticks again from `target - history`, the next tick is one step) and `FOLLOW` (preview: any change is one step, nothing rebuilt; D-PE13, D-PE14). |
| `ParticleBudget` | same | Limit (default 32768) with a counted refusal and a one-time warning (D-PE15). |
| `SeededParticleSet` | `client`, `forms/particles` | The particles of one emitter: `advance(mode, target, history, stepper)`, `spawn`, `clear`, seeded and isolated through `VanillaParticleScope` and `VanillaParticleFactory`; refusals are logged once. The owner draws `getParticles()` with `IsolatedParticleHost`. |
| `IDynamicTrackContainer` | `main`, `forms/forms/utils` | `getTrackPaths()` and `findTrack(entry, channel)`. `ValueMaterials` implements it; `FormUtils#collectPropertyPaths` and `#getProperty` now use the interface instead of the `ValueMaterials` and `ModelForm` special cases, so the Particle group of PE7 only has to implement it. |

**Choices.**
- The budget limit is a constructor value, not a setting yet: a setting needs its strings in the 22 languages, which come with the panel of PE2.
- The warning is a log line, not a UI text, so no string was needed.
- Fishing is not migrated (D-PE2).
- The container path is still `<id>/<entry>/<channel>` with the same Base64 entry keys, so saved films keep their material tracks.

**Checked.** `compileClientJava` passes; `python tools/check_particle_emission.py` passes (timeline modes, seeds, budget, emission determinism, shape and scatter limits, chance, and the material tracks through `FormUtils`: listed, found, entry made on demand, bad key and channel give nothing); `organize_imports.py` changed nothing. Not run in game.

**Pending in game.** Only that material tracks of a model form still show in the film timeline and animate (the container change); the particle side has no visible effect until PE2.

## 12. PE2 implementation notes ✅ (compiled and checked, not run in game)

**What landed.** The modifier `bbs:particle_effects` ("Particle effects"), usable in a film with the **Form scope**. The **Limb scope and the editor preview were split into PE2b**: they need the matrices of the bones from the renderer (`RopeAnchors` keeps them private) and the draw of the preview, which are a job of their own. Until PE2b the type declares only the Form scope.

| Piece | Where | Role |
|---|---|---|
| `ParticleEffectsModifier`, `ParticleEffectsModifierType`, `ParticleEffectsVariables` | `main`, `modifiers/particleeffects` | The values (all keyed but the two texts, which are keyed text tracks), the type (category Generate, role `SOURCE`, default layers `{1}`), the exposed variables of every number. |
| `ParticleEffectsSettings`, `ParticleEffectsTable` | same | The parameters at one tick, and the per-form table with the function that gives them at another tick (the pattern of `RopeTable`). |
| `IParticleEffectsModifier`, `ParticleEffectsTarget`; field `particleEffects` of `ModifierCapabilityTables`; bit in `ModifierCapabilityCollect` | `main`, `modifiers/effects`, `modifiers/runtime` | The new capability, walked with the others. |
| `ParticleEffectsSpecs` | `main`, same package | Settings to `ParticleEmitterSpec`: the **Auto** area is a box of half the hitbox (`Form.hitboxWidth/Height`) centred over the feet; the **Own** area keeps its shape, radius, size and offset. The seed mixes the modifier's seed with its instance id. A burst fires when its count goes from 0 (or from not being a burst) to above 0. |
| `ParticleEffectsPresets` | same | **Replaced in PS7** of [particle-presets-and-streams-blueprint.md](particle-presets-and-streams-blueprint.md): Potion, Smoke and Hearts are now JSON files and the panel opens a menu of presets. |
| `ParticleEffectsPlayback`, `ParticleEffectsLines` | `client`, `film` | One `SeededParticleSet` per replay and modifier, advanced in `REBUILD` mode with 100 ticks of history (a jump makes the particles again), drawn with `bbs$renderIsolated`; hooked in `BaseFilmController` beside Fishing and POV. The place of the form in past ticks is its position now plus how far its keys walked, as Fishing does. |
| `UIParticleEffectsModifierPanel`, descriptor, labels | `client`, `modifiers/types/particleeffects` | Inspector with Particle (presets and the game's particle picker), Emission, Area, Velocity; the render layers section is the shared one. |

**Strings.** 35 keys in each of the 22 languages (names, sections, tips, presets, variable names; the rest reuse existing keys of the vanilla particle form and the ropes). `organize_lang.py --parity` reports only the 26 keys per language that were already missing before (none of this phase). Translations written for each language; **least verified in ar, fa, he, th and ur**, and the terms "hitbox", "form" and "mob" follow the wording each language already uses.

**Choices and limits.**
- The Own area is aligned with the world, not turned with the form.
- Hearts of the Hearts preset are every 10 ticks over the head; the swirl of the Potion preset is a 1 in 4 chance per tick; both approximate the game (section 3).
- The playback runs for every replay, actor or not; the actor gate is PE3.
- The editor preview shows nothing yet (PE2b).
- A modifier inside a Trail copy or an Array makes its own emitter per copy (not checked).

**Checked.** `compileClientJava` passes; `check_particle_emission.py` (now also the settings, area, burst edge, seeds and presets), `check_modifier_type_contract.py` (taught the particle default layer), `check_modifier_capability.py` (constructor), `check_render_layers.py`, `check_ropes.py`, preset, folders, variables and rule-time checks pass; `organize_imports.py` changed one file. Not run in game.

**Pending in game.** Add the modifier from the picker (Generate); a Potion preset on a replay shows swirls around the hitbox; Burst fires when a keyed count goes above 0; Own area with each shape; scrubbing the film makes the same particles; a colour modifier on layer 0 does not touch them; the panel and the track names read well in a few languages; with and without a shader pack.

## 13. PE2b implementation notes ✅ (compiled and checked, not run in game)

**What landed.** The Limb scope and the editor preview of the modifier of section 12. No new strings.

| Piece | Where | Role |
|---|---|---|
| `LimbReach#places(Modifier)` | `main`, `modifiers/runtime` | The places a modifier gives from: none for the whole form, the limbs reached and the base transform (`self`) with the Limb scope. **Shared with the ropes**: `RopeModifier#starts` was removed and the ropes call it, same result. |
| `ParticleEffectsTable.Entry#bones` | `main` | The places of the entry; the modifier type now declares both scopes (the default of `IModifierType`). |
| `ParticleEffectsSpecs.of(..., atBone)` | `main` | At a bone, an Auto area is a cube of the width of the hitbox centred on the point (not the hitbox standing on the feet); an Own area keeps its shape and offset from the point. |
| `ParticleEmitterSpec#withSeed` | `main` | One emitter per place with its own seed, so two bones do not give the same particles. |
| `ParticleEffectsEmitting` | `client`, `forms/renderers/particleeffects` | What film and preview share: resolve the game's particle, the bone places (`collectMatrices` of the renderer, measured from the base of the form, turned as the entity is, as `RopeAnchors` reads them) and the spawning per place. |
| `ParticleEffectsPlayback` | `client`, `film` | Uses the shared helper; the bones are read once per frame and only when the particles go on; past ticks use the bone places of now, moved by how far the keys of the replay walked. |
| `ParticleEffectsPreview`, hook in `FormRenderer` | `client` | In the editor preview (`context.modelRenderer`, not picking, not a shadow caster) the form's emitters advance in `FOLLOW` mode on the clock of the form (`LiveModifierClock`), drawn by `VanillaParticlePreviewRenderer`. The renderer makes the preview lazily, so a form with no emitter pays nothing. |

**Choices and limits.**
- In the preview a burst has no keys to start it, so it is given off again every 40 ticks.
- In the preview the particles follow the clock of the player: if that clock stops (a paused game) they stop; no rewind is made, as decided (D-PE13, D-PE14).
- A bone the form does not have (a form with no rig) gives no place, so a Limb scope on it gives nothing.
- Bones in the preview need the entity of the context; with none they give nothing.
- The place of a bone is taken at the playhead for the ticks rebuilt behind a jump (not at each of them).
- The preview has no rules or keys (no maps), as the Variables rules (D-T7).

**Checked.** `compileClientJava` passes; `check_particle_emission.py` (now also the cube at a bone and `withSeed`), `check_ropes.py`, `check_modifier_capability.py`, `check_modifier_type_contract.py`, `check_render_layers.py` and `check_modifier_preset.py` pass; `organize_imports.py` removed the imports the ropes no longer need. Not run in game.

**Pending in game.** Add the modifier in the Limb scope and pick a bone of a model: particles come out around that bone and follow it (with the base transform too); two bones give different particles; in the form editor preview the Poison or Smoke preset shows and keeps going, a Burst repeats every two seconds; a form with no emitter draws as before; the ropes still start where they did (Limb scope of a Leash).

## 14. PE3 implementation notes ✅ (compiled and checked, not run in game)

**What landed.** The option **Disable on actors** (D-PE7): a switch of the header of the inspector that makes the modifier do nothing on a replay that is an actor, which is a real entity (`ActorEntity` is a `LivingEntity`) that may already give the same particles off itself.

| Piece | Where | Role |
|---|---|---|
| `Modifier#disableOnActors` | `main`, `modifiers/model` | A boolean of the base modifier (`disable_on_actors`), **not animatable** and **left out of the stored data while off** (as `names` and `group`), so no saved modifier changes. |
| `IModifierType#supportsActorGate()` | `main`, `modifiers/registry` | Default false; the Particle effects type declares it, so the icon shows only where it means something. Future types opt in with one method. |
| `ParticleEffectsTable.Entry#disableOnActors` | `main` | The flag as the table gives it to the playback. |
| `ParticleEffectsPlayback` | `client`, `film` | An entry with the flag is left out when `replay.actor` or `replay.fp` is on (the player of a first person replay is real too, as `ActionPlayer` treats `actor || firstPerson`); its set is not shown, so it is cleared. The decision is at playback, as D-PE7 said. |
| Header icon | `client`, `UIModifierInspectorFrame`, `UIModifierPanel#hasActorGate` | A third icon beside the "?" and the render layers (the slots shift when a type has no render layers), lit while the option is on. Clicking it is one change of the value, which the undo already follows. |

**Choices.**
- Off by default, as decided. The capture will turn it on when it records a real actor (PE5).
- The editor preview has no replay, so the option does not apply there.
- One string (22 languages): the tooltip, `bbs.ui.forms.editors.modifiers.disable_on_actors`, which names the option and says what it does. **Least verified: ar, fa, he, th and ur**, and the word used for "replay" and "actor" in each language (it follows the wording closest to the rest of the editor, not checked against it).

**Checked.** `compileClientJava` passes; `check_particle_emission.py` (the flag: off by default, not stored while off, stored and read back while on, not animatable, only this type declares it), `check_modifier_type_contract.py`, `check_modifier_preset.py`, `check_modifier_capability.py`, `check_ropes.py` and `check_modifier_folders.py` pass. Not run in game.

**Pending in game.** The new icon in the header of the Particle effects modifier (and not in the others), lit when on; an actor replay with the option on shows no particles and turns them back on when it is switched off; a replay that is not an actor is unaffected; undo and redo of the switch; saving and loading a film keeps it; the position of the icons with and without render layers.

## 15. PE4 implementation notes ✅ (compiled and checked, not run in game)

**What landed.** The colour modifiers that reach the render layers of a Particle effects modifier (layer 1 by default) now colour its particles, on the CPU per particle, with the **Freeze at birth** switch (D-PE9, D-PE10).

| Piece | Where | Role |
|---|---|---|
| `VanillaParticleColor` | `client`, `effects/color/render` | Tint, Paint, Grade and Alpha from the plan of the layers (`ColorStepMath`, the same maths as the Particle form), masks **by particle centre** (`ColorMaskComposer`, Form space from the hitbox box, World space, Texture masks with their image). A `Snapshot` is the plan plus the weight of each mask at a place. Glow, luminous paints and glints do not apply. |
| `ColorReplayPoints` | same | The "point in the space of the replay a mask follows" that `ParticleColorPass` had inside; extracted so both passes share it (`ParticleColorPass` now uses it, same behaviour). |
| `ParticleEffectsColoring`, `ParticleEffectsRun` | `client`, `forms/renderers/particleeffects` | Per emitter: reads the plan of its layers once a frame, takes a snapshot of each new particle (freeze on) or of every particle every frame (freeze off), and paints before the draw. Used by the film and by the editor preview. |
| `ManagedVanillaParticle` (+ the mixin) | `client` | Gets the colour the game gave the particle (`bbs$baseRed..Alpha`) and `bbs$setColor`; `SeededParticleSet` puts the base colour back before the game moves a particle and saves it after, so a fade of the game keeps working under the effect. |
| `freeze_at_birth` | `main`, `ParticleEffectsModifier` | Boolean, **on by default**, not animatable; reaches the playback through the table entry. A toggle in a new Colours section of the panel, with its tip. |

**Choices and limits.**
- Freeze **on**: the particle keeps the parameters of the effects **and the weight of each mask at its birth place**, and the effects are applied to its own colour each frame. Freeze **off**: each frame a new snapshot, so a particle that leaves a mask loses the effect and one that enters gains it. This is the single switch of D-PE10.
- The plan is the one of the frame being drawn: a particle born in the ticks made again behind a jump of the playhead takes the **colour of the frame**, not the one of its birth tick. The colour at the birth tick, and the age ramp, are PE6.
- A mask in the Form space is measured from the feet of the form without its rotation, as the area is.
- The colour modifiers must include the layer of the particles (layer 1) to reach them; with the default layer 0 they do not, as decided.
- Strings: two new keys in the 22 languages (the switch and its tip), the section title reuses the existing "Colors". Least verified: ar, fa, he, th and ur.

**Checked.** `compileClientJava` passes (the compiled panel has the switch); `check_particle_emission.py` (the freeze: on by default, read back off, not animatable), `check_modifier_type_contract.py`, `check_modifier_preset.py`, `check_modifier_capability.py`, `check_color_modifiers.py`, `check_color_effects.py` and `check_ropes.py` pass; the language parity reports nothing of this phase. The client colour classes have no pure check (they need the client classes). Not run in game.

**Pending in game.** A Tint (multiply, add, replace), a Paint (positive and negative), a Grade and an Alpha on layer 1 change the colour and opacity of the particles; the same on layer 0 changes nothing; a Colour Mask in the Form space and in the World space with the freeze on and off (a particle that leaves the zone keeps the effect with it on and loses it with it off); an animated Tint with the freeze on gives particles born at different moments different colours; a particle that fades by itself (smoke) still fades; the editor preview; the `ParticleForm` masks still behave as before (the extraction of `ColorReplayPoints`).

## 16. PE5 implementation notes ✅ (compiled and checked, not run in game)

**What landed.** The capture of the **potion swirls** of the captured entities and of the recording player, as Particle effects modifiers. The capture of the other entity-attributed particles (hearts, the villager's cloud, smoke) and the origin scope at the other entry points are **PE5b**: they need the inference of a rate and a region from what was seen, which is a design of its own.

| Piece | Where | Role |
|---|---|---|
| `LivingEntityAccessor` | `main`, `mixin` | The two synced data of a living entity that the game makes its swirls from (`POTION_SWIRLS` and `POTION_SWIRLS_AMBIENT`), as static accessors. |
| `ParticleEffectsCapture` | `client`, `film/capture` | Each tick, for every captured living entity (sessions) and the recording player, reads the list and the invisibility, and writes **only the changes**: a modifier per effect on the replay of the entity, found again if an earlier take made it, switched on while the entity has it, with its chance keyed when it changes (a key one tick before keeps the old value, so it is a step). A modifier made in the middle of the take is switched off from the start of it. At the end the tracks are thinned. |
| `ParticleEffectsCaptureWriter` | `main`, `film/capture` | The pure part: `swirlChance` (one tick in four, fifteen while invisible, five times rarer when ambient, split among the effects of the list and doubled for a repeated one), finding and adding the modifier (the potion values: one particle a tick with that chance, from the hitbox), keying and thinning. A modifier made by a take has the id prefix `capture-swirl:`, so one made by hand with the same effect is never written. |
| Actor switch | same | The modifier is made with **Disable on actors** on when the replay is an actor or a first person one (D-PE7). |
| Option **Record particle effects** | `MobCaptureSetup`, `ValueMobCaptureConditions`, Conditions tab, `MobCaptureRecorder` | On by default, as Record ropes; a take of a co-op room records none. Two strings in the 22 languages. |
| `ParticleOrigin`, `LivingEntitySwirlsMixin` | `client` | A mixin on `LivingEntity#tickStatusEffects` (client side) marks, for the length of the call, that the particles being made are the swirls of that entity. |
| `MobCaptureHooks#isRecordedSwirl`, `PovParticleCaptureHooks` | `client` | The POV capture skips a swirl whose entity this capture records (the player or a captured entity), so it is not recorded twice. Swirls of other entities near the player are still taken by the POV capture, as before. |
| `PovClientParticles#settingsOf` | `client` | The id and arguments of an effect, which `capture` already built, now reusable. |

**Choices and limits.**
- The capture reuses `RopeCaptureWriter#key`, `turn` and `show` (generic, though named for ropes); moving them to a neutral name is a follow-up.
- One modifier per distinct effect of the list; the colour of each swirl is in its arguments, so a poison and a regeneration are two modifiers.
- The potion values are those of section 3: the chance is the game's, the area is the hitbox of the form (the Auto area), no velocity.
- Entities with no replay form get an `AnchorForm` to hold the modifier, as the ropes do.
- Not covered: the swirls of an entity that is **not captured** (they stay with the POV capture), and the hearts and clouds (PE5b). **Correction (found in PE5b):** the effects that have a particle of their own (Raid Omen and Trial Omen, `StatusEffect#createParticle` of the 1.21.1 jar) put it in the same list of swirls, so the capture already takes them (not run in game); only Bad Omen has none and gives the plain colour swirl.

**Checked.** `compileClientJava` passes; `check_particle_emission.py` (now also the chances of a swirl, finding the captured modifier by its effect, the potion values, the actor switch and leaving alone a modifier made by hand), `check_capture_domain.py`, `check_recording_takes.py`, `check_modifier_type_contract.py`, `check_modifier_capability.py`, `check_modifier_preset.py`, `check_ropes.py` and `check_nbt_tracks.py` pass; the language parity reports nothing of this phase. **The two new mixins were not run**: a wrong member name or a missing refmap entry would show when the game starts, not at compile time. Not run in game.

**Pending in game (start by reading the log for mixin errors).** Record a take with a poisoned or regenerating mob and with yourself under an effect: each effect becomes a Particle effects modifier on the right replay, switched on and off with the effect and with the right colour; invisible and ambient (beacon) effects change the rate; two effects at once give two modifiers; the take recorded again over the same replay reuses the modifier; the POV particles of the take do not repeat the swirls of the entities this capture records; the option off records nothing; a replay that is an actor has the Disable on actors switch on; the modifier plays back like the potion of the game.

## 17. PE5b implementation notes ✅ (compiled and checked, not run in game)

**What landed.** The capture of the particles an entity makes when **the server sends it a status** (the hearts of a fed animal, the cloud of a villager that is hit, the smoke of a teleport), as bursts on a Particle effects modifier. The **particles an entity makes in its own tick are deliberately not recorded** (a change of D-PE3 and of section 7): some mobs make them again by themselves in a film (a blaze's smoke, an enderman's portal particles), so recording them would double what is seen; the hearts of an animal in love, which a film does not make again, are left out with them for now.

| Piece | Where | Role |
|---|---|---|
| `ParticleOrigin` (status slot), `EntityStatusOriginMixin` | `client` | A mixin on `ClientPlayNetworkHandler#onEntityStatus` (after the packet moved to the client thread) marks the entity and the status code while the game makes the particles of that status. |
| `MobCaptureHooks#takesStatusParticle`, `PovParticleCaptureHooks` | `client` | Every particle the game creates goes through `ParticleManager#addParticle`, which the POV capture already hooks; if its origin is a status of an entity of the take, the take records it and the POV capture does not. |
| `EntityParticleCapture` | `client`, `film/capture` | Groups the particles of one status, for one entity and effect, into one burst at the tick it happened; each effect on each entity has one modifier (`capture-burst:`), made in the burst mode with no count of its own, so it gives nothing until a count is keyed. It keeps what it saw of the particles (places from the foot of the entity, the push) and, when the take ends, writes the **own area** and the **velocity** on the modifier. |
| `BurstArea` | `main`, `film/capture` | The area from the places seen: the centre and the half extents, grown by `(n + 1) / (n - 1)` since the range of a few random places is less than the box they come from (with fewer than three, the range as it is). |
| `ParticleEffectsCaptureWriter` | `main` | `addBurst`, `findBurst`, `keyBurst` (keys of the count: 0 the tick before, the count at the tick, 0 the tick after, so the count goes above 0 for one tick only, which is what starts a burst) and `applyBursts`. |

**Choices and limits.**
- The statuses 3 and 60 (the death of a mob) are left to the death clip of the take, which already makes its puff; the particles of such a status are still taken by the POV capture, as before.
- The place of the particles is measured from the foot of the entity in world axes; the own area is not turned with the form (as the area of PE2).
- The statuses whose particles come from an **emitter** (the totem) are made later by the game, outside the status, and are not taken.
- A burst recorded with few particles has an area estimated from their range.
- **Particles of an entity's own tick** (love hearts, portal, smoke) are left for a later phase, if wanted: they need to know which ones a mob form makes again by itself.
- The origin scope for **packets** (what `/particle` and plugins send) is PE8, with the Particle group.
- Tooltip of the option rewritten in the 22 languages (it now names both). The statuses are the ones the game sends: a server with another version may send others.

**Checked.** `compileClientJava` passes; `check_particle_emission.py` (now also the area estimate, the burst modifier, the keys of a burst as a count for one tick and the area and push written), `check_capture_domain.py`, `check_recording_takes.py`, `check_modifier_type_contract.py`, `check_modifier_capability.py`, `check_modifier_preset.py` and `check_ropes.py` pass. **The new mixin was not run** (a wrong target would show when the game starts). Not run in game.

**Pending in game (read the log for mixin errors first).** Feed an animal during a take: its replay has a modifier with hearts that show in the film at the same tick; hit a villager: its cloud shows; a teleport shows its particles; the same status twice keeps one modifier with two keyed bursts; the POV particles of the take do not repeat them; a mob death still shows its puff once (no doubled puff); the option off records nothing; a replay that is an actor has the Disable on actors switch on; the area and push of a burst after the take look like the game's.

## 18. PE6 implementation notes ✅ (compiled and checked, not run in game) and the totem research

**What landed.** The rules of the Variables modifier can colour each particle by its age.

| Piece | Where | Role |
|---|---|---|
| `var.particle.age` | `main`, `ModifierMathBuilder` | A second name for the life of an instance (`var.copy.life`): the same variable, set from `InstanceContext#getLife`. It is a built-in (the name is reserved) and the catalog of the Particle effects modifier lists it as a context variable (name and description in the 22 languages). |
| `ParticleAgeRamp` | `client`, `effects/color/render` | For one age, evaluates the stack as it is for a Trail copy with that life: the frame of the form is given the instance for the length of the call (`ModifierPlaybackFrame#setInstance`, which bumps its generation so the rules are evaluated again) and its own back after; `ModifierCapabilityCollect#collect` gives the colour plan. `applies` is true only on a host with keyed values and with rules in force, so a form with none runs no extra walk. |
| `ParticleEffectsColoring` | `client` | With rules in force each particle takes the plan of its age, evaluated once per age and frame (a particle needs `ManagedVanillaParticle#bbs$getAge`, a new accessor). With the freeze on the particle keeps the **mask weights** it was born with and takes the effects of its age; if the effects of its age are not the ones of its birth (another number) the weights are taken again. A log line warns once when one frame needs more than 256 ages. |

**Differences from D-PE12 (decided while building).** The ramp is not stored as a gradient of stops sampled at the keys: each age is evaluated exactly when a particle of that age needs it, so a hold key stays sharp with no extra rule and nothing is interpolated. The cost is one stack walk per distinct age per frame, only when rules are in force. The freeze affects the weights of the masks, not the ramp.

**Choices and limits.**
- `var.tick` inside such a rule is the tick of the frame being drawn, as for a Trail copy; the colour of a particle is worked out from the present, also for a particle born in the ticks made again behind a jump.
- It works in a film or a state; in the form editor preview there are no keyed values, so the plan is the same for every age (D-T7).
- Evaluating an age puts the instance of the frame back after, so the frame is evaluated again by its next reader in the same frame.
- A rule with other effects on the form (a Trail copy, a glint) is evaluated too: the walk is the whole stack of the capabilities.

**Checked.** `compileClientJava` passes; `check_particle_emission.py` (the age formula reads the life of the instance, equals `var.copy.life`, is 0 at the root and is a built-in), `check_formula.py`, `check_variables_resolver.py`, `check_rule_time.py`, `check_modifier_type_contract.py`, `check_modifier_capability.py`, `check_modifier_preset.py`, `check_color_modifiers.py` and `check_ropes.py` pass; the parity reports nothing of this phase. The evaluation by age itself needs a form with a frame, so it has no pure check. Not run in game.

**Pending in game.** A Tint keyed red to blue over 100 ticks on layer 1, a Variables rule `Tint, Time = var.particle.age` and a Poison swirl: each particle goes through the colours from its own birth and not all together; with no rule nothing changes and nothing costs; the freeze on and off with a mask; a long-lived particle still colours; the log warning with a very long life; the film still draws its forms right after the ramp ran (the frame is given back).

### Totem research (the question asked with PE6)

Read in the 1.21.1 jar. The totem is not particles sent by the server: the status 35 makes the client call `ParticleManager#addEmitter(entity, TOTEM_OF_UNDYING, 30)`, which queues an `EmitterParticle`. That particle ticks for 30 ticks and in each one tries 16 random points in a unit ball, keeps those inside, and makes a particle at `entity.offsetX(d / 4)`, `entity.getBodyY(0.5 + e / 4)`, `entity.offsetZ(f / 4)` with the velocity `(d, e + 0.2, f)`. So:

- **The status route does not take it** (PE5b): the status only queues the emitter; the particles are made later, in the tick of the particle manager, outside the status. Nothing marks them as the entity's.
- **Recording each particle is the wrong way:** it would be about 8 per tick for 30 ticks, as a burst a tick, and consecutive bursts do not start (a burst starts when the count goes above 0).
- **The alternative (PE6c): record the emitter, not its particles.** `addEmitter` receives the entity, the effect and the age (30; the 2-argument version, used by the critical hit and the enchanted hit, ages 3), exactly what is needed. One continuous Particle effects modifier per entity and effect: count about 8 a tick, a sphere of 0.25 around half the height of the hitbox, velocity 0.2 up with a scatter of about 0.6, switched on for the age of the emitter. That is the original emitter, which is what was asked for, and it also covers the critical hit and any emitter a mod asks for. Cost: one mixin on the two `addEmitter` methods and a writer; no new design.

## 19. PE6b implementation notes ✅ (compiled and checked, not run in game)

**What landed.** The **gradient by age** of D-PE11: a few colours at positions of the life of a particle, blended between, that multiply the colour the game gave the particle. It is evaluated per particle each frame, with no stack walk (unlike the ramp of PE6).

| Piece | Where | Role |
|---|---|---|
| `AgeGradient` | `main`, `modifiers/particleeffects` | Pure: the stops (`position:AARRGGBB` text, at least 2 and at most 8, in any order), the blend at a part of the life (clamped to 0 to 1, opacity included) and the default (white that fades out). Text that does not read gives the default. |
| `age_gradient`, `age_gradient_stops` | `ParticleEffectsModifier` | A switch (off by default) and the stops as text; stored with the modifier, **not animatable**. The table entry carries the parsed gradient, or none. |
| `ParticleEffectsColoring`, `VanillaParticleColor#paint` | `client` | The tint of a particle is the gradient at `age / max age` (a new accessor is not needed: `Particle#getMaxAge`); it multiplies the base colour of the particle **before** the effects of the colour modifiers, so the layers of the colour modifiers still act on top. With no colour effects the gradient alone colours. |
| `UIAgeGradientEditor` | `client`, `modifiers/types/particleeffects` | In the Colours section of the panel: the switch and, while on, the bar of the other gradients (`UIGradientBar`: drag a colour, right click to add or remove) with the colour (opacity included) and the position of the picked one. A drag or a colour picker is one step of undo (the gestures of the panel). |

**Choices and limits.**
- The interpolant is the part of the life lived (`age / lifetime`); the Molang interpolant of the particle editor of BBS is not offered.
- The stops are not keyed and not driven by rules (a colour that must change in time is a colour modifier of layer 1).
- Particles whose life the game changes while they live (a fade of its own) are scaled by it as before: the gradient multiplies their colour at each frame.
- Four strings in the 22 languages (the switch and the tips of the switch, of the colour and of the position); the labels "Color" of the pickers have none. Least verified: ar, fa, he, th and ur.

**Checked.** `compileClientJava` passes; `check_particle_emission.py` (the gradient: default fade, blend, clamping, stops out of order, text that does not read, writing back, the maximum of stops, off by default, not animatable, read back), `check_modifier_type_contract.py`, `check_modifier_capability.py`, `check_modifier_preset.py`, `check_color_modifiers.py` and `check_ropes.py` pass; the parity reports nothing of this phase. Not run in game.

**Pending in game.** The switch in the Colours section shows the bar; drag a colour, add one with right click and remove it; the colour picker changes the picked point; a particle that starts red and ends blue with a fade; with a Tint of layer 1 on top both act; **a drag of a colour does not reset the editor** (the panel may refill when the stops are stored, which the outline editors avoid by batching: look at it first); undo and redo; the editor preview shows the gradient; saving and loading keeps it.

## 20. PE6c implementation notes ✅ (compiled and checked, not run in game)

**What landed.** The capture of the **emitters the game starts on an entity** (`ParticleManager#addEmitter`): the totem of undying (status 35, age 30), the critical hit and the enchanted hit (age 3). What the research of section 18 proposed: the emitter is recorded, not its particles.

| Piece | Where | Role |
|---|---|---|
| `EmitterCaptureMixin` | `client` | A mixin on both `addEmitter` methods (entity and effect, with or without an age; the game's default age is 3) that tells the take. |
| `EmitterCapture` | `client`, `film/capture` | One modifier for each effect on each entity (`capture-emitter:` id), switched on at the tick the emitter started and off when its age is over (a second emitter before the first ended makes it go on until the later end); a modifier made in the middle of the take is off from its start; at the end the tracks are thinned. |
| `ParticleEffectsCaptureWriter#addEmitter`, `findEmitter`, `emitterRadius` | `main` | The values of the game's emitter as a Particle effects modifier: about 8 particles a tick (16 tries in a ball, about half in it), a sphere around half the height of the entity, pushed 0.2 up with a scatter of 0.6 (a box that approximates the ball). The radius is the mean of the quarter of a block the game uses sideways and the quarter of the height it uses up and down. |
| `EmitterParticleOriginMixin`, `ParticleOrigin` (emitter slot), `MobCaptureHooks#isRecordedEmitter` | `client` | While an `EmitterParticle` ticks, the particles it makes are marked as its entity's, so the POV capture does not record them when that entity is one of the take. |

**Choices and limits.**
- The same option as the rest (**Record particle effects**); its tooltip now names the emitters too (22 languages). No other string.
- The sphere is round with one radius, while the game's is an ellipsoid that follows the height; the push is a box, not a ball.
- The place is the middle of the entity at the moment it was seen (its height then), in world axes.
- An emitter started in the first tick of a take, before the replay of the recording player is known, may be missed.
- Other emitters of the game (a mod's) are recorded the same way, with their own effect.

**Checked.** `compileClientJava` passes; `check_particle_emission.py` (now also the radius, the values of the emitter modifier and finding it apart from swirls and bursts), `check_capture_domain.py`, `check_recording_takes.py`, `check_modifier_type_contract.py`, `check_modifier_capability.py` and `check_ropes.py` pass. **The two new mixins were not run**: a wrong target (a method or a field name) would show when the game starts. Not run in game.

**Pending in game (read the log for mixin errors first).** Pop a totem in a take: its replay has a modifier that shows the golden particles for about one and a half seconds (30 ticks) around the middle of the body; a critical hit shows its stars for three ticks on the entity that was hit; the POV particles of the take do not repeat them; the take recorded again over the same replay reuses the modifier; the option off records nothing; a replay that is an actor has the switch on.

## 21. PE7a implementation notes ✅ (compiled and checked, not run in game)

**What landed.** The form **Particle group** (`bbs:particle_group`), in the Extra category of the picker, with its data, its editor and its preview. **The film does not play it yet (PE7b).**

| Piece | Where | Role |
|---|---|---|
| `ParticleEmitterEntry` | `main`, `forms/forms/particlegroup` | One emitter: the particle (the stored id and arguments, two text tracks as in the modifier), start tick, on or off, burst or continuous, count, frequency, chance, shape, radius, area, offset, velocity, scatter and seed. Every value is a track of the form. No Minecraft class, so it is checked in plain Java. |
| `ValueParticleEmitters` | same | The container: as many emitters as made, ids `e1`, `e2`… (the first free one), add, copy and remove, read and write. It implements `IDynamicTrackContainer`, so `FormUtils` lists `emitters/<id>/<value>` as tracks and finds them with no change to `FormUtils` (the generalisation of PE1). A path that names an emitter that is not there finds nothing and makes nothing. |
| `ParticleGroupForm` | `main`, `forms/forms` | The form: just the container. Registered in `BBSMod`, with its renderer in `FormUtilsClient`, its editor in `UIFormEditor` and a tile in the Extra category. |
| `ParticleGroupSettings` | `main`, same package | Turns an emitter into the settings the emission shared with the modifier works in (always with an own area: a group has no hitbox), and says whether it gives particles off at a tick (on, started, a burst only at its start or, in the preview, every 40 ticks from it). |
| `ParticleGroupFormRenderer` | `client`, `forms/renderers` | An icon in the tile; in the **editor preview** the particles of each emitter go on at each tick of the clock of the form (`FOLLOW`, never made again), made with `ParticleEffectsEmitting` and drawn with the preview renderer of the particle form. In the world it draws nothing. |
| `UIParticleGroupFormPanel` | `client`, `ui/forms/editors` | The list of emitters with add, copy and remove, and the values of the picked one (the particle picker, on, start, burst, count, frequency, chance, seed, shape, radius, area, offset, velocity, scatter). The widget of the particle changes its object in place, so the panel writes its two texts to the tracks after each change. |

**Choices and limits.**
- The tracks are named by id (`emitters/e1/count`); their display names in the timeline are the raw path for now.
- The colour modifiers and render layers do not reach a group (no colour pass is made for it).
- In the editor preview the clock is the one of the player (as the modifier's); a group in a form placed in the world with no film shows nothing, as the modifier.
- Strings: the title, the list title, the name of an emitter (`Emitter %s`) and the start tick, in the 22 languages; the rest reuse the keys of the vanilla particle form and the modifier. Least verified: ar, fa, he, th and ur.

**Checked.** `compileClientJava` passes; `check_particle_emission.py` (new: no emitters at first, ids, the id of a removed one is made again, a copy, the tracks listed and found, an emitter that is not there is not made, reading and writing a group, copying it, the start, burst, off and own-area rules) and the type, capability, preset, film project, keyframe economy and rope checks pass; the parity reports nothing of this phase. The panel, the renderer and the registrations are not exercised by a check. Not run in game.

**Pending in game.** The Extra category offers Particle group and the editor opens with the list; add, copy and remove an emitter and edit its values; the preview shows the particles and keeps going, a burst repeats every two seconds; the group is saved and loaded with its emitters; a film with the group places its tracks in the timeline as `emitters/<id>/...` and they key and play back the values (the film does not play the particles until PE7b); the particle picker keeps what was picked.

## 22. PE7b implementation notes ✅ (compiled and checked, not run in game)

**What landed.** A film plays the Particle groups of its replays: each emitter at its start tick, with the values of its tracks at each tick (the ticks made again behind a jump of the playhead too), seeded and isolated like the modifier's particles, with the budget of the shared engine.

| Piece | Where | Role |
|---|---|---|
| `ParticleGroupSettings#resolve`, `Resolved` | `main`, `forms/forms/particlegroup` | Pure: the emitter at a tick, each value taken from the keyed value at that tick when a track has one (a number, a switch or a text; one of another type is left out) and from the stored one when not, kept in the limits of the value. `runsAt` says if it gives particles off: on, started, a burst only at its start. |
| `ParticleGroupPlayback` | `client`, `film` | For each replay that is drawn, walks its form and the body parts for `ParticleGroupForm`s, with the path of each (`0/` for the first part). For each emitter one `SeededParticleSet`, advanced in `REBUILD` mode with 100 ticks of history; at each tick it reads `replay.properties` at `<path>emitters/<id>/<value>`. Drawn with `bbs$renderIsolated` beside the others, hooked in `BaseFilmController` (created and cleared with the rest). A group whose form is hidden, or a replay that is not drawn, leaves its sets out and they go. |
| Place | `ParticleEffectsEmitting#formOrigin`, `ParticleEffectsPlayback#placeAt` (now shared) | The foot of the form in the space of its entity (turned as the entity is), moved by how far the keys of the replay walked in past ticks, as the modifier does. |
| `ParticleEffectsSpecs.of(..., phase, ...)` | `main` | A continuous emitter of a group counts its frequency **from its start**; the modifier still counts from tick 0 (its overload is unchanged). The preview of the group also counts from the start. |

**Choices and limits.**
- The values are read from the keys of the replay, so a group keyed in the film plays the keys; one with no keys plays its stored values.
- A group in a body part takes its place from its own transform and its entity, not from the transforms of the parts above it (as the Limb scope of the modifier).
- Emitter offsets and velocities are in world axes, not turned with the form.
- Budget as the modifier's; the colour modifiers and render layers do not reach a group (no colour pass).
- A group in a form outside a film shows nothing; its preview is the editor's.

**Checked.** `compileClientJava` passes; `check_particle_emission.py` (now also the keyed values at a tick: a number, a switch and a text win over the stored ones, a key of another type is left out, an unkeyed value is the stored one, the limits, no keys at all, and the frequency counted from the phase or from tick 0) and the type, capability, preset, rope, film project, keyframe economy and capture checks pass. The playback has no pure check (it needs a film). Not run in game.

**Pending in game.** A group placed by a replay gives its particles off in film at the start tick of each emitter; the same take scrubbed back and forth shows the same particles; an emitter keyed in the timeline (count, enabled, offset) follows its keys, also after a jump; a burst is shown once at its start and again only when the playhead goes back past it; a group in a body part of a model; two replays with groups; a hidden group stops; the budget with a very large count.

## 23. PE8 implementation notes ✅ (compiled and checked, not run in game)

**What landed.** The packets of the server (`ParticleS2CPacket`: `/particle`, command blocks, plugins) become the emitters of a Particle group on **a replay of its own**, made when the take ends. The hook is the one that already existed (`FishingParticlePacketMixin` → `MobCaptureHooks#onParticlePacket`); **no new mixin**, only the signature of `readParticles` (it now gets the tick of the take).

| Piece | Where | Role |
|---|---|---|
| `PacketParticleEvent` | `main`, `film/capture` | What one packet says (effect id and arguments, place, offsets, speed, count). Pure. |
| `PacketEmitterMerger` | same | Takes the events tick by tick and keeps them as emitters. Pure. See the rules below. |
| `PacketEmitterWriter` | same | Writes the emitters as the entries of a `ValueParticleEmitters` (anchor, values, seed, split in entries of at most `MAX_COUNT`). Pure. |
| `ParticleTypeFilter` | same | The list of types of the overlay (commas, spaces or semicolons; no namespace means `minecraft:`; empty means all). Pure. |
| `PacketParticleCapture` | `client`, `film/capture` | Reads the packet (`PovClientParticles.settingsOf`), applies the type and area filters, gives the event to the merger and, when the take ends, makes the replay with the `ParticleGroupForm`. |
| `MobCaptureRecorder` | `client` | `recordsWorldParticles()`, `readParticles(packet, tick)`, `takesPacket()`, `finishPackets`. The replay goes with the other captured replays (thinned, sent to the server). |
| `MobCaptureHooks#isRecordedPacket`, `PovParticleCaptureHooks` | `client` | The particles of a packet that the take **keeps** are not recorded again by the POV capture. One it does not keep (type, area, full take) stays with the POV, so it is not lost. |
| Option and filters | `MobCaptureSetup`, `ValueMobCaptureConditions`, `MobCaptureConditionsTab` | A toggle **Record world particles** (on by default) and a text box **Particle types**. The area is the one of the Conditions tab (radius, origin, height). |

**What a packet becomes (from the 1.21.1 client handler, section 3).**
- `count == 0`: one particle at the exact place, with a push of `speed * offset` per axis. The entry is a burst of 1 with the point shape, area 0 and scatter 0: exact.
- `count > 0`: `count` particles whose place and push are gaussians. The entry is a burst with the point shape and an even spread of half side `sigma * sqrt(3)` (the offset) on each axis, and a scatter of `speed * sqrt(3)` with no push. **The variance is the same as the game's but the shape is not gaussian** (an even box has no tails).
- The replay is placed at the block of the first packet, and every place is relative to it, so the author can move the whole group.
- The seed of each entry is its index; the shared engine also mixes the id of the entry into it.

**Merging (D-PE15) — the rules, in the order they apply.**
1. The packets of one tick that are **identical in every value** are the draws of all of them in one emitter (`copies`). The count is never lowered.
2. The same packet in ticks that are all the **same distance apart** (1 to 200 ticks, the limit of the frequency) is **one continuous emitter**: it starts at the first, counts its frequency from there, and a key on its `enabled` track turns it off the tick after the last. Two packets are enough to make one.
3. A change in any value, in the number of copies of a tick, in the distance, or a tick that goes back **starts another emitter**. In doubt, no merge.
4. A tick with more particles than an entry holds (512) is split in several entries with the same keys.
- Checked as an invariant: the particles that the emitters give off (particles of a tick times the ticks) equal those of the packets kept.

**The limit (D-PE15).** A take keeps at most 1024 emitters (`PacketEmitterMerger.DEFAULT_LIMIT`). The packet that would need an emitter of its own past it is **refused and counted**, and the author is told: once by a message above the hotbar when it happens and once with an error notification when the take ends (`world_particles_full`). A packet that repeats one that is already kept still goes in. **A refused packet is not marked as taken, so the POV capture still records it near the player.** The playback budget of the shared engine is the one of PE1.

**Limits.**
- The gaussian is an even spread (see above); an offset over 64 / sqrt(3) blocks or a speed over 4 / sqrt(3) is held at the limit of the value.
- Entity-attributed packets are not told apart: a vanilla server particle (the sweep of a sword, a damage indicator) is recorded too unless the types list leaves it out.
- The area is the one chosen when the take starts; a take started with no overlay takes the whole reach of the server (32 blocks, 256 with the long distance flag, which is not kept).
- A co-op take does not record them (as ropes and effects).
- The label of the replay is written in the language of the moment of the take.
- **The panel of the group does not fold the emitters yet (PE8b).**

**Checked.** `compileClientJava` passes; `check_particle_emission.py` (now also the filter, the identical, looped, broken and different packets, the tick that goes back, the invariant of the particle total over 200 random ticks, the full take with its count and its single warning, and the writer: anchor, burst, spread, velocity, limits, entries over 512, continuous frequency and the seed) and the type, capability, capture, takes, rope, film project and keyframe economy checks pass; the 22 languages have the 6 new keys (parity of this change clean; the extra reports are the ones the repo already had). The hook, the replay writing and the tab are not exercised by a check. Not run in game.

**Pending in game.** Run `/particle minecraft:flame ~ ~1 ~ 0.5 0.5 0.5 0.1 20` during a take: a new replay with a Particle group whose emitter shows the same cloud; the same in a command block clock (every 5 ticks) is **one** continuous emitter that stops when the clock stops; `/particle ... 0 0.1 0 1 0` (colour or push by offset) goes as the game does; the types list with `heart` leaves the flame to the particles near you; a take with the option off records nothing; fish of a recorded rope are not doubled; the particles near you are not doubled for a recorded packet; the area of the Conditions tab leaves out a far command; the full take shows the message (try a function that makes more than 1024 different places).

## 24. PE8b implementation notes ✅ (compiled, not run in game)

**What landed.** `UIParticleGroupFormPanel` folds its list of emitters: from 12 emitters on, one header for each particle id (`particle (count)`, key `particle_group.fold`, the same text in the 22 languages as it only has data) and its emitters under it while it is open. Below 12 the list is as before. The group of the picked emitter is always opened when the list is built; a header click opens or closes its group.

**Limits.** Plain buttons, no scroll virtualisation: a group with hundreds of emitters of one particle still lists them all when open. Emitter numbers are the global order. Not run in game.

**Pending in game.** A group of 1000 packet emitters opens fast with headers; open and close a header; pick, add, copy and remove keep the right group open.

## 25. PE9 closure ✅

**Verification checklist (in game, nothing of the series was run except PE5 to PE6c by the user).**
1. Start the game and read the log for mixin errors first: `LivingEntityAccessor`, `LivingEntitySwirlsMixin`, `EntityStatusOriginMixin`, `EmitterCaptureMixin`, `EmitterParticleOriginMixin`.
2. Modifier: preset Potion, Smoke, Hearts in film; Form and Limb scope; editor preview; actor gate; colour layers and freeze; age gradient (drag a stop: the panel must not reset); `var.particle.age` rules.
3. Capture: a poisoned mob, a fed animal, a hit villager, a popped totem, a critical hit: each with its modifier, no doubled particles near the player.
4. Particle group: add, copy and remove emitters; preview; save and load; film playback after jumps; keyed tracks; a group in a body part; the fold of the panel with 12 or more emitters.
5. Packets: the checks of section 23, with and without a shader pack.
6. Shader packs (Iris and Sodium) with every item above.

**Follow-ups (not done).** Fishing to move onto the shared engine; raw track paths `emitters/e1/...` in the timeline; colour modifiers and render layers do not reach a Particle group; offsets and velocities of a group are in world axes; a gaussian shape for packet spreads; a virtualised list for hundreds of emitters of one particle; the in-game bugs the user saw in PE5 to PE6c (to be listed by the user).
