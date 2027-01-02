# Mine-imator project import — blueprint (MI series)

> **Status:** **Approved (2026-12-26). MI0, MI1 and MI2 ✅ written, not checked in game; the other phases follow.** Read from the code of 3.0 and of `MICB-RUST-DEV` (MIT), the Rust rewrite of Mine-imator Community Build, and measured on 6 real projects and 2 real `.miobject`. MICB is the reference for the format and the maths; nothing is copied from it.

## 1. Problem

3.0 opens Mine-imator models (`.mimodel`, `.miobject`) but not projects (`.miproject`). Goal: turn a project into a **new film** with editable keyframes, and name in a report whatever is lost.

Out of scope: the renderer of Mine-imator, exporting to Mine-imator, `.miframes`, projects older than format 35.

## 2. Findings

### 2.1 The format

- JSON: `project`, `render`, `background`, `templates`, `timelines`, `resources`. The 6 sample projects are format 35, the one MICB writes.
- A timeline is an object, a body part, a camera, a sound… It has a `parent`, `default_values` and `keyframes` by frame.
- **A keyframe holds only what differs from the defaults of its timeline.** A missing value is the default, not the value of the keyframe before.
- One easing for each keyframe, shared by all its values, up to the next one.
- 16 units are one block. Time is in frames of `project.tempo` (24 in every sample): `tick = frame * 20 / tempo`. The tick of a `Keyframe` is a float, so no frame is rounded.

### 2.2 Axes: the height is Z in a project, Y in a model

| | Height | Depth |
|---|---|---|
| `.mimodel` (`position`, `rotation`, bend `axis`) | `y` | `z` |
| `.miproject`, `.miobject` (`POS_*`, `ROT_*`, `SCA_*`, `BEND_ANGLE_*`) | `Z` | `Y` |

So `ROT_Z` is the yaw and `ROT_Y` the roll. `rot_point` is an exception: it is saved X, Z, Y.

**This was a bug in 3.0, fixed in MI0.** `MineimatorModelReader.stateVector` and `MineimatorBend.readAngles` read the state of a `.miobject` with the axes of a `.mimodel`, so Y and Z were swapped. Measured on the parts whose bend has different Y and Z angles in the model, where the state can be told apart:

| `.miobject` | State `Y` is model `z`, and `Z` is `y` | State `Y` is model `y` |
|---|---|---|
| `EvilNeuroModel_IMPORT` | 57 | 0 |
| `NeuroSamaModel_IMPORT` | 58 | 0 |

The BD5 fixture could not see it: it compared the new import against the old one, which had the same mistake.

### 2.3 One rotation is enough

Mine-imator turns yaw, pitch, roll (Y·X·Z in model axes); `Transform.rotate` is Z·Y·X. `rotate2` is **not needed**: every orientation has a Z·Y·X euler. What differs is only the path *between* two keyframes, and only with several axes:

- One axis, or yaw and pitch without roll: the same path, exact.
- Otherwise: convert each keyframe, pick the euler nearest to the one before, and add keyframes only where the path leaves the original by more than a tolerance.

Measured with a scratch script:

| Case | Largest error without extra keyframes | Extra keyframes at 0.5° |
|---|---|---|
| `bobicraft end` (the only sample with animation; 6 segments turn on several axes) | 0.17° | 0 |
| Random keyframes within ±20° on the three axes | median 1.0°, p95 3.5° | median 1, p95 3 |
| Random within ±45° | median 4.9°, p95 15.5° | median 3, p95 7 |
| Random within ±90° (a hard case) | median 22°, p95 83° | median 8, p95 19 |

This also covers parts with a **rest rotation** (127 of the 343 parts of `EvilNeuroModel`). The reader bakes that rotation in the vertices, so the turn of the project becomes `rest · turn · rest⁻¹`: the same conversion, with the same cost.

Cost: an eased segment that needs extra keyframes becomes linear pieces, because one easing cannot be cut in parts. The film never gets an `r2`.

### 2.4 `human` is our Steve and Alex

`type=wide` → `player/steve`, `type=slim` → `player/alex`. The skin goes in `ModelForm.texture`. Compared piece by piece:

| Mine-imator | Ours | Difference | Conversion |
|---|---|---|---|
| `body` (pivot at 12) | `low_body` (pivot at 12) | None: torso, arms and head hang from it in both | Rename. Not `torso` nor `body`, whose pivot is at 24 |
| `head` | `head` | None | Same name |
| `hat` (pivot at 24) | `headwear` (pivot at 28) | 4 px of pivot | Constant `pivot` in the pose |
| `right_arm`, `left_arm` | Same names | Alex: the pivot is at 6 and not at 5.5 | Constant `pivot` in the pose of Alex |
| `right_leg`, `left_leg` | Same names | None | Same name |
| Height 32 px | `scale` 0.9375 in the config | 6.25 % smaller | Scale of the form × 1.0667 |
| No motion of its own | `procedural: true` | Ours adds the vanilla idle, walk and head look | Turned off for the replay (section 3.4) |
| Bend of `body` | The torso has none | **Gap**, section 2.5 | MI2 |

The other mobs of Mine-imator are `.mimodel` files in the `Data/Minecraft/<version>.zip` of its installation. They are read from there, never bundled: the package has textures of Minecraft.

### 2.5 Bends: what matches and what does not

Already the same: turn order (Y·X·Z), the fold eased in the middle and the even twist, limits, inversion, `inherit_bend`, `lock_bend`, and children that go with the half that moves.

| # | Gap | Fix |
|---|---|---|
| **B1** | Y and Z swapped in the state of a `.miobject` (2.2) | Read the state with its own axes |
| **B2** | The torso of Steve and Alex does not bend. In Mine-imator it curves on X, Y and Z: joint 6 px above the waist, size 10, and the arms and the head go along | The pivot (`low_body`) and the geometry (`torso`) are different groups, with `body` between them. Needs "this geometry bends with the joint of that ancestor" |
| **B3** | Elbows and knees stop at 150°, in Mine-imator at 180° | Limits of the config to 180. Below 150 nothing changes; an existing pose above it will fold further |
| **B4** | `render.bend_style: realistic` makes joints without a `size` a 4 px curve. We always import as blocky | Import the model with `smooth` and `size: 4` in its config. The 6 samples are blocky |
| **B5** | `inherit.bend` of a timeline: it takes the bend of its parent only in that project. Ours belongs to the model | Add both angles in the keyframes; `MineimatorBend` already covers it for a `.miobject` |
| **B6** | IK that folds the elbow by itself | Bake the angle it gives (MI6). A solver of our own is another series |

Not a gap: our blocky corner is a clean mitre and Mine-imator uses two short segments with a widened middle. Chosen on purpose (section 19 of the bends blueprint), it differs only right at the corner.

### 2.6 What becomes what

| Mine-imator | 3.0 | Loss |
|---|---|---|
| `bezier` | `KeyframeCurves` timing (`x1 y1 x2 y2`) | None expected; `y` beyond −2…3 is limited |
| `instant`, `linear`, quad, cubic, quart, quint, sine, circ, back | The same in `Interpolations` | None expected |
| `expo`, `elastic`, `bounce` | The ones of ours with the same name | Almost the same for `expo` and `elastic`; `bounce` is another curve (Q3) |
| `char`, `model`, `bodypart` | `ModelForm`, tracks `pose.bones.<bone>` | Section 2.4 |
| Object under a body part | Nested body part of the form, or a replay with an `Anchor` | `inherit` off for one of position, rotation or scale: baked |
| `folder` | Replay group | A folder that moves: its motion is baked into its children |
| `camera` | `KeyframeClip`; `CAM_ROTATE` baked | The FOV has to be compared in game |
| Active camera (switches by keyframes) | One clip for each stretch | None expected |
| `audio` (`SOUND_START`, `SOUND_END`, volume, pitch) | `AudioClip` | The volume is the one of the keyframe. A pitch or a format we do not read makes a new file with FFmpeg |
| `block`, `item`, `text`, `surface` | `BlockForm`, `ExtrudedForm`, `LabelForm`, generated model or `BillboardForm` | Text outline, bounce and spin of items, textures of blocks |
| `cube`, `sphere`, `cone`, `cylinder`, `torus` | Generated model in the folder of the import | None expected |
| `scenery` from a file | `StructureForm` | Repeated sceneries and `.blocks` |
| `scenery` from a world (`fromworld`) | None: 3.0 has no reader of region files | Reported |
| `RGB_MUL`, `ALPHA`, `VISIBLE` | `color`, `visible` | None expected |
| `MIX_COLOR`, `RGB_ADD`, `HSB_*`, `EMISSIVE`, glow | Color and glow modifiers | Approximate |
| DOF, bloom, vignette, grain, aberration, color, VHS | `EffectsClip` | Approximate: different units |
| Point and spot lights | `LightForm` (level and radius only) | Color, cone and shadows |
| Paths, look-at, copies, visualizer | Path form, constraints, Sound modifier (ST6); baked when they do not fit | A constraint of a part that does not fit (baked) |
| IK, shake, wave | Baked keyframes | Editability |
| Volumes, liquid, subsurface, physics, particles, plugins | None | Reported |

### 2.7 What is not known

- Only `bobicraft end` has animation (181 keyframes up to frame 302). It has no bends, no IK and no `bezier`.
- `bobicraft end` takes its scenery from a world in the folder of another user.
- FOV, scenery orientation and the look of the effects have not been compared side by side.

## 3. Design

### 3.1 Flow

```
MineimatorProjectImporter (client, drop of a .miproject)
  → MineimatorProjectIO      reads the file and its folder, copies assets
  → MineimatorProjectReader  JSON → records
  → MineimatorFilmConverter  records → MapType of a 3.0 film
  → new film + report
```

- The film is **always new**; the project is never written. `FilmDetector` and the in-place converter are not touched: this is an import, not a migration of a saved film.
- Same idea as `FilmProjectImporter`: everything is prepared in a temporary folder and installed only if it all worked.
- Resources go to a folder of the import (`mineimator/<project>/`) in textures, models and audio. File names from a project are checked so they cannot leave that folder. `.mp3` goes through `ToWAVImporter`.
- `MigrationContext` is reused for the report and for its limit on baked samples.

### 3.2 Classes

New package `film/converter/domain/mineimator`, pure Java, without imports of the game:

| Class | Role |
|---|---|
| `MineimatorProject`, `MineimatorTimeline`, `MineimatorKeyframe` | Records of what the file says, with the defaults already filled in |
| `MineimatorProjectReader` | JSON → records; rejects other formats with a clear message |
| `MineimatorAxes` (in `models/mineimator`, exists since MI0) | **The only place** that turns the axes of a project into the ones of a model file. The `.miobject` reader uses it; it has to become public for the importer |
| `MineimatorEasing` | Easing → interpolation or timing curve |
| `MineimatorRotation` | Y·X·Z → one Z·Y·X euler, with the rest rotation, continuous angles and extra keyframes |
| `MineimatorHierarchy` | Which objects are replays, nested parts, anchors or groups |
| `MineimatorBones` | Part → bone, with the pivot correction; table for Steve and Alex |
| `MineimatorFormBuilder` | Template → form |
| `MineimatorTrackBuilder` | Keyframes → channels |
| `MineimatorCameraBuilder`, `MineimatorAudioBuilder` | Clips |
| `MineimatorFilmConverter` | Orchestrator |

`film/converter/io/MineimatorProjectIO` reads and copies files. `importers/types/MineimatorProjectImporter` is the entry. Limits of 800 lines for each class and 150 for each method.

### 3.3 Bends (B2)

`BoneBends` gets an optional key next to `bends` and `bend_follow`:

```json
"bends": { "low_body": { "offset": 6, "size": 10, "smooth": true, "positive": true, "x": true, "y": true, "z": true } },
"bend_geometry": { "torso": "low_body" }
```

- `ModelGroup.getLimb()` returns the named ancestor, as `limbPart` already does for the direct parent. The deformer, the armor, the outline and the picking go through that method.
- `body` and `head` go with the half that moves, so the arms do too. `torso` must then take only the deformation and not also the turn its parent `body` received: that is the delicate point, since `limbPart` assumes the parent holds the joint.
- With the bend at 0 nothing may change: same vertices, same pivots.
- The control must appear on `low_body`, and the chest armor has to bend with the torso.

### 3.4 Vanilla motion

`procedural` belongs to the model and is shared, so it cannot be turned off in its config. Order of preference:

1. A setting that already exists on the form or on the replay (to look for in MI1).
2. A new boolean on `ModelForm`, on by default, saved only when off.

The root motion of the project goes in the transform of the form and not in `x`, `y`, `z` or `yaw`, so nothing takes it for a walk.

## 4. Phases

Each one compiles and is one commit.

| Phase | Scope | Done when |
|---|---|---|
| ✅ **MI0** | B1: axes of the `.miobject` state. `MineimatorAxes` | The bends of 2.2 get at rest the angle of their model; a `.mimodel` alone does not change |
| ✅ **MI1** | Records, reader, easing, single rotation. Setting for the vanilla motion | Every sample is read; the rotation stays within 0.5° at every frame |
| ✅ **MI2** | B2 and B3: torso bend in Steve and Alex | At 0 the vertices are identical; at 90° the arms and the head sit where Mine-imator puts them |
| ✅ **MI3** | Humans, `.mimodel`, hierarchy, camera, importer and report, 22 languages | `bobicraft end` opens as a film with its character and its camera |
| ✅ **MI4** | Sound, textures, blocks, items, text, planes, shapes, scenery from a file, colors | Each "to confirm" of 2.6 is settled here |
| ✅ **MI5** | Mobs from the installation of Mine-imator; B4 and B5 | A project with a zombie opens |
| ✅ **MI6** | Baked: paths, look-at, copies, IK (B6), shake, wave, partial `inherit` | Sampled positions match the maths of MICB within 0.05 px |
| ✅ **MI7** | Approximate: camera effects, glow, lights | Compared side by side with a render of Mine-imator |

MI0 and MI2 are useful on their own, without the importer.

**Checks.** One plain Java fixture, `tools/check_mineimator_import.py`: axes, easings, rotation, absent values and references. It is kept because a wrong axis is silent. Its project is hand-made: the real ones have personal files and paths. `./gradlew compileClientJava` after each phase. In game only on request.

### MI0: what was checked

`MineimatorObjectState` turns every state into the axes of the model once, when it reads it, so the readers after it did not change. A temporary fixture read both real pairs with the importer, before and after:

| Model | Bends with different Y and Z angles | Same as in the model, after | Before |
|---|---|---|---|
| `EvilNeuroModel` | 106 | 106 | 55 |
| `NeuroModel` | 101 | 101 | 49 |

The arms, which those objects turn 13° and 14° on `ROT_Y`, now open to the sides, the same on both; before they twisted around themselves. In game it is still to be looked at.

Found on the way, not fixed: the reader **adds** the rotation and position of the state to the ones of the part. Mine-imator applies them inside the rest rotation of the part, so they differ when a part has both. None of the parts moved in those two objects is affected; fixed in MI1.

### MI1: what was written

- `film/converter/domain/mineimator`: the records of a project and its reader, the easings, the values of a track, `MineimatorScene` (where everything is at a frame) and `MineimatorFitter` (keyframes out of what a track is at every frame).
- **The scene is evaluated, not translated.** What an object takes from its parent can be turned off piece by piece, and those rules do not exist in BBS. The scene applies them and the converter only reads places. The keyframes of the project stay, with their easing, wherever they already say it.
- An object without `scale_resize` is scaled along the axes of its parent, not along its own.
- A `.miobject` part now moves and turns inside its rest rotation.

Checked against MICB itself, run on the same projects: 30 random projects (partial inheritance, bends, scales, animation layers, orbiting cameras), 8160 places, and 5 real projects, 3440 places. The real ones match. In the random ones 44 places (0.5%) differ, by 0.16 units at most; all are in the middle of steep easings. MICB looks for the point of a `bezier` in ten steps and this mod in more, and the curves differ by up to 0.0024 of the way when compared alone.

All the curves were also compared alone, at 41 points. `easeinoutback` needs more overshoot than the one here and gets it as a parameter. `expo` differs by 0.001 and `elastic` by 0.024 (0.16 for `easeinoutelastic`). **`bounce` is another curve**: ours hits more times, and at one moment they are 0.83 of the way apart. They stay ours, as decided (Q3), so a bouncing object starts and ends right but bounces differently.

The tolerance holds at every frame. Between two frames a turn of more than 90° in few frames can be farther (4.9° in the worst of 300 random ones); it only shows in motion blur or at more frames per second than the project.

`tools/check_mineimator_import.py` keeps one small project with the places MICB gives.

### MI2: what was written

`bend_geometry` of the config gives a bone the joint of a bone above it (`ModelGroup.bendLimb`, read by `BoneBends`). `body` and what hangs from it go whole with the half that moves; `createParentBendMatrix` takes that turn back from the torso, inside the pose of the torso, and the joint bends it point by point. If a bone between them does not follow the bend there is nothing to take back.

The four models (`steve`, `alex` and their `_3d`) have the joint of Mine-imator in `low_body`, with X and Z inverted because of the half turn, and their elbows and knees reach 180°. `steve_bends` and `alex_bends` are other rigs and were not touched.

A temporary fixture posed the four models 200 times with random angles, through the renderer that places the bones. At 0 no matrix changes; the arms and the top of the torso are within 0.00002 px of the maths of Mine-imator, and the bottom does not move. In game it is still to be looked at: the shape of the curve, the chest armor (which now measures from the torso and not from the limb), the outline and the picking.

### MI3: what was written

- `MineimatorFilmBuilder` plays the project once, frame by frame, and records what every track is (`MineimatorRecording`). The keyframes are fitted afterwards: the ones of the object first, then the ones of what moves it, and more only where they are needed.
- `MineimatorSkeleton` turns the parts into bones, for a `.mimodel` and for Steve and Alex (`MineimatorHumans`). A part that is an object of its own is the whole model with the other bones hidden.
- An object under another one is a nested body part, on the bone it hangs from. It has a replay of its own when it does not take the visibility from its parents.
- Vanilla motion: `fix` = 1 in the pose of the form, for every bone the game moves. No new setting was needed.
- The center of the project goes to the block where the player is.
- Cameras: one `KeyframeClip` for each stretch in which a camera is the last one shown.
- `MineimatorReport` names the files that are missing, the models and objects without an equivalent and what is skewed.

Changes to the core that it needed:

- The visibility of a bone in a pose had no effect on cubic models. Now it hides the bone, but not the bones under it (`ModelGroup.applyLook`). The groups an importer splits by material take the visibility and the color of their limb.
- What hangs from a hidden bone stays in its place (`CubicMatrixRenderer.takesHidden`).
- A keyframe at a tick with decimals is reached at that tick, and not right after it (`KeyframeChannel.findSegment`).

Checked by building the real films without the game and comparing the posed bones with the scene at every frame: 6 real projects, worst 0.1 px; 16 random animated ones, worst 0.35 px. **Not checked in game.**

A parent that is stretched along one axis skews what turns inside of it. A bone cannot say that: it is approximate, and the report names it. What is written is the turn and the scale that are the closest to it. A whole object can be exact: `MineimatorPlaces` splits its place in a transform and a turn inside of it, and the object becomes a body part of an empty form (`MineimatorHost.wrap`).

### MI4: what was written

- `MineimatorProps` gives every object that is not a character its form. `MineimatorShapes` writes the shapes as an `.obj` in the folder of the import, with their UVs, detail and normals.
- `MineimatorInstallation` looks for the installation around the project and reads its `.midata`: which block and which item a name or a slot is. Without it the names are guessed from the ones of Minecraft. Nothing of the installation is copied.
- `MineimatorSceneries` copies `.nbt`, `.schem` and `.litematic`, and turns the old `.schematic`, with its numeric blocks, into `.nbt`.
- `MineimatorSounds`: one clip for each sound keyframe, and one for each turn of the ones that loop. Without FFmpeg a sound that needs it is reported.
- A property that jumps (the text, the texture) is a track of its own (`MineimatorChoice`).

Checked without the game. The shapes against the meshes of MICB, 60 of them with random settings: the same places, UVs and number of triangles; the light at the tip of a cone that is inverted differs. The objects of `bobicraft end` at every frame: 0.04 px at worst. A hand-made project has every kind of object, an old schematic and looping sounds. **Not checked in game:** how a block, a text and a scenery look, and where the scenery is centered.

Left out: sceneries taken from a world (only their cache is in the project), repeated sceneries, `.blocks`, block textures of a pack, the outline of a text, the bounce and spin of an item and `backfaces`. `MIX_COLOR` came with MI7.

### MI5: what was written

- `MineimatorCharacters` reads the characters and special blocks from the `.zip` beside the `.midata` and copies the ones a project uses to the library of the person, with their textures. Without the installation they are reported, as before. This mod has none of those files.
- `MineimatorLook` writes in the copy what the state does: another file, other textures, hidden parts and shapes, colors. The texture sizes become squares, as in Mine-imator, and so do the pictures.
- A texture of the project is then the only one of the model. Old skins (64×32) get their left arm and leg, also for Steve and Alex.
- Banners and shields get their patterns, and leather its color. Armor trims are left out.
- **B4**: `bend_style` is written in the copy of each `.mimodel`, and the reader makes a 4 px curve of the joints without a size. Steve and Alex are copied with `smooth` in their bends.
- **B5** was already there: the scene adds the bend of the parent and the bone takes the sum.

Checked without the game, with the 98 models of the installation posed at random: every part at 1.05 px of its place at worst, in the ender dragon, and at 0.46 px in the ones that are smaller. The 748 values of their states load, with no texture missing. **Not checked in game**.

### MI6: what was written

- `MineimatorSolver` goes over the objects as many times as Mine-imator does: places, IK, poses, copies, IK again, and then what follows a path. `MineimatorPass` places one object.
- `MineimatorIk` (B6), `MineimatorCopies` (turn, place, scale, look-at), `MineimatorPath`, `MineimatorModifiers` (shake and wave) and `MineimatorNoise`. The shake of a camera is in `MineimatorView`.
- A limb with IK is a bone and a bend with keyframes. Paths, links and visualizers come as the ones of CML when they can ([scene-tools-blueprint.md](scene-tools-blueprint.md), ST6); the rest is baked.
- An animation layer adds only what differs from the usual value. MICB adds the usual value too, so there a shake with a layer goes at double speed.

Left out: the physics (they depend on how fast the project is played) and the audio visualizer.

Checked against MICB with 60 random projects of each kind (IK, paths, copies, shake and wave, poses, all together), with linear transitions: 0.0005 units at worst, and 0.06 with paths. It differs in three cases with no single answer: objects that follow each other in a circle, closed paths of two points, and something that looks straight up or down with a part of its own turn. In the films made from random projects without skew most places are at less than 0.5 px of the scene; a path turns some objects in a way that is a skew, and those are approximate. The five real projects did not change. **Not checked in game**.

### MI7: what was written

- `MineimatorEffects` turns the effects of a camera into the amounts of an `EffectsClip`, over the clip of each stretch. The formulas come from the shaders of MICB. Only the effects that are on in the stretch are written. The zoom of a lens distortion goes to the FOV.
- `MineimatorColors`: added color, hue, saturation and brightness, mixed color, emission and glow, as color modifiers of the form, with keyframes when they change. They do not reach the body parts, which already take the colors of their parents from the scene.
- Lights are a `LightForm`, with a level and a radius that change in steps, or the ones of an addon that registers in `ImportedLights` ([IRL CAL](mineimator-irl-lights-blueprint.md)).
- The clips of sound and effects are created by the factory: the client has classes of its own for them, and the ones of the server cannot be saved there. **Until now a project with sounds could not be imported in the game.**

What is not the same:

| Effect | Difference |
|---|---|
| Color correction | The color of the burn is gray |
| Grain | It also darkens; its color is ours |
| Vignette | It always ends at the corners |
| Aberration | The red and the blue are on the other sides |
| Bloom | Its strength is limited to 3; no streaks, color or dirt |
| Depth of field | The fade gets wider with the range |
| VHS | One strength, the highest of its four |
| Glow | A second glow (falloff) becomes one between the two |
| Lights | Without IRL CAL: no color, cone or shadows; 24 blocks at most |

Left out: exposure, gamma and tone mapping, which balance the lights of Mine-imator; color that is only taken away (`RGB_SUB`); and these colors on a single part of a model.

Checked without the game. The formulas of both sides, written apart, on 40 random cameras: 0.001 on average for the color correction (0.028 at worst), 0.008 for the vignette (0.19 at worst, when it is smaller than the picture) and 0.0009 of the width for the lens (0.038 at worst). The depth of field, bloom, aberration, grain, glow and lights were not compared. The six real projects are built, saved and read, and their places did not change. **Not compared side by side with a render of Mine-imator**, which this phase asked for.

`bobicraft end` was played in game on 1.21.1, with shaders and without them, and three things were added:

- **Objects that are only their glow** (`only_render_glow`): the glow modifier has *Halo only*. These halos add up instead of covering each other.
- **Holes.** Mine-imator draws first what has a lower render depth, and what can hardly be seen (opacity up to 0.1) still covers what comes later. Rigs use it to show the eyes behind the skin of a head. A body part has *Opens a hole*: the parts are then drawn before the model, and the hole after them leaves only its depth.
- **Colors of the lights** of IRL CAL, in [its blueprint](mineimator-irl-lights-blueprint.md).

## 5. Risks

- **Scenes that exist.** MI0 changed how a `.miobject` with Y or Z angles looks: it goes from wrong to right, but poses made on top of it to compensate will be off.
- **B2 touches the core of the bends**, which still has its own in-game list pending (section 18 of that blueprint). It is safer to go through that list first.
- **Mirrored axes.** A project has another handedness than a model file. All of it goes through `MineimatorAxes`, checked against the pivots of Steve.
- **Large rigs.** `New Project` has 571 body parts. Only the bones that are posed get a track.
- **Few animated samples.** See Q4.

## 6. Questions

| # | Question | Recommendation |
|---|---|---|
| Q1 | Tolerance of the single rotation? | 0.5°. At 0.1° a film gets more keyframes for a difference that is not seen |
| Q2 | Should the torso bend (B2) be on for every Steve and Alex, or only for the imported ones? | For all: it is a new control and changes nothing at 0 |
| Q3 | `expo`, `elastic`, `bounce`: use ours, or bake them to be identical? | Ours: they stay editable |
| Q4 | Can you save 2 or 3 small projects? | Needed for MI2 to MI6: bends on the torso and the limbs; `bezier`; a path, a look-at and IK |
| Q5 | A `human` with another vanilla skin (`zuri`, `noor`…)? | The texture of Minecraft itself, `minecraft:textures/entity/player/<type>/<name>.png` |
