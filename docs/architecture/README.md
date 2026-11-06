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
| [bobj-soft-transparency-blueprint.md](bobj-soft-transparency-blueprint.md) | Soft transparency for BOBJ (emoticon) models: one queue entry per form with back/front inner order, and per-bone transparency as a per-vertex alpha from the bone weights; phases B0–B4; **all phases B0–B4 implemented; in-game verification pending** |
| [how-to-soft-transparency.md](how-to-soft-transparency.md) | How to make a form renderer use the soft and No shading queues, the model path, settings, and how to add a shader pack to the shadow dither |
| [soft-transparency-iris-improvements-blueprint.md](soft-transparency-iris-improvements-blueprint.md) | Port of 2.2 soft transparency (post-deferred queue, sorting, per-bone soft, shadow dither) to 3.0; fixes soft Trail copies hiding opaque forms; phases S0–S7; **S0 ✅ (domain, settings), S1 ✅ (queue, flush), S2 ✅ (soft ModelForm), S3 ✅ (soft bones), S4a ✅ (billboard, extruded), S4b ✅ (block, item), S4c ✅ (structure), S5 ✅ (colour effects), S5b ✅ (no shading), S6 ✅ (shadow dither), S7 ✅ (closure); all phases implemented, in-game verification pending** |
| [replay-panels-merge-blueprint.md](replay-panels-merge-blueprint.md) | Opt-in setting (default off) that merges the film editor's Actors and Properties panels into one (list on top, properties below), restoring the previous placement when unmerged; phases M0–M5 with difficulty per phase; **blueprint only** |
| [shell-hygiene-plan.md](shell-hygiene-plan.md) | **Closed:** dock unify + gizmo peels (5 commits; see `shared-dock.md`) |
| [bbs-3.0-modifiers-and-variables.md](bbs-3.0-modifiers-and-variables.md) | Future Modifiers and Variables timelines |
| [how-to-modifier.md](how-to-modifier.md) | Prototype checklist: add a modifier type (feasibility, API layers, QA) |
| [modifiers-core-blueprint.md](modifiers-core-blueprint.md) | Core skeleton: packages, classes, persistence, M1–M6 PR slices |
| [bone-remap-pose-keyframes.md](bone-remap-pose-keyframes.md) | Bone/limb rename remap for pose keyframes |
| [master_color_masks_plan.md](master_color_masks_plan.md) | Color Masks / Color Transforms redesign (Paint, Glow, grade) |
| [cml2-to-cml3-feature-gap-study.md](cml2-to-cml3-feature-gap-study.md) | **Historical** gap catalog (superseded by the port roadmap for tracking) |
| [subagent-agy.md](subagent-agy.md) | Opt-in Cursor + Antigravity CLI (`agy`) subagents (research / narrow workers) |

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
