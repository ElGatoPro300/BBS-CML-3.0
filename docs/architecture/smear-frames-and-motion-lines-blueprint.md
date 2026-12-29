# Smear Frames and Motion Lines blueprint (SF0)

> **Status:** Smear Frames is done whole (SF0 to SF16, 2026-12-26), with its checks in the game still open (section 13.1). **Motion Lines is done whole too** (ML1 to ML4, sections 50 to 55), with session 7 of the same checks open. Guides: [Smear Frames](how-to-modifier-smear-frames.md), [Motion Lines](how-to-modifier-motion-lines.md).
> The copies of the Smear were improved in three phases (section 58): **CP3 to CP5 done**, with their checks in the game open.
> The pattern of the dissolve can be moved, turned and stretched (section 64): **DP1 and DP2 done**, with their checks in the game open. DP3 (align it to the motion) is optional.
> The table of section 12 says what each phase has. Decisions signed off in conversation (2026-12-22), none left open. Follows [how-to-modifier.md](how-to-modifier.md).
> Work happens on `master`, for 3.0.1, since `master-for-smart` was merged into it (2026-12-26).
> **It stands on** [modifiers-stack-core-blueprint.md](modifiers-stack-core-blueprint.md), done whole (SC0 to SC8, 2026-12-23). What to use from it: `ModifierCapabilities#register` for the tables, `ModifierTimeline` with a `TimeTarget` for the time of each group, `ModifierGate` (the walk asks it; a modifier does not), and
> `Modifier#strengthAt(env)` for the envelope, which already has the fade of the animation states.

## 1. What is built

Two modifiers over **one shared source of motion** (where a form or a bone was a moment ago):

| | **Smear Frames** | **Motion Lines** |
|---|---|---|
| Id | `bbs:smear_frames` | `bbs:motion_lines` |
| UI category | Deform (its first type) | Generate |
| What it does | Stretches the form, or some limbs, along the way they came from | Draws streaks that follow that way |
| Touches the geometry | Yes | No |

Smear Frames has two modes with the same parameters:

- **Simple:** a scale along the direction of the motion. One matrix, so it works on every form that draws something solid.
- **Curved:** every vertex is dragged along its own path. A swinging arm leaves a bent fan, narrow at the shoulder and wide at
  the hand. It starts with cubic models and falls back to Simple where it is not available.

Both can **dissolve** the trailing side into pixels, by limb and by themselves, with no other modifier (section 6.4).

The *multiples* of traditional smear frames (repeated copies) are not drawn by the Smear: the Trail already does (section 2.1 has the whole list). A guided menu puts both together (section 47).

It also leaves the **base for geometry modifiers** (section 7): one place where a modifier changes the shape of a limb, read by
every pass that draws it.

## 2. References studied

| Project | License | What was looked at |
|---|---|---|
| [BBSVFX](https://github.com/xavineditor/BBSVFX) (Xavin) | MIT | Smear and motion lines per bone |
| [BBSVFX-CML-port](https://github.com/CameleonGamer/BBSVFX-CML-port) | MIT | The same logic adapted to CML 2.0 and 2.1 |
| [SMEAR](https://hal.science/hal-04576817v1) (Basset, Bénard, Barla, SIGGRAPH 2024) | Paper; its [Blender add-on](https://extensions.blender.org/add-ons/smear/) is GPL-3 | Elongated in-betweens by motion offsets |
| [Trajectory-aware Smears](https://mostyle.github.io/blog/mig2025) (Tremolieres, Basset, Bénard, Barla, MIG 2025) | Paper | The follow-up of SMEAR. Only its summary could be read (section 19.3) |
| [BBS FS](https://github.com/Wemppy4/bbs-fs) (Wemppy) | MIT | The bevel it had and removed, and its welds (section 17) |

| [Deform](https://github.com/keenanwoodall/Deform) (Keenan Woodall) | MIT | How a finished system of stacked deformers is organized (section 20.1) |
| [HelpfulScripts](https://github.com/cjacobwade/HelpfulScripts) (Chris Wade) | MIT | A smear made in a vertex shader (section 20.2) |

**No code is copied from any of them.** The code of the GPL add-on was not read and must not be. What is taken is ideas:

- From BBSVFX: streaks that start scattered through the volume of the limb, share the arc of its tip and get longer with the speed.
- From the paper: a vertex moves along its trajectory by how much it trails behind or leads in front.

What BBSVFX does that is **not** followed:

- It draws the model about 20 more times per frame (16 faint copies and 4 solid ones by default) and lets them overlap.
- Its stretch in the automatic mode is on the local Y axis of the bone, not along the motion.
- It rewinds keyframes and x, y, z only: the walk cycle, the physics and the turn of the body leave no smear.

### 2.1 What BBSVFX has that 3.0 already covers

| BBSVFX | In 3.0 |
|---|---|
| Copies of earlier moments, by bone | **Trail** with the Limb scope, with the IK and the physics in them |
| Copies in a fixed direction | **Array** |
| A scale for each copy | Rules of a **Variables** modifier over the Trail |
| All of it in one place | The menu *Smear with copies* (section 47) |
| Dissolve | The one of the Smear (section 6.4), or a **Texture Transition** |
| Stretch along the motion | Smear Frames |
| Motion lines | Motion Lines |

## 3. What exists today

| Piece | Use here |
|---|---|
| `TrailPoseBake`, `TimedHistory`, `BakedPose` | The solved pose (animation, IK, physics) by time. `BakedPose.blend` gives the pose between two moments. Recorded only while a Trail arms it (`CopyAdapters.armBake`) |
| `TrailLiveState` | Position and body yaw of a live entity by game tick |
| `TrailFilmAxes.position`, `TrailPath` | World position of a replay at any tick, and the cut distance for teleports |
| `TrailAnchor` | The words for global and local motion: World, Follow position, Follow rotation |
| `FilmAnchorSampler.posedMatrices` | The matrices of a replay at any tick, on private copies of the forms. **Not to be called in the middle of a draw** |
| `ModifierTimeline` (asked with a `TimeTarget`), `FilmModifierPlayback.movementTime` / `poseTime` / `transformTime` | The stepped time of each group |
| `ModifierCapabilityCollect`, `ModifierCapabilityTables`, `ModifierFrameTables` | One walk per form and frame that fills a table per capability |
| `BentLimbCache`, `BentLimb`, `BentVaos`, `ArmorBends` | A limb with its own deformed mesh, already read by the body, outline, glint, soft draw and armor |
| `CustomVertexConsumerProvider.setSubstitute` | Wraps the vertices of what vanilla draws (mobs, items, blocks) |
| `RopeRenderer`, `RopeMesh`, `RopePaint` | Strips drawn after a form, with render layers, soft queue and shadows |

`TrailForm` also draws a ribbon behind a form, but from samples taken while drawing, so it depends on how the film was played.
Motion Lines reads the shared source instead and gives the same picture when scrubbing and exporting.

## 4. Decisions

| Id | Decision |
|---|---|
| D-SF1 | **One modifier, two modes.** `mode` is stored, not keyed, and is **Simple by default**, also once Curved exists. Curved falls back to Simple on a form that cannot, and the panel says so. |
| D-SF2 | **The Step Interpolation is respected.** Under a Step the smear goes from the previous held pose to the current one and **stays for the whole hold**. There is no duration parameter: the author switches the modifier on for the moments that need it (`enabled` and `envelope` are keyed). |
| D-SF3 | **It is meant for short moments.** The defaults look right on a fast movement; no parameter exists only to hide it the rest of the time besides the minimum speed. |
| D-SF4 | **Global and local motion** use the words of the Trail anchor (section 5.2). Default: World. |
| D-SF5 | **Manual direction, keyed.** A vector that replaces the detected motion. It works on a still pose and in the form editor. |
| D-SF6 | **A chosen bone and its children are one piece**, so an arm with an elbow does not break in steps. An option separates the bones. |
| D-SF7 | **Held items and armor follow the limb** from the first phase that draws. |
| D-SF8 | **The strength comes from the speed**, above a minimum. A teleport or a film cut makes no smear. |
| D-SF9 | **Each copy of a Trail or an Array has its own smear.** |
| D-SF10 | **Picking and gizmos use the form without smear.** |
| D-SF11 | **Structures are included** in Curved, up to a size set by the user; above it they use Simple. |
| D-SF12 | **Motion Lines is a separate modifier** and shares only the source of motion. |
| D-SF13 | **The dissolve is part of the Smear**, so the author does not add one modifier per limb. It uses the pattern of the Texture Transition, with a hard edge of whole pixels. |
| D-SF14 | **Flat forms get Curved too** (billboard, image, video, framebuffer, label), and so does the fluid form. |
| D-SF15 | **The first person arm stays out** of this series. |
| D-SF16 | **Simple always acts on the pieces it is given**, also on one that only spins in place, even if it looks odd. Which limbs smear is the choice of the author, through the Limb scope (section 6.2). |
| D-SF17 | **The path ends at a sharp change of direction**, as it does at a cut (section 5.1). |
| D-SF18 | **The core of the geometry sub-API comes first** (SF1a), so Smear is written on it from the start. The mesh engine waits for the mode that needs it (SF6). |
| D-SF19 | **What is cut is decided by each edge**, by how long it is for the curve it has to follow, and not by how many faces the model has. A dense mesh is left as it is, and a coarse one is cut whatever its format (section 6.3). |
| D-SF20 | **The mode of a model is always the one the user chose.** It never changes to Simple because of how many faces the model has. |
| D-SF21 | **The faces come from who draws the form, never from the model file.** A later bevel makes vertices the model does not have, and everything after it has to work the same (section 22). |
| D-SF22 | **What hangs from a chosen limb goes along with it** as one piece (Limb scope): the held item, the armor and the body parts. A body part chosen together with its limb is not deformed twice. *Separate bones* sets the body parts apart too. |
| D-SF23 | **In the Form scope each body part is a piece of its own**, unless Include body parts is off. Its motion is still seen from outside, so a tree that a character swings follows its arc around the character. It replaces the first version of D-SF22, which made one piece of all (section 23). |
| D-SF24 | **The motion of a body part is the one that is seen**, also with the modifier on the body part itself. An option, **Own motion**, counts only what it does from the place it hangs from (section 23). |
| D-SF25 | **A tolerance decides when it smears**, so the modifier can be left on for a whole scene. It looks at the speed (default), at the rotation, or at either of them (section 23). |
| D-SF26 | **Each limb is smeared for what it does by itself**, with what hangs from it, and what it hangs from adds its own. An arm that swings leaves a still body alone, and a body that dashes takes the arm along. It is so in both modes and both scopes: as the pivot of each limb stays (D-SF30), an arm with an elbow does not break (D-SF6). |
| D-SF27 | **A curved limb bends, as rings around it that get apart from each other.** The rings may stretch, but are never narrower than the limb is. It replaces a first version where the leading side stayed where it is: that left a trail behind a stiff limb, and the bend is what makes the smear. |
| D-SF28 | **The speed is the one of the fastest moment of the window**, and not the mean of it, so a smear starts in the first frame and does not leave in one go. |
| D-SF29 | **What came before a sharp change of direction goes away as what comes after it grows**, in a tick at an even speed, instead of vanishing in one frame. Something that only stops goes on catching up with where it came from. It completes D-SF17. |
| D-SF30 | **The pivot of a limb that turns does not move**, in Simple nor in Curved: a smear never takes a limb off its joint. |
| D-SF31 | **Each limb can have its own values**, as variables by limb (`limb.<bone>.amount`), as the Shake and the Array have. Until then only its weight is its own (section 25). |
| D-SF32 | **A guided menu makes a Smear by limb**: the author marks bones, and it creates or changes the Smear, the Variables modifier and its rules. What it makes are ordinary modifiers, so it also shows how Variables works. It starts in Simple (section 25). |
| D-SF33 | **The dissolve leaves faces out in every form**, and does not paint the texture as the Texture Transition does. Looked at again on 2026-12-24: painting would give finer pixels in HD textures and a glowing edge, but a texture for each copy and frame, and nothing in the items, the armor and the outline. With it the glowing edge stays out too. **One exception:** the dissolve of the copies on a structure in Curved, whose holes never change (57.10). |
| D-SF34 | **The bigger a form is, the bigger the pixels it dissolves in**: as many as fit in about 32,768 cells. A block goes texel by texel; from some 8,000 faces on, whole faces go. |
| D-SF35 | **The copies of a smear are a Trail made by a guided menu**, *Smear with copies*, with ordinary modifiers linked by variables. The Smear draws no copies itself. It was left out on 2026-12-23, as it was not clear how it would fit, and asked for again on 2026-12-25 (section 47). |
| D-SF36 | **Smear by limb becomes an icon in the header of the Smear, as an experiment.** Its use is real but uncommon, so it gives its place in the panel to the copies. If it proves useful, other modifiers can have it; if not, it goes (section 47.1). |

## 5. The source of motion

### 5.1 What it gives

For a form and a moment, a `MotionPath`: a few samples from the past to the present, each with the matrix of the form and of
every bone, in the space of the form **now**. For a point `p` of a bone, `path(p, s)` is where that point was, with `s` from 0 (now) to 1 (the
start of the window).

- The number of samples depends on the window (four in a tick, between 2 and 16), blended between them. With one in a tick a limb that started at once waited for it, and a turn of more than 90 degrees in a tick was taken for a bounce.
- A sample past the start of the form, or across a cut (a step longer than the cut distance), ends the path there.
- **A sharp change of direction** ends it too (D-SF17): a ball that bounces or an arm that comes back smears only from the turn on. It is sharp when a step goes more than 90 degrees away from the one after it (first
  guess, set in the game in SF4). It is decided **once per piece**, by the point that gives its direction (section 6.2), and not per vertex: neighbours with paths of different length would tear the mesh.

**In the code (SF1b).** Whoever draws gives a `MotionSource`, which answers `samples(window)`: a `MotionSample` for the present and one for each step back, as they were **drawn**. SF2 writes it.

- A sample is split in place of the actor (in doubles, so it is exact far from the origin), actor, carrier (the bone a body part hangs from, and all above it), own place (the transforms of the body part) and bones. `MotionFrame` leaves out the parts that do not count.
- The Step is all of the source: it is asked for a window and gives back the hold before, with the real ticks as its age. Nothing after it knows about Steps.
- The cut looks at the travel of the actor also when that motion does not count.
- `MotionPath#within` is the same way without what a bone does, and `MotionPath#before` what came before a step. Both are paths like any other.
- **A change of direction in the middle of a step** hides: that step looks halfway, and splits the turn in two that seem smooth. It is found by its length, shorter than the ones around it. Without it the smear of a bounce came and went.
- **What came before the change** is a second part of the way (`PieceMotion.Leg`). Each part counts by its own speed: the idle sway of an arm that just stopped is not a swing.
- **How it moves now** (`MotionTurn`): around which point it turns, how much of its motion is a turn, and how fast each of its points goes.
- **A step that hardly moves does not say where the piece goes** (under a quarter of the one after it). When a sample falls right on a bounce, the step around it is tiny and looks anywhere, and it hid the bounce: found in the review of SF7, and it was so in Simple too.
- `MotionPaths` keeps the paths of a draw, so the pieces of a modifier and several modifiers share theirs.
- **Blocks are of the world**: speeds and lengths are the same on a form drawn bigger or smaller.

### 5.2 Which motion counts

| Option | Counts | Example |
|---|---|---|
| **World** (default) | Everything | A character that dashes is stretched whole |
| **Follow position** | Everything but the travel of the actor (entity position and translation of the root form) | A spin on a moving horse |
| **Follow rotation** | Only what moves inside the form: limbs, animation, body parts | A sword swing while running |
| **Own motion** (SF1c) | Only what the form does from the place it hangs from: its own transform, its limbs. In the form of an actor it is the same as Follow rotation | The sails of a windmill that somebody carries |

A body part counts the motion of the bone that carries it in the first three, so a sword in the hand always smears. With Follow rotation a form
without bones or body parts has no motion: the panel shows a notice.

### 5.3 Where the past comes from

In this order:

1. **What was drawn.** While something asks for it, each frame keeps where the actor, each form and each bone were, as they were drawn: with the IK, the physics, the Step and the anchors. It costs a copy of some matrices.
2. **In a film, what would have been drawn** (a jump of the playhead, the first frames, an edit). The film is evaluated at the few moments that are needed, on the form that is about to be drawn, and put back. It is kept while the film stays on the same tick.
3. Otherwise nothing: no smear.

**In the code (SF2).** Whoever draws an actor asks `MotionBakes.window`, opens the draw with `begin` and closes it with `end`. In between the renderers record (`FormRenderer.motion`) and `MotionBakes.source(form)` answers. A draw that nobody opened (the picking, a thumbnail, the
inventory) sees a form that is still, which is what D-SF10 asks for. `FilmMotion` opens the ones of a film and `LiveMotion` the rest.

- **The two pasts are not mixed**, but for the whole ticks (section 65). The physics cannot be evaluated, so from one to the other a ponytail would seem to jump. After a jump the present is evaluated as well, until what was drawn reaches back far enough.
- **The film is not played from tick 0**, which was the main risk of this phase. The animators read their time as their tick plus a fraction, and a fraction under 0 is a moment before. The only thing lost is a change of action inside the window.
- **The evaluation goes through the Step and the groups** (`applyProperties`, `movementTime`), so a jump gives what playing does.
- **It is not used when something else moves the actor** (a player that controls it): the present it gives has to be where the actor is drawn.
- **A Step** is looked at in the middle of each hold, in the nearest frame, so a low frame rate does not blend two holds. Each group, and each limb a Step of the Limb scope reaches, goes back by its own holds.
- **An edit** of the tracks, the properties or the modifiers of the replay forgets what was drawn when the film stands still, as it does not come from there any more. While it plays it is kept: a recording changes its replay in every tick.
- **An onion skin** draws the same actor at other ticks. It is marked (`FilmControllerContext.ghost`) and does not take part, or it would empty the past in every frame.
- **A moment is kept as it was asked for**, in doubles. The film is evaluated in floats, and past a few hundred ticks the rounded one is another moment that nobody finds (found in the review of the phase).
- **What is inside a framebuffer** moves in its image: the motion of the image does not count for it.
- The profiler has a line for it, *motion evaluations*.

**What it does not know:** the physics after a jump, and the past of another actor this one is anchored to (its own motion counts). Playing, both are there.

| Context | Past |
|---|---|
| Film, video export | History, then a new evaluation |
| Live form (morph, entity, actor with no film, projectile of a gun) | History |
| Form editor, model block | History on the preview clock; Manual always works |
| First person arm | None in this series |

### 5.4 With a Step Interpolation

- The motion is always **the one that is drawn**, wherever the Step is in the stack.
- Each group has its own time (movement, pose, transform). For each, the start of the window is the stepped time of
  `held time - window`, so a window shorter than a step still reaches the previous hold.
- Between the two holds the path is their blend. The speed is the distance over the real ticks between them.
- The first hold has no past and no smear.
- The order in the stack decides only at which time the Smear reads **its own keys**, as for any modifier.

## 6. The two modes

### 6.1 Shared strength

For each piece, from the box of its geometry:

1. `speed`: blocks per tick of the corner that moves the most, in its fastest moment of the window (`MotionPace`). An arm is measured at the hand. In the Form scope the one of a limb is seen from the form, so the arms of a runner are not fast because he runs.
2. `factor`: 0 below `min_speed`, 1 at `min_speed + speed_fade`, smooth in between.
3. `length`: path length × `amount` × `factor`, no longer than `max_length`, and then × the strength (`Modifier#strengthAt`: the envelope and the fade of the state) and the weight of the piece. In that order a fade starts at once also in a smear that is at its limit.

Manual takes the vector as the path and skips 1 and 2.

**The motions of a limb share the limit.** Its own, the ones of what it hangs from and what came before a change of direction are added up, and `max_length` is for all of them. Outside the game it was over it by 5% at most.

**The mean of the window was wrong** (first test in the game, 2026-12-24). A limb at 0.7 blocks per tick took almost a tick to pass the minimum of 0.3, and then its smear came in whole within two frames.

**A big `amount` does not make it jump.** Over 1 it goes on along the way further than the window, but not while the limb starts or stops in it (`PieceMotion#steady`): there it is left behind as much as it came. An `amount` of 235 filled all the limit in the first frame, and emptied it in the last one.

### 6.2 Simple

The piece stands **halfway back** along its way, and is stretched to reach both ends of it:

```text
M = P(1/2) · stretch along u by 1 + D / w, around c

P(s)  where the piece was, s of the way back
D     from where the point that tells its way is to where it was, straight; u its direction, w what the piece measures along it
c     the middle of the piece. In a turn, its pivot
```

- **In a straight movement** that is a scale that keeps the leading side still (with `lead` at 0), as it always was.
- **In a turn the pivot stays** (D-SF30), and the limb gets wider and does not shear. What is next to the pivot goes nowhere, and one matrix is for all of it, so there it gets half as wide. `MotionTurn#turns` says how much of each there is.
- **Two plans before this one were wrong.** Straight back from the front of the piece, the shoulder was pulled away as far as the hand. And with all the form as one piece, everything leaned with an arm.
- It is one matrix for each limb, built in the space of the root of the form and multiplied **in front of** the one of the bone when it is drawn. The ones of what it hangs from go in front of it. An item or an armor takes the same matrix. Normals use the inverse transpose.
- `squash` thins the other two axes to keep the volume, around the same place. `w` has a minimum of 1/16 of a block.

**A limb that spins in place** (D-SF16) hardly moves its centre. The point that tells its way is there the middle of the upper front edge of its box, which moves whatever the axis is. The change from the centre to that point is gradual, by how little the centre
moves next to the corners: only that point under a tenth, only the centre over three tenths. The front is the low Z of the box of the limb, the face of a cubic model. A skinned one looks the other way, so its boxes are given turned (SF11).

### 6.3 Curved

Each point slides back along **its own** path, by how much of the motion it takes part in:

```text
r  = how fast the point goes, next to the fastest one of the limb: 0 at the pivot, 1 at the tip
s  = 0 at the leading side of all that moves, 1 at the trailing one
t  = r · s in a straight movement, r in a turn, and in between by how much of it is a turn
p' = path(p, t · part) + what its ring lost           part: how much of the way is gone back along
```

- **In a turn a ring goes whole**: the shoulder stays, each ring is left behind more than the one before it, and the hand is the last one. So the limb bends the way it came (D-SF27).
- **Rings that slide past each other make a limb thin**, as a stack of cards that leans. `SmearRings` looks at the space around the middle line of the limb in 17 places, finds the direction it got thinner in and by how much, and gives it back. Outside the game the thinnest ring of a swing is 0.99 of what it is as a mean, and 0.90 at least.
- **In a straight movement it is the same as Simple**, and cuts nothing.
- **One motion after the other** (`SmearLimbs`): the limb bends, and then what it hangs from takes it along as it is, up to the form. Asked about where the point was before it bent, a body that dashes turned the rings of its arm inside out.
- Next to the pivot it hardly bends (`JOINT`), or there would be a corner.
- **It was tried with the film of the author**: `player/steve`, an arm that turns 254 degrees in 2 ticks, with the idle sway of the model. The plans before this one were tried with an invented arm, and what they did in the game was not seen:
  - One direction for all of the form (SF7). In a still player that direction was the idle sway of the *other* arm, amplified. It bent the limb by chance, and when it went across it squeezed it into a blade.
  - The leading side stays and the trailing one is left behind. It was a fan behind a stiff arm, with the shoulder turned inside out.
- **Between two samples a bone turns around the point it turned around** (`MotionCurve`): a hand follows an arc and not its chord, also under a Step.
- **The turn is never more than 180 degrees**, whatever `amount` is. Something that was growing stops where there is nothing left of it.
- `lead` pushes it forward along the present direction. It does not read the future, which a live form does not have.
- `noise` makes some parts shorter, for ragged ends. The pattern is stuck to the limb at rest (`SmearNoise`), and the edges are cut by the width of its parts.
- The normal of a point comes from its **neighbours in the grid** after they moved, not from the face at rest nor from each cell: the first looks like a flat
  sticker over a bend and the second shows facets. The tangents for the shader packs are made with them.

A cube has 8 corners, so a face is cut before it is deformed.

**How much is decided by each edge** (D-SF19), into 1, 2, 4, 8 or 16 parts, by how much of the way there is from one end of it to the other:

```text
parts = share of the way between its ends · sqrt(turn · length of the way / (8 · tolerance))
```

- An edge that is short enough needs no cut. So a dense mesh is not touched, and a big flat face in the middle of a dense mesh is.
- **The answer depends only on the edge**: its two ends at rest, their bones and the turn. The two faces that share it get the same points, whatever their order, their material or their limb, so the mesh does not open. An edge between two pieces takes the larger turn of the two.
- **It is measured in blocks as it is drawn at rest**, not in the units of the file: an FBX may keep its vertices a hundred times bigger and shrink them in a bone.
- The last cuts of a mesh are kept, and in a swing they hardly change. Only the positions do in each frame.
- Where an edge meets the inside of another face (the rim of an extruded plane of Mineimator) both follow the same curve, so they part by no more than the tolerance.
- The tolerance is 0.01 blocks, a sixth of a texel.

### 6.4 Dissolve

The faces are cut in blocks and a block is **left out** when its noise is under `dissolve × t`: nothing at the leading side, the most at the tip of the smear.

```text
t = how far behind the middle of the block is left (`SmearSpan`, section 6.3) · min(1, length of the smear / what the limb measures along it)
t = (t - dissolve_start) / (1 - dissolve_start)
```

- **In a turn** the shoulder is whole and the hand goes. In Curved its last rings go whole, as they are the end; in Simple it is the trailing side of the hand, which is where that limb is stretched to.
- **With a short smear there is almost no dissolve**, so a limb that starts is whole and one that stops comes together again. With several motions, the one that leaves a block the furthest behind counts.
- The noise is `TextureTweenMask.blockNoise`, the one of the Pixel Dissolve of the Texture Transition. It goes by **the place of the block on its side of the limb**, and not by its texture: the skin and the sleeve over it lose the same blocks (99 % of them), or the holes of one would be covered by the other.
- **A block is made of whole texels**, and so are the cuts: 12 parts on a side of 12, and not 16. In a cubic model the texels of an edge come from its texture, as a layer of clothes is bigger than what it has painted (a hat measures 9 and has 8). When that is not known, or is too far from 1/16 of a block (an HD texture, an OBJ), they are 1/16 of a block.
- A block grows until a side has no more than 16. A face that is already smaller than a block is one block and is not cut (D-SF19).
- **Simple keeps its matrix** (`SmearCells`): the mesh is only cut, and the matrix does the rest. It costs that only while `dissolve` is over 0.
- **The held items and the armor** lose the same as the limb would there, and so do the shells of the outline, but for 0.1 % of their area.
- **Corrected in the review of 2026-12-24.** That was only true when both had their faces in one space, as in the check. The armor is placed from the pivot of its bone and half a turn away, so a third of its pixels were others.
  Now every pattern (the dissolve and the ragged ends) goes by the place on the limb at rest, `BoneDeform#rest`: the same for the skin, what is worn over it and the outline, whatever space their faces are in.
  - The joint is taken back too (`BendRest`), so the pattern does not boil while an elbow bends. Next to a sharp corner a few pixels still change, as the points there slide along the limb.
  - Something half a texel bigger than the limb (leggings) had the middle of its pixels right between two places, and a quarter of them flickered when only the camera moved. They are looked for a little aside.
- **Measured outside the game:** the end loses 97 % and the leading side 5 %, in a straight line between them; a limb takes 33 µs in Simple and 54 in Curved.

**Why the geometry and not the texture.** The Texture Transition makes a new texture for each step, and here the direction changes in each frame, so it
could reuse none of them. A texture is also shared: two arms that use the same part of a skin would dissolve together. And an item, a block, a mob layer or a
structure has no texture of its own to change. Leaving cells out works the same in every form, in the shadow and with any shader pack.

What is lost: the soft edge and the glow of the Dissipation. The edge is always of whole pixels.

## 7. The base for geometry modifiers

Only what Smear needs is written. The second geometry modifier will say what is missing.

**Two families**, which do not share a path:

| Family | Changes | How often | Examples |
|---|---|---|---|
| **Deform** | Positions and normals; it may cut a face or leave a part of it out, never change the shape at rest | Each frame | Smear, twist, taper, bend by a curve |
| **Edit** | The faces | Once, then kept | Bevel, subdivide, remesh |

This series builds **Deform** and the seam both need. Edit has its place in the order and no code.

**Order:** edit → bend of the joint (`BoneBend`) → deforms in stack order → draw. A bend is not a modifier and stays in the pose.

**The idea:** the maths sees **faces**, never a form. A driver takes the faces at rest, cuts them, moves their points, leaves cells out and hands faces
back. A form only needs somebody who feeds its faces and draws the result. Reading the code (section 16), all the forms are drawn in **four ways**, so there are four
adapters and not one per form:

| Adapter | Feeds | Serves |
|---|---|---|
| **Limb mesh** | The arrays of a `ModelVAO` | Every model that ends as a `Model`: `.bbs.json`, `.geo.json`, `.obj`, `.vox`, `.bbmodel`, `.mimodel`, `.miobject`. The shells of their outline, extruded |
| **Skinned mesh** | The vertices of `BOBJModelVAO` after the skinning: in place when nothing is cut, with buffers of its own when it is | Every model that ends as a `BOBJModel`: `.bobj`, emoticons, `.fbx`, `.gltf`, `.glb`, SNB. Their armor and the hull of their outline |
| **Vertex stream** | The quads that go through `CustomVertexConsumerProvider` | Mobs, items, blocks, structures, text, armor, held items, head slot |
| **Flat mesh** | The quad of a flat form as a grid | Billboard, image, video, framebuffer, their outline and glint. Also the triangles of a fluid |

**The seam:** every pass of a form asks for its geometry **as it is drawn now** and does not know whether something deforms it. For a cubic model that is
`ModelInstance.getDrawVao` and `getBentLimb`, which already answer with the bent limb.

| Reader | Takes the deformed geometry |
|---|---|
| Body with and without VAO (`CubicVAORenderer`, `CubicCubeRenderer`) | Yes |
| Glint, colour passes, outlines (`BentVaos`), soft queue (`ModelFormSoftDraw`), shadow pass | Yes |
| Armor (`ArmorBends`, `ArmorPiece`), held items, head slot, elytra | Yes |
| Picking, gizmos, anchors, ropes, camera trackers | No (D-SF10) |
| Colour mask and gradient boxes (`ModelColorBounds`), texture bindings, fluid contacts, hitbox | No: they keep the form at rest or posed, so a gradient does not slide |

**Two parts, built at two moments** (D-SF18):

| Part | What it holds | Phase |
|---|---|---|
| **Core** | The capability, the table, what a modifier asks for, the deform of a piece as a matrix, and how several of them add up on a bone | SF1a |
| **Mesh engine** | Faces, cuts, points, cells, normals, the cache, and the four adapters | SF6 on |

**Contract**, without imports of the game. Everything goes in `modifiers/geometry`, the capability and its target too, and the table is **registered** as a `ModifierCapability` instead of
written in the collector (SC4 of the stack core series):

```java
/* ---- Core, SF1a ---- */

/** A modifier that changes the shape of what is drawn. */
public interface IGeometryModifier
{
    void contributeGeometry(GeometryTarget target, ModifierEnv env);
}

/** What a modifier asks for, with its parameters already read. It knows nothing of the pose. */
public interface GeometryEffect
{
    /** How far back it needs to know the motion, in ticks; 0 when it does not. */
    float motionWindow();

    /** The deform of one piece for this draw, or null when there is nothing to do. */
    GeometryDeform prepare(GeometryPiece piece, GeometryContext context);
}

/** What one effect does to one piece in one draw. */
public interface GeometryDeform
{
    /** What it does to one bone, when it is not the same for all the piece (the limbs of the Form scope). */
    GeometryDeform of(String bone);

    /** The matrix that does it, or null when only the points can tell. */
    Matrix4f matrix();
}

/* ---- Mesh engine, SF6: modifiers/geometry/mesh ---- */

/** A deform that needs the points or the cells. With a matrix it only chooses cells, and move is not called. */
public interface MeshDeform extends GeometryDeform
{
    /** How many parts this edge needs; 1 leaves it as it is. It may only look at the edge, or two faces would part. */
    int cuts(GeometryEdge edge);

    /** Whether the cells move apart from each other, so they cannot share their points. */
    boolean splits();

    /** Moves all the points of a bone at once, in the space of the root of the form. */
    void move(GeometryPoints points);

    /** Whether it leaves blocks out, how many there are along an edge, and whether one of them is drawn (SF8). */
    boolean choosesBlocks();
    int blocks(GeometryEdge edge);
    boolean keeps(GeometryBlock block, BoneDeform bone);

    /** Writes everything its result depends on, so a mesh is only used again when it is the same. */
    void key(GeometryKey key);
}
```

**The way of a draw:** the walk collects the effects in the `GeometryTable` (parameters only) → for each piece, `prepare` gives a deform (now the pose and the motion are known) → a `GeometryChain` per **bone** holds them in stack
order → the pass draws the bone. The two steps are apart because the walk is pure Java and runs before the pose exists, as the ropes do with their settings.

- **`GeometryChain`** is asked by bone and not by piece: two modifiers can group the same bones in different pieces. When all its deforms are matrices it is **one** matrix, and nothing else is made. This is the whole of Simple.
- **`PieceReach`** joins the scope, the limbs and their weights, once for every modifier that works by pieces. Each piece has its **weight** (`GeometryPiece#weight`), so a limb or a scope that is keyed comes in little by little and does not jump at half.
- **`GeometrySource`** is all the effects see of a form: its bones, what each one hangs from, and everything drawn with each one, with its box and its matrix. Each way of drawing gives its own (from SF3).
- **The box of a piece has everything that moves with it**: the faces, the armor, the held item and, with a chosen limb, the body parts. Simple stretches what is outside of the box too, and too much: an arm 0.25 blocks wide with a sword that sticks out one block, and not measured, throws its tip
  2 blocks forward in a smear of 0.5.
- **`GeometryChains`** joins the source with the table once per draw, and every pass asks it: `bone` for a bone, its armor and its item, `bodyParts` for what goes along with it, and `above` for what a body part has to know when its own chains are made (`GeometryAbove`):
  which modifiers already count on it, so one that was chosen together with its limb is not deformed twice, and the effects it takes as a piece of its own (*Separate bones*). A framebuffer gives `GeometryAbove.NONE` to its body parts.
- **The name `PieceReach.FORM`** is what a form has outside of its bones: all of a form without them, and the body parts that hang from none.
- **The window of the motion is the longest one of the tree** and not the one of each form: a body part that goes along needs its past too, and its own table does not say so (SF2).
- **The matrices are in the space of the root of the form** and go in front of the one of the bone, so the bones of a piece share one.
- **Naming the capability.** The table is registered when `GeometryTable` is first used, so the class that registers a type has to name `GeometryTable.CAPABILITY`. Without it the first draw has no smear (seen in the probe of SF1b). `SmearModifierType` does it in **SF4**.
- **`GeometryContext`** says what the draw offers: the motion (from SF1b) and whether the form can deform a **mesh**. An effect that would need one and cannot have it gives its matrix instead. This is how Curved falls back to Simple
  (D-SF1), also over the size limit of a structure (D-SF11), with no question about the type of form anywhere.
- **A deform only depends on** the piece, the context and its parameters. It never reads what another one wrote: the box of a piece is the one of the pose, before any deform. So the order adds up as in the rest of the stack
  and the key of the cache is complete.
- **A deform can have a matrix and also leave blocks out** (the dissolve in Simple, SF8). `GeometryDeform#needsMesh` says so, and `BoneDeform#moves` that the matrix does the rest.
- **Neutral means nothing.** An effect with no strength is not put in the table and an empty table is `null`, so a form without geometry modifiers pays one comparison.

**How a cubic model takes the matrices (SF3):**

- **The matrix of a limb is part of its pose**, `ModelGroup.shape`, set after the final pose and dropped by the next one. `CubicRenderer` applies it to the draws that show faces (`ICubicRenderer#takesShape`), so the body, the glint, the colour passes, both outlines, the silhouettes and the shadow
  pass get it with no change of their own, and `ModelPoseSnapshot` takes it to the draws that wait in a queue. What asks where a bone is (gizmos, anchors, picking, `captureMatrices`) does not see it, and neither do the children of the limb, which have their own.
- **What is placed with a bone** (items, armor, wings, head slot, body parts) puts the matrix in front of the one of the bone: `ModelFormGeometry#shape` and `FormRenderingContext#deform`.
- **The groups of the materials of a limb** count as that limb (`ModelInstance.materialOwners`), so *Separate bones* does not break it by its materials.
- **The outline (Geometry) stays as thick as it was.** Its shell is stretched a little less than the limb (`GroupShape#around`); with the same matrix a smear of three times the width made an outline three times as thick. It is exact for a limb of one cube and never thinner for the rest.
- **The normals** are turned by the inverse of the stretch. `MatrixStackUtils#deform` does it, and `multiply` does not.
- **What follows a place and not a face** reads `FormRenderingContext#posedMatrix`, without the smear of the forms above: the physics, the ropes, the particles and the trail of a body part.
- **The silhouette of a group** draws the whole tree again in the middle of the draw of any of its forms, or later, from a queue. What it changes is kept for the whole tree (`FormRenderer#keepTreeState`: poses, bones, chains), and it takes the motion with it (`MotionBakes#carry`). Found in the
  review of the phase, with an older bug: when only a body part had an outline, the ones after it lost the bone they hang from.
- **A form that always faces the camera** follows the pose too (`FormRenderingContext#pose`), or it would only get bigger. **The content of a framebuffer** starts with nothing done to it.
- **Any form can be measured** as something that hangs from a limb (`FormRenderer#measure`): a model at rest, the flat ones as they were drawn last. Its own Simple asks for the same box.

**How the rest of the forms take the matrices (SF5):**

- **`FormGeometry`** is the draw in course of any form: it asks the table and what the form above says, and gives the matrix of each bone, the one of the body parts, and the **whole** one when all the bones share it.
- **A form without bones is one thing** (`WholeGeometrySource`, over `measureShape`). Its matrix goes in the stack around `render3D` and is taken out again (`FormRenderingContext#straighten`), wherever that draw left the stack: a billboard leaves it turned for its body parts. The image of a framebuffer is drawn
  with its body parts, so it does it there.
- **A form that always faces the camera** is stretched **as it is seen**, after it is turned (`FormRenderingContext#faceCamera`), also when it goes along with a limb. Only its travel counts (`MotionPaths`, *facing*): the turns are not seen.
- **A skinned model** (BOBJ, emoticons, FBX, glTF) has the matrix in `BOBJBone.shape`, after the one of the bone, and `BOBJArmature#setupMatrices` puts it on the palette. The joints stay closed, as a vertex mixes the shapes of its bones; the armor of an emoticon and the outline follow. The normals take the inverse
  (`BOBJSkinning`), which the shader of the skinning does not do, so a mesh is deformed on the CPU **only while it smears**. `BobjPoseSnapshot` takes the shape to the queues.
- **A mob is measured before it is drawn** (`MobMeasurer`): only its renderer knows where the bones are, so it draws the mob once and shows nothing (`MobMeasure`). That gives the bones for the motion and the cubes, the armor and the held items of each one. It costs a second pass of the animation of the mob, only while something in its
  tree asks for the motion.
- **When all of the mob does the same** the matrix is in the stack, so a boat, the block of an enderman or the mushrooms of a mooshroom go with it. If not, each cube takes the one of its bone in `ModelPartMixin`, and each held item in `HeldItemRendererMixin`. `MobShape` goes in the `MobDrawSpec`, so the queues have it.
- **What the game draws next to a limb goes with it**: the sleeves, the trousers, the jacket, the hat and the cape of a player (`MobSkeleton#getParent`), and the elytra with the body.
- **The outline (Geometry) of a mob** stays as thick as it was, as the one of a model (`OutlineMobCuboid#around`).

**The copies of a Trail and an Array (SF5):**

- Each one has **the motion the actor had at its moment** (`MotionScene.Copy`, `MotionBakes#beginCopy`), seen from the place the copy has: one that is turned smears the way it moves in the world.
- The record of the actor reaches as far back as its copies (`MotionBakes#reach`). In a film, what is not known is worked out for the actor and all its copies at once (`FilmMotion#find`), and kept while the film stays where it is.
- **A film that is dragged is worked out too** (`MotionRecord#reaches`): what was drawn is only enough when its frames are less than a tick apart. Tick by tick an arm can turn 127 degrees from one to the next, and nobody saw what it did in between.
- **Between two moments that are known a bone turns** (`MotionBlend`), with the maths of `MotionCurve`. It went straight from one matrix to the other, which shrinks what turns: an arm was a third of its size halfway through a wide swing. That was the limb that got small when the film was dragged (third test in the game, 2026-12-24). It also covers a live form in a slow game, where nothing can be worked out. 9 moments of 40 bones take 46 microseconds.
- A copy that is left in the world with a live pose (*Position*, *Follow all*) does not travel, so only its limbs smear. A frozen one keeps the smear of the moment it was taken.
- The copies are drawn before the actor. One that shows the present (an Array with no delay) has the motion of the frame before while things move.

**Mesh engine (as it is in the code, SF6):**

- **`GeometryMesh`** is all the engine is given: triangles as a buffer has them, with the bone of each corner. Two that follow each other and make a parallelogram are one face of 4 corners; any other four stay as the two triangles that are drawn. **For a cubic model they come from one place**, `LimbTriangles`, which also
  makes the buffers of the limbs: an edit (section 22) goes there.
- **Its structure is apart from where its corners are** (`MeshTopology`): the faces, which corners stand at one place, the edges and the last cuts. A joint that moves or a shape key only gives other positions (`GeometryMesh#reshape`), which halves the time of a limb that bends. It is made again when it would not be the same one: two corners that were one part, a face is twisted by the joint or stops being so, or the cut of the joint is at another place. So **the cells of a pose never depend on what was drawn before it**, and a render is what was seen.
- **No triangle is left out**, not even one with no area: a shape key can open it (eyelids), and the count of the cells, which Build goes by, would change with the pose.
- **What decides a cut is the edge at rest**, with no joint and no shape key. The parts go up to a power of 2, 16 at most, so the points of a coarse cut are among the ones of a fine one. With a dissolve they are a multiple of the blocks instead (SF8): any number of parts leaves both sides of an edge with the very same points, as each one is a division of its own part (4,203,510 triangles cut at random, 0 open edges).
- **`FaceGrid`**: every face is a grid with the larger of two opposite edges on each side. A triangle is one too, with a corner as its first row: the one in front of the edge that needs the fewest parts, so a long and thin one is cut across.
- **The same points on both sides of an edge** (`FaceGrid#pointAt`). That larger side would leave a face with points on an edge that its neighbour does not have. They are joined to the one before them, so some cells next to the edge have three points and a few have nothing left. They were loose at first, on the straight line between the shared ones: closed on paper, but a point that lies on the edge of another face can let single pixels through. Checked with 429,264 triangles whose edges were cut at random: every edge has its other side, to the last bit.
- **`CutMesh`** keeps each point as a mix of the corners of its face, so a cut serves any pose. A **place** is what is moved, once for all the faces around it; a **point** is a place with a light and a spot on the texture. A place between two bones goes with both.
- **The normals lean on the surface as they did at rest** (`SurfaceStand`), instead of being the ones of the cells. So a face that is lit as round goes on being so, what is not moved keeps its own to the last bit, and one that is stretched leans the other way. Each one is measured with one cell, chosen at rest, so a cell that is flattened later does not change who measures.
- **Two layouts, shared and split** (section 18). In the split one each cell has its points and `GeometryPoints#cell` says which one it is.
- **`GeometryCell`**: its bone, piece, face, place in the grid, and its middle at rest and on the texture. **`GeometryBlock`** (SF8) is what is drawn or left out as one: one cell, or several when a curve needs finer cuts, so a pixel is never cut in half. What is left out is only missing from the triangles that are written, and the buffers take a new size without being made again.
- **`GeometryDriver`** cuts, moves in the order of the stack (a matrix among the deforms too), turns the normals once at the end and writes the triangles. It is the only one that does. A point that a deform sends nowhere (not a number) stays where it was, and any number of parts is taken to 1 to 16.
- **The shared points are written out per corner** (`DeformedMesh`), so the soft queue and the sides of the shells go on with their ranges. The gain is kept on the CPU and given up in the data that is sent.
- **`BoneDeform`** is what a limb takes to its draw: the chain, where the bone is and the key. It is in `GroupShape`, next to the matrix of Simple, so the poses that wait in a queue have it. When the chain has a matrix and also chooses cells, the mesh is only cut and the matrix does the rest (SF8).
- **`LimbMeshes`** answers `ModelInstance#getDrawVao`, the box of a limb and the draw without a buffer: first the joint, then the deforms. It keeps the last 8 shapes of each limb, as the joints did, and finds them by their key and not by who asks, so the passes of a frame share one and a queued draw finds its own or makes it again.
- **`GeometrySource#hasMesh`** says who can move points: since SF11, everything that is not over the size limit. The effects read it in `GeometryContext#mesh`.
- A twist or a taper later writes `move` and `cuts` and works in every form at once. That is the test of the design. **Passed in SF12** (section 30.2).
- A bevel does not fit here and should not: it is of the **Edit** family. What it asks of these phases is in section 22.
- **Measured outside the game:** a limb of 12 faces cut into 432 triangles, 35 µs; one that bends and is deformed but not cut, 80 µs; the same with 3,104 triangles, 420 µs; 2,048 triangles with no cuts, 280 µs; a face of 1,800 triangles whose shape key moves, 620 µs. The tangents and the sending are not in it.

**Curved on cubic models (as it is in the code, SF7):**

- **`GeometryDeform#nearest`** is the matrix that is the most alike, and `GeometryChain#nearest` joins them. What cannot move its points takes it: the one of Simple. Until SF12b a body part hung from a curved limb took it too. So nothing comes off its limb, and a form that never gets a mesh is right as it is.
- **The shells of the outline follow the points** (`DeformedVaos`, over what `BentVaos` gives). Each point of a shell goes with the one of the limb it is in front of (`ShellSpace`), and stays as far from the faces there as it was (`GeometryDriver#runShell`): it is `GroupShape#around` for a deform that is not a matrix, and gives the same for one that is.
- **The walls of a flat bone** are split in 4 by 4 parts, each with a plane of its own (`GeometryDriver#near`), as once it is curved each part is seen from another side.
- **The colours of a gradient are measured at rest** (`DeformedMesh#rest`), so they do not slide.
- `ModelInstance#getLimbBox` is the box of the pose, whatever the modifiers do: it is what a piece is measured with.
- The body, the glint, the colours, the soft queue and the shadow needed nothing: they already asked `getDrawVao` for the limb.
- **Do not make small arrays inside of the loop of the points.** Java 25 crashed the whole game while it optimized `SmearCurve#move`, every time, because of a `float[2]` of the noise. Java 21 did not. The probe of the curve was run on both.
- **Measured outside the game:** a player of 12 limbs that all move by themselves in a dash, 70 to 160 µs to prepare and 80 µs to move; with 40 limbs, 200 to 450 and 250.

**The vertex stream (as it is in the code, SF7b):**

- **`GeometryQuads`** runs the engine over quads that come one by one, with the bone they go with. Two that share an edge get the same points there without knowing of each other, as a cut only looks at the edge: 0 open edges in the probe.
- **`GeometryStream`** is what is done to everything drawn at a bone. It takes each quad back to the space of the limb, so the item and the armor follow the very same curve as the faces they are next to: 0.00003 blocks apart in the probe. `DeformingVertexConsumer` is the vertex consumer, and mixes the colour, the light and the
  texture of the four corners for the new points.
- **`CustomVertexConsumerProvider#deforming`** opens it for a draw, in a slot of its own and outside of the tint. `ModelFormGeometry#shape` gives the stream, and puts a matrix on the stack only when no point has to move.
- **The held items, the armor, the head slot and the elytra** need nothing else, nor their glint: they all write there. A skull, a shield or a trident are drawn by the game in its own way and get it too.
- **What waits in a queue** (an item or an armor that is half transparent) keeps the stream it was made with, and is ordered by where it is seen once it is curved (`GeometryStream#follow`).
- **A quad with no normal** does not say when it ends, so the last one is written before another layer is asked for or drawn. A layer that is not made of quads (lines) goes as it is.
- **The same quads in one draw are worked out once.** An enchanted armor writes them again for its glint.
- **Measured outside the game:** a sleeve in a wide swing 65 µs, and 150 µs for five passes of it; a sword of 100 quads, 120 µs.

**Openness.** The contract is internal until a second geometry modifier of the mod has used it. How to write one is in [how-to-geometry-modifier.md](how-to-geometry-modifier.md) since SF12, whose example is written outside of the packages of the mod, as an addon would.

A deform with a matrix that keeps every cell costs nothing per vertex, which is how Simple works in every form. `GeometryTable` is filled by the walk that already
exists; no new walk and no `instanceof` in a renderer.

## 8. Forms

| Form | Simple | Curved | How Curved is drawn |
|---|---|---|---|
| Cubic model, and the meshes of OBJ, voxel, Blockbench and Mineimator | Form, limbs | SF7 | Limb mesh |
| Held item, armor, head slot, elytra | With their limb | SF7b | Vertex stream |
| Mob | Form, limbs | SF9 | Vertex stream, by bone (`ModelPartMixin`) |
| Item, block | Form | SF9 | Vertex stream |
| Structure, and a block that is repeated | Form | SF9 | All its faces at once (`BakedFaces`), up to the size limit |
| Label | Form | SF9 | Vertex stream, for the text and the background |
| Billboard, image, video, framebuffer | Form | SF10 ✅ | Flat mesh |
| Extruded | Form | SF10 ✅ | Its buffer, as the ones of the shells of a limb (`DeformedVaos`) |
| Fluid | Form | SF10 ✅ | The same grid as a flat form, over its UV |
| BOBJ, emoticon, scene model (FBX, glTF, SNB) | Form, limbs | SF11 ✅, SF11b ✅ | Skinned mesh |
| Particles, light, anchor, trail | Not supported | Not supported | Notice through `evaluateFormSupport` |

A body part is a form of its own and follows its row, but it goes along with the chosen limb it hangs from (D-SF22), and in the Form scope it is a piece of its own (D-SF23). A framebuffer draws its body parts in its own image, so they only go with the image.

A flat form that moves straight towards its own face shows nothing in either mode: it has no width in that direction, so no part of it trails behind. A
billboard that faces the camera takes only the travel of its centre as motion, or the turn of the camera would smear it.

## 9. Authoring contract: Smear Frames

- **Capability:** `IGeometryModifier`. **Scopes:** Form and Limb. No Replay or Clip; `supportsClipModifiers()` is false.
- **Render layer role:** `NONE`. It draws and repaints nothing of its own.
- **Envelope:** yes, it scales the length.
- **Per-limb weights:** scale the length of the piece of that limb, read through `ModifierTargetWeights#resolve`.

| Parameter | Type | Default | Notes |
|---|---|---|---|
| `enabled` | bool, keyed | on | Package row |
| `mode` | stored | Simple | Simple, Curved |
| `amount` | float, keyed | 1 | Times the length of the path |
| `window` | float, keyed | 2 | Ticks back |
| `max_length` | float, keyed | 0 | Blocks; 0 is no limit. It was 2 until section 34 |
| `lead` | float, keyed | 0 | 0 all behind, 1 all in front |
| `squash` | float, keyed | 0 | 0 to 1 |
| `entry_time` | float, keyed | 0 | Ticks, 0 to 40; 0 is at once (SF13) |
| `tolerance_by` | stored | Speed | Speed, Rotation, Either (SF1c) |
| `min_turn`, `turn_fade` | float, keyed | 10, 10 | Degrees per tick, for Rotation and Either (SF1c) |
| `min_speed` | float, keyed | 0.3 | *Tolerance* in the panel, in blocks per tick |
| `speed_fade` | float, keyed | 0.2 | Blocks per tick |
| `motion` | stored | World | World, Follow position, Follow rotation |
| `cut_distance` | float, stored | 8 | Blocks in a tick, as in the Trail |
| `manual` | bool, stored | off | The way by hand instead of the motion |
| `manual_x`, `manual_y`, `manual_z` | float, keyed | 0 | Blocks, the way the smear is left behind |
| `manual_world` | bool, stored | off | Off: it turns with the form |
| `separate_bones` | bool, stored | off | Limb scope |
| `noise`, `noise_scale_x`, `noise_scale_y`, `noise_scale_z` | float, keyed | 0, 2 | Curved only. The last three are the width of each part on each axis, in texels (one `noise_scale` until section 63) |
| `dissolve` | float, keyed | 0 | 0 to 1: how much is gone at the tip |
| `dissolve_start` | float, keyed | 0 | 0 to 1: how far from the leading side it starts |
| `block_size` | float, keyed | 1 | Texels, as in the Texture Transition |
| `seed` | float, keyed | 0 | Pattern of the noise and the dissolve; keying it makes it flicker |

**In the code after SF8:** all of them. `block_size` goes from 1 to 64, and the noise and the dissolve share the `seed`.

The numbers of the speed are a first guess and are set in the game in SF4. Every keyed parameter is an exposed variable with the same id; there are no
instance variables, as it is not a generator.

**Panel sections:** *Shape* (mode, amount, max length, lead, squash), *Motion* (motion, window, cut distance), *Tolerance* (what it looks at, speed, rotation and their fades),
*Direction* (automatic or manual, vector, space), *Ragged ends* (noise, dissolve, start, block size, seed; closed), and *Separate bones* next to the limb tree.

**As it is in the code (SF4):**

- `SmearModifierType` names `GeometryTable.CAPABILITY` in its constructor, so the first walk collects it.
- The panel is `UISmearModifierPanel` (*Shape*) over `UIMotionModifierPanel` (*Motion*, *Tolerance*, *Direction* and *Separate bones*), and `MotionVariables`, `MotionTracks` and `MotionLabels` are apart too, with their texts under `modifiers.motion`: Motion Lines uses them in ML2.
- **What an option leaves without use is left out**, in the panel and in the timeline: the rows of the speed or of the rotation by what the tolerance looks at, and the motion, its window and the tolerance with a direction by hand. A track that is hidden keeps its keys.
- The scope has keyed weights, so it can go from the form to a limb during the film.
- **The notice of the forms** (`evaluateFormSupport`) is for the ones with no body (`FormCapabilities#hasBody`): particles, light, anchor and trail. With body parts there is none, as those do smear (SF5).
- The numbers of the speed (0.3 and 0.2) and of the rotation (10 and 10) wait for the author to try them.
- **After SF7:** *Shape* starts with the mode, and says so when the faces of the form cannot be curved. *Ragged ends* had only the noise, so it was only there in Curved. **After SF8** it is in both modes, with the noise only in Curved, and says so when the form cannot dissolve yet.

**Order in the stack**

| Stack, top to bottom | Result |
|---|---|
| Smear, Trail | Each copy has the smear of **its own moment** |
| Trail, Smear | Each copy has the smear of its own motion too, with the parameters read now |
| Smear, Shake | The Shake is part of the motion that is drawn, so it smears |
| Two Smears on the same limb | They add, in order: one for the travel and one manual, for instance |

**Global setting:** `geometry_max_vertices`, the largest structure (or repeated block) that is curved or dissolved, in vertices (default 100,000: about 10 ms per frame while it moves, measured in SF9; section 26).

## 10. Authoring contract: Motion Lines

- **Capability:** `IMotionLinesModifier`, which fills a table of its own, as the ropes do. **Scopes:** Form and Limb.
- **Compatible forms:** all with a box; it only reads where they were.
- **Render layer role:** `SOURCE`, on layer 1 by default, as the ropes, so a colour made for the form does not tint the lines.
- **Envelope:** yes, on the opacity.

| Parameter | Type | Default | Notes |
|---|---|---|---|
| `count` | int, keyed | 9 | Per piece |
| `window` | float, keyed | 4 | Ticks back: how much of the path a line covers |
| `length` | float, keyed | 1 | Times the path |
| `max_length` | float, keyed | 128 | Blocks; 0 is no limit. It was 2 until ML1: the lines of a giant or of a structure that falls have to be long (the author, 2026-12-26) |
| `length_random` | float, keyed | 0.5 | 0 to 1 |
| `width`, `taper` | float, keyed | 0.03, 1 | Blocks; taper 0 keeps the width, 1 ends in a point |
| `spread_x`, `spread_y`, `spread_z` | float, keyed | 1 | Times the box of the piece on each axis: where the lines start (one `spread` until section 63) |
| `gap` | float, keyed | 0 | Blocks between the form and the start of a line |
| `start_color_*`, `end_color_*` | float, keyed | white, white with alpha 0 | Four channels each |
| `color_source` | stored | Own | Own, Average of the texture of the form |
| `seed` | float, keyed | 0 | Place and length of each line; keying it makes them flicker |
| `luminous` | bool, stored | off | Not lit |
| `min_speed`, `speed_fade`, `tolerance_by`, `min_turn`, `turn_fade`, `motion`, `cut_distance`, `manual`, `manual_*`, `separate_bones` | | | As in Smear Frames |

- The place of a line is a point of the box of the piece chosen by the seed, so it does not depend on what was drawn before.
- It follows `path(p, s)` of that point: in a swing the lines curve.
- Each one is a strip turned to the camera, with its width joined at the bends.
- Under a Step the lines hold with the form, for the whole hold.
- A copy of a Trail or an Array draws its own.

**To look at in ML1, from the lines of BBSVFX:** all its lines take the arc of the **tip** of the limb, moved to where each one starts, so the ones near the shoulder are as long as the ones of the hand. Ours follow their own
point and get shorter towards the pivot. Ours is truer to the motion; if it looks poor, sharing the arc of the tip is the alternative. Its length follows the **latest** part of the motion and not the whole window, so a line grows and
shrinks along a swing.

**Shared code.** The parameters both modifiers have (speed, motion, cut, direction, pieces) live in one class both extend (`MotionModifier`, which reads them into `MotionSettings`), with one block of the panel, one set of
variables and one set of texts.

## 11. Classes

| Class | Layer | Role |
|---|---|---|
| `modifiers/geometry/`: `IGeometryModifier`, `GeometryTarget`, `GeometryEffect`, `GeometryDeform`, `GeometryTable`, `GeometryPiece`, `GeometrySource`, `GeometryContext`, `GeometryChain`, `GeometryChains`, `GeometryAbove` | Domain, new (SF1a) | The core of section 7 |
| `modifiers/geometry/mesh/`: `MeshDeform`, `GeometryMesh`, `MeshTopology`, `GeometryFace`, `GeometryEdge`, `FaceGrid`, `CutMesh`, `CutRest`, `SurfaceStand`, `GeometryPoints`, `GeometryCell`, `GeometryKey`, `BoneDeform`, `GeometryDriver`, `DeformedMesh` | Domain, new (SF6) | The mesh engine of section 7 |
| `modifiers/runtime/`: `PieceReach` | Domain, new (SF1a) | The pieces a modifier reaches (the form, or a bone and its children, or each bone apart) and the weight of each one, next to `LimbReach` and `PoseReach`. Motion Lines uses it too |
| `modifiers/motion/`: `MotionSource`, `MotionSample`, `MotionPath`, `MotionPaths`, `MotionFrame`, `MotionSettings`, `MotionTolerance`, `PieceMotion`, `MotionModifier` | Domain, new (SF1b) | What the draws give, the path of each point, which motion counts, the direction, length and speed of a piece, shared parameters |
| `modifiers/smear/`: `SmearModifier`, `SmearEffect`, `SmearDeform` (SF1b), `SmearModifierType`, `SmearVariables` (SF4), `SmearMode` (SF7) | Domain, new | The modifier and its maths |
| `modifiers/motionlines/`: `MotionLinesModifier`, `MotionLinesSettings`, `MotionLinesTable`, `MotionLinesAbove`, `MotionLines`, `MotionLineTracer`, `MotionLineSpeed`, `MotionLineWay`, `MotionLineExit`, `MotionLine` (ML1); `MotionLinesModifierType`, `MotionLinesVariables` (ML2) | Domain, new | The same for the lines (section 50) |
| `modifiers/motion/MotionModifierType`; `modifiers/ui/panel/ModifierColorChannels` (client) | Domain and UI, new (ML2) | What the types of the Smear and of the lines share, and a colour made of four keyed channels, which the ropes use too |
| `modifiers/runtime/PieceHandOver`, `modifiers/motion/MotionHash` | Domain, new (ML1) | What a form says to its body parts about the modifiers that act on pieces, and the numbers of a pattern; the Smear uses both too |
| `ModifierCapability` | Domain, used | Registers the two tables; the collector does not change (SC4) |
| `modifiers/motion/`: `FormMotion`, `MotionTrack`, `MotionHolds`, `MotionRecord`, `MotionPast`, `MotionBlend`, `ActorPlace`, `FormPlace` | Domain, new (SF2) | The motion of a form out of what is known of everything it hangs from, and how a Step reaches back |
| `forms/renderers/`: `FormGeometry`, `WholeGeometrySource` | Adapter, new (SF5) | What is done to any form in a draw, and a form without bones as one thing |
| `forms/renderers/model/`: `LimbGeometrySource`, `SkinnedGeometrySource`; `BOBJBone.shape` | Adapter and domain, new (SF5) | What the models share, and the bones of a skinned one |
| `forms/renderers/mob/`: `MobMeasurer`, `MobMeasure`, `MobGeometrySource`, `MobShape` | Adapter, new (SF5) | Where the bones of a mob are before it is drawn, and what is done to each one |
| `cubic/data/model/GroupShape` | Domain, new (SF3) | What is done to a limb when it is drawn, and the same for a shell around it |
| `forms/renderers/model/`: `ModelFormGeometry`, `ModelGeometrySource`; `modifiers/geometry/DrawnParts`, `cubic/render/LimbBoxes` (client) | Adapter, new (SF3) | The chains of a draw of a cubic model, its limbs as they are posed, and the boxes of limbs, items, armor and forms |
| `modifiers/motion/` (client): `MotionBakes`, `MotionBake`, `MotionScene`, `LiveMotion`; `film/FilmMotion` | Adapter, new (SF2) | Record what is drawn, evaluate the past of a film |
| `CopyAdapters` | Adapter, changed | The bake is armed by whoever needs it, with the longest window |
| `cubic/render/`: `LimbTriangles`, `LimbMesh`, `DeformedLimb`, `LimbMeshes` | Adapter, new (SF6) | The faces of a limb at rest, and its shapes: bent, deformed, or both |
| `modifiers/motion/`: `MotionCurve`, `MotionPace`, `MotionTurn` | Domain, new (SF7) | The way of a bone as a line that can be asked at any place, around its pivot; how fast something goes, and how it moves now |
| `modifiers/smear/`: `SmearMode`, `SmearCurve`, `SmearRings`, `SmearNoise`, `SmearLimbs`, `SmearPull` | Domain, new (SF7) | Curved, the thickness of its rings and its ragged ends; the smear of each limb by itself, and what one motion does |
| `modifiers/smear/`: `SmearSpan`, `SmearDissolve`, `SmearTip`, `SmearCells`; `geometry/mesh/`: `GeometryBlock`, `BlockGrid` | Domain, new (SF8) | How far behind each point is left, which blocks of the end are gone, and Simple with a dissolve; the blocks of a face |
| `modifiers/geometry/mesh/ShellSpace` | Domain, new (SF7) | Which point of a limb a point of its shell is in front of |
| `cubic/render/vao/DeformedVaos` | Adapter, new (SF7) | The shells of a limb whose points are moved |
| `modifiers/geometry/ShapedStack` | Adapter, new (SF6) | A stack that knows what a geometry modifier did to it, for the shells around a form |
| `ModelInstance`, `CubicVAORenderer`, `CubicCubeRenderer`, `ModelFormSoftDraw`, `BentVaos`, `ArmorBends`, `ModelFormEquipmentPass` | Adapter, changed | Ask the seam |
| `modifiers/geometry/`: `GeometryStream`, `DeformingVertexConsumer` | Adapter, new (SF7b) | The vertex stream |
| `modifiers/geometry/mesh/`: `GeometryQuads`, `QuadSink` | Domain, new (SF7b) | The engine over quads that come one by one |
| `CustomVertexConsumerProvider` | Adapter, changed | A slot of its own for the deform, over the tint one |
| `forms/renderers/utils/FlatMesh` | Adapter, new (SF10) | A flat form with its curve and its smear: what the image, the glint and the outlines are written through |
| `modifiers/geometry/mesh/GeometrySheet` | Domain, new (SF10) | The grid of points itself: where each place of a plane is now |
| `TexturedQuadPass`, `OutlineFlatPass`, `OutlineFlatContour`, `BOBJModelVAO`, `FluidMeshRenderer` | Adapter, changed | Take the deformed geometry |
| `forms/renderers/motionlines/MotionLinesRenderer` | Adapter, new (ML1) | Strips after the form, next to `RopeRenderer` |
| `forms/renderers/strip/`: `RenderStrip`, `StripDraw`, `StripPaint` (ML3, it was `RopePaint`) | Adapter, new (ML1) | The strips the ropes and the lines share |
| `forms/renderers/utils/AverageColors`, `graphics/texture/tween/TextureAverages` | Adapter, new (ML1) | The average colour of a form |
| `modifiers/types/smear/`, `modifiers/types/motionlines/` | UI, new | Client descriptors and panels |

`ModelInstance` and `ModifierCapabilityCollect` are long already: they only delegate. The strips of the ropes and the lines
are compared in ML1; what both need moves to a shared class instead of being written twice.

## 12. Phases

Each phase compiles and is one commit or more. One phase per request.

| Phase | Content | Difficulty and reasoning |
|---|---|---|
| **SF0** ✅ | This blueprint | |
| **SF0d** ✅ | The references read again (section 19) | |
| **SF0e** ✅ | Deformer systems with an open license (section 20) | |
| **SF0f** ✅ | The model formats and how dense they are (section 21) | |
| **SF1a** ✅ | Core of the geometry sub-API: capability, table registered in the walk that exists, effect, deform as a matrix, pieces, chain per bone. No type uses it yet: nothing changes on screen | **Medium** · reasoning high. Little code, but all that comes later stands on it |
| **SF1b** ✅ | Domain on that core: `motion/`, the maths of Simple, `SmearModifier` with its parameters. Not registered yet | **Medium** · reasoning medium |
| **SF1c** ✅ | What the scene of section 23 asks for: a piece for each body part in the Form scope (`PieceReach`), *Own motion* (`MotionFrame`, with the carrier of a sample split in two) and the tolerance by rotation. Domain only | **Low** · reasoning medium |
| **SF2** ✅ | Source of motion in films, live forms and the preview: bake armed by the Smear, evaluation before the draw, the time of each group from `ModifierTimeline` (SC2), cuts | **High** · reasoning high. The riskiest phase |
| **SF3** ✅ | Simple on cubic models: form and limbs, held items, armor, head slot, body parts, and the passes of section 7 | **High** · reasoning high |
| **SF4** ✅ | Type registered, panel, tracks, variables, the 22 languages. **First phase that can be tried in the game** | **Medium** · reasoning low |
| **SF5** ✅ | Simple on the other forms (section 8), copies of the Trail and the Array | **Medium** · reasoning medium |
| **SF6** ✅ | Mesh engine of section 7: `MeshDeform`, driver, cuts by edge for quads and triangles, `FaceGrid` with shared or split points and cells left out, `GeometryCell`, cache by key, the seam of the cubic model. Nothing changes on screen | **High** · reasoning high |
| **SF7** ✅ | Curved on cubic models and the meshes of the other formats that end as one: body, outline shells, glint, colour, soft queue, shadow | **High** · reasoning high |
| **SF7b** ✅ | Vertex stream adapter, with held items, armor, head slot and elytra | **High** · reasoning high |
| **SF8** ✅ | Dissolve: parameters, panel, languages; every adapter that exists gets it | **Medium** · reasoning medium |
| **SF8b** ✅ | Values by limb: the variable family of the Smear, read by each piece, in the catalog and the rules, the 22 languages (section 25.1) | **Medium** · reasoning medium |
| **SF8c** ✅ | The guided menu *Smear by limb*: create, change, one undo step, the 22 languages (section 25.2) | **Medium** · reasoning medium |
| **SF9** ✅ | Curved and the dissolve on mobs, items, blocks, structures (with the limit) and labels, over the adapter of SF7b | **Medium** · reasoning medium |
| **SF10** ✅ | Curved on flat forms (`FlatMesh`), extruded and fluid; the curve of the billboard reaches its outline and glint | **High** · reasoning medium. Many passes take the four corners |
| **SF11** ✅ | Curved on BOBJ, emoticons and scene models, with no cuts: the hook after the skinning, shared points, the hull of the outline, the armor. Enough for a dense mesh | **Medium** · reasoning medium |
| **SF11b** ✅ | The cuts of those meshes, for the coarse ones (the simple emoticons): buffers of their own, the ranges by bone, the alpha by vertex, and the edges between the materials of a scene | **High** · reasoning high |
| **SF12** ✅ | Review of the limits, how-to page (with how to write a geometry modifier), in-game checklist | **Low** · reasoning low |
| **SF12b** ✅ | A body part follows the curve of the limb it hangs from, as the held items do | **Medium** · reasoning high |
| **SF13** ✅ | **Entry time**: the smear of each limb comes in little by little and does not go behind where its motion started (section 33) | **Medium** · reasoning high |
| **SF14** ✅ | *Smear by limb* as an icon in the header of the Smear, over a hook any inspector can use (section 47.1) | **Low** · reasoning low |
| **SF15** ✅ | The Trail can measure the way of its limbs, so the copies of an arm hide when the arm is still and not when the actor is (section 47.2) | **Medium** · reasoning high. It changes the Trail, which films already use |
| **SF16** ✅ | The guided menu *Smear with copies*: create, change, one undo step, the 22 languages (section 47.3) | **Medium** · reasoning medium |
| **ML1** ✅ | Lines: domain and drawing in the world (section 50) | **Medium** · reasoning medium |
| **ML2** ✅ | Type registered, panel, tracks, variables, the 22 languages (section 51). **First phase of the lines that can be tried in the game** | **Medium** · reasoning low |
| **ML2b** ✅ | Values by limb, as the Smear has, and the window that makes them, shared by both (section 52) | **Medium** · reasoning medium |
| **ML3** ✅ | Render layers, soft queue, shadow pass, copies, shader packs (section 53) | **Medium** · reasoning medium |
| **ML3b** ✅ | The effects of the Limb scope reach the lines of those limbs (section 54) | **Low** · reasoning medium |
| **ML4** ✅ | Review of the limits and of the code of ML1 to ML3b, how-to page, in-game checklist (section 55) | **Low** · reasoning low |

**Cut line.** After **SF5** the Smear is complete in Simple and can go to `master` by itself. In that case `mode` is not shown until SF7. ML1 only needs SF2, so
the lines can also go before Curved.

## 13. Verification

Without the game: compile, `check_modifier_type_contract.py`, `check_modifier_capability.py`, `check_modifier_preset.py`, and the parity of the languages. The maths is
checked with throwaway fixtures, kept out of the commit:

- Curved and Simple agree in a straight movement.
- In a turn the pivot does not move, in both modes, and no ring is narrower than the limb.
- The film of the author, drawn frame by frame with the real model and its idle sway, before anything is called done.
- A limb that moves alone leaves the rest as it is, in both modes, and a smear never changes in a frame by more than the limb moved, but for a change of direction.
- No gap between the faces of a cut cube, nor between two bones of a piece, nor between two materials of a scene, nor between a dense part and a coarse one.
- A dense mesh comes out with the same faces it had. The cuts are the same with a shape key and without, and for a model saved in other units.
- The dissolve leaves the same cells out in each pass and frame, and none at 0.
- The identity of a cell does not depend on the pose nor on the frame; in the split layout a cell that moves does not drag its neighbours.
- A cut, the first tick and a still form give no smear.
- Of the core (SF1a): a form with no geometry modifier has no table; the chain keeps the stack order, also when two modifiers group the same bone in different pieces; several matrices give the same as one after the other;
  an effect that needs a mesh gives its matrix where there is none.
- Of the pieces (SF1a, SF1c): in the Form scope a body part smears by itself, along its arc, and does not drag the form; it does not smear twice when it is chosen with its limb; a limb keyed from 0 to 1 comes in little by little; the tip of an item that sticks out does not go past where it is.
- A piece that spins in place gives one that does not jump from frame to frame, also when it starts to travel.
- A bounce smears only from the turn on once a tick has gone by, wherever the samples fall.
- A window shorter than a step reaches the previous hold, and nothing changes during the hold.

**For SF3 and SF5:**

- The root of a form is the space its bones are captured in. A model is drawn turned around, so for it that is **after** the half turn (`motionRoot`).
- `source(form)` has its bones only once they are posed. The chains are made after that, in `ModelFormWorldDraw`, where they are recorded.
- The outline around every cube (`ModelFormCubeShells`, from `master`) draws the cubes by itself, so it is one more reader of section 7.

### 13.1 In the game

For the author. Put together in SF12 from the notes of every phase, by what has to be on the screen. **The first two sessions say if it can go to `master`**; the rest can be done little by little.

**Already confirmed by the author** (2026-12-24): the arm that turns 254 degrees in 2 ticks, in Simple and in Curved, and dragging the paused film over it.

**Session 1: a film with a player (cubic model)**

- [ ] With the values by default: a walk and a sprint without a smear, a punch and a dash with it.
- [ ] The swing going back and forth, while running, with a sword and with armor. The arm bends and keeps its thickness, the shoulder stays, and it catches up little by little when it stops.
- [ ] A spin of the whole body, and a head that turns. The three options of *Motion that counts* in a swing while running.
- [ ] *Dissolve* at 1 and at 0.5, in both modes, with *Dissolve start* and *Pixel block*: the shoulder is whole, the holes of the armor are over the ones of the skin, and nothing flickers when only the camera turns or the elbow bends.
- [ ] The same frame reached by playing, by dragging and in an exported video. A film that opens paused far from its start.
- [ ] A Step Interpolation of 2 and of 5 ticks: the smear stays for the whole hold. A teleport and the first tick make none.
- [ ] A film from before the series looks the same. The models, items, images and mobs with no smear too, with and without a shader pack.

- [ ] **Something big that spins** (section 34): the player with the tree, *Maximum length* at 0 and at 2. The tree bends as much as the player, up to half a turn, and does the same playing, paused and at few frames in a second.
- [ ] **The shade of a structure**, with no pack: the same with a smear, with a clip, with 99 % of opacity, with a tint, and without any of them.
- [ ] **SF13, Entry time:** a fast punch in Curved with *Amount* 2 or 3. With 0 the smear starts whole and goes behind the shoulder side; with 3 or 4 it grows, and never goes behind where the arm was. The same when the paused film is dragged, and with *Enabled* keyed in the middle of the punch.

**Session 2: the other forms, in Curved and with Dissolve**

- [ ] **Emoticons**, normal and **simple**, with armor and an item, whole and by limbs: the joints stay closed, and the simple ones bend smoothly and go away in pixels. A texture of its own on a limb, a limb at half the opacity, a glint, and a trim on the armor.
- [ ] **A BOBJ, an FBX and a glTF model**, one of them with several materials: no gap where two of them meet. None of the last two was tried outside the game.
- [ ] **An FBX in centimetres or millimetres**, with something thin and with armor or an item: it bends smoothly, the holes of the dissolve go right through, and it is not slower than another one.
- [ ] **OBJ**, a model with shape keys, one whose limbs bend, and one with several materials and *Separate bones*.
- [ ] **Mobs:** a zombie with a sword and armor, a player skin with its sleeve, a sheep, an enderman with a block, a boat and a minecart.
- [ ] **Items and blocks:** a sword, a block, a chest, a shield, a trident; in the hand and as forms. Elytra, a skull and a spyglass in use.
- [ ] **A structure** with stairs, glass, water and a chest, and a repeated block. One over the limit: the notice of the panel, and the frame rate of a big one.
- [ ] **Flat ones:** an image, a video, a framebuffer, an extruded image, a label with a background and a shadow, and a fluid. A billboard with a curve. One that faces the camera does nothing when only the camera turns.

**Session 3: how it is drawn**

- [ ] Both outlines (around the form and around every cube), with a long smear: as thick as without it, with the same holes as the form, also with *Walls in flat parts* and on a label. No jerk with an image of 1024 pixels.
- [ ] Two body parts with an outline only on the first one: the second one stays on its bone.
- [ ] Glint, colour mask, gradient, half transparent and No shading.
- [ ] A shader pack on and off: normals, normal maps, the shadow, and the parallax of an item.
- [ ] Sodium on: mobs, items and blocks.
- [ ] The dissolve on a skin of 64 and one of 128 pixels.

**Session 4: with the rest of the mod**

- [ ] A Trail and an Array, above and below the Smear: playing, after a jump and paused; a radial Array; the three kinds of frozen copy.
- [ ] **SF14 to SF16:** the icon in the header, with the title at the top and at the bottom; *Smear with copies* on an arm of an actor that stands still, one that runs, and on the whole form; undo and redo in one step; open it again and change it.
- [ ] *Smear by limb*: make one for two arms, key both variables and play it; open it again, take one bone out and add another. Undo and redo in one step. In the form editor, in a film and in an animation state.
- [ ] **SF12b:** a sword or a model that is a **body part** of the hand, in Curved and with *Dissolve*: it follows the hand and goes away with it. The same with an image that faces the camera, a mob, a body part of that body part, an outline (Geometry) on the actor, and a modifier of its own on the sword.
- [ ] Two arms with a different amount by rules; the bone of a body part; a copy of a Trail.
- [ ] Physics, a rope, a particle emitter, a label that faces the camera and a framebuffer with particles, on a limb that smears: they do not jump.
- [ ] A form that is worn, an actor with no film, a model block that looks at the player, a projectile, and all of it on a moving horse.
- [ ] The onion skin on, and while recording a replay that has a smear.

**Session 5: the panel**

- [ ] Each option, its tip, `Ctrl+Z`, the rows and tracks that come and go. From Simple to Curved and back. *Manual direction* on a still pose and in a model block.
- [ ] A form with no body (particles, a light) with a body part: no notice about its faces.
- [ ] Some other languages, one of them from right to left.

**Session 6: how long it takes** (with the profiler, line *motion evaluations*)

- [ ] Twenty actors that smear at once, against the modifier off.
- [ ] A jump in a long film with a long Trail: no stutter while dragging it.
- [ ] A mesh of many triangles, and a coarse FBX with an outline.

**Session 7: Motion Lines.** The first five say whether it can go out; it takes the place of the lists of sections 51 to 54.

- [ ] **With the values by default:** a walk and a sprint with no lines, a dash and a fast punch with them. Limbs, the arm: only the arm. Whether 9 lines, 4 ticks and a width of 0.03 are right, and whether the short ones next to the shoulder look poor.
- [ ] **The way they follow:** a swing and a spin are arcs. A bounce, a teleport and the first tick. The same frame by playing, by dragging and in an exported video.
- [ ] **In front of and behind** glass, water and a half transparent form.
- [ ] **A shader pack:** normal and *Luminous* lines, by day and at night. Their shadow gets fainter to the far end; with *Shader shadow dithering* off it ends in the middle.
- [ ] **Leash and Fishing line,** which share their code: as they were, also with a tint and a glint in their layer. With a pack, their shadow at 25, 50 and 100 % of opacity. A thread at 30 % behind and in front of water.
- [ ] A limb that is **hidden** by the pose, with lines on the whole form: none from it, and as many as before from the rest. The same on an emoticon.
- [ ] *Separate bones* on an arm, and two body parts that are the same (two swords, a row of cubes): their lines are not the same ones.
- [ ] **Layers:** a Tint in 0, in 1 and in both; the same in Limbs on an arm; an alpha at 0, a Glow and a glint. A gradient of the whole form over the lines, with a Tint on one arm and without it.
- [ ] **Copies:** a Trail and an Array; a Trail of an arm with lines on the whole form; the same on a mob, where they are as opaque as the arm.
- [ ] **Values by limb:** two arms with another length and another colour, keyed, undone in one step, opened again. And the window of the Smear, which was moved.
- [ ] Something big that falls, with a long window: long lines, and the frame rate. A Step Interpolation. Next to a Smear Frames, with *Gap*.
- [ ] A mob, an item, an image that faces the camera, a body part that a limb carries, a framebuffer with a form that moves inside, a thumbnail.
- [ ] Each option of the panel, `Ctrl+Z` on a colour, the tracks that come and go, *Average of the texture*. *Manual direction* in the form editor and in a model block. Some other languages.

## 14. Risks and limits

- **The past in a film.** Solved in SF2 without playing it from tick 0 (section 5.3). Its cost after a jump is still to be measured in the game, with the profiler: one evaluation for each tick of the window, only while what was drawn does not reach.
- **Memory of the bake.** It is recorded for the forms with an active Smear or Lines only, and dropped when they end.
- **Cost of Curved.** Measured in section 16.4: 0.05 to 0.2 ms per player on the CPU. It is only paid while something moves over the minimum speed.
- **Structures.** 100,000 vertices are about 10 ms per frame and not the 2 of section 16.4, which left out the normals and writing the faces. Hence the limit, that the user can lower.
- **Sodium** writes vertices by a fast path (`RecolorVertexSodiumConsumer` exists for that). The deforming consumer does not take part in it, so the slow path is used while it smears, as with the recorder of `MobQuadSorter`.
- **Shader packs** that keep the previous position of each vertex (motion blur, temporal antialiasing) do not know about the smear.
- **A fast turn.** A smear is never longer than half a turn, or it would fold over itself. The limb may have turned more: 254 degrees in 2 ticks were tried in the game.
- **A body part that cannot move its points** (particles, a light, a structure over the limit) goes along with a curved limb with the matrix that is the most alike. The rest follow the curve since SF12b (section 30.3).
- **The parallax of a shader pack on a curved item or armor** can be off: the pack works out the middle of the texture of each quad by itself, and the quads are cut.
- **An elbow that bends a lot while the shoulder swings** can still leave some ring thinner (in about one of 14 random cases outside the game).
- **A sharp change of direction** would fold the mesh over itself with no turn at all, a known fault of the method of SMEAR (section 19.3). The path ends there (section 5.1). What is lost, the part before a bounce, goes away little by little (D-SF29).
- **The outline (Geometry) of a flat form** got thicker the way the form was stretched until SF10, and so did the one of an item that is a flat sprite. Now all of them stay as thick as they were (section 27.2). The stack of the form knows what part of it is the smear (`ShapedStack`).
- **What a mob draws without cubes on one bone** (the block of an enderman, the mushrooms of a mooshroom) goes with the whole form but not with a chosen limb.
- **The copies after a jump.** Until what was drawn reaches back to them, their past is worked out in each frame: some evaluations more for each copy. To be measured in the game with a long Trail.
- **A film that plays under 20 frames in a second** has its past worked out in each frame, as when it is dragged. The physics cannot be worked out, so there they do not count in the smear.
- **A limb scaled to exactly 0 along one side** has no way back to its own space, so it is drawn with no smear.
- **A body part is measured at rest.** One that is animated a lot, along with a chosen limb, can leave its leading side a little off. Its own smear, in the Form scope, is measured as it is posed.
- **Collision with the ground.** The smear can go through blocks and other forms. Out of scope.

## 15. What is closed and what is taken for granted

**Closed by the author:** the dissolve has a hard edge, and the default mode is Simple.

**Told to the author, with no objection:**

1. **Follow position** also leaves out the translation of the **root form**, not only the one of the entity, as the path of the Trail counts both.
2. **Form scope in Simple** reads the motion of the form as a whole: an arm that swings on a still character needs the Limb scope, or Curved.
3. **`lead`** follows the present direction and never reads the future, so a film and a live form look the same.

**Taken for granted:**

1. An outline surrounds the smeared shape, and the holes of the dissolve are holes of the outline too where its shell shares the cells.
2. The hitbox, the shadow circle of the game and the name tag do not stretch. The shadow of a shader pack does.

## 16. SF0b: how each form is drawn ✅ (read-only, December 2026)

Read in the code. Nothing was run in the game.

### 16.1 The four ways

| Way | What was found | What it asks for |
|---|---|---|
| **Limb mesh** | The body, the glint and the colour passes draw the buffer of `getDrawVao`. The shells go through `BentVaos`, which cuts and bends a VAO that keeps its data (`setData`). `updateGeometry` already replaces positions, normals and tangents of a live buffer | The same steps with another maths. The caches keep 8 shapes by **angle**; here the key is the one of section 7 and the queued draws have to hold theirs |
| **Skinned mesh** | One place: `BOBJModelVAO.updateMesh`, right after `processData`. The arrays are on the CPU there | A hook in that place, no GPU skinning while it smears, and the mesh marked as changed. The faces are cut there too (SF11b) |
| **Vertex stream** | Mobs, items, blocks, text, armor and block entities end in `CustomVertexConsumerProvider.getBuffer`. `MobQuadSorter` already records quads and writes them later, and `GlintFormUvConsumer` already takes a position back to the space of the form | A consumer that keeps four vertices, takes them to the form, runs the driver and writes the cells |
| **Flat mesh** | Billboard, video and framebuffer share `TexturedQuadPass`. Everything there takes the four corners (`quadXY`), about twenty-five methods between that class, `OutlineFlatPass` and `OutlineFlatContour` | A `FlatMesh` in place of the corners. The most scattered change of the four |

### 16.2 The curve of the billboard

`CurvedPlaneGeometry` is a deform of this family in all but the name: pure maths, a face cut in strips, normals of its own. It gives the shape at rest that a smear then moves, and its strips are
the model for `FlatMesh`, which cuts along both sides.

**Found on the way, fixed in SF10:** only the body of the billboard took the curve. Its glint, both outlines, the depth stamp of the outline and the sort distance still got the four flat corners. All of them go through `FlatMesh` now.

### 16.3 Details to respect

- **One slot for the tint.** `setSubstitute` holds a single wrapper and a dozen places set and clear it. The deform needs a slot of its own, outside the tint.
- **The end of a quad.** Text and glint layers have no normal, so a vertex does not say when it ends. The last quad is written before the layer changes or is drawn, where `MobQuadSorter.flushActive` is called.
- **Structures** draw from a GPU buffer without a shader pack. While they smear they take the CPU path (`BakedStructure.render`), the one they always use with a pack.
- **Extruded** builds its mesh in `TextureExtruder` and does not keep the arrays: it has to keep them (`setData`) when a form asks. Its pixels are cut already, so it needs no more cuts.
- **BOBJ dissolve:** a triangle that is left out collapses into a point, as the mesh cannot lose faces. The pattern is of triangles and not of pixels. The tangents are made **before** the collapse: a triangle without area breaks them.
- **Copies of a model.** Several forms share one model, so a deformed buffer is found by its key and never by the model alone.

### 16.4 Cost

A throwaway test outside the game: a player with both layers (72 faces), a path of 4 samples, a direction and a box per point, normals made again. The first
version made each corner of each triangle by itself; the second shares the points, as the welds of BBS FS do (section 17).

| Case | Points | Each corner by itself | Shared points |
|---|---|---|---|
| Corners only | 288 | 0.01 ms | 0.01 ms |
| 4 cuts per side | 1,800 | 0.15 ms | 0.06 ms |
| 8 cuts per side | 5,832 | 0.60 ms | 0.20 ms |
| Dissolve, cells of 1 texel | 4,360 | 0.42 ms | 0.16 ms |
| Dissolve, cells of 2 texels | 1,400 | 0.10 ms | 0.05 ms |

With shared points and a list of cells there is also about a quarter of the data to send (42 KB and not 162 for 4 cuts). It leaves out the sending itself and the tangents of a shader pack.
Twenty players at 4 cuts are a little over 1 ms per frame. 8 cuts are only worth it in wide turns.

### 16.5 Verdict

| Way | Difficulty | Why |
|---|---|---|
| Limb mesh | High, known ground | The bends solved the same readers |
| Vertex stream | High once, then low | One consumer gives five forms and the equipment |
| Flat mesh | Medium, long | Easy maths, many signatures |
| Skinned mesh | Medium | One place to hook |

No form is blocked. The hard part of the series is still the source of motion (SF2), which both modes and the lines need.

## 17. SF0c: the bevel and the welds of BBS FS ✅ (read-only, December 2026)

Read in the history of the repository. Nothing of it was run.

### 17.1 The bevel

There is no branch of its own: it is one commit, `f1adf484b` (2026-07-08), in the history of every branch, removed whole two weeks later by `211ff34dc` and its twin `c0c10a089`. The message says it was
removed **by request** and gives no technical reason, so none is assumed here.

What it was: two values of the **model** (radius in pixels and segments), not of a form and not animated. `ModelCubeBevel` rebuilt the faces of each cube once, before its buffers were made: each face
got smaller by the radius, each edge became a strip of a quarter of a cylinder and each corner an eighth of a sphere.

| What it shows | For us |
|---|---|
| It runs once and the result is kept | Confirms the **Edit** family of section 7, apart from Deform |
| The faces it makes are ordinary ones, so what comes after did not know about it | Confirms the order: edit, bend, deform |
| It first had to teach the renderers to take **triangles** and a **normal per vertex**. That part stayed when the bevel left | Ours skip any face without 4 corners (`CubicCubeRenderer`, `CubicVAOBuilderRenderer`, `BendCutter`) and have one normal per face. `GeometryFace` takes 3 or 4 corners and their normals from the start |
| The welded faces were left sharp, with a list of faces it could not touch | A bevel here has to leave alone the faces that a joint cuts |
| A corner that took one single point of the texture broke the tangents | No face without area on the texture. The same rule is in the BOBJ dissolve (section 16.3) |
| It changed the faces of the model itself | As a modifier it cannot: a model is shared by all its forms. It needs a version of the mesh per set of parameters |

With 2 segments a cube goes from 6 faces to 62, and with 4 to 182.

**A future bevel needs, before anything else:** triangles and normals per vertex in the cubic renderers, a version of the mesh per set of parameters, and an answer for the outline (`OutlineShellBuilder` works from the box of
each cube and faces of 4 corners). None of it is needed by Smear, so it is **not** added to this series.

### 17.2 The welds

More useful than the bevel. They bend the joint between two bones, as our cubic bends do, and they went through the problem Curved has: a mesh with a new shape in each frame.

| Step | What they did | What it taught them |
|---|---|---|
| June | Cut and bend in each pass, on the CPU | Almost every bone of an animated character left its buffer, in the world, the picking and the shadow |
| `ca6eece00`, August | Pose it once in the space of the model and keep it by a key made of the pose | The maths does not depend on the camera, so all the passes share it and a paused film costs nothing |
| `069e40554`, September | Make each point once and let the cells share it | 384 points were being made where 81 were enough |
| `dba394d7c`, September | Normals from the grid after it moved | With the ones of the rest the light stays flat over a bend |
| `afe46188a`, October (`WeldMesh`, `WeldBandVAO`) | Lay the grid out once; per frame, only positions and normals go to the GPU | It replaced the two versions before it |

They ended where section 7 wants to start. What this changes in the plan is already written in sections 6.3, 7 and 16: shared points, normals from the neighbours, cuts along both sides, a cache by key and a mesh lent to the queued draws.

### 17.3 What does not carry over

- Their band covers cubic models only. The other three ways of section 16.1 have no precedent there.
- Their grid draws with a list of cells. Our limb buffers also hold the pieces the soft queue sorts and the sides of the shells, both as ranges of vertices. SF6 decides if they become ranges of cells or if the shared points are written out per corner, which
  keeps the gain on the CPU and gives up the one of the data.
- They have no motion source: SF2 stays as hard as it was.

**Verdict.** SF6 and SF7 start from a known answer and lose most of their doubts; their difficulty goes from finding the design to writing it. The phases do not change.

## 18. A future Build modifier: what the base foresees for it

An idea of the author for later. It is **not part of this series**: no phase, no code and no closed parameters. It is here because it asks for three things that are cheap now and expensive afterwards.

**The idea.** A form shows up little by little, piece by piece, in an order (a direction, a distance, at random), and each piece may come in with an animation of its own. One modifier with
**two modes**, which take two different ways:

| Mode | Unit | Who moves it | Way |
|---|---|---|---|
| **Limbs** | A limb | The modifiers of the stack | Not this base. As with a Trail: what is **above** Build applies as always, what is **below** runs once per limb, with a clock that starts when the limb shows up |
| **Faces** | Loose faces, or faces grouped by cube or by block | Parameters of Build itself (fall, grow, fly in) | This base: `keeps` for what is shown and `move` for how it comes in. A cube or a block is a group of faces that moves as one |

**Other modifiers in the Faces mode.** They go on working, on the **whole limb** and with one time for all its faces: a face has no clock that a modifier can read. This is a limit on purpose:

- **Performance:** the colour modifiers are shared out by limbs. By face they would be evaluated, and sometimes drawn, hundreds or thousands of times.
- **Complexity:** what is translucent is drawn back to front. A different opacity in each face would need all of them sorted.

| Modifier | Limbs mode | Faces mode |
|---|---|---|
| Color Alpha, Tint, Paint, Grade, Glow, Glint | Each limb with its own clock: a fade or a tint as it comes in | The same on every visible face of the limb |
| Color Mask | Each limb with its own clock | Its volume cuts through the faces as always, without knowing when each one showed up |
| Shake, overlays of pose and transform | Each limb with its own clock | They move the limb with the faces it shows |

An effect of colour **per face**, if it is wanted, is a parameter of Build (a colour of entry that fades away, for instance). To show a face gradually the dissolve is better than the opacity, as it has
nothing to sort.

**What SF6 foresees:**

1. **Split points.** A smear needs the cells to share their points. A face that flies in on its own cannot, or it would drag its neighbours.
2. **A stable identity** (`GeometryCell`), so the order of the pieces is the same in every frame.
3. **`move` knows the cell** of each point (`GeometryPoints`), as a cube or a block has to move as one.

**What is left for the series of Build:**

- The order of the pieces and the clock of each one, in pure Java, shared by the two modes.
- A tick per limb. Today a modifier is evaluated with **one tick for all its limbs** (`ModifierEnv`). The stack would run once per group of limbs that share their time, as `ProceduralSplit` groups the bones of a mob.
- The index and the life of each limb as context variables, so the rules of a Variables modifier reach them.
- `BlockGroup.split` already knows which faces belong to each block.

## 19. SF0d: the references read again ✅ (read-only, December 2026)

Read before SF1. Nothing was run and no code was copied. It confirms sections 2 and 17; this is only what they did not say.

### 19.1 BBSVFX and its port

The port draws the same smear and the same lines. It changes how it hooks into 2.x and leaves out the IK when it goes back in time.

| What it shows | For us |
|---|---|
| It checks first whether anything moves in the window and draws no copy if not. Without it, the smear slowed down every actor | The minimum speed has to be checked **before** any mesh is made |
| A Trail **form** used as a body part keeps the places where it was drawn. Drawn again at past moments, its ribbon broke | The evaluation of the past (section 5.3) works on private copies and draws nothing. It has to stay so |
| Body parts on other bones were repeated with each copy | A piece carries only the body parts of its own bones |
| Its state is static, and an exception in the middle of a copy left limbs hidden | Ours travels with the draw (no mutable global state) |

### 19.2 BBS FS since section 17

The branch `dev` went on after `afe46188a`: a weld can bend along a curve (`e76f70787`) and other bones can sit on the bent surface (`84bf40220`), both of 2026-11-10.

| What it shows | For us |
|---|---|
| Between two poses it splits each matrix into **rotation and stretch** and blends them apart | `MotionPath` has to do the same between samples. Blending the matrices as they are makes a limb thinner in the middle of a turn |
| A pose that **mirrors** the limb has no rotation to take out, so it uses the simple bend | The same limit: a mirrored limb needs its sign kept apart, or to fall back to Simple |
| What hangs from a bent bone was left floating, so it had to be placed on the bent surface | In Curved, a body part or an item takes the path of its **own** points and not the matrix of the limb, or it comes off the hand |
| The tangents for the shader packs only turn with the cube; just the normals are made again | A cheaper first version than the one of section 6.3. SF7 compares both with a pack that uses normal maps |

### 19.3 The papers

HAL does not serve the papers to an automated reader, so only their summaries were read this time, and never the code of the add-on. The follow-up of 2025 is about smears that cross **themselves**, by a local turn or by a sharp
change of direction such as a bounce. How it solves it was **not** read. The two cases have an answer of our own in sections 5.1 and 14.

## 20. SF0e: deformer systems with an open license ✅ (read-only, December 2026)

Another Blender add-on whose code could be read was looked for, and **none was found**: SMEAR, smear-lab, Obake Smear, TimeSlice and EAD are GPL, and the rest are paid or do not say their license. Their code was not opened. Two projects
for Unity with the MIT license were read instead. One of them is closer to what is built here than an add-on would be. Nothing was run and no code was copied.

### 20.1 Deform

A stack of deformers over any mesh, with about thirty of them (twist, bend, taper, squash, noise, lattice). It is the job of our Deform family, finished and in use.

| What it does | For us |
|---|---|
| Each deformer gets **all the points** in one call and not one by one | Changes the contract: `move` takes the points of a bone (section 7) |
| It prepares what is common first, then runs | Confirms `prepare` apart from `move` |
| Each deformer **declares** what it changes, and only that is sent to the GPU | Ours is told by the type: a matrix sends nothing, a `MeshDeform` sends positions and normals |
| The normals are made **once**, after the last deformer | Confirms the driver |
| It always starts from the mesh at rest, never from the last frame | Confirms the same. What accumulates is not the same when scrubbing and when playing |
| A deformer can ask for the box **after** the ones before it | Not followed: ours is the one of the pose, so a deform does not depend on its neighbours and the cache key is complete |
| Twist or bend work along an **axis of their own**, with a start and an end; past them the points go on straight | What a future twist will need. It fits in `prepare` with no change to the contract |
| A mask mixes the result with the points of before, by zone | Not built. The driver has both sets of points, so it can be added later without touching any deform |
| By default the result is ready in the **next** frame, to use the other cores | Not followed: a video needs the exact frame. If the cost asks for it, the pieces can be shared among cores inside the frame |
| It never cuts the mesh: a simple one bends badly | Our cubes have 8 corners, so `cuts` has no model to follow there |

### 20.2 The smear in a shader

It drags the vertices behind the centre towards the place where the object was some frames ago, with noise for ragged ends.

| What it does | For us |
|---|---|
| It works in the vertex shader | Not followed: a shader pack replaces the programs, so the smear would be lost with it (and in its shadows) |
| It counts frames, so the length changes with the frame rate | Confirms ticks |
| Its noise is fixed in the **world**, so the ragged ends slide over the object as it moves | Confirms ours, fixed on the texture (section 6.3) |
| It limits the length on each axis apart, which turns the direction | `max_length` limits the length of the vector and keeps its direction |

### 20.3 What changed in the plan

The contract of section 7 had three gaps, found by comparing it with Deform and with how our tables are filled:

1. **It mixed what is asked with what is done.** The walk runs before the pose and the motion are known, so a modifier could not hand over a finished deform. Now it gives a `GeometryEffect`, and the deform comes from `prepare`.
2. **It did not say how to know that a mesh is still good.** The cache was to be kept "by what shaped it" and no deform had a way to tell it. Now there is `key`.
3. **It did not say who decides to fall back to Simple.** Now the draw says what it can do (`GeometryContext`) and the effect answers.

## 21. SF0f: the model formats, and how dense they are ✅ (read-only, December 2026)

An idea of the author: a model that already has many faces does not need more. It is right, and measuring it changed two things: what decides is the **edge** and not the number of faces, and the meshes with bones, which were not going to be cut, need it when they are simple.

### 21.1 The formats

`ModelFormats` lists eleven endings. They end as **two** kinds of model, and that is what chooses the adapter, never the format:

| Ends as | Formats | What to know |
|---|---|---|
| `Model` (limbs with cubes and meshes) | `.bbs.json`, `.geo.json` | Cubes, with few faces and long edges |
| | `.obj`, `.bbmodel` with meshes | Any density, in one limb or several. They may have shape keys |
| | `.vox` | A face for each side of a voxel that is seen: many and tiny, with nothing to cut |
| | `.mimodel`, `.miobject` | Cubes, and flat pieces with thickness: a big face with a rim of tiny ones |
| `BOBJModel` (one mesh with weights) | `.bobj`, emoticons | From 200 triangles (simple) to 5,000 |
| | `.fbx`, `.gltf`, `.glb`, SNB (`.bbs.json` with its mark) | A `SceneModel`: **one mesh per material**, with morphs, sometimes in other units. The file may have tens of thousands of triangles |

A new format that ends as one of the two needs nothing here.

### 21.2 Measured

Models of the mod, for an arm that swings 90 degrees with the tolerance of section 6.3 (0.7 blocks long, 0.25 wide):

| Model | Triangles | Usual edge, in blocks | Parts per edge |
|---|---|---|---|
| Emoticon, `default.bobj` | 5,016 | 0.07 | 2, at the limit of needing none |
| Emoticon armor | 4,108 | 0.09 | 2 |
| Simple emoticon, `default_simple_plus.bobj` | 224 | 0.39 | 4 |
| Eyes, `eyes_31/base.obj` | 408 | 0.06 | 1 |

Cutting the eyes as a cube would make about 5,100 points where 816 are enough. No FBX nor glTF comes with the mod, so none was measured.

### 21.3 What it asks for

- **In a dense mesh the cost is the repeated points, not the cuts.** The skinned meshes keep three corners per triangle with nothing shared: 15,000 for the emoticon, when a closed mesh has about a sixth of different places. It is why SF11 shares them.
- **It leaves the skinning on the GPU while it smears** (it is used from 2,048 corners on), so a dense model pays that too. Measured in SF11: 1.2 ms for 5,000 triangles and 9.6 ms for 80,000 (section 28.2).
- **No size limit for models** (D-SF20). A dense model in Curved stays in Curved, whatever it costs. SF11 measures it to make it cheaper, not to decide for the user.
- **The hull of the outline** of a BOBJ (`OutlineBobjHull`) does a skinning of its own, so it needs the same hook, or the outline would stay behind.
- **The edges between materials.** Each material of a scene is a mesh apart that knows nothing of its neighbour. The rule by edge is what keeps them together, as long as both look at the place at rest and not at the order of the corners.

## 22. Modifiers that make new vertices

A bevel, a subdivision or a remesh make vertices that the model does not have. None is in this series, but these phases must not close the way to them. The order is the one of section 7: edit, bend of the joint, deforms. So what a deform gets may be a mesh
that no file contains.

| Rule | Phase that keeps it |
|---|---|
| A piece is measured from the faces that are going to be drawn. `GeometrySource` is given by who draws, so a bevel changes the box with no change in any effect | SF1a ✅ |
| The mesh engine takes its faces **at rest from one place**, and not from `ModelCube` or `CompiledData` in each adapter. An edit goes in that place | SF6, **only for a straight limb** (see below) |
| Nothing is found by the index of a vertex or a face in the file. A cell is known by its place in the mesh it was given, and the key of a kept mesh has the **version of the faces** in it, so changing the bevel does not show an old one | SF6 |
| Faces of 3 or 4 corners, with a normal for each corner: a rounded edge is lit by them | SF6 |
| Every value of a vertex can be **mixed from others**: place, normal, texture, colour, opacity, weights, shape keys, the bone it is picked by. The cuts already need it, and a new vertex of a bevel is a mix of the corners around it | SF6, SF11b ✅ |
| The number of vertices of a skinned mesh may differ from the one of the file, so its buffers and its ranges by bone are made for the mesh it has now | SF11b ✅ |
| The cuts are chosen on the edited mesh. The thin faces of a bevel have short edges, so the rule by edge (D-SF19) leaves them alone on that side with nothing added | SF6 |

**What is still missing for any edit** (seen while talking about section 24): `LimbTriangles` is the one place for a straight limb, but `BendMesh` reads the cubes of the model by itself, so an edited limb would be the one of the file again as soon as it bends. The shells of the outline (`OutlineShellBuilder`,
`OutlineMeshHull`), the glint, `ModelColorBounds`, `LimbBoxes` and `LimbMeshes`, which keeps the limb at rest for every form that shares the model, read them too. Nothing is wrong today, as nothing edits. It belongs to the first series that does, and no phase of this one adds another place that reads the cubes.

What stays for the series of the bevel: its maths, the faces a joint cuts, the outline (section 17.1) and how long an edited mesh is kept.

## 23. Body parts and tolerance: the scene of the tree

A scene of the author (2026-12-24): a player spins, holding a tree that is a body part, before throwing it. Simulated with the code of SF1b: a tree of 3 by 5 blocks, 2 blocks in front, a window of 2 ticks, Simple.

### 23.1 The modifier on the player

What is expected: the tree smears along its arc around the player, who is the centre and hardly moves.

| 30 degrees per tick | The axis of the player moves | The far side of the tree moves |
|---|---|---|
| Player and tree as one piece (the first D-SF22) | **1.46 blocks** | 1.60 |
| Each one by itself (D-SF23) | 0.05 | 1.63 |

That was with a `max_length` of 2 on each one. Since section 35 the tree is measured on the player, and goes further with that limit.

Simple has one direction and one length for a piece. The tree is much bigger, so it decided both, and the player was dragged along. Apart, the tree does the same as before and the player stays. A sword does not come off either: a piece only gets longer backwards, from its own
leading side, and running they both have the same direction and length. When only the arm swings it is better too: the sword smears for its own speed, and the body does not have to.

A chosen limb is another matter: the author asks for that limb, and its item and its body parts are the end of it. They go on as one piece, and *Separate bones* is the way out for something as big as a tree. In Curved each point follows its own arc, so nothing is dragged in any case.

### 23.2 The modifier on the tree

Only the tree is deformed, from its own box. **Its motion is the one that is seen:** the arc around the player, the same as in 23.1. If it counted only what the tree does by itself, a tree held still in the hands would have no smear while it flies around the player, which is what the
eye sees first. That other reading is useful for something with a movement of its own, so it is an option, *Own motion*, and not the default. The transform of the body part counts there; the bone it hangs from and everything above do not.

A modifier on the player and another on the tree add up on the tree, as two on the same form do.

### 23.3 Tolerance

`min_speed` was already one, and `speed_fade` makes it gradual. What was missing:

- **The rotation.** A speed cannot tell a big thing that turns slowly from a small one that turns fast. That tree at only 5 degrees per tick already has 98 % of its smear, as its far side goes fast. By rotation, one number works for a head and for a tree.
- **Rotation** is the one of the bone of the piece that turns the most, in degrees per tick, with the motion that counts. **Either** takes the larger of the two results.
- **The default speed is too low to leave it on:** 0.15 blocks per tick is less than walking (0.22) and sprinting (0.28), so a normal run would smear. It starts at 0.3 since SF1c, and SF4 sets it in the game.
- It changes the reading of D-SF2 and D-SF3 and not what they do: `enabled` and `envelope` are still there for the moments, but they are not the only way.

## 24. A future Voxelize modifier: how it would fit

An idea of the author for later, as the remesh in blocks of Blender. It is **not part of this series**: no phase, no code and no closed parameters.

**The idea.** The form is sampled into cubes of a chosen size. It is of the **Edit** family (section 7), next to the bevel: it gives other faces **before** the joint and the deforms, so a Smear works on the voxels with nothing added, and Build (section 18) can show them one by one.

**Two grids**, which are two different things:

| Grid | What is seen | Cost | Where it goes |
|---|---|---|---|
| **Of the limb** (the first one to do) | The voxels turn with the arm, as a model built with cubes | Once, then kept | An edit, where section 22 says |
| **Of the space** | They are always straight, and come and go as the form moves | Again for every pose | A step of its own **after** the deforms, which mixes all the limbs and forgets which bone a face is of |

**What to look at when it is time:**

- **The colour.** Each voxel takes one point of the texture that was there, so its faces have the UV of that point. No texture is made, and the texture tracks and the transitions go on working. `VoxModelLoader` does the same with its palette.
- **Open surfaces.** A layer of clothes, hair or a plane has no inside, so it is the **surface** that is sampled, and filling it is an option. The transparent texels leave no voxel.
- **How many.** With voxels of one texel a player has about 3,000 triangles, and half the size is four times as many. It needs a least size or a notice, never a change made alone (D-SF20).
- **Where it shows.** On smooth models. A model that is made of boxes already looks the same with small voxels.
- **A joint** would cut the voxels in the middle. They should bend as the rigid cubes do.
- **A voxel is not a piece.** The pieces of a limb are what the soft queue sorts and what the outline around every cube goes by, and there would be thousands. Build asks for a group of faces that moves as one, and this is one more reason for it.
- **What reads the cubes of the model by itself** (section 22) comes first.

## 25. Smear by limb: own values and a guided menu

Asked for by the author on 2026-12-24, before SF8. It makes it easy to smear some limbs, each with its own animated values, and introduces new users to the **Variables** modifier.

**What there is today.** A Smear in the Limb scope takes any bones, and each one has a keyed **weight** (0 to 1) that scales its length. The rest (`amount`, `max_length`...) is the same for all of them, and a rule can only write it for the whole modifier. An arm at 2 and another at 0.5 need two Smears.

### 25.1 Values by limb (SF8b, as it is in the code)

- `SmearVariables#LIMB` is a family with a member for each bone, as the one of the Shake: `limb.<bone>.<param>`, with the chain of the body part in front (`LimbVariableId`), and `limb.self.<param>` for the base transform. The catalog and the picker of the rules show it with nothing else to do.
- **Parameters:** `amount`, `max_length`, `lead`, `squash`, `dissolve` and `dissolve_start`. The window, the tolerance, the noise, the size of the blocks and the seed stay common.
- **With no rule it is the value of the modifier**, keyed or not and with the rules of the whole modifier, so nothing that is saved changes. A rule starts from that value, so *Multiply* also works.
- `PieceReach.Piece#limb` says which chosen limb brings a piece in, and `GeometryEffect#of` gives the effect for it: `SmearByLimb` has one for each limb whose values are not the common ones. Any other geometry modifier can do the same.
- What hangs from a chosen limb goes with it (D-SF22), also a limb that was chosen inside of it: there the values of the outer one count. With *Separate bones* each one has its own. In the Form scope there is no chosen limb, and they do not count.
- A value out of its range is taken to it, whether it comes from a rule or not.
- **Tried outside the game with real rules:** a Smear with two limbs and a rule for each gives the same matrices as two Smears.
- **The picker of the rules only lists the bones of the form**, and not the ones of its body parts, as for the Shake. The rule works if its target is written with the chain, and the menu of SF8c will write it.

### 25.2 The menu *Smear by limb* (SF8c, as it is in the code)

**Where.** Next to *Add* in the menu of the timeline (films and animation states), in the menu of the list of the form editor, and a button at the top of the panel of a Smear to change that one. In the list, a Smear under the cursor also has the entry to change it.

**What it asks for** (`UISmearLimbsOverlayPanel`):

1. **The bones**, in the same tree of the Limb scope, with the ones of the body parts.
2. **What to animate:** *Amount* is marked; the other values of 25.1 are there to add.
3. **The same variable for all the added bones**, or one for each (default).
4. **Separate bones**, with a notice when a marked bone hangs from another marked one and would go along with it.

**What it makes,** in one undo step:

| Piece | Content |
|---|---|
| A **Smear Frames** | Simple, Limb scope, the marked bones |
| A **Variables**, right under it | One variable for each bone and value, with a name that can be read (`right_arm_amount`, `part7_blade_amount` in a body part) |
| Its **rules** | One for each: `limb.right_arm.amount` *Set* to `var.right_arm_amount` |

- **Nothing changes on screen until a variable is keyed.** Each one starts with the value of the Smear, and **with its keys** when it has them: a constant would have frozen what was already animated.
- **When it ends** the form editor picks the Variables modifier, and the timeline opens its tracks, as there is no key to pick there. A message says what to do next.
- **To change one that is there** it reads the pair back (`LimbRule`): the bones from the Smear, stored or keyed, and the values from the rules with the shape it makes. The ones that have a variable keep it with its keys.
- **A rule the author wrote or changed is left alone**, and the menu makes no other for the same bone and value.
- **Taking a bone or a value out** removes its rules and the variables nothing reads any more. If one of those has keys, it asks first. A variable that another rule reads stays.
- **It goes on using the same Variables modifier** when all its bones or values are changed for others, and takes it out when nothing is left in it. Until the review of 2026-12-24 it left it empty and made another one.
- **There is no hidden state.** The two modifiers do not know they came from a menu, so they can be edited, copied and saved as a preset like any others.

**Classes.** `LimbRule` and `LimbRulesEdit` (domain) do all of it and know nothing of the Smear, so Motion Lines can have the same menu in ML2. `MotionLimbsMenu` (`SmearLimbsMenu` until ML2b) is the flow, and `ModifierStackEditor` lets an inspector change more than one modifier.

**Limits:**

- In the form editor there are no keys at hand, so it does not ask about the ones a film has for a variable that is taken out. Undo brings them back.
- A Smear whose **scope is keyed** in the film goes on with those keys: the menu writes the stored scope.
- A variable starts as the Smear is, without what a rule of the author does to the whole modifier.

**Since SF14** it is an icon in the header of the Smear and nothing else: the button and the entries of the two menus are gone, so it always works on a Smear that is there (section 47.1).

**Why there.** After SF8, so the dissolve is among the values from the start; before SF9, because it helps what can be used today and does not depend on the other forms. SF8b goes first: without it the menu would have to make one Smear for each bone.

## 26. SF9 ✅: mobs, items, blocks, structures and labels, as it is in the code

### 26.1 How each one is drawn

| Form | How |
|---|---|
| Item, single block, label | `FormRenderer` puts a `GeometryStream` in the provider while the form is drawn, and each quad is cut and moved as it is written |
| Mob | The same by bone: `MobShape` says what is done now, and the consumer asks it for each quad (`QuadRoute`). An item in the hand has sides of its own, and what is no part of a bone goes with the whole mob |
| Structure, repeated block | `BakedFaces` gives all the faces to the engine as one mesh (`GeometryQuadMesh`) and gets back buffers of the same kind, so whoever draws them does not change |

- **A form says how many faces it has** (`FormRenderer#faceCount`). 0 is a form whose points cannot be moved here, and one over the limit goes as in Simple. The panel tells the two apart.
- **The queues take it with them.** `SoftFlatDraw` keeps the stream of the draw, and sorts by where the form is seen. No form has to remember.
- **A translucent mob** is sorted by where its faces end up.

### 26.2 Measured (outside the game)

| Case | One by one | At once |
|---|---|---|
| 12,288 faces, Curved | 19 ms | 3 to 8 ms |
| 26,400 faces, Curved | about 40 ms | 9 to 13 ms |
| 12,288 faces, dissolved in texels | 1,200 ms | 6 to 9 ms, with bigger pixels (D-SF34) |

A mob of 24 parts takes about 0.4 ms. The faces of a structure are found once, the first time it smears: 10 to 70 ms.

### 26.3 Outlines

- **Geometry:** the shells of a mob, a block, an item with volume and a structure follow the curve and lose the same pixels as the form. So does the silhouette that hides what is behind.
- **Visual, around every cube:** the cubes are found in the faces before they were cut (`CutQuads`), or there would be lines in each piece.
- **The outline of a flat item, a flat cube or a text** is made from its image. It follows the curve since SF10.

### 26.4 Limits

- **Lines** (the string of a fishing rod held by a mob) are not made of faces and are not curved.
- **The masks and gradients of the colour effects** are measured where a point ends up, so on a curved form they can slide a little.

## 27. SF10 ✅: flat forms, extruded and fluid, as it is in the code

### 27.1 One grid for everything that is drawn on a plane

`GeometrySheet` says where each place of a plane is now. Whatever is drawn there gives it flat quads and gets them back cut and moved: the image, its glint, the sheet and the walls of its outline, the mask of the Visual outline.
All of them are cut along the same lines, so they cannot come apart.

| Form | How |
|---|---|
| Billboard, image, video, framebuffer | `TexturedQuadPass` makes one `FlatMesh` for the draw, with the curve of the billboard. `CurvedQuadBuilder` is gone, as the grid makes the same strips |
| Extruded | Its buffer goes to the engine (`DeformedVaos`), and its outline to the grid in the middle of it |
| Fluid | It is a grid already, so its points are the ones of the sheet. Its relief is shaded as it was before the smear |
| Label, flat item, flat cube of a mob | The form went through the engine in SF9. Now its outline goes through the grid too |

- **Without a curve or a smear nothing is cut**: the vertices are the same ones as before, number by number.
- **How much it is cut** is what the deforms ask for of each block of length, as in the engine, and at least the segments of the curve.
- **The blocks of the dissolve** are the ones the engine makes for the same face, so a flat cube and its outline lose the same. The ones of a text are counted by blocks of length, as each letter has its own.
- **Something thin** (up to a texel and a half: a flat cube, a sword, an extruded image) **loses the same blocks on both sides**. With a pattern for each side, one hole was over another only by chance, and less than half of them could be seen through.
- **The sheet of an outline is only the ring around the image** once it is not flat any more. A letter and a flat cube also have it behind them when nothing moves them, and in a swing it came out through them.
- **A framebuffer form** smears its image; what is in it stays as it is.

### 27.2 The width of the outline

A stretched image stretches whatever is on it. So the silhouette grows less on the image the more it is stretched, each side by itself, and ends as wide as it was asked for. It goes in steps of an eighth of an octave, as the silhouette is
found again for each width, only when the step changes and only with *Walls in flat parts* or for an item. `OutlineMobContour` works by runs of texels and keeps the ones of each image, so it takes 0.7 ms for an image of 512 and 2 ms for one of 1024 (18 ms cell by cell, which was seen as a jerk).

### 27.3 Measured (outside the game)

The grid of an image takes 0.05 ms, and the one of a fluid of 80 by 80 cells up to 6 ms. The ring around an image keeps its width within 4 %.

### 27.4 Limits

- **Where the smear stretches one end much more than the other**, the outline around a hole inside the image is as wide as on average. The one around the edge of the image is always right.
- **The masks and gradients of the colour effects, and the glint in Form mapping of a flat form**, are measured where a point ends up, as in SF9.

### 27.5 Review of SF10 (2026-12-24)

Found by reading it again and reproduced outside the game: the sheet that came out through the letters and the flat cubes in a swing, a text that did not dissolve as its outline (12 to 23 % of its pixels, now under 1 %), and the
two patterns of something thin. Two more were bounded: the texture of the silhouette of an image that is stretched dozens of times, which could be too big for the graphics card, and the shapes of a text that were kept without end.

## 28. SF11 ✅: skinned models, as it is in the code

### 28.1 How

- **`SkinnedMesh`** (domain) takes the vertices once the bones posed them. A vertex goes as far with each of its bones as that bone would move it, so a joint stays closed. The ones that are at one place are moved once, and each normal turns
  as the triangles around it do.
- **One hook**, in `BOBJModelVAO#updateMesh`, after the hinges of the simple emoticons. The armor of an emoticon and the meshes of a scene are the same class, so they need nothing of their own. `BOBJBone.deform` says what is done, next to
  `shape`, and goes to the queues with the pose. The skinning is on the CPU while it smears.
- **The outline** (`OutlineBobjHull`) does the same with its own normals, before it is pushed out, so it is as wide as without the smear.
- **The dissolve** leaves out whole faces: a triangle, or two that make a parallelogram. They lose their area and the number of vertices is the same. The tangents are worked out before. The pattern goes by the place of the face in the file, in
  blocks whatever the file is measured in (`BOBJMeshPart#units`, section 31), so it does not slide while a joint bends.

### 28.2 Measured (outside the game, with the emoticons of the mod)

| Mesh | Curved | The skinning alone |
|---|---|---|
| Steve, 5,016 triangles | 1.2 ms | 0.2 ms |
| Its chestplate, 1,600 | 0.35 ms | 0.06 ms |
| Simple Steve, 224 | 0.07 ms | 0.01 ms |
| 80,256 triangles | 9.6 ms, with the dissolve | |

How the vertices are joined is found once, the first time it smears: 4 ms for Steve and 116 ms for the biggest one.

### 28.3 Limits

- **Nothing was cut** until SF11b (section 29).
- **The outline of a scene model** (FBX, glTF) with several meshes went around the first one. **Fixed** apart: [outline-geometry-scene-meshes-blueprint.md](outline-geometry-scene-meshes-blueprint.md).

## 29. SF11b ✅: the cuts of the skinned models, as it is in the code

### 29.1 How

- **`SkinnedCutter`** (domain) cuts the big faces with the same grids as the cubes (`MeshTopology`, `CutMesh`). An edge up to 1.25 texels is never cut, so a face with only small ones stays as it is in the file and nothing opens next to it. A
  dense mesh is hardly cut at all.
- **`SkinnedCut`** is the result: each vertex is a mix of vertices of the file, and whatever a vertex has is mixed alike (place, texture, opacity, bones, the pattern of the glint). It says nothing of the pose. The last four are kept.
- **A block of the dissolve** is a texel now, and not a face. The bone it goes with is the one that pulls its middle the most.
- **`BOBJMeshBuffers`** has what a mesh has in the graphics card. There is one for the file, which nobody touches while the mesh smears, and another for the cut mesh, made the first time. The cut is only uploaded again when it changes.
- **The ranges by bone** are the ones of the file, where each triangle is now (`BoneTextureRanges#cut`): textures, culling, PBR and opacity by limb are the ones they were.
- **The outline** has a hull for each cut (`OutlineBobjShells`), the last three. What is lit as one face goes by the normals of the file in both, or the hull, whose normals are smooth, would be cut in another way and its holes would be elsewhere.
- **Several materials.** The more faces there are the fewer parts they are cut into, so that is worked out with all the meshes of the scene together: an edge between two of them is cut alike on both sides.

### 29.2 Measured (outside the game)

A simple Steve that moves its arms and legs, 180 frames:

| | Triangles | In each frame | When the cut changes | Its outline then |
|---|---|---|---|---|
| Curved | 224 → 350 | 0.2 ms | 1 ms, in 6 of 10 frames | 1.2 ms more |
| Curved and *Dissolve* | 224 → 5,800 | 1.8 ms | It does not change | 11 ms, once |
| Its armor, both | 72 → 3,900 | 1.2 ms | It does not change | 4 ms, once |

A model of 500 to 3,000 **big** faces (scenery, more than a character) takes about 20 ms each time its cut changes, and as much again for its outline. With small faces nothing is cut, so a dense character does not pay this.

### 29.3 Limits

- **The normal emoticons** have faces of about a texel that are not on the grid of the texels, so their armor and their skin lose the same texels in 3 of 4 places. In the simple ones it is more than 9 of 10.
- **The outline of a scene model** went around its first mesh only. **Fixed** apart: [outline-geometry-scene-meshes-blueprint.md](outline-geometry-scene-meshes-blueprint.md), with the hulls of the cuts joined.
- **A scene that mixes units** was cut with the unit of the first bone that is deformed. **Fixed** in the review of 2026-12-25 (section 31).

## 30. SF12 ✅: review of the limits, guides and checklist

### 30.1 Every limit, looked at again in the code

| Limit | Now |
|---|---|
| A form with no body and with body parts said that it was stretched as in Simple | **Fixed.** It is not stretched: only its body parts are, and there is no notice |
| Skinned models: a bone that pulls some points without being the main one of any (the twist of a forearm) took part with the matrix of Simple and not with the curve | **Fixed** (`SkinnedGeometrySource#bodyOf`). Found with the example of the guide: 37 vertices of Steve were up to 0.025 blocks off, now under 0.0001. In a rig with twist bones it would have been a pinch |
| "Only the cubic model can move its points", "the path is cut at 180 degrees" and others | They were out of date, and are corrected in their sections |
| A body part on a curved limb is stretched straight | **Fixed** in SF12b (section 30.3) |
| The outline (Geometry) of an FBX or glTF of several meshes went around the first one, and the box of its gradients was the one of that mesh | **Fixed**, apart: [outline-geometry-scene-meshes-blueprint.md](outline-geometry-scene-meshes-blueprint.md) |
| Colour masks slide a little on a curved form | It stays, and it is so on **every** form, cubic models too: the shader measures them where a point is drawn (`bbsColorViewPosition`). The place at rest would have to go with each vertex through all the programs. The gradient of an outline on a cubic model is measured at rest and does not slide |
| The mushrooms of a mooshroom, the block of an enderman, the line of a fishing rod | They stay. The game draws them with no bone, or with no faces |
| Physics after a jump, collision with the ground, the first person arm | They stay, as decided |

### 30.2 The guides

- [how-to-modifier-smear-frames.md](how-to-modifier-smear-frames.md), for who uses it.
- [how-to-geometry-modifier.md](how-to-geometry-modifier.md), for who writes another one. **Its example is a twist, and it is the test of the design** (section 7): three small classes from outside the mod. The very code of the guide was compiled and run through the limb mesh, the vertex stream, the flat grid and
  the skinned mesh, 200 random boxes and two emoticons turned up to 500 degrees. No gap, and each point within 0.0001 blocks of where the maths says; a flat form, which is a grid, within 0.06 while it turns 200 degrees.

### 30.3 SF12b ✅: a body part follows the curve of its limb

Until now the limb gave it the matrix that was the most alike, in front of the one that places it. Next to an arm that bends, a sword that was a body part went straight and its grip came out of the hand. It did not dissolve with the limb either.

- **`CarriedDeform`** (domain) is a deform like any other: it takes the points of the body part to the root of the form the limb is of, runs the ones of the limb there, and brings them back. Its cuts, its blocks and its key go through the same matrix.
- **`GeometryAbove#along`** takes it down, and `GeometryChains` puts it at the end of the chain of every bone of the body part, of the form itself and of what hangs from it. So the four adapters, both outlines, the armor of the body part and its own body parts needed nothing.
- **When a matrix is all there is to do** (Simple with no dissolve) it goes in front, as before.
- **What follows a place** (physics, ropes, particles, trails) sees nothing new: with no matrix in the stack there is nothing to take out of it.
- **`FormGeometry#hold`** says from where a form without bones left the stack: one that turned to the camera leaves it turned for its body parts.
- A framebuffer goes on giving nothing to its body parts, as they are in its image.

**Checked outside the game:** 400 random body parts, in Curved and in Simple with a dissolve, against the same faces given to the limb as a held item: mesh, vertex stream, flat grid, skinned mesh and a body part of the body part, all within 0.0001 blocks, with the same cuts and the same blocks left out. A box takes 11 to 14
microseconds, as a held item. The real `renderBodyPart` was run in 60 random places, half of them under a form that faces the camera.

## 31. Review of SF12b and of the units (2026-12-25)

SF12b was read again and nothing was found wrong in it. The checks have three cases more: the shells of an outline around a body part, a flat body part that only dissolves, and one with a curve of its own besides the one of its limb.

**The unit of a file was wrong in three places**, all of them in models that are not in blocks (an FBX in centimetres). Each one was seen outside of the game before it was touched:

| What | Before | Now |
|---|---|---|
| Two equal tubes, one in centimetres and one in metres | The second one was left with 12 triangles and seen straight | 68 in both, in the same place |
| Something thin that dissolves, in centimetres | Each side lost other pixels (54 of 79 alike) | The same ones (80 of 80) |
| What is worn over a limb in centimetres | Half a block measured 50, so it was cut as much as it can be | Half a block |

- **Why:** the unit was guessed from the first bone that was deformed, as it was posed in that moment, and the box of a limb was in the units of the file.
- **Now each mesh says its own**, with no pose (`BOBJMeshPart#units`), and the boxes and the edges are in blocks (`SkinnedGeometrySource`, `SkinnedMesh`). Two meshes are compared where they are drawn with no pose, so an edge between two materials is cut alike.
- **A node with a very small scale** can be a file in millimetres, or something that is hidden until an animation shows it. It is the second one when what it pulls is smaller than a texel (`BOBJMeshPart#sized`).
- **A limb that grows with its pose** is cut as one that is that big, the same as in a cubic model (576 triangles in both at three times the size), and its pattern does not slide. It went by powers of two.
- Emoticons and BOBJ models are in blocks, and give the same as before.

## 32. The crash with an emoticon (2026-12-25)

Found in the game: Smear Frames on a simple emoticon, with the whole form as its scope, stopped the game with `Pose stack not empty`.

- **Cause.** When the form is one piece, what goes with none of its bones is asked for too (`PieceReach#FORM`). `SkinnedGeometrySource` looked for a bone with that empty name and failed. It was so since SF5 in every skinned model (emoticons, BOBJ, FBX and glTF), and not with chosen limbs.
- **Why the game stopped.** The error of a form is caught (`FormUtilsClient#render`), but what the form had pushed was left in the stack, and nothing was written in the log. Now `FormRenderingContext#keep` puts the stacks back, and the error is written once for each place. The form that fails is not drawn, and the game goes on.
- **The other forms** were asked in every scope, alone and as a body part: cubic models, mobs with bones and without them, and the forms without bones. None fails.
- **Why the checks did not see it.** They made the chains of a skinned model with a source of their own. Now there is one with the real models of the emoticons, their armor and their outline.

## 33. SF13 ✅: the entry time

Asked for after the first tests in the game: a smear was whole in the first frame of a motion, and a limb that goes very fast could be seen behind the place it came from.

**Measured before** (Simple, a dash that starts at 1 block a tick, window 2, no maximum length): with an `amount` of 1 its end is where the dash started; with 2 it is up to 2 blocks behind it, and with 4 up to 6. In Curved, a punch at 40 degrees a tick went 81 degrees behind with an `amount` of 2.

| Decision | Why |
|---|---|
| One value for the whole form, and a clock for each limb | With one clock, a body that is moving already would have spent the entry, and its punch would come in at once |
| It counts since the limb started to move, or since the modifier was switched on when that is later | In a modifier that is always on, only the first one says anything |
| A change of direction, or a stop of up to a tick, does not start it again; a rest of 3 ticks does, and in between it is in part | An arm that comes and goes would have no smear |
| It never goes behind where that motion started, also after the entry is over | A short entry with a big `amount` would still go behind it |
| 0 is exactly as before, and looks no further back | |

**In the code.** `MotionEntry` has the two times, and says how far back to look. `MotionSpells` reads from the way since when a limb moves and how far it came: nothing is counted, so a frame is the same when it is played, dragged or exported. `SmearStart` gives that to each pull. Motion Lines can use the first two.

- **The moments of the past** are the ones of the window, as always, and others further apart behind it (`GeometryEffect#motionDetail`): one long window would have left the curve with fewer moments.
- **Each spell of motion brings its own part**, by how far it went in the window, so an old smear does not vanish when the limb starts again.
- **The switch** is found with the keys of `enabled` and of the envelope. A weight of the scope that is keyed is gradual by itself.
- **By hand** there is no motion: only the switch counts.

**Limits.**

- With an entry, a smear is never longer than what the limb came in the window plus the entry time, or plus 10 ticks when that is more. It only shows with a very big `amount`.
- Two motions that are added up (a dash and the punch of the arm chosen in it) are one for the limb that was chosen: if the dash is over the minimum speed, the entry counts since the dash.

**Checked outside of the game:** 473 cases of dashes, punches, swings, slow starts, stops of all lengths and a late switch, in both modes: nothing goes behind the start, nothing jumps, and once it is in it is the same as without an entry. The four emoticons with it too.

## 34. A tree that spins fast (2026-12-25)

Found in the game: a player who spins at 320 degrees a tick (8 turns in 9 ticks) with a tree of 5 by 6 by 5 blocks as a body part, in Curved. The tree hardly bent, and lost its shade. Simulated with the numbers of that film.

### 34.1 What kept it from bending

| Cause | Seen | Now |
|---|---|---|
| `max_length` was 2 by default. The far side of a tree goes 2 blocks in 16 degrees | The same 18 degrees at 10 and at 320 degrees a tick | 0 by default: up to half a turn. A film keeps the value it was saved with |
| Over 90 degrees between two moments of the way (360 a tick, or 240 with a long window) the turn was taken for a bounce, and the smear began there | Half as long at 400 a tick | A step that looks where the turn of the piece takes the one before it is not a change of direction (`PieceMotion#spins`) |
| Between two drawn frames with more than half a turn the short way around is the other way | At 30 frames in a second, backwards | With more than 60 degrees between two frames the past is worked out from the film, as when it is dragged (`MotionRecord#tells`) |

- **With no limit, an `amount` over 1 was all there in the first frame.** What kept it from that (`steady`) was measured on the limit and not on the amount. Now it grows as the window fills, with a limit or without it.
- **Limits.** Half a turn is still the most there is. In a live form the past cannot be worked out, so at few frames in a second it can go the wrong way. With a window over 4 ticks, the moments are further apart and it fails over about 480 degrees a tick.

### 34.2 The shade of the structures

It was not of the smear. Since 2026-12-09 the colors of a structure carry no shade of the faces, as the layers of the entities give it. Only the fast way (the buffer of the GPU) had been changed to those layers. The other one kept the ones of the terrain, which do not shade: with a geometry modifier, with a clip,
with less than 100 % of opacity, and in the pictures of the interface.

- **`BakedStructure#getEntityLayer`** gives the layer in every way there is.
- **A soft structure without a pack** goes with the program of BBS, as the ones of the entities leave out what is under 10 % of opacity and it would vanish at once. Its normal matrix is set first: the last model that was drawn leaves its own there. The blocks and items with *no shading opacity* did not do it either.

### 34.3 The color modifiers on something that bends

- **Tint, paint, grade, glow, alpha and glint with no mask** are right: they go through the same moved faces, and with the layers of the entities already.
- **A mask or a gradient measured on the form is not.** The programs place it where a point is drawn. On an arm that bends a little it slides a little. On a tree that bends half a turn, the far side is on the other side of the player, and so out of the box of the mask.
- **To do, if it is wanted:** give each vertex its place at rest. In the programs of BBS it fits in the overlay coordinates, which a structure does not use, with 10 or 11 bits for each axis. The packs need their own patch (`ColorMaskShaderTransformer`), and the models their own attribute. It is a phase of its own.

## 35. The maximum length of a body part (2026-12-25)

Found in the game with the film of section 34, which was saved with a `max_length` of 2: the player went on bending, and the tree in front of him stopped at an `amount` of 0.04. Its far side goes about 50 blocks in the window, and 2 of 50 is that.

| 240 degrees a tick, limit of 2 | `amount` 0.04 | 0.1 | 1 |
|---|---|---|---|
| The player | 19 degrees | 48 | 180 |
| The tree, before | 19 | 19 | 19 |
| The tree, now | 21 | 53 | 192 |

**The maximum length of a body part is measured on the form it hangs from, plus what the body part moves by itself** (`GeometryCarrier`). Both are then the same part of the turn. A form gives itself to its body parts with what it says about them (`GeometryAbove#carrier`), and one hung from another counts from the first one.

- **A dash is as it was**, as both go as far. So is something that spins by itself in the hands of who stands still: only its own motion counts there.
- **A form of the actor** has the limit as it is written, however big it is.
- **A limb that was chosen** and what hangs from it are one piece, as before, and the limit is for the one that goes the furthest.
- **What is needed:** that the form above has a geometry modifier too. A Smear Frames of the body part alone has its own limit.

**Checked outside of the game** with 2,784 cases: a structure, a block, a sheet, a sword, a text and a speck, in both modes, hung from a form and from another body part, with random turns, limits and amounts. It does not look at the kind of form, so it is the same for all of them.

## 36. The cost of thin strands (2026-12-25)

Found in the game with the film of sections 34 and 35: with *Irregularity* at 1 and *Strand width* at 0.25, big spikes. It looked like the tree, and most of it was the player who carries it. `steve_bends_3d` has 1,634 cubes, 9,804 faces, and each edge was cut into parts of a quarter of a texel.

| Each frame, once the code is warm | Before | Now |
|---|---|---|
| `steve_bends_3d`, no irregularity | about 11 ms, 201,288 vertices | about 7 ms, the same |
| `steve_bends_3d`, strands of 0.25 | about 390 ms, 3,893,760 vertices | about 7 ms, 201,288 |
| The first of them | 915 ms | 6 ms |
| The tree, strands of 0.25 | about 5.5 ms | about 3.6 ms |
| A mob of 110 cubes, strands of 0.25 | 39 ms | 13 ms |

(Taken with the game open on the same computer, so they are good to compare and not to quote. The upload to the GPU is in the ones of the player.) The former one also ran out of 2 GB of memory in the probe, as eight shapes are kept of each limb.

### 36.1 The narrowest strand a form can show

- **`GeometryGrain`** says how small something stuck to the surface can be: from 1/256 of a block it is doubled until the faces are cut into 262,144 cells at most (49,152 until section 37). It goes by the faces at rest and by the whole form, so it is the same in every frame, for each limb, for its outline and for what it wears.
- **Who draws a form gives it** (`GeometrySource#grain`): the cubic models and the mobs. The others have a limit of their own already: structures and forms that are one thing cut in fewer parts when they have many faces, and skinned models have the one of section 29.
- **`GeometryChains` gives it to the deforms** (`GeometryDeform#grained`) where they meet the faces of a form. What a limb does to its body parts is passed on as it was asked, and each one has its own.
- **The strands get wider, and the cut follows.** The first try only cut in fewer parts. The outline of a limb would have shown strands the limb did not have.

**What looks different:** only a form with too many faces for the strands that are asked for. In `steve_bends_3d` they were 1 texel wide at least, until section 37. The normal player, the tree and a mob of 20 cubes have the ones they had.

### 36.2 Less to do in each frame

- **A limb that is cut as in the last frame** only writes where its vertices are and how they are lit (`CutRest#write`). The UVs are not sent to the GPU again.
- **A structure that is cut as in the last frame** keeps the color, the light and the UV of each vertex (`BakedFaces`), which was 42 % of its time.
- **An edge that measures 2.0000001 strands** was cut into 4 parts and not into 2. Now a tenth of a strand is let go.

**Checked outside of the game:** the vertices of the tree (6 settings, 90 frames each) and of both players are the same to the last bit as with the former code, but for `steve_bends_3d` with strands of 0.25, and the buffers of the GPU have what they should. All the probes of the engine pass.

**Limits.** A limb whose joint bends in each frame has new faces each time, so it does not gain from 36.2. The setting to choose the most cells is in section 38.

## 37. Strands of 0.25 again on the 3D players (2026-12-25)

With the limit of section 36 a 3D player had strands of 1 texel, and next to a normal one it could be seen from near. Asked whether that is as far as it goes. **It is not: nearly all of the work was for faces nobody sees.**

`steve_bends_3d` has a cube for each texel of the outer layer of the skin, and most of a skin is transparent there. With strands of 0.25 it asked for 643,648 cells:

| Skin | In transparent texels | That can be seen |
|---|---|---|
| The one of the model | 622,272 (97 %) | 21,376 |
| The one of the user | 553,152 (86 %) | 90,496 |

- **The faces whose texels are all transparent are not worked out** (`SeenFaces`, in `LimbMeshes`). Every program multiplies the opacity of the texel, so they were never drawn.
- **What a limb is drawn with goes with its shape** (`GroupShape#skin`), worked out before the draw by the same rules (`LimbSkins`): the texture of the form, the one the pose gives a bone, and the one of its material. When a pass could use one or another, a face counts as seen if any of them shows it.
- **A transition or some layers** give the images they are made from, so nothing changes from one step to the next (`TextureOpacities`). An animated texture gives what shows in any of its frames.
- **When it cannot be told** (a file that is not there, a smooth texture) all the faces count, as before.
- **A cell can be a fifth bigger than a strand.** The texels of the outer layer measure 1.1, and as the parts are a power of 2 they were cut into 8 and not into 4.

| Each frame, once the code is warm | Section 36 | Now |
|---|---|---|
| The skin of the user, no irregularity | 7 ms, 201,288 vertices | about 3 ms, 31,224 |
| The same, strands of 0.25 | 7 ms, with 1 texel | about 9 ms, with 0.25 |
| The outer layer half full | 7 ms, with 1 texel | about 30 ms, with 0.25 |
| The outer layer all full | 7 ms, with 1 texel | about 57 ms, with 0.25 |
| A mob of 110 cubes | 13 ms, with wider strands | about 39 ms, with 0.25 |

**The width the user asks for is the one they get** (asked for by the user, who takes the cost). At first the limit was 65,536 cells, and a full outer layer had strands of 0.5. Now it is 262,144: every 3D player of the mod has 0.25 with any skin, and it only stops something much bigger.

**Tried and left out: the faces between two opaque texels.** In the skin of the user they were almost half of what is left. At rest nobody can see them, but irregular strands fold the surface and some show: up to 3.5 % of the pixels. A translucent form shows them as well.

**Checked outside of the game:** pictures of three 3D players with four skins, from three sides, with and without strands and dissolve, and with every limb bent by its joint, against the ones with all the faces: 2 pixels of difference at most. The only one that changes is `alex_bends_3d` with Dissolve: her arms are 3 texels wide and the transparent layer had 4, so now the blocks fit the ones that are seen. 9,167 checks of textures: animated, transitions in each mode, layers, a file that is edited.

**Limits.** The last eight shapes of a limb are kept, so a full outer layer at 0.25 takes some hundreds of MB while it moves. While more than eight 3D players with different skins smear at once, their faces are found again in each frame.

## 38. The setting for the detail (2026-12-25)

Asked for by the user, to keep the detail of big forms when a video is rendered, or to gain frames in a heavy scene: *Curved shapes: detail* (`geometry_detail`), from 0.125 to 8, 1 by default.

**It multiplies, as each kind of form has a limit of its own** (`GeometryDetail`):

| Kind | Cells with 1 |
|---|---|
| Cubic models and mobs, for the strands | 262,144 |
| Structures, blocks, forms that are one thing and skinned models | 32,768 |
| Flat images and texts | 16,384 |

- **It changes at once**: it is in the key of every deform (`BoneDeform`), and the meshes that keep their limit make it again.
- **The other setting stays apart.** *Curved shapes: vertices of a form* says which structures are too big to be curved at all.
- **What does not change:** an edge has 16 parts at the most, so a form that has them already looks the same with more.

## 39. Body parts stuck to the surface (2026-12-25)

Asked for by the user: a framebuffer form over the eyes of a player has to go on being over them. *Stick body parts* (`stick_body_parts`), stored and not keyed. It was off by default, and is on since section 40, which also changes how it is done.

**What kept them apart.** In the Limb scope a body part already goes through the curve of its limb, but its strands, its holes and what keeps the volume were measured on itself. In the Form scope it is a piece of its own, with its own leading and trailing side.

**With it on:**

- **Every scope takes the body parts along** (`GeometryEffect#sticksBodyParts`), also the Form one and *Separate bones*. In those two they do not count for the shape of the form, so a tree does not change the player. What they do by themselves does not count.
- **Everything is measured on the limb** (`BoneDeform#limb`, given by `CarriedDeform`): the strands, on the box of its faces and not a little in front of them; the holes; and the volume. `GeometrySource#skin` gives that box, turned back in the skinned models.
- **What is stuck is cut 16 times finer than the strands, and the limb twice** (not under half a texel). The edges of both are at different places, and between them one goes through the other. `GeometryGrain` still limits both.

**How much of an image 5 by 2 texels over the face is hidden by it**, at 0.08 texels from it, drawn from four sides and compared with one painted on the skin:

| Curved | Limb scope, a spin | Form scope, a dash | Form scope, a spin |
|---|---|---|---|
| No irregularity | 100 % → 1 % | 81 % → 1 % | 100 % → 1 % |
| Strands of 4 | 76 % → 3 % | 92 % → 2 % | 55 % → 3 % |
| Strands of 2 | 72 % → 7 % | 74 % → 3 % | 76 % → 7 % |
| Strands of 1 | 64 % → 5 % | 73 % → 5 % | 60 % → 5 % |
| Strands of 0.5 | 62 % → 12 % | 63 % → 17 % | 69 % → 12 % |
| Strands of 0.25 | 69 % → 33 % | 64 % → 33 % | 70 % → 33 % |

**Limits.**

- **Strands under 1 texel**: an edge has 16 parts, so the face itself does not show them, and nothing can follow what it shows instead.
- **A very fast dash and a spin at once** hide up to half of the image with wide strands.
- **The holes of *Dissolve*** are the ones of the skin but for their edges, as the blocks of an image do not start where the ones of the skin do.
- **The box of the limb is taken as its surface.** On something that stands out of it (the nose of a villager) the pattern is the one of the box.
- **Something big that hangs far away** is stretched as the limb it hangs from. The switch is of the modifier, so it is for all of its body parts.

**Checked outside of the game** with the numbers above, and with the option off everything is as it was. On skinned models only the way back to the rest was worked out, not measured.

## 40. Over the real faces, and on by default (2026-12-25)

Asked for by the user after section 39: strands under 1 texel too, and the option on, as that is what anybody expects.

**Why thin strands failed.** A face has 16 points along each edge at the most and is flat between them. With strands of 0.25 it shows something else than its pattern, so working out the same pattern in more points of the image is what took it apart.

**Now what is stuck follows the triangles that are drawn** (`GeometrySurface`): each of its points goes with the point of the face it is over, and stays as far from it, turned as the limb is there. The limb is not cut finer for it any more, so the option costs nothing in a form with nothing stuck. A flat form is cut into up to 64 parts in a block over a surface, and not 16.

| Hidden by the face, at 0.08 texels | Limb scope, a spin | Form scope, a dash |
|---|---|---|
| Strands of 2 | 72 % → 5 % | 74 % → 2 % |
| Strands of 1 | 64 % → 4 % | 73 % → 1 % |
| Strands of 0.5 | 62 % → 6 % | 63 % → 3 % |
| Strands of 0.25 | 69 % → 11 % | 64 % → 3 % |

**Who has it.** The cubic models, as their mesh is made before the body parts are drawn (`GeometrySource#surface`). It is taken before any of them, as one with the same model would pose it in another way. Mobs and skinned models have it since section 41. Forms without bones go on with the maths of section 39, but for the finer cut of the limb: there, strands of 1 or less do not match.

**What is stuck and what is not.** With the option on for everybody, a tree in the hands of a player cannot be taken for a badge. A body part is stuck when all of it is inside of the box of the faces it hangs from, made twice as big (`FormGeometry#isOver`), or flat and along one of its sides (section 46). The rest goes as it did before section 39. `GeometryChains` has what is done to both.

**A film saved before the option** has it on too: its small body parts change a little, and its big ones do not.

**Cost.** In a head of 6 faces, under 1 ms for an image with 4,096 cells. In a limb with 384 faces 5.5 ms, and 25 ms with 2,400.

**Checked outside of the game:** 39,225 checks of the surface, with limbs of 6, 384 and 2,400 faces; 29 of what is stuck and what is not (eyes, glasses, a hat, a tree, a sword, something far); and all the probes of the engine.

**Found in a review right after:**

- **Holes of *Dissolve*.** Over a hole a point went to any corner of the face, and the image had spikes (cells 65 to 480 times longer, and not 3 to 29). What is stuck now follows the face as if nothing was left out (`DeformedMesh#whole`), and its own blocks make its holes. With holes it is as smooth as without them.
- **Faces that are not rectangles**, as the ones of a mesh head, were looked for by the rectangle around them, and the image jumped from one to another. Now by their outline. In a ball of triangles, with strands of 0.5 and a dash, the longest cell goes from 67 times to 15; it is 13 with the maths alone.
- **A structure was not loaded when it was measured for the first time**, so a big one was stuck in its first frame.
- **What hangs from something stuck** is cut as fine as it, and the faces are only prepared when something has changed.

## 41. The real faces of mobs and skinned models, and a dash with a spin (2026-12-25)

Asked for by the user: the two limits that section 40 left.

**Skinned models.** `BOBJModelVAO` keeps what the modifiers left (`SkinnedMesh.Shape`, with `posed`, where the vertices were before), and `SkinnedMesh#facesOf` takes out the triangles that go with a bone the most. It is only used when the mesh still has the pose and the deforms of the armature: a draw that waits in a queue has not made it yet, and then the maths of section 39 are used.

**Mobs.** What the game writes is cut quad by quad, and each `GeometryStream` still has it after the draw (`GeometryQuads.Run#faces`). `MobShape#surface` puts together all the parts, as a body part of a mob hangs from the whole of it. A translucent mob that waits in a queue uses the maths too.

**The pattern is read once.** A point of an image and the one of the skin under it took the strands from two places, 0.08 texels apart. In front of the box of the limb both were taken to its side, but the skin under a hat is inside of that box. With thin strands they moved apart. Now both have the place of the skin (`CarriedDeform#follow`). It was wrong in the cubic models too.

**A dash and a spin at once.**

- With strands of more than 2 texels the image was cut into too few parts. Now it is cut as if they were of 2.
- More than half of what was left was not lost at all: the smear turns the face around and it is seen from inside, where an image that is outside has to be hidden. The measurements of this section only count what is seen from outside.
- Taking the image out along the normal of each triangle was tried, and it was worse (from 6 % to 44 % with strands of 1).

**Hidden by the face, before and now**, for an image 0.08 texels over it, in the Form scope with a dash and a spin at once, the worst case:

| Strands | Emoticon with joints, skin under the hat | Simple emoticon, the same | Mob |
|---|---|---|---|
| None | 20 % → 6 % | 4 % → 5 % | 8 % → 12 % |
| 2 | 51 % → 3 % | 71 % → 2 % | 66 % → 3 % |
| 1 | 42 % → 2 % | 61 % → 5 % | 10 % → 1 % |
| 0.5 | 32 % → 1 % | 59 % → 4 % | 47 % → 15 % |
| 0.25 | 52 % → 1 % | 91 % → 9 % | 78 % → 9 % |

A cubic head goes from 1 % to 16 % in the same measurement, wherever the image is.

**Limits.**

- **The holes of *Dissolve* on a mob** were not the ones of its skin. Solved in section 42.
- **Forms without bones** (an item, a block, a structure) went on with the maths. Solved in section 43.

**Checked outside of the game:** the emoticons with the real files of two models and their own buffers; the mobs with parts of the game written through `MobShape`, where every vertex that was written is one of the surface; and all the probes of the engine.

## 42. The holes of the skin in what is stuck (2026-12-25)

Asked for by the user, for the mobs. An image worked out its own holes on the box of what it hangs from, and in a mob that is all of it, while each part of the mob has its own. Emoticons were as bad.

**Now nothing is worked out again.** The mesh with nothing left out says which of its triangles are not drawn (`DeformedMesh#drawn`), and each cell of what is stuck is drawn when the triangle under it is (`GeometrySurface.Under`). It is cut into 8 parts for each block of the skin, as its edges are not at the same places. A deform says it wants this with `MeshDeform#sticksBlocks`. The Simple mode has it too (`SmearCells`): there the matrix does all the moving, and the surface is only asked for its holes.

**Found on the way:** `SkinnedGeometrySource` read the box of a bone from the matrices of the mesh, and in the Simple mode those have the smear once the model is drawn. So a body part of an emoticon was compared with a place that was not where it hangs, and could be taken for something far away. The boxes are now taken before anything is done.

**With *Dissolve* at 0.5 and an image 0.08 texels over the face**, how much of it is missing where there is skin, and how much there is over a hole, as parts of the skin that is seen. Form scope, a dash, strands of 2:

| | Missing | Over a hole |
|---|---|---|
| Mob, Curved | 8 % → 1 % | 2 % → 2 % |
| Mob, Simple | 5 % → 1 % | 2 % → 2 % |
| Emoticon with joints, Curved | 78 % → 2 % | 84 % → 3 % |
| Emoticon with joints, Simple | 23 % → 2 % | 49 % → 2 % |
| Simple emoticon, Curved | 27 % → 3 % | 25 % → 6 % |

With a dash and a spin at once in the Curved mode, a mob goes from 36 % missing and 47 % over a hole to 7 % and 9 % with strands of 2, and from 85 % and 41 % to 10 % and 12 % with strands of 0.25. With no irregularity it stays at 38 % and 41 %: the face is seen almost from its side, and there is little of it.

**Limits.** Forms without bones, and a translucent draw that waits in its queue, went on with their own holes. Solved in section 43, but for the translucent forms without bones.

**Checked outside of the game** in the same way as section 41, and with all the probes of the engine.

## 43. Forms without bones, draws that wait, and how far something is (2026-12-25)

Asked for by the user: what sections 41 and 42 left.

**A dash and a spin with no irregularity (38 % missing).** It was not a wrong place: with the image at 0.016 texels and not at 0.08 it is 10 %, and at 0.003 it is 4 %. The face is seen almost from its side, and there any distance is seen. But half of that distance was ours: where a face gets longer, what was in front of it moved away as much, up to twice as far. Now it is **never further than it was at rest** (`CarriedDeform#follow`), and it is 20 %. Less than what the user left would be better in the numbers, and in the game the image would flicker against the skin.

**Forms without bones.** `GeometryStream` keeps what is drawn with it, by who draws it (`note`), and `FormGeometry` asks it for a surface once the form is drawn: the quads the game writes (items, blocks), the ones of a grid of blocks and of a structure (`BakedFaces`), and the plane of a flat form (`GeometrySheet#faces`). An extruded form has the plane in its middle.

**Only the faces that are near.** A structure has thousands. `GeometrySurface.Source` is asked for the ones that can be the closest to the box of the body part, and only those are made. An image costs about 3 ms over 6 faces and over 5,400.

**Draws that wait.** The mesh of an emoticon is posed when it is asked for, and again in its draw only if another one came before. A mob that waits was known already when its pieces are sorted, as it is recorded before (section 41 said it was not); without that, or with *No shading*, it is now written once to nowhere (`MobEffectDraw#prepareShape`), and its later draw uses the same.

**Over a wall of 6 faces, one of 216 and one of 5,400**, an image missing in a dash: 18 % → 0 %, 17 % → 0 % and 24 % → 0 % with strands of 2; 26 % → 1 %, 45 % → 1 % and 28 % → 0 % with strands of 0.5.

**Limits.** An item, a block or a structure that is translucent and waits in its queue went on with the maths, and so did a fluid. Solved in section 44.

**Checked outside of the game:** the surface made of near faces against all of them (6,000 points), what is noted of a part and of a flat form against what is drawn, the emoticons with nothing drawn before, and all the probes of the engine. Writing a mob to nowhere needs the game: it was only compiled.

## 44. Fluids, and translucent items, blocks and structures (2026-12-25)

Asked for by the user: the last limit of section 43.

**What waits says where it is going to be.** A translucent form goes to a queue and is drawn after what hangs from it, so its faces were not known. When it goes to the queue it leaves a draw that shows nothing (`CustomVertexConsumerProvider#foresee`, `GeometryStream#foresee`). It is only run if something stuck asks for the faces, and once. Items and blocks keep what was worked out for their real draw, and so does a structure (`BakedStructure#trace`).

**Fluids** give the grid of their surface (`GeometrySheet#faces`), cut along the other diagonal than an image, as they are drawn. They are always translucent, so they always wait.

**Found on the way:** a draw that shows nothing could add its cuboids to an *Outline (Geometry)* that was open, also in the one of the mobs of section 43. `OutlineMobShells#without` keeps them out.

**Labels.** A translucent label waits too, and it leaves its letters, their shadow and its background traced (`LabelFormRenderer#foresee`). Between two letters with no background there is nothing to be stuck to, and an image goes with the closest one, as over a label that is not translucent. The size of a label is known now when it goes to the queue, and not only after its first draw.

**Checked outside of the game:** a place of a fluid against the triangles it is drawn with, what is foreseen (only when asked, once, with its stream, and nothing without one), and all the probes of the engine. The items, blocks and structures in the queue need the game: they were only compiled.

**Found in a review right after:**

- **Something enchanted could close the game.** It joins the buffers of two layers (`VertexConsumers.union`) and does not take the same one twice, and a draw that shows nothing gave the same one for all. A mob with enchanted elytra, or a trident as a mob, broke when it was measured for a geometry modifier. It comes from before sections 41 to 44. `DiscardingVertexConsumer#create` gives another one each time.
- **The outline of an item was part of its surface**: a rectangle in the middle of its sprite, also where it is transparent. Only the image of the form is now (`FlatMesh#ofForm`).
- **A mob that waits and is drawn in several groups** (a Step, or a limb with its own opacity) only had the faces of the first one.
- **A mesh whose shape keys changed while it waits** gave the faces of the expression before.
- A limb with *Dissolve* made its whole mesh again for each thing that is stuck to it.

## 45. What is held goes on from who holds it (2026-12-25)

Found in the game by the user: a player spins fast with a tree in front. The player smears well, and the first block of the trunk was almost whole, as if the smear started again there.

**Why.** In a turn, a point is left behind by its distance to the pivot **as a part of the furthest point of its piece**, and in the Form scope a body part is a piece of its own. The edge of the player is the furthest point of the player, so it has all of the smear. The base of the tree is as far from the same pivot, and next to the 7 blocks of the tree that is nothing.

**Now a body part knows how much further it goes than what carries it** (`GeometryCarrier#held`), so it also knows how far behind the one that carries it would be at each place. `SmearSpan` takes it half way there (since section 59, by one amount for all of it). All the way there the base would be where the hand is, and the tree would be left almost straight: drawn from above, half is where both can be seen.

| Degrees behind, in a turn of 1.2 radians a tick at an amount of 0.5 | Before | Now |
|---|---|---|
| Edge of the player | 69 | 69 |
| Base of the tree | 2 | 35 |
| Middle of the trunk | 30 | 49 |
| Tip | 67 | 67 |

**When it does nothing:** in a straight line, when what carries it goes as far, and when the same modifier does not change what carries it (`GeometryCarrier#shaping`): a tree that smears in the hands of a player that does not has to stay in them. *Dissolve* goes by the same numbers, so the base of what is held can have holes now. The Simple mode moves a piece with one matrix, and is as it was.

**Limit.** Something small that is held far from the pivot goes around almost in a line, and it still smears more from its leading side to the trailing one than from where it is held.

**Checked outside of the game:** drawn from above in four scenes, and with 563 checks (the tip, a dash that is as it was, no place behind one that is further in, and the keys).

## 46. A framebuffer on a face was not stuck (2026-12-25)

Found in the game by the user: a framebuffer placed 0.001 blocks in front of the face of a player, and the faces of the head went through it.

**Why.** It was not stuck at all. A framebuffer measures 1 by 1 block with its default values and is placed by its middle, and the origin of a head is at the neck. So it reached 0.5 blocks under the head, and what is stuck had to be inside of the box of the head made twice as big, which ends 0.25 under it. Sections 39 to 44 were measured with smaller images, or without asking `FormGeometry#isOver`.

**Now something flat that lies along a side of the box is stuck too**, up to 4 times the longest side of the box from its middle (2 blocks for a head): most of an image can be empty. It has to be on the side and in front of some of it. What goes through the box (a sword in a hand), what is far and what is thick are as they were. What is past the edge of the face goes along with that edge.

| Faces of the head that go through the image, with the values of that film | Not stuck | Stuck |
|---|---|---|
| 0.8 radians a tick | 49 % | 0.5 % |
| 2.5 | 49 % | 1.1 % |
| 6 | 55 % | 2.9 % |

**Tried and left out:** to cut the image by the triangles under it, instead of with a grid. With thin strands it left more of the face in sight (1.5 % to 6.8 %, the grid 0.2 % to 1.7 %): lifted over each triangle, its pieces come apart where the face folds.

**Limit.** Two faces that cross each other by themselves, in very thin strands at a high speed, cross the image too.

**Checked outside of the game:** 49 checks of what is stuck and what is not, the scene of the film on both players with images of 1 and 2 blocks, and all the probes of the engine.

## 47. The smear with copies, and Smear by limb in the header (2026-12-25)

Asked for by the author: the equivalent of the copies of BBSVFX, as a **Trail** with a **Variables** modifier that links what goes together. Built in three phases, before ML1.

### 47.1 SF14 ✅: Smear by limb is an icon in the header

- **Where.** `UIModifierInspectorFrame`, the row with the title, the "?", the render layers and the switch of the actors. The new icon goes to their left, and the width `UIModifierTitle` keeps free counts it.
- **A hook and not a case for the Smear:** `UIModifierPanel#createHeaderActions` gives the icons of the type for the header (`ModifierHeaderAction`: icon, tooltip, action, and whether it is lit), and by default none. Only `UISmearModifierPanel` gives one, so to try it in another modifier is to return it there.
- **`Icons.LIMB`**, with the text of the button as its tooltip. It is lit while some limb has values of its own (`LimbRule.of` is not empty), so it also tells at a glance that there are. A rule by limb written by hand in another way does not light it, as the window does not change it either.
- It is only there when the editor can change more than one modifier (`stackEditor`), as the button was. Both editors give it before they make the frame.
- **What goes:** the button of the panel, and the entries *Add smear by limb* and *Change smear by limb* of the menus of the timeline and of the list. Two entries that look alike would confuse, and the icon does the same on a new Smear. The window, its rules and what films already have stay as they are; its text no longer says that it makes a Smear.
- **To have it in other modifiers later** the window has to stop being of the Smear: `UISmearLimbsOverlayPanel` and its texts name it, while `LimbRulesEdit` does not. The Shake and the Array have values by limb already. Not part of this phase.

### 47.2 SF15 ✅: a Trail that looks at the way of its limbs, as it is in the code

**Why it was needed.** *Hide when still* is on in a new Trail, and a copy only shows once **the form** has moved 0.02 blocks (`TrailThreshold`, `TrailPath`). The Limb scope chooses which bones the copies show, but did not change that. An actor that stands and throws a punch goes nowhere, so its arm had no copies at all. With the option off they show, and when the arm stops they are all in the same place as the arm, one over the other.

- **`limb_travel`** (*Measure the limbs*), stored and off by default, so no film changes. It is only in the panel with *Hide when still* on, right under it. Since SF16 it also works in the Form scope, with all the bones.
- **The way of a limb** (`TrailLimbTravel`) is worked out from the samples the Smear reads (`MotionSample`): the solved pose, with the animation, the IK and the physics, and the travel of the actor. *Cut distance* leaves the teleports out.
- **It is measured half a block away from the joint**, in three directions, and not at the corners of the limb: that is known before the draw and for every kind of model. An arm that turns 30 degrees travels about a quarter of a block, which with the default *Distance fade* is where a copy gets all of its opacity.
- **With several limbs** the one that travelled the most counts, as a copy has one opacity.
- **The copies are planned twice** (`CopyTravels`): first as if every limb had gone far, which tells what past is needed, and then with what they really did. The past is asked for once, together with the one of the Smears.
- `MotionBakes#window` keeps the poses also when only a Trail asks for them. Nothing is kept nor worked out for a Trail with the option off.

**Limits:**

- With *Hide when still* off the minimum distance goes on counting from the start of the film, by the form: that of the limbs would need every pose since then.
- It looks at 100 ticks at most, in 16 moments: a blow shorter than the time between two of them can be missed in a very long Trail.
- The limbs that were chosen, also in the body parts since 2026-12-26 (section 56). The preview of the form editor shows all the copies, as before.
- After dragging a film the past is worked out in each frame until it was drawn, up to 17 poses. It is the same a Smear does.

**Checked outside of the game:** 12,997 checks with the planner of the Trail: a still actor that throws a punch (no copies before, all of them during it, and gone when each one reaches the end), a leg that does not move, an actor that runs, a teleport, a bigger form, what is saved and an old film.

### 47.3 SF16 ✅: the menu Smear with copies, as it is in the code

> Since section 57 a Smear leaves copies by itself. The menu only changes the ones that were made with it.

**Where.** In the panel of a Smear, where the button of *Smear by limb* was: **Add copies...**, or **Change copies...** when it has them. In the menus of the timeline and of the list, **Add smear with copies...**, which makes the Smear too; in the list, a Smear under the cursor also has the first one.

**What it asks for** (`UISmearCopiesOverlayPanel`):

1. **What it is on:** the bones, in the same tree as *Smear by limb* (`SmearLimbChooser`), or the whole form when none is marked. **A Smear that is there keeps its scope** (the author, 2026-12-26): what is marked is only what leaves copies, so a whole form that smears can leave copies of an arm. A new one is made on the same bones. It starts with the limbs of the copies, or with the ones of the Smear when there are none. A notice says that the bones of the body parts and the base transform leave no copies.
2. **Copies** (3) and **separation** in ticks (1). Few, as each one draws those limbs again. BBSVFX makes 20, as its copies are not stretched along the way. On a Smear that is there the separation starts as its `window`, so it goes on looking the same.
3. **What to animate:** *Strength* is marked; the separation, and the opacity and the size of the last copy, are there to add.

**What it makes** (`SmearCopies`, domain), in one undo step, all of it ordinary modifiers:

| Piece | Content |
|---|---|
| A **Trail** | The marked limbs with everything that hangs from them (`ModifierLimbTreeFiller#whole`), the copies and the separation, with *Measure the limbs* on |
| The **Smear Frames**, right **under** it | The one that is there, or a new one in Simple |
| A **Variables**, under both | The variables and the rules of the table below. The one of *Smear by limb* is used when there is one |

**The Trail goes above the Smear.** Then the Smear runs once for each copy, each one with its own motion, and one change of the strength reaches all of them at once. The other way round each copy would keep the smear of its moment. If the Smear is above other modifiers that are to be copied, the menu does not move them: only the Trail is put in, next to the Smear, in its folder.

| Variable | What it moves |
|---|---|
| `smear_strength` | The envelope of the Smear and the one of the Trail: at 0 there is neither smear nor copies. One track to switch the effect on for a blow |
| `copy_separation` | The `delay` of the Trail and the `window` of the Smear, so the smear of each copy reaches the next one at any separation |
| `last_copy_opacity` | `min_opacity` of the Trail |
| `last_copy_scale` | The size along the copies, from 1 to this one: `1 + (var.last_copy_scale - 1) * var.t` |

- **Each one starts as things are, with their keys**, so nothing jumps: the strength takes the ones of the envelope of the Smear and the separation the ones of its `window`.
- **`delay` in a rule is the lag of each copy**, and also the parameter of the Trail, which says how much of the past has to be kept: it is asked for with the original, whose index is 0. So the rule is `max(var.index, 1) * var.copy_separation`; with only the index the Trail would keep nothing.
- **The size goes by limb** (`limb.<bone>.transform.scale_*`), around its joint. The size of the whole copy is around the origin of the form, and an arm that gets smaller would come off its shoulder. Only the outermost of the marked limbs get it (`ModifierLimbTreeFiller#outermost`), or a forearm would shrink twice. On the whole form it is the size of the copy.
- **The copies and the separation are also written in the modifiers**, as rules do not run in the preview of the form editor nor on live entities.
- **To change one that is there** it finds its Trail by a variable they share, or by its place right above. It reads the values back from the rules with the shape it makes. A rule the author wrote or changed is left alone, a variable that another rule reads stays, and it asks before it takes out one with keys.
- **To take the copies out,** remove the Trail. Added again, it takes the variable that is still there.
- **A separation with keys** is changed in the timeline: its number in the menu is off.

**Measure the limbs works in the Form scope too** since this phase, with all the bones: the whole form on an actor that stands and throws a punch would have had no copies.

**Shared with *Smear by limb*** and not written twice: `RuleVariables` (names, keys, what nothing reads any more), `RuleLink` and `RuleShape` (a rule that only reads one variable), `ModifierLimbChoice` (the limbs of a modifier with their keys) and `SmearLimbChooser` (the tree of bones of the window).

**What it is and is not next to BBSVFX.** The idea is the same: earlier moments that overlap. Ours also have the walk, the turn of the body, the IK and the physics, and are stretched along their way. Its 4 solid copies are not in the menu: a rule on `opacity` for the first ones does it, and can be added if it is missed.

**Checked outside of the game:** 134 checks with the real rules: what each copy gets of every value at three moments, made on a new Smear and on one with keys, a folder, values by limb and a rule by hand; opened again, changed, taken out, saved and loaded. The 31 checks of *Smear by limb* give the same as before.

**To see in the game:** the window and its rows; how translucent copies that cross each other look; the body parts of the limb in the copies; and how much each copy takes in Curved with thin strands.

**Limits:**

- A Trail in the Limb scope shows only the marked bones of the form, so with one arm the copies are of that arm. Since 2026-12-26 it can show body parts by themselves too (section 56).
- The size of the last copy works on models with bones. On the limbs of a mob it does nothing; on the whole mob it does.
- The copies are translucent, so shader packs draw them as they do the ones of any Trail.
- Between two copies the smear covers the way at an even speed. In a sudden start or stop a gap can be seen.
- In the form editor there are no keys at hand, so it does not ask about the ones a film has for a variable that is taken out. Undo brings them back.

## 48. The limbs that were gone until the game was started again (2026-12-26)

Found in the game by the user, with `steve_bends_3d` and the tree: a copy of the left arm made with the menu of section 47 and undone. All the limbs were gone but some of the composite ones, for the rest of the session, and there was also a copy of the tree. The lag had nothing to do with it, and the undo only made it stay.

| Fault | Why | Now |
|---|---|---|
| **Limbs that never come back** | A copy of a Trail in the Limb scope hides the other bones on the model, which every form that uses it shares. `ModelGroup#reset` did not show them again (`BOBJBone#reset` does). With one copy of the arm, 1 bone of 42 was left | A reset shows them, so every draw starts with all of them |
| **Parts of other limbs in the copy** | The bones a model hides from its list (`disabledBones`: the torso, the armor) were not in the weights of the Trail, so they were left as they were. They are also the ones that were still seen | They have the weight of the bone they hang from (`CopyLimbFilter#inherit`) |
| **A copy of the tree** | In the Limb scope the copies had every body part of the form | Only the ones that hang from a chosen bone (`FormRenderingContext#partBones`) |

The three come from before the menu: any Trail in the Limb scope on a model of cubes had them. The menu also told the Trail only the marked bone, so an arm would have been copied without its forearm.

**It changes** films with a Trail in the Limb scope: their copies no longer have the body parts of the other limbs.

**Checked outside of the game:** the fault was reproduced with that model before the change; after it, 132 checks with copies of the arm, the body and the head, and the pose that is kept for the next copies.

## 49. The copy of a limb was stretched in another way (2026-12-26)

Found in the game by the user, in Simple: a player that spins and leaves copies of the left arm. The arm of the copies did not have the size the arm of the player had some ticks before.

**Why.** The Smear was in the Form scope (its scope had keys), so it takes the whole form as one piece, with one direction and one length. The copy only showed the arm, and only what was shown was measured: there the piece was the arm alone. In Curved it was the same.

**Now a copy measures the whole form**, and shows what it has to: `ModelGeometrySource` goes through the hidden groups too (`ICubicRenderer#takesHidden`), and `MobMeasurer` no longer leaves out the bones the copy of a mob does not show. The models with a skeleton did it already.

| Scale of the arm with the spin of that film | The form | The copy, before | The copy, now |
|---|---|---|---|
| Tick 16 | 1.09 across | 1.44 along | 1.09 across |
| Tick 20 | 1.16 across | 1.83 along | 1.16 across |
| Tick 24 | 1.24 across | 2.21 along | 1.24 across |

With the Smear in the Limb scope on that same arm both were the same before too.

**Checked outside of the game:** 688 comparisons with that model along the whole spin, in both scopes and both modes; 262 were different before. The mobs were only compiled.

## 50. ML1 ✅: the lines, as they are in the code (2026-12-26)

**What there is:** the modifier with its parameters, the table, the maths and the draw. The type is not registered (ML2), so no film nor form can have one yet.

**From the modifier to the screen**

1. `MotionLinesModifier` writes its parameters, already read, on the `MotionLinesTable`. One that would not be seen (no lines, no width, no opacity) writes nothing, and no past is kept for it.
2. `MotionBakes#drawnWindow` (it was `geometryWindow`) counts the lines too, so the past they need is there. So does `details`: with a Smear of 2 ticks and lines of 10 on one form, each one has its moments as close as if it were alone.
3. `FormGeometry` measures the form when it has lines, with a Smear or without it, and hands the same pieces and paths to both. This is all the renderers of models, mobs and the rest needed.
4. `MotionLines` splits it in pieces and `MotionLineTracer` makes the lines of each one. `MotionLinesRenderer` draws them after the form and its ropes.

**How a line is made**

- **Where it starts:** in a part of the piece, the big ones more often, at a place of its box. Each part draws its own number, so an armor that is put on takes some lines and leaves the rest where they were.
- **What it follows:** the way of that very place, with a point each 5 degrees of turn (128 at most) and 8 in a straight line. It is not cut at half a turn, as a smear is.
- **When it is seen:** the tolerance is looked at as in a Smear. A limb counts for what it does by itself, and for what the piece does as a whole. So an arm that swings leaves the body without lines, and a dash gives them to the arm too. The speed is known before any line is made.
- **A sharp change of direction:** what came before it gets shorter until it is gone, in about a tick, instead of vanishing (D-SF29).
- **`length` over 1** goes on past where the motion started, little by little for something that starts.
- **`gap`** is measured from where the line comes out of the boxes of the piece, and not from the place inside of it where it starts. At 0 too, since section 60.
- **`max_length` of a body part** is measured on what carries it (`GeometryCarrier`), as in section 35.
- **By hand** all of them go the same way, also on a form that stands still.
- They leave from the form **as it is posed**: next to a Smear, a part of them can be under it. `gap` is for that.

**Colour.** `color_source` multiplies both colours by the average of what the form is painted with (`FormRenderer#averageColor`): the texture of models, mobs, images, extruded and fluids, the faces of items and blocks, all the blocks of a structure, and the colour of a label. A video and a framebuffer have none, and the lines keep their own.

**The ropes and the lines.** `StripDraw` has what both need: the two sides of a line turned to the camera, the state of the draw and how the triangles are written. The ropes look as they did. A rope has one colour for each piece and a line goes from one to the other, so who draws says which.

**What was taken out of the Smear to share it:** `PieceHandOver`, `MotionHash`, `GeometryPiece#hanging`, `PieceMotion.Leg#left` and `MotionSettings#behind`.

**The cost.** The length costs nothing: a line of 128 blocks has as many points as one of 2.

| Measured outside of the game | Time in a frame | Vertices |
|---|---|---|
| Nothing moves enough | 10 µs | 0 |
| 9 lines, straight, 2 or 128 blocks long | 30 µs | 162 |
| 9 lines in a wide turn, 123 blocks long | 30 µs | 1,260 |
| 100 lines in that turn | 140 µs | 14,000 |
| 1,000 lines, the most there are | 1.2 ms | 140,000 |
| 9 lines on 40 bones that all move by themselves | 430 µs | 454 |

Sending the vertices is not in it, and neither is making the strips.

**Checked outside of the game:** 2,285,665 checks of the maths (dash, swing, cut, first tick, bounce, whole turns, body parts, by hand, a form drawn bigger or flattened, and 3,000 random motions). The Smear gives the very same numbers as before in 20,000 random cases.

**Left for ML3,** as they are of what it is about: the render layers do nothing yet, the lines are not sorted with other half transparent things nor cast a shadow, and a copy in the Limb scope would also draw the lines of the bones it does not show (`FormRenderingContext#partBones` has the ones it does).

**To see in the game, from ML2 on:** whether the short lines near the shoulder look poor, and whether 9 lines, 4 ticks and a width of 0.03 are right.

## 51. ML2 ✅: the type, the panel and the texts, as they are in the code (2026-12-26)

- **`MotionLinesModifierType`**, in the category Generate, with the scopes Form and Limb. What it has in common with the Smear (scopes, envelope, body parts, forms with no body, tracks that come and go) is in `MotionModifierType`, which both extend. It names `MotionLinesTable.CAPABILITY` in its constructor, so the first walk collects the lines.
- **Panel** (`UIMotionLinesModifierPanel` over `UIMotionModifierPanel`): *Lines* (count, length, maximum length, length variation, seed), *Shape* (width, taper, spread, gap), *Colors* (start, end, source, luminous), and then the shared *Motion*, *Tolerance*, *Direction* and *Separate bones*.
- **A colour is one control and four tracks**, and one undo step. With *Average of the texture* on a form that has none (a video, a framebuffer, an image without a texture) a notice says that the lines keep their own colours.
- **Tracks:** in the order of the panel, with the shape and each colour in groups of their own. The ones that a direction by hand or the tolerance leave without use are left out, as in the Smear.
- **Variables:** every keyed parameter. The ones by limb came in ML2b (section 52).
- **Texts:** 36 new ones in the 22 languages; the rest are the ones that were there.
- **The section of the render layers was not shown yet:** the role of the type was `NONE` until ML3 (section 53). The layer 1 by default is stored as such already, so what is made now does not change then.

**Checked outside of the game:** the contract of the types (it covers the new one: tracks, variables, names, fade of a state, presets), the capabilities, the presets, the render layers, the variables, the folders, the ropes, and the parity of the languages.

**To see in the game** (put together with the ones of the other phases in session 7 of section 13.1)

- [ ] With the values by default: a sprint with no lines, a dash and a fast punch with them. In the Limb scope, only the arm.
- [ ] Whether the short ones near the shoulder look poor, and whether 9 lines, 4 ticks and a width of 0.03 are right.
- [ ] A swing and a spin: they are arcs. A bounce, a teleport and the first tick.
- [ ] Something big that falls (a structure, a giant) with a long window: long lines, and the frame rate.
- [ ] The same frame by playing, by dragging and in an exported video; a Step Interpolation.
- [ ] Next to a Smear Frames, with *Gap*. A body part that a limb carries, a mob, an item, an image that faces the camera.
- [ ] Each option of the panel, `Ctrl+Z` on a colour, the tracks that come and go, *Average of the texture* and *Luminous* at night.
- [ ] *Manual direction* in the form editor and in a model block.
- [ ] The Leash and the Fishing line look as they did (their strips moved to a shared class in ML1), and their colours still change in one undo step.

## 52. ML2b ✅: values by limb, as they are in the code (2026-12-26)

Asked for by the author, to work as in the Smear (section 25): **the modifier has a value for all, and a limb can have its own**.

- **What a limb can have:** `count`, `length`, `max_length`, `length_random`, `width`, `taper`, `spread`, `gap` and the two colours, as `limb.<bone>.<param>` (`MotionLinesVariables#LIMB`). The seed, the motion, the tolerance, the source of the colour and *Luminous* are the same for all.
- **With no rule it is the value of the modifier**, with its keys, so nothing that is saved changes. What is not given to a limb goes on following the general one.
- `MotionLinesTable.Entry` has the general settings and the ones of the limbs that are not the same. A limb that cannot be seen (0 lines) draws nothing, and one can have lines when the general value is 0.
- **What hangs from a chosen limb goes with it**, and with *Separate bones* each one has its own; its body parts take the ones of their limb.

**The window** is the one of the Smear, from an icon in the header of the panel: *Motion lines by limb*. *Length* is marked at first, and each colour is one thing to mark that makes four variables. `MotionLimbValues` says what each type offers; the rest is shared (`MotionLimbsMenu`, `UIMotionLimbsOverlayPanel`, `ModifierLimbChooser`, `MotionModifier#byLimb`), and so are their texts, now under `modifiers.motion`.

The icon was an experiment of the Smear (D-SF36): with this it is in two modifiers.

**Checked outside of the game** with the real rules: two limbs with values of their own next to the general ones, values out of their range, the lines each limb draws, the body parts apart, reading back and taking out; and that the Smear gives the same as before.

**To see in the game**

- [ ] The window from the icon: two arms with another length and another colour, their variables keyed, undo in one step, open it again and take one out.
- [ ] The one of the Smear, which was moved: the same things.

## 53. ML3 ✅: how the lines are drawn with everything else, as it is in the code (2026-12-26)

- **Render layers.** The role of the type is `SOURCE` now, so the panel has its section. The colour effects and the glints that share a layer with the lines reach them, with their masks measured on the box around the lines, along the axes of the form. What paints a strip is the class of the ropes, `StripPaint`, which draws smooth colours too. By default they are in layer 1, so a colour made for the form does not tint them.
- **Order with see-through things.** The lines fade, so they wait for the sorted queue of the soft forms, by the middle of the ones of a piece. They write no depth: their far end cannot be seen and would hide what is behind. Lines that are opaque to the end are drawn at once and do write it.
- **Shadows.** With a shader pack they cast one, **as faint as they are**, through the shadow dither of the see-through forms (`PackShadowPatches`: Complementary, Euphoria Patches, BSL, Photon and Bliss). `ShadowCasters#faintest` asks the program that is going to draw them whether it has it, and the ropes and the threads follow the same rule. With another pack, or with that setting off, a shadow is there or not, and only what has half of its opacity or more casts one, as the ropes do. Until 2026-12-26 it was so with every pack.
- **Shader packs.** The lines go with the program of the entities, that the pack replaces by its own. The **luminous** ones are drawn after the pack composed the frame, with the program of BBS, or it would light them. So they do not bloom by themselves: a Glow in their layer is for that.
- **The copies of a Trail or an Array** draw their own lines, with the motion of their moment, their opacity and their tint. **A copy of some limbs** measures the whole form and only draws the lines of the bones it shows (`FormRenderingContext#shownBones`), as opaque as it shows them: they are the very lines the form had.

**Limits:**

- An effect of the **Limb** scope did not reach the lines. It does since ML3b (section 54).
- The lines of a piece are sorted as one thing. A very long one that goes by both sides of something half transparent is drawn before or after all of it.
- A glint covers a line evenly, also where it fades, with the opacity the line has on average.
- The width is in blocks of the world, so a copy that is drawn smaller has shorter lines, and not thinner ones.

**Checked outside of the game:** the same line in a copy of a limb and in the form, none for what is not shown, the strips (joined in one draw with nothing between two lines, and taken to the space of the form and back), and the checks of ropes, glint, render layers, capabilities and types. **How it looks was not seen**: the queue, the shadows and the packs only run in the game.

**To see in the game**

- [ ] The lines behind glass, water and a half transparent form, and in front of them.
- [ ] A Tint in layer 0 leaves the lines alone, and in layer 1 it paints them and not the form. The same with a Glow, a glint and a colour mask.
- [ ] A shader pack: normal and *Luminous* lines, by day and at night. Their shadow gets fainter towards the far end; with *Shadow dither* off it ends in the middle.
- [ ] A Trail of an arm (*Limb* scope) with lines on the whole form: only the ones of the arm. An Array.
- [ ] The form editor, a thumbnail, a framebuffer with a form that moves inside, and an exported video.
- [ ] A Leash and a Fishing line with a tint and a glint in their layer: as they did (`StripPaint` was moved).

## 54. ML3b ✅: the effects of a limb on its lines, as they are in the code (2026-12-26)

Asked for by the author. A Tint, a Paint, a Glow, an alpha, a glint or a colour mask in the **Limb** scope reaches the lines that leave from its limbs, when it shares a render layer with them, besides what reaches the whole form.

- Each line knows the bone it leaves from (`MotionLine#bone`), and `StripPaint.Limbs` says which bones have effects of their own. The lines of the rest go on being one draw, and only a limb with its own is one more.
- **It is by the bone, as on the faces:** a Tint on the arm paints the lines of the arm, and the ones of the forearm only if that bone was chosen too. The lines of what hangs from a chosen limb, when it goes along with it as one piece, count as the ones of the bone it hangs from.
- **The opacity** is the one of the form times the one of the limb, as on a model.
- **A mask or a gradient of the whole form does not start again in each limb:** all the lines of a piece share the box it is measured on.
- The ropes stay as they were: they take the effects of the whole form.

**Checked outside of the game:** the bone of each line, which limbs have effects of their own by their layer, the opacity of both together, and the checks of colours, glint, render layers, ropes and types.

**To see in the game**

- [ ] Lines on the whole form, and a Tint in the Limb scope on one arm with both in layer 1: only the lines of that arm. The same with an alpha at 0, a Glow and a glint.
- [ ] That Tint in layers 0 and 1: the arm and its lines.
- [ ] A gradient of the whole form over the lines, with that Tint and without it: it does not change on the rest.

## 55. ML4 ✅: review, guide and checklist (2026-12-26)

The code of ML1 to ML3b and of the shadows was read again whole, next to what it shares with the ropes, the copies and the Smear.

| Found | Now |
|---|---|
| **A limb hidden by the pose had lines.** A form is measured with its hidden limbs since section 49, for its copies, and the lines left from them too. In a model with big hidden parts the ones that are seen had few | **Fixed.** `GeometrySource#seen` says what a bone shows: a hidden limb has no faces, and what it wears and holds is still drawn. In a copy, a bone the copy leaves out goes on counting, so its lines are the ones the form had |
| **The copy of some limbs of a mob** had fainter lines by the weight of the limb, but a mob shows a limb or not | **Fixed** in `CopyRenderer#configure` |
| **With *Separate bones*** every bone of a limb had the same lines, and so had two body parts that are the same | **Fixed.** Each one takes the name of its bone and the place of its form in the actor. The lines of a form or of a chosen limb are the ones they were |
| **A see-through thread** (a fishing line) was taken for an opaque one: its second colour, which only a ribbon uses, counted. It was not sorted, and with no shadow dither it cast a whole shadow | **Fixed** in `RopeMesh#draw`. It was so since RP2c |
| Notes that were out of date (sections 51 and 53), and the inventory of the render layers without the ropes nor the lines | Corrected |

**Looked at and left as it is:** an outline does not go around the lines, as with the ropes; a glint covers them evenly; the masks are measured on the box around the lines; Iris leaves out what has under 10 % of opacity (`ShaderKey.ENTITIES_TRANSLUCENT`), which a taper of 1 hides; and a copy of some limbs of a form with **other** limbs hidden by the pose can have fewer lines than the form, as it does not know which ones the pose hid. All of them are in the guide.

**Checked outside of the game:** 2,285,710 checks of the maths, with the new cases: a hidden limb, a copy next to the form it comes from, bones that go apart and two places. The values and the effects by limb, the strips, and the checks of ropes, glint, colours, render layers, capabilities, types, presets and variables, and the parity of the languages. What a real model hides was only read in the code and compiled.

## 56. Copies of the body parts, also in Smear with copies (2026-12-26)

The Trail and the Array can leave copies of a body part by itself. How: *Copies of the body parts* in [modifiers-instances-variables-trail-blueprint.md](modifiers-instances-variables-trail-blueprint.md). For the menu of section 47.3 it means:

- The bones of the body parts and the base transforms can be marked, and are read back when it is opened again. **The notice that said they left no copies is gone**, in the 22 languages.
- *Size of the last copy* changes a body part around its own origin. With the base transform of the actor marked it is the size of the whole copy.
- `ModifierLimbTreeFiller#whole` and `#outermost` go down the body parts: what hangs from a marked bone comes with it, and is not resized twice.

**To see in the game:** *Add copies...* with the tree in the hands of the player marked, with the four values animated; open it again, add an arm and take the tree out.

## 57. A Smear that leaves its own copies (2026-12-26)

Asked for by the author: simple, as in BBSVFX, with no other modifier. In two phases.

### 57.1 CP1 ✅: the copies in the Smear, as they are in the code

- **No second system.** `SmearModifier` is one more `CopyGenerator`, next to the Trail and the Array, so its copies work in films, on live forms, in the preview, with mobs, inside of a body part and nested with other generators. `SmearCopyPlan` has the maths: the ones in time are planned by `TrailPlanner`.
- **`copies` is 0 by default**, so no film changes. The other rows and tracks are only there with copies: `copy_delay` (`copy_reach` since 58.1), `copy_opacity`, `copy_scale` (three since 58.3) (keyed), `copy_limbs`, `copy_hide_still`, `copy_shadows` (stored).
- **What asked whether a modifier was a Trail now asks the generator** (`limbs`, `takesLimbsWhole`, `measuresLimbs`, `measuredFrame`, `cutDistance`).
- **A chosen limb brings all that hangs from it** (`CopyReach#whole`), as in the smear, and only the outermost ones are resized (`CopyReach#outermost`).
- **Which motion counts** (`MotionFrame`): with less than all of it a copy goes with the actor (`CopyInstance#along`) and its way is measured without the rest (`TrailLimbTravel`), or an actor that runs would leave copies its smear does not have.
- **By hand** they show the form as it is now, along the direction.
- **When a Smear changes the form it is in**, `copy_limbs` is renamed with the rest (`Modifier#otherLimbs`). It cannot go into a body part while some of them are out of it.
- **The menu of 47.3** only changes the ones it made. *Add copies...* and *Add smear with copies...* are gone.

**Limits**

- Until 57.17 the copies showed with any motion, also with less than the tolerance of the smear asks for.
- What is below the Smear runs at the present in all the copies, as below a Trail with its option off.
- *Size of the last copy* does nothing on the limbs of a mob, as in a Trail; on the whole mob it does.
- A direction by hand of the world, in a Smear inside of a body part, moves the copies along the axes of what it hangs from.
- The preview of the form editor shows all of them, as with a Trail.

**Checked outside of the game:** 36,102 checks: 20,000 random cases next to a Trail with the same values; the limbs, the size, the frames, the direction by hand, the entry time, keys, nesting with an Array, moving into a body part and out, saving and old data. The probes of the copies of body parts and of the lines, and the checks of the modifiers, give the same as before. The drawing was only compiled.

**To see in the game**

- [ ] A punch with 3 copies: in a film, as a morph and in the preview. The arm with its forearm and what it holds.
- [ ] A size of 0.5 for the last copy, on the arm and on the whole form. Keys on the separation and on the envelope.
- [ ] Limbs of its own: the whole form smears and only an arm leaves copies. The tree in the hands.
- [ ] An actor that runs and punches, with each option of *Motion that counts*.
- [ ] A direction by hand, turned with the form and of the world.
- [ ] A Smear with copies inside of a body part, and under a Trail. Shadows on and off, with a shader pack.
- [ ] A film with copies made with the menu from before: the same, and *Change copies...* works.
- [ ] A film with a Smear with no copies: the same.

### 57.2 CP2 ✅: dissolve along the copies, and maximum separation, as they are in the code (2026-12-26)

**Dissolve of the last copy** (`copy_dissolve`, 0 by default)

- Copy *k* of *n* loses `k / n` of it, all over what it shows, as in BBSVFX. It is one more effect on its faces (`SmearCopyDissolve`), and not a part of the smear: it is there with the limb still, and where the smear does not reach (*Limbs* of its own).
- It uses the pattern of `SmearDissolve`, which goes by the block at rest. So each copy loses the blocks of the one before and some more, and with the dissolve of the end the two leave out what either of them does.
- **Which copy it is:** `InstanceContext` knows the generator that made it, and a Smear looks for its own (`of(id)`), also with a Trail above and an Array below.

**Maximum separation** (`copy_max_separation` in the Smear, `max_separation` in the Trail; blocks, 0 by default)

- `CopySeparation`: the copies are apart in time, and a tick counts as many times more as what they follow goes over the limit. A slow one stays exactly as it was.
- It comes after the rules, so it also works on the delays a rule writes. Frozen copies and Distance spacing do not use it.
- The Smear measures its limbs. The Trail goes by the path of the form, or by its limbs with *Measure the limbs*, which is now also there with this and *Hide when still* off.
- In a film which past is needed is told by the copies without the limit, which are further back (`FilmMotion#beginCopy` takes the one of the older copy).

**Fixed on the way:** a form without bones (a structure, an image) with *Hide when still* in the Form scope did not know how far it went, so its copies of a Smear never hid. It goes by its base transform now. With *Include body parts* the ones that move by themselves are measured too, also in a Trail with *Measure the limbs*.

**Limits**

- It is measured half a block away from each joint, and not at the end of the limb. The size of what is held or hangs from it is only known once it is drawn, and not for every kind of form, so the same number would mean one thing or another.
- The way of the limbs is looked at in 16 moments along the whole trail: in a very long one a fast swing can seem shorter.
- What cannot be cut (particles, a text, a form with too many faces) does not dissolve; the panel says so.
- The preview of the form editor shows the dissolve but not the maximum separation, as it does not know the way.

**Checked outside of the game:** 264,765 checks: 30,000 ways with different speeds (the limit holds within 3 %), slow ones as before, the start of a film, keys, a rule on the delay, frozen copies, an Array, a Trail on top, the blocks of each copy, with the end of the smear in Simple and Curved, body parts and framebuffers. The end of a smear dissolves the same as before in 240,000 blocks. The probes of 57.1, of the body parts and of the lines again. The drawing was only compiled.

**To see in the game**

- [ ] A punch with 4 copies and a dissolve of 1: more holes in each one, and nothing of the last. With *Dissolve* of the end too. Blocks of 1 and of 4.
- [ ] The same with an armor, an item, an image stuck to the face and the tree in the hands. A mob, an extruded item, a structure.
- [ ] A turn that gets faster, with a maximum separation of 0.25 and of 0: with it the copies stay together.
- [ ] The same in a Trail, by the form and with *Measure the limbs*; with *Hide when still* off. Dragging the film and playing it.
- [ ] A structure with a Smear and copies: they hide when it stops.
- [ ] With a shader pack: the holes in the copies and in their shadows.

### 57.3 Review of the copies ✅: speed, and what the hidden limbs wear (2026-12-26)

**Why a tree with 2 or 3 copies was slow.** An opaque structure is drawn from the memory of the graphics card, but a copy that fades is see-through, and its blocks were written again from the CPU, twice in each frame (the colour, back to front, and the depth). The cost grew with the blocks and with the copies.

- `StructureGpuBuffer` keeps the blocks for the see-through draws too: only the order of the faces is sent. It has a sheet for each light, as a form and its copies stand in different ones; with one for all of them, opaque copies (an Array) uploaded the whole structure again in each draw.
- A sheet is made the second frame its light is asked for, there are 2 to 8 of them by the size of the structure, and the ones that are not used are let go. They are also freed when the form is gone, which did not happen before.
- **It does not go for** a shader pack, a filter, a colour effect, a glint, an outline, a framebuffer form or a geometry modifier that is on: those need the vertices, and are drawn as before. There the blocks are ordered with one distance for each block, and not one for each comparison.
- A see-through copy, measured out of the game (RTX 3060): 2,304 faces, 0.52 to 0.10 ms; 7,056 faces, 1.36 to 0.12 ms; 20,736 faces, 5.50 to 0.40 ms.

**Fixed on the way**

- A copy of some limbs, or of a body part alone, also had the armor of the actor and what it held, since they hang from bones that are not shown. Each one goes with its limb now, and a model that is not shown is only posed (`ModelFormWorldDraw#renderHidden`).
- `CopySeparation` went through all the way again for each copy.

**Checked outside of the game:** 36 drawings compared pixel by pixel with the ones from before, in a hidden window (up to 81,120 faces, scales, tints, lights and glass): at most 0.2 % of the pixels differ, on edges. 484,745 checks of the lights that are kept, 124,050 of the separation against the version before, and the ones of 57.1 and 57.2.

**Shadows with a shader pack.** From 2026-12-26 to 2026-12-27 the copies with *Shadows* off were left out of the shadow map. That was a misunderstanding, undone in 57.16.

**To see in the game**

- [ ] The tree on the player with 3 copies, with no shader pack: it looks the same as before and goes faster. With a shader pack: the same as before.
- [ ] With a shader pack, a Trail, an Array and a Smear with copies: each copy has its real shadow with *Shadows* on and off. The same as a morph. With no pack, *Shadows* and a rule on `shadow` only change the round shadow on the ground (in a film).
- [ ] A structure with glass or water and copies, in front of and behind other see-through forms.
- [ ] An Array of structures from a lit place to a dark one: each one with its light.
- [ ] An actor with armor, a helmet, an elytra and a sword: copies of the tree alone have none of it; copies of the arm have the sword and not the armor of the rest.

### 57.4 Motion Lines ✅: from real blocks, and the color of where each one leaves from (2026-12-27)

Two reports of the user. **Lines out of the air of a structure:** it was measured as one box, and a line starts at any place of it. **One color for all:** *Average of the texture* was the average of the whole image, also for what hangs from the form.

- `GeometryPiece.Part` has a `PieceMatter`: whether there is something at a point of its box, a place where there is, and the color there. With none it is full and painted as the form. The Smear does not read it, so its shapes are the same.
- **Structures** (`StructureMatter`, which block is chosen since section 61): a line starts in the box of a block that is seen (no air, barriers, nor blocks that are cut or not revealed yet), and `gap` counts from where it leaves the blocks. It has the color of that block, with the biome of the form.
- **Limbs** (`LimbSkins#matterOf`, `PaintedFaces`): what is seen on their own faces, by how big each one is, with the texture of the bone, the one of its material, and the color of the pose. A limb where nothing is seen takes the whole image.
- **The rest:** an item has its own, each cube of an armor or an elytra its texture and its dye (not the trim), each cube of a mob the texture of its layer, and a body part its own.
- **An image that could not be read** was never asked for again until it was loaded again. It is tried up to 6 more times in some 30 seconds, but not one of the network, which would stop the game each time.
- All of it is worked out once for each image, and only with the option on.

**Limits:** a model or a mob that is a body part is still one box, with one color, for the lines of what it hangs from. The colors of what is held and worn do not have the color of the form.

**Checked outside of the game:** 3,600 lines over 40 loose blocks, all of them from a block (before, 95 % started in the air); 400 pieces of a skin against its texels; each limb of `steve_bends_3d` with a real skin; the 2,285,710 checks of the lines, the same.

**To see in the game**

- [ ] The tree in the hand and alone, with and without `gap`: lines from the trunk (brown) and the leaves (green), none from the air. A structure half revealed.
- [ ] A skin of several colors: lines of the color of each limb. Another skin, and a texture on one limb.
- [ ] An armor, a dyed one, a sword, an elytra. A sheep of a color, a mob with a texture of the form.
- [ ] An emoticon. A Smear on the same forms: as before.

### 57.5 The slow copies of a detailed model ✅, and white lines of a framebuffer (2026-12-27)

**Why 3 or 4 copies of `steve_bends_3d` stopped the game, with or without a smear mode.** Its second layer is 3D: 1,634 cubes in 12 limbs. A copy that fades is see-through, and the soft queue drew each cube by itself to sort it, twice (its back and its front), with the pose of the whole model put back around each one: up to some 2,000 draws for each copy.

- A limb of more than 8 cubes is one entry now, and its cubes go from the farthest to the nearest **in one draw** (`ModelVAO#renderOrdered`, `ModelGroup#order`). Limbs of a few cubes are sorted cube by cube, as before. The limit was 256, and a limb over it (the hat, 384) was not sorted inside at all: now it is.
- It is for every see-through model, copy or not, and with a shader pack too.
- Measured out of the game (RTX 3060), all the cubes of the model: 3,268 draws and 63 ms before, 24 draws and 0.8 ms now, with the same pixels in 10 views.
- **Limits:** the cubes of a detailed limb are not sorted among the ones of another limb, and all the back faces of a limb go before its front ones. A framebuffer form is filled again for each copy, as its content can be at another moment.

**White lines.** *Average of the texture* gave no color to a framebuffer (an animated face), so its lines were white around the head of an actor with one. It has the average of what is inside. A video still has none. Its lines can start in the empty borders of the image.

**To see in the game**

- [ ] `steve_bends_3d` with a Smear of 4 copies, in Simple and Curved, and with a Trail. With a shader pack.
- [ ] A see-through model of many cubes: nothing of the inside shows in a wrong order.
- [ ] The actor with a framebuffer on the face and motion lines: none of them white.

### 57.6 A crash of the trackpad, the lines of the models, and the past that was worked out again ✅ (2026-12-27)

**The crash.** A trackpad that is dragged told its value while the elements were being drawn. The number of copies of the Smear adds and removes rows, so the list that was being drawn changed. Now every trackpad and slider tells it once the frame is drawn (`UITrackpad#dragTo`), so no other panel can do the same.

**No line came out of a model.** `ModelFormRenderer#renderBodyParts` forgets the geometry of the model when it ends, and the lines were asked for after it. Every model was like that (cubic and BOBJ), since ML1; the lines that were seen were the ones of its body parts. They are taken before the body parts now.

**The copies of something that turns fast.** With more than 60 degrees between two frames what was drawn is not enough (`MotionRecord#tells`), and the film is worked out for the moments that are needed. It was done for all of them in every frame, and thrown away in the next one.

- What was worked out is kept, and only what is missing is worked out: a moment is known with two others around it a quarter of a tick apart (`MotionBakes#missing`, `MotionRecord#isEvaluated`). It is forgotten with an edit, as before, and when the actor is anchored to another one, that is read where it is now.
- Between two of them with more than a block in the middle it is worked out as before: it could be a jump.
- Measured out of the game, 4 copies of a form that turns as the one of the user (8 turns in 23 ticks): 33 evaluations in each frame before, 2.7 now (60 frames in a second), 0.004 blocks from where it would be.
- **Curved:** the tangents of each limb were worked out with no shader pack on, which is the only one that reads them. 1.3 ms for each copy of `steve_bends_3d`, as much as the shape itself.

**Limits:** the first frame after a jump of the playhead or an edit still works all of them out. A Step of less than half a tick can show the hold next to its own in the smear of a fast turn.

**To see in the game**

- [ ] Drag the copies of a Smear from 0 up and back to 0, many times. The same in other panels with a trackpad and with a slider: the value is followed as before, also with an expression.
- [ ] Motion lines of `steve_bends_3d` alone and with body parts, with their colors. A BOBJ model.
- [ ] The actor that spins with 4 copies, Simple and Curved, playing: how it goes. Pause, go back, edit a key: the smear and the copies are right.
- [ ] An actor anchored to another one that moves, with a smear. A teleport: no smear from one place to the other.
- [ ] Curved with a shader pack turned on and off while it is there.

### 57.7 The slow dissolve ✅ (2026-12-27)

The user: moving one limb of `steve_bends_3d` with a Smear and a dissolve is slow. The limb was not what took long (0.2 ms: the clear cubes of the skin are left out before). In the test film the dissolve is the one **of the copies** (`copy_dissolve`), which cuts all that a copy shows, so the body, the tree and the face were cut into texels again for each of the 4 copies in every frame, whatever moved.

- **The dissolve of a copy does not follow the pose.** Its blocks are stuck to each limb, so what is left is the same in every frame. `MeshDeform#followsPose` says so, and `BoneDeform#still` is the key without the pose, for who always has the same faces (`LimbMeshes`, `GeometryQuadMesh`). The meshes of a skinned model (BOBJ) keep the whole key, as their points are moved by the pose before.
- **One result for each copy:** 16 shapes for a limb (8 before), and 8 runs and 6 cuts for a structure (1 before, so each copy threw away the one of the copy before).
- **The dissolved structure is drawn from the graphics card** (`BakedStructure#cut`), from the second frame on, with no shader pack nor effects. Its chests and signs go on through the stream.
- **The dissolve of the end of a smear** does follow the pose. The blocks of a cut are found once (`CutBlocks`), and the vertices of a structure are copied and not mixed again (`BakedFaces.Whole`).

Measured out of the game, in each frame:

| | Before | Now |
|---|---|---|
| Dissolve of 4 copies: the body and a tree of 60 blocks | 17.1 ms | 0.14 ms |
| Dissolve of the end, Simple, that tree and 4 copies | 28.5 ms | 7.3 ms |
| The same, Curved | 35.4 ms | 20 ms |
| Curved with no dissolve, 160 blocks and 4 copies | 13.9 ms | 4.2 ms |

The vertices are the same to the last bit. A dissolved structure in the graphics card against the one of the CPU: 36 drawings, 0.3 % of the pixels at most.

**Limits:** the end that dissolves in Curved on a big structure is still slow, as every point is moved. What is stuck to a limb (an image on the face) is worked out in each frame: it was 2 ms for each copy in Simple and near 6 in Curved, and not the 0.5 ms that was written here (57.8). A `copy_dissolve` that is keyed changes in each frame, and is worked out in each one. In a structure scaled more along one axis than another, the light from the graphics card is not the one of the CPU; it was already so for the whole copies (57.3).

**To see in the game**

- [ ] The actor of the film with 4 copies and their dissolve: one arm, and the spin. The holes are the same as before and stay still on each limb.
- [ ] The tree with the dissolve of the copies: no jump of light or of order when it goes from the first frame to the second one. A structure with a chest and with glass.
- [ ] A dissolve of the end, Simple and Curved, on the body and on the tree.
- [ ] `copy_dissolve` with keys, and more than 8 copies.

### 57.8 The dissolve of the copies, with a curve and on what is stuck to a limb ✅ (2026-12-27)

The user: with 4 to 6 copies all goes well, and it slows down as soon as they dissolve, more in Curved. 57.7 only solved it for what nothing moves: the image on the face (a framebuffer) and all of the Curved mode were left.

- **An image stuck to a limb** was cut into 64 x 64 cells for its holes to be where the ones of the face are, and each cell looked for the face under it in every frame. `SheetHoles` keeps only the lines where something changes (16 or so), and is found once for each copy (`SheetHoles.Known`).
- **What decides the blocks is known apart from what moves them:** `MeshDeform#pattern` (it takes the place of `followsPose`), and `BoneDeform#pattern` for all of a chain. With it the cells that are drawn are kept also when a curve moves the points (`CutKept`).
- **The curve only moves the points it needs.** The blocks need many small cells and the shape does not: the points of the cut the shape asks for (`MeshDeform#shapeCuts`) are moved, and the small ones are where those leave the face (`CutRefine`). A form that dissolves has the very same shape as one that does not. The points of what is left out are not worked out, unless something stuck to them asks.
- **The long loops are shared between the cores** (`MeshWork`), from 4,096 turns on.

Measured out of the game with the values of the film of the user, 6 copies, in each frame:

| | Before | Now | With no dissolve |
|---|---|---|---|
| Simple: body, tree (60 blocks) and image | 12.8 ms | 0.9 ms | 0.5 ms |
| Curved: body | 7.7 ms | 3.9 ms | 2.4 ms |
| Curved: tree | 36.4 ms | 3.4 ms | 0.4 ms |
| Curved: image | 33.7 ms | 1.9 ms | 1.2 ms |

**Checked:** the same holes in 1.4 million places of the image and in all the faces; in Simple the points are the same, and in Curved they are 0.009 blocks away on average and 0.036 at most, as the curve is the one of the form with no dissolve. 700 random meshes with triangles: no point of an edge is more than 0.000005 blocks away from the line both faces have.

**Limits:** a curved structure that dissolves is still written twice by the processor for each see-through copy (its cells are some 38,000 vertices for each one), as it is another in each frame. That is most of what is left in Curved, and it is not in the table (57.9). A dissolve of the end of the smear chooses its blocks again in each frame. The limbs of few cells and the skinned models (BOBJ) go as before.

**To see in the game**

- [ ] The film of the user with 4, 5 and 6 copies that dissolve, Simple and Curved, up to the fast part of the spin.
- [ ] The image on the face in a copy that dissolves: its holes are over the ones of the face, also with the image turned.
- [ ] Curved with holes on a body and on a tree: nothing opens between two faces. The same with a joint that bends, and with the ragged end.
- [ ] A text, a billboard with a curve and a fluid, with copies that dissolve.

### 57.9 More than 8 copies ✅, and the dissolve as a texture ✅ (2026-12-27)

The user: with 16 copies it is still slow. Would it be better to dissolve the pixels of the texture, as the Texture Transition does, and not to leave faces out?

**Why 16 copies were slow: a limit of 57.7.** Only 8 results of a structure were kept, so from 9 copies on each one took the place of the next, and all of them were worked out again in each frame. As none lasted for two frames, none got to the graphics card either.

- The ones that serve for every pose are kept by their size (`GeometryQuadMesh.MAX_CELLS`, 64 MB of vertices for each structure) and apart from the ones of a pose, which are others in each frame. A limb keeps 64 of them (16 before, with the ones of a pose among them), and an image 128.
- Simple, 16 copies, the tree: 9.0 ms before, 0.14 now, with the same points. 32 copies: 0.28 ms.

**The dissolve as a texture.** D-SF33 left it out because the direction of a smear changes in each frame, so it needs a new texture each time. That goes for the end of a smear. **It does not go for the dissolve of the copies**, whose holes are always the same: one texture for each copy would do. Measured by drawing 16 copies of a tree of 60 blocks, see-through and with their depth, in a hidden window (RTX 3060):

| | Each frame |
|---|---|
| Holes written by the processor (Simple with more than 8 copies until now, and Curved always) | 62 ms |
| Holes kept in the graphics card (Simple now) | 1.7 ms |
| The whole tree with a texture that has the holes | 0.7 ms |
| The same, written in each frame, as a curve needs | 2.9 ms |

| Where | Is it worth it? |
|---|---|
| **Structures in Curved** | **Yes.** With 16 copies, 62 to 2.9 ms to draw, and near 9 to 1 ms to work out |
| Structures in Simple | No: 1 ms less |
| Models | No. The holes leave out the clear cubes of the skin too: `steve_bends_3d` has 9,000 vertices for each copy, and 59,000 whole. Two limbs that share a part of the skin would have the same holes |
| An image that changes (a framebuffer, a video) | No: it would need a new texture in each frame |
| Items, armor, mobs | No: each one shares its texture with others |

**What a texture of its own would take** (57.10 does it in another way): the blocks share the atlas of the game, so a structure needs a texture of its own with the tile of each of its faces, and the holes of each copy on it: some 370 KB for each copy of that tree with tiles of 16 pixels. To be decided then: the animated tiles, the packs with bigger tiles, the normal and specular maps of a shader pack, and from which size on it goes back to the faces.

**To see in the game**

- [ ] The film of the user with 9, 16 and 30 copies that dissolve, in Simple.

### 57.10 The holes of a curved structure on a mask ✅ (2026-12-27)

The idea of the user from 57.9, where it was worth it: a structure in Curved with copies that dissolve is drawn whole, and its holes are pixels that are not painted.

**A mask, and not a texture of its own.** The blocks keep the atlas of the game, and a second small picture says where the holes are, with one texel for each block of the dissolve. So the animated tiles and the packs with bigger tiles have nothing to be solved, and it takes less memory.

- `QuadHoles` makes the picture out of the very cells that were left out before, so the holes are the same ones. Each face has a tile; a sloped one (water) goes as two triangles, whose blocks do not follow its sides, and has 64 texels along each side.
- `HoleMask` has it in the graphics card, one for each copy, for as long as its cells are kept. A vertex says where it is on it in the place of the overlay, which a structure does not use. `model.fsh` leaves out the pixel.
- `BoneDeform#holes` and `#shape` take apart what dissolves from what moves. The faces are the ones of the copy with no dissolve (`BakedFaces#masked`).
- What is stuck to the structure still sees which faces are there. The cells are only worked out for it if it asks.

16 copies of a tree of 60 blocks in Curved, see-through and with their depth, in a hidden window (RTX 3060), in each frame:

| | Work out | Draw | Vertices |
|---|---|---|---|
| Before | 10.5 ms | 56.4 ms | 683,804 |
| Now | 1.2 ms | 7.0 ms | 92,160 |
| With no dissolve | 0 ms (kept) | 6.6 ms | 92,160 |

**Checked:** 921,414 cells of straight faces, all the same on the mask; in sloped faces 587 of 391,610 are not (0.15 %, the thinnest ones next to a corner). With hardly any curve the picture is the same but for 0.2 % of its pixels. With a strong one the edges of the shape move a little (up to 8 % of the pixels with straight blocks), as it is now the one of the copy with no dissolve.

**Where it goes as before,** with the faces cut and left out:

- ~~With a shader pack on.~~ It goes there too since 57.12.
- With an outline, a glint, a colour effect, a filter of blocks, or inside a framebuffer form.
- With the dissolve or the ragged end of the smear itself, whose holes change in each frame.
- With so many faces that the picture would pass 2,047 texels along a side.

A structure keeps up to 524,288 cells among all its copies: near 48 copies of that tree, or 16 of one three times as big. From there on they are worked out again in each frame.

**To see in the game**

- [ ] The film of the user in Curved with 6, 16 and 30 copies that dissolve, with no shader pack.
- [ ] The light and the colours of the tree are the same with the dissolve at 0 and just over it, in an opaque copy and in a see-through one.
- [ ] A structure with water, glass, a chest and a sign, in Curved with copies that dissolve.
- [ ] A shader pack turned on and off while it is there.

### 57.11 The mask of holes with a shader pack: what was looked into (2026-12-27, written in 57.12)

The user: with a shader pack the game is at its slowest, and 57.10 does not go there. Is there a way?

**Yes: the same mask, put into the programs of the pack.** The mod does it already for the silhouette of an outline (`PackBodyMask`, `ColorMaskShaderTransformer`): Iris hands over each program before it is compiled, and a line that leaves out a pixel goes at the start of its `main`. The holes need two things more:

- **The place on the mask,** which goes in the overlay as in 57.10. The vertex program that Iris makes reads it as `iris_UV1`, so it is handed on from there, and the overlay reads the one that changes nothing.
- **The shadow program** (`shadow_entities_cutout`) and the ones of a block entity (`block_entity*`, `be_translucent`), which the patches of today do not touch: they go by the name `entities_`.

It does not need the program to be recognized, as the colour effects do: it only adds to the start of both.

**Tried out of the game:** Iris 1.8.8 over the packs of the user, the patch, and the graphics card compiling and linking what came out.

| Pack | Programs that take it |
|---|---|
| Complementary Reimagined 5.8.1, 5.9.3, 5.10.1 (and with IRL-CAL) | 5 of 5 |
| Euphoria Patches 1.7.8 (Unbound), 1.9.3 and 1.11.7 | 5 of 5 |
| BSL 8.2.09, Miniature 2.13.1 | 5 of 5 |
| Vanilla (IRL-CAL) | 4 of 4, it has no shadow |

Drawn with the programs of Complementary 5.10.1: in the entity one the picture is as near to the one of today as with no pack (57.10). In the shadow one the holes are the same and only the outlines differ, by a pixel, as the pack bends the shadow map vertex by vertex. 16 copies of the tree in Curved, in each frame: 72 ms with the faces left out, 12 with the mask, and 5 with no dissolve. The game does more for each vertex with a pack (the tangents, and the shadow), which is not in those numbers.

**Simple needs it too.** With a pack a structure is always written by the processor (57.7), so in Simple the 683,804 vertices of those 16 copies are written again in each frame. The mask goes there the same.

**A texture for each copy, with the holes on it,** would need no patch, but it is worse: the tiles of the game would have to be copied for each copy, with their normal and specular maps, and the animated ones in each frame.

**To be minded when it is written**

- The program that is going to be drawn with is asked before anything is written (as `PackBodyMask#supports`): one without the mask (a geometry stage, a pack that Iris rewrites in another way) goes as before.
- Euphoria Patches 1.11.7 with IRL-CAL gets to 16 textures in a program, which is the least a card has to allow. The sampler of `PackBodyMask` can serve for both, as an outline and the holes never go together.
- The line at the start of `main` is in the program of every entity, off (0) for all but these draws.
- `shader-pack-patches.md` and `PackPatchReport` get their line.

### 57.12 The mask of holes with a shader pack ✅ (2026-12-27)

What 57.11 found, written: Curved and Simple, with their shadows.

- `HoleMaskShaderTransformer` puts the mask into the programs of the pack that can draw a structure: `entities_*`, `block_entity*`, `be_translucent`, and the shadow ones, `shadow_entities_cutout` and `shadow_block` (the one of a model block, which 57.11 did not have). It goes after the other patches (`ColorMaskTransformMixin`), by itself: if one fails the others stay.
- `PackHoleMask` turns it on for a draw and puts everything back after. It uses the sampler of `PackBodyMask` where there is one, so it takes no texture more from the programs that are the fullest. `SpareTextureUnit` is what the two had alike.
- `HoleMask#isSupported` asks the two programs a structure is drawn with before anything is written. One without the mask goes as before 57.10.
- **With nothing that curves it** the structure is drawn with its faces as they were baked, not cut at all (`BakedFaces#still`). With a pack that is Simple; with none it is Simple in an opaque copy, which was written block by block too. A see-through one with no pack goes on from the graphics card (57.7).

16 copies of the tree with the program of Complementary 5.10.1, in each frame. The tangents the game adds and the shadow are not in it:

| | Before | Now |
|---|---|---|
| Curved | 73 ms, 683,804 vertices | 10 ms, 92,160 vertices |
| Simple | 57 ms, 683,804 vertices | 8 ms, 23,040 vertices |

**Checked out of the game,** with the classes of the mod: all the patches in a row compile and link in Complementary 5.8.1 with Euphoria 1.9.3, 5.10.1 alone, with IRL-CAL and with Euphoria 1.11.7, Unbound with Euphoria 1.7.8, BSL 8.2.06 and 8.2.09, Miniature 2.13.1 and Vanilla. In Simple the picture is the same but for 0.2 % of its pixels. On the shadow map a hole is at most a texel from where it was, but for 0.08 % of them: the pack bends that map vertex by vertex, as it does with any whole block.

**Where it goes as before:** a pack with a geometry stage in those programs, a form held in the hand (its programs are not patched), the previews of the interface while a pack is on, and the cases of 57.10 that are left (an outline, a glint, a colour effect, a filter of blocks, a framebuffer form, *No shading*, the dissolve of the smear itself).

**To see in the game,** with a shader pack (the log has a line `BBS/PackPatch` with `holes of a structure` for each program):

- [ ] The film of the user with 6 and 16 copies that dissolve, in Curved and in Simple.
- [ ] The shadow of a copy has its holes, in a film and in a model block.
- [ ] The colour of the tree does not turn red or white (the overlay), and it is the same with the dissolve at 0 and just over it.
- [ ] An outline that hides behind the body, before and after a copy that dissolves is on screen (they share a texture).
- [ ] Other entities and mobs look the same.

### 57.13 The dissolve as pixels in every form ✅ (2026-12-27)

It can be done in all of them, with the same holes as before. What was found and the phases (HM1 to HM7) are in [dissolve-mask-blueprint.md](dissolve-mask-blueprint.md). All of them are done, and nothing is cut for a dissolve any more. In HM1 the classes of 57.10 to 57.12 (`QuadHoles`, `HoleMask`, `PackHoleMask`, `HoleMaskShaderTransformer`) are now `HolePicture`, `HoleTexture`, `HoleScope` and `HoleSourcePatch`, and the kept structures of 57.7 are gone.

### 57.14 Copies that were not seen behind a see-through structure ✅ (2026-12-27)

**Reported:** when a see-through copy of the tree (a structure that hangs from the body) is in front of a copy of an arm, the copy of the arm is not seen at all. The idea was that the copies are not sorted.

**Cause:** the copies are sorted, limb by limb. It was the tree: all of it was one entry of the queue, sorted by its centre, and it left the depth of all its blocks right then. An arm behind the trunk but nearer to the camera than the centre of the tree was drawn later, against that depth, so it was thrown away. It happened with any see-through structure and with whatever was behind it; the copies only made it easy to see. It is older than the mask of holes.

**Fix:** a see-through structure waits in slices across the view, and its depth goes last, by its nearest point (see [how-to-soft-transparency.md](how-to-soft-transparency.md), section 2). The same with No shading.

**Checked outside the game:**

| What | Result |
|---|---|
| Spots of an arm behind a trunk, in the real queue with the tree of the film (7 and 16 copies) | about 60 % lost before; 0.0 % and 0.1 % now |
| The tree in slices against the tree at once, drawn in a hidden window (40 views, 1.4 million pixels) | not one pixel is different |
| 800,000 places in and around the box, with slices joined by chance | each one is drawn once |
| Draws of trees in a frame, 7 and 16 copies (7 and 16 before) | 28 and 74 (75 and 172 without joining them) |
| Their cost, with no pack | about 0.3 and 0.7 ms more in a frame |

**Limits:**

- With an effect of the colour (a mask, a gradient) on the structure its blocks stay in one slice, as they are passes of all of it. Its depth still goes last, so nothing is lost; a limb inside the leaves can be drawn over some that are in front.
- Between two copies of the same structure with nothing else there, each copy is drawn whole, as before.
- The cost with a shader pack was not measured: there each draw is dearer.

**To see in the game,** with and without a shader pack:

- [ ] The film with the tree, 7 and 16 copies: the copies of the arms are seen through the trunk and the leaves, from the side and from above.
- [ ] A see-through structure with a glint, with glass and water, and with a chest or a sign.
- [ ] A see-through structure with *No shading* and a pack.
- [ ] An actor at half the opacity that walks through a see-through structure.
- [ ] The frame rate with 16 copies is about the same as before.

### 57.15 A structure that lost blocks when it had copies ✅ (2026-12-27)

**Closed:** the user saw it working in the game (2026-12-28). The list below, if there is one, was not gone through step by step.

**Reported:** an actor holds a tree and has a Trail. When its position was moved, blocks of the tree itself, and not of its copies, looked see-through or were gone. No shader pack.

**Cause:** `StructureGpuBuffer` keeps the blocks that are not translucent (`solid`) and all of them in the order of the see-through draws (`whole`). In a structure with no glass nor water both were the same buffer. A see-through draw writes the list of its faces into its buffer, and since 57.14 a slice only writes its own, so the next draw of the structure itself only had the faces of the last slice. Where the actor is changes the slices, and with nothing between them they are one and nothing is lost.

**Fix** (seen working in the game by the user, with the Trail)**:** `whole` is always a buffer of its own. A structure with no translucent blocks that has see-through copies takes twice the memory of the graphics card, as one with glass did already.

**Checked outside the game:** the mechanism in a hidden window: 400 faces, and after the list of a slice of 120 only 120 are drawn. The list is only written in `StructureGpuBuffer#order`, which now only gets `whole`. The fix was only compiled.

**To see in the game,** with no shader pack:

- [x] The actor with the tree and a Trail: moving `x`, playing the film and turning the camera, the tree is always whole.
- [ ] The same with the copies of a Smear Frames and of an Array.
- [ ] A structure with glass or water and copies: as before.

### 57.16 The real shadow of the copies, with a shader pack ✅ (2026-12-27)

**Closed:** the user saw it working in the game (2026-12-28). The list below, if there is one, was not gone through step by step.

**Reported:** with a shader pack the copies of a Smear Frames cast no shadow at all, neither dithered.

**Cause:** 57.3 left out of the shadow map the copies with *Shadows* off, which is its default. The user had meant the option only for the round shadow the game draws on the ground.

**Fix:** what was added then is gone (`CopyRenderer#isLeftOut`). The copies of a Smear, a Trail and an Array always go into the shadow map, through the same draw as any see-through form, so *Shader shadow dithering* makes their shadow as faint as they are. *Shadows*, its keys and the variable `shadow` are only about the round one. The texts of both say so in the 22 languages.

**Limits**

- Each copy is drawn once more, for its shadow, as before 57.3. To leave a form out there is its own shader shadow option.
- The shadows of several copies in one place do not add up, as all of them have the same pattern: the one of the least see-through is seen.
- With the dithering off, or a pack that does not take it, a faint copy casts a whole shadow.
- A copy also has what did not move, so its shadow falls on the actor there. It went away in 57.17.

**Checked outside the game:** it was compiled, and the languages have the same keys. The shadows only run in the game.

### 57.17 Only what moves leaves copies ✅ (2026-12-27)

**Closed:** the user saw it working in the game (2026-12-28). The list below, if there is one, was not gone through step by step.

**Asked for by the user:** with a single limb in motion the copies were of the whole form. What stood still was drawn right where the form is, and with a shader pack that left marks in its light and its shadows. Only what goes over the *Tolerance* has to leave copies; to copy some limbs and no others there is the choice of *Limbs*.

**Cause:** how far each limb went was measured, but only the one that went the furthest was kept, and it told the opacity of the whole copy (`TrailLimbTravel`).

**How it is now**

- **By limb and by copy.** `CopyMoves` tells, for each copy, how much each limb counts since the moment it shows, and `CopyReach#moved` leaves the rest out through what the Limb scope already had: the pose, the body parts, the armor, the items and the bones of a mob. What is not shown is not drawn, nor in the shadow map. When everything moves nothing is filtered, and the copy is drawn as before.
- **The rule is the one of the smear** (`MotionMoves`). All that hangs from a limb is one thing with it; how fast it goes is seen from the form, and the form from the world (or what *Motion that counts* says); what hangs from something fast goes with it. A limb of its own in *Limbs* is looked at from the world, as a chosen limb of a smear. A limb counts by its fastest moment between the copy and what it is a copy of, looked at four times in a tick.
- **The sizes** of the limbs are the ones of the last frame of the actor (`MotionShape`), body parts and items among them, so what is long is fast at its end. In the very first frame a limb is taken for a box of half a block.
- **A body part** goes with the limb it hangs from, or by what it does itself.
- **Under a Trail or an Array** the copies those make are whole, and the ones of the smear are told from each of them. The Trail and the Array show what they did.
- **Size of the last copy:** when only some limbs are seen each one changes around its joint. When all the form is, around its origin, as before.
- **The round shadow** is not repeated under a copy that is not whole.

**Whole as before:** with *Hide when still* off, with a direction by hand, and in the preview of the form editor, which does not know the motion.

**Limits**

- A mob cannot have limbs of different opacities: each one is there or not, and all of them have the opacity of the fastest. So do the armor and the items of a model, which do not fade with their limb.
- When the copies are further apart than the *Time window* of the smear, a film looks at the time in between more coarsely, and a very short motion there can be missed.

**Checked outside of the game:** 7,915 checks with an actor made of bones: a punch, also of a runner, a dash, a run, a slow arm, a turn of the torso, an item by itself, chosen limbs, sizes, a Trail on top, a hold of a Step, and 4,000 random moves against their exact speed. With 16 copies, 0.5 ms in a frame, less what is no longer drawn. The 38 checks of the project pass. The drawing was only compiled.

**To see in the game,** without a shader pack and with one:

- [ ] A punch with 4 copies: only the arm, with its forearm, its sleeve and what it holds. No marks on the body.
- [ ] The actor with the tree that spins, dashes and stops: the copies come in and go away little by little.
- [ ] A tree in the hands that moves by itself. An armor, and an item in each hand.
- [ ] A zombie that hits, a structure and an image with copies. An emoticon.
- [ ] *Size of the last copy* at 0.5 with a punch and with a dash.
- [ ] The same as a morph. A Smear with copies inside of a body part, and under a Trail.
- [ ] Dragging the film and playing it give the same copies.

## 58. Copies that go with the smear (2026-12-28)

Asked for by the user after trying the copies, and compared with BBSVFX before writing it (its code was read, none was copied). Nobody else has used the modifier yet, so nothing old is converted.

| Phase | What | State |
|---|---|---|
| CP3 | The copies share the *Time window* | ✅ |
| CP4 | A tolerance of their own | ✅ |
| CP5 | *Size of the last copy* in X, Y and Z, and the limit of Motion Lines in its guide | ✅ |

**Decided**

- `copies` stays as it is: 1 is one real copy besides the form. It is hard to see because it is also the last one, whose opacity is 0.1 by default. That default stays too.
- Motion Lines go on leaving from the form as it is posed, and not from what a Smear stretched: *Gap* takes them out of it. (They can since section 62, by their order.)
- Not taken from BBSVFX: its 16 faint copies between the solid ones (ours are stretched along the way, and each copy is one more draw), and the loss of color towards the last copy, which can be an option later.

### 58.1 CP3 ✅: the copies share the time window, as it is in the code

**What was wrong:** the copies were a fixed number of ticks apart (`copy_delay`), whatever the window was. With a window of 0.2 the smear was over at once and 5 copies went on for 5 ticks.

- **`copy_reach` takes the place of `copy_delay`:** how far back the last copy is, in time windows, 1 by default. Copy *k* of *n* is `window * reach * k / n` ticks behind, as in BBSVFX (the times are the ones of 58.7 now). More copies are closer together, and not further behind.
- It is keyed and exposed to the rules, as the other one was. A `copy_delay` of a film from before is not read, nor are its keyframes.
- **Copies less than a tick apart are not dimmed.** *Hide when still* let a copy be complete only from 0.27 blocks away from the form, so with a window of 0.2 they were almost gone. That distance is now as many times shorter as the copies are closer than a tick (`SmearCopyPlan#settings`), and `MotionMoves` no longer counts less what is closer than the first moment it looks at.
- The old menu (*Change copies...*), of a Trail and a Variables modifier, keeps its *Separation* in ticks.

**Limits**

- Each copy has its own smear, which goes one window further back than the copy.
- Under a Step Interpolation the smear looks back one whole step at least, and the copies do not: with a window shorter than the step they are only there right after each change. Raise the *Reach*.

**Checked outside of the game:** the time of each copy with windows of 0, 0.2, 2 and 6 ticks, 1, 4 and 8 copies, and a reach of 1 and 2; the opacity at several speeds and separations; steady, still and stopped motion. The 39 checks of the project pass and the 22 languages have the same keys. The drawing was only compiled.

**To see in the game**

- [ ] A punch with 4 copies and a window of 0.2, 2 and 6: the copies come and go with the smear.
- [ ] The same with 1, 4 and 12 copies: they get closer together, and the last one stays where it was.
- [ ] *Reach* at 0.5, 1 and 3. Keys on it and on the *Time window*.
- [ ] A stop after a dash: the copies go away one by one, with no jump. With a shader pack too.

### 58.2 CP4 ✅: a tolerance for the copies, as it is in the code (2026-12-28)

Since 57.17 the copies show what goes over the *Tolerance* of the smear. Now they can have another one: a smear for any motion and copies only for the fastest hits, or copies of something too slow to smear. BBSVFX has nothing like it.

- **`copy_own_tolerance`** (stored, off by default): off, nothing changes. On, `SmearModifier#moves` gives `CopyMoves` the same motion with the other tolerance (`MotionSettings#withTolerance`). The smear itself is not touched.
- **Its values** are the ones of the tolerance of the smear, with the same defaults: `copy_tolerance_by` (stored), `copy_min_speed`, `copy_speed_fade`, `copy_min_turn`, `copy_turn_fade` (keyed and exposed to the rules).
- **Rows and tracks** are only there when they do something: with copies, *Hide when still* on, no direction by hand, and the ones of the speed or of the rotation by *Measured by*. The tracks are in the group of the copies.
- What a tolerance looks at is asked to `MotionTolerance.By` (`usesSpeed`, `usesTurn`), and the strip that chooses it is made in one place (`UIMotionModifierPanel#toleranceStrip`).

**Limits**

- The values are the same for all the limbs. By limb would be an extension.
- As before, a copy looks at the fastest moment since the time it shows, so after a stop they go one by one. The keyed values are read at the present for all of them.

**Checked outside of the game:** which tolerance is used with each option, the tracks that are shown, and saving. The 39 checks of the project pass and the 22 languages have the same keys. The panel and the drawing were only compiled.

**To see in the game**

- [ ] A slow swing and a punch, with a minimum of the copies between the two speeds: both smear and only the punch leaves copies.
- [ ] A minimum under the one of the smear: copies of something that does not smear.
- [ ] A head that turns, by rotation. Keys on the minimum speed of the copies.
- [ ] The rows and the tracks come and go with *Own tolerance*, *Measured by*, *Hide when still* and *Manual direction*.

### 58.3 CP5 ✅: the size of the last copy by axis, as it is in the code (2026-12-28)

- **`copy_scale_x`, `copy_scale_y` and `copy_scale_z` take the place of `copy_scale`**, keyed and exposed to the rules, 1 by default. A `copy_scale` of a film from before is not read, nor are its keyframes.
- The size goes through as one number for each axis: `SmearCopyPlan`, `CopyInstance#withScale`, `CopyLimbDeltas#scaled`, and `CopyGenerator#lastSize` for `CopyMoves`.
- **`UIAxisRow`** is the row of the three fields, with the colors of the axes. With Space held **while one of them is dragged** all three take its value, and Space does not play the film meanwhile. Typing a value changes only that one. Any other panel can use it.
- With it a copy can be long and thin, as the *stretch* of BBSVFX does (longer in Y, thinner in X and Z), but with each axis apart.

**Limits**

- When all the form is seen in a copy the axes are the ones of the form. On a limb by itself they are the ones of its bone: in *Hide when still*, a dash gets taller with Y and a punch gets a longer arm.
- With an axis at 0 the last copy is flat, and a limb by itself in it changes around the origin of the form and not around its joint.
- As before, it does nothing on the limbs of a mob, and on the whole mob it does.
- **Motion Lines** leave from the form as it is posed, not from what a Smear stretched. It is in the limits of its guide.

**Checked outside of the game:** the size of each copy by axis, on the form and on a limb, in time and by hand, and saving. The 39 checks of the project pass and the 22 languages have the same keys. The panel, the Space key and the drawing were only compiled.

**To see in the game**

- [ ] A dash with 4 copies and a size of 0.5, 2, 0.5. The same with a punch.
- [ ] Dragging a field with Space and without it. Space with no drag plays the film, as always.
- [ ] Keys on one axis, in the timeline and in the panel.
- [ ] With *Hide when still* on and off, and with a shader pack.

### 58.4 The first copy was under the form ✅ (2026-12-28)

**Seen by the user:** 0 copies and 1 looked the same, also with the opacity of the last copy at 1.

**Cause:** the smear of the form goes back over the whole *Time window*, and the copies were shared out over that same time. With a reach of 1 the only copy was right at the end of that smear, which covered it, and more copies were all inside of it. BBSVFX can put them there because it does not stretch the form along its way. Section 58.1 copied the times and missed that.

**How it is now**

- **The copies start where the smear of the form ends** (changed in 58.7: only the last one is counted from there)**:** copy *k* of *n* is `window * (behind + reach * k / n)` ticks back. `behind` is the part of its way the smear takes behind the form, `amount * (1 - lead)`, with an amount of 1 at most (`SmearModifier#smearBehind`). With no smear, or one that is all in front, they start at the form.
- In the planner of the copies it was `TrailHost#gap`, gone in 58.7.
- With a direction by hand the same: the last copy is one whole direction past the end of the smear.

**Limits**

- An *Amount* over 1 can still reach the first copies, as they do not wait longer for it: raise the *Reach*.
- They are apart by what the form moves in that time. With a very short window (0.2) something slow is still nearly over itself: raise the *Reach* too.

**Checked outside of the game:** 72 mixes of window, copies, amount and lead: every copy is behind the end of the smear. The maximum separation, a direction by hand and a form that stands still. The 39 checks of the project pass.

**To see in the game**

- [ ] A dash with 0 copies and with 1, opacity of the last copy at 1: the copy is seen behind the smear.
- [ ] The same with a window of 0.2, 2 and 6, with 4 copies, and with a direction by hand.

### 58.5 A reach of 0, and what the ranges say ✅ (2026-12-28)

- **With a reach of 0 the copies are on the form.** Since 58.4 they stayed at the end of its smear. Under 1 that end comes closer with the reach (`behind * min(1, reach)`), so there is no jump; from 1 on nothing changes. With *Hide when still* on they are not drawn there, as they have not moved away from the form. A direction by hand has no reach.
- **The two ranges of the copies have a tooltip of their own.** They changed the opacity and not the distance, until 58.6.

**Found, and solved in 58.6:** the opacity of the copies changed by itself in two more places than the range, also with the range at 0 and the opacity at 1. A copy fades over the last 0.25 blocks of way before the place where the form stopped (`TrailThreshold`, less when the copies are closer than a tick), and over the quarter of a tick between two moments that are looked at (`MotionMoves#since`).

### 58.6 The speed tells how far the copies are, and not their opacity ✅ (2026-12-28)

**Asked for by the user:** with the opacity at 1 and a range of 0, the copies still went see-through after a sharp stop. The opacity has to be the one that is set.

- **A copy is there or not.** Its opacity is *Opacity of the last copy*, times the envelope and the entry time. The fade by distance is a cut now (`SmearCopyPlan#settings`), and a limb that `CopyMoves` shows is shown whole.
- **The range tells the distance.** A copy is as much of its way behind as its fastest moment counts for the tolerance (`TrailHost#away`, 1 for a Trail): at the minimum it is on the form, and with the whole range over it, at its place. So copies leave the form as it gets faster and go back to it. With a range of 0 they are at their place at once.
- `CopyMoves` measures it (`CopyPace#fastest`) and goes to the generators in `CopyEnvironment#pace`, so it is made before the copies are planned. The films already know the past of the moments in between.
- It holds for the tolerance of the smear too, when the copies have none of their own.

**About the limbs:** a copy is one moment of the whole form, so all its limbs are as far back in time. How far each one is in space comes from how fast it goes: in a spin the hands are further from the form than the shoulders. The time is told by the fastest limb the copies show.

**Limits**

- A limb that goes over the minimum when another one is already fast comes in at the distance of that copy, and not from the form.
- Without the motion (the preview of the form editor), with *Hide when still* off or with a direction by hand, the copies are always at their whole distance.

**Checked outside of the game:** four motions (sharp and eased, with and without a range) at 20 frames per tick: the opacity is always the one that is set, and a copy comes and goes at 0.13 blocks of the form at most, when they get up to 3.65 blocks away. The 39 checks of the project pass. The renderers were only compiled.

**To see in the game**

- [ ] A spin that stops at once, opacity of the last copy at 1: the copies reach the form and are gone, never see-through. The same with a shader pack.
- [ ] A dash that speeds up little by little, with a range of 0, 0.5 and 2: the copies leave the form sooner or later.
- [ ] A punch while the body stands still, and one while it turns. A morph.
- [ ] A Trail and an Array: the same as before.

### 58.7 The hole between a fast spin and its first copy ✅ (2026-12-28)

**Seen by the user:** with the film paused in a fast spin there was a hole between the form and copy 1, wider than between the copies.

**Cause:** 58.4 started the copies where the smear of the form ends if it takes its whole way. In a turn it does not: it never goes past half a turn, and in Simple it is a straight stretch. With a window of 2, a spin of 125 degrees per tick had its smear end at 123 degrees and its first of 4 copies at 313.

**How it is now**

- **The copies are spread evenly from the form to the last one.** The last one is where it was, `window * (reach + behind * min(1, reach))` ticks back, and copy *k* of *n* is at `k / n` of that (`SmearModifier#copyDelay`). A single copy is still past the smear.
- *Maximum separation* is counted from the form too, so it closes the hole as well as the space between copies.
- With a direction by hand the same: they are spread evenly along it and once more past its end.
- `TrailHost#gap` is gone.

**Limits**

- In a slow or straight motion the smear can cover the first copies. The last ones are past it.
- In a very fast spin two copies can be more than a turn apart, and in a pause they look as if they were anywhere: a shorter window, more copies or a *Maximum separation*.

**Checked outside of the game:** 216 mixes of window, copies, reach, amount and lead: from the form to the first copy there is the same time as between the others. The maximum separation, and a direction by hand. The 39 checks of the project pass.

**To see in the game**

- [ ] The spin of the film test3, paused, with 4 and 12 copies: no hole after the form.
- [ ] The same with a *Maximum separation* of 0.5. A dash with 1 copy: it is still seen behind the smear.

## 59. The end that is held was twisted ✅ (2026-12-28)

**Seen by the user:** in Curved, a player that spins with a tree lying in front of him. The trunk followed the curve, but its base was deformed, wide as a bell.

**Cause:** since section 45 what is held is half way between its own curve and the one of who holds it, **at the distance of each point**. The player bends all he does in half a block, and the base of the tree is right there: it copied that. In a spin of 150 degrees in the window it went from 59 to 79 degrees behind in 0.2 blocks, and its corners, which are further from the pivot, were more behind than its middle. Any body part that starts next to the body and goes much further had it, and not only a structure.

**Now it takes one amount from who holds it,** the one at the place it is held by, and from there it goes on by its own curve to its tip: `held + (1 - held) * own` (`SmearSpan#reach`). The place it is held by is the one of its boxes nearest to its origin (`SmearSpan#holdOf`).

| A tree held at 0.63 blocks, 150 degrees in the window | Base | 0.2 blocks on | 0.9 | 3 | Tip |
|---|---|---|---|---|---|
| Degrees behind, before | 59 | 79 | 86 | 109 | 141 |
| Now | 60 | 62 | 70 | 99 | 139 |
| Width of the trunk (1 at rest), before | 1.31 | 1.18 | 1.06 | 1.16 | 1.24 |
| Now | 1.02 | 1.03 | 1.08 | 1.19 | 1.28 |

**As before:** Simple, a straight line, and what hangs from something the same modifier does not change. The base is still not as far behind as the hands (section 45).

**Limit.** Something held right at the pivot starts from nothing there, so it bends later than before.

**Checked outside of the game:** seven things held at several places (a tree, a pole of 30 blocks, a small block, a sword) in spins of 25, 75 and 150 degrees, before and after. The 39 checks of the project pass. The drawing was only compiled.

**To see in the game**

- [ ] The film test3: the player that spins with the tree, with a window of 0.2 and of 1. The base is straight, and nothing opens between the blocks of the trunk.
- [ ] *Dissolve* on it, and copies. A sword and a block in the hand, in a swing and in a spin.

## 60. Motion Lines leave from the side of the form, also with no gap ✅ (2026-12-28)

**Seen by the user:** with *Gap* over 0 the lines left from behind the form, and at 0 they jumped forward, into it. The order in the stack made no difference.

**Cause:** it was made so. At 0 a line started at its place inside of the form, and with anything over 0 *Gap* was counted from where it comes out. From 0 to 0.001 the start of a line went up to the whole depth of the form: 0.5 blocks in a player and 6 in a tree that dashes lengthwise.

**Now** it is always counted from where the line comes out (`MotionLineTracer#line`), so 0 is right at the form and nothing jumps.

**What changes at 0:** the lines do not start inside of the form, so they are shorter by that part, and one that never comes out of it is not there.

**As before:** they leave from the form as it is posed, whatever a Smear does to it and wherever each one is in the stack. A Smear Frames above them could take their start along with it, which would give the order a meaning: noted as an idea, and made in section 62.

**Checked outside of the game:** the start of 200 lines with a gap of 0, 0.001, 0.1 and 0.5, on a player and on a tree. The usual 9 lines cost the same, and 100 of them in a spin of a model with 60 bones went from 0.53 to 0.85 ms. The 39 checks of the project pass. The drawing was only compiled.

**To see in the game**

- [ ] *Gap* from 0 up, little by little: the lines go away from the form with no jump. A player, the tree and an item.
- [ ] Films with lines at 0: they start at the side of the form.
- [ ] A manual direction on a still pose.

## 61. The lines of a structure are spread along it ✅ (2026-12-28)

**Seen by the user:** the leaves of a tree had motion lines and its trunk did not, as if solid blocks could not have them.

**Cause:** they can, but every block had the same chance. The tree of the mod has 51 leaves and 3 logs, one of them under the leaves: with the usual 9 lines the part of the trunk that is seen had 0.3 of them, and none at all with 72 % of the seeds.

**Now** a line chooses a place along the longest side of the structure first, and then one of the blocks that are there (`StructureMatter#getSlices`). Only the ones with a side that is seen count, and the ones with more of them more often. What covers a side is a whole block that is shown. BBSVFX has no lines on structures, but it spreads the ones of a limb along it in the same way.

| With the real blocks of the tree | Before | Now |
|---|---|---|
| Lines of 9 on the trunk that is seen | 0.3 | 3 |
| Seeds with none on it | 72 % | 3 % |

**What changes:** the lines of a structure are in other places with the same seed, and the biggest part of it has fewer. Other forms are as they were.

**Limits**

- In a spin the lines of what is near the pivot are still shorter: each one follows the way of its own place.
- A long and thin part that lies across the longest side is one slice of it, with the lines of one.

**Checked outside of the game:** the tree, one log, only air, 40 loose slabs and a house of 35,100 blocks, with the blocks of the game: always a block that is there. The slices of the house take 7 to 12 ms, once for each change of what is shown of it. The 39 checks of the project pass. The drawing was only compiled.

**To see in the game**

- [ ] The tree of the film test3: brown lines from the trunk with *Average of the texture*.
- [ ] A structure that is revealed little by little, with lines: the frame rate.

## 62. Motion Lines that leave from the smeared form, by their order in the stack ✅ (2026-12-28)

Asked for by the user, after sections 58 and 60.

| Order in the list, from the top | The lines leave from |
|---|---|
| Smear Frames, then Motion Lines | The form as the smear draws it |
| Motion Lines, then Smear Frames | The form as it is posed, as until now |

It is what the order means for every modifier: each one works on what the ones before it left.

**How it is made**

- The walk of the stacks says what came before each modifier (`ModifierCapability.Pass#visited`), and each entry of `MotionLinesTable` keeps it (`before`).
- `FormGeometry#chainsOf` gives the shape only those modifiers make. When they are all the ones that change it, it is the very same shape the form is drawn with; if not, another one is prepared, once for each Motion Lines.
- `MotionLineShape` moves the point of the side a line comes out of, by the same maths as the faces (`GeometryDriver#place`). So it works for Curved, for Simple, with *Squash* and with irregular ends, and nothing in it knows of a Smear.
- **From there the line goes on along the way of that point** (`MotionLineTracer#smeared`). A curved smear leaves it right on that way. Simple leaves it somewhere else in a turn, and the line gets to the way little by little.
- **It is as long as it was before.** The way is followed further back by as much as the smear takes, or with the same *Time window* in both there would be nothing left of it.
- `gap` counts from the side of the smeared form.

**What changes in a film of before:** one with the Motion Lines under a Smear Frames.

**Limits**

- When a motion starts or stops, the smear covers all of the way there is. Lines with a *Time window* as long as the one of the smear, or shorter, get very short then: theirs has to be longer. By default it is (4 ticks and 2).
- A Smear in the *Limbs* scope that takes a body part along with the limb: the lines a Motion Lines gives to that body part as a form of its own only follow it when every smear is before them, or do not follow it at all in Simple.
- It goes by the bone a line starts in. One that comes out through another limb, which moves in another way, can leave from a little off it.

**Checked outside of the game:** a player with a tree, seen from above, in a spin and in a dash, in both modes and orders, also with the same window in both. After the smear each line starts at 0.012 blocks of the drawn side at most, as long as before it; before the smear they are as they were. 100 lines take 0.24 ms instead of 0.15. The 39 checks of the project pass. The renderers were only compiled.

**To see in the game**

- [ ] The film test3 with the two orders: moving Motion Lines over and under the Smear in the list changes where the lines start.
- [ ] Curved and Simple. The tree, an item in the hand, a mob, an emoticon.
- [ ] Two smears with the lines between them. A muted smear over them: as if it was not there.
- [ ] A Trail and copies of the smear: each copy with its own lines. *Gap*, and a direction by hand in both.
- [ ] A punch in the *Limbs* scope, in its first ticks and when it stops.

## 63. Values with one number for each axis ✅ (2026-12-28)

Both modifiers were looked through for what could have X, Y and Z, as the size of the last copy has. The user chose two:

| Phase | Value | What for |
|---|---|---|
| AX1 ✅ | *Spread* of the Motion Lines | Lines in a band, in a thin column, or open to the sides |
| AX2 ✅ | *Strand width* of the Smear Frames (`noise_scale`) | Bands, vertical strips or thin sheets at the ragged end. Only in Curved |

**Left with one number:** *Squash* already goes by where the form moves, so an axis would do nothing at times and change along a turn. *Amount* and the lengths would turn the direction away from the way. *Lead*, *Gap* and the reach of the copies go along the way or are time. The width of a line is the one of a flat ribbon, and the dissolve goes by pixels.

### AX1. Spread

- `spread_x`, `spread_y` and `spread_z` take the place of `spread`: keyed, exposed to the rules, and by limb. A `spread` of a film from before is not read, nor are its keyframes.
- The axes are the ones of the form. For a chosen limb they are the ones of its bone (`MotionLines#axesOf`), so they turn with it.
- The panel has them in one row (`UIAxisRow`): with Space held while dragging, the three change. In the values by limb they are one thing to mark.
- On the axis it moves along, a value between 0 and 1 hardly shows: a line leaves from the side of the form in any case.

**Checked outside of the game:** each axis alone, on a form and on a limb that is tilted; the same number on the three is the same as before. The 39 checks of the project pass. The panel was only compiled.

**To see in the game**

- [ ] The row in the panel, with Space held, and its tracks and keyframes.
- [ ] Y at 0 on a player who runs: all the lines at half its height.
- [ ] An arm in the *Limbs* scope with one axis at 0, while it turns.

### AX2. Strand width

- `noise_scale_x`, `noise_scale_y` and `noise_scale_z` take the place of `noise_scale`, keyed and exposed to the rules. A `noise_scale` of a film from before is not read, nor are its keyframes. It is not a value by limb, as it was not before.
- The axes are always the ones of the limb at rest, as the pattern is stuck to it: also in the Form scope, and with the limb bent.
- **An edge is cut by the width there is along it** (`SmearNoise#along`), so wide bands do not cost what thin strands do. What is stuck to a limb goes on by the narrowest of the three. A form with too many faces has a least size, as before, on each axis.
- The panel has them in one row, as the spread, and only in Curved.

**Checked outside of the game:** with the same number on the three, 16,000 points and 1,600 edges of 400 poses, in a dash and in a spin, are the same to the last bit as with the code of before. With other numbers, bands, vertical strips and thin sheets, and the cuts do not change in 3,000 poses. The 39 checks of the project pass. The panel was only compiled.

**To see in the game**

- [ ] *Irregularity* at 1 in Curved, with 16, 1 and 16: horizontal bands. With 1, 32 and 1: vertical strips.
- [ ] The same on a limb that bends, and with an image stuck to the face.
- [ ] The row goes away in Simple, and so do its tracks.

## 64. The pattern of the dissolve can be laid in other ways (2026-12-29)

The holes of the dissolve were always spots alike. The user wants to move, turn and stretch their pattern, so they can also be lines that tell the speed.

| Phase | What |
|---|---|
| DP1 ✅ | The pattern and its values |
| DP2 ✅ | The panel (a grid of position, rotation and scale, the toggle and the stagger), the tracks, the variables and the texts in 22 languages |
| DP3, optional | Align it to the motion. The picture would be made again in each frame, and the pattern could flicker |

### DP1. The pattern, as it is in the code

- **`SmearPattern`** takes the middle of each block to its place on the noise. The blocks are the ones of before: each one looks at a single place and is there or gone as a whole, so no pixel is cut and no shader changes. `SmearDissolve` has one, and it is part of the key of the picture.
- **Values**, on the axes of each limb: `dissolve_position_*` in texels, `dissolve_rotation_*` in degrees, `dissolve_scale_*` in blocks, and `dissolve_stagger_*`. All of them can be keyed. They are one for the end of the smear and for *Copy dissolve*, and not by limb.
- **The stagger** slides each row its own way, or all the lines would end at the same places, as bricks. One axis goes after another (X, Y, Z), so what slid along one is not broken by the next. 1 is up to one cell.
- `dissolve_auto_stagger` (stored, not keyed, on by default) adds `1 - 1 / scale` to the stagger of each axis, so the lines can be keyed to run and are never bricks to start with. It does not go by the longest axis: the pattern jumped when another one was.
- **How deep a block is does not count**, as before, so a skin and the clothes over it lose the same blocks. For that, the position along the axis a face looks at does nothing on that face.

**Limits**

- On the faces a line points at, only its end is seen: spots.
- A scale under 1 hardly shows, as nothing is smaller than a block; it is 0.1 at least.
- With a key on any of these values the picture is made again in each frame, as with *Block size*.

**Checked outside of the game:** with the values by default, 800,000 blocks and 8 pictures are the same to the last bit as with the code of before, and a film of before has that pattern. With 300 random patterns, the picture of a box has the same tiles, blocks and spots. From a stretch on X to one on Y, what changes in a step gets smaller with the step, down to a row of blocks. A block takes 51 ns, and 31 with the pattern by default. The 28 checks of the project that need nothing of the game pass.

### DP2. The panel and the tracks, as they are in the code

- **`UISmearPatternRows`** has the rows, at the end of *Ragged ends*: a grid with the icons of a transform (position, rotation, scale), and the stagger, under the switch of the automatic one. With Space held while dragging, the three axes of the scale or of the stagger change.
- **`SmearModifier#PATTERN_PARAMS`** is the only list of the 12 values: the panel, the names, the variables and the track group go by it.
- The tracks are in a group of their own, *Dissolve pattern*. At first the stagger was hidden, and did nothing, while it was automatic; the user asked for the two to add up.
- All of them are exposed to the rules. 21 texts in each of the 22 languages. No native speaker has reviewed them.

**Checked outside of the game:** the 12 tracks are there with the automatic stagger and without it, the two staggers add up, the same keys in all the languages, and the 28 checks of the project that need nothing of the game. The panel was only compiled.

**To see in the game**

- [ ] The grid in the panel, its icons and tips, and the stagger with the toggle on and off.
- [ ] The group of tracks, and a keyframe of each row from the panel.
- [ ] The same with another language.

- [ ] X at 8 on an arm and on the body, with and without the automatic stagger.
- [ ] The stagger keyed from 0 to 10, and the rotation of a stretched pattern.
- [ ] Copies that dissolve, with clothes and armor, and a structure. With a shader pack too.
- [ ] A film of before with a dissolve looks the same.

## 65. The copies were not the same each time after a sharp stop ✅ (2026-12-29)

**Seen by the user:** after going back in the timeline, a form that stops at once had no copies at times with a *Time window* of 0.2 to 0.4, and with 1 they flickered before they went away. Each time it was played they did it in another way.

**Two causes**, tried with a dash that stops, its frames falling at 300 different moments:

- **After a jump (the past is worked out) they went away too soon.** How far back a copy is goes by the fastest moment it saw, which is looked at in steps of a quarter of a tick. The step where it stops is slower than it went, and the copies came back to the form by that. With a window of 0.2 at 60 frames in a second, 48 % of the stops showed none.
- **Playing (the past is what was drawn) they were still there when they were already on the form**, for about a frame. What was between the last frame before the stop and the first one after it was blended, so the stop was somewhere else each time, and the copies are planned before the frame is drawn, with the last one as their present.

**How it is now**

- `MotionMoves#fastest` counts one step more, the one with all the speed. *Which* limbs a copy shows does not change.
- **The whole ticks are exact.** What a film moves goes straight from one tick to the next, so it stops on them. When a frame goes past one, the film is evaluated there, once in a tick, and that moment goes with what was drawn (`FilmMotion#passTicks`, `MotionRecord#join`). When the past is worked out, the ticks are among its moments (`MotionBakes#moments`). The way of the limbs looks at them too.
- The bones of a model with physics are not joined, as the physics cannot be worked out: they go on as they were. Neither is an actor anchored to another one, or one that a player controls.

| Frames with copies after the stop, 60 per second | There should be | Before, after a jump | Before, playing | Now, both |
|---|---|---|---|---|
| Window 0.2 | 1.20 | 0.52 | 1.20 | 1.19 |
| Window 0.4 | 2.40 | 1.92 | 2.40 | 2.39 |
| Window 1 | 6.00 | 5.65 | 5.53 | 5.97 |

Before, playing, there were from 0.4 to 1.4 copies on the form in each stop; now none.

**Limits**

- **A very short window lasts very little.** With 0.2 and a *Reach* of 1 the last copy is 0.4 ticks behind: 20 thousandths of a second, one or two frames at 60, and none in 40 % of the stops at 30. For it to be always seen: a longer window or more *Reach*.
- A key that is not on a whole tick can still stop between two frames.
- Outside of a film there is nothing to evaluate, so it is as it was.

**Checked outside of the game:** the table, with the classes of the mod, at 30, 60 and 144 frames, 300 stops each: playing and after a jump give the same copies in every frame, and none comes back once it is gone. The 28 checks of the project that need nothing of the game pass. `FilmMotion` was only compiled.

**To see in the game**

- [ ] The dash that stops, with windows of 0.2, 0.4 and 1: played several times, and after going back in the timeline.
- [ ] A limb that stops at once (a punch), and a model with physics.
- [ ] The frame rate with several actors with a Smear.

## 66. Review of both modifiers, and of the dissolve pattern ✅ (2026-12-29)

Asked for by the user after section 65. The code of both was read, and tried with motions at random: dashes, spins, punches, swings, sharp turns, starts and stops, looking for what jumps from one frame to the next or is not a number (nothing was).

**Found and solved**

| What was seen | Cause | Now |
|---|---|---|
| In a sharp turn of 90 to 135 degrees the smear, its copies and the lines flickered between two shapes | The turn fell inside of a step of the way, and it was found in some frames and not in others | In a film the whole ticks are samples of the way too (`FormMotion`), so the turn is always between two steps |
| With a *Lead* over 0.5 the smear in Simple was gone at once a quarter of a tick after a stop | The way ahead was told by the last step, where nothing moved: a division by zero | It is told by a tenth of the way at least (`MotionCurve#at`) |
| Nothing seen, found by reading: in Curved with *Squash*, an item taken or left could keep the old shape while nothing else changed | The middle of the piece across its way was not in the key of the mesh | It is (`SmearCurve#key`) |
| A little work for nothing: with a direction by hand and no copies the film was evaluated once in a tick (since section 65) | | It is not |

How far a corner goes away and comes back in a turn, in blocks, with the window and the amount by default at 60 frames in a second:

| Turn | Simple, before | Now | Curved, before | Now |
|---|---|---|---|---|
| 90 | 0.55 | 0.09 | 1.64 | 0.09 |
| 135 | 0.48 | 0.28 | 0.80 | 0.15 |

**The dissolve pattern (DP1 and DP2):** nothing wrong was found.

**Limits that are left**

- With an *Amount*, or a *Length* of the lines, over 1, a turn that leaves the window still makes them jump once: what goes on past the way follows its last half, and that is another direction then.
- With an *Amount* of 3 and a *Lead* of 1, something that spins and dashes goes some blocks ahead for a moment when it stops.
- In a Curved smear a turn of less than 90 degrees changes its leading side at once, as before.
- Outside of a film the whole ticks are not known, and it is as it was.

**Checked outside of the game:** the numbers above; the stop of section 65 gives the same; the 28 checks of the project that need nothing of the game. The drawing was only compiled.

**To see in the game**

- [ ] A dash that turns a corner of 90 degrees, in both modes, with copies and with Motion Lines.
- [ ] A dash that stops with a *Lead* of 0.75 and of 1.
