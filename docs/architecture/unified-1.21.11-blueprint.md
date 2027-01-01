# U5: 1.21.11 in the unified branch — blueprint

> **Status:** approved by the project owner. **U5.1 to U5.6 are done**: the five versions build and pass their checks, and 1.21.11 was compared with its branch. Only the test of 1.21.11 in the game is left.
> Part of [unified-master-plan.md](unified-master-plan.md), phase U5. Measured on 2027-01-01 with `master-for-smart` at `729c426bf0` and the branch `1.21.11` at `788cc7f8c8`.

## 1. Goal

`./gradlew build -Pmc=1.21.11` builds from `master-for-smart` and behaves like its branch. 1.20.1, 1.20.4, 1.21.1 and 1.21.4 still build and do not change for the user.

1.21.11 is also the base of 26.x: of the 784 Java files that change between the branches 1.21.4 and 1.21.11, 26.1 leaves 483 as they are. What is decided here is used again in U6, and in part in U7.

## 2. What was measured

The shared code was compiled against 1.21.11 in a copy outside of the repository, with the names already changed (section 3). What is left is the real work:

| | Errors | Shared files |
|---|---|---|
| Server and common | 233 | 62 |
| Client | 2442 | 389 |

For comparison, 1.21.4 changed 381 files against 1.21.1, and 1.21.11 changes 784 against 1.21.4. This phase is about three times U4.

A sample of half of the client errors, by cause:

| Cause | Share | Shared files | Solved by |
|---|---|---|---|
| State of the drawing (`RenderSystem.enableBlend`, `depthMask`...) | 43% | 163 | `GlState` (D2) |
| Names and small changes | 15% | 107 | Rename table (D1), small adapters |
| Textures (`setShaderTexture`, ids of textures) | 11% | 64 | `TextureBinds` (D3) |
| Uniforms, color, fog, lights and matrices | 8% | 59 | `GpuUniform`, `DrawLook` (D3) |
| Interface | 6% | 45 | `GuiDraws`, `GuiMatrices` (D5) |
| Targets and buffers | 5% | 34 | `RenderTargets`, `VertexBuffers` |
| World, entities and items | 4% | 38 | D6 |
| Saved data of the game (NBT) | 4% | 9 | `Tags` (D6) |
| Layers (`RenderType`) | 2% | 5 | `LayerStates`, `GameLayers` |

An error hides others, so more will show up while it is done. The mixins do not show here: most of them fail only in the game.

## 3. Decisions

### D1 — The old versions are compiled with the new names

1.21.11 renamed and moved official classes: `ResourceLocation` is `Identifier`, `RenderType` is in another package, `Util` too, and so on. 192 shared files import one of them. An adapter cannot solve an import, and a copy per version of 192 files is not acceptable.

Loom can put a small table over the official names. Each older version gets one that gives its classes **the name they have in 1.21.11**. The sources then have a single name, the one that 26.x also has, where the game comes without any table.

- `gradle/names/<version>.tiny`: about 95 lines for each of the four versions. Only classes that are the same thing under another name. Each inner class has its own line.
- `build.gradle`: `loom.layered { officialMojangMappings(); mappings(file) { mergeNamespace 'official' } }`. Without `mergeNamespace` Loom fails with conflicts of names.
- A class that kept its identifier but is now another thing (`BakedModel`, `Uniform`, `GameProfileCache`, `BakedGlyph`) is **not** in the table. It gets an adapter.

**Tried:** 1.21.1 was built whole like this. Its jar has the same files as the one of today, and 6384 of its 6387 classes are identical. The three others only differ in the internal name of a parameter. The mixins were remapped with no new warning. 1.21.4 also compiles. So players and addons see no change.

**Known detail:** moving a class takes it away from its old package. In the development game, one constructor (`Projectile`) needs a line of access widener. The published jar does not need it.

### D2 — `GlState` for the state of the drawing

`RenderSystem` lost the blend, the depth, the culling, the color mask, the scissor and the polygon offset. The shared code will call `mchorse.bbs_mod.graphics.GlState`, the name that the branch 26.4 already uses for this.

- Its values are the numbers of OpenGL, as in the code before it. The compiler writes the number itself in the class, so 26.4 needs no class of OpenGL for them.
- In the OpenGL versions it calls the cached state of the game. In 26.4 it keeps what its pipelines are made with.
- It is a change of names, without a change of order: each call is replaced by one call.

### D3 — A program keeps working as it does now

In 1.21.11 the game draws with pipelines: an object with its program, its blend and its depth, all fixed. BBS changes those per form and per modifier, so the branch draws its own geometry with `ImmediateDraw` and `ShaderDrawScope`, and keeps the state of the caller. That stays, as it is tested with Iris.

The shared code does not learn about pipelines:

| Shared call, as today | In 1.21.11 |
|---|---|
| `Programs.use(program)` | Remembers the program and its pipeline |
| `program.bbs$uniform(name).set(...)` | `GpuUniform`, a class of BBS in each folder. Keeps the value, and sends it when it is drawn |
| `DrawLook.setTexture(unit, texture)` | `ShaderDrawScope.setShaderTexture` |
| `DrawLook` (color, texture matrix, projection, lights, glint, width of the lines), `ShaderFog` | The blocks of uniforms that `ShaderDrawScope` binds |
| `Meshes.draw(mesh)` | `ImmediateDraw.draw(mesh, pipeline, program, true)` |
| `VertexBuffers` | `ImmediateDraw.Mesh` |
| `BBSPrograms.getModel()`... | The pipelines of its `BBSShaders` |

The 102 places that choose a program and the 82 that draw a mesh stay as they are.

### D4 — The files of the programs

The 1.21.11 branch has no `.json` of programs, and its sources read blocks of uniforms. The `.json` go to a folder of the older versions. A source that only differs in its declarations stays shared, with them in an include per folder. One that really differs goes whole to each folder.

### D5 — The interface

The interface of 1.21.11 is recorded first and drawn at the end, and its matrices are 2D (`Matrix3x2fStack`).

- `GuiMatrices` (push, pop, translate, scale, rotate) hides the two kinds of matrix. `matrix` gives the place of what is flat, and `space` the matrices of what has depth, like the model of a form.
- `Batcher2D` stays shared. What it fills goes to `GuiFill`, which receives the corners: the older versions draw them at once, and 1.21.11 keeps them in the meshes of its branch (`GuiQuadMesh`, `GuiTriangleMesh`, `GuiTextMesh`).
- The backgrounds of the dashboard, the lines, the envelopes of the clips and the keyframes fill with `GuiFill` too. This changes what an addon writes for its own shape of a keyframe (`IKeyframeShapeRenderer`) or its own line (`ILineRenderer`): it receives a `GuiFill` instead of a builder and a matrix.
- `GuiDraws.separate` and `restoreState` exist since U4, and already mark where the order matters.

### D6 — The world and the data

- `Tags` reads NBT: in 1.21.11 each read returns an `Optional`. Its entities and block entities save with `ValueInput` and `ValueOutput`, inside `PlatformBlockEntity`, `SavedLiving` and `SavedProjectile`, which give the shared code a compound as always.
- `EntityData` saves and loads whole entities, `EntityLinks` has what ties them to others, `Players` and `Operators` have the profiles and the permissions, and `EditingRule` the game rule, which in 1.21.11 is `bbs:bbs_editing`.
- The client reads NBT with the methods of the game in many places. They move to `Tags` in U5.5, as its side compiles.
- Entities, items and block entities are sent to a queue and drawn later. `PlatformEntityRenderer`, `PlatformItemRenderer` and `EntityDraws` exist since U4, and get a third implementation with `FormRenderCommands`.
- The events of the world of Fabric changed of package and of arguments. `WorldEvents` registers them, and gives the shared code a `SceneContext`. Only `FilmEvents`, which addons use, keeps the context of Fabric, in a file per folder.

### D7 — Iris

`IrisUtils` stays shared. Each difference of Iris 1.10 goes to an adapter, and `IrisCustomPass`, `IrisFormPipelines` and `IrisRawTexture` only exist for 1.21.11.

### D8 — The fixes of speed of the branch

They are kept whole: `MappableRingBufferMixin`, `ProjectionCache`, `UniformLocations` and a single scope for each model. They are the result of profiling, and losing one would not fail in any check. Section 6 looks for them by name.

### D9 — IRL CAL

IRL CAL uses by name `BBSShaders`, `Draw`, `Framebuffer`, `ImmediateDraw`, `ShaderDrawScope`, `RenderPassState`, `BBSRendering`, `MorphRenderer` and `EntityPreviewRenderHelper`. In 1.21.11 they keep their name, package and methods. IRL CAL does not have to change.

## 4. Folders

| Folder | Versions | Change |
|---|---|---|
| `to1214` | 1.20.1, 1.20.4, 1.21.1, 1.21.4 | New. The old rendering: programs, buffers, immediate interface |
| `mc12111` | 1.21.11 | New |
| `from1214` | 1.21.4, 1.21.11 | New. What was in `mc1214` and did not change |
| `mc1211to1214` | 1.21.1, 1.21.4 | New. What was in `mc121` and changed in 1.21.11 |
| `mc1204to1214` | 1.20.4, 1.21.1, 1.21.4 | New. What 1.20.4 changed, and 1.21.11 changed again |
| `from1204`, `mc121` | also 1.21.11, where they fit | A file that does not fit moves to `mc1211`, `mc1214` or `to1214` |
| The others | as in U4 | |

1.21.11 is not `unfinished` any more: `buildAll` builds it with the others.

The sources of the programs are in `to1214`, `mc1211to1214` and `mc12111`: nearly all of them read blocks of uniforms in 1.21.11, so the include per folder of D4 was not worth it.

`mc12111` is not split for 26.x yet. That is done in U6, when it can be seen which files are equal.

## 5. Steps

Each step is a local commit, and after each one the versions that build must still build and pass their checks. Steps 1 to 4 do not add a version: they only prepare the shared code, so a mistake shows in the four that work today.

| Step | What | How it is checked |
|---|---|---|
| **U5.1** | New names in the whole code, the four tables, the line of access | The four jars equal to the ones of U4 |
| **U5.2** | `GlState`, `GpuUniform`, `DrawLook`, `TextureBinds` | The calls counted before and after, by name and by order in each method |
| **U5.3** | `GuiMatrices`, and the corners of `Batcher2D` in an adapter | The same, and the checks of the interface |
| **U5.4** | `Tags` and the small changes of the server side | The checks of data, migrations and collaboration. The server side compiles for 1.21.11 |
| **U5.5** | The folder `mc12111`: programs, interface, entities, items, Iris, mixins | The five versions build |
| **U5.6** | Comparison with the branch, documents | Section 6 |

**A test in the game is wanted after U5.3**, with 1.21.1 or 1.21.4: those steps touch almost every draw of the older versions, and no check sees the screen.

### What U5.6 compared and added

The sources of the shared code and of the folders of 1.21.11 were compared with the branch, file by file. What was missing is in `e23885cfee`:

- The recording of the spear and of the kinds of swing, with its five texts in every language. The tracks exist in all the versions, so a film does not lose them when an older one saves it, but the older ones only show them when the film brings them. `Swings` is the adapter.
- `UseActions` calls the throw of a trident `TRIDENT` in all the versions. 1.21.11 uses `SPEAR`, its old name, for the spears.
- `EntitySelectorNbt`, which 1.21.11 had and did not use, and no capture of the mobs when no selector is enabled.
- The keyframes of blocks, poses and transforms that take an empty value.

What only the branch has and was not copied:

- The channel `player_age`: the project had already dropped it (`5d5c5aa424`, `084e4ed6d3`).
- The rotation override and `setFallFlying` of `IEntity`, `invokeSetLivingFlag` and `captureAlbedo`: nothing uses them, or nothing turns them on.
- The selection of the attachment dot of the physics when it is hidden: here only the visible one is selected.
- `xOld` in `MCEntity` and in the camera of the morphs: the rest of the versions use `xo`, and both are the same at each tick.

What is left to look at in U6: `mc12111` has over 340 Java files, over the 250 of section 7. Most are mixins and drawing. U6 tells which ones 26.x shares, and what can still be extracted is looked at there.

### A trap of 1.21.11

Code can compile and draw another thing. `Programs.use` only remembers a program: a layer that starts to draw takes the one of its own pipeline. So `hijackVertexFormat((layer) -> Programs.use(...))` does nothing there, and `Programs.ofLayer(layer)` has to be asked instead of `Programs.current()`.

## 6. Done when

1. The five versions build, and only `method_34586` cannot be remapped.
2. The 41 checks pass on each one.
3. The jar of 1.21.11 has the mixins, the access and the resources of `build/official-names/bbs-cml-3.1-1.21.11.jar`, and each difference is explained.
4. The sources are compared with the branch: hunk by hunk, and by counting the calls of each name.
5. The fixes of D8 are found one by one.
6. The owner has tested it in the game.

What to look at in the game, apart from section 6 of the plan: what [the notes of the branch](https://github.com/ElGatoPro300/BBS-CML-3.0/blob/1.21.11/docs/architecture/1.21.11-render-regressions.md) leave as not confirmed. They are limits of the branch, not of this phase: inventory with several animated items, framebuffer forms by day and by night with Complementary, and the speed inside of Films.

## 7. Risks

| Risk | Answer |
|---|---|
| A draw of the old versions changes in U5.2 or U5.3 | One call replaced by one call, the count before and after, and the test after U5.3 |
| A uniform is sent later than before, with another value | It is kept when it is set and sent in the next draw of its program, as the older game does |
| The state of Iris is lost between two draws | `ShaderDrawScope` is taken from the branch without changes |
| The interface is drawn in another order | The places where the order matters are marked with `GuiDraws.separate` |
| Loom changes how it reads the table | The version of Loom is fixed with the one of the repository when U5.1 is done |
| `mc12111` grows too much | It is counted at the end. More than about 250 files means that a difference was copied and not extracted |

**Way back:** the steps are separate commits. If the phase stops after U5.1 to U5.4, the four versions stay complete.

## 8. What the owner decides

1. **The plan as it is**, mainly D1 (a small change in `build.gradle` and four tables), as the rest stands on it.
2. **The stop after U5.3** to test one of the older versions in the game, before the new folder is written.
