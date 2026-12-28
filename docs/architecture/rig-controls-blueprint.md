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
- A made-up BOBJ skeleton of 18 bones: looks, copies and curves work the same there. No BOBJ model gets controls made for it; it has to bring its own.
- About 0.05 to 0.15 ms for each draw of a character, most of it walking its bones.

## 7. Left

- [x] In game: the preset `face_controls` with and without shaders, the 3D markers of the controls and their picking.
- [x] In game: a tail over a curve.
- [ ] In game: the keyframes of a curve and its copies in a Trail.
- Not in this series: blinking by itself, the mouth from the audio, targets in another actor, hiding a pupil outside the eye, and curves that stay editable when a Mine-imator project is imported.
