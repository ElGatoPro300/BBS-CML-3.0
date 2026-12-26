# BBS 2 film conversion — blueprint

> **Status:** **Implemented (B1–B6 complete, 2026-12-25).** Read from the code of BBS 2 (mod version 2.6, Minecraft 1.20.4, film format 3) and of 3.0. BBS 2 is a reference for the data format only: nothing is copied from it. Sister document: [fs-film-conversion-blueprint.md](fs-film-conversion-blueprint.md).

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
| Additive layer with a weight of 1, or a constant one | `transform_overlay`, `pose_overlay` tracks, which add in the same way | One overlay per layer, values scaled by the weight | None expected |
| Override layer, or an animated weight | Nothing | Bake the result per tick (Q1) | Editability |
| Muted layer | Nothing | Drop and report | The layer |
| `anchor` of the replay | `anchor` of its form, and its track | Move it; `translate` and `scale` mean the same; `transform` → `offset` with `AnchorMigrator` | Blending of the offsets between keyframes |
| `sections` without accumulation | Nothing | `FsLoops`, one loop per channel named | The loop as something to edit |
| `sections` with accumulation | Nothing | The same, adding the difference between the last and the first keyframe on each pass | The same |
| `motion_shift` | Nothing | `FsKeyframeBaker`. A keyframe with the old `virtualEnabled` is converted first | Editability |
| Interpolations | All of them exist in 3.0 | None needed | `auto` and `auto_clamped` to be compared by value |
| `enabled_start`, `enabled_end`, `camera_clips` | Only `enabled` | A `visible` track on the form, from the range or from the ticks of the linked clips (Q3) | Action clips outside the range still run unless they are cut |
| `relative_coordinates` of the film | Nothing | Add them to replay positions, camera positions, `look` points and the blocks and drops of action clips. **Not** to orbit and tracker offsets | The option itself |
| Animated `shadow_size`, `shadow_offset` | Channels of the replay | Move the track | None |
| Animated `shadow` | `shadow_opacity` | 0 or 1 | None |
| Animated `name_tag` | Static | First value, reported | The animation |
| `category`, `replay_categories` | The same | Copied | None |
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
| `movement`, components not active (they add) | `translate` and `angle` for the first value, plus an additive `keyframe` for the change. An additive `keyframe` of 3.0 subtracts, so its values are negated | One clip becomes up to three, on layers of their own |
| `orbit` | `orbit` with `absolute`, over a `keyframe` clip that gives yaw, pitch and distance (as Z). This follows BBS 2, which ignores the camera below | Animated offset. With an envelope the fade differs |
| `look` | `look` with `atBlock` | Animated point |
| `forward` | `look` with `forward` | None expected |
| `tracker` | `tracker`; `use_keyframes` when animated | None expected |
| `dolly_zoom` (has its own `fov`) | `angle` or additive `keyframe` for the field of view, under a `dolly_zoom` | Exact only if `fov` starts at 0 and the one below does not change |
| `shake` | The same | Animated strength: bake into an additive `keyframe` |
| `remapper` | Track `factor` → `channel` | None |
| `curve` | `curves.<id>` → `channels` | To confirm: ids |
| `filter` | `effects` | See below |
| `subtitle`, `image`, `video` | As in FS, plus tracks for `placement`, color and texture | As in FS; an animated volume |
| Envelope `mode` 3 with a track in `factor` | `keyframes` and `channel` | None |
| Clip `uuid` | `uid` | None |

The filters map to 3.0 `bbs:effects` channels (`Bbs2FilterMigrator`): `exposure`/`brightness`/`contrast`/`hue`/`saturation`/`temperature`/`tint`/`vibrance`/`levels` → `grade.*`; `bloom` → `bloom.strength/threshold/radius`; `vignette` → `vignette.strength/smoothness/color`; `chromatic_aberration` → `aberration.strength/angle/radius`; `fish_eye` → `lens.distortion/radius_x/radius_y/hardness`; `colorize` → `gradient.strength/color_a/color_b/angle`; `pixelize` → `pixelate.strength/size/colors`. Duplicate filter types in the same clip are reported (`filter.duplicate.<id>`), and unknown filter types are reported (`filter.<id>`).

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
| `Bbs2Sections` | Sections → the loops of each channel |
| `Bbs2FormMigrator`, `Bbs2SolverMigrator` | Fields of the forms; IK, physics and limits |
| `Bbs2RelativeCoordinates` | Adds the film coordinates to every world position |
| `Bbs2MovementMigrator`, `Bbs2CameraMigrator` | `movement`; the other clips |
| `Bbs2OverlayClipMigrator`, `Bbs2FilterMigrator` | Subtitle, image and video; filters |

Reused from FS: `FsKeyframeBaker`, `FsLoops`, `FsMotion`, `FsPlayerStateMigrator`, `FsPlacement`, `ImageSizes`, `FsFields`, `FsConstraintMerger`. The ones both need move to a shared package `domain/tracks` in the first phase, with no change in what they do. `FsReferences` is not needed: BBS 2 refers to replays and parts by position, as 3.0 does.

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
