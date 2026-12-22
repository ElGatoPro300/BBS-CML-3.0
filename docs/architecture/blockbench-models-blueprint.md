# Blockbench models blueprint: read and write `.bbmodel` (BB series)

> **Status:** plan accepted (2026-12-21), with the proposals of section 7. BB0 ✅ (geometry, section 9). BB1 ✅ (loading, section 10). BB2 ✅ (animations, section 11). BB3 ✅ (exporting, section 12). BB4 ✅ (reload, conversion and guide, section 13).

## 1. What is built

BBS reads the project file of Blockbench (`.bbmodel`) as one more model format, and can export a cubic model to it. The
`bbs_exporter` addon is no longer needed to go from one to the other. It keeps working: `.bbs.json` does not change.

In scope: bones, cubes, meshes, UV, textures and bone animations, for the project versions 4.x and 5.x.
Out of scope: armatures with vertex weights, null objects (IK), locators, animation controllers, sound and particle
keyframes. They are skipped with one line in the log, and the rest of the model loads.

The addon and the files of Blockbench are the reference for the behavior. BBS CML 2.2 is not a source for this feature.

## 2. What exists

| Piece | Where | Use |
|---|---|---|
| Model and animation data | `Model`, `ModelGroup`, `ModelCube`, `ModelMesh`, `Animations` | Hold everything the addon exports. The reader fills them, the writer reads them |
| Loader contract | `IModelLoader`, `ModelManager.setupLoaders` | One more loader. The first one that returns a model wins |
| Suffixes for discovery, import and reload | `ModelFormats.SUFFIXES` | Add `.bbmodel` |
| Texture per part of a bone | `ModelGroup.limbPart`, `ModelInstance.materialTextures`, `materialOwners` | For faces with another texture, as `MineimatorModelReader` does |
| Images inside a model file | `CubicMaterialLoader.solid` | For the embedded textures |
| Easing names | `AnimationInterpolation` | `linear`, `catmullrom` and `step` are there |

## 3. Facts measured (2026-12-21)

209 different `.bbmodel` files of the developer: 134 of version 4 and 75 of version 5.

- **They sit beside their export.** 197 of the 209 have a `.bbs.json` in the same folder. Apart from that, counting repeated
  copies, 48 folders of models have a `.bbmodel` and no other model.
- **Version 5** moves the data of the bones from `outliner` to `groups`, linked by `uuid`.
- **Animation signs.** Compared with the exports of the addon: version 4 has the signs of BBS. Version 5 has the position X and
  the rotation X and Y with the opposite sign. No keyframe compared was an exception (more than 70,000 values in version 4 and
  3,900 in version 5).
- **Textures** are always embedded. 36 files draw with several, 4 cubes have several in the same cube, and 5 files mix UV sizes.
- **Keyframes:** 26,716 linear, 20,937 catmullrom, 7 bezier. 94 have two values (before and after). 3,952 values are Molang.
- **Rare:** 41 meshes, none with a face of more than 4 vertices. 2 files repeat the name of a bone. 1 file has an armature.
- In 188 of the 197 pairs the bones and the number of cubes are the same in both files. The other 9 differ; the cause was not looked at.

What the addon loses: the texture of each face, the second value of a keyframe, the handles of a bezier, and faces with more than
4 vertices. By its code it also cannot import animations saved by BBS, which are stored per axis.

## 4. Design

Domain, pure Java, `src/main/java/mchorse/bbs_mod/models/blockbench/`:

| Class | Role |
|---|---|
| `BlockbenchDocument` | Parses the JSON and hides the version: bones with their children, elements, textures and animations with the signs of BBS |
| `BlockbenchModelReader` | Document to `Model`, with the texture of each part |
| `BlockbenchAnimationReader` | Document to `Animations` |
| `BlockbenchWriter` | `Model`, `Animations` and images to a `.bbmodel` |

Adapters:

| Class | Role |
|---|---|
| `BlockbenchModelLoader` (client) | Finds the file, prepares the textures, applies the `config.json` |
| Export action in the model editor (client) | Writes the file, with an overwrite question |

Rules of the reader:

- **Repeated bone names** get a suffix, since a bone of BBS is found by its name. The log says so.
- **Elements outside of any bone** go to a bone called `anchor`, as the addon does.
- **Several textures:** each bone gets a `limbPart` child for each extra texture. A cube with several is split by faces.
- **UV** of a texture with its own size are scaled to the one of the model.
- **A PNG in the folder with the name of the texture** wins over the embedded one, so a texture can be replaced as today.
- **Two values in a keyframe** become two keyframes at nearly the same tick. **Bezier** handles become the ones of BBS.
- **Molang** goes through the parser of the model. A sign change of version 5 wraps the expression: `-(...)`.
- **Bends, physics, IK, equipment** stay in `config.json`, which works for every format.

Rules of the writer:

- Version 4.10, format `free`, textures embedded.
- What Blockbench does not have is baked or left out: the easings it lacks are sampled into linear keyframes, and axes keyed at
  different ticks are joined, with the missing values sampled. The dialog tells what was baked.
- `config.json` is not part of the file. The dialog says that bends and physics stay in BBS.

## 5. Phases

Each one compiles, passes the checks and ends in a commit.

| Phase | Content | Done when |
|---|---|---|
| **BB0** | `BlockbenchDocument` and the geometry of `BlockbenchModelReader` | The 188 equal pairs give the same bones, corners and UV as their `.bbs.json` |
| **BB1** | `BlockbenchModelLoader`, textures, `ModelFormats` | A folder with only a `.bbmodel` is listed and drawn. The other models load as before |
| **BB2** | `BlockbenchAnimationReader` | The animations that both files have give the same pose at sampled ticks |
| **BB3** | `BlockbenchWriter` and the export action, in every language | A model written and read again is the same. It opens in Blockbench 4 and 5 |
| **BB4** | Reload on save (the watcher exists, section 6), conversion to `.bbs.json`, usage and in-game checklist | Saving in Blockbench updates the model in the game |

BB0 and BB1 are already useful alone.

## 6. Risks

- **Models that change without asking.** Discovery reaches every `.bbmodel`. With decision 1, a folder that already has a model
  keeps it. The 48 folders with only a `.bbmodel` show up as new models in the list.
- **Load time.** The largest file is 2.7 MB because of its textures. It is parsed in the threads that load models. Measured in BB1.
- **Half-written files.** `ModelManager.accept` drops the model as soon as its file changes, and reads it again. If that catches
  Blockbench in the middle of a save, the model would stay as failed until the next change. BB4 reads again after a short wait.
- **Reloads that are not needed.** With the suffix added, saving a `.bbmodel` also reloads a model that uses its `.bbs.json`.
  It is harmless, but BB4 should skip it.
- **Version 5 may change.** An unknown major version is read as 5 and logged.
- **Writing for Blockbench 5** relies on its conversion of version 4 projects. It has to be tried in the program, by hand.

## 7. Decisions to sign off

1. **Both files in one folder.** Proposed: `.bbs.json` wins, so nothing that works today changes. To use the `.bbmodel`, the
   `.bbs.json` is taken out of the folder. Alternative: the newest of the two wins.
2. **Elements hidden in Blockbench** (2,745 cubes). Proposed: they are drawn, as the addon exports them. Alternative: leave them out.
3. **Editing the geometry in BBS.** Proposed: a model read from a `.bbmodel` is read-only there, with an action to convert it to
   `.bbs.json`. BBS never overwrites the project of the author.
4. **Version to export.** Proposed: 4.10, to open in Blockbench 4 and 5.

## 8. Verification

The pairs of section 3 are the reference: the same model read through both files must match. It runs as a scratch fixture and is
not committed, since the files belong to the developer. What needs the game (drawing, reload) and Blockbench (opening an export)
goes to the checklist of BB4.

## 9. BB0: geometry

`BlockbenchDocument` and `BlockbenchModelReader`, as in section 4. Found on the way:

- **`java_block` projects** have their zero at the corner of the block. The reader takes 8 pixels from X and Z, as Blockbench does
  when the project is turned into a free one, which is how the developer exported them.
- **The UV size of each texture** only counts in the project types that have one (`SIZED_TEXTURES`). The others save it, but use
  the resolution of the project.
- The main texture is the one most faces have.

Checked with the 197 pairs, bone by bone (parent, rotation, corners and UV): 175 are the same, 25 of them with pivots moved in the
export. The other 22 have different bones or shapes in the two files. The 209 files are read, in 3 ms on average and 100 ms at most.

## 10. BB1: loading

`BlockbenchModelLoader` is the last loader, so any other model in the folder wins. `.bbmodel` is in `ModelFormats` (discovery and
reload) and in `SceneImportPlan` (dropping a file on the window).

- **Texture of the model:** `model.png` in the folder, then the PNG with the name of the texture, then the image inside of the
  project, then any PNG of the folder. The images inside are written once to `textures/model_cache`, as for the other formats.
- **The other textures** are materials of the model with the name they have in Blockbench, so a form can replace each one.

Checked outside of the game with the real `ModelManager` and the 209 files, each in its folder: all are listed and 207 load. The
other two are image projects without geometry. 36 models have several textures, and every part finds its image. With a `.bbs.json`
beside it, the `.bbmodel` is not read. The slowest took 1.6 s, because of its images, in the thread that loads models.

## 11. BB2: animations

`BlockbenchAnimationReader`, as in section 4. The formulas were checked in the public source of Blockbench. Found on the way:

- **A segment** has the interpolation of its last keyframe in BBS, and one that depends on both keyframes in Blockbench: `step` if
  the first has it, then `catmullrom` or `bezier` if either has it. The reader works it out for each segment.
- **A keyframe with two values** next to a `catmullrom` needs a third or fourth keyframe, since the curve of Blockbench does not
  look at the other side of the jump.
- **`uniform`** is only for editing. Each axis keeps its own value.
- **An animator whose bone no longer exists** is matched by name. Blockbench ignores it, but the addon exported it.
- The files that the `animations` of `config.json` asks for are added too.

Checked with 344,580 samples of the 732 animations against the formulas of Blockbench: none is wrong. Of 713 animations that were
also exported, 698 are the same; the other 15 are of projects changed after the export. 31 values use functions that BBS does not have
(`query.position`, `query.head_x_rotation`...) and stay at rest, which the log tells.

`loop` is not read: BBS does not keep it in the animation, and the action of the form decides it.

## 12. BB3: exporting

`BlockbenchWriter`, `BlockbenchAnimationWriter` and `BlockbenchCurve`, and **Export to Blockbench** in the tools menu of the model
editor, in every language. The file goes to `export/models/` in the game folder, not beside the model: there it could replace the
project of the author, or be taken for it. It exports the saved files, so it asks to save first.

- **Curves:** the types of Blockbench when they give the same result. If not, bezier keyframes with handles that keep the shape.
  Only the easings that Blockbench does not have are made of short lines, and the final message counts them.
- **A bone with its pivot away from its place** is moved to one point, together with what it holds.
- **Meshes** are written as triangles. Shape keys are not written.

Checked by writing and reading again 207 projects and 202 native models: the geometry is the same, except for triangles without
surface in one model, and so are 1.2 million samples of their animations. 150 made-up models with moved pivots and mixed curves
too, except for small differences in the easings made of lines. Not opened in Blockbench, and the action was not tried in the game.

## 13. BB4: reload, conversion and guide

- **Reload:** `ModelManager` counts the changes of the files of each model. If one arrives while the model is read, it is read again,
  so a file that was half written, or an old one, does not stay. This is for every format. Saving a project that is beside the model
  in use no longer reloads it.
- **Conversion:** opening the geometry editor on a project offers to make `model.bbs.json` (`BlockbenchConverter`). A native cube
  cannot have its own texture nor a negative size, so those become meshes. The images go to `model.png` and
  `textures/<material>/default.png`, and files that exist are not replaced.
- **`ModelMesh.toData`** wrote the vertices with the origin of the mesh already added, so it was added again when read. Fixed.
- **Guide and checklist:** [`how-to-blockbench-models.md`](how-to-blockbench-models.md).

Checked outside of the game: 207 projects converted and read again have the same corners, UV and animations, and the 36 with several
textures the same images. In 40 saves written in two halves while the model was asked for, none ended with an old or failed model.

## 14. Animated textures

A texture whose frames are one under the other is animated as the project says: `BlockbenchFrames` counts them like Blockbench
does, from the shape of the image and of the area its UV covers, and makes a `.mcmeta` for the copy in the cache. A PNG in the
folder is animated the same way when it has no `.mcmeta` of its own. Converting and exporting keep the frames. Exporting changes the
UV size of a texture when Blockbench would count other frames than the ones it has, also for one that is not animated.

BBS does not blend one frame with the next (`interpolate`), but keeps the option. When two textures of a project are called the
same, their materials are now named in the order of the project; before, they could swap from one start of the game to the next.

Checked outside of the game: the 22 animated textures of the projects at hand, exported at four UV sizes and read again.
