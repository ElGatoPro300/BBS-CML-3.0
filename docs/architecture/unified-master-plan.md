# One branch for every Minecraft version — unification plan

> **Status:** in progress on the branch `master-for-smart` since 2027-01-01, with the approval of the project owner. **U1 is done**, with the five Yarn versions tested in the game. **U2 is done** for 1.21.1. **U3 is done** (1.20.1 and 1.20.4). **U4 is built and checked** (1.21.4); it still needs the test in the game. **U5 is built, checked and compared with its branch** (1.21.11), with its [blueprint](unified-1.21.11-blueprint.md): it still needs the test in the game. **U6 is built, checked and compared with its branches** (26.1.2, 26.2 and 26.3); it still needs the test in the game. **U7 is built, checked and compared with its branch** (26.4.1, [blueprint](unified-26.4-blueprint.md)): it still needs the test in the game, and so do the older versions, whose calls to OpenGL went to adapters. The 42 commits that `master` had on its own are here since the same day. **U8 is ready** on this branch; what is left of it needs the owner (see its section).
>
> **Goal:** one branch holds the code of all nine Minecraft versions, and one command builds the nine jars. The version branches stop being used.

**Reference:** [IRL CAL](https://github.com/ElGatoPro300/IRL-CAL) already works this way (`gradle/minecraft-targets.json`, `src/platform/`, the `buildAll` task). BBS CML takes its structure, not its files: it is about eight times larger, so some decisions differ (section 3).

---

## 1. Where we are

Measured on 2026-12-30, with `master` merged into every branch. Only `.java` files under `src/` are counted.

| | Files |
|---|---|
| Different paths over the nine branches | 4773 |
| Identical in the nine branches | 3304 (69 %) |
| With two or more versions of their content | 1374 (1156 client, 218 main) |
| Missing in at least one branch | 203 |
| With different content, though no branch uses Minecraft, Fabric, Iris, Sodium or LWJGL in them | 84 |

Size of each step between neighbouring versions:

| Step | Files | Lines added / removed | Note |
|---|---|---|---|
| 1.20.1 → 1.20.4 | 54 | 146 / 278 | |
| 1.20.4 → 1.21.1 (`master`) | 360 | 2582 / 3237 | Java 17 → 21 |
| 1.21.1 → 1.21.4 | 328 | 3232 / 2147 | |
| 1.21.4 → 1.21.11 | 719 | 15177 / 9254 | New render pipeline |
| 1.21.11 → 26.1 | 1131 | 17617 / 17007 | Yarn → official names, Java 21 → 25 |
| 26.1 → 26.2 | 300 | 2770 / 1773 | |
| 26.2 → 26.3 | 539 | 9658 / 3620 | |
| 26.3 → 26.4 | 480 | 10919 / 13703 | Vulkan only |

The differences gather in `mixin/client` (188 files), `forms/renderers` (166) and `ui/film` (95).

Outside Java, these also differ: about 119 shader files, the 22 language files (198 lines that only some branches have), `bbs.accesswidener`, both mixin lists, `fabric.mod.json`, and `tools/`.

---

## 2. What must not change

1. **Saved data.** Films, forms, models, settings and their ids load the same as before, in every version.
2. **The jars.** Same names (`bbs-cml-<mod version>-<mc version>.jar`), same mod id and same addon API. IRL CAL and the other addons must work without a rebuild.
3. **Features.** Each version keeps what it has today. A feature that one version lacks is not added during this work, and none is lost.
4. **26.4 stays Vulkan only.** No OpenGL call or fallback reaches that target.
5. **History.** No branch is deleted before its work is tagged and reachable from `master`.

---

## 3. Decisions

### D1 — Official (Mojang) names in all the code

26.x only has official names, and the older versions use Yarn. IRL CAL writes Yarn and translates its sources for 26.x in each build. For BBS CML the proposal is to **move the five Yarn versions to the official names once**, with Loom's `officialMojangMappings()` and its mapping migration.

- One set of names in the repository, no translator to maintain, and errors point to the real source line.
- It removes the renames from the 1.21.11 → 26.1 step, the largest one.
- The jars of 1.x are still published in intermediary names, so compiled addons are not affected.
- Cost: one very large mechanical commit in each branch. Text targets in mixins and the access widener need a review by hand.

If the test in U1 fails, the fallback is the source bridge of IRL CAL.

### D2 — Where the code of each version lives

```text
src/main, src/client          shared by all the versions
src/versions/<name>/main      only for the targets that list <name>
src/versions/<name>/client
gradle/minecraft-targets.json the versions, their dependencies, Java and folders
```

A folder is named after what it adapts, not only after a version (`render-legacy`, `render-pipeline`, `render-vulkan`, `mc120`...), so several targets can share it. Each one can hold `java` and `resources`.

A file that differs is solved with the first of these that fits:

1. **Make it equal.** The difference is accidental, or code valid for all the versions exists.
2. **Extract the difference.** The class goes to the shared code and calls a small adapter, which has one implementation in each folder.
3. **Whole file per folder.** Only when almost all of it differs: mixins, render backends.

Rules:

- A target never sees the same path twice. The build fails if two of its folders, or a folder and the shared code, have it.
- No copy of a large class for a difference of a few lines: that is case 2.
- No conditional comments (Stonecutter style) and no `if (version)` spread over the shared code.
- Domain code is always shared. It never goes in `src/versions`.

### D3 — Shared code is Java 17

1.20.1 and 1.20.4 compile for Java 17. Shared code cannot use newer syntax or library methods, such as `List.getFirst()`. Folders used only by newer targets can.

### D4 — One version in each Gradle run

```bash
./gradlew build -Pmc=1.21.11      # one version
./gradlew runClient -Pmc=26.4.1
./gradlew buildAll                # the nine, one after another
```

Without `-Pmc`, the version is 1.21.1, as `master` today. The Loom plugin is chosen by version, since 26.x uses another one. Each version has its own Gradle cache folder. The Maven mirror and NeoForge tasks are kept.

### D5 — The work happens in `master-for-smart`

Decided by the owner (2027-01-01): everything is done in `master-for-smart`. `master` stays as it is, and the version branches stay frozen, or are deleted once their code is here. Nothing is pushed meanwhile. The version branches are where the code of each version is taken from.

---

## 4. Entry conditions

- [ ] The features and fixes in progress are finished and tested, and the owner says that the versions are good.
- [ ] `master` is merged in all the version branches, with nothing uncommitted.
- [ ] The nine branches build.
- [ ] A release, or at least the nine jars, is kept as the reference to compare with.
- [ ] Other contributors know about the freeze, and their open branches are merged or postponed.
- [ ] The owner approves changing the Gradle files. `CONTRIBUTING.md` forbids it, so this needs an explicit yes.

**Freeze:** no new features from U2 to U8. New work goes to `master-for-smart`.

---

## 5. Phases

Each phase ends with its commits and its checks before the next one starts.

### U0 — Reference and cleanup

Done in the current branches, with the usual merges. It can start before the freeze.

- Tag the nine branches (`pre-unify/<version>`) and keep their jars.
- Make the accidental differences equal: the 84 files that use no game code, the language files and `tools/`.
- Write a temporary tool that compares two jars (classes, methods, resources). It is not committed: see "Removed checks" in `AGENTS.md`.

**Done when:** each remaining difference in those files has a known reason.

### U1 — Official names in the Yarn versions

- Test first on 1.21.1, in a throwaway branch: migrate, build, compare the jar with the reference and open the game.
- If it works, migrate 1.20.1, 1.20.4, 1.21.1, 1.21.4 and 1.21.11 on the same day. Each branch is migrated on its own and the merge between them is recorded without taking its changes, so the usual merges keep working.
- **1.21.1, done outside of the game:** 17 of about 6600 classes differ from the reference, all expected. Three mixins compiled but had lost their target (`ServerPlayerEntityMixin`, `ClientWorldFilmParticlesMixin`, `IsolatedParticleSoundMixin`): only the comparison of the jars and the `Cannot remap` lines show it, so both are read in each version.
- **1.20.1, 1.20.4, 1.21.4 and 1.21.11, done outside of the game:** 16 to 22 classes differ in each one, all expected. What the renamer got wrong without an error of the compiler, besides the same mixins:
  - `GuiRendererMixin` (1.21.11): the texts of `@ModifyArgs` are not translated, and one of them gave no warning at all.
  - `WorldRendererMixin` (1.21.4): the lambdas of the game keep their intermediary name (`method_62215`).
  - `GunProjectileEntity` (1.21.11): its own `lastYaw` and `lastPitch` were taken for the ones of the game. 26.1 does use the ones of the game there, so 1.21.11 may have an older bug to look at.
- **Estimate for all the versions** (sources of 2026-12-31 renamed by a tool): files that differ between 1.21.11 and 26.1 go from 1086 to 359, between 1.21.11 and 26.3 from 1256 to 728, and in the nine versions from 1442 to 1210. In 1.20.1 to 1.21.11 they go up from 873 to 904, from about 18 names that Mojang changed.
- Measure section 1 again and update it. U5 is planned with the new numbers.

**Done when:** the five jars match their references except for expected differences.

### U2 — Version matrix with one version

- Add `gradle/minecraft-targets.json`, `-Pmc`, `buildAll` and the duplicate path check, with 1.21.1 as the only version.
- `bbs-tools check` learns which version it runs on.

**Done when:** the 1.21.1 jar is equal to the one of U1. ✅ 2027-01-01: every class is equal.

### U3 — 1.20.4 and 1.20.1

The smallest step, and the first that uses Java 17 and `src/versions`. The rules of D2 are adjusted here if needed. 1.20.1 also needs its fixed LWJGL version.

**Done outside of the game on 2027-01-01.** `buildAll` builds the three versions, and the 41 checks pass on each one.

| Folder | Versions | Files |
|---|---|---|
| `from1204` | 1.20.4, 1.21.1 | 20 |
| `mc121` | 1.21.1 | 115 |
| `mc120` | 1.20.1, 1.20.4 | 106 |
| `mc1204` | 1.20.4 | 12 |
| `mc1201` | 1.20.1 | 33 |

- **Adapters** are in the package `mchorse.bbs_mod.platform`, one class of the same name in each folder.
- **Access widener:** the shared one, and after it the `bbs.accesswidener` of each folder.
- **Mixins:** the shared lists, and a `bbs.version.mixins.json` and `bbs.version.client.mixins.json` for each version.
- **Resources against the references:** same mixins and same access in 1.20.1 and 1.20.4. 1.21.1 has one more line of access (the sorting of a layer), which its adapter reads.
- **Classes against the references:** the sources were compared with their branches, hunk by hunk. Left different on purpose: `MobPickingVertexConsumer` is gone from 1.20.x, where nothing used it, and a model block in a slot is drawn without its data when there is no world, as in 1.21.1.
- **What the compiler and the checks did not see** in 1.20.x, only that comparison did: vertices without their end (the cubes of the models, the box of a label), the camera turned the other way (its rotation looks backwards before 1.21), the program and the lights of some forms, and mobs that the version does not have. Compare the sources like this in U4 to U7 too.

### U4 — 1.21.4

**Done outside of the game on 2027-01-01.** `buildAll` builds the four versions, and the 41 checks pass on each one.

The folders are split again, as 1.21.4 is the first version without the old programs, item renderers and mob models:

| Folder | Versions | Java files |
|---|---|---|
| `to1211` | 1.20.1, 1.20.4, 1.21.1 | 66 |
| `from1204` | 1.20.4, 1.21.1, 1.21.4 | 16 |
| `mc121` | 1.21.1, 1.21.4 | 66 |
| `mc1204to1211` | 1.20.4, 1.21.1 | 2 |
| `mc120` | 1.20.1, 1.20.4 | 91 |
| `mc1201` | 1.20.1 | 32 |
| `mc1204` | 1.20.4 | 14 |
| `mc1211` | 1.21.1 | 37 |
| `mc1214` | 1.21.4 | 116 |

- **Programs:** the shared code only knows `GpuProgram`, an interface that a mixin gives to the program of the game. `Programs` and `ProgramLoader` adapt the rest. `BBSPrograms` has the ones of BBS, and `BBSShaders` stays in each folder for the addons (IRL CAL uses it).
- **Files of the programs:** all the versions share the ones of 1.21.4, which name their sources as `bbs:core/...`. `ProgramLoader` takes the prefix away for the older ones.
- **Mobs and entities:** `EntityDraws`, `MobModels`, `MobMeasure`, `EntityShadows` and `PlatformEntityRenderer` hide the render states of 1.21.4.
- **Items:** `PlatformItemRenderer`. The `items/*.json` of 1.21.4 are in `mc1214`, and the models they replace in `to1211`.
- **An access widener of a folder** has no header line, as it is written after the shared one.
- **Against the reference:** same mixins (two more: the one of `GpuProgram`, and the arms of a player) and same access (more lines, which the adapters read).
- **Left different on purpose in 1.21.4**, to be equal to the others: an actor turns red when it is hurt, and the bones of a player mob follow the pose of the item it holds. The client checks `FramebufferBindingClientCheck` and `ModelShadowFormatClientCheck` of that branch were not brought.
- **Taken from 1.21.4 for all the versions:** the track of the bundle action, the names of the chroma blocks and of the model block as items, and a few guards of the state of OpenGL.
- **Only the comparison of the sources saw** the state of the textures lost in a framebuffer form, and the state of the interface between its layers. Count the calls of each name in both sources too: it finds what was dropped.

### U5 — 1.21.11

The new render pipeline. It defines the adapters between the old and the new rendering, which 26.x reuses, so it needs **its own blueprint** before any code. It is in [unified-1.21.11-blueprint.md](unified-1.21.11-blueprint.md), approved by the owner.

### U6 — 26.1, 26.2 and 26.3

> **State (2027-01-01):** built, checked and compared with their branches. Nobody has opened them in the game yet.

- **Not obfuscated:** `unobfuscated` in the targets picks the other plugin of Loom, no mappings and the `official` access widener.
- **Names:** the shared code uses the ones of 26.1 (`GuiGraphicsExtractor`, `item`, `text`, `getLightCoords`, `ENTITY`). `gradle/names/<version>.tiny` gives them to the older versions. A game that is not obfuscated cannot be given other names, so 26.2 and 26.3 have `gradle/names/<version>.names`, and `gradle/source-names.gradle` puts them in a copy of the sources (`build/targets/<version>/renamed`), which is what gets compiled. The ones of 26.3 go over the ones of 26.2. The access widener is renamed too.
- **Depth:** it is reversed since 26.2. `DepthConvention` has its comparisons, its clear value and its offsets.
- **Input:** 26.3 uses SDL. `InputCodes` has the codes of the keys and the buttons for all the versions. What only SDL has (gamepad, pen, touch, text composition) is in `mc263`, and the older versions have an empty adapter with the same name.
- **Values of the programs:** in 26.3 they are in blocks (`BBSUniforms`). The shared code sets them with `bbs$uniform`, which works in all the versions, and calls `Programs.send` before a draw that is not one of its own.
- **Texts:** the two that say something else in 26.3 are in its folder, in `strings/version/<language>.json`, which is read over the common ones.
- **The stage after the solid features** is called in 26.3 with the main pass open: `SolidFeaturesStage` keeps it, and `WorldRendererMixin` draws it once the pass is closed.
- **Against the branches:** same resources, access and mixins, other than the languages (here they are the newest for all), three classes that the adapters replace (`EntityAccessor`, `ActionEntityData`, `WorldControlHelper`) and the mixins that were already joined in U5.
- **Left different on purpose:** the general warning of the holes of a dissolve, as each program that loads without them is already named in the log.

26.1 brings the other Loom plugin, Java 25 and an access widener in the official namespace. 26.2 and 26.3 go after it, one by one.

### U7 — 26.4

Its Vulkan rendering gets its own folder. It has **its own blueprint**: [unified-26.4-blueprint.md](unified-26.4-blueprint.md), with its result. The build fails if a class calls OpenGL.

**U3 to U7 are done when**, for each version added:

1. It builds, and so do all the versions added before.
2. Its jar matches the reference, and each difference is explained.
3. `bbs-tools check` passes on it.
4. The owner has tested it in game (section 6).

### U8 — Back to `master`

> **State (2027-01-01):** done in `master-for-smart`, other than what needs the owner: moving `master`, pushing, and what happens with the version branches.

- ✅ The 42 commits of `master` (the constraints, the paths and the body parts of the replays) are merged, up to `3e74c1ce9d`. Their names were changed by the same tool as in U1, in a copy of `master` before and after them, and the difference was merged: 14 pieces of 12 files were done by hand. Against the jar of `master`, nothing that they add or remove in a class is missing in the one of 1.21.1.
- ✅ Each version branch is recorded as merged in `master-for-smart` without taking its changes, so its history stays reachable.
- `master` is an ancestor of `master-for-smart`, so it can go forward to it without a merge, as long as nobody adds commits to it first.
- The owner decides whether `master-for-smart` becomes `master`, and whether the version branches are deleted.
- Update `AGENTS.md`, `CONTRIBUTING.md`, the README and the build docs. Tell IRL CAL if any dependency changes.
- Keep the old branches, without new commits, until one release has gone out from the unified `master`. Deleting them needs the owner's yes.

---

## 6. Testing

A build is not enough: a mixin that no longer finds its target often fails only when the game runs. For each version, in game:

- The game opens and a world loads, with no mixin errors in the log.
- An existing film opens, plays and is saved. It still opens in the old jar of the same version.
- Models, mobs, blocks, items, particles and structures are drawn, with modifiers and color effects.
- All of it again with a shader pack (Iris).
- A short video is exported.
- Two players on a server: sync and collaboration.
- IRL CAL loads and its lights work.

---

## 7. Risks

| Risk | Answer |
|---|---|
| Mixins that name their targets as text are missed by the migration | Compare the jars, review those mixins by hand, open each version |
| `src/versions` fills up with copied classes | The order of D2, and a count of its files at the end of each phase |
| A change for one version breaks another | `buildAll` before each merge. For a small change, its version plus the oldest and the newest |
| Building nine versions is slow | Daily work uses one version. `buildAll` is for merges and releases |
| The freeze gets long | U0 and U1 do not need it, and the branches still work if the plan stops at any point |
| Fixes made during the freeze are lost | List them, and check the list before U8 |

**Way back:** until U8, `master` and the branches are intact, so stopping means leaving `master-for-smart` unused. After U8, the `pre-unify/*` tags and the old branches remain.

---

## 8. To decide before starting

1. Do the nine versions continue? Each one dropped before U3 is work saved.
2. Is D1 accepted (official names for all), or is the source bridge of IRL CAL preferred?
3. Is 1.21.1 still the default version?
4. Who tests each version in game?
