# Cubic bends blueprint: animated limb bends for any cubic model (BD series)

> **Status:** BD0 ✅ (domain, section 10), BD1 ✅ (pose, section 11), BD2 ✅ (drawing, section 12), BD3 ✅ (children and attachments, section 13), BD4 ✅ (UI, section 14), BD5 ✅ (Mine-imator models, section 15), BD6 ✅ (the other readers of the geometry, section 16), BD7 ✅ (worn armor, section 17), BD8 ✅ (in-game checklist, section 18). Scope signed off (2026-12-21): any cubic model, not only `.mimodel`.
> The proposals of section 9 are accepted.

## 1. What is built

A bone of a cubic model can bend at a joint inside its own geometry, as in Mine-imator: an arm of one
cube gets an elbow without a second bone. The bend is a value of the pose, so it is keyed, interpolated,
layered and saved like the rotation of the bone.

In scope: every model whose runtime is `Model` / `ModelGroup` (BBS JSON, Bedrock geometry, VOX,
`.mimodel`). Out of scope: BOBJ and scene models (glTF, FBX), which bend with skinning.

Mine-imator is a behavioral reference only. BBS CML 2.2 is not a source for this feature.

## 2. What existed before the series

| Piece | Where | Use |
|---|---|---|
| Bend math (axis, size, limits, invert, easing) | `MineimatorBend` | Runs once at import, on the rest pose. To be extracted |
| Face subdivision | `MineimatorGeometry.subdivide` | Uniform grid of up to 64 x 64 per face, too dense for live use |
| Child attachment (`lock_bend`) | `MineimatorModelReader.Frame` | Baked into the rest pivots |
| Buffer update | `ModelVAO.updateGeometry` | Replaces positions and normals; does **not** update tangents |
| Hierarchy walkers | `CubicRenderer` (render and pivot frames), `OrderedCubicRenderer.capture` | The only three places where a child takes the matrix of its parent |

Two facts that shape the design:

- A cube has vertices only at its corners, so it cannot bend without cuts across the joint.
- A limb is drawn as one rigid buffer (`CubicVAORenderer`), shared by every actor with that model.

## 3. Model

### 3.1 Definition (per bone, belongs to the model)

`BoneBend`, pure Java in `cubic/bend/`:

| Field | Meaning | Default |
|---|---|---|
| `axis`, `positive` | The half that moves: an axis and one of its ends. The names (upper, left, front) belong to the UI and the readers, since they differ between formats | lower |
| `offset` | Position of the joint along the axis, in pixels from the pivot | center of the cubes |
| `size` | Length of the bent zone, in pixels | 4 |
| `axes` | Which of X, Y, Z can bend | X |
| `min`, `max` | Limits per axis, in degrees | -180, 180 |
| `invert` | Flips the sign, per axis | off |
| `rest` | Angle of the rest pose | 0 |
| `smooth` | A curve instead of a sharp corner (section 19) | off |

Whether a child follows the bent half belongs to the child, not to the bent bone (in Mine-imator it is the
`lock_bend` of the child). It is added in BD3, on by default.

Saved in the `config.json` of the model under `bends`, keyed by bone. This works for every format and
never rewrites the geometry file. A `.mimodel` fills the definitions from its own file, and the config
overrides them.

### 3.2 Value (per pose)

`PoseTransform.bend`, a `Vector3f` in degrees, default 0. The final angle is `rest + bend`, clamped
by the limits. The key is written only when it is not zero, so old poses load unchanged and new files
without bends stay identical.

A bone without a definition ignores the value.

## 4. Geometry and drawing

1. `BendDeformer` (pure Java) takes a rest point and returns the bent point. It is the math of
   `MineimatorBend`, extracted, and `MineimatorBend` becomes a reader of the definition.
2. `BendMesh` (pure Java) builds the cut mesh once per bone: faces that cross the bent zone are cut only
   along the bend axis, in a fixed number of slices. UVs are interpolated, so textures do not change. It
   takes the normals from the bent triangles.
3. `BentLimbCache` (adapter) owns one extra `ModelVAO` per bendable bone. It is deformed and uploaded only
   when the angle differs from the last one drawn.
4. `CubicVAORenderer` and `CubicCubeRenderer` pick the bent mesh when the angle is not zero. **At angle 0
   the current buffer is drawn, with the current cost and the current pixels.**

Tangents must be updated with the positions, or normal maps break with shader packs: `updateGeometry`
gets a variant that takes them. The pieces of the soft queue (`setPieces`) are rebuilt for the bent mesh.

Risk: two actors with the same model and different angles alternate the upload on each draw. BD2 measures
it. If it is costly, the cache keeps several angles per bone; deforming in the vertex shader is rejected,
since shader packs replace the program.

## 5. Children and attachments

`ICubicRenderer.bendChildren(stack, group)` applies the full rotation around the joint. The three walkers
of section 2 call it after drawing a bone and before visiting its children, so pivots, IK, physics and
gizmos that read those frames agree with the drawing.

- Children follow the bent half unless they opt out.
- Groups made by the importers to split a limb by material (`/shape_`, `/material_`) are part of the limb:
  they take the deformation, never the rigid rotation.
- Held items use the matrix of the bent half. Body parts: question 2.

## 6. Classes

| Class | Layer | Change |
|---|---|---|
| `BoneBend`, `BoneBends`, `BendDeformer`, `BendMesh`, `BendCutter`, `BendStrips` | Domain | New |
| `BentLimb`, `BentLimbCache`, `BentVaos`, `ArmorBends`, `ArmorPiece`, `BentCuboid` | Adapter | New |
| `PoseTransform` | Domain | `bend` in identity, lerps, equals, hash, copy, add and data |
| `ModelGroup`, `Model.applyPose`, `ModelPoseSnapshot` | Both | Carry the definition and the current angle; `fix` also fades it |
| `OverlayMath` | Domain | Weight and add the bend |
| `CubicRenderer`, `OrderedCubicRenderer`, `ICubicRenderer`, `CubicMatrixRenderer` | Adapter | Children and matrices |
| `CubicVAORenderer`, `CubicCubeRenderer`, `ModelVAO`, `ModelInstance` | Adapter | Draw the bent mesh, read the config, free the buffers |
| `UIPoseEditor`, the two pose keyframe factories | UI | Bend fields |
| `UIModelBends` (new), `ModelSettingsRepository` | UI | Definition per bone |

`Model.java` and `ModelInstance` are already long: they only delegate.

## 7. Phases

Each phase compiles and is one commit.

| Phase | Content | Verified by |
|---|---|---|
| **BD0** | Domain: `BoneBend`, `BendDeformer`, `BendMesh`; `MineimatorBend` uses the extracted math | Scratch fixture: endpoints, limits, UVs, no gaps; `.mimodel` rest geometry identical |
| **BD1** | `PoseTransform.bend` through the pose stack: data, lerps, fix, layers, overlay modifiers, snapshots | Scratch fixture: old poses load the same and round trip |
| **BD2** | Definition from `config.json`; bent mesh and cache; draw with and without VAO | Compile; in game with and without Iris; cost with many actors |
| **BD3** | Children, pivot frames, held items, body parts | In game: hand, item and gizmo follow the elbow |
| **BD4** | UI: bend fields in the pose editor and keyframes; bend section in the model editor; every locale | Localization parity; in game |
| **BD5** | `.mimodel`: bends arrive live instead of baked, with their rest angle and `inherit_bend` | Rest pose identical to today at bend 0 |
| **BD6** | The rest of the geometry readers: outline, glint, picking, texture bindings, color bounds, fluid contacts | In game, effect by effect |
| **BD7** | Worn armor bends with the limb | In game, with and without Iris |
| **BD8** | Docs, README row, in-game checklist | |

BD0 to BD4 are the usable feature; BD6 and BD7 bring the outline and the armor along. The column on the right is what each
phase asks for: what was really checked is in the section of each phase, and what is left is in section 18.

IK that solves the elbow by itself is a series of its own: [bend-ik-blueprint.md](bend-ik-blueprint.md).

## 8. Risks

- **Saved data:** `bend` joins a structure used by every pose. BD1 changes no drawing, to isolate it.
- **Texture stretch:** the outer side of the elbow stretches and the inner side folds. Mine-imator does
  the same; `size` controls it.
- **Meshes:** a `ModelMesh` is cut across the joint like a cube (section 12), so its bend does not depend on how many vertices it has.
- **Shape keys:** those models draw without VAO, so BD2 must cover both paths.
- **Imported `.mimodel`:** BD5 moves child pivots from baked to live. It is the phase most likely to change
  existing scenes, and is separate for that reason.

## 9. Decisions (accepted with the start of BD0, 2026-12-21)

1. **Style:** smooth curve only, or also a sharp elbow (as the blocky style of Mine-imator)?
   Proposed: smooth first; `size` near 0 gives a hard fold. Changed on request (2026-12-21): the sharp corner is the default, section 19.
2. **Body parts on a bent bone:** follow the bent half, or a choice per body part?
   Proposed: follow the bent half always, like held items.
3. **Default bends:** should the bundled cubic player models get elbows and knees configured?
   Proposed: no; each model opts in.
   Changed on request (2026-12-21): `player/steve`, `alex`, `steve_3d` and `alex_3d` have elbows and knees, 0 to 150 degrees, where a
   positive angle folds each one its natural way. The body has none: the head and the arms are not children of the torso.
   Changed on 2026-12-26: they reach 180 degrees, and the body bends too, from `low_body` (`bend_geometry`, MI2 of
   [mineimator-project-import-blueprint.md](mineimator-project-import-blueprint.md)).

## 10. BD0: domain

`cubic/bend/` holds `BoneBend`, `BendDeformer` and `BendMesh`, without imports of the game. `MineimatorBend`
only reads the file now. Nothing draws with it yet.

- The mesh is cut into 12 slices (`BendMesh.SLICES`), only along the axis of the limb. Around the joint every
  edge turns as a whole, so cuts across the other axes would not change the shape.
- Checked with temporary fixtures, not kept: the limbs stay closed (no cracks, no doubled faces) for every axis,
  half, size and offset tried; analytic ends of an elbow, limits, inversion and rest angle; UVs.
- Six real `.mimodel` files, at rest, with their `.miobject` and with bends forced on every part, give the same
  geometry as before. Vertices differ only by the rounding of `MathUtils.toRad`.
- For BD2: a limb of two cubes is 696 vertices and takes about 0.09 ms to deform on the CPU, so the cache by
  angle matters with many actors.
- For BD5: the files of Mine-imator are turned 180 degrees around Y from the native space, so the half and the
  signs of X and Z must be converted there.

## 11. BD1: pose

`PoseTransform.bend` goes through the data, interpolations, `fix`, overlays, mirror, snapshots, baked poses and the
deltas after a Trail; `ModelGroup.bend` is the angle that is drawn. The key `bend` is written only when it is not zero,
and a pose without it loads as before. The rules of a Trail have no variable for the bend. A temporary fixture covered
each of these steps.

## 12. BD2: drawing

- `BoneBends` reads `bends` of the config; a bone writes only what differs from a fold around X at the middle of its geometry.
- `BentLimbCache` belongs to the model instance and keeps the last 8 shapes of every limb, each with its buffer, so the
  passes of a frame and several actors in different poses do not repeat the work. A straight limb takes the old path.
- The meshes (OBJ parts) are cut too, since the same code does it, and they keep the turned normals of their vertices.
  With shape keys the mesh is cut again for each new value.
- A group an importer split by material (`ModelGroup.limbPart`) bends with the joint of its limb.
- Every vertex takes the turn of its position along the axis, computed once per position: the limb of section 10 takes 0.03 ms.
- The middle of the UV of the whole face goes to the shader packs, not the one of each slice (parallax reads it).
- The bones are shared between the world and the preview of the model editor: the preview puts its bends on them only while it draws.

Not verified in game: the look with and without Iris, and the frame time with many actors.

## 13. BD3: children and attachments

- `ModelGroup.createParentBendMatrix` is the turn a bone gets from its parent; the three walkers apply it before the
  transformations of the bone, so the drawing, the pivots, the gizmos, the physics and the IK frames agree.
- `bend_follow` of the config (bone → `false`) leaves a child on the half that stays.
- `MatrixCacheEntry.attachment` is the place of what is attached to a bone, moved with its bent half. Held items, what the
  head carries, body parts, film anchors, camera trackers and ropes use it; the gizmos and the pivots stay on the bone.
- The solvers of the IK start from the bent frames but do not count the turn of a bend inside the chain: bending a bone in the
  middle of a chain moves the tip off its target.

A temporary fixture covered the frames of both walkers and the hand at the end of the bent mesh. Not verified in game.

## 14. BD4: UI

- `UIBendRow` is the last row of `UIPropTransform`, for the pose of a form, the keyframes of a pose and the ones of one bone. It is
  only there for a bone that bends, with a field for each axis of its joint (`setBendJoint`). Its colors are cyan, yellow and
  magenta, to tell it from the rotation. Copy, paste, reset and invert of the transform include it.
- `UIModelBends` is a section of the model editor: a list of the bones (the ones that bend are marked) and the joint of the
  selected one. "Test angle" bends the bone in the preview and is not saved.
- `ValueMap` keeps `bends` and `bend_follow` in the settings: an edit writes over the keys of the entry, so the ones the editor
  does not know stay in the file.
- `ModelGroup.importedJoint` and `importedFollow` are what the file of the model says; the config goes over them.
- 20 new strings in the 22 languages. The ones for Azerbaijani, Persian, Hebrew, Hungarian, Thai and Urdu should be read by a native speaker.

Not verified in game: the layout of the fields and switching the language.

## 15. BD5: Mine-imator models

- The importer makes the geometry straight. `BoneBend.frame` keeps the rest rotation, which stays baked in the vertices, so
  "along the limb" is still an axis of the part. `lock_bend` is `importedFollow` of the child; a shape with `"bend": false` is a
  cube with `rigid`, which stays with the half that does not move.
- The states of a `.miobject` were read with Y and Z swapped until 2026-12-26, and the fixture below could not see it: the old import had the
  same mistake (MI0 of [mineimator-project-import-blueprint.md](mineimator-project-import-blueprint.md)).
- `inherit_bend` is `BoneBend.inherit`: `ModelGroup.getBendAngle` adds the angle of the parent (its rest and its pose) at the
  moment of drawing, so it follows an animation. It has no control in the model editor; the config key is `inherit`.
- A temporary fixture compared the 6 real files, at rest, with their `.miobject` and with forced bends, against the baked import:
  341,896 corners and all the pivots match within 0.0001 px. The curve between them is now cut in 12 slices and not in
  steps of one pixel: at rest the limits of a limb move 0.13 px at most.
- **What changes in a scene that exists:** a pose on a child of a part that is bent at rest turns around the axes of the
  bent half, as in Mine-imator, and not around the ones of the straight part. A model without rest angles does not change.

## 16. BD6: the other readers of the geometry

- `BendCutter` holds the cut that `BendMesh` had inside, and also takes plain triangles, so geometry made from a limb bends with it.
- `BentVaos`: a VAO that keeps its data (`ModelVAO.setData`) has bent versions, the last 8 angles, deleted with it. The
  shells of the outline, their walls and the hulls of the meshes use it, and so does the glint drawn over them.
- A wall of a flat bone is seen from one side of its face. Each slice of a bent face gets a plane of its own.
- `ModelInstance.getBentLimb`: the soft draw sorts and tests the camera against the box of the bent limb.
- `ModelBindingGeometry` reads the bend a limb has at rest (Mine-imator models), and the frames of its children with it.
- `FluidBoneContacts` moves the middle of each cube with the bend. Those middles were given in pixels and in the axes of the
  vertices to a matrix that works in blocks from the pivot, so they were far from the model, bent or not. They are now on the cubes.
- Nothing to change: the glint of the body and picking draw the buffer of the limb, already bent. `ModelColorBounds` stays the
  box of the straight model, so a gradient does not slide while a limb bends.

Limit: a texture wave laid out on a posed snapshot moves each bone as one piece, so it does not see the bend of the pose.

Checked outside the game: a limb bent at rest in the texture bindings, triangles of an outline against the limb they came from,
and the middle of a cube against the drawn mesh. The buffers and the planes of the walls need the game.

## 17. BD7: worn armor

- `BendStrips` (domain) cuts the quads of an armor into strips along the limb and moves their corners. They stay quads, with
  the texture straight on them, which the vanilla layers and the glint mesh of the shader packs need.
- `ArmorPiece` is what the armor passes draw now: the vanilla part as before when the limb is straight, or cubes bent with it
  (`BentCuboid`). The solid pass, the soft pass and the soft queue share it, so dye, trims and glint bend too.
- `ArmorBends` finds the limb. An armor often hangs from an empty bone inside of it, which turns whole with the half that moves
  (section 13): that turn is taken back, so the armor starts straight on the limb and bends with it. On a bone with geometry of
  its own, or one that does not follow the bend, it stays whole.
- The shell of a trim grows before the bend. Grown from the shoulder afterwards, it would sink into the inner side of the elbow.
- The elytra hang whole from the half of the body that moves.
- The bent cubes are made for each draw, 0.05 to 0.07 ms per piece in the fixture. A straight limb costs nothing more.

Checked outside the game: an armor of the size of the limb lands on the bent limb, with the same normals, from the limb itself
and from empty bones one and two levels inside of it. Not verified in game: the look with and without Iris, the trims and the soft armor.

## 18. BD8: in-game checklist

How to give a model an elbow: the **Bends** section of the model editor, or by hand in its `config.json`. Every key is optional.

```json
{
    "bends": {
        "right_arm": {"offset": -4, "size": 4, "x": true, "min": [-150, -180, -180], "max": [0, 180, 180]}
    },
    "bend_follow": {"shoulder_pad": false}
}
```

Everything below was only checked with fixtures outside the game, or by compiling. In this order, since each step rests on the one before:

- [ ] A box arm with a bend: 45, 90 and -90 degrees, without gaps, dark faces or seams, with Iris off and with a shader pack.
- [ ] A model with shape keys and one with OBJ parts, also bent.
- [ ] Two actors with the same model in different poses. Then a scene with many actors bending at once: compare the frame time with the bends at 0.
- [ ] A keyframe of the pose and one of a single bone: the bend interpolates, is saved and loads again. A film from before the series looks the same.
- [ ] Hand, held item, body part, rope and a camera tracker follow the forearm. The gizmo stays on the bone. A bone in `bend_follow` stays.
- [ ] The Bends section: mark a bone, "Test angle", save and reload. Switch the language and look for texts that do not fit.
- [ ] A `.mimodel` whose joints have a `size` or several axes: they are curves now (section 19), also in scenes that exist.
- [ ] A `.mimodel` with rest angles next to its old look. In scenes that exist, poses on children of a part bent at rest turn around the bent axes (section 15).
- [ ] Outline (Geometry) of a bent limb: cubes, a flat bone with walls (seen from both sides) and an OBJ part. Gradient, colors by side and glint over it.
- [ ] Glint, soft opacity and picking on a bent limb.
- [ ] Water ripples of an actor that walks in: their place changed for every cubic model, not only the bent ones (section 16).
- [ ] Iron, dyed leather, trimmed and enchanted armor on bent arms, legs and body, solid and at half opacity, with Iris off and on. Elytra on a bent body.

Known limits: the IK does not count a bend inside its chain (section 13), except in a chain that folds it ([bend-ik-blueprint.md](bend-ik-blueprint.md)); a texture wave on a posed snapshot moves each bone whole
(section 16); BOBJ and scene models are out of scope.

## 19. Sharp corner, as the blocky style of Mine-imator

- `BoneBend.smooth` picks the style of a joint and is off by default. The curve of the sections before is the smooth style.
- An imported `.mimodel` follows the blocky style of Mine-imator (changed on request, 2026-12-24): a corner only for a joint of one
  axis without `size`; with a `size` or more axes it is a curve, 1 pixel long when the file gives no size. What a `config.json`
  already says about a bone still wins.
- On a curve the normals of the faces turn with their rings. Taken from the bent triangles, as a corner does, a twist gave the two
  triangles of each slice different light, which showed as stripes.
- `BendCorner` (changed on request, 2026-12-29, to match Mine-imator in the texture too): both halves stay straight until half a pixel
  before the joint. There they go straight to a section in the middle, turned by half of the fold and up to 1.4 times as wide at 90
  degrees. Past 90 it goes back in, down to the thickness of the limb at 180.
- The halves go into each other on the inner side. The one that moves is 0.5 % bigger, so its faces win where both are at the same
  place. The base and the outer layer of a skin can cross a little there, as in Mine-imator.
- The UV never change: only the last half pixel of the texture of each half is stretched, on the outer side. Before, both halves were cut
  along the plane between them and the UV slid along, which spread the pixels of the side like a fan.
- A sharp joint is cut at 3 places, and at 8 more if it can twist (`BendMesh.getPlanes`).
- A twist around the limb is still spread over `size`. Without it a sharp joint does not use the size, and its field is disabled.
- The points at one position no longer move as one piece: `BendDeformer.getMatrix` is then only the turn of a half, for normals
  and attachments. Armor, outline and the other readers get the corner through the same deformer.

Checked outside the game against the mesh of Mine-imator, arms and legs from 0 to 165 degrees and 6 views: over 99 % of the outline and over
98 % of the pixels of the skin are the same (before, down to 82 %). Also no gap across the joint from -180 to 180 with and without a
twist, and armor on the limb. In game, repeat the first item of section 18.
