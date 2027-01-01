# Scene tools — blueprint (ST1 to ST6)

> **Status:** approved (2026-12-28). All phases are done (ST1 to ST6). Markers, paths, links between actors and motion from sound. The idea comes from Mine-imator Community Build (`MICB-RUST-DEV`, MIT); nothing is copied from it. Unlike [mineimator-tools-blueprint.md](mineimator-tools-blueprint.md), this is for CML itself. The import only gains from it at the end (ST6).
>
> **Since 2027-01-01 the paths that are followed by an anchor and the links between actors are constraints** (Follow Path, Look At and the three Copy): see CN7a in [constraint-modifiers-blueprint.md](constraint-modifiers-blueprint.md). What this document says of `Form.pathProgress`, `ActorLinks` and `LinkResolver` is history.

## 1. Problem

- **Markers.** A film has no notes on its timeline.
- **Paths.** Only the camera has a path (`PathClip`). An actor that goes along a curve needs a keyframe for each turn, and changing the curve means doing them again.
- **Links.** An anchor makes an actor a child of another one. It cannot only look at it, or take only its height, or only half of its turn. `Look at` in the menu of the replays writes keyframes once. IK only reaches what is in its own model.
- **Sound.** Nothing can move with a sound.

## 2. Findings

Read in the code of CML, MICB, BBS FS and BBS 2:

- **All anchors go through one place.** `AnchorResolver` (pure) is what the world, first person, the camera (`TrackerFrame`, `TrackerTransforms`), the copies, the past of the motion modifiers, the fluids and the editing of keyframes use. `FilmAnchorResolver`, `FilmAnchorSampler` and `PovAnchorSource` only give it matrices. What is added there is the same everywhere.
- **It already handles** chains, cycles, missing actors, blending between two anchors, only the place (`translate`) and without the size (`scale`).
- **The curve is written.** `MineimatorPath` (our code) has points at the same distance, turn around the curve, size, open or closed, smooth or straight. `MineimatorTubes` makes the tube and the band. Both are in the converter, and what they make is baked.
- **IK takes a target from outside.** `ModelIKRuntime` reads `ModelForm.ikTargetOverrides`, in the space of the model.
- **Loudness is written too.** `MineimatorVisualizer` measures a sound 60 times a second. `SoundManager` reads the files.
- **Modifiers do not know the sounds of the film.** `ModifierEnv` has the tick and the keyframes only.
- **BBS FS and BBS 2 have markers**, each with `tick`, `color` and a name (`title` in FS, `label` in BBS 2). Both converters drop them. MICB has them too, and the import does not read them.
- **The panels are full.** `UIFilmPanel` (1483 lines) and `UIClips` (992) are over the limit of the rules: what is new goes in classes of its own.

## 3. Phases

Each one compiles, is checked and is a commit of its own.

### ST1 — Markers

| Class | Role |
|---|---|
| `film/markers/FilmMarker`, `FilmMarkers` (new) | `tick`, `name`, `color`; kept in order. `Film.markers` |
| `ui/film/markers/FilmMarkerRenderer` (new) | The flags on the ruler and a thin line down the tracks, for the clips and for the keyframes |
| `ui/film/markers/FilmMarkerActions` (new) | Add at the cursor, rename, color, move by dragging, remove, go to the previous and the next one |
| `FsFilmConverter`, `Bbs2FilmConverter` | Turn their markers into these instead of dropping them |

- The same markers are seen in the clips, in the keyframes and in the actions.
- What is dragged on the timeline snaps to them when snapping is on.
- They never affect the video.
- Keys: `K` adds one at the cursor, `Shift` + up or down goes to the next or the previous one. On the ruler: a click goes to it, a second one edits it, a drag moves it and the right button has the rest.
- A film without markers is saved as before.

### ST2 — Paths

A new form, **Path**. A replay with it is a curve in the world, and other actors are anchored to it.

| Class | Role |
|---|---|
| `forms/path/PathCurve` (new, from `MineimatorPath`) | Pure: the curve and the matrix at a distance along it. The converter uses this one |
| `forms/path/PathPoint`, `PathPoints` (new) | Place, turn and size of each point. Since PP1 each one has a track of its own (section 8) |
| `forms/forms/PathForm` (new) | Points, closed, smooth, detail |
| `Form.pathProgress` (new) | A track: how far along the path, from 0 to 1. More than 1 goes round again on a closed one |
| `ActorHold` (new), `AnchorResolver` | What holds an actor: its anchor and its progress. `Source.curve` gives the place on the path, put after the attachment |
| `UIPathForm`, `ui/film/path/UIPathPoints`, `PathPointPlacer` (new) | The points in the viewport, picked and moved as the bones of a model: click to add, drag with the gizmo, insert between two, remove |
| `ui/film/path/ReplayPathActions`, `forms/path/PathTrail` (new) | A path from the keyframes of a replay, and the keyframes of an actor that follows one |

- **Following is an anchor**, not a second system. Anchor to a path, and its progress track appears in the timeline. `translate` means that it does not turn with the curve, and `scale` that it ignores the size of the points.
- The speed is even: the progress is of the length and not of the points. The easing of the keyframes does the rest.
- The camera follows a path with a Tracker on an actor that follows it. `PathClip` stays as it is.
- The curve is drawn as a line only while editing.
- A menu entry makes a path from the keyframes of a replay, and another one gives the keyframes of an actor that follows a path.

### ST3 — Paths with a shape

| Class | Role |
|---|---|
| `forms/path/PathMesh` (new, from `MineimatorTubes`) | Pure: the triangles of a tube or a band along the curve |
| `forms/renderers/PathShapeRenderer` (new) | Draws the shape; the mesh is made again only when the curve or the look changes |
| `forms/renderers/utils/VaoPass` (new) | What a form with its own mesh does to be drawn, shared with the extruded form |

- None, tube or band; width, sides (with a light that goes around them, or flat), texture with repeat and offset (a track, so a band can move), color and light.
- It goes through the same drawing as the other forms: shadows, shader packs, picking and outline.

### ST4 — Links between actors

Four tracks on a replay, each with an actor, a bone, how much (0 to 1), the axes and an offset:

| Track | What it does |
|---|---|
| **Look at** | Turns to the target |
| **Copy place** | Goes where the target is |
| **Copy turn** | Turns as the target |
| **Copy size** | Has the size of the target |

| Class | Role |
|---|---|
| `forms/forms/utils/ActorLink` (new) | The value of a keyframe |
| `film/replays/runtime/LinkResolver` (new) | Pure: applies the four after the anchor, in the order of MICB (turn, place, look, size) |
| `AnchorResolver` | Calls it, with the same guard against cycles |
| `UIActorLinkKeyframeFactory` (new) | Its editor, with the picker of actors and bones that the anchor has |

- Between two keyframes with different targets, it goes from one to the other as an anchor does.
- **Keep it where it is** sets the offset so that nothing jumps when the target is chosen, as the anchor does now.
- The tracks show only when they are used; a menu adds them.
- A link that points to itself, to someone who is anchored to it, or to nobody does nothing, and the editor says why. Two actors can look at each other: each one sees the other without its own links.

### ST5 — Reach another actor

The target of an IK chain can be a bone of another actor: hold hands, take a sword, hold a wheel.

| Class | Role |
|---|---|
| `cubic/ik/IKReach` (new) | The value of a keyframe: actor, bone, offset and how much |
| `film/FilmReaches` (new) | Before drawing an actor, takes the place of the other bone to the space of its model and puts it in `ikTargetOverrides` |

- The other actor is evaluated first. If each one reaches for the other, one of them uses the pose of the other without its reach.
- **The riskiest phase**: the pose of another actor is needed before drawing this one. It is measured with many actors before going on.

How it ended:

- The track is **IK: reach an actor** (`ik_reach`), after `ik`, in the actors whose model has an IK chain. Each chain, by the bone at its tip, has its own actor, bone, amount and offset (`IKReaches`, with the `ActorLink` of ST4 inside of each `IKReach`). Between two keyframes with different actors it goes from one place to the other.
- `FilmReaches` runs once a frame, after all the actors are posed. The bone that is reached is read **with its own IK**.
- **Cost:** about 40 microseconds for each actor that reaches (99 of them, 4 ms a frame). A film where no one reaches pays about 4 microseconds.
- **Limits:** it takes the place and not the turn; only the main model of an actor reaches, not its body parts; two chains with the same target bone share one reach; what is farther than the chain is long is only pointed at; a trail or a smear shows the reach of now; an anchor or a link to a bone still sees it without its IK, as before.

### ST6 — Sound, and the import

| Class | Role |
|---|---|
| `audio/Loudness` (new, from `MineimatorVisualizer`) | Pure: how loud a sound is at each moment, whole, low, middle and high |
| `film/FilmLoudness` (new) | Which audio clips sound at a tick, with their offset and volume. The files are measured once, outside of the drawing |
| `modifiers/types/sound/SoundModifier` and its descriptor (new) | Moves, turns or sizes with the sound: source, band, smoothing, threshold and strength for each axis |
| `FilmVariablesLookup`, `film/variables/SoundLevels` | Give the loudness at a tick to the modifiers and the formulas |
| `modifiers/formula/AxisModifier` (new) | What the sound shares with Math and Replace |
| Formulas | `sound`, `sound.low`, `sound.mid`, `sound.high`, so that light, color or anything else moves with it |
| `MineimatorCurve`, `MineimatorFollower`, `MineimatorBeat` (new) | Paths, followed paths, links, markers and visualizers come as these, and not baked |

- The same tick always gives the same number, so the recorded video is the same as the preview. A recording waits for the sounds to be measured.
- What does not fit (a path whose points hang from other objects, a target inside of a model that was joined) is still baked, as now.

How it ended:

- **Each band is measured against its own loudest moment**, and one that is nearly silent stays low.
- **A chosen file** that no clip plays sounds from the start of the film.
- **In an animation state**, `sound` is read at the time of the state, as `bbs.global.*`.
- **The import records what is left.** The path, the link or the sound moves the actor, and `transform` only has the difference with the project. If that takes as many keyframes as before (for a sound, more than half), the object is baked.
- **Along a path** an actor can be up to about a pixel (1/16 of a block) off: Mine-imator does not go at an even speed.
- A sound that turns an object and sizes one of its axes at once skews it in Mine-imator. No modifier does that, so it is baked.

## 4. Not included

- Springs for whole objects, waves with their own modifier, forces for particles, 360° video, the editor of banners and light groups: each one is a plan of its own.
- Lip sync: loudness opens a mouth, it does not know the letters.
- Links from a body part or a bone: only the whole replay. A bone reaches with ST5.

## 5. Risks

- **`AnchorResolver` is used by everything.** Without a path or a link it has to give the very same matrix as today. A pure check compares both, and stays in the repository.
- **Real actors on the server** (`Replay.actor`) are where their keyframes say, without anchors. Paths and links have the same limit.
- **The past.** Trails, smears and motion lines ask where an actor was: `FilmAnchorSampler` and `FilmMotion` have to see the progress and the links of that moment.
- **Older versions** of CML open these films without what is new.
- **Speed.** Each link asks for the matrices of another actor; they are already kept once per frame.

## 6. Checks

- Pure: the curve against the one of today in the converter, the resolver without links, cycles, and the loudness of a known sound.
- In the isolated game: world, first person, preview, camera, a recorded video, with and without a shader pack.
- For ST2, ST3, ST4 and ST6, side by side with MICB.

## 7. Questions

| | Question | Recommendation |
|---|---|---|
| Q1 | How does an actor follow a path: by its anchor, or with a separate system? | **By its anchor**: it works everywhere from the first day, and there is one thing to learn. To be replaced by a modifier, with the links of ST4 ([constraint-modifiers-blueprint.md](constraint-modifiers-blueprint.md)) |
| Q2 | Progress from 0 to 1, or in blocks? | **From 0 to 1**: changing the curve does not break the film |
| Q3 | Can the points of a path have keyframes? | **Yes**, all of them in one track: a rope or a tentacle that moves. Changed on 2026-12-31 to a track for each point (section 8) |
| Q4 | Markers for the whole film, or for each replay? | **For the whole film**, as in MICB, FS and BBS 2 |
| Q5 | Sound from the audio clips of the film, or any file? | **Both**: the clips by default, one file if it is chosen |
| Q6 | Is ST5 done now? | **Yes, but last**: it is the riskiest one, and nothing else needs it |

**Order:** ST1, ST2, ST3, ST4, ST6, ST5.

## 8. A track for each point (PP series)

One track had all the points of a path, so to move one of them made a keyframe of all, with the same easing for all, and to add one changed every keyframe. In Mine-imator each point is an object with keyframes of its own.

| Phase | What | |
|---|---|---|
| PP1 | Points with an id and a track of their own, in a group "Points" of the timeline | ✅ checked in game |
| PP2 | A path with many points lists only the tracks in use. The button for a keyframe on every point was dropped: the user adds them by hand | ✅ checked in game |
| PP3 | Import the keyframes of each point of a Mine-imator project | ✅ came with PP1: a moving path is the same within 0.000001 blocks and keeps its keyframes |

How it is:

- `ValuePathPoints` has a `ValuePathPoint` for each point, in the order of the curve, and is an `IDynamicTrackContainer` as the materials are. A track is `points/<id>/point`, a transform of which only the place, the turn around Z and an even size count, so the graphs of the transforms work with it.
- **The id is what a point is known by**, in its track and as a bone (`point_<id>`): to insert one or to turn the path around does not change what moves the others. The names in the timeline are their place in the curve.
- It is saved as a list with the ids, as a map loses the order. A path without ids is read, and its points get `p1`, `p2`… The old track with all the points is not read: 3.1 was not released.
- The group replaces the old track, inside of Transforms. It starts folded with more than 16 tracks, and picking a point in the view unfolds it.
- **Up to 16 points, all their tracks are listed**, as the keyframes are added by hand there. With more, only the ones with keyframes and one without: the first, or the one that the arrows of the group go to (`ValuePathPoints.getListed`, `PathPointTrackRow`). Picking a point that is not listed lists it. An animation state lists them all.
- From a timeline, `PathTimeline` adds and removes points in the form, in one undo step. A new one goes between the places the tracks give to the ones next to it at the cursor. The track of a point that was removed stays in the film without doing anything, so an undo brings it back.

- [x] In game (PP1): move, add, insert, remove and reverse points in the form editor, in a film and in an animation state, with undo; points by clicks in the world; an actor that follows a path whose points move; an anchor to a point; Shake on a point; a path inside of a body part.
- [x] In game (PP2): a path with more than 16 points (from a recorded movement): the arrows and the number of the group, a click on a point that is not listed, a keyframe by hand on the listed track, undo.
