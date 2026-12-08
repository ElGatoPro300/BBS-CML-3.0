# CML 2 preset conversion — blueprint

> **Status:** **Plan signed off in conversation (2026-12-05). All phases (F1 to F4) implemented (✅ in section 4); the in-game check is pending.** One phase per request. Read from the code of 2.2 (`BBS-CML-EDITION`) and of 3.0; **no real 2.2 preset was available**.

## 1. Problem

The converter of the dashboard only converts films. Presets of 2.2 are in the same folders 3.0 reads (`config/bbs/settings/presets/...`, `assets/models/<model>/poses.json`), but their content keeps the 2.2 format.

## 2. Decisions

| # | Decision |
|---|---|
| D-P1 | Presets are converted from the converter window, **one by one or several**, and so are films: nothing forces converting everything. Presets belong to the installation, not to a film. |
| D-P2 | Every converted file keeps a backup. |
| D-P3 | The unify-rotations option applies to presets too; the window has to say that a preset used on a converted film wants the same choice. |
| D-P4 | A preset that cannot be told apart is **ambiguous** and not ticked. |
| D-P5 | Editor layouts, clip layouts and shape graphs are not ported. |

## 3. Findings

- A pose bone of 2.2 may store `color` as a map; 3.0 reads a number and gets white. It also stores paint, glow and texture blend, which 3.0 keeps in modifiers: they are dropped and reported.
- Keyframe presets name pose bone tracks `pose:<bone>`; 3.0 names them `pose.bones.<bone>`.
- Paint and glow tracks need the form they are on to be combined: dropped from keyframe presets and reported.
- The film converter had the same `color` gap: fixed in F2 (`PoseTransformMigrator`, used by forms, replay tracks and presets). **Films converted before that keep white bones**; they have to be converted again from their backup.
- Shape key presets have the same format in 2.2 and 3.0: nothing to convert.
- Texture presets (a link, a multilink or a filtered link) have the same format: nothing to convert.
- Gun presets have the same keys; their forms are converted, and the model block keys 3.0 does not read are reported.
- Particle layouts are editor layouts (2.2 names the tabs of a stack `tabs` and `active_tab`, 3.0 `ids` and `active`): left out by D-P5.

## 4. Phases

| Phase | Scope | Done when |
|---|---|---|
| **F1** ✅ | `PresetDetector`, `PosePresetMigrator`, `KeyframePresetMigrator` (pure domain, `film/converter/domain/presets`), not used by the window yet. | A plain Java check; the build passes. |
| **F2** ✅ | Clips (camera, screen and actions), body parts, animation states; shape keys need nothing; the pose color in films. | A plain Java check; the build passes. |
| **F3** ✅ | Guns converted; textures need nothing; particle layouts left out. | A plain Java check; the build passes. |
| **F4** ✅ | The list with ticks in the window, file reading and backups, strings in the 22 languages. | A 2.2 preset is converted and used in game. |

## 5. In-game check

- The window lists films by world and presets by type; unversioned presets start unticked.
- Converting one preset leaves the other files untouched, and its original is in `settings/_cml2_preset_backups`.
- A converted pose and keyframe preset works on a converted film (colors, bone tracks); the pose lists refresh without restarting.
- Films still convert as before, from the welcome screen too.
