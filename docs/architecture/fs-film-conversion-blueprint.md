# BBS FS film conversion — blueprint

> **Status:** **Signed off and written (2026-12-25), every phase from FS1 to FS6. Not yet checked in game, nor with real films that have anchors, loops, materials or IK.** One commit per phase, in the order FS1, FS2, FS6, FS3, FS4, FS5. Read from the code of BBS FS 2.7 (`1.21.1`) and of 3.0. FS is a reference for the data format only: nothing is copied from it.

## 1. Problem

The converter only accepts CML 2 films. `FilmDetector` recognises an FS film and rejects it as `INVALID`, so it is counted and never listed.

Goal: an FS film converted to 3.0 looks the same or nearly the same, and whatever is lost is named in its report. Presets, BBS 2 films and copying models, textures or sounds are out of scope.

## 2. Findings

### 2.1 Two kinds of FS films

| Film | How it is told apart | Today |
|---|---|---|
| New: track list and/or stable ids | `bbs_version`, `properties.tracks`, or 8-digit hexadecimal ids | Rejected. **This plan** |
| Old: map of tracks, positions as ids | None of those marks | `AMBIGUOUS`, which already converts as CML 2; one with a `placement` is now FS too |

An old FS film cannot be told apart from an old CML film by its data, and does not need to be: they share the format.

### 2.2 The sample films

The 33 films in the `run` folder of the FS checkout were decoded:

- **Only one, `test.dat`, is a new FS film.** It has 1 replay, 1 nested part, 1 idle clip, and 2 property and 21 bone tracks. It has no anchors, loops, `motion_shift`, materials, IK or filled hotbar.
- The other 32 have no version. Several carry CML 2 fields (`screen`, `totalTimeWorked`), others older ones (`voice_lines`).

So most of the format below is known from code and **has no real film to check it with**.

### 2.3 What differs

| FS | 3.0 | Conversion | Loss |
|---|---|---|---|
| `properties.tracks[]` (`kind`, `form`, `subject`, `prop`, `channel`) | Map of key to channel | Rebuild the key; bone tracks are `pose.bones.<bone>` in both | None |
| Stable ids in replays and parts | Position in the list | Resolve to positions in track paths, anchors, attachments, `selector`, `group`, `axes_preview_bone` | None; a missing target becomes "no target" and is reported |
| Anchor `inheritPosition/Rotation/Scale` | `translate`, `scale` | Position only → `translate`; position and rotation → `scale`; all → neither | Other combinations: approximated and reported |
| Anchor `transform` | `offset` matrix | `AnchorMigrator` already does it | Blending between keyframes may differ |
| Part `inheritPosition/Rotation/Scale` | Nothing | See question Q2 | Reported when one is off |
| `item_slot_0..8` + `selected_slot` | `item_main_hand` + `selected_slot` | Walk the ticks and write what the hand held | Items never selected |
| `swimming`, `riding`, `flying`, `gliding`, `leaning`, `roll` | Tracks of the player animation: `action_*`, `player_pose`, `player_lean`, `player_flight_ticks` | Only when the replay uses one of them; the swipe clips then become `action_attack` | Nothing known |
| `materials.<m>` (`smoothness`, `metallic`, `sss`, `pixel_emission`, `relief`, `culling`), `material_textures` | `MaterialModifier`; the texture is `materials.<key>.texture` | One modifier per material, tracks included; the three `culling` modes are the same | None expected |
| Material `color`, `color_overlay`, `lighting`, `visible` | None: no modifier of 3.0 reaches only one material with them | Report | The change itself |
| Form and bone overlay colors | `ColorPaintModifier`, limited to the limb for a bone | Only when its alpha is not 0, or with tracks | The bones of the `pose_overlay` layers |
| `render_layer`, `render_last`, `additive_color` | None: 3.0 has no draw order modifier yet | Report | The change itself |
| `placement` of subtitle, image and video | `layout` / `uniform` | Half of every offset and scale. An image needs the size of its file (`ImageSizes`); a subtitle font goes by the name of its file, with `fontSize` in the scale | A video is taken as 1920×1080; the transform an image fades from; a subtitle with two scales |
| `loops` in a channel | Nothing | Every pass gets its keyframes. Where a pass jumps to the next one there are two, 0.001 ticks apart | The loop as something to edit |
| `motion_shift` in a keyframe | Nothing | One keyframe per tick in its segment, and in the splines next to it | Editability; between two anchors the shift itself, which is reported |
| `step_tick` interpolation | Nothing (`InterpolationMigration` would turn it into linear) | Bake to constant keyframes | Editability |
| IK, pole and physics targets, IK/physics/wind controls, bone constraints | Same `FormBone` fields. Tracks: `ik`, `physics`, `wind`, `constraints` | Rename the key; the limits of every bone go into one track (sampled when their ticks differ) | The tracks that change the target bone: 3.0 has none |
| `release_use_item` clip, `cem_*`, `markers`, `mob_recording_radius`, `shadow_follow` | Nothing | Report | Yes |

## 3. Design

The FS step only turns FS data into 3.0 data. Reading, backups, atomic writing, the report, the queue and the window stay as they are.

```
FilmConversionIO → FilmDetector.detect
   LEGACY / AMBIGUOUS → Film2To3Converter   (unchanged)
   FS                 → FsFilmConverter
```

The FS converter does **not** end in `Film2To3Converter`: that one maps CML 2 meanings (lighting, paint, glow) that FS does not share. Only the pieces that mean the same are reused: `AnchorMigrator`, `InterpolationMigration`, `MigrationContext`.

New package `film/converter/domain/fs`, pure Java over `MapType`:

| Class | Role |
|---|---|
| `FsFilmConverter` | Orchestrator: `MapType convert(MapType film, MigrationContext context)`; never changes its input |
| `FsReferences` | Built once per film: replay id → position, and part path → position path per replay |
| `FsTrackReader`, `FsTrack` | The tracks of a replay or of an animation state, from the list or from the older map of keys |
| `FsTrackFlattener` | Those tracks → map of keys |
| `FsReplayMigrator` | One replay: its fields, channels, tracks, form and action clips |
| `FsReplayGroups` | Folder paths → group replays |
| `FsFields` | Removes the fields without a target, reporting only the ones that were changed |
| `FsAnchorMigrator` | Target and inheritance, then `AnchorMigrator` |
| `FsHotbarMigrator` | Nine slots → main hand |
| `FsFormMigrator` | Form and part fields, recursively |
| `FsMaterials`, `FsOverlayColors`, `FsModifiers` | Materials and overlay colors → modifiers with their tracks |
| `FsFormTypes`, `FsConstraintMerger`, `FsPlacement` | The fields of one type of form; the limits of the bones in one track; the units of the clips on the screen |
| `FsOverlayClipMigrator` | Subtitle, image and video placement |
| `FsLoops`, `FsLoopKey` | Loops → the keyframes of every pass, with the neighbours a spline looks at |
| `FsMotion`, `FsKeyframeBaker` | `motion_shift`, `step_tick` and the ends of loops → keyframes per tick |

Changed: `FilmDetector` (new `Kind.FS`), `FilmConversionIO` (picks the converter, separate `_fs_backups` folder, `REVISION`), `WorldFilmScanner` and its `ScanResult` (FS list), `UICml2ConversionList` and `UICml2MigrationOverlay` (FS rows and texts), localization in the 22 languages. That is more than 5 files, so phases are kept separate.

Rules:

- Nothing is dropped silently: every field without a target gives a `MigrationIssue` with its path.
- A film with a `bbs_version` newer than the known one (2) is listed but not ticked, and reported.
- `bbs_format` is BBS 2 and stays `INVALID`.

## 4. Phases

| Phase | Scope | Done when |
|---|---|---|
| ✅ **FS1** | `Kind.FS`, `FsReferences`, `FsTrackFlattener`, `FsFilmConverter` with everything not yet mapped reported. Not used by the window. | `test.dat` converts with its 23 tracks and its part; a hand-made film covers reordered replays, nested parts and missing ids |
| ✅ **FS2** | `FsAnchorMigrator`, camera `selector` and `group`, `FsHotbarMigrator`, entity channels | Hand-made film: every reference lands on the same replay, part and bone |
| ✅ **FS3** | `FsOverlayClipMigrator`, `FsFormMigrator`, IK and physics tracks | Each "to confirm" row of 2.3 on those subjects is settled in this document |
| ✅ **FS4** | `FsMaterials`, `FsOverlayColors`: materials and overlay colors | A converted film shows its materials with and without shaders |
| ✅ **FS5** | `FsKeyframeBaker`, as decided in Q1 | Sampled values match FS at every tick within a set tolerance, loop seams included |
| ✅ **FS6** | Scanner, window, backups, 22 languages | An FS film is converted from the window and opened in game |

FS1 and FS2 already give a usable conversion of an ordinary film, but it can only be reached from the game after FS6. FS6 can be moved up after FS2 to test real films earlier (Q4).

Checks: one plain Java fixture, `tools/check_fs_conversion.py`, kept because a silent break would damage saved films. `./gradlew compileClientJava` after each phase. The in-game check is the developer's, or run on request.

## 5. Risks

- **Few real films.** Mitigation: hand-made fixtures, and the films asked for in Q5.
- **Baking size.** `MigrationContext` stops a film at 300,000 samples; long loops on many bones could reach it, and the film would then fail to convert.
- **Rotation sampling.** `LegacyValueTimeline` mixes components one by one, which is wrong for quaternions (`q`): poses need their own mixing.
- **FS keeps changing.** The report writes the `bbs_version` it read.

## 6. Questions

Answered on 2026-12-25: every recommendation was accepted. No film was supplied for Q5 yet, so the fixtures are hand-made.

| # | Question | Recommendation |
|---|---|---|
| Q1 | Loops and `motion_shift`: bake them, or add them to 3.0 as features? | Copy the loop's keyframes for each pass and bake `motion_shift` per tick. Native support is a feature of its own |
| Q2 | A part that does not inherit rotation or scale from its bone: report it, or add the option to 3.0? | Report it in this plan |
| Q3 | One converter window for CML 2 and FS, or two? | One, with an FS section and a more general title |
| Q4 | Do FS6 right after FS2? | Yes: real films show what is missing sooner |
| Q5 | Can you save 2 or 3 films in FS 2.7? | Needed for FS2 to FS5: anchors and nested parts; loops, `motion_shift` and materials; IK, physics and a filled hotbar |
