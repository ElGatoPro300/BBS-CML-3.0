# Constraint modifiers — blueprint (CN series)

> **Status:** written and signed off 2026-12-31. All the phases are written by 2027-01-01 (section 5); CN1c and the ones after it are not checked in game. The same day: parity with Blender reviewed (section 2) and the handles of the points added (CN8). After CN1b: the constraints get a place of their own in the editors (section 4.6) and the rotation limits become one of them (CN6).
> **Depends on:** paths, links and the tracks of the points ([scene-tools-blueprint.md](scene-tools-blueprint.md), ST2, ST4, PP), and [how-to-modifier.md](how-to-modifier.md).

## 1. Problem

What Blender does with constraints is here in four places, each with its own way to work:

| What the user wants | Where it is now | What is wrong |
|---|---|---|
| Go along a path | The anchor, and a progress track that appears by itself | Only a whole replay, only in a film |
| Lay a tail on a curve | IK chains, mode "Follow a curve" | The points are bones made in the model editor; at least 3 bones; another kind of curve |
| Look at something | IK chains, mode "Look at the target", and a link between actors | Two systems. The first one slides 1 pixel by default, so it seems to do nothing |
| Copy the place, the turn or the size of another actor | A menu of the replay list, "Link to another actor" | Only a whole replay, only in a film, one of each kind |

Besides, a path is slow to make: its points are added one by one with a button and then moved, and the curve does not go through them.

## 2. What Blender does

From its [manual](https://docs.blender.org/manual/en/latest/). Only the ideas are used, nothing is copied.

- **There is one kind of curve**, an object. Whatever needs a curve points to one: [Follow Path](https://docs.blender.org/manual/en/latest/animation/constraints/relationship/follow_path.html) to travel, [Spline IK](https://docs.blender.org/manual/en/latest/animation/constraints/tracking/spline_ik.html) for bones.
- Points are drawn in the view with the [Curve Pen](https://docs.blender.org/manual/en/latest/modeling/curves/tools/pen.html).
- Constraints are a list on an object or a bone, each one with an influence.
- Spline IK ignores its position in the list, as every IK there.

How close each phase is:

| Here | In Blender |
|---|---|
| Curve through the points, attracted, straight, Bezier | Bezier with automatic handles, NURBS, Poly, Bezier |
| "Draw path" | Curve Pen, with the same clicks |
| Follow Path | Follow Path, plus the distance in blocks |
| Spline IK | Spline IK, plus "Create curve" |
| Look At | [Track To](https://docs.blender.org/manual/en/latest/animation/constraints/tracking/track_to.html), [Damped Track](https://docs.blender.org/manual/en/latest/animation/constraints/tracking/damped_track.html) and [Locked Track](https://docs.blender.org/manual/en/latest/animation/constraints/tracking/locked_track.html), as three ways of one constraint |
| Copy Location, Rotation, Scale | [The](https://docs.blender.org/manual/en/latest/animation/constraints/transform/copy_location.html) [same](https://docs.blender.org/manual/en/latest/animation/constraints/transform/copy_rotation.html) [three](https://docs.blender.org/manual/en/latest/animation/constraints/transform/copy_scale.html) |

What is different on purpose:

- **One list inside, two places to see it.** Blender keeps the constraints apart from the modifiers, and here they have their own tab and their own category in the timeline (section 4.6). They are saved in the same stack, to have its presets, folders and tracks.
- **Follow Path replaces the place** of who follows. Blender adds it to the one of the path, and here an actor at X 500 would end 500 blocks away from the curve.
- **The points are animated by their tracks**, and not by hooks.
- **Limit Rotation works on the bones of an IK chain**, where the one of Blender does not.

## 3. Decisions

| Topic | Decision |
|---|---|
| Category | **Constraints** (Spanish: Restricciones), apart from the modifiers in the form editor and in the timeline: section 4.6 |
| Types | Follow Path, Spline IK, Look At, Copy Location, Copy Rotation, Copy Scale, Limit Rotation |
| Basic IK | "Reach the target" **stays in the IK chains**. It was released in 3.0, and films, presets and emoticons use it |
| Curve | Always a **Path form**. Nothing else keeps points of its own |
| Bone limits | They become the constraint **Limit Rotation** (Spanish: Limitar rotación). The "Constraints" tab they have now stays, with its name and its icon, and becomes the one of all the constraints. This replaces the first decision, which was to rename it |
| Turning them off | The switch of the modifiers does not touch the constraints. They have one of their own, on by default: section 4.7 |
| Migration | **Yes for the rotation limits**, which were released in 3.0 with their track: section 11. None for paths, links, looks and curves: they are of 3.1, which is not released. The presets of the mod and the Mine-imator import are adapted |
| What is replaced | It is removed in the last phase, when all of its replacements work |

## 4. Shared design

### 4.1 When each constraint acts

This is the main point of the design. The pose modifiers run before the scene is known, so they cannot do it.

| Target | Moment | Where |
|---|---|---|
| A whole replay | After the anchor, where the links are applied now | `AnchorResolver`, through `ActorHold` |
| A body part | When the matrix of the part is worked out | The walk of the matrices of a form, and its drawing. Both have to give the same |
| A bone | After the IK, before the rotation limits; from CN6 on, those are one more of the list | The stage `ModelIKRuntime` → `ModelConstraintsRuntime` |

- The constraints of one target go **in the order of the list**, and each one starts from what the one before it left. The exception is Spline IK, which goes with the IK: its panel says so.
- A constraint only collects what it asks for in a table (`ConstraintTable`), as the ropes do. Who applies it is the stage of its target, and the maths are pure and shared by the three.
- The shadow of an actor, the camera trackers, the first person, the Trail, the Smear Frames and the Motion Lines read an actor through `ActorHold`. The constraints travel in it, so they are seen at any tick.

### 4.2 The target

One picker, shared by the six types: another replay, a bone or a body part of it, or a part **of the same form**.

- A replay is kept by its **uid**, as the ropes do, and not by its index: ordering or deleting replays does not change who it is.
- A target of the same form works in the form editor, in model blocks and in animation states, where there are no replays.
- The target is a track that steps. To go from one target to another little by little, two constraints cross their influence.

### 4.3 What every type has

Enabled, influence (0 to 1, a track), scopes Form and Limb, and what every modifier already has: order, folders, presets, copy and paste, variables.

### 4.4 The space

The three Copy have two choices, **target space** and **own space**, as in Blender:

| Space | Replay | Body part | Bone |
|---|---|---|---|
| **World** (default) | As it is in the scene | As it is in the scene | As it is in the scene |
| **Local** | From what its anchor and its groups give | From the bone it is on | From its rest, once its parents have moved it: what its pose says |

With both in Local, a bone copies the turn that another one makes by itself, without the one its parents give it.

### 4.5 Cycles

The guard of `AnchorResolver.Trace` stays. Two actors can look at each other: each one sees the other without its own constraints. Something that is carried by what it carries does nothing, and the panel says why.

### 4.6 Where they are seen

The constraints of a body part or a bone act after the pose modifiers, wherever they are in the list (section 4.1). So the order between a modifier and a constraint says nothing, and seeing them apart is also the truth.

**In the form editor**, two tabs with one panel:

- **Modifiers**, as now, and **Constraints**, which takes the tab of the rotation limits, with its icon (`Icons.LOCKED`) and its name. Every form has it, and not only the ones with a model.
- Both hold the same `UIModifierStackPanel`, so going from one to the other keeps the scroll, the selection and what is folded.
- Each tab shows only its own list. There was a header on top with All, Modifiers and Constraints; it was removed (2027-01-01), as the tabs do the same with the same clicks.
- The button to add says what it adds: a modifier or a constraint.

**In the timeline** the bar has **Modifiers, Constraints, Clips**, in place of Replay and Clips.

- The context menu has **Add modifier** in one and **Add constraint** in the other, each one with its own types only.
- In Constraints, the panel of the timeline takes the icon and the title of the constraints. That is what makes a second timeline unnecessary.
- The timeline of an animation state has the first two.
- The variables were only in Modifiers at first. They are in both since section 20. A rule can drive a constraint as it drives a modifier.

**For both:**

- One stack is saved, as now: nothing changes in the files. The category of a type (`ModifierUiCategory`) says which family it is of.
- **The menu to add has three categories** (2027-01-02), as Blender: **Tracking** (Look At, Spline IK), **Transform** (the three that copy, Limit Rotation) and **Relationship** (Follow Path, and Variables at the end). They took the place of a single one named Constraints. They are only of the menu: nothing of them is saved.
- **A folder is of one family**, or it would be half seen in each place. So is a preset. What is pasted goes to its own family, whatever is open.
- The picker does not mix them any more, so the tab with a tinted background that was planned is not needed.

### 4.7 Turning them off

- A new switch, **Enable constraints**, next to the one of the modifiers in the settings and on by default. Each one hides and stops its own family only.
- With the modifiers off, the tab and the category of the constraints are still there. The timeline goes away only with both off.
- `ModifiersFeatures.isEnabled()` is asked in more than twenty places as "are there modifiers". Those stay as they are, for the modifiers. The constraints are collected on their own, behind `ModifiersFeatures.areConstraintsEnabled()`, and the walk of a stack leaves out the family that is off.
- The rotation limits cannot be turned off today. With this they can, but not by turning off the modifiers.

## 5. Phases

One phase, or one part of it, for each request. In-game checks are done by the author.

| Phase | What | |
|---|---|---|
| CN1a | The curve goes through its points | ✅ checked in game |
| CN1b | "Draw path" in the form editor | ✅ checked in game |
| CN1c | "Draw path" in a film | ✅ written 2026-12-31, not checked in game |
| CN2a | The constraints apart: tab, timeline, menus and switch | ✅ written 2026-12-31, not checked in game |
| CN2b | The shared base and Follow Path on a replay | ✅ written 2026-12-31, not checked in game |
| CN2c | Follow Path on body parts and bones | ✅ written, not checked in game |
| CN3 | Spline IK, with "Create curve" | ✅ written, not checked in game |
| CN4 | Look At | ✅ written, not checked in game |
| CN5 | Copy Location, Copy Rotation, Copy Scale | ✅ written, not checked in game |
| CN6 | Limit Rotation, with the migration of the rotation limits | ✅ written, not checked in game |
| CN7a | Remove what was replaced between actors: the links and the way along a path of the anchor. The Mine-imator import makes constraints | ✅ written, not checked in game |
| CN7a+ | **Save as compatible**: a film can be saved with its limits also as 3.0 reads them (section 11) | ✅ written, not checked in game |
| CN7b | Remove what was replaced in the bones: the look and curve modes of the IK, and the faces of the models with Look At | ✅ written, not checked in game |
| CN8a | Bezier curves: handles of the points, in the form editor | ✅ written, not checked in game |
| CN8b | The handles in the keyframes of each point | ✅ written, not checked in game |

## 6. CN1 — Draw a path in the view

Only the Path form changes. There are no modifiers yet.

### 6.1 CN1a: the curve goes through its points

Today "Smooth" is a switch. On, the points only attract the curve, as in Mine-imator, so it does not pass where the user puts them. It becomes a choice of three:

| Curve | How it goes | For |
|---|---|---|
| **Through the points** | Smooth, and passes through every one | The default |
| **Attracted** | Smooth, and only the ends are on it | What "Smooth" does today. The Mine-imator import uses it |
| **Straight** | From point to point | What "Smooth" off does today |

- The maths of the first one are already here: `CurveChainSolver.getPoint` (Catmull-Rom with centripetal spacing, which makes no loops). It moves to a pure class that both use, `forms/path/PathSpline`.
- The choice is saved by its name, so CN8 adds a fourth one, **Bezier**, without changing the others.
- Each piece has its samples between its two points, so the points are samples: at even distances along the whole curve, as the other two have them, it would cut past them.
- The turn and the size go smoothly from point to point, and never past the ones of the points.
- The choice has no track, as the shape. "Smooth" had one.
- `PathCurve` gets the kind of curve in place of the boolean. The turn and the size of the points, the even speed, the closed curve and the side that is up stay as they are, and work with the three.
- **A path that exists takes the new default**, as the old one was not written in the file. The curve passes through its points instead of near them. The value `smooth` is not read (section 3, Migration). The importer writes "Attracted".
- "Create a path from its keyframes" gets better by itself: its points are places where the actor was, and now the curve passes through them.

### 6.2 CN1b: the tool, in the form editor

A switch **Draw path** over the points in the panel, and a button in the gizmo toolbar while the edited form is a Path. It is on until the button, Escape or a right click.

| In the view | Does |
|---|---|
| Click | Adds a point after the last one, or before the first one when that is the picked one. Also over the line, so drawing near the curve never inserts by mistake |
| Ctrl + click on the line | Inserts a point there, without changing where the others are |
| Press on a point and drag | Moves it, as far from the camera as it was |
| Press on nothing and drag | Turns the camera, as always. That is why a click does its work when the button is released |
| Click on a point | Picks it |
| Click on the first point with the last one picked, or on the last one with the first one picked | Closes the path. A closed path has no ends to go on from |
| Ctrl + click on a point | Removes it (two always stay) |
| Shift while adding | Snaps to half blocks |

- **Depth of a point in the air:** the plane that faces the camera and goes through the point it continues from. To draw on the floor, look from above.
- **Preview:** the next piece of the curve is drawn up to the pointer, and with Ctrl held the point that would be inserted, or the one that would be removed, is marked. A line of text says what each click does, until the path is closed.
- **A path that was not touched** still has the four points of a new form. The first click takes them away and starts from there, so nobody has to delete them.
- A path has two points at least, so after the first click both are in the same place, and the second click moves the other one.
- Turning it on picks the last point when the first one was picked, as the first one is picked when nobody chose one.
- **There is no gizmo while it is on**: it would be over the place where the next point goes. The picked point has a frame.
- Each click, or each drag, is one undo step.
- Middle button, wheel and the keys of the camera work as always.

### 6.3 CN1c: the tool, in a film

The same tool with the same clicks, over the main view of the film.

- A click puts the point **on the block** under the pointer. When there is only sky, it uses the depth of CN1b; today a click on the sky does nothing. A switch **Stick to surfaces** (on), in the bar of the gizmo while the tool is on, can be turned off to draw in the air when there is ground behind. It is only for new points: one that is dragged goes in the plane that faces the camera, as in the form editor.
- A new point goes to the form of the replay, in its rest place and not in a keyframe, as before.
- Dragging a point **with keyframes** edits the keyframe that is closest to the cursor, which goes there, as the gizmo does. No keyframe is made. One **without them** moves its rest place and makes no keyframe.
- It replaces "Add points with clicks", which is inside of the editor of a keyframe and only adds.
- Shift snaps to half blocks of the world, and not of the path, which can be anywhere.
- **Which path:** the one of the keyframe that is open, or else the first one in the form of the replay. Another replay turns the tool off.
- The camera moves as always, with its orbit, its views and the flight. While flying, the clicks are not of the tool.
- While it is on there is no gizmo in the main view, and nothing else is highlighted nor picked.
- Ctrl and Shift with a click open lists of bones in a film. While the tool is on they do what the table says.
- Not in the free views nor in the animation states: the tool opens from the form editor for those.

### 6.4 Code of CN1

| Class | Role |
|---|---|
| `forms/path/PathSpline` (new, main) | Pure: the Catmull-Rom curve, from `CurveChainSolver` |
| `forms/path/PathCurveKind` (new, main) | Through, attracted, straight |
| `forms/path/PathView` (new, main) | Pure: from the path to the screen and back, from one matrix. The depth of a point in the air comes from it |
| `forms/path/PathDrawStep` (new, main) | Pure: what a click means, its preview and the change it makes. The preview and the click use the same one, so they cannot disagree |
| `forms/path/PathHit` (new, main) | Pure: which point or which piece of the curve is under the pointer, and at which part of the piece, from the points on the screen |
| `ui/film/path/PathDrawTool` (new, client) | The clicks, the drags and what is drawn over the view. It knows nothing of the form editor nor of the film |
| `ui/film/path/PathDrawTool.Host` (new, client) | What each view gives: how the path is seen, the picked point, and how to change the points |
| `ui/forms/editors/utils/FormPathDrawHost`, `ui/film/path/FilmPathDrawHost` (new, client) | The two hosts |
| `PathPointPlacer` | Removed in CN1c |
| `ReplayViewportInput.traceBlock` | The point of the world under the pointer, without snapping it |

`UIFormEditor` (847 lines) and `UIFilmPanel` (1483) are over the limit: they only get the call that hands the click to the tool.

### 6.5 Checks of CN1

- Pure, in `actor_hold`: the curve passes through every point, open and closed; "Attracted" and "Straight" are the very same numbers as today; the bones of `CurveChainSolver` do not change; `PathHit` on points, line and nothing.
- In game: draw from zero, insert, remove, close, undo each one; the same in a film over blocks and in the air; a path inside of a body part, turned and scaled; an imported Mine-imator path looks the same; the tube and the band.

## 7. CN2 — The category and Follow Path

### CN2a: the constraints apart

- Everything of sections 4.6 and 4.7. There is no constraint yet, so the lists are empty and say what they are for.
- **The rotation limits are not lost meanwhile.** In a form with a model, the tab of the constraints has them below the list, in a section that can be folded, with the same fields, bones and presets. CN6 takes it away.
- `UIModifiersTimelineView` (830 lines), `ModifierTimelineContextActions` (806) and `ModifierTimelineAnimatableSink` (852) are over the limit: the filter by family goes in a class of its own, `ModifierFamily`, that says which modifiers are seen, and they only ask it.
- **As written:**
  - `ModifierFamily` says what a type is of and filters a list. `ModifierFamilyUi` has the icon and the texts of each family, and `UICategoryTab` is a tab of the bar of the states.
  - `ModifierFormTabs` keeps the panel of the stack and moves it to the tab that is opened. `UIModifierSection` is one family in that panel (its buttons and its list), and only the one of the tab is seen.
  - The folder editor and the order writer take a family. The modifiers of the other one keep their places in the whole order, also when something is moved from the menu of the timeline.
  - An empty folder has no modifiers to say what it is of, so a folder made in the constraints saves `family`. It is the only new thing in the files, and a folder of modifiers is saved as before.
  - The name of a folder is taken in both families, because a modifier knows its folder by the name. A preset with a name that the other family uses gets another one ("Rig 2").
  - What is added by a preset opens its own category if another one was open.
  - The switch off also stops the rotation limits, and the variables go away only with both switches off.
  - `ModifierStackWalk` leaves out the family that is off. The pose still asks for the modifiers only: CN2b collects the constraints.
  - The tab of the constraints is next to the one of the modifiers in every form, also in the models.
  - Checked in `modifier_folders`: rows, moves, folders, presets and switches of both families.
- In game: the scroll and the selection when changing between tabs, dragging in each list, folders, presets, copy and paste between forms, undo, the timeline of a film and of a state, and each switch on and off.

### CN2b: on a replay

- `IConstraintModifier`, `ConstraintTable`, the shared picker of section 4.2 and its panel section.
- Follow Path:

| Setting | |
|---|---|
| Path | The target. Only Path forms are offered |
| Progress | 0 to 1, a track. Past 1 it goes round on a closed path |
| Advance by | Progress, or **distance in blocks** (Mine-imator measures so) |
| Follow the direction | Turns with the curve |
| Forward axis, up axis | Which side of the form goes forward and which one is up |
| Use the size of the points | Off by default |
| Offset | From the place on the path, in its axes |
| Influence | From where the actor would be to the path |

- **"Go along all of it"** makes the two keyframes of the progress, as the menu of the replays does today.
- Changing of path in the middle of a film: a keyframe in Path, or two constraints that cross their influence.
- The entries of the replay list ("Create a path from its keyframes", "Keyframes from its path") are adapted to the modifier.

**As written:**

- `modifiers/constraint`: `ConstraintModifier` (target and influence), `ConstraintGoal` (the maths), `ConstraintPose`, `ConstraintTable` and its `ConstraintRequest`. `ConstraintResolver` applies them after the links, and `Form.getHold` carries them, so everything that reads an actor sees them.
- The table has a walk of its own and is not one of the capabilities of the modifiers, as it is needed before the form is drawn. The uid of the target becomes a place in the film there.
- The influence is the envelope of the modifiers with another name.
- Progress and distance are two tracks, and only the one in use is seen. The axes and the way to advance have no track.
- `UIPathTarget` is the picker of this type (only paths). CN4 and CN5 pick any replay or bone: they will use `UIMemberSelector`, as the ropes.
- A copy of a Trail reads the constraints at its own time, also when the constraint goes after the Trail or the copy keeps only its place. The points of the path are read at that time too, but the actor of the path is where it is now, as an anchor.
- "Keyframes from its path" works out the constraints as they are in each tick, writes the movement and takes them away. "Create a path from its keyframes" still makes only the path.
- The Mine-imator import still makes an anchor with a progress. It changes in CN7a, when that goes away.
- `ConstraintCheck` (`constraints`): place, distance, axes, size, offset, influence, two of them, tracks, loops and what is not there.

### CN2c: on body parts and bones

- Scope Limb. The place on the path goes to the axes of the parent of the part or the bone.
- The matrices of the form (`collectMatrices`) and the drawing have to agree: anchors, gizmos and picking read the first one.
- A target that is inside of what is moved is a cycle: it does nothing, and the panel says it.

**As written:**

- `LimbConstraints` collects what is asked for on each form of a tree: on the form itself when it is a body part (`self`, or the Form scope of its own stack) and on its bones, each with the weight of its limb. The whole replay stays in `ConstraintTable`, also with the Limb scope on the base of the root.
- **One function places a body part** (`BodyPartConstraints`), from where what it hangs from is. The drawing, the walk of the matrices, the past the Motion Lines and the Smear Frames look at, and the preview of a form all ask it through `FormRenderer#bodyPartTransform`, so they cannot disagree. The body parts of a model and of a framebuffer were collected without their Limb modifiers (a Shake on them moved what was drawn, and not its gizmo nor what was anchored to it): now they have them.
- **Bones** (`BoneConstraintApplier`): after the IK and the physics, before the limits. The place goes to the move of the pose, so what hangs from the bone goes too. A bone is turned from how it is at rest: "+Z ahead" is the side that looks ahead in the model, whatever the axes of its rig are.
- **The targets are looked for before anything is drawn** (`ConstraintTargets`, on the root of the tree), as looking for one poses other models. The ones of other actors in `FilmReaches`, with the reaches of the IK and in the order they need each other; the ones of the same form in `OwnConstraintTargets`, which poses the tree once more (`ConstraintGraph` says how many times, when a target hangs from what another constraint moves). They are kept for the frame. A form without constraints only looks at its lists.
- **A target of the same form** is kept without a replay and from the form whose stack the constraint is in (`../2`, `ConstraintMember`), so a form that brings its constraint keeps it when it becomes a body part. In a film it is picked by choosing the same replay. Its paths are found by their place in the list of body parts, as the ones of an anchor.
- A copy of a Trail measures its targets from where the copy is.
- What does nothing, and says why: a path that hangs from what it would move, also through other actors; what is in the image of a framebuffer; and the bones of mobs and the points of a path, which are not bones of a model.
- Two actors whose **parts** need each other: the first one sees the other without its constraints, as with the ones of a replay.
- The first person (hands and the parts on them) has no constraints: it is not in the scene.
- Found with the check: a path or an actor with a size turned wrong what followed it, on a replay too (CN2b), and also the view of the first person. Fixed.
- `ConstraintCheck` has the game classes now and compares the matrices the client collects with the ones expected: parts, parts of parts, paths taken along other paths, cycles, and bones of cubic and skinned models. `BodyPart` makes its entity when it is asked for, so a tree of forms can be made without the game.

## 8. CN3 — Spline IK

- Scope Limb, on the last bone of the chain. **Chain length** as in the IK chains; 1 is valid.
- It uses the curve of a Path form of the same model or of another replay. `CurveChainApplier` keeps the work on the bones; the points come from the path instead of from bones.
- Settings: curve, chain length, **stretch to the end of the curve**, start from the place of the chain or from the one of the curve, use the size of the points as thickness, twist, influence.
- **"Create curve"** makes a Path body part on the parent of the chain, with a point at each end and one for every few bones between them, already in place, and links it. The model does not move when it is created.
- A bone in a Spline IK and in an IK chain at the same time: the IK chain wins, as in Blender.
- One bone does not bend: it only points along the curve. Bending a single bone (Bendy Bones) is not in this series.

**As written:**

- `SplineIkModifier` is a constraint of the Limb scope only. What it asks for is not one pose but the ones of a chain (`SplineIkGoal`, with `ConstraintGoal#getChain`), so the stage of the constraints leaves it and `SplineIkApplier` does it **with the IK**: among its chains, the ones that hang from others after them. An arm that reaches for something goes after the back that follows a path.
- `CurveChainApplier` was not reused, as its points are bones and it stretches a bone by growing all of it; it goes away in CN7. `CurveChainSolver` is shared: it takes a curve that is made already, and says how far along each joint is.
- **The last bone has an end** (`BoneTail`): where its only child starts, or the far side of what it draws, or as long as the one above. So a chain of one bone has a direction, and the last one of a tail goes along the path too.
- **Each bone has the size it is told and no more** (`RigBone#setOwnScale`): the bones of a chain do not take the scale of the one above, so a thicker bone does not make the next one thicker, and a stretched one does not lean it. Along itself a bone grows by as much as it takes to end on the path. What hangs from the chain keeps taking the scale of its bone. The Trail bakes and the kept poses have it.
- The twist is of each bone, on top of how the chain is laid without it, and the turn of the points is added.
- **"Create curve"** (`SplineCurve`, `SplineCurveMaker`, `CurveFit`): in the form editor and in a film, over the pose that is seen. It starts with a point for every three bones and adds more only where the chain would move. The path hangs from the bone the chain hangs from, so it is not carried by it.
- The chain wins nothing over an IK chain or the physics: with a bone in common it does nothing, and the panel says it. Two Spline IK on the same bones mix by their influence, in the order of the list.
- A path that hangs from any bone of the chain is a cycle, and not only from the last one.
- The panel names the bones that go along the path, as a number does not show which ones they are.
- `ConstraintCheck`: joints over the path with their length, stretched, thick, with no influence, twisted, one bone, skinned bones, cycles, and that a curve that is created does not move the model.

## 9. CN4 — Look At

One constraint in place of the two there are.

- Target of section 4.2, forward axis, **limit of the angle**, offset, influence, and how it turns:

| Way | Turns | In Blender |
|---|---|---|
| **With an axis up** (default) | To the target, with the side that is chosen as far up as it can | Track To |
| **The least it can** | To the target, without rolling. For bones, and for what can have the target right above it | Damped Track |
| **Around one axis** | Only around the chosen one: a compass, a door, a sign that faces the camera | Locked Track |

- The forward axis cannot be the up axis nor the one it turns around: the panel does not offer it.
- Mode **Slide** for flat eyes, with its travel and limits: it is what the faces of the models use. **Turn is the default.**
- The bones above go first, as now: an eye goes with a head that looks too.
- The face controls of `steve`, `eyes` and `eyes_1px` are IK presets today. A preset of the mod has to be able to bring modifiers, or their look has to stay where it is until it can. **This is decided at the start of the phase**, after seeing how a model gives its controls.

**The faces (decided at the start of CN4):** they stay on the IK look mode until CN7, and nothing of them changes here. A model gives its controls with `ik_presets.json`, which is data of `FormBone`, and its eyes look at bones that the mod makes (`controller_look`). Changing them now would mean two ways at once, and every actor with a face would pose its model twice in each frame to find a target that is in the same model. CN7 takes the mode away, so it has to: let a preset bring constraints, and read a target that is a bone of the same model where the bones are posed, without the extra pass. The mode **Slide** is here already with the numbers of today.

**As written:**

- `LookAtModifier` and `LookAtGoal`, with `LookAtWay` (up, least, axis, slide). It works on a replay, a body part and a bone with the same maths.
- **What is up**: the up of the world for a replay, and the one of the actor for its parts and bones, so the head of someone who lies down does not roll. `ConstraintResolver` works in the axes of the world also when the matrices are turned with the view (first person).
- **The limit** is measured from where it already points, pose included, and not from the rest. 180 is no limit, and the default.
- **The offset** moves the point that is looked at, in blocks and in the axes of the target: an actor is where its feet are, and its eyes are about 1.6 above.
- **The bones above go first**, for every constraint of a bone and wherever they are in the list; the order of the list is for the ones of the same bone.
- **Targets that are not paths**: `UIConstraintTarget` is the picker, with `UIPathTarget` for paths and `UIMemberTarget` for anything (the tree of `UIMemberSelector`), and CN5 uses the second one. `ConstraintModifier#needsPath` says which one a type takes. `UIConstraintPanel` is the base of the panels. The editors of the keyframes of a target ask the constraint too.
- The camera cannot be a target, as it is not in the film as a replay: for what always faces it there is the billboard.
- `ConstraintCheck`: the four ways with every side, straight up and down, the limit, the offset, the slide, replays that look at each other, parts of the same form, a part that is not there, and a bone over another one.

## 10. CN5 — Copy Location, Copy Rotation, Copy Scale

- Three types on one base: target, target space and own space (section 4.4), axes, invert, offset, influence, and "Keep it where it is", which sets the offset so that nothing jumps.
- **How it mixes with its own.** The offset of the user is a number; this is another choice:

| Type | Choices |
|---|---|
| Copy Location | Replace (default), or add to its own |
| Copy Rotation | Replace (default), add, before its own, after its own |
| Copy Scale | Replace (default), or multiply its own |

- Copy Scale has **Even size**: one size for the three axes, with the same volume.
- The maths are those of `LinkResolver`, one goal at a time and in the order of the list. The importer adds them in the order of Mine-imator: turn, place, look, size.
- On body parts and bones too. Two of the same type mix by their influence.

**As written:**

- `CopyModifier` with three small types (`bbs:copy_location`, `bbs:copy_rotation`, `bbs:copy_scale`), one goal (`CopyGoal`), one type class and one panel (`UICopyModifierPanel`),
  told apart by `CopyKind`. `CopyMix` has the ways to mix, and each kind says which ones it has.
- **The space**: a goal that says `readsSpace` gets a `ConstraintSpace`: the axes of the world, what the constrained thing hangs from, where the target is and what the target is by itself. The
  stages work it out only for those goals. `ConstraintFrame` turns a pose into numbers and back, and has its place in double, as the world can be very far from the camera.
- **Local of a replay**: what it does on its anchor, without its groups. Without an anchor it is the same as World.
- **Local of a body part**: what its transform (and the one of its form) does on the bone it is on.
- **Local of a bone**: its pose, in the axes of the form at rest. Two bones whose rigs have other axes copy each other well. `ConstraintReading` carries it, with the turn at rest to take back;
  `BoneSpace` has both sides and `ConstraintCheck` compares them. What a bone is moved and scaled by is captured with its matrix (`MatrixCacheEntry#move`).
- **Local of a bone of a mob** is measured from the bone it hangs from, as vanilla does not tell its rest apart: a part that the game turns at rest (the body of a cow) has that turn in it.
- **The numbers of the world** on a body part or a bone are the ones of the world in a film, and the ones of the form outside one.
- **Turns by axis** go by yaw, pitch and roll (YXZ), as the links did. With the three axes and nothing inverted the turn is copied whole.
- **Invert** on a size is one over it.
- **The offset** is added to the target before mixing. The button asks the stages what it has to be (`getKept`), so it is right in every space and mix, and it takes the constraints that go before into
  account. On several limbs it is the one of the first. It says so when the constraint does nothing.
- `SeenForm` is the one that finds what is seen while a form is edited; **Create curve** uses it too.

## 11. CN6 — Limit Rotation

The rotation limits of the bones (`FormBone.constraints` and the track `constraints`), as one more constraint. It is the last one because it is the only one that was released: the others have to work first.

- Scope Limb, with as many bones as wanted: the ones with the same limits need only one. "Apply to children" is picking them in the tree.
- Limit X, Y and Z, a minimum and a maximum for each one, influence. All of them are tracks: the angles go from one to the other and the switches step, as now.
- It acts where the limits act now, after the FK, the IK and the physics, and it is one more of the list of its bone.
- The limits of the joints of an IK chain (`JointDoF`) are another thing and stay there.

**Migration**, when the data is loaded and without a setting, as `OutlineMigration` does. Nothing is written until the film or the form is saved.

| Before | After |
|---|---|
| Limits of the bones of a form | One Limit Rotation for each group of bones with the same limits, at the end of the list, in a folder "Rotation limits" |
| Track `constraints` of a replay or a state, with the limits of many bones in each keyframe | The tracks of those constraints, with the same ticks and easing. Bones share one only if they have the same limits in every keyframe |
| `constraints_presets.json` of a model, of the mod or of the user | Offered with the presets of the constraints, and turned into them when used. The file is not touched |

- Fixed ids for what is made, so loading the same data twice does not add it twice.
- The converters of BBS 2, BBS FS and CML 2 write what 3.0 had, and the load turns it into the constraint: they should need no changes, and their checks have to prove it.
- The setting "Convert BBS 2 / BBS FS / CML 2.0 films" is for those versions and has nothing to do with this.
- A film saved with 3.1 loses its limits when 3.0 opens it. The other way around, nothing is lost.
- Pure check: the same pose before and after, with static limits, with a track and between two keyframes; loading twice; a form without limits is not touched.

**As written:**

- `LimitRotationModifier` has no target, so it is not a `ConstraintModifier`: it only says what it wants, as `LimitRotationGoal`, which says with `needsTarget` that it needs none.
  Nothing of the scene is looked for because of it (`LimbConstraints#hasAny`), and it acts also where a form is not in a scene, as the limits did.
- `BoneConstraintApplier` limits the angles of the bone when its turn in the list comes: a limit that goes before another constraint of the same bone does not hold what that one does.
  With less influence the bone goes part of the way to the limit.
- **Migration** (`LimitRotationMigration`, called by `Form#fromData` and `Replay#fromData`): the limits of the bones, the track in replays and in animation states, and a state that is pasted or
  loaded from a preset. The constraints of a track do nothing without keys, so each replay and each state has its own.
- **A bone with limits of its own that some keyframes of the track do not mention:** 3.0 went back to its own limits there. The constraint with them gets a track that turns it on and off,
  and parts from the other bones if they do not need it. On the way from a keyframe that says nothing to one that does, 3.0 had the own limits for a moment and then none: now it has none from the start.
- **Equal body parts** give equal ids, so the one that is keyed gets another id, with its keys.
- Bezier keyframes become Hermite: what is not a number went that way. NURBS ones are a little different between two keyframes.
- The folder is saved with the name `Rotation limits`, and the lists show it translated (`ModifierFolderNames`).
- **Presets:** `constraints_presets.json` is offered in the panel of Limit Rotation (**Limits of the model**), and not with the other presets: they are of one model, and it is there that they are of use. It takes
  the bones too. New ones are saved as presets of constraints, as any other.
- **Removed:** `UIModelConstraintsFormPanel`, `UIBoneConstraintsKeyframeFactory`, `ValueBoneConstraints`, the value `constraints` of `ModelForm`. `FormBone.constraints` stays for what loads or
  converts old data, and is empty after that.
- **Save as compatible** (2027-01-01, asked by the user; settings, Compatibility, off by default, with the name and the place it had in 2.2): `CompatibleLimits` is the migration the other way around.
  When the editor saves a film (`FilmRepository`), the limits go also to `FormBone.constraints` and to the track `constraints`, in a copy of the film, with as few keyframes as give the same at every tick.
  - It is done in the client and in its main thread: the easings share one object, and the server saves in another thread. It also makes the setting the one of who saves.
  - 3.0 keeps the constraints, as modifiers it does not know, and the marks next to the limits (an id with a namespace in a form, a type it does not know in a track). With a mark the migration drops the
    limits, as the constraints say the same. A bone that had none and was given limits in 3.0 is converted; a change to the others is lost.
  - Not there in 3.0: partial influence (a limit is there from the half of it on), variables (they are baked), the order against other constraints, and the other constraints.
  - What the server saves by itself (the end of a recording, a film of a shared session) does not have them until the film is saved again from the editor.
- `LimitMigrationCheck` (`limit_migration`): the maths of 3.0 against the new ones, with every easing but NURBS, equal body parts with states, what the BBS 2 and BBS FS converters write, the preset of `steve`.

## 12. CN7 — Remove

| Removed | Replaced by |
|---|---|
| `Form.pathProgress`, the part of a path in the anchor, `PathFollowers` | Follow Path |
| `Form.linkTurn`, `linkPlace`, `linkLook`, `linkSize`, "Link to another actor", `ReplayLinkActions` | Look At and the three Copy |
| Modes "Follow a curve" and "Look at the target" of the IK chains, and the choice of mode | Spline IK, Look At |
| "Create curve points" of the model editor, `RigBones.MIN_CHAIN` | "Create curve" of Spline IK |
| The section of the rotation limits, `UIModelConstraintsFormPanel`, `UIBoneConstraintsKeyframeFactory` (gone with CN6) | Limit Rotation. The reader of the old data stays, for the migration |

- **Stays:** the class `ActorLink`, as "IK: reach an actor" uses it; the anchor to an actor or a bone; the drivers; the snapping to controls.
- An anchor to a Path form without a modifier stays at the origin of the path.
- The guide is a section of [how-to-modifier.md](how-to-modifier.md), and not a document of its own, as both work almost the same: what is different in a constraint (when it acts, its target, its space), and a tail in three steps, a cart on rails, two eyes that look, a held object. It starts with CN2b, when there is a base to explain.

All but the rotation limits was written by ElGatoPro300 in the last days, so it is agreed with them **before CN2b**.

**Split in two when it started (2027-01-01):** what is between actors (CN7a) and what is in the bones (CN7b) share no code, and each one is long enough for a commit of its own.

**CN7a, as written:**

- **Removed:** `Form.pathProgress`, `linkTurn`, `linkPlace`, `linkLook` and `linkSize` with their tracks, `ActorLinks`, `LinkResolver`, `PathFollowers`, `ValueActorLink`, `ReplayLinkActions`,
  `UIActorLinkKeyframeFactory`, "Link to another actor" in the menu of the replays and "Go along the path" in the anchor (Follow Path has its own).
- `ActorHold` is an anchor and its constraints. `ConstraintResolver` has what it took from `LinkResolver` to work in the axes of the world.
- **An anchor to a path** holds from where the path starts, as the one of any other form.
- **"Keyframes from the path"** in the menu of the replays works with Follow Path only.
- **The import** (`MineimatorFollower`) makes the constraints first, asks the same goals that the film will use at each frame, and records only what is left, as before. They go to the film, in the order
  of a project: turn, place, look, size.
- `ActorLink` and its factory stay for "IK: reach an actor".
- No migration: the links and the progress were never released. A film of a 3.1 in development that has them opens without them.
- `ActorHoldCheck` has the cases of the links as constraints, also with the view of a first person.

**CN7b, as written:**

- **Removed:** the modes of the chains (`IKMode`, `LookSettings`, `LookSolver`, `LookApplier`, `CurveChainApplier`, `FormBone.ikMode`, `ikLook` and `ikPoints`, their editors) and "Create curve points" of the
  model editor with `ik_curves`. The IK panel has only chains that reach their target. `CurveChainSolver` stays, for Spline IK.
- **Look At has "From the rest"** (`rest`): what looks is what points to the target when the model is at rest, and not a side. It is what the mode did, and why a face works: the control is between the two
  eyes, and with a side each eye would look a little inwards. They still cross for what is near.
- **A bone that looks at another one of its model** (`BoneConstraintApplier#isInside`) reads it where the bones are posed: nothing is posed twice for a face. It goes after whatever moves its target, wherever that
  is in the list. It works also where the form is not in a scene, as an icon. A target that is a limb that bends is still asked for as it is attached.
- **The presets of the IK bring constraints** (`RigLooks`), in `constraints`, as the data of each one without its id. "Turn on the controls" adds them, and turns off and on the ones that are there. The IK
  presets of a user have them too, and loading one takes away the ones of the controls of the model.
- The marks in the view, what can be clicked and "Move the controls to the pose" know the controls that are looked at.
- **No migration:** the modes were never released. A bone that has one in a film of a 3.1 in development loses its chain, or it would pull the whole body; turning the controls on again makes the constraint.
- "IK: reach an actor" has only chains. For eyes that look at an actor, pick the actor in the two Look At, or put a Copy Location on `controller_look`.
- Before the old code was removed, 4,000 random faces were the same with both: 0.000004 px and 0.08 degrees at most, which is rounding. `ConstraintCheck` keeps the presets of `eyes` and `steve`, the eyes at rest,
  their limits, a control that another constraint moves, and that reading the target inside of the model gives the same as posing the tree before.

## 13. CN8 — Handles

Bezier curves, for who wants more control than a curve that goes by itself through its points. It is the last phase, and nothing else needs it.

### 13.1 What it is

- A fourth curve, **Bezier**. It goes through its points, and each one has two handles, before and after it, that say where the curve comes from and goes to, and how much.
- The other three have no handles, as in Blender: "Through the points" works them out by itself, "Attracted" does not go through its points, and "Straight" has no curve to shape.
- Each point says how its handles work:

| Handles | |
|---|---|
| **Automatic** (default) | Worked out from the points next to it. Dragging one makes the point Aligned |
| **Aligned** | On one line, each one with its length. No corner |
| **Free** | Each one on its own. Makes corners |
| **Vector** | To the point next to it: straight pieces. Dragging one makes the point Free |

- **Changing the kind of curve keeps the shape** from "Through the points" to Bezier and from "Straight" to Bezier: both are Bezier curves with certain handles. "Attracted" changes, as it does not pass through its points.
- Inserting a point on the line keeps the shape too: the piece is cut in two and the handles next to it are shortened.

### 13.2 CN8a: in the form editor

- The handles of the **picked point** are drawn, and picked and dragged as a point is. All of them at once would cover the curve.
- In "Draw path", pressing to add a point and dragging before letting go pulls its handles, as in the Curve Pen. In the form editor that drag turns the camera (CN1b), so it needs a key: it is Alt. Double click on a point goes to its next kind of handles.
- In the panel of the points: the kind of handles, and the place of each one from its point.
- Reversing the path swaps the two handles of every point.

**As written:**

- **The key is Alt** (decided 2027-01-01): Ctrl inserts and removes, and Shift snaps. Alt and drag puts the point at once, and the drag pulls its two handles; the curve goes to where the pointer does, also when the path
  grows from its start.
- `PathHandles` has all the maths and `HandleKind` the four kinds. The handles were not in the keyframes yet: CN8b puts them there.
- **Automatic** is exactly the curve through the points: its pieces are Bezier curves too. Between two points that are together there is no handle, or the curve would make a loop.
- **The turn and the size** go as in the curve through the points, whatever the handles are; on a piece between two vector points, in a straight line.
- **The order of the curves** is now Through, Bezier, Straight, Attracted: the button goes around them, and Bezier has to be next to the two that it keeps the shape of. They are saved by their name, so nothing changes.
  A path whose points have handles that somebody gave keeps those when it goes to another curve and back.
- **A closed path that is straight starts between its last point and its first one**, as it did before; the other curves that go through their points start at the first one. From Straight to Bezier the shape is the same,
  and what follows a closed path moves by half of that piece.
- **In the panel** one button says what the fields and the gizmo move: the point, the handle before or the handle after. Clicking a handle in the view does the same. A handle has no turn nor size.
- The button to add a point after another one cuts the piece in two, as Ctrl and click on the line: both keep the shape.
- Only the point that is edited in the form editor has its handles in the view and in the list of bones (`PathForm.editedPoint`).
- `ActorHoldCheck`: 60 random paths, open and closed, with points that are together: the change from the two other curves, aligned handles, a point more anywhere, saving, and turning the path around.

### 13.3 CN8b: in the keyframes

- **The handles go in the keyframe of the point**, in the track it has now, `points/<id>/point`. There are no new tracks: a keyframe says the place, the turn, the size and the two handles, with one easing for all.
- They are kept **from the point**, so moving a point, or a Shake on it, takes its handles along.
- The kind of handles is of the form, not of the keyframe, as in Blender. An automatic or a vector point works them out at every tick from where its neighbours are, so a path with moving points needs no handles.
- Between two keyframes of an aligned point, both handles are put back on one line, as mixing two lines does not give one.
- In a film, dragging a handle edits the keyframe at the cursor, with the rules of CN1c.
- They have no curves of their own in the graph editor: they follow the easing of the keyframe.

**As written:**

- The value of a point, in the form and in its keyframes, is a `PathPointTransform`, and its track has the type `path_point`. **A track saved as a transform is read**: it takes the new type when it is used
  (`KeyframeChannel#convert`), and its keyframes say nothing of the handles.
- **A keyframe that says nothing of the handles has the ones of the form.** The first time a handle is moved in a track, all its keyframes get the ones they had, or they would jump between the two.
- **Another kind of handles changes all the keyframes of the point** (`PathPointKeys#prepare`): each one gets the handles the curve had at its tick, so nothing moves. Dragging an automatic handle does it too, as it
  becomes aligned. Cutting a piece does the same with the two points next to it: the curve stays at the cursor and at their keyframes, and between them it can change a little, as the new point has no keyframes.
- **Several keyframes picked at once** move the same handle as much, as they do with the place.
- **A path that is turned around does not touch its keyframes**: each point knows that its handles are the other way (`turned`, in the form).
- The panel of a keyframe has the same controls as the one of the form editor (`UIPathHandles`), also in the animation states. The gizmo goes to the handle that is picked there or in the view.
- "Draw path" in a film has the handles too, with Alt as in the form editor. A point without keyframes changes in the form, as in CN1c.
- Keyframes can still be copied between the track of a point and the one of another transform; the handles stay out.
- A keyframe that holds only some components (the one of an axis in the graph) has its own handles too.
- `ConstraintCheck#checkHandleKeyframes`: a track of before, the kinds, a handle in one keyframe and in several, no corner at any tick, a cut, turning around and saving. It is there and not in `ActorHoldCheck` because
  saving a transform needs Minecraft.

### 13.4 Code of CN8

| Class | Role |
|---|---|
| `forms/path/PathHandles` (new, main) | Pure: the handles of each kind, the change from other curves, the cut of a piece |
| `forms/path/HandleKind` (new, main) | Automatic, aligned, free, vector. A value of `ValuePathPoint`, without a track |
| `forms/path/PathPointKeys` (new, main) | The handles of the points in all the keyframes of their tracks: where they are, moving one and changing many |
| `ui/film/path/UIPathHandles` (new, client) | The controls of the handles, for the form editor and for a keyframe |
| `forms/path/PathPointTransform` (new, main) | The value of a keyframe of a point: a `Transform` with the two handles, as `PoseTransform` has its own additions |
| `utils/keyframes/factories/PathPointKeyframeFactory` (new, main) | Its factory. The editors of transforms go on working with it |
| `PathPointTracks` | Two more bones for each point, `handle_in_<id>` and `handle_out_<id>` |

- The handles are not hidden in fields of `Transform` that a point does not use: other tools read them with their own meaning.
- **The type of the track changes** from a transform to one of its own. If 3.1 has been released by then, a track saved as a transform has to be read too: it is the same without handles.
- Follow Path, Spline IK, the tube and the band read `PathCurve`, so they do not change.

### 13.5 Checks of CN8

- Pure: "Through the points" and "Straight" give the same curve before and after they change to Bezier; a cut keeps the shape; an aligned point has no corner at any tick between two keyframes; a path without handles is saved as before.
- In game: each kind, corners, a closed path, a handle that moves with keyframes, undo, a path in a body part with a size, an actor and a tail on a curve whose handles move.

## 14. Not included

- Moving the basic IK to a modifier.
- Bendy Bones, and bending a mesh along a curve (the Curve modifier of Blender).
- Hooks: a point of a path held by a bone or an actor. With CN2c and CN5 a Copy Location on a point may be enough: seen after CN5.
- Of Blender: the power of Copy Scale, a space taken from another object, and dragging a piece of the curve to bend it. Even divisions, the ways to thicken of Spline IK and a target along its bone were here too, and were added after the review (section 18).
- The operation "Look at" of the panel to process replays: it writes keyframes once and stays.

## 15. Risks

- **`AnchorResolver` is used by everything.** Without constraints it has to give the very same matrix as today. A pure check compares both.
- **Body parts are the hardest part** (CN2c): the matrices that are collected and the ones that are drawn come from two walks. If they differ, the gizmo is not where the form is.
- **Speed.** A constraint asks for the matrices of another actor. They are kept once per frame, and a form without constraints must not pay anything.
- **The past.** A Trail asks where an actor was: the path has to be read with its points at that tick.
- **The migration of the limits touches released films.** It is the only part of the series that can break something people already have, which is why it is late and has a check of its own.
- **Two families in one stack.** Whatever goes through a stack without asking the family (presets, folders, the order, variables, copies) can mix them. CN2a looks at each one while there are no constraints yet.
- **Real actors on the server** (`Replay.actor`) are where their keyframes say, without anchors nor constraints. As today.

## 16. Questions

| | Question | Recommendation |
|---|---|---|
| Q1 | Do the paths that exist change to the curve through their points? | **Yes.** It is what is expected, and "Attracted" gives the old one back |
| Q2 | Does an actor on a path keep its own movement? | **No**, as with the anchor today: the path says where it is, and the offset moves it. A lower influence mixes both |
| Q3 | Right click in the tool: end it, or remove a point? | **End it.** Ctrl + click removes and inserts, as in Blender |
| Q4 | Spanish names | Seguir recorrido, IK de curva (Spline IK), Mirar a, Copiar posición, Copiar rotación, Copiar escala, Limitar rotación |

## 17. Review of the series (2027-01-01)

The maths, the stages, the panels, the migration, the Mine-imator import and the drawing of every phase were read again, and the maths tried with random scenes. Nothing was tried in the game. What was found and fixed:

- **What is mirrored** (a negative size on one axis, or on the three) was deformed or turned wrong by every constraint, on a replay, a part or a bone, and as a target too. The turn of a mirrored matrix is none that a
  quaternion can have. `ConstraintPose#of` tells the mirror apart as a negative size along X, and `ConstraintPose#mirror` takes a turn through it. Copy Scale copies how big the target is, and what was mirrored stays so.
- **A target that only its keyframes have:** while the constraint was off, the panel said that the target hangs from what it moves.
- **"Whatever is ahead at rest"** of Look At was offered where it does nothing, and hid the side that looks. It is there only for a bone that looks at another one of its form.
- **Limit Rotation on the bones of a mob** does nothing, and now the panel says so.
- **"Keyframes from its path"** stopped with the last keyframe of the follower, though the path went on moving, and a constraint after Follow Path with a part of its influence (a Look At at the half) was done
  twice. Now it goes on while the path moves, and only what goes up to the path is written. A constraint that goes **before** Follow Path in the list still acts on what was written.
- **Dragging an automatic handle in a film** was undone in two steps, and the first one left the handle a little moved. Now the first one puts it back, and the second one gives back the kind of handles.

`ConstraintCheck#checkMirrored` compares each constraint with the same scene seen in a mirror, on something loose and on a bone.

### 17.1 Against Blender 5.3

Read from its manual, option by option. What there has no match here; most of it was left out on purpose in section 14:

| Constraint | In Blender | Here |
|---|---|---|
| Limit Rotation | The limit that is closest around the circle | ✅ added, as a choice (section 18) |
| Look At, Copy Location | A point along the bone of the target | ✅ added |
| Spline IK | Even divisions, and the thickness from the stretch | ✅ added |
| Duplicating | The copy follows the copy of its target | ✅ added |
| Copy Scale | The power of the target | No |
| Look At (Track To) | The up of the target in place of the one of the world | No |
| All | Custom and pose spaces | No: world and local do nearly all of it |
| Copy Rotation, Limit Rotation | The order of the angles | No: one order for the whole mod |

What is here and not there: distance in blocks, the limit of the angle and the slide of Look At, "Keep it where it is", "Create curve", and limits over an IK chain.

Known and left as they are:

- The distance in blocks is measured in the ones of the path: one that is twice as big makes them twice as long.
- The transform of a group goes on top of the constraints of its replays, as it does with the anchor.
- A replay that is turned off is not in the film for its followers, as for what is anchored to it.

## 18. What was added after the review (2027-01-01)

Asked by the user, from the list of section 17.1:

- **To the closest limit** (`LimitRotationModifier.closest`, off by default): what is past the limits goes to the one that is closest around the circle. Off it is limited as a number, which the films of 3.0 need. It is not
  written by "Save as compatible", as 3.0 has nothing like it.
- **Along the bone** (`along`, 0 to 1, with a track) in Look At and Copy Location, seen only when the target is a bone of a model. `BoneTail` says where a bone ends, and `ConstraintGoal#reach` moves the target there, in the
  three stages. Look At from rest goes by the same point at rest. The bones of a mob have no end that is known.
- **Spread evenly** and **Thickness when stretched** in Spline IK (same, keep the volume, inverse). Both only do something in a chain that is stretched.
- **Replays that are duplicated or pasted together** (`ReplayCopies`): what one has in another one is, in the copies, in the copy of that one. It works on the data, so it is the same for constraints, ropes, Array and anything
  that knows a replay by its id. Anchors, the reaches of the IK and the mounts know it by its place, and are linked too (`ReplayReferences`). A replay that is cut and pasted keeps its id, so the ones that stayed go on with it.

And a second review, of what the first one did not look at:

- **Body parts that change places:** a target in the same form is known by the place of its body part, so moving or removing one left the constraints with another target. `KeptTargets` keeps them, in the form and in its
  animation states; a target that is removed leaves its constraint without one. What a film keeps is followed too (section 19).
- **A target with no size** (a guide that is hidden with a scale of 0) was not looked at, as it has no turn. Now it is, without the turn of its offset.
- **"Keyframes from its path"** was offered for a replay whose path is only followed by some of its limbs, and took that constraint away.
- **A new film from the current moment** lost the ids of the replays, so nothing found its target, and the modifiers and constraints of the timeline.

And a last one, over these changes:

- **The same new film** (`ReplayMoment`) took the expressions without the variables they read, which left those values at 0. An expression is now the value it gave at that moment, and the variables of the film and of its replays
  are there with theirs. The replays keep their groups and whether they are on, and one that loops is read where it is in its loop.
- **Along the bone** is not offered in Copy Location when the target is read in its local space: what it is by itself has no place along it.
- **The constraints that a preset of limits adds** go to the closest limit when the one it is loaded in does.

Seen, and fixed right after: the copies of a Trail were drawn without the transform of the group of their actor (section 9 of `replay-groups-blueprint.md`). The constraints of a copy are measured from where it is drawn, with its groups.

## 19. What a film has of the body parts that move (2027-01-01)

A film knows the body parts of an actor by their place among the others (`0/transform`, `1/head`), so moving or removing one in the form editor gave its tracks and its targets to another one. They are followed now when the editor
hands the form over:

- **How it is known what moved** (`PartPlaces`, `PartMoves`): each body part has an id that it keeps. A form that is changed for another one is not an edit, and its tracks stay by their place as before. The film tells them apart
  because the editor hands over the same object from when it opens (`UIReplayList`).
- **What is followed** (`ReplayParts`): the tracks, with their names, colors and shown bones, and the ones of the first person hand; the targets of the constraints, the object of an Array and the end of a rope, in their value and in
  their keyframes, in every replay (`ModifierParts`); the anchors, the reaches of the IK, the Tracker clip and the focus of the camera (`ReplayReferences#follow`).
- **A part that is removed** takes what it had away: the path gets the id of the part after a `~`, and the ids of the ones inside of it. Nothing is played or shown of it, and it is not lost: if the part comes back (pasted after
  a cut) it has it again, also when it is put in another part. The forms that were made before the ids have their places as ids, so there it is only looked for where it was.
- **A new part starts with nothing**, also when it is the only one and the one that was there was removed. The variants of a form have the same ids, so what was in one is in the other.
- **Two tracks never take the same place**: the ones of the parts that are there go first, then the ones of the parts that come back, and what goes to nothing is set aside.
- **A form does not know which film it is in**, so what changes in the form of another replay is told by that replay (`BaseValue.edit` on `Replay.form`), or an undo would leave it behind.
- **In the form itself**, `KeptTargets` also keeps the tracks of the animation states with their parts, and the targets of the constraints that a state has of its own. The keyframes it changes are in the undo step, which they were not.

Left: the names and colors that were given to the tracks of the first person hand go by the place of the part.

## 20. Variables among the constraints (2027-01-01)

The rules of a Variables modifier could drive a constraint from the start, but it was only added and seen in Modifiers. Now it can be added in Constraints too, and it is **the same type**, with the same panel, tracks and rules.

- **Each one keeps the family it was added to** (`VariablesModifier.family`, asked through `ModifierFamily.of`). It is where it is seen, and nothing else. It is only saved for the constraints, so the files there were do not change.
  3.0 does not know the value: there, all of them are in Modifiers.
- **In the menu** the type tells the category it has in each family (`IModifierType#getUiCategory(ModifierFamily)`). Any other type can be of both in the same way.
- **The folders, the order and the presets** already asked `ModifierFamily.of` for each modifier, so they needed nothing. A preset that goes into a clip puts it in the modifiers, because a clip has no constraints.
- **The name** of a new one is free in the two families, as the one that has it can be in the other tab.
- **The targets of a rule** list first the modifiers of the family that the Variables is in, and then the others, with the numbers they have in the whole list.
- What opens a Variables from another modifier (the values by limb of Smear Frames and Motion Lines) goes to the tab it is in.
- **The switches do not stop the rules of one family.** The rules of an actor are worked out together, so a Variables of the constraints still works with "Enable constraints" off. They stop with both off.

As in Modifiers, the form editor shows no effect of the rules without a state, and a rule does not change the target, which is a text.

**The list of a body part** (added after): its rules did nothing, for the modifiers either, as only the ones of the root form, the film and the animation state were worked out. Now they are too, in every walk over a form.

- **What is in the list of a form reaches that form and the body parts that hang from it** (`RuleReach`), with its rules and with the variables it publishes. It does not reach what is over it nor another part: those are also worked out
  without that part, and they would not get the same each time. What is in a film or an animation state reaches the whole tree.
- **The closest rule has the last word**: the ones of the film and of the root go first, and the ones of the part after them (`ModifierHostStacks#ruled`, the order that the copies of a body part had already).
- A Trail, an Array or a Smear Frames in the list of a part also reads its switch, its strength and its number of copies with the rules of the part (`CopySource#prepare`), which only its copies did.
- The panel of a Variables lists only what its rules reach, and a part knows the published variables of what it hangs from.
- The names that a formula sees can be others in each part, so what was made for each set of names is kept (`ModifierFormulaRuntime`): nothing is made again in every frame.

## 21. Review of the speed and the order of the code (2027-01-01)

Measured outside of the game. An actor without constraints costs next to nothing, and the ones of a whole replay about 1 µs each time they are asked for, so they are not kept. What was changed:

- **Chains of parts** (`ConstraintGraph#getDepth`): what many hang from was worked out again for each of them, which doubled with every link when each part has two constraints on the one before (172 ms in each frame for 20 parts).
  Each constraint is worked out once. The tree is still posed once for each link.
- **Bones** (`ModelPivotFrames#get`, `CubicRenderer#collectPivotFrames`): to place one bone only the ones it hangs from are walked, and not the whole model for each constraint. In an armature the other bones stay as they were, so
  whoever reads them sets it up first, as all of them did.
- **The pose of a replay that many follow** (`FilmEntities#share`) is collected once for all the actors while the targets are looked for (`FilmReaches`), as it was already while the film is drawn. The one of an actor is forgotten as
  soon as its own targets are found, because they change it.
- **`BoneSpace`** has what goes from the axes of a bone to the ones of the scene and back, which the curves and the targets use too. `BoneConstraintApplier` only has in which order the constraints go and what each one does.

## 22. More constraints from the projects of Mine-imator (2027-01-01)

Only a whole object that followed another whole object, and the same one in all the film, came with constraints. The rest was right, but as keyframes. Now these come with constraints too:

- **A target that is a part of a model** (to copy the place of a hand): `MineimatorTarget` is a form or one of its bones.
- **A target and an influence that change** (`MineimatorLink`): they are tracks of the constraint, and nobody to follow is an empty target. So is a path that is followed for a while.
- **An object that hangs from another one**: the constraint is in the replay and is on the body part. The body part stays where the object starts, as it has no track, and the rest is in the transform of the form, as for an actor.
- **A path and the copies together**, in the order of the project.

It is still simulated at each frame, and only what is left is recorded. What is new is that it is **played again** with the keyframes that came out, with what it follows a bit off to both sides (`MineimatorRehearsal`): what looks at something that
passes right by it, or copies a turn of nearly 180 degrees, turns around with the least change. If it ends more than a quarter of a block away at some frame, the object is baked. It also is when following takes more keyframes than the place itself.

Compared out of the game with 2800 random projects (560000 places): 0.25 blocks at worst.

Left as keyframes: the IK; the axes of a copy that change; a body part of an actor that follows something itself; and the ones that follow each other in circles through a body part. Nothing is exported to Mine-imator but keyframes.

### 22.1. The parts of a model

A head that looks at something, or a hand that copies the place of an object (`MineimatorLimb`), are constraints of the bone. Nothing goes after the constraints of a bone, so what is left has no transform to go to:

- What never changes goes to the **settings**: the side that looks and the one that is up, the offset of a copy, and the one of the point it looks at (the form of an object may not start where the object is).
- The **pose before the constraint** takes the rest. First the plain one of the project is tried; then, for an influence that is not whole, the one that makes the constraint end right (here a turn goes by the shortest way, and there each angle goes by itself).
- It is played again as the objects. A bone can end 0.1 blocks away and no more, as all that hangs from it goes with it. If neither pose does, the part is baked.

`MineimatorTangle` decides what is in a circle, for bones and for body parts. Between actors any circle counts, as an actor is asked for as a whole.

Compared out of the game with the constraints on real models (`BoneConstraintApplier`), the one of the mod for people too: 0.1 blocks at worst in some 2000 models.

A part is still baked when it copies the place of a block or an item that turns (its form does not turn around the place of the object), when it looks and it is turned at rest by something that is not a right angle, when it follows a path, and when it
looks at something in an actor that follows something itself: what is up for a bone is the top of its actor.
