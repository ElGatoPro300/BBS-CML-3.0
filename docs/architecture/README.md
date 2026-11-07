# Architecture docs (BBS CML 3.0)

Agent / contributor reference for the greenfield rewrite. Always-on orientation: `.cursor/rules/PROJECT-STRUCTURE.mdc` (and `.agents/rules/project-structure.md`).

**Usage:** treat `PROJECT-STRUCTURE` as the feature map (grows over time); use the docs below for roadmap and structure. **Do not** invent deep-dives until the developer asks to document a landed subsystem.

## Planning & structure (current)

| Doc | Topic |
|-----|--------|
| [../plans/cml2-to-cml3-port-roadmap.md](../plans/cml2-to-cml3-port-roadmap.md) | **Live** 2.2→3.0 port checklist (parallel blocks, phases, exclusions) |
| [../plans/form-editor-dual-sidebar-plan.md](../plans/form-editor-dual-sidebar-plan.md) | Form editor dual-sidebar + clipboard + IK/Physics gates (**done**) |
| [../plans/form-editor-shell-refactor-plan.md](../plans/form-editor-shell-refactor-plan.md) | `UIFormEditor` orchestrator peels R1–R3 (**done**; R4 skipped) |
| [../plans/modifiers-implementation-phases.md](../plans/modifiers-implementation-phases.md) | Modifiers/variables implementation phases (subtasks + model power / API cost) |
| [../plans/modifiers-implementation-phases.es.md](../plans/modifiers-implementation-phases.es.md) | Same plan — **Spanish** copy |
| [bbs-3.0-bootstrap-plan.md](bbs-3.0-bootstrap-plan.md) | Phases A–D, dependency order, DoD, anti-patterns |
| [code-organization.md](code-organization.md) | Orchestrators, unified dock, processors, pass pipelines |
| [ui-shell-alignment-plan.md](ui-shell-alignment-plan.md) | Align post-`9d8dabc` dashboard/UI shell with 3.0 rules (Waves 0–8 landed) |
| [film-shell-alignment-plan.md](film-shell-alignment-plan.md) | Align `UIFilmPanel` orchestrator (F0–F6 + F7a–F7d done) |
| [film-replays-alignment-plan.md](film-replays-alignment-plan.md) | F7a replays waves R0–R5 (landed) |
| [film-clips-alignment-plan.md](film-clips-alignment-plan.md) | F7b clips timeline waves C0–C4 (landed) |
| [film-actor-alignment-plan.md](film-actor-alignment-plan.md) | F7c actor/onion waves A0–A5 (landed) |
| [iris-sodium-alignment-plan.md](iris-sodium-alignment-plan.md) | F7d Iris/Sodium + Phase D hygiene (D0–D5 Done; D6 skipped; D7 checklist closed) |
| [armor-heads-iris-port-blueprint.md](armor-heads-iris-port-blueprint.md) | Port of 2.2 armor fidelity (trim shells, trim glint), Iris armor hooks, head slot items and mob/player skulls, including model blocks and inventory; phases A0–A7; **A0–A7 implemented, awaiting in-game verification** |
| [procedural-poses-and-soft-armor-blueprint.md](procedural-poses-and-soft-armor-blueprint.md) | Procedural item-use arm poses (bow, crossbow, spear, spyglass, horn, brush, consume) for cubic/BOBJ rigs, transparent armor in soft forms (culled trim shells, masked glint, sorting by cube) and the "apply opacity to armor" toggles of the form and of each limb (animatable); **all phases implemented, awaiting in-game verification** |
| [draw-order-modifier-blueprint.md](draw-order-modifier-blueprint.md) | "Draw Order" modifier: manual, keyframeable bias of the sort order of soft parts per limb or armor anchor (offset in Local/View space and priority); built after `feature/modifiers-and-variables` is merged; phases D0–D4; **blueprint only** |
| [outline-geometry-modifier-blueprint.md](outline-geometry-modifier-blueprint.md) | "Outline (Geometry)" modifier: the outline built as world geometry (an inverted inflated box per cube, cached, two passes) next to the renamed "Outline (Visual)"; per-face colors, nesting in stack order, filters, glow through the glow of the repo; cubes and mobs first; phases OG0–OG10; **blueprint signed off; OG0 ✅ (read-only and spikes), OG1 ✅ (domain and type), OG2 ✅ (panel, descriptor, track subgroups), OG3 ✅ (cubic shell), OG4 ✅ (limb scope, nesting, side colors), OG4c ✅ (rainbow), OG5 ✅ (filters), OG5c ✅ (rainbow clock), OG5d ✅ (clock while exporting), OG6 ✅ (Visual outlines in layers), OG7 ✅ (mobs), OG7a ✅ (interface cleanup), OG7b ✅ (outline texture), OG7c ✅ (luminous), OG7d read-only part ✅ (effects on the shell, split into OG7d1–OG7d4); OG7d1 ✅ (the depth inside the mesh draw, the opacity of a limb); OG7d2 ✅ (luminous paint and glow), OG7d3 ✅ (glint), OG7d4 ✅ (color effects), OG7e ✅ (soft and No-shading forms), OG8 ✅ (glow); OG9 ✅ (research: BOBJ implement, flat forms limited, the rest to the Visual outline); OG9b ✅ (BOBJ outline), OG10 ✅ (closure); after the first test in game OG11 (omit-inner fix), OG12 (glint blend modes), OG13 (Faces under shader packs), OG14 (luminous after the pack composite) were added; OG11 to OG14 are done (not verified in game); OG15 ✅ (a flat luminous outline after the pack by a silhouette mask); planned: OG16 ✅ gradient mode data (not verified in game), OG17 ✅ the gradient shader (not verified in game), OG18 ✅ halo with the program of the outline (not verified in game) and OG19 the bloom of the shader pack by an emission patch with a list of pack adapters; in-game verification pending** |
| [outline-modifier-blueprint.md](outline-modifier-blueprint.md) | "Outline" modifier (scopes Form and Limb) replacing the six outline properties of model forms: per-limb masks, composition (masks add, last style per limb wins), and the migration of saved forms, model blocks and films (reference pattern for other properties); phases O0–O5; **O0 ✅ (findings), O1 ✅ (data and type), O2 ✅ (walk, renderer for form scope, panel), O3 ✅ (limb masks, cubic and BOBJ), O4 ✅ (migration, properties removed), O5 ✅ (closure); **all phases implemented, in-game verification pending; O6 (Variables rules on the Outline) O6-0 ✅, O6-1 ✅**** |
| [overlay-modifiers-blueprint.md](overlay-modifiers-blueprint.md) | "Overlay" category of film-only, always-additive modifiers: Transform Overlay (base transform of a form and its body parts) and Pose Overlay (per-bone tracks, "Tracks" scope label, "Pose base" node), usable with Variables, a target picker by modifier and the hidden-bones eye on pose tracks; phases OV0–OV7; **OV0 ✅ (read-only findings, section 9), OV1 ✅ (category and stack gate, section 10; in-game verification pending), OV2 ✅ (Transform Overlay, section 11; in-game verification pending), OV3 ✅ (Variables over it, verified per copy by a check, section 12), OV4 ✅ (target picker by modifier, section 13; in-game verification pending), OV5 ✅ (Pose Overlay, section 14; in-game verification pending), OV6 ✅ (eye of hidden bones, section 15), OV7 ✅ (closure, section 16); **all phases implemented, in-game verification pending** |
| [modifiers-rule-time-blueprint.md](modifiers-rule-time-blueprint.md) | Universal `time` target for Variables rules: the tick a modifier reads its own tracks at (Pose / Transform Overlay, Shake, ...), so copies can play a keyed pose track from their birth, loop, start late or slow down; phases TM0–TM5; **all phases implemented (TM0 ✅ domain and strings, TM1 ✅ the walks, TM2 ✅ picker and catalog, TM3 ✅ Trail semantics, TM4 ✅ animation states, TM5 ✅ guide); in-game verification pending** |
| [trail-freeze-position-blueprint.md](trail-freeze-position-blueprint.md) | Trail Freeze mode **Position only**: a copy stays where it was generated while the pose, procedural animation, IK and physics of the form keep running (`freeze_mode`, `TrailInstance#poseTime`, the three adapters); phases FP0–FP4; **all phases implemented (FP0 ✅ domain, FP1 ✅ film, FP2 ✅ live and preview, FP3 ✅ panel, FP4 ✅ guide); in-game verification pending** |
| [bobj-soft-transparency-blueprint.md](bobj-soft-transparency-blueprint.md) | Soft transparency for BOBJ (emoticon) models: one queue entry per form with back/front inner order, and per-bone transparency as a per-vertex alpha from the bone weights; phases B0–B4; **all phases B0–B4 implemented; in-game verification pending** |
| [array-modifier-blueprint.md](array-modifier-blueprint.md) | Blender-style **Array modifier** sharing the Trail copy machinery (shared generator layers, relative / constant / object offset, fixed count and fit length, delay of pose or position, replay and member picker, Limbs scope, configurable copy cap); phases AR0–AR9; **design signed off; AR0 ✅ (planner interface), AR1 ✅ (adapters on generators), AR2 ✅ (domain), AR3 ✅ (film), AR4 ✅ (live and preview), AR5 ✅ (panel, strings, registration), AR6 ✅ (object offset by replay), AR7 ✅ (Members), AR8 ✅ (Limbs scope), AR9 ✅ (rename, guide); all phases implemented, in-game verification pending** |
| [how-to-soft-transparency.md](how-to-soft-transparency.md) | How to make a form renderer use the soft and No shading queues, the model path, settings, and how to add a shader pack to the shadow dither |
| [soft-transparency-iris-improvements-blueprint.md](soft-transparency-iris-improvements-blueprint.md) | Port of 2.2 soft transparency (post-deferred queue, sorting, per-bone soft, shadow dither) to 3.0; fixes soft Trail copies hiding opaque forms; phases S0–S7; **S0 ✅ (domain, settings), S1 ✅ (queue, flush), S2 ✅ (soft ModelForm), S3 ✅ (soft bones), S4a ✅ (billboard, extruded), S4b ✅ (block, item), S4c ✅ (structure), S5 ✅ (colour effects), S5b ✅ (no shading), S6 ✅ (shadow dither), S7 ✅ (closure); all phases implemented, in-game verification pending** |
| [replay-panels-merge-blueprint.md](replay-panels-merge-blueprint.md) | Opt-in setting (default off) that merges the film editor's Actors and Properties panels into one (list on top, properties below), restoring the previous placement when unmerged; phases M0–M5 with difficulty per phase; **blueprint only** |
| [shell-hygiene-plan.md](shell-hygiene-plan.md) | **Closed:** dock unify + gizmo peels (5 commits; see `shared-dock.md`) |
| [particle-modifiers-blueprint.md](particle-modifiers-blueprint.md) | Modifiers on the Particle form: Step (held list), colour on the CPU, mask by particle centre, glow, glint, picker gate, blend restored from 2.2; phases P0–P9 (P5b added); **all phases implemented and compiled, in-game verification pending (checklist in section 19)** |
| [bbs-3.0-modifiers-and-variables.md](bbs-3.0-modifiers-and-variables.md) | Future Modifiers and Variables timelines |
| [variables-timeline-blueprint.md](variables-timeline-blueprint.md) | Film / replay / animation-state **Variables timeline** (`bbs.local.*` / `bbs.global.*` float tracks, formulas, dock panel, state editor); phases VT0–VT8 (+ VT1b, VT3f); **signed off; amended for float+int and modifier field expressions; VT0 ✅, VT1 ✅, VT1b ✅, VT2 ✅, VT3f ✅, VT3 ✅, VT4 ✅, VT5 ✅, VT4b ✅, VT6 ✅, VT7 ✅, VT8 ✅ (series closed; in-game checklist pending)** |
| [how-to-modifier.md](how-to-modifier.md) | Prototype checklist: add a modifier type (feasibility, API layers, QA) |
| [how-to-modifier-replay-properties.md](how-to-modifier-replay-properties.md) | Operator guide: Replay / Properties scope (bindings, pickers, companions) |
| [how-to-modifier-clip-overlay.md](how-to-modifier-clip-overlay.md) | Operator / author guide: Clip modifiers workspace + `CLIP` scope (**Landed** C0–C5) |
| [how-to-modifier-shake-phase.md](how-to-modifier-shake-phase.md) | Operator guide: Shake **Phase** (Form / Limb / Replay extras) |
| [how-to-modifier-array.md](how-to-modifier-array.md) | Operator guide for the Array modifier: the step (relative, constant, object offset), fit type, delay, scope, worked examples and limits |
| [how-to-modifier-trail-variables.md](how-to-modifier-trail-variables.md) | Operator / author guide: Trail, Variables, rules, exposed variables and the "?" catalog |
| [how-to-variables-timeline.md](how-to-variables-timeline.md) | Operator guide: Variables timeline (`bbs.local.*` / `bbs.global.*`), the Variables panel, field expressions in trackpads, rules and camera Math, examples |
| [how-to-modifier-limb-scope.md](how-to-modifier-limb-scope.md) | Operator guide: Limb scope (form-tree selector, target ids, playback order) |
| [how-to-agy-terminal-phases.md](how-to-agy-terminal-phases.md) | Terminal-primary `agy` / Gemini for one low-reasoning plan phase (rest Cursor Auto) |
| [modifiers-core-blueprint.md](modifiers-core-blueprint.md) | Core skeleton: packages, classes, persistence, M1–M6 PR slices |
| [modifiers-replay-properties-scope-blueprint.md](modifiers-replay-properties-scope-blueprint.md) | Replay/Properties scope design + R0–R6 landing checklist |
| [modifiers-clip-workspace-blueprint.md](modifiers-clip-workspace-blueprint.md) | Clip modifiers workspace + `CLIP` scope; **C0–C5** landed |
| [modifiers-replay-overlay-factory-contract.md](modifiers-replay-overlay-factory-contract.md) | `IKeyframeFactory` overlay channels for Replay (future factories) |
| [modifiers-replay-add-binding-pick-plan.md](modifiers-replay-add-binding-pick-plan.md) | Film Add-binding overlay wizard + dock restore (P1–P4) |
| [modifiers-shake-phase-blueprint.md](modifiers-shake-phase-blueprint.md) | Shake **Phase** design; **Ph0–Ph5 landed** |
| [modifiers-replay-multitrack-binding-ui-fix.md](modifiers-replay-multitrack-binding-ui-fix.md) | Replay + multi-track binding side panel / weight keys; phases A–F |
| [modifiers-sequential-composition-blueprint.md](modifiers-sequential-composition-blueprint.md) | Blender-style sequential compose (order-dependent DATA); plan **4l** |
| [modifiers-limb-form-tree-selector-blueprint.md](modifiers-limb-form-tree-selector-blueprint.md) | Limb scope: form-tree selector, unified target paths, ancestor playback, golden-angle removal; **Done, Ph0–Ph5 ✅** |
| [modifiers-nested-body-part-tracks-blueprint.md](modifiers-nested-body-part-tracks-blueprint.md) | Body-part modifier tracks on the film/state timeline (groups by host, drag rules, promotion with retargeting, nested Replay scope); **complete: Ph0–Ph6, Ph2b, Ph4b, Ph6b ✅ (in-game check pending)** |
| [modifiers-order-anchors-blueprint.md](modifiers-order-anchors-blueprint.md) | Interleaved form / film evaluation order via anchors (`runsBefore`), explicit owner moves, timeline undo / redo; **signed off; O0 ✅ (timeline undo), O1 ✅ (anchor values + merge), O2 ✅ (playback uses merge), O3 ✅ (timeline list + drag), O4 ✅ (explicit owner moves), O5 ✅ (docs); all phases landed** |
| [modifiers-body-part-add-as-film-blueprint.md](modifiers-body-part-add-as-film-blueprint.md) | *Add to a body part…* creates a film modifier targeting that body part (amends D2); *Move to film/state* for old nested tracks; **signed off; B0 ✅ (creation as film modifier), B1 ✅ (move into body-part form), B2 ✅ (nested to film), B3 ✅ (docs); all phases landed** |
| [modifiers-multi-extras-params-blueprint.md](modifiers-multi-extras-params-blueprint.md) | Several parameters with per-target tracks per modifier type (namespace = param id, `phase/` unchanged); **signed off; E0 ✅ (path layer), E1 ✅ (type API + builder), E2 ✅ (operations), E3 ✅ (cleanup); all phases landed** |
| [modifier-effects-architecture-blueprint.md](modifier-effects-architecture-blueprint.md) | Refactor so each modifier takes part through capabilities (pose, channel, per-copy draw state) instead of the consumers knowing every type; phases X0–X4; **signed off, X0 ✅ (contracts), X1 ✅ (capabilities), X2 ✅ (copy renderer), X3 ✅ (copy modifiers), X4 ✅ (cleanup, docs)** |
| [modifiers-instances-variables-trail-blueprint.md](modifiers-instances-variables-trail-blueprint.md) | Instance context (generators), exposed variables, Variables modifier (rules, expressions, published variables) and Trail; phases F0–D0; **signed off; F0 ✅ (formula engine), I0 ✅ (instance context), I1 ✅ (override layer), I2 ✅ (? catalog), V0 ✅ (Variables modifier), V1 ✅ (rules), V2 ✅ (live values), T0 ✅ (Trail domain), T1 ✅ (film render), T1b ✅ (live, editor, anchors), T1c ✅ (baked IK / physics), T2 ✅ (Trail modifier), T3 ✅ (nested Trails), V3 ✅ (set overrides), D0 ✅ (docs; all phases landed), T4a ✅ (Trail axis), T4b ✅ (path sources), T4c ✅ (panel, docs), T5a ✅ (transition factor), T5b ✅ (curves), T5c ✅ (enabled fade), L0 ✅ (limb deltas, formulas), L1 ✅ (render), L2 ✅ (picker, catalog), M0 ✅ (minimum travel, domain), M1 ✅ (path sources), M2 ✅, M3 ✅ (curves, panel)** |
| [modifiers-keyed-component-mask-blueprint.md](modifiers-keyed-component-mask-blueprint.md) | Keyed mask + dual scope weights + multi-track common chrome; **signed off** |
| [modifiers-track-fold-unify-blueprint.md](modifiers-track-fold-unify-blueprint.md) | Fold = package UI; always multi-track / `expanded/` bank |
| [bone-remap-pose-keyframes.md](bone-remap-pose-keyframes.md) | Bone/limb rename remap for pose keyframes |
| [master_color_masks_plan.md](master_color_masks_plan.md) | Color Masks / Color Transforms redesign (Paint, Glow, grade) |
| [enchant-glint-modifier-blueprint.md](enchant-glint-modifier-blueprint.md) | "Enchant Glint" modifier (scopes Form and Limb): the enchantment glint over models (own program with a mask by the skin alpha, form mapping, glow in the dark, blend, image), and over Block, Item, Structure, Billboard, Extruded, Framebuffer, Mob and Label through the glint program of the game (any shader pack replaces it by its own); equipment of a model, stacking without a cap, wall or tick clock; also raises the colour limits with the setting `color_effect_limit`; phases G0-G12; **all phases implemented, in-game verification pending** |
| [step-interpolation-modifier-blueprint.md](step-interpolation-modifier-blueprint.md) | "Step Interpolation" modifier (Timing; scopes Form, Limb and Clip): the motion of a form on steps (stop-motion), applied to a union of groups (Movement, Pose, Properties), bindings and bones; keyed resample for films, clips and the preview clock, and live hold for a transformed player, IK, physics and mobs; stack order as in Blender; phases S0-S10; **S0 ✅ (research, section 10), S1 ✅ (domain, section 11), S2 ✅ (panel, section 12), S3a ✅ (stack order, section 13), S3b ✅ (film resample, section 14), S4 ✅ (Limb scope, section 15), S5 ✅ (clips, section 16); S5b ✅ (shape key components of a form property in a film; the clip side was dropped, sections 17 to 19), S6 ✅ (live hold, section 20), S7 ✅ (physics, section 21), S8 ✅ (mobs, section 22), S9 ✅ (form editor, section 23), S10 ✅ (closure, section 24); **all phases implemented, in-game verification pending**** |
| [color-modifiers-blueprint.md](color-modifiers-blueprint.md) | The six colour modifiers (Grade, Tint, Paint, Glow, Alpha, Mask): decisions, layers and phases C0 to C10 |
| [cml2-to-cml3-feature-gap-study.md](cml2-to-cml3-feature-gap-study.md) | **Historical** gap catalog (superseded by the port roadmap for tracking) |
| [subagent-agy.md](subagent-agy.md) | Opt-in Cursor + Antigravity CLI (`agy`) subagents; break-even / digest thrift; **CLI eco** for premium tiers; headless `permissions.allow` notes |

## Feature deep-dives

| Doc | Topic |
|-----|--------|
| [dashboard-shell.md](dashboard-shell.md) | Dashboard menu, overlays, listing chrome, trail routing |
| [home-selection.md](home-selection.md) | Home selection orchestrator + `panels.selection.*` |
| [asset-browser.md](asset-browser.md) | Open Asset overlay + `openasset.*` |
| [shared-dock.md](shared-dock.md) | `EditorLayoutNode` + `FilmDockLayout` / applier |
| [film-shell.md](film-shell.md) | Film editor orchestrator + F0–F6 + F7a–F7d / Phase D hygiene D0–D7 |
| [form-shell.md](form-shell.md) | Form palette editor orchestrator + dual-sidebar + R1–R3 peels |
| [ui-creator.md](ui-creator.md) | UI Creator & Inspector subsystem (modes, canvas, 2D gizmo, export/import) |

## Functional specs (live in BBS CML 2.2)

Until 3.0 reimplements and documents these locally, use the 2.2 repository as specification only (not a code clipboard):

- [ADDONS.md](https://github.com/ElGatoPro300/BBS-CML-EDITION/blob/master/docs/ADDONS.md)
- [FILM_FRAME_TIMELINE.md](https://github.com/ElGatoPro300/BBS-CML-EDITION/blob/master/docs/FILM_FRAME_TIMELINE.md)
- [actor-mode.md](https://github.com/ElGatoPro300/BBS-CML-EDITION/blob/master/docs/architecture/actor-mode.md)
- Broader map: [PROJECT-STRUCTURE.mdc](https://github.com/ElGatoPro300/BBS-CML-EDITION/blob/master/.cursor/rules/PROJECT-STRUCTURE.mdc) / `docs/architecture/` in 2.2

## Other

- `AGENTS.md`, `CONTRIBUTING.md`
- Structural benchmark: [BBS FS](https://github.com/Wemppy4/bbs-fs)

- [color-mask-replay-space-blueprint.md](color-mask-replay-space-blueprint.md) — the REPLAY space of the Color Mask volume (follows a replay of the film)

- [mob-limb-scope-blueprint.md](mob-limb-scope-blueprint.md) — the Limb scope for mob forms (bones of a mob as targets of the modifiers)
