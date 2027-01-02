# Rig controls

> **Since 2027-01-01 a bone that looks and a chain over a curve are constraints** (Look At and Spline IK), and not modes of the IK: see CN7b in [constraint-modifiers-blueprint.md](constraint-modifiers-blueprint.md). What this document says of the modes, `LookSolver`, `CurveChainApplier` and `ik_curves` is history. The eye controls of `ik_looks`, the drivers and the presets are as it says.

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

The preset format is the one of the IK (`BoneIKIO`): the chains have `mode`, `look`, `points` and `color`, and `drivers` and `controllers` are maps next to them.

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

## Controls of the body (2026-12-30)

- **Turning them on** (`RigControls`): one toggle in the IK panel. It takes the first preset of the model that fits it (`ik_bends`, `ik_bend_models`, `ik`, `ik_no_bends`, `face_controls`), leaving out the chains whose bones are missing, or makes the chains from the names `*_end`, `controller_*` and `pole_*`. A preset does not fit when it folds a limb that cannot, or when two of its chains share a bone. What the form already has stays.
- **Hips:** no new bone. The mark is on the lowest bone that carries every chain and none of their targets, so the feet stay when it moves (`anchor_low` in the player models).
- **Head:** `controller_head` in the eight player models, with a chain that looks at it in the three presets, off. It keeps where the head looks, not its tilt.
- **Sides** (`ControlNames`): left, right and center by the name of the bone, blue, red and yellow; and, in an option of its own (`ValueIKDebug.limbShapes`), a ring for a foot and a square for a hand. Both are off by default since 2026-12-31, so the marks have the color and the shape that were chosen for them.
- **Taking them to the pose** (`ControlSnap`): in the IK panel and in the menu of the pose editor. It undoes the softness of the solvers, but not all of it for a straight limb: its control would go 3 px below the foot, which would sink that much when the hips go down. So a straight leg moves 0.04 px and a bent one 0.001 px at most (24,000 random poses over the eight models).
- **Each eye:** `controller_<eye>`, 4 pixels beyond it, next to the one for both. The drivers of the second one are `shared`: their limits are for the sum of the drivers of the same channel up to there, so an eye closed with both controls does not close twice.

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

## Colors and controllers (2026-12-30)

For every model form, cubic or not. They only change the marks of the editors: neither the solving nor what the game draws.

| | What it does | Saved in |
|---|---|---|
| Target color | The mark of the target of a chain, its line and the points of its curve have a color of their own | `ik_target_color` |
| Show as a controller | A bone gets a square mark to click, though no chain goes after it (the hip) | `bone_controller`, `bone_controller_color` |

- Without a color (`FormBone.NO_COLOR`) a mark has the common one of the settings of the overlay, where the controllers have a row of their own. So the scenes made before look the same.
- When some chains go after the same bone, a color of its own wins over the common one. A bone that is also a controller has the mark of the controller.
- **With the colors by side** (`ValueIKDebug.sides`, see "Controls of the body"): the color a bone has of its own wins, then the one of its side, then the common one. A bone shown as a controller keeps the color of the controllers, and replaces the ring of the hips when they are the same bone.
- The names are the ones of BBS FS, so its films bring them. FS always writes a color; the converter drops the ones it gives by default.
- As with the other marks, they are drawn with the overlay of the IK on. In the list of bones a controller has a green dot.
- The presets of `player/steve` and of the emoticons have the colors of FS (left blue, right red, arms lighter, torso yellow) and the hip as a controller: `anchor_low` and `body`. The preset `ik` of `player/steve` went from the old format to the current one, with `classic` written in each chain. It is called `ik_bend_models` now: its limbs have three bones, and in a model without elbows and knees the third one is the torso or the hip, which both sides share, so a hand pulled the body and the other arm. A form does not keep the name of its preset.

Checked without the game: the presets and the forms read back the same, a preset gives the same chains as before without its marks, and a preset with none clears them. The conversions of FS, BBS 2 and CML 2 pass.

- [ ] In game: the colors and the square of the hip, their click in the form editor and in a film, the color pickers of the panel, and the list of bones.

## Jumps of a limb with a pole (2026-12-30)

With the presets of the IK, the arms and the legs of the emoticons jumped some times in each loop of the idle: 4 degrees from one frame to the next. It was the solver, not the controls: any chain of two bones and a pole had it, cubic ones too.

- **Cause:** `breakExtension` used the formula for a straight limb (99.9% of its reach) and the iterations for the rest. The iterations start from the pose and end with the elbow up to 0.3 px out of the plane of the pole, so crossing that line moved it.
- **Another one, in the same formula:** the side that sets the turn of the first bone about itself changed its sign when the bone was square to the way to the hand, and the arm turned around.
- **Now:** `IKTreePrePose.solveLimb` solves two bones that turn freely, with a pole, always with the formula, with no iterations nor last turn to the pole after it. A tip that copies the turn of its target goes the old way.
- **Changes in scenes that exist:** the elbow or the knee goes exactly to the pole, a few tenths of a pixel from where it was.

Measured without the game, in steps of 0.25 ticks: the idle turns 0.06 degrees at most (4 before). An arm that folds from straight to the shoulder reaches the target within 0.0001 px (1.28 before), with 121 brusque steps of 120,000 (1,494 before): the pole in line with the arm, or the hand nearer to the shoulder than the two bones allow.

- [ ] In game: the idle and some emotes with the presets, in an emoticon and in a cubic model.

Left, all from before:

- The turn of the first bone about itself comes from the pose of the animation (`poleMaterialUp`), and flips when the animation raises the arm toward the pole. Of the 85 stock animations without `emote_bongo_cat`, 984 brusque steps are left (5,458 before); with the side of the rest pose they would be 195, but the bone would not follow the twist of the animation any more.
- `emote_bongo_cat` keeps its jumps in both cases (about 2,000). Not studied.
- "Rotation follows target" is unstable in a limb almost straight. Off by default.
- Chains of three bones or more still change of way at 99.9% of their reach.

## After comparing with BBS 2 (2026-12-30)

- **Stretch of the skinned models:** a part of it went to the end of the chain, which draws nothing, and the leg of an emoticon stretched half. `StretchBones` gives it to the bones that are seen, for both solvers and for squash, and the bones out of any chain (the hand) go with the one they hang from.
- **Depenetrate** of BBS 2 is our squash: in a chain of length 2 they differ in 0.14 px at most. With more bones BBS 2 moves the whole limb back, and squash slides the bones into each other. A film or a preset of BBS 2 keeps it as squash, with a notice for the longer chains, and keeps its controllers and colors (`BoneIKIO`).
- **Marks:** no dark border by default (a button in the look of the overlay brings it back, also for the points of the paths), and bigger: 6 px the target, 4.5 the pole, 6.5 the controller. In settings saved before, only the sizes that nobody changed grow (`ValueIKDebug.fromData`).
- **Chains that are not edited** are seen at 50% of the opacity of the overlay (`ValueIKDebug.unselected`, in the menu of its look; 0 hides them). The editors say which bone is edited in `ModelForm.editedBone`, which is not saved: the form editor from its panel, the film from its keyframes (`EditedBones`). With a bone of no chain, all are seen whole.
- Not taken: the bones of BBS 2 whose cubes are the control to click ("phantom"), and the limits of the bone inside the solving (the joint freedom does it).

Checked without the game: the sole and the hand reach a target 2 and 4 px out of reach, with both solvers, in both kinds of emoticon.

- [ ] In game: stretched legs and arms with armor and a held item; the marks with and without border, and faded, in the form editor and in a film.

## One bone for every panel of the form editor (2026-12-30)

- `UIForm` owns the bone that is edited (`IBoneSelectionHost`). A click in the viewport or in the list of a panel goes through `UIForm.selectBone`, which tells every other panel (`UIFormPanel.pickBone`), open or not. The limb of a modifier is not one of them: a click would change what the modifier does.
- A click in the viewport no longer makes the editor of the same form again, so its panel stays. For another form, the panel of the same kind is opened when it has one.
- The gizmo works with the panel of its fields closed: a closed panel is in no window, and the drag needs one, so the transform takes it from the form editor (`UIPropTransform.setStand`). `UIGizmoHotkeys` gives it the keys meanwhile, but not with Ctrl or Alt held.
- General puts the gizmo on the form, the panels with a list of bones on the bone, and the rest leave it where it is. The button of the toolbar changes it without changing the panel. Undo keeps it.

- [ ] In game: a click on a bone from each panel, in a model, a mob, a path and a nested form; the gizmo and G, S and R from IK, General and Modifiers; undo from there; Ctrl + C in the list of forms; many bones selected in Pose.

## Dragging a bone at once, and a thinner gizmo (2026-12-30)

- Not in BBS 2 nor in BBS FS (dev): there a press picks a bone and a second one drags it. What they have is a bigger rotation sphere, that turns the bone that was already selected. Ours keeps its size, with their threshold of 4 px.
- **Direct drag** (`gizmoDirectDrag`, on): the host picks the bone with the press and tells `GizmoInteraction.grab`. When the cursor moves 4 px, and the gizmo was drawn on the new bone, the drag starts. `GizmoViewport.getGrip` says whether the bone under the cursor is the one of the gizmo: another one is not left to the rotation sphere.
- What it does: targets, poles, controllers and points move with the cursor (`IKHandles`); the rest does what the mode of the gizmo shows (move, scale, and turn in the others). With Ctrl, Shift or Alt a press only picks. In a film it needs a keyframe to edit. The marked bones filter is kept.
- **Centre:** a hollow circle instead of the cube, which hid the marks of the IK. All of its inside grabs.
- **Thickness:** 0.7 by default instead of 1.2, with the hitbox raised so the handles are as easy to grab (`BBSSettings.migrateGizmoThickness`, once, only for who had the old default). The arrows keep their width.

- [ ] In game: press and drag a bone and an IK control in the form editor, its states and a film (also in a second view); a plain click moves nothing; undo is one step; the circle with a target inside, in each mode of the gizmo.

## The gizmo on the solved pose (2026-12-30)

- `ModelFormRenderer.collectMatrices` stopped at the pose, and now it applies the IK and the limits of the bones too, as BBS 2 and BBS FS do. The gizmo stands on the drawn bone, and so do the ones that read the same matrices: anchors, trackers, ropes and the particles of a modifier. The physics stay out, as they only go on from what was drawn.
- A drag is measured on the pose alone (`MatrixCache.unsolved`): with the IK, a foot held by its target does not move whatever its values are, and the measure cannot be inverted. `GizmoDrag.turnToDrawn` turns it to the frame that is drawn.

Checked without the game in an emoticon with its legs and arms bent: the gizmo was up to 7.7 px away from the bone. What a drag measures is exact in the bones the IK carries, and stays usable in the ones it holds.

- [ ] In game: the gizmo on a knee, a foot and a hand with IK, in the form editor, its states and a film; dragging the hand and what hangs from it; a replay anchored to a hand with IK.

## The message of what is being moved (2026-12-30)

- "Translate / X / Parent" was drawn over the fields of the transform, where it covered them and was cut with the panel. It is drawn now by the layer that every edit puts over the window (`TransformGesture`), so it is the same in all the editors, also for what has no fields: the replay and the camera.
- It goes at the top of the view, centered, as in BBS 2. Each viewport tells its place (`GizmoViewport.getFreeArea`, `TransformGesture.showIn`); with none, or in another window, it is the one of the window.
- Its cards are more solid. While something is moved, the name of the bone under the cursor is not drawn, as the values go there.

- [ ] In game: the message with the gizmo and with G, S and R, in the form editor and its states, a film (also a second view, a replay and the camera), a model block and the model editor; with numbers typed in; and with the fields in another window.

## The folds of the simple emoticons (2027-01-02)

- The `_simple` emoticons have one ring of vertices in each elbow, knee and waist, which is tilted by how much the joint folds (`BOBJModelSimpleVAO`, and `ArmorHinge` for what they wear). It was read from the pose, where the IK and the constraints write nothing, so the limb folded with the ring of a straight one.
- It is read now from the turn the bone ends with (`BOBJBone.getFold`). Without IK nor constraints on the bone it is the one of the pose, as before.
- No preset could fix it: a preset has the chains, and the fold changes in each frame.

- [ ] In game: an elbow, a knee and the waist folded with the presets `ik` and `ik_legs`, in both simple emoticons, with and without armor.
