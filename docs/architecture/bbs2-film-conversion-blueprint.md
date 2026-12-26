# BBS 2 film conversion — blueprint

> **Status:** **Implemented (B1–B6), then reviewed against the code of BBS 2 (2026-12-25).** Not tried in game nor with a real film. Read from the code of BBS 2 (mod version 2.6, Minecraft 1.20.4, film format 3) and of 3.0. BBS 2 is a reference for the data format only: nothing is copied from it. Sister document: [fs-film-conversion-blueprint.md](fs-film-conversion-blueprint.md).

## 1. Problem

`FilmDetector` recognises a BBS 2 film and rejects it as `INVALID`, so the converter window never lists it.

Goal: a BBS 2 film converted to 3.0 looks the same or nearly the same, and whatever is lost is named in its report. Presets, and copying models, textures or sounds, are out of scope.

## 2. Findings

### 2.1 How a BBS 2 film is told apart

`bbs_format` (1 to 3), or a replay with `props`, `animation` or `layers`, or a `movement` clip. A film without `bbs_format` that has none of those marks is an FS or CML 2 film that BBS 2 would migrate when opening it: it keeps its present path.

**There is no BBS 2 film to test with.** The checkout has none, so everything here is known from code only.

### 2.2 What is different about the format

1. **A track lives inside its value.** An animated field is `{"$anim": {"v": value, "track": channel}}`; a static one is just the value. This happens in replay fields, camera clips and envelopes.
2. **`props`** holds the entity channels, and a property that is not animated is kept as a plain value.
3. **`animation`** holds the form tracks as a map of paths: `pose/<bone>`, `material_textures/<m>`, `ik_targets/<bone>`.
4. **`layers`** is a stack of extra tracks over `animation`, only for transforms and bones. Each has a weight (which can be animated), mute, and an additive or override mode.
5. **`sections`** are the loops. They name their channels and can **accumulate**: each pass starts where the last one ended. FS loops never do.

### 2.3 What differs

| BBS 2 | 3.0 | Conversion | Loss |
|---|---|---|---|
| `props.*` | `keyframes.*` | Same names; a static value becomes one keyframe. `yaw` is copied from `headYaw` | `living_vehicle`, `vehicle_body_yaw` |
| `swimming`, `riding`, `flying`, `fall_flying`, `roll` | Tracks of the player animation | As in FS (`gliding` there is `fall_flying` here) | Nothing known |
| `animation` paths | `properties` keys | `pose/<bone>` → `pose.bones.<bone>`; `material_textures/<m>` → `materials.<key>.texture` | None |
| Pose as a tree of bones | One pose with its bones | Gather them; the value under a track is the static one | None |
| Bone transform `t`, `s`, `r` | The same fields | None needed | See rotations in 5 |
| Additive layers | `transform_overlay` and `pose_overlay.bones.<bone>` tracks, which add in the same way | One overlay when a single one adds with a constant weight; otherwise baked together | Editability when baked |
| Override layer | Nothing | Baked with the track under it (Q1) | Editability |
| Muted layer | Nothing | Drop and report | The layer |
| `anchor` of the replay | `anchor` of its form, and its track | Move it; `translate` and `scale` mean the same; `transform` → `offset` with `AnchorMigrator` | Blending of the offsets between keyframes |
| `sections` without accumulation | Nothing | `Bbs2Sections`: copies of the keyframes. A curve that would see the copies (hermite, auto, cubic, B-spline) is written value by value, also the ones just before and after the section | The loop as something to edit |
| `sections` with accumulation | Nothing | The same, adding on each pass the difference between the last and the first value | The same. Two sections over each other are reported (`sections.overlap`) |
| `motion_shift` | Nothing | `FsKeyframeBaker`. A keyframe with the old `virtualEnabled` is converted first | Editability |
| Interpolations | All of them exist in 3.0 | None needed | `auto` and `auto_clamped` to be compared by value |
| `enabled_start`, `enabled_end`, `camera_clips` | Only `enabled` | A `visible` track on the form and the action clips cut to it (Q3) | With `looping` the range repeats too, reported (`visibility.looping`) |
| `relative_coordinates` of the film | Nothing | Added to replay positions, camera positions, `look` points, `path` points and the blocks and drops of action clips. **Not** to orbit and tracker offsets | The option itself |
| Animated `shadow_size`, `shadow_offset` | Channels of the replay | Move the track | None |
| Animated `shadow` | `shadow_opacity` | 0 or 1 | None |
| Animated `name_tag` | Static | First value, reported | The animation |
| `category`, `replay_categories` | Groups, which are replays | As in FS. The position of the replays changes, so anchors and camera clips follow (`Bbs2References`) | None |
| `markers`, `mob_recording_radius`, `render_late`, `shadow_follow` | Nothing | Report | Yes |
| Form `pickable`, `additive_color`, framebuffer `specular` | Nothing | Report when changed | Yes |
| `shader_shadow`; video `video`, `videoOffset`; structure `biome` | `shaderShadow`; `texture`, `video_offset`; text | Rename | None |
| Structure `center_x/y/z` | Pivot of the transform | As the `origin` of FS | Parts hanging from it, reported |
| `ik`, `physics`, `constraints` of the form | Fields of `bones.<bone>` and `wind` | Migrated via `Bbs2SolverMigrator` using `BoneIKIO`, `BonePhysicsIO` and `BoneConstraintsIO` | None expected |
| `ik_controls`, `physics_controls`, `wind_control` | `ik`, `physics`, `wind` | Rename the track | None |
| `ik_targets`, `pole_targets`, `physics_targets` | No track for the target | Report | The animation of the target |

### 2.4 Camera clips

Shared types keep their name. In 3.0 most fields of these clips are static, while in BBS 2 any of them can be animated.

| BBS 2 | 3.0 | Loss |
|---|---|---|
| `movement`, static, everything active, no `dolly` | `idle`, or `keyframe` when it has `distance` | None |
| `movement`, animated | `keyframe` with one channel per component; a static component gets one keyframe | None |
| `movement`, constant `dolly` | `dolly` when nothing else is animated; if not, bake the position per tick | Editability |
| `movement`, components not active (they add) | `Bbs2Additions`: `translate` and `angle` for the first value, plus an additive `keyframe` for the change | One clip becomes up to three, on layers of their own. Where nothing is under it, reported (`movement.below`) |
| `orbit` | `orbit` with `absolute`, over a `keyframe` clip that gives yaw, pitch and distance (as Z). This follows BBS 2, which ignores the camera below | Animated offset. With an envelope the fade differs |
| `look` | `look` with `atBlock` | Animated point |
| `forward` | `look` with `forward` | While the camera stands still, BBS 2 turns it to the west and 3.0 keeps looking at the nearest movement |
| `tracker` | `tracker`; `use_keyframes` when animated | None expected |
| `dolly_zoom` (has its own `fov`) | `Bbs2Additions` for the field of view under a `dolly_zoom` with a shorter focus | Exact when the field of view below is known and still; otherwise reported |
| `shake` | The same | Animated: baked into `Bbs2Additions`, reported (`shake.animation`) |
| `path`, `drag`, `math`, `audio` | The same; the points of `path` are unwrapped | An animated point |
| `remapper` | Track `factor` → `channel` | None |
| `curve` | `curves.<id>` → `channels` | None known |
| `filter` | `effects` | See below |
| `subtitle`, `image`, `video` | As in FS, plus tracks for `placement`, color and texture | As in FS; an animated volume |
| Envelope `mode` 3 with a track in `factor` | `keyframes` and `channel` | None |
| Clip `uuid` | `uid` | None |

The filters of a clip become the channels of one `bbs:effects` clip (`Bbs2FilterMigrator`). The strength of the filter times the one of the clip goes into the values:

| Filter | Channels | Match |
|---|---|---|
| `exposure`, `temperature_tint`, `vibrance` | `grade.*` of the same name | By formula |
| `brightness_contrast` | `grade.brightness`, `grade.contrast` | By formula: the brightness is divided by the contrast, which 3.0 applies after it |
| `hue_saturation` | `grade.hue`, `grade.saturation` | By formula |
| `levels` | The levels of `grade` | By formula |
| `colorize` | `gradient.*` | By formula |
| `pixelize` | `pixelate.strength`, `pixelate.size` | By formula |
| `bloom` | `bloom.*` | Near, reported |
| `vignette` | `vignette.*`, as dark in the corners as in BBS 2 | Near, reported |
| `chromatic_aberration` | `aberration.strength` | Near, reported |
| `fish_eye` | `lens.distortion`, with the same enlargement in the center | Near, reported |

A filter that is off, one that repeats a channel (`channel_collision`) and an unknown one are reported.

## 3. Design

```
FilmConversionIO → FilmDetector.detect
   FS    → FsFilmConverter      (unchanged)
   BBS2  → Bbs2FilmConverter    (new)
```

New package `film/converter/domain/bbs2`, pure Java over `MapType`:

| Class | Role |
|---|---|
| `Bbs2FilmConverter` | Orchestrator; never changes its input |
| `Bbs2Values` | Reads `$anim`: static value and track of a field |
| `Bbs2ReplayMigrator` | Fields of a replay, `props`, visibility, shadow, anchor |
| `Bbs2TrackPaths` | Paths of `animation` and of the states → keys |
| `Bbs2Layers` | Layers → overlays, or baked |
| `Bbs2Sections` | Sections → repeated keyframes, or baked |
| `Bbs2Visibility` | Range or camera clips → `visible` track |
| `Bbs2References` | Groups, and what points at a replay |
| `Bbs2FormMigrator`, `Bbs2SolverMigrator` | Fields of the forms; IK, physics and limits |
| `Bbs2RelativeCoordinates` | Adds the film coordinates to every world position |
| `Bbs2MovementMigrator`, `Bbs2CameraMigrator` | `movement`; the other clips |
| `Bbs2Additions`, `Bbs2Clips`, `Bbs2Numbers`, `Bbs2Timeline` | What a clip adds to the camera; common fields of the clips; arithmetic with animated values; the values of a clip at a tick |
| `Bbs2OverlayClipMigrator`, `Bbs2FilterMigrator` | Subtitle, image and video; filters |

Reused from FS: `FsKeyframeBaker`, `FsLoops`, `FsMotion`, `FsPlayerStateMigrator`, `FsPlacement`, `ImageSizes`, `FsFields`, `FsConstraintMerger`. The ones both need move to a shared package `domain/tracks` in the first phase, with no change in what they do. BBS 2 refers to replays by position, as 3.0 does, but the groups move them.

Rules, the same as in FS: nothing is dropped silently, a `bbs_format` above 3 is listed but not ticked, and originals go to their own folder, `_bbs2_backups`.

## 4. Phases

One commit per phase.

| Phase | Scope | Done when |
|---|---|---|
| **B1** | `Kind.BBS2`, shared package, `Bbs2Values`, replays, tracks, poses, forms and anchor; the rest reported | A hand-made film converts with its tracks, bones and parts; the FS check still passes |
| **B2** | `movement` and the other camera clips, envelopes, relative coordinates | The camera of a hand-made film matches BBS 2 at every tick within a set tolerance |
| **B3** | Scanner, window, backups, report, 22 languages | A BBS 2 film is converted from the window and opened in game |
| **B4** | Layers, sections (accumulation included), visibility | Sampled values match the player of BBS 2 |
| **B5** | Subtitle, image, video and filters | Each filter has its formula compared and settled in this document |
| **B6** | IK, physics, limits and their tracks | The "to confirm" rows are settled |

B1 to B3 already give a usable conversion of an ordinary film.

Checks: one plain Java fixture, `tools/check_bbs2_conversion.py`, kept because a silent break would damage saved films. As in FS5, sampled values are compared outside the repository with the current BBS 2 code. The in-game check is the developer's, or run on request.

## 5. Risks

- **No real film.** Higher risk than FS, which had at least one.
- **Rotations.** BBS 2 has an option to turn by the shortest way between keyframes; 3.0 keeps full turns. The option is not saved in the film, so the converter cannot know if it was on (Q2).
- **Baking size.** `MigrationContext` stops a film at 300,000 samples; baked layers on many bones could reach it.
- **Camera layers.** Clips split in several need free layers, and the ones above must move up.
- **The format is alive.** It is already at 3; the report writes the one it read.

## 6. Decisions (resolved 2026-12-25)

| # | Question | Decision |
|---|---|---|
| Q1 | Override layers and animated weights: bake them, or add layers to 3.0? | **Bake** per tick in the converter. Layers in 3.0 remain a separate feature |
| Q2 | Rotations: keep the turns as saved, or take the shortest way? | **Keep** them as saved, and report channels with jumps of more than 180° |
| Q3 | Visibility by range or by camera clips: a `visible` track, or an option in 3.0? | A **`visible` track**, cutting action clips outside the active range |
| Q4 | Can you save 2 or 3 films in BBS 2 2.6? | **Hand-made fixtures** for now; add real BBS 2 2.6 films when available |
