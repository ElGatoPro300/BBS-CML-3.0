# U7: 26.4 in the unified branch — blueprint

> **Status:** approved and done on 2027-01-01: built, checked and compared with the branch `26.4`. Nobody has opened it in the game yet, nor the eight older versions after U7.2. What came out different from the plan is in [section 9](#9-result).
> Part of [unified-master-plan.md](unified-master-plan.md), phase U7. Measured on 2027-01-01 with `master-for-smart` at `f8f6a88e94` and the branch `26.4` at `917b4cdedc`, which has all of `26.3`.

## 1. Goal

`./gradlew build -Pmc=26.4.1` builds from `master-for-smart` and behaves like its branch. The other eight versions still build and do not change for the user.

26.4 draws with Vulkan, through RenderPearl, the drawing library of the game. **No class of its jar names OpenGL**, and there is no fallback to it. The jar of the branch already fulfils it: 0 of its 6422 classes, against 313 of the 6424 of 26.3.

## 2. What was measured

Against the branch `26.3`, the branch `26.4` changes 434 Java files, adds 22 and removes 27. That is a size like the one of 26.3 against 26.2 (490 changed).

The unified code was compiled for 26.4.1 in a copy outside of the repository, with the folders of 26.3:

| | Errors | Files |
|---|---|---|
| Server and common | 13 | 10 |
| Client, shared code | about 120 | 72 |
| Client, folders of versions | about 1180 | 159 |

An error hides others, so more will show up. Most of them are in the folders, which is where they should be.

**The compiler does not see the worst part.** The OpenGL classes are still in the libraries of 26.4, so a call to them compiles, and fails or does nothing in the game. Of the shared files:

| Shared files | Count |
|---|---|
| With real calls to OpenGL | 84 |
| Only with its constants, like `GL11.GL_NEAREST` (the compiler writes the number: nothing to do) | 29 |
| Changed in a real way by the branch 26.4, other than state and small lines | 123 |
| Of those, without any call to OpenGL | 63 |

The most used calls are `glGetInteger` (40 files), `glBindTexture` (21), `glIsEnabled` (16), `glGetUniformLocation` (14) and `glPixelStorei` (12): nearly all save the state, put it back, or give a texture.

## 3. Decisions

### D1 — Names and libraries

- Target `26.4.1`: Java 25, loader `>=0.20.1`, Fabric API `0.170.0+26.4.1`, Sodium `mc26.4-0.9.4-fabric`, Iris `1.12.5+26.4.1-fabric`. They are the ones of the branch, and they were downloaded and tried.
- `gradle/names/26.4.1.names` goes over the ones of 26.3, for what only moved (`RenderPipeline`, `RenderPipelines`, `VertexFormat`, `AbstractTexture`, `DynamicTexture`, `LevelRenderContext`...). It is the cause of most errors.

### D2 — The state of the drawing

`GlState` stays as the only way to set it, with the numbers of OpenGL as its values (D2 of [U5](unified-1.21.11-blueprint.md)). In 26.4 it turns them into `BlendFactor` and `CompareOp`, and keeps them as what the next pipeline is made with, as its branch does (`GlOverrides`, `PipelineVariants`).

What the shared code still asks OpenGL directly goes to adapters, in **all** the versions:

| Today in the shared code | Will be |
|---|---|
| `glGetInteger`, `glIsEnabled`, `glGetBoolean` to save and put back | A snapshot of the state, which is taken and given back whole |
| `glBindTexture`, `glTexParameteri`, `glPixelStorei`, `glTexImage2D` | `TextureBinds` and `Texture` |
| `glGetUniformLocation`, `glUniform…` | `bbs$uniform` |
| `glGenBuffers`, `glVertexAttribPointer`... | The class that owns the buffers, in each folder |
| `glReadPixels`, `glGetTexImage` | One reader of pixels |

In the older versions each adapter makes the same calls in the same order, so they do not change.

### D3 — Textures keep their number

The branch 26.4 gives each texture an invented number (`GpuTextureRegistry`), so the code that passes an `int` stays shared. Only who creates, fills or reads a texture is different.

### D4 — What is really different goes whole to its folder

Some files have another design in 26.4, and an adapter would only hide it: `Texture`, `ModelVAO`, `BOBJMeshBuffers`, `FramebufferEmission`, `VideoRecorder`, `DetachedWindowPresenter`, the effects of the screen (`ui/film/effects`) and their programs. The older version goes to `to263`, and the one of 26.4 to `mc264`. An effect with both a shared part and a drawn part is split first, so only the second one is copied.

Expected: between 40 and 60 files of the shared code. If it goes over 80, it is stopped and looked at again with the owner.

### D5 — The build refuses OpenGL in 26.4

A new mark in the targets, `"vulkan": true`. With it, `build` looks for `org/lwjgl/opengl` and `renderpearl/backend/opengl` in the compiled classes, and fails with the list of the ones that name them. It is the only thing that protects this version from a shared change that compiles and breaks in the game.

### D6 — What its branch fixed is kept

The [audit of Vulkan](https://github.com/ElGatoPro300/BBS-CML-3.0/blob/26.4/docs/architecture/vulkan-parity-audit-26.4.md) of the branch has nine problems already solved, such as the state that leaks between draws, the front faces, the "mix" of the outlines and the speed of the models. None of them would fail in a check, so each one is looked for by name in the comparison. The audit and the migration plan come to this branch with the code.

### D7 — Iris and IRL CAL

- The mixins of Iris that touch OpenGL stay out of 26.4: nine in `iris` and seven of the game.
- IRL CAL uses in 26.4 `BBSRendering`, `BBSShaders`, `Draw`, `RenderPassState`, `Texture`, `StencilFormFramebuffer` and `SoftTransparency`. They keep their name, package and methods, so it does not have to change.

## 4. Folders

| Folder | Versions | Change |
|---|---|---|
| `mc264` | 26.4.1 | New |
| `to263` | all but 26.4.1 | New. What draws with OpenGL |
| `from263`, `mc263` | 26.3 and 26.4.1, or only 26.3 | SDL, the gamepad, the pen and the blocks of values are shared by both. What is left of OpenGL stays in `mc263` |
| The others | as in U6 | What 26.4 changes leaves the folders `from…` for one that ends in 26.3 |

## 5. Steps

Each step is one or more local commits. 26.4.1 is `unfinished` until U7.5.

| Step | What | How it is checked |
|---|---|---|
| **U7.1** | The target, its names and the server side | The server side compiles for 26.4.1. The other eight build |
| **U7.2** | The calls to OpenGL of the shared code go to adapters | The order of the calls of each method, equal before and after in the older versions, and `check --all` in the eight |
| **U7.3** | The base of 26.4: state, textures, framebuffers, programs, buffers | It compiles by parts |
| **U7.4** | Forms, effects, interface, video, windows, Iris and mixins | `build` of 26.4.1, with D5 |
| **U7.5** | Comparison with its branch, documents | Jar, mixins, calls and the nine problems of D6. The nine versions build and pass their checks |

**A test in the game is wanted after U7.2**, with 1.21.1 and 26.3: it changes draws of the eight versions that already work, and no check sees the screen. If something looks wrong later, this tells whether it came from there.

## 6. Risks

| Risk | Answer |
|---|---|
| A call to OpenGL that compiles and breaks in Vulkan | D5 |
| A state that is not put back | The snapshot of D2. In 26.4 it is also cleared in each frame, as in its branch |
| U7.2 breaks a version that works | It is a step of its own, before adding 26.4, with its comparison and its test |
| The tests in the game of U4, U5 and U6 are not confirmed | An older mistake would look like one of U7. It is better to test before U7.2 |

## 7. The work that goes on in `master`

> Done on 2027-01-01, after U7. See U8 in the [plan](unified-master-plan.md).

`master` has **42 commits that are not here** (from `e0b16891ed` to `3e74c1ce9d`): the constraints, the paths and the body parts of the replays. They change 392 files, and use the names of Yarn. The version branches do not have them either.

They are not part of U7, but U8 cannot start without them, and each new commit in `master` makes it larger. Proposal:

1. Agree with who works in `master` on a day from which the new work is done in `master-for-smart`.
2. Bring all of them at once, as its own phase between U7 and U8: their names are changed as in U1, and then they are merged and built in the nine versions.

## 8. Decided by the owner

1. The blueprint is approved, with its steps done in one go: the stop after U7.2 for a test in the game was skipped.
2. The work of `master` is brought after U7.

## 9. Result

- **36 shared files** have a version of their own for 26.4 (D4 expected 40 to 60).
- **D5** is `gradle/vulkan-check.gradle`. It looks at the methods and fields that a class uses, not at the classes it names: the compiler leaves the name of `GL11` in a class that only has one of its numbers.
- **The snapshot of D2** is `DrawState`, which reads the state in every version, and `OutlineGlState`. The values of a program are set with `GpuUniform.of`, which took the place of `bbs$uniform` because a program of 26.4 is not an object of ours.
- **`GlState.depthMask(true)` is not "write the depth" in 26.4**: it goes back to what the pipeline says, which may be not to write. `GlState.writeDepth(true)` is for what has to write always. The same goes for culling: the state can turn it off, but not on for a pipeline that does not have it (`Programs.closed`).
- **Against its branch:** the same resources, shaders and texts. Only four classes are missing, which the adapters replace (`ActionEntityData`, `WorldControlHelper`, `ColorMaskTextures`, `EntityAccessor`). The problems of D6 were looked for one by one, and their fixes are here.
- **IRL CAL 2.1** finds in the nine jars every class, method and field it uses. It does not have to change.
- **Limitation that its branch already had:** the preview of "pixelate" and "erase" of the multilink editor is not seen in 26.4, as `Batcher2D.texturedBox` does not take a program there.
