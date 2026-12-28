# Mine-imator parity — blueprint (MI8 to MI14)

> **Status:** approved (2026-12-28). MI8 to MI14 are written and compared with MICB in the game, without a shader pack. It continues [mineimator-project-import-blueprint.md](mineimator-project-import-blueprint.md) (MI0 to MI7). The reference for the format and the maths is `MICB-RUST-DEV` (MIT), the Rust rewrite of Mine-imator Community Build; nothing is copied from it.

## 1. Problem

A project of MICB opens as a film, but part of it is lost and the person is not told. Goal: take everything BBS can show, build what is worth having, and name the rest.

**Only the newest format of MICB is read** (35 today). Older ones stay out on purpose: the import is a collaboration between MICB and CML. When MICB raises its format, this follows it.

## 2. Findings

A keyframe of MICB has 490 values. The importer reads 196, five of them for the easing, and drops 294. Where the dropped ones are (the rest are switches and small options):

| Group | Values | What there is in CML |
|---|---|---|
| Background: sky, fog, ground, colors, wind | 62 | Time of day, weather and a plain sky color; the rest is missing |
| Camera effects | 81, without the plugins | Black bars, hue, exposure, gamma and heat exist; the rest is missing |
| Parameters of plugins | 32 | Nothing. Out |
| Volumes and fog of volumes | 31 | Nothing. Out |
| Liquid | 16 | `FluidForm`, which is another thing. Out |
| Physics and audio visualizer | 24 | Can be baked |
| Surface: roughness, metal, normals, subsurface, glass | 14 | `MaterialModifier`, except glass |
| Particles | 9, and the settings of the template | The Bedrock particle system and `ParticleForm` |
| Video | 3, and the object | `VideoForm` |

Details that change the plan, read in both codes:

- **The report only knows five reasons** (file, model, object, skew, sound). `MineimatorProjectReader.values` drops an unknown value in silence.
- **The sun.** `sky_time` is an angle with noon at 0, −45 by default. The curve `sun_rotation` is in thousands of ticks (`BBSRenderingCurves.getTimeOfDay`), so −45 is 3. The game does not move its sun evenly, so the tick is solved from its own curve. `sky_rotation` has nothing like it without a shader pack.
- **Black bars.** `LetterboxPass` has the size, color, turn and offset; MICB moves the bars by hundredths of the height.
- **Hue.** MICB turns it in YIQ and by `CAM_COLOR_HUE * 100` degrees; ours is in HSL. The same turn, not the same color: approximate.
- **Sceneries from a world.** MICB now saves the box it takes from a world as a `.schem` in the folder of the project, which the importer already reads. Only `fromworld` resources of the older program lack a file. **A reader of region files is not needed.**
- **Physics.** One spring for each axis with a fixed step and a limit of steps. It depends on the clock while playing, so there is no single right answer; with the step of a frame it can be repeated.
- **Text outline** needs a value of its own: `LabelForm` has a shadow and a background only.

## 3. Phases

Each phase compiles, is checked and is one commit or more. They go in this order; MI8 first because the report says what the others still owe.

### ✅ MI8 — Tell what is lost, sky time and camera effects

| Class | Role |
|---|---|
| `domain/mineimator/MineimatorFeature` (new) | A feature of MICB that is not read: the values and options that say it is used, with its toggle |
| `domain/mineimator/MineimatorLosses` (new) | Goes over the timelines and says which features each object uses. Something turned off is not a loss |
| `MineimatorProjectReader` | Keeps the names it does not know, so a feature added later in MICB is also named |
| `MineimatorReport` | The features by group (effect, look, motion, background) and the values that nothing knows |
| `MineimatorEffects` | Black bars, hue, exposure, heat and big pixels |
| `domain/mineimator/MineimatorDaylight` (new) | The angle of the sun as a time of the game |
| `io/mineimator/MineimatorSky` (new) | The time of day as a `CurveClip`, from the background of the project or its background object |

Every one of the 490 values of MICB is read, told, or listed as a detail in `MineimatorLosses`. No check goes over the table of names: a value that is forgotten is told by its name when a project has it.

Found by comparing 19 made projects with MICB in the game, without a shader pack:

- **The gamma of a camera does not make the picture lighter.** It goes in and out, so it only changes how much the exposure does. The exposure is the one of the project when the camera has none, but only if the project does not use a preset of MICB, which has its own.
- **The bars, the cubes and the blocks of pixels are in the same place**, and the exposure and the hue go the same way. The hue of strong colors is another one: MICB turns it in YIQ, and here it is HSL.
- **The sun is at the right height but 90° to the side.** In MICB it goes from south to north, and in the game from east to west. The sky needs a turn of its own, which is also what `sky_rotation` asks for: MI13.
- The heat bends the picture about as much, but not with the same waves.
- **Lights without IRL CAL** lose their color, cone and shadows, and the report says so. With IRL CAL they are taken ([mineimator-irl-lights-blueprint.md](mineimator-irl-lights-blueprint.md)).

Not looked at: the effects and the time of day with a shader pack.

### ✅ MI9 — Surfaces, enchantment glint and video

- Roughness, metal, subsurface and emission → `MaterialModifier`, with keyframes, through the same path as `MineimatorColors`.
- Normal and material pictures → the `_n` and `_s` of the texture, in LabPBR.
- `glint_*` → `GlintModifier`.
- `video` → `VideoForm`: start, speed and loop.

These surfaces are only seen with a shader pack, as every material here.

Found on the way:

- `MaterialModifier` only works on a `ModelForm`; on any other form the surface is told as lost.
- The end of a video (`VIDEO_END`) is not taken, and a loop starts again from the beginning of the file.
- The glint blends another way, so it is alike and not the same.

### ✅ MI10 — Objects that arrive incomplete

- Repeated sceneries and the `.blocks` files of MICB.
- Own textures of blocks, and random models of a block.
- Outline of a text: new value in `LabelForm`, with its panel and 22 languages.
- Paths with the shape of a tube or a band, as a mesh written by `MineimatorShapes`.
- Bounce and spin of an item, baked.
- Added and mixed colors on one part of a model: the modifier already has targets (`ModifierTargetFilter`).

Found on the way:

- MICB does not read any `.blocks` file, so there was nothing to take.
- The own texture of a block is still told as lost.
- A tube that bends during the film stays as it is at its first frame, and the report says it.

### ✅ MI11 — Particles

- `MineimatorParticles` (new, domain): the settings of a spawner → a particle file of this mod, and its `SPAWN` and `CLEAR` keyframes → tracks of the form.
- A `.miparticles` can also be opened alone, from the particle editor.
- Known gaps: Mine-imator uses its own random numbers, so the picture is alike and not the same; particles that are objects and attractors along a path need study first.

How it ended:

- One effect for each kind of particle with a picture. The keyframes of the spawner arrive in the user variables of the emitter, so the effect also works alone.
- Told as lost: particles that are objects, regions and attractors along a path, other bounding boxes, and a ground higher than a block.
- **Only `.miparticles` of format 35 are read.** The ones that come with Mine-imator are of the 34: opening and saving them in MICB makes them of the 35.

### ✅ MI12 — Motion

- Physics and audio visualizer, baked as keyframes with the fixed step of a frame, next to shake and wave (`MineimatorModifiers`).
- Wind of the project → `WindControl` of the models that have bones with physics.

How it ended:

- **Physics** is baked with the step of a frame. MICB runs it by the clock, so both pictures are alike and not the same.
- **Visualizer.** Since ST6 it comes as the Sound modifier when that is enough. It follows how loud the sound is. MICB never gives it a value, so there it moves nothing and this cannot be compared.
- **Wind** moves the whole object. MICB moves each vertex. An imported model has no bones with physics, so `WindControl` is not used.

### ✅ MI13 — Sky

New in CML, as curves and not only for the import: colors of the sky, clouds and stars, fog (distance, size, color), height of the clouds, picture as a background, a ground plane, and a turn of the sky (90° plus `sky_rotation`), so the sun of an import is on its side. Without a shader pack first; with Iris each pack draws its own sky, so there it can only reach what the pack leaves.

How it ended:

| Class | Role |
|---|---|
| `camera/clips/misc/SkyCurves` (new) | The curves of the sky and the kind of keyframes of each one |
| `mixin/client/Sky*Mixin`, `CloudsHeightMixin` (new) | What each curve changes in the game. Without a curve, nothing |
| `client/renderer/SkyPictureRenderer` (new) | The picture: flat, around a sphere, on a box or on an unfolded box |
| `domain/mineimator/MineimatorAir` (new) | The colors of MICB, mixed with the night and with a low sun |
| `io/mineimator/MineimatorSky` | Writes all of it in the clip of the time of day |
| `io/mineimator/MineimatorGround` (new) | The ground, as an object |

- **The turn of the sky** was already a curve (`sun_path_rotation`), so no new one was made: it is `sky_rotation - 90`.
- **The ground is an object and not a curve.** That way it has light and shadows with a shader pack. The grass of a new project is not written, as here there is a world. Told as lost: its own texture and its keyframes.
- **The fog is red towards a low sun.** That is recorded with the camera that is seen, so another camera sees the same red. The game adds its own orange glow around the sun.
- **The clouds move to the west**, as in the game. In MICB they move to the north.
- **The sun and the moon** have curves to show them or not, and for their size, color (its opacity too), angle and phase. The ones of a project are smaller than the ones of the game (0.587 and 0.881 times) and fade under the horizon. Shader packs that draw their own do not see these curves; Complementary takes all but the opacity, and hides a sun with a strong color.
- Told as lost: colors of the sunlight and the biome, pictures of the sun and the moon, volumetric fog, and shape and picture of the clouds.
- With a shader pack, the picture is not drawn, and the rest is only seen if the pack asks the game for it. **Not looked at.** IRL CAL does not touch the sky.

### ✅ MI14 — New camera effects and `.miframes`

- Swirl, inverted color, pixel sorting, cartoon and camera outline, as effects of `EffectsClip`.
- `.miframes`: a saved piece of animation, pasted on the chosen replay or bone.

How it ended:

| Class | Role |
|---|---|
| `ui/film/effects/DrawnLookShader`, `PixelSortShader`, `SwirlShader` (new) | The effects. The inverted color is one more step of `ColorGradeShader` |
| `domain/mineimator/MineimatorFrames` (new) | Reads the file as a project where only the model is |
| `film/project/MineimatorFramesFile` (new) | Puts what comes out of it on the tracks of a replay |
| `ui/film/replays/MineimatorFramesActions` (new) | The entry in the menu of the tracks of a model |

- **MICB keeps the swirl but never draws it.** CML has the effect for its own use, and the import neither writes it nor tells it as lost.
- **The color of the outline is a number with the blue first**, as the one of the black bars, and not a text as the other colors.
- **The pixel sorting counts pixels**, there and here: it only looks the same when the video has the size of the project.
- In MICB what shines has a weaker outline. The picture of CML does not keep what shines, so there the line is whole.
- **The keyframes go from the cursor on**, on a model of Mine-imator or on the ones of Steve and Alex, whose bones have other names and joints. The ones of a file of only one object go to the bone of the clicked track, or to the whole model.
- The files with formats before 35 are refused. **Most of the walks and runs that come with Mine-imator are older**: they have to be saved again with MICB.
- Pasted on the model of an import, the tracks are the same as the ones of a project with those keyframes. On an own Steve the pose is the same, and the size is the one of the player.

## 4. Out

Ray tracing, ambient occlusion, tone mapping, reflections, liquids, glass, volumes, plugins, 360° cameras and light groups. They belong to the renderer of Mine-imator, and here the light is the one of the game or the shader pack. MI8 names them in the report.

## 5. Checks

- `tools/check_mineimator_import.py` grows with each phase; no new script unless a silent break would be costly.
- **Whole projects against MICB**, side by side, at the end of each phase: MI7 asked for it and it was never done. The comparison of models found two real mistakes that no check saw. It opens the game in an isolated folder (question Q1).
- Everything drawn is looked at with and without a shader pack.

## 6. Risks

- **The sky of the world changes** while an imported film plays. The clip is separate, so it can be deleted.
- **Films imported before** do not change: only a new import has what these phases add.
- **`LabelForm`, sky and effects touch the core**, not only the import: their new values are off by default, so a film without them is saved and drawn as before.
- **`MineimatorEffects` and `MineimatorAssets`** grow; what is new goes in classes of its own to stay below 800 lines.

## 7. Questions

| # | Question | Recommendation |
|---|---|---|
| Q1 | May the game be opened to compare at the end of each phase, in an isolated folder that closes itself? | Yes, as was done with the models |
| Q2 | Should every import bring its time of day, also when the project has the default one (9:00)? | Yes: it is what the project shows |
| Q3 | Physics: baked keyframes, or the bone physics of CML? | Baked: the same motion every time |
| Q4 | Sceneries of a world without a file (`fromworld`): a reader of region files, or only the report? | Only the report: MICB already writes a `.schem` |
