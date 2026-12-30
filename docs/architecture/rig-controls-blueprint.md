# Rig controls

Three ways to pose a model with a few controls instead of bone by bone. All are off by default and live in the form, next to its IK
(`FormBone`), so a scene that does not use them does not change.

## 1. What there is

| | What it does | Saved in |
|---|---|---|
| Look at the target | A bone slides over the face, or turns, toward its target | `ik_mode` = `look`, `ik_look` |
| Follow a curve | A chain goes over a curve through some points | `ik_mode` = `curve`, `ik_points` |
| Copy another bone | A number of the pose of the control, multiplied and limited, is added to one of the bone | `drivers` |

The first two use the slot of the IK of the bone: its target, its `enabled` and its weight. That is why their weight has keyframes in the
`ik` track with nothing else to add, and why a bone has only one of them. The target is always a bone of the same model.

The preset format is the one of the IK (`BoneIKIO`): the chains have `mode`, `look` and `points`, and `drivers` is a map next to them.

## 2. Order

Pose, copied bones, chains and curves, looks, physics, limits (`ModelIKRuntime.apply`).

- The copies read every control as the pose has it before they write, so the order of the bones does not matter. A bone that copies one that copies another takes the pose of it, not the result.
- The looks go after the chains because these move the body, from the root down: an eye goes with a head that looks too.

## 3. Look at the target (`LookSolver`, `LookApplier`)

- No axis has to be chosen. The model at rest says where the front is: the direction from the bone to its target there, and the axis nearest to it. So nothing moves until the target does.
- **Slide:** the change of the direction, times the strength in pixels, kept between the limits of each side. The limits are in the numbers of the pose of the bone, where the X of a cubic model goes the other way. The place of the pose along the front is kept.
- A target behind counts as one at the side; without that, the eye would go back to the middle.
- Two eyes converge on a near target and spread a little for a far one, as each looks from its own place.
- **Turn:** the smallest turn from the direction at rest, up to the angle limit.

## 4. Follow a curve (`CurveChainSolver`, `CurveChainApplier`)

- The curve is a centripetal Catmull-Rom from the root of the chain, through the points, to the target. That kind makes no loops where two points are near.
- **Bones that keep their size:** each joint is the first place of the curve as far as the bone is long. The chain can end before the curve, or go on straight after it.
- **Stretched:** each bone takes the part of the curve that it is of the chain, and scales. One scale for the whole chain was tried first and dropped: in tight curves the chain jumped with a change of 0.02 px.
- Each bone turns as little as possible from the one above, so the chain does not twist by itself. The pole and its angle turn all of it.
- When another chain or the physics has some of its bones, the panel warns. With another chain, both go to the solver of the trees.

## 5. Bones for them (`RigBones`)

`ik_looks` and `ik_curves` in the config of a model add the controls when it loads, never to its file (see
[MODEL_CONFIG.md](../MODEL_CONFIG.md)). The model editor has them in the section of the bends (`UIModelRigBones`). The pupils are known by
their name: the pair nearest to the root of bones named pupil or iris, or inside one named so, at the same distance of the middle.

The four eye models of the mod have them, and the preset `face_controls` (in `player/eyes` and `player/eyes_1px`; `eyes_31` and `eyes_31_1px` share
them): the look control moves the pupils as far as their `look_*` poses, and the face control closes the eyelids as the pose `closed`
when it goes 4 pixels down, lifts the eyebrows when it goes up and tilts them when it goes to a side.

## 6. What was checked without the game

With temporary fixtures, not kept:

- 20,000 random curves: the bones keep their length within 0.001%, and the stretched ones end at the last point.
- Three imported `.mimodel` characters of 130 to 343 parts: creating the controls moves no bone, at rest nothing moves, and the pupils stay in their limits. A chain of 25 bones, 2,000 random poses: stretched, it misses the last point by 0.004 px at worst and a change of 0.02 px never turns a bone more than 0.13 rad. With its size kept, 0 to 2 of 2,000 of those changes make it jump, where a curve comes back near itself.
- The four eye models: `closed`, `look_left` and `look_right` are the same as their poses; `look_up` and `look_down` differ in 0.18 px sideways.
- A made-up BOBJ skeleton of 18 bones: looks, copies and curves work the same there. No BOBJ model gets controls made for it; it has to bring its own, as the emoticons do (see the end).
- About 0.05 to 0.15 ms for each draw of a character, most of it walking its bones.

## 7. Left

- [x] In game: the preset `face_controls` with and without shaders, the 3D markers of the controls and their picking.
- [x] In game: a tail over a curve.
- [ ] In game: the keyframes of a curve and its copies in a Trail.
- Not in this series: blinking by itself, the mouth from the audio, targets in another actor, hiding a pupil outside the eye, and curves that stay editable when a Mine-imator project is imported.

## Controls on the screen

As in Mine-imator, the controls are flat dots and thin lines with one size on the screen (`ScreenMarks`), not solids of the size of the model: the old ones hid the face when the camera came near. A click takes a dot from 4 pixels around it. They are drawn only with an editor open, and not in a shadow pass or in a video. Their sizes are saved in pixels under other keys (`pixels`, `mark`, `alpha`), so the ones saved for the old marks are not read. The physics overlay keeps its solids.

The panel shows what each case needs: only the target until there is one, the angle next to the pole, and no length for a limb that folds.

## Checked in the game and against Mine-imator (2026-12-28)

Emily, Neuro and Evil, drawn by the game and by the Rust build of Mine-imator with the same camera: at rest, in a pose with bends, and Emily with IK. The silhouettes share 98% to 99% in the 17 views; the rest is the edge of the lines. The rigs were seen in the world without shaders and with Complementary Reimagined.

- **Parts hidden by the file came back.** Since `fe3f6d249`, `ModelGroup.reset` shows every bone, also the ones that a `.miobject` hides: the tail and the open mouth of Neuro. The imported bones now go back to what their file says.
- A pose can hide a part but not show one that its file hides, so `tail_curve` does nothing to be seen until the tail is made visible in the file.
- A turn of a pose is in the axes of the model, not in the ones of a part that is turned at rest. The project importer already converts them.

### Eyelids of the imported models

The eye of these models is a hole: a mask that is not seen opens the face over the iris. A preset closes the mask and the lashes, and does not put the lashes over the open eye.

### Scale of the imported parts

- A part is scaled along its own axes at rest, as in Mine-imator (`ModelGroup.scaleAxes`), and not along the ones of the model: the face of Neuro leans 2.5 degrees, and its lid came out of the face when the eye was squashed. The project importer solves its bones along the same axes.
- `inherit.scale` of a `.miobject` is read (`ModelGroup.inheritsScale`): the part keeps its size when the one above is scaled, and its place still follows it.
- Still different: with a turn and an uneven scale on the same part, Mine-imator scales after the turn, which skews the part, and a bone scales before it.

## IK of the emoticons (2026-12-30)

The four emoticons bring the bones and the presets of the IK, taken from the `dev` branch of [BBS FS](https://github.com/Wemppy4/bbs-fs) (MIT, see `licenses/bbs-fs.md`).

- **Bones:** an end, a controller and a pole for each arm, each leg and the torso (15), with the names of the player models. They go after the ones that were there, so the indices of the weights do not change, and they move no vertex.
- **Presets:** `ik` (all) and `ik_legs`, in `emoticons/steve/ik_presets.json`. The other three share them with `pose_group`, which also makes them share the saved poses, the shape keys and the bone categories. What was saved for one of them stays in the `poses.json` of its folder, but it is not listed any more.
- **`body`** is not hidden any more: it is the hip. Moving it leaves the feet where their controllers are.
- **Cache of the models:** the cache of the disk does not notice a change in a model inside the jar. `ModelDiskCache.BOBJ_MODEL_TAG` has to be raised with one, or the players keep the old bones.
- **Camera inside a limb:** `BOBJBoneBoxes` goes from the arm to the hand while there is no branch. A bone with nothing to draw does not count as one.

Checked without the game, 3,000 random poses for each preset and model: a hand or a foot ends within 0.05 px of its controller, 0.22 px when the limb is almost straight (the default softness), and elbows and knees point to their poles. Applying a preset at rest bends a straight limb a little (1.35 px at the elbow), also from the softness.

- [ ] In game: both presets, the stock animations, worn armor and held items, with and without shaders.
- [ ] Next: a color for each target, and any bone as a control with its own mark (the hip), for every model form.
