# Constraint modifiers — blueprint (CN series)

> **Status:** written 2026-12-31, waiting for sign-off. No code yet.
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

## 3. Decisions

| Topic | Decision |
|---|---|
| Category | A new one in the Add modifier menu: **Constraints** (Spanish: Restricciones) |
| Types | Follow Path, Spline IK, Look At, Copy Location, Copy Rotation, Copy Scale |
| Basic IK | "Reach the target" **stays in the IK chains**. It was released in 3.0, and films, presets and emoticons use it |
| Curve | Always a **Path form**. Nothing else keeps points of its own |
| Bone limits | The "Constraints" tab of the form editor is renamed to **Rotation limits** (Spanish: Límites de rotación). Only its name changes: the ids, the saved data and the presets stay |
| Migration | None for paths, links, looks and curves: they are of 3.1, which is not released. The presets of the mod and the Mine-imator import are adapted |
| What is replaced | It is removed in the last phase, when all of its replacements work |

## 4. Shared design

### 4.1 When each constraint acts

This is the main point of the design. The pose modifiers run before the scene is known, so they cannot do it.

| Target | Moment | Where |
|---|---|---|
| A whole replay | After the anchor, where the links are applied now | `AnchorResolver`, through `ActorHold` |
| A body part | When the matrix of the part is worked out | The walk of the matrices of a form, and its drawing. Both have to give the same |
| A bone | After the IK, before the rotation limits | The stage `ModelIKRuntime` → `ModelConstraintsRuntime` |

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

### 4.4 Cycles

The guard of `AnchorResolver.Trace` stays. Two actors can look at each other: each one sees the other without its own constraints. Something that is carried by what it carries does nothing, and the panel says why.

## 5. Phases

One phase, or one part of it, for each request. In-game checks are done by the author.

| Phase | What | |
|---|---|---|
| CN1a | The curve goes through its points | |
| CN1b | "Draw path" in the form editor | |
| CN1c | "Draw path" in a film | |
| CN2a | The category, the shared base and Follow Path on a replay | |
| CN2b | Follow Path on body parts and bones | |
| CN3 | Spline IK, with "Create curve" | |
| CN4 | Look At | |
| CN5 | Copy Location, Copy Rotation, Copy Scale | |
| CN6 | Remove what was replaced, rename the bone limits, guide for users | |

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
- `PathCurve` gets the kind of curve in place of the boolean. The turn and the size of the points, the even speed, the closed curve and the side that is up stay as they are, and work with the three.
- **A path that exists takes the new default**, as the old one was not written in the file. The curve passes through its points instead of near them. The value `smooth` is not read (section 3, Migration). The importer writes "Attracted".
- "Create a path from its keyframes" gets better by itself: its points are places where the actor was, and now the curve passes through them.

### 6.2 CN1b: the tool, in the form editor

A button **Draw path** in the panel of the points, and in the gizmo toolbar while the edited form is a Path. It is on until the button, Escape or a right click.

| In the view | Does |
|---|---|
| Click on nothing | Adds a point after the last one, or before the first one when that is the picked one |
| Click on the line | Inserts a point there, without changing where the others are |
| Press on a point and drag | Moves it |
| Click on a point | Picks it |
| Click on the first point, with the last one picked | Closes the path |
| Ctrl + click on a point | Removes it (two always stay) |
| Shift while adding | Snaps to half blocks |

- **Depth of a point in the air:** the plane that faces the camera and goes through the point it continues from. To draw on the floor, look from above.
- **Preview:** the next piece of the curve is drawn up to the pointer, and the point that would be inserted, or the one that would be removed, is marked. A line of text says what each click does.
- **A path that was not touched** still has the four points of a new form. The first click takes them away and starts from there, so nobody has to delete them.
- Each click, or each drag, is one undo step.
- Middle button, wheel and the keys of the camera work as always.

### 6.3 CN1c: the tool, in a film

The same tool with the same clicks, over the main view of the film.

- A click puts the point **on the block** under the pointer. When there is only sky, it uses the depth of CN1b; today a click on the sky does nothing. A switch **Stick to surfaces** (on) can be turned off to draw in the air when there is ground behind.
- A new point goes to the form of the replay, in its rest place and not in a keyframe, as now (`PathTimeline.addAt`).
- Dragging a point **with keyframes** edits the keyframe at the cursor, as the gizmo does. One **without them** moves its rest place and makes no keyframe.
- It replaces "Add points with clicks", which is inside of the editor of a keyframe and only adds.
- Ctrl and Shift with a click open lists of bones in a film. While the tool is on they do what the table says.
- Not in the free views nor in the animation states: the tool opens from the form editor for those.

### 6.4 Code of CN1

| Class | Role |
|---|---|
| `forms/path/PathSpline` (new, main) | Pure: the Catmull-Rom curve, from `CurveChainSolver` |
| `forms/path/PathCurveKind` (new, main) | Through, attracted, straight |
| `forms/path/PathHit` (new, main) | Pure: which point or which piece of the curve is under the pointer, from the points on the screen |
| `ui/film/path/PathDrawTool` (new, client) | What a click means and what is previewed. It knows nothing of the form editor nor of the film |
| `ui/film/path/PathDrawTool.Host` (new, client) | What each view gives: ray, matrix of the path, and add, insert, move, remove and close |
| `ui/forms/editors/path/FormPathDrawHost`, `ui/film/path/FilmPathDrawHost` (new, client) | The two hosts |
| `PathPointPlacer` | Removed in CN1c |

`UIFormEditor` (847 lines) and `UIFilmPanel` (1483) are over the limit: they only get the call that hands the click to the tool.

### 6.5 Checks of CN1

- Pure, in `actor_hold`: the curve passes through every point, open and closed; "Attracted" and "Straight" are the very same numbers as today; the bones of `CurveChainSolver` do not change; `PathHit` on points, line and nothing.
- In game: draw from zero, insert, remove, close, undo each one; the same in a film over blocks and in the air; a path inside of a body part, turned and scaled; an imported Mine-imator path looks the same; the tube and the band.

## 7. CN2 — The category and Follow Path

### CN2a: on a replay

- `ModifierUiCategory.CONSTRAINT`, `IConstraintModifier`, `ConstraintTable`, the shared picker of section 4.2 and its panel section.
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

### CN2b: on body parts and bones

- Scope Limb. The place on the path goes to the axes of the parent of the part or the bone.
- The matrices of the form (`collectMatrices`) and the drawing have to agree: anchors, gizmos and picking read the first one.
- A target that is inside of what is moved is a cycle: it does nothing, and the panel says it.

## 8. CN3 — Spline IK

- Scope Limb, on the last bone of the chain. **Chain length** as in the IK chains; 1 is valid.
- It uses the curve of a Path form of the same model or of another replay. `CurveChainApplier` keeps the work on the bones; the points come from the path instead of from bones.
- Settings: curve, chain length, **stretch to the end of the curve**, start from the place of the chain or from the one of the curve, use the size of the points as thickness, twist, influence.
- **"Create curve"** makes a Path body part on the parent of the chain, with a point at each end and one for every few bones between them, already in place, and links it. The model does not move when it is created.
- A bone in a Spline IK and in an IK chain at the same time: the IK chain wins, as in Blender.
- One bone does not bend: it only points along the curve. Bending a single bone (Bendy Bones) is not in this series.

## 9. CN4 — Look At

One constraint in place of the two there are.

- Target of section 4.2, forward axis, up axis, axes that can turn, **limit of the angle**, offset, influence.
- Mode **Slide** for flat eyes, with its travel and limits: it is what the faces of the models use. **Turn is the default.**
- The bones above go first, as now: an eye goes with a head that looks too.
- The face controls of `steve`, `eyes` and `eyes_1px` are IK presets today. A preset of the mod has to be able to bring modifiers, or their look has to stay where it is until it can. **This is decided at the start of the phase**, after seeing how a model gives its controls.

## 10. CN5 — Copy Location, Copy Rotation, Copy Scale

- Three types on one base: target, axes, invert, offset, influence, and "Keep it where it is", which sets the offset so that nothing jumps.
- The maths are those of `LinkResolver`, one goal at a time and in the order of the list. The importer adds them in the order of Mine-imator: turn, place, look, size.
- On body parts and bones too. Two of the same type mix by their influence.

## 11. CN6 — Remove and rename

| Removed | Replaced by |
|---|---|
| `Form.pathProgress`, the part of a path in the anchor, `PathFollowers` | Follow Path |
| `Form.linkTurn`, `linkPlace`, `linkLook`, `linkSize`, "Link to another actor", `ReplayLinkActions` | Look At and the three Copy |
| Modes "Follow a curve" and "Look at the target" of the IK chains, and the choice of mode | Spline IK, Look At |
| "Create curve points" of the model editor, `RigBones.MIN_CHAIN` | "Create curve" of Spline IK |

- **Stays:** the class `ActorLink`, as "IK: reach an actor" uses it; the anchor to an actor or a bone; the drivers; the snapping to controls.
- An anchor to a Path form without a modifier stays at the origin of the path.
- Rotation limits: the two texts of the tab, in the 22 languages.
- `how-to-constraints.md`: a tail in three steps, a cart on rails, two eyes that look, a held object.

All of this was written by ElGatoPro300 in the last days, so it is agreed with them **before CN2a**.

## 12. Not included

- Moving the basic IK to a modifier.
- Bendy Bones, and bending a mesh along a curve (the Curve modifier of Blender).
- Hooks: a point of a path held by a bone or an actor. With CN2b and CN5 a Copy Location on a point may be enough: seen after CN5.
- Bezier handles on the points.
- The operation "Look at" of the panel to process replays: it writes keyframes once and stays.

## 13. Risks

- **`AnchorResolver` is used by everything.** Without constraints it has to give the very same matrix as today. A pure check compares both.
- **Body parts are the hardest part** (CN2b): the matrices that are collected and the ones that are drawn come from two walks. If they differ, the gizmo is not where the form is.
- **Speed.** A constraint asks for the matrices of another actor. They are kept once per frame, and a form without constraints must not pay anything.
- **The past.** A Trail asks where an actor was: the path has to be read with its points at that tick.
- **Modifiers can be turned off** in the settings, and constraints go with them. Today the paths and the links do not depend on it. It is on by default.
- **Real actors on the server** (`Replay.actor`) are where their keyframes say, without anchors nor constraints. As today.

## 14. Questions

| | Question | Recommendation |
|---|---|---|
| Q1 | Do the paths that exist change to the curve through their points? | **Yes.** It is what is expected, and "Attracted" gives the old one back |
| Q2 | Does an actor on a path keep its own movement? | **No**, as with the anchor today: the path says where it is, and the offset moves it. A lower influence mixes both |
| Q3 | Right click in the tool: end it, or remove a point? | **End it.** Ctrl + click removes, as in Blender |
| Q4 | Spanish names | Seguir recorrido, IK de curva (Spline IK), Mirar a, Copiar posición, Copiar rotación, Copiar escala |
