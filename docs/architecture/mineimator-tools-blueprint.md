# Mine-imator tools — blueprint (MI15 to MI18)

> **Status:** approved (2026-12-28). All of them are done. It continues [mineimator-parity-blueprint.md](mineimator-parity-blueprint.md) (MI8 to MI14). That one was about what a project loses when it is imported; this one is about what the program itself can do. The reference is `MICB-RUST-DEV` (MIT); nothing is copied from it.

## 1. Problem

MICB has tools for animating that CML does not: a cycle repeated between two keyframes, keyframes saved to a file, and the moving blocks of a scenery as objects. Patterned lights were on the list too, but most of that exists.

## 2. Findings

Read in the code of MICB, CML and IRL-CAL, and in the files of an installed Mine-imator:

- **Cycles.** `load_loop` puts a `.miframes` from the picked keyframe of a character to its next one, again and again; the last one is cut at the end. What the file puts on the character itself is left out.
- **The cycles that come with Mine-imator are in older formats.** Of its 115 files, 19 are in format 35. The ones of a person are in format 24, and `MineimatorFrames` refuses them. All 115 use only place, turn, scale, bend and easing. Of those, the one name that changed since is `BEND_ANGLE`, now one for each axis.
- **They are not ours to give.** They are inside the data of Mine-imator, so they can only be read from where the person has it, as `MineimatorInstallation` does already.
- **Pasting `.miframes` exists** (`MineimatorFramesFile`), from the cursor on. A cycle is the same paste more than once.
- **Saving is the hard way round.** On import each bone is solved from where its part is (`MineimatorSkeleton.record`). To save, that has to be undone: the turn around the height, the rest of the part, the bend that children follow and, for a person, the other pivots.
- **Some curves of CML have no name in MICB** (hermite, Akima, NURBS, automatic and others). They have to be saved as more keyframes.
- **Moving blocks.** MICB splits 28 kinds: chests, doors, trapdoors, fence gates, signs, banners, levers, buttons, pistons, bells, heads, pots and others. `BlockForm` already draws any state with its NBT, so signs and banners look right alone, and `open_progress` opens chests, shulker boxes and the enchanting table. The rest move by turning the block around its hinge.
- **`StructureForm` cannot hide one block.** `block_overrides` replaces every block of a kind.
- **Patterned lights already work.** The spotlight of IRL-CAL has a picture with turn, size and invert, and the importer already gives it the texture of the light (`ImportedLight.mask`). Only the size, the offset and the repeat of MICB are lost.

## 3. Phases

Each one compiles, is checked and is a commit of its own.

### MI15 — Repeat between two keyframes

With one keyframe of a model picked and another one after it, the menu of the track has **Repeat a cycle**: Walk, Run, or a `.miframes` file.

| Class | Role |
|---|---|
| `domain/mineimator/MineimatorCycle` (new) | Pure: where each repetition starts and where the last one is cut |
| `MineimatorFramesFile` | `paste` takes an end; what is after it is left out, with the value at the end as its last keyframe |
| `MineimatorInstallation` | Opened by its folder too, and gives the cycle of a character |
| `MineimatorFrames` | Reads the old name of the bend, only for the files of the installation (Q1) |
| `MineimatorFramesActions` | The menu, the folder of Mine-imator when it is not known, and one undo step |

- The keyframes that the bones have inside the range are replaced. The ones at both ends stay as they are, so the pose goes in and out by itself.
- The object itself is not touched: the person moves it from one place to the other.
- Walk and Run show only when the model has them: a person, or an imported character with the name of one.

### MI16 — Save `.miframes`

The menu has **Save for Mine-imator**: the picked keyframes of a model, placed from the first one, in format 35.

| Class | Role |
|---|---|
| `domain/mineimator/MineimatorUnsolver` (new) | Pure: from the pose of a bone to the values of its part, the inverse of `MineimatorSkeleton` |
| `domain/mineimator/MineimatorFramesWriter` (new) | Writes the JSON: values, easing, length and tempo |
| `MineimatorEasing` | Gives back the name of a curve, or none when MICB has not got it |
| `MineimatorFramesFile` | `write`, next to `read` |

- It saves place, turn, scale, bend, color, opacity and visibility.
- A curve that MICB does not have is saved as a keyframe per frame, only between those two.
- What cannot be saved (IK, physics, modifiers) is told when it ends, not dropped in silence.
- It saves the bones, not the place of the replay: that one is in the world and is moved by other tracks.
- In Mine-imator a part takes the color of the one it hangs from and is hidden with it. The color is divided by that one, and when it would have to be lighter it is told.
- The file has the first tempo (20, 24, 25, 30...) whose frames are where all the keyframes are.
- Between two keyframes, the movement is compared with the one that Mine-imator would make, tick by tick. Only where they differ by more than the import allows (half a degree, 0.04 pixels) there is a keyframe for each tick.
- **Test:** open a file, save it and open it again: every bone within 0.01 pixels and 0.01 degrees, for a person and for two imported models. This check is kept (`tools/check_mineimator_import.py`), because a mistake here breaks the files of others.

### MI17 — Blocks of a structure as objects

The panel of a structure has **Separate the moving blocks**: each one becomes a body part of the structure, with its name, and the structure stops drawing it.

| Class | Role |
|---|---|
| `forms/structure/StructureHidden` (new) | Pure: the places that are not drawn, as text |
| `StructureForm` | `hidden_blocks`, empty by default |
| `StructureRenderData` | A variant without those blocks, as `withVariant` does |
| `forms/structure/StructureParts` (new) | Which blocks move and their hinge, and the body part of each one |
| `UIStructureFormPanel` | The button, with a list to choose which ones, and another to put them back |

- Body parts and not replays: they follow the structure, and their keyframes are in its tracks.
- A door is one object of two blocks, and a double chest too.
- The order: chests and shulker boxes, doors, trapdoors and fence gates, signs and banners, levers and bells. Pistons, buttons, pressure plates and hooks stay out: their moving piece is not a block of its own.
- At most 200 at once, and it asks from 50 on.

### MI18 — What is left of the patterned lights

| Class | Role |
|---|---|
| `api/film/ImportedLight` | `maskScale`, at the end of the record |
| `MineimatorLights` | Reads the size of the pattern |
| IRL-CAL `ImportedLightForms` | Puts it on the size of the picture, with its keyframes |

- IRL-CAL has one size and MICB two, and there a bigger number makes the picture smaller. What does not change in the film (two sizes, offset and repeat) goes into a copy of the picture (`MineimatorPattern`), so it is exact.
- When it changes and does not fit in the size, the mean of the two sizes is used and the report says it.
- In Mine-imator the picture turns with the lamp, and IRL-CAL drew it upside down and always along the height of the world. `ImportedLight` says where the lamp points and where its top is, and IRL-CAL gets the turn of its picture from that. The lights that are made by hand look the same.
- IRL-CAL only takes how light the picture is, so a picture with colors lights without them.
- It touches the repository of IRL-CAL, with a commit there.

## 4. Out

- Turning a video into the pattern of a light.
- Making cycles of our own, or copying the ones of Mine-imator into the mod.
- Writing a whole `.miproject`.

## 5. Checks

Compile, order of imports, the checks of `tools/`, and the parity of languages (every new text in the 22). At the end of each phase, the game against MICB in the isolated folder, as in MI8 to MI14. MI17 also with a shader pack.

## 6. Risks

- **The inverse of the bones (MI16)** is the only part that may not come out exact: an uneven scale with a turn skews a part, and a pose cannot say it. It would be told as approximate.
- **Old films** do not change: `hidden_blocks` is empty by default.
- **MI17 bakes the structure again** each time a block is separated. All of them go in one change.

## 7. Questions

| # | Question | Recommendation |
|---|---|---|
| Q1 | The cycle of a person is in format 24, and only the newest format is read. Make an exception for the cycles of the installation? | Yes: it is one name that changed. Projects stay at 35 only |
| Q2 | Does the cycle ask for its speed? | Not at first: it goes at the one of the file, as in MICB |
| Q3 | Separated blocks: body parts or replays? | Body parts |
| Q4 | May IRL-CAL be changed for MI18? | Yes, but last: it is the smallest gain |
