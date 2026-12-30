# Film look tools — blueprint (LK1 to LK8)

> **Status:** approved on 2026-12-30. LK1 to LK8 are done. One depth of field, a review of the effects clip, spring, basic shapes, 3D text, wind, rounded edges and 360° video. The ideas come from Mine-imator Community Build; nothing is copied from it. Particle magnets are left out: a modifier covers them.

## 1. Findings

**Effects clip**

- **Two depths of field.** `dof` (`cinematic_depth.fsh`) and `focus` (`camera_focus.fsh`, real lens) are both in the list, run one after the other, and the comment in `EffectsClip` says that the old one was kept for old films. The import of Mine-imator still writes the old one.
- **The old distance is not in blocks.** Its number goes from 0 to 1 and is read with a far plane of 160 blocks that is not the one of the game. So the same number is a different place with another render distance. The underwater, the halftone and the impact have the same mistake.
- **Some sizes are in pixels** (pixelate, cartoon, pixel sort, the edges of the impact, the shift of the halftone, the old blur): a film looks different at 1080p and at 4K.
- **Missing** next to Mine-imator: dirt on the lens and a film tone curve.
- The scene arrives with the colors already limited from 0 to 1. A tone curve can change the look, but cannot bring back a sky that is already white.

**The rest**

- `modifiers/motion` already gives where a form or a bone was at any past moment, by evaluating the film. A spring needs just that.
- `modifiers/geometry` deforms any form without knowing which one it is. Wind is one more deform.
- `WindControl` only moves bones with physics.
- `MineimatorShapes` already makes the cube, sphere, cone, cylinder, torus and plane, as the text of an OBJ.
- `ExtrudedFormRenderer` already finds the edges of a picture to give it thickness. `LabelFormRenderer` is at 794 lines: what is new goes in another class.
- **Rounded edges have no base.** [Section 17](smear-frames-and-motion-lines-blueprint.md) lists what is missing: triangles and a normal per vertex in the cubic renderers, and an answer for the bends and the outlines. BBS FS had them and took them out.
- Nothing draws the scene in several directions for one frame.

## 2. Phases

Each one compiles, is checked without the game and is a commit of its own. New texts in the 22 languages.

### LK1 — One depth of field

- `focus` stays, with the name "Depth of field". The group `dof` and its part of `cinematic_depth.fsh` are removed; the underwater stays there.
- New `focus.sharp`: blocks around the focus that stay sharp, 0 by default. It is the one good thing the old one had.
- `FocusMigration` (new, pure) runs when a clip is read, from a film or from a preset:
  - The distance becomes blocks: `160 / (1 / d - 1 + 160 / 768)`, which is what the old shader did at 12 chunks. The range becomes `focus.sharp`, and the aperture is the one that blurs as much at the end of the old fade.
  - Keyframes keep their times and easing. Autofocus and the switch of the group are kept.
  - If the clip already used `focus`, that one wins and the old one is dropped.
  - Modifiers bound to `dof.strength` and `dof.autofocus` are bound to the new ones. The ones on the distance or the range have other units: they are dropped with a line in the log.
- The import of Mine-imator writes blocks directly.

### LK2 — Effects clip

- **Dirt on the lens:** a picture (one of ours, or any texture) that shines where the bloom does. Strength, size and tint.
- **Film tone:** a curve to choose (soft film, strong film, neutral) and how much of it, before the color grading.
- Underwater, halftone and impact read the depth with the real projection. At 12 chunks they look as now.
- **The size no longer depends on the resolution** in new clips: pixels are the ones of a picture 1080 high. Old clips keep theirs.

### LK3 — Spring

A modifier, for the whole form or for the chosen limbs.

- The place, the turn and the size go after the original with delay and bounce. Speed, bounce, how much on each axis and a limit of distance.
- **No state.** A spring is the sum of where the original was, each moment with its weight; the weights fade, so a window is enough. The same tick gives the same picture in the editor, after a jump and in the video, at any frame rate.
- It goes after the past motion that the smear uses. Bones with physics cannot be evaluated in the past: the spring uses the pose before the physics.

### LK4 — Basic shapes

A new form, **Shape**: cube, sphere, cylinder, cone, ring and plane.

- `forms/shape/ShapeMesh` (new, pure), taken out of `MineimatorShapes`, which will use it.
- Detail, smooth or flat, texture with repeat and offset, color. All of them with keyframes, but the kind.
- Color, geometry and outline modifiers work on it. The shapes of an imported project arrive as this form.

### LK5 — 3D text

- `LabelForm`: thickness and color of the sides, 0 by default. With 0 it is drawn as now.
- The sides follow the shape of each letter in the picture of its font, so it works with the fonts of the game, custom ones and right-to-left text.
- It keeps the styles and the animation by letters. The outline goes around the front.

### LK6 — Wind

A modifier that sways the form without bones: strength, direction, speed, gusts, and the height from which it moves (a plant stays on the ground, a cape on its shoulders). With the scope of limbs it moves only hair or clothes.

- It depends on the tick and the place in the world: two plants do not move alike, and the video is always the same.

### LK7 — Rounded edges

Only for the cubes of cubic models and for the cube of LK4. Size and segments, saved in the form, without keyframes.

- **LK7a:** the renderers take a normal per vertex. Triangles were not needed: a rounded cube is made of faces of 4 corners. Nothing changes on the screen, checked with pictures.
- **LK7b:** the rounded cube, kept once for each size. The faces that a bend cuts stay sharp, and the texture does not stretch. Later it was moved from the options of the form to a modifier, for every form made of boxes. See [how-to-rounded-edges.md](how-to-rounded-edges.md).

### LK8 — 360° video (only if the test goes well)

- **First a test:** one scene drawn in six directions, joined with the `v360` filter of FFmpeg, with and without shaders. Then you decide.
- Known limits: six times slower; effects that depend on the edges of the picture (vignette, bars, distortion, subtitles) make no sense in it; shader packs that mix frames or measure the light of the picture can show the joins.
- **Built** after the test, as an option of the video settings. See [how-to-panorama-video.md](how-to-panorama-video.md).

## 3. Order

LK1, LK2, LK3, LK4, LK5, LK6, LK7, LK8. LK4 goes before LK5 and LK7, which use part of it. LK7 is the most expensive one with the most risk, and nothing depends on it.

## 4. Checks

Outside the repository unless said:

- **LK1:** old clips with and without keyframes, both blurs at once, and saving and reading twice. This one **stays** as a check: it is saved data. The blur of old and new on the same picture, side by side.
- **LK3:** the same result at 30, 60 and 240 fps, and after a jump; against the exact formula of a spring.
- **LK4:** the shapes are the ones the import made before. **LK5:** closed letters, with holes and without gaps.
- **LK6:** what is under the height does not move. **LK7a:** the same pixels as before.
- In the game, only when asked.

## 5. Questions

| | Question | Recommendation |
|---|---|---|
| Q1 | Old films with the old blur will look close, not the same. Convert them? | Yes: with one blur there is no other way |
| Q2 | Sizes that do not depend on the resolution: in all clips or only in new ones? | Only in new ones, so no film changes |
| Q3 | 360° video | Test first |
