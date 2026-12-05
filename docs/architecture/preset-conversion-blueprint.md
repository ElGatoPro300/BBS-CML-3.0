# CML 2 preset conversion — blueprint

> **Status:** **Plan signed off in conversation (2026-12-05). F1 implemented (✅ in section 4); F2 to F4 pending.** One phase per request. Read from the code of 2.2 (`BBS-CML-EDITION`) and of 3.0; **no real 2.2 preset was available**.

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
- **Open:** the film converter does not convert the `color` of pose bones either (`FormMigrator`, pose tracks). Not part of this series.

## 4. Phases

| Phase | Scope | Done when |
|---|---|---|
| **F1** ✅ | `PresetDetector`, `PosePresetMigrator`, `KeyframePresetMigrator` (pure domain, `film/converter/domain/presets`), not used by the window yet. | A plain Java check; the build passes. |
| **F2** | Clips, body parts, animation states, shape keys. | — |
| **F3** | Textures, guns, particles: check what needs converting. | — |
| **F4** | The list with ticks in the window, file reading and backups, strings in the 22 languages. | A 2.2 preset is converted and used in game. |
