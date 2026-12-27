# Outline (Geometry) on every mesh of a scene model — blueprint

> **Status:** approved by the author, on `master-for-smart`. SM1 ✅ to SM4 ✅ (compiled and checked outside of the game). **The series is closed**; what is left is the test in the game (section 8).
> Related: [outline-geometry-modifier-blueprint.md](outline-geometry-modifier-blueprint.md) (the BOBJ hull), [outline-geometry-obj-meshes-blueprint.md](outline-geometry-obj-meshes-blueprint.md) (the same for OBJ parts).

## 1. Problem

A scene model (FBX, glTF, SNB) has one mesh for each material, each with a palette of its own. `OutlineBobjHull` is made from `BOBJModel#getMeshData()`, which is the first mesh. Read in the code:

| # | What happens | Why |
|---|---|---|
| 1 | Only the first mesh has an outline | `SceneModel` gives its parent `compiled.getFirst().data()` |
| 2 | **The outline of that first mesh can be in another place and of another size** | The hull takes `armature.matrices` (the pose without the rest pose). The body takes `SceneMeshCompiler.updatePalette` (the whole pose, or the pose with the inverse bind of its skin). They are only equal when a skin was bound in the pose of rest |
| 3 | It does not follow the shape keys, or it keeps the ones of another actor | `ScenePrimitiveVAO#morph` runs in the draw of the body, after the outline, and the hull only looks at the matrices |
| 4 | It is cut by the texture of the form, not by the one of its material | `OutlineBoneTextures` knows of bones, not of materials |
| 5 | The box of the gradients is the one of the first mesh, in the units of the file | `ModelColorBounds` reads the same data |
| 6 | The outline treats a model with hidden or translucent limbs by its first mesh | `ModelFormShellPass` asks `getVao()` in three places |

Measured outside of the game, with a box split in two materials in a node of scale 0.01 raised one block:

| | Result |
|---|---|
| Body of the first mesh | from (0, 1, 0) to (1, 2, 1) |
| Its hull today | from (0, 0, 0) to (100, 100, 100) |
| Open edges with a hull for each mesh | 8 + 8: a wall in the middle of the surface |
| Open edges with one hull for all | 0, and none of its 8 corners opens when it is pushed out |

## 2. The idea: one hull for all the meshes

Not a hull for each mesh. The vertices of all of them go into **one** `OutlineHullLayout`, and each mesh is posed by its own palette into its part of the array.

- `OutlineBobjMiter` joins the vertices by their place at rest and the bone that pulls them the most, and works out the push with the vertices already posed. So an edge between two materials is an inner edge, with no wall and no line, without a rule of its own.
- The places at rest are the ones **drawn** at rest (each mesh through its palette of the rest pose), or two meshes of different units would not meet.
- Two objects that only touch (other nodes) are still two, as two limbs are today.
- A BOBJ model or an emoticon is a list of one mesh, whose rest is the file as it is: the same numbers as now.

## 3. Pieces

| Piece | Layer | What |
|---|---|---|
| `SceneMeshCompiler.restPalette` | Domain | The palette of a mesh in the rest pose (`boneMat` of each node, times the inverse bind of its skin) |
| `BOBJMeshPart` (new) | Domain | What a hull needs of one mesh: places, normals, UV, bones and weights of the file, the palette of now and the one at rest |
| `BOBJModel#getMeshParts()`, and the one of `SceneModel` | Client | One part, or one for each mesh |
| `BOBJModel#shapeMeshes(ShapeKeys)`, next to `poseMeshes()` | Client | Writes the shape keys of the form over every mesh, and says when they changed. The outline calls it before the body does; what is already so costs nothing |
| `OutlineHullSource` (new) | Client | Joins the parts: arrays at rest, the pose, the normals of the light, and which mesh each triangle is of |
| `OutlineBobjHull` | Client | Draws; its ranges also end where a mesh does |
| `OutlineHullImages` (new, out of `OutlineBobjHull`) | Client | The image of each range: the one of the bone, or the one of the material |
| `SceneModel#getMeshImages`, with the rule taken out of `render` | Client | The one rule of which image a mesh is drawn with, for the body and for the hull |
| `ModelColorBounds` | Client | The box of all the parts at rest, half turned as they are drawn |
| `ModelFormShellPass` | Client | The three places that ask `getVao()` ask all of them |

The normals of the light: a plain BOBJ keeps its way (averaged at rest, then skinned). A scene averages them once posed, by the same places, since its meshes do not share a space before that.

## 4. Phases

| Phase | What | To test in game |
|---|---|---|
| **SM1** ✅ | One hull for all the meshes, each with its palette; shape keys; the box of the gradients | An FBX or glTF of several materials: whole outline, no line between materials, gradient along the whole height, an animation, a shape key |
| **SM2** ✅ | The image of each material in every pass (color, silhouette, glow, glint, with and without a pack), the texture of a limb, the Material modifier; hidden and translucent limbs | A material with transparent texels, glow and glint over the outline, with and without shaders |
| **SM3** ✅ | With a geometry modifier: review of the cuts (the code came with SM1, see 4.1) with the dissolve and the queues. Limits and docs of the Smear Frames | Smear Frames, Curved and Dissolve, on the same models |
| **SM4** ✅ | The rest of what looks at the first mesh only (section 7) | A color, a glint and an Outline (Visual) on one limb of the same models |

### 4.1 SM1 ✅, as it is in the code

- `OutlineHullSource` joins the meshes and `OutlineBobjHull` only draws. A BOBJ model is a list of one mesh and its arrays are used as they are.
- **The cuts of a geometry modifier came with it.** A model of one mesh had them, and an outline that did not follow the smear of the others would have been worse than before. Each mesh is cut by its body and `OutlineBobjShells` are kept by the cut of all of them.
- The places at rest are rounded to 2^-20 blocks, so two meshes that reach one place with other matrices are welded.
- A draw that waits in a queue puts the shape keys of its form back (`ModelFormMeshPass#runMeshDraw`), as another form of the model may have been drawn since. It reaches the OBJ parts too.
- The box of a scene is half turned, as it is drawn. The one of a BOBJ model stays as it was.

Checked outside of the game with the real classes:

| | Result |
|---|---|
| Four emoticons, five random poses | The same as before, to the last bit |
| A tube of 1, 2, 3 and 5 materials, with a skin or without, in a node of scale 0.01, bent | No walls, exactly where the body is, no corner opens |
| Its box | The same one, whatever the number of materials |
| The same, twisted (336 triangles cut into 2,656) | No walls and no corner opens between two materials |

Not checked: the image, and the shape keys of a real file (they need the graphics card).

### 4.2 SM2 ✅, as it is in the code

- **`OutlineBobjShells.Part`** is a range of one bone **and of one mesh**, its copies and its walls included. The ones that follow one another with the same image are still one draw.
- **`OutlineBoneTextures.Images`** has what the form draws its body with: the textures of the bones, the image of each mesh, the texture of the form and its materials. A node with a texture gives it to its meshes, and a bone to the triangles it pulls the most, as in the body (the second since SM4).
- **`OutlineHullImages`** puts the image of each part where the draw has the one of the form. Under a shader pack and in the glow that is a silhouette, or white when the image has no transparent texel. It was found by the id of the silhouette, so with an opaque
  first material nothing was cut; now `OutlineLayerPaint` says it. The textures of the bones of a BOBJ model had the same fault, and an opaque one next to a transparent form was drawn black.
- **The gradient** goes by the colors of the vertices under a pack as soon as one of the images is transparent, or its texture would take the place of the silhouettes.
- **The glint** of a pack is cut by each image too (`GlintAlphaMask#cutBy`).
- **The silhouettes tile** as the images they are made of: the UV of an imported model often go out of the image.
- **The silhouette of the body** (`ModelFormShellPass#bodySilhouette`) is drawn with the materials of the form, on every model, and hidden or translucent limbs are asked of every mesh.
- **What is drawn after the shader pack** (`ModelFormShellPass#poseOf`) keeps the images, the shape keys of the form and the weights of the animation.

Checked outside of the game: every triangle of the hull, its copies and its walls is in one part of its own mesh (1, 2, 3 and 5 materials, with cuts and with open edges), and the image of each mesh with a texture on a node, on a material and on the form. What is bound
in each pass needs the graphics card and is for the game.

An outline whose style names an image goes on using that one on all the meshes.

### 4.3 SM3 ✅, as it is in the code

**The review.** The meshes of a scene were made without the graphics card, and the hull was compared with what `BOBJModelVAO` does in six random poses, with 1, 2 and 5 materials, with a skin and without:

| | Result |
|---|---|
| Nothing, a curve, and a curve with a dissolve | The hull starts from the very places of the body, to the last bit, and loses the same triangles |
| What is left out | Its copies and its walls go too |
| The edges between materials | No walls, and no corner opens |
| Shape keys, with the ones of another actor left in the meshes | The ones of the form that is drawn |

What waits in a queue has the deform with the pose (`BobjPoseSnapshot`), and since SM2 its images and its shape keys.

**The cost of a new cut.** A curve cuts the faces again in many frames, and the hull of the whole model is made again. Most of that time was in finding the open edges and grouping the faces: `OutlineBobjMiter` does it with arrays now. It serves every hull
(BOBJ, OBJ parts, blocks, items and structures) and gives the same: compared field by field in four emoticons and 4,000 random meshes full of sheets, open edges and faces with no area.

| Triangles | A new cut, before | Now |
|---|---|---|
| 4,952 | 5 ms | 3 ms |
| 24,432 | 22 ms | 10 ms |
| 101,552 | 109 ms | 43 ms |

**Limit.** A model of 100,000 triangles with a curve and an outline is still slow while its cut changes. Without a smear, or with the Simple mode, nothing is cut.

A scene that mixes units was not cut well by the smear. It was of the body, and it is fixed there (blueprint of the Smear Frames, section 31).

### 4.4 SM4 ✅, as it is in the code

- **`BOBJModel#withBones`** restricts every mesh to some bones and puts back what each one had. A color, a glint and an Outline (Visual) on a limb, and the limbs the camera is inside of, go through it: there were four copies, and three of them reached the
  first mesh alone, so the rest of the model was drawn whole in each of the restricted draws.
- **`BOBJModel#boneHasWeightOf`** asks every mesh, so a limb that only moves the second one is offered as one with geometry.
- **The glint over the body** is cut by the image of each mesh, and of each bone that has one (`GlintModelPass#withCut`), with the program of the mod and with the one of a pack. The first texture of a glint is its pattern, so the images do not take its place.
- **A mistake of SM2, corrected**: the hull took the texture of a bone only for whole meshes. The body also draws with it the triangles the bone pulls the most.

Checked outside of the game: the restriction in every mesh, also when it is nested or the draw fails; the order of the images (the bone, the mesh, the form); and the limbs of four emoticons, which are the ones of before.

**Limits.** Under a pack the size of the pattern of a glint with the UV mapping is worked out from the texture of the form, so it changes in a mesh whose image has another size. In a BOBJ model the glint of the body is still cut by the texture of the form
in a bone with a texture of its own, as it was.

### 4.5 Review of the series ✅

The whole change was read again once it was closed. Four faults were found and corrected:

- **A mirrored part** (a node with a negative scale) had its hull inside out. Its triangles are turned as they enter the hull and in each pose, by the bone that pulls them the most, also once a geometry modifier cuts them (`OutlineBobjShells#turn`).
- **A part that is hidden by its size in the file** (a scale of 0, or nearly) and shown by its animation had no outline. The hull is made with those nodes as big as what they hang from (`SceneMeshCompiler#openNodes`), and it is posed again by where the nodes
  are and not by the matrices of the armature, which are not numbers for them. The box of the gradients is still the one of the rest pose.
- **A texture that repeats** was misread without a pack: `outline_geometry.vsh` takes the side of a cube from the U. `PlainUv` tells it that the U is the one of a mesh. It is for the OBJ parts too, whose faces were only right when they had one repetition at most.
- **The silhouette of a group of forms** could be made in the middle of a glint, and the models in it took that draw for the glint and left their textures out. `GlintModelPass#isDrawing` asks for the program of the draw.

Checked outside of the game: a scene with one of its two halves mirrored, whole and cut by a curve (every triangle faces outwards, every corner keeps its texture, no walls); parts with a scale of 0, 0.0001 and 0.004 that an animation shows; and the same
checks as before for the emoticons and the other scenes, with the same results. The shader and the glint are for the game.

## 5. Cost

A hull is made once and pushed out again when the pose changes. Measured outside of the game, for one width, without the skinning or the upload:

| Triangles | Made once | Each pose |
|---|---|---|
| 5,000 | 33 ms | 0.3 ms |
| 51,200 | 75 ms | 1.2 ms |
| 100,352 | 118 ms | 2.5 ms |

## 6. Risks

- **Gradients and color masks of the scene models that are already in a film can move**, since the box they are measured in was wrong. It is the right place, but it is a change that is seen.
- A bone that a **pose** mirrors, and the file does not, still has its hull inside out, as in a BOBJ model.
- Two materials whose vertices do not match along the edge (an exporter that moved them) keep a wall there: they are open in the file.
- With no FBX or glTF in the repository, what is checked here is the maths; the image is for the author to see.

## 7. SM4: what else looked at the first mesh only

`ColorLimbDraw`, `GlintModelPass` and `OutlineCaptureGroup` restricted only the first mesh when a color, a glint or an Outline (Visual) goes to one limb; `BOBJModel#boneHasWeightOf` read only its weights; and the glint over the body was cut by the texture of the
form on every mesh. All of it is in 4.4.

## 8. To test in the game

With an FBX or a glTF of several materials, without shaders and with a pack:

1. Outline (Geometry): around all of it, with no line between two materials, also in an animation and with a shape key.
2. A gradient along the whole height.
3. A material with transparent texels: only there is the outline cut, in the color, in the glow and in the glint over it.
4. Another texture on a material, and on a bone.
5. A translucent limb and a hidden one.
6. Smear Frames in Simple, in Curved and with *Dissolve*: the holes of the outline are the ones of the body.
7. A color, a glint and an Outline (Visual) on **one limb**: the rest of the model does not change.
8. A glint over the body, on a material with transparent texels.
9. A model with a part mirrored in the file, and one with a part that its animation makes appear: both with their outline.
10. A texture that repeats over a face, with transparent texels: the outline has the holes of the body. An OBJ part with one, too.
11. An emoticon with an outline, a glint and a color on a limb, which has to be as before.
