# The dissolve as pixels, in every form

Looked into on 2026-12-27, asked by the user after section 57.12 of [smear-frames-and-motion-lines-blueprint.md](smear-frames-and-motion-lines-blueprint.md). **HM1 to HM7 are written** (sections 9 to 15), and the series is closed; what is left is to see it in the game. It replaces decision D-SF33 of that document.

## 1. What is asked

The holes of a Smear Frames were made by cutting the faces into blocks and leaving some out. Structures leave out **pixels** since 57.10. The user wants that in every form a smear acts on, as the only way: with a shader pack that does not take it there are no holes, and the old way is deleted at the end.

**Answer: it can be done, in all of them.** No form is blocked, and the holes can be the very same ones as today.

## 2. What it costs today

Milliseconds in each frame, only what the processor works out (the sending to the graphics card is apart), `steve_bends_3d` with a tree of 60 blocks and an image on its face. *None* is the same without a dissolve, which is what the pixels would cost.

| | Simple | None | Curved | None |
|---|---|---|---|---|
| Copies, 16, a fixed *Copy dissolve* | 1.6 | 0.8 | 31 | 13 |
| **Copies, 16, a keyed *Copy dissolve*** | **69** | 0.8 | **97** | 15 |
| **The end of the smear, a single draw** | **4.1** | 0.3 | **5.4** | 1.6 |

- The tree is counted in the old way in all of them, and it is 14, 21, 37, 1.7 and 2.6 of those numbers. Since 57.10 its copies have a mask, which is made again too when the value is keyed; the end of a smear still goes in the old way.
- A fixed dissolve of the copies of a model is cheap already. What is slow is a dissolve that **changes**: it is keyed, or it follows the smear. All is cut, chosen and sent again.
- The end of a smear counts once for the actor and once for each of its copies.

## 3. How it would be

**One picture for a form, and not one for each copy.** Whether a block is drawn is `noise of the block >= how many are gone`. The noise never changes: only the second number does. So the picture keeps the **noise** of each block and not whether there is a hole, and the number goes in a uniform. All the copies share it, and a keyed value costs nothing.

**The end of a smear** needs that number for each block. It changes softly over a limb, so a grid of 5 x 5 for each of its six sides is enough, sent with each draw. The picture says for each block, next to its noise, where it is on that grid. Tried with 224,000 blocks of random swings:

| Grid | Blocks decided in another way |
|---|---|
| 2 x 2 | 1.84 % |
| 3 x 3 | 0.39 % |
| **5 x 5** | **0.09 %** |
| 9 x 9 | 0.02 % |

**The blocks stay the ones of each face.** It was tried to find the noise by the place on the limb alone, which needs no picture for the faces. Only 16 % of the blocks of `steve_bends_3d` are on that grid, as its skin is made of cubes that stand a little apart: it would cut its pixels in two. So each face keeps its tile, as in `QuadHoles`.

**Where a vertex says its place.** In the overlay, as in 57.10. It is the same number for a whole draw (the red of a hurt mob), so it goes in a uniform while there are holes. A text has no overlay: there it goes in the light, which is the same for all of it too.

**Who leaves the pixels out.** A patch of the programs, by text and with no parser, so it does not need Iris:

| Programs | Tried (compiled and linked) |
|---|---|
| The game: entities, armor, items, eyes, breeze, swirl | 17 of 17 |
| The mod: emission, darkening, glow, outlines, glints | 8 of 9; `model` has the one of 57.10, to be replaced |
| Texts, of the game and of the mod | 9 of 9 |
| Shader packs: eyes and hand, besides the ones of 57.12 | Complementary 5.10.1 and BSL 8.2.09, all |

**A shader pack that does not take it** shows the form whole. Of the packs of the user there is none. It would be one with a geometry stage in those programs.

## 4. Form by form

| Form | Today | What it needs |
|---|---|---|
| Structure | ✅ Pixels, one picture for all the copies (HM1), and the end of a smear (HM2) | |
| Block grid | ✅ Pixels, with the same picture as a structure (HM3) | |
| Cubic model | ✅ Pixels (HM2). In Simple nothing is worked out in a frame: the buffer at rest is drawn | |
| Armor | ✅ Pixels, as an item (HM3) | |
| Skinned model (BOBJ) | ✅ Pixels (HM5). In Simple the skinning stays in the graphics card | |
| Item, block, mob, what they hold | ✅ Pixels (HM3): a tile for each quad, found by where it is at rest | |
| Billboard, image, video, framebuffer, extruded, fluid | ✅ Pixels (HM4): a picture for the sheet. On a face, with the order of the blocks under it | |
| Label | ✅ Pixels (HM4): each letter is a quad as the ones of section 11, with its place in the light | |
| Geometry outline | ✅ Pixels (HM6): each shell goes by the blocks of the limb it is in front of | |
| Visual outline | ✅ Pixels (HM6): its mask program takes the holes too | |

**What does not change:** *Noise* (the ragged end) moves the points and is not a dissolve. The curve goes on cutting what its shape needs.

## 5. What would be better, the same and worse

- **Better:** a keyed dissolve and the end of a smear cost what a smear without them does. Copies do not fill the memory.
- **The same:** the look, block by block. The fixed dissolve of the copies of a model.
- **Worse, a little:** in Simple a model with a fixed dissolve is drawn whole (59,000 vertices for `steve_bends_3d`, and 9,000 with its holes left out). That is what its copies with no dissolve cost today: about 2 ms for 16, by the speed measured in 57.9. The clear cubes of a skin can be left out of the buffer at rest (`SeenFaces`), which takes it down to 8,600 for any copy, dissolved or not.
- **A texture more** in each program. Euphoria Patches with IRL-CAL has 17 already; a graphics card of today allows 32. The body mask and the holes can go together here (an outline of something that dissolves), so since HM6 each one has its own (section 14). A card with less has no holes in that pack.

## 6. Phases

Each one leaves the mod working: a form goes on with the old way until its phase.

| Phase | What |
|---|---|
| **HM1** ✅ | The base: the picture of the noise, the number in a uniform, one patch for the programs of the game, the mod and the packs. Structures go over to it |
| **HM2** ✅ | Cubic models, and the end of a smear (a grid of 5 x 5 x 5), here and in structures |
| **HM3** ✅ | Armor, items, blocks, mobs and what is held: all that the game writes quad by quad |
| **HM4** ✅ | Flat forms, extruded, fluid, labels and what is stuck to a limb |
| **HM5** ✅ | Skinned models (section 13) |
| **HM6** ✅ | Outlines, glints, colour effects and the inside of a framebuffer form (section 14) |
| **HM7** ✅ | The old way is deleted, with the review of the limits and the checklist (section 15) |

**What HM7 deleted:** `CutKept`, `CutRefine`, `SheetHoles`, the choosing in `GeometryDriver`, `CutRest` and `SkinnedCutter`, and the fallback of 57.12. The kept structures of 57.7 (`BakedStructure#cut`) went in HM1. `CutBlocks` and `BlockGrid` stay: they say which blocks a face has, once, when its picture is made. `SmearCells` stays too, without its choosing: it is what a smear in Simple does to its end.

## 7. Risks

- **Many programs.** One that is missed shows a form whole in one of its passes (a glint, a glow). HM6 has a list to go through, and a program that was not patched is said in the log.
- **Resource packs that replace the programs of the game.** They are patched too, as it is done when they load. One that is written in an unusual way has no holes.
- **Mobs of other mods** with programs of their own. They load through the same place as the ones of the game (`ShaderProgram#loadShader`), so the patch goes by what the vertices of a program have and not by its name, and most of them take it too. Tried with the one *Effective* 2.2.0 gives to a glow squid named `jeb_` (the hue of its texture turns with the time): it compiles with the holes.
  The ones with no holes are those of another mod whose vertices have neither an overlay nor a light to put the place in, and what a mod draws with OpenGL by itself. The ones of the game like that (the starry layer of the end portal, a glint, a lightning) have them since HM7.
- **Quads that change in number** between two frames (a label being written, an animated mob of another mod) make their picture again.

## 8. Not tried yet

The time of the tiles of the mobs, and anything in the game.

## 9. HM1 ✅: the base and the structures, as they are in the code (2026-12-27)

**The order of the blocks.** `OrderedHoles` is a deform that only leaves blocks out, always in the same order: `order` says when a block goes and `amount` how many are gone. `SmearCopyDissolve` is one. `HoleOrder` is the order of all that dissolves
something. With one dissolve the amount stays apart; with several (a smear inside of another) a block goes with the first of them, and the amounts are part of the order. `HolePicture` (`QuadHoles` before) has it in 16 bits for each block.

**One patch, by text.** `HoleSourcePatch` adds the holes to the sources of a program and knows nothing of it but its `main` and the attribute that gives its place. It is put in at two doors:

- `ShaderProgramHolesMixin`: every program of the game, the mod, a resource pack or another mod whose vertices have an overlay (or are a text) loads with them. If one does not compile like that, it loads as it was and the log says so. `model.fsh` has nothing of its own any more.
- `PackHolePrograms`: the ones of a shader pack, before Iris compiles them. It was a parser before (57.12), and takes 1 to 3 ms for each program in place of 5 to 10.

**A draw.** `HoleTexture` is the picture in the graphics card, `Holes` the picture and the amount of one draw, and `HoleScope` gives them to a program and puts back what was there.

**The structures** (`BakedFaces#holed`):

- All the copies share one picture, one list of places for each way of cutting it, and, with nothing that moves the points and no shader pack, **one buffer in the graphics card with the whole structure**. The structure made for each copy in 57.7 is gone.
- An opaque one that nothing moves is drawn from there too. It was written in each frame.
- The pictures are let go by their size: up to 64 of them, and a million vertices together. Only a smear inside of another needs more than one.

**`BakedStructure` in pieces (2026-12-27).** It had 913 lines and is now 528, with the same code and the same result: `StructureBaker` bakes the blocks and the fluids, `BlockGroup` splits a layer into blocks and orders them from the farthest, `BakedLayer` is one layer, and `BakedVertices` writes its vertices. `BakedStructure` keeps them, moves them and draws them.

16 copies of a tree of 60 blocks in Curved, in each frame, what the processor works out besides the curve (which is the same with no dissolve):

| | Before HM1 | Now |
|---|---|---|
| Fixed *Copy dissolve* | 1.2 ms | 0.16 ms |
| **Keyed *Copy dissolve*** | **12.9 ms** | **0.17 ms** |
| A smear inside of another | A mask for each two copies | 0.17 ms |

Drawing it is as it was: 7 ms, and 6.4 with no dissolve. A picture takes 0.3 ms for a tree and 7 for 9,000 blocks. It is made once, and again in each frame only while *Block size* is keyed.

**Checked out of the game:**

- 921,414 blocks of straight faces, and 999,588 with two dissolves at once: all of them as before. In sloped faces, 587 of 391,610 in another way (0.15 %), the same ones as in 57.10.
- The structure from the graphics card against the one that is written: 559 of 1,557,008 pixels at another depth, on edges.
- The 28 programs of the game and of the mod that draw forms, loaded by the class of the game in both orders (some share a stage): all of them have the holes. One written in an odd way is refused and loads as it was.
- Complementary 5.10.1, with Euphoria Patches 1.11.7, and BSL 8.2.09: all their programs.
- The jar has the hook on the right names, and the constructor of NeoForge 21.1 that does the work has the same two calls.

**Limits that are left for their phase:** the end of a smear on a structure (HM2), the block grid (HM3), and an outline, a glint, a colour effect, a filter of blocks and a framebuffer form (HM6). All of them are done.

**To see in the game**

- [ ] The start of the game, with and without Iris, and a change of resource packs: no line of `BBS/Holes` in the log.
- [ ] The film of the user in Simple and Curved, with no shader pack and with one: 16 copies that dissolve, and *Copy dissolve* keyed.
- [ ] Opaque copies (*Copy opacity* at 1) of the tree, in Simple: its light is the same as with the dissolve at 0.
- [ ] A mob that is hurt turns red, a creeper flashes, and the texts of signs and labels look as always: their programs are patched too.
- [ ] A smear on the actor and another on the tree, both with copies that dissolve.

## 10. HM2 ✅: cubic models and the end of a smear, as they are in the code (2026-12-27)

**The end of a smear.** `SmearTip` is an `OrderedHoles` that is not even: it says how many blocks are gone at a point (`amountAt`). `HoleOrder#amounts` asks for it in a grid over the box of the picture (`HoleAmounts`), which goes with each draw in `bbsHoleEnds`. The picture has then four numbers for each block: its order and where it is in the box.

- The grid is of 5 x 5 x 5 over the whole box, and not of 5 x 5 for each side as in section 3: it is smaller (125 numbers and not 150), and it also serves for what is inside of the box.
- The end and *Copy dissolve* have the same order when they are of one modifier, so they share one picture, and a block goes when either of them takes it. Two dissolves with another pattern still have their amounts in the order; if one of them is the end of a smear, their picture is made again in each frame.
- `MeshDeform#holes` and `#shape` tell the holes of a deform apart from the rest of it. So a curve that dissolves is now the very same as one that does not. Before, the cut of its blocks gave it some more points.

**The limbs.** `GroupShape#holed` goes with the pose to the draws that wait. `LimbMeshes` gives a limb with nothing left out (only what its skin does not show), and `ModelVAO` has the place of each vertex in the overlay while it is drawn.

- The picture is of the limb **with its joint straight** (`GeometryMesh#picture`), so there is one for all the angles, and also for its shape keys. The pattern goes with the texture.
- A limb takes it when nothing goes over the form: with a glint, an outline, an effect of the color or inside of a framebuffer form it was still cut, until HM6 (section 14).

**The armor went to HM3** (section 11): the game writes it quad by quad into a buffer that several limbs share, as the items and the mobs.

`steve_bends_3d` with the skin of the user and 16 copies in his spin, drawn in a hidden window, milliseconds in each frame:

| | Simple, cut | Simple, pixels | Curved, cut | Curved, pixels |
|---|---|---|---|---|
| No dissolve | 0.5 | | 7.6 | |
| Fixed *Copy dissolve* | 3.9 | 3.2 | 8.9 | 8.8 |
| **Keyed *Copy dissolve*** | **15.4** | **1.8** | **19.3** | **8.4** |
| **The end of the smear** | **8.8** | **1.8** | **13.1** | **8.8** |

**Checked out of the game:**

- The way of the cuts gives the very same numbers as before, bit by bit.
- 264,735 blocks at the end of a smear: 0.10 % in another way in Simple and 0.16 to 0.26 % in Curved, with the joints straight and bent.
- 208 drawings of the whole model both ways, with the real renderer: from 1 to 2.5 % of the pixels show another surface, on the edges of the blocks and of the curve. There are holes in the same places.
- 36 structures in each mode: in Simple 0.2 % of the pixels at most, in Curved 8 % in the worst one, on faces that are seen almost on their side.
- The programs: 28 of the game and the mod in both orders, Complementary 5.9.3 and 5.10.1, with Euphoria Patches 1.11.7, and the vanilla one of IRL-CAL.

**To see in the game,** with and without a shader pack:

- [ ] A punch and a dash of a player with *Dissolve* at 1 and 0.5, in Simple and in Curved, with *Dissolve start* and *Pixel block*. Nothing flickers when only the camera turns.
- [ ] The same with the elbow and the knees bent, with a joint that is a curve and with one that is a corner.
- [ ] The film of the user: 16 copies with *Copy dissolve* keyed, and with *Dissolve* at the same time.
- [ ] Armor over a limb that dissolves: its holes are over the ones of the skin.
- [ ] The tree with *Dissolve*, opaque and see-through.
- [ ] A glint, an outline or a color effect on the actor: its holes stay where they were when it is turned on and off.
- [ ] Shadows of a shader pack, and a hurt actor (red) that dissolves.

## 11. HM3 ✅: what the game writes quad by quad, as it is in the code (2026-12-27)

Armor, elytra, skulls, items, blocks, mobs and what they hold. The game gives their quads one by one and `DeformingVertexConsumer` writes each one as the geometry modifiers leave it. Now a quad is only cut as much as its **shape** needs (in Simple, not at all), and its vertices say where they are on a picture.

- **The picture** (`HolePage`) is one texture of 1024 x 1024 for the quads of everything. A quad is found again by **where it is at rest** and what its holes depend on (`GeometryQuads.Place`, `Apart#key`), and not by its order as section 4 said: the order changes when a mob hides a part. A full page is left and another one starts; what was on it does not have to be worked out again.
- **Several limbs in one draw** (`HoleBatch`). The parts of a mob go into one buffer, and as many blocks are not gone in all of them. Each vertex says which of 16 groups it is of, in two bits that are free in each half of the overlay. Each group has its amounts and its real overlay. So there is no draw for each limb, as section 10 thought.
- The grid of 5 x 5 x 5 of the 16 groups fits because each number is a byte (`HoleScope#pack`). A grid of 3 x 3 x 3 was tried for many groups, and it was not enough: 7 % of the pixels were another surface at the end of a smear, and 3.4 % with this.
- **What goes far out of its limb** (wings, a skull) is told in a bigger box, the smallest one that it fits in (`Apart#fitting`). With a bigger box the places of the grid are further from each other.
- **The glint of the game** tests that its depth is the same as the one under it. A hole leaves none, so it is enough to write it with the same shape.
- **See-through mobs** are recorded and written later, sorted. The groups go with the record (`HoleBatch#take`).
- **The block grid** goes through `BakedFaces#holed`, as a structure.

**What was still cut** (some glints, a 17th group in one draw, a quad with too many blocks) was solved in HM7.

16 copies of 12 limbs with a cube over each one (72 quads in each copy), milliseconds of the processor to write them, in a hidden window:

| | Simple, cut | Simple, pixels | Curved, cut | Curved, pixels |
|---|---|---|---|---|
| *Copy dissolve* | 17.9 | 1.7 | 18.1 | 15.1 |
| The end of the smear | 16.7 | 1.3 | 33.2 | 21.5 |
| Both | 4.5 | 1.0 | 29.6 | 8.6 |
| *Copy dissolve*, joints bent | | | 34.9 | **40.3** |
| Both, joints bent | | | 37.8 | **41.8** |

In Curved it can cost a little more when most of the blocks are gone: before, what was gone was not curved, and now the whole quad is. The first time that some quads are seen their pictures take about 0.02 ms for each one.

**Checked out of the game:**

- The way of the cuts gives the very same numbers as before, bit by bit.
- 176 drawings both ways with the real renderer: from 1.2 to 4.9 % of the pixels show another surface, on the edges of the blocks and of the curve. With cubes 0.75 blocks bigger than their limb it goes from 1.8 to 15 %, at the end of a smear with the joints bent.
- The same recorded and sorted as a see-through mob: the very same surfaces.
- With the camera in other places no picture is made again.
- 28 programs of the game and the mod in both orders, Complementary 5.10.1, with Euphoria Patches 1.11.7, and the vanilla one of IRL-CAL.

**Not checked out of the game,** as they need it running: the renderers of the mobs, the items and the armor themselves, the glint of the game, and the block grid.

**To see in the game,** with and without a shader pack:

- [ ] An actor with full armor (one with a trim, one enchanted, one dyed) that dissolves in Simple and in Curved. The glint has the same holes.
- [ ] The same with elytra, a skull or a carved pumpkin on the head, and see-through.
- [ ] A sword, a block, a shield and a trident in the hand, and as an Item form.
- [ ] A Block form alone, and repeated (with *touching* blocks too), and a fluid.
- [ ] A zombie with armor, a slime, an enderman with a block and the dragon (more than 16 parts), opaque and at half opacity.
- [ ] A mob that is hurt (red) while it dissolves, and one that is in the air with its legs moving.
- [ ] A mob of another mod with a program of its own.
- [ ] Shadows of a shader pack. Turn the pack on and off, and change to another one: in 5 seconds at most the holes are right.

## 12. HM4 ✅: flat forms, extruded, fluid, labels and what hangs from a limb, as it is in the code (2026-12-27)

**What hangs from a limb.** Until now every body part that takes a modifier from the limb it hangs from was cut, whatever form it is, also a tree or an actor. `CarriedDeform` says now which holes it carries (`MeshDeform#addHoles`), and `HoleOrder` goes by a list of them (`HoleSource`), each one with its bone.

- What hangs and is not on a face (a tree in a hand) has its own blocks, as one more limb of the other form.
- **What is on a face** (an image on the chest, some glasses) loses the blocks of that face. The faces of a limb say now which block each of their triangles is of (`DeformedMesh#blocks`), and not only whether it is drawn. So the picture has the *order* of the block under each part, with 8 parts for each block, and it is the same for any amount and for all the copies. Before, each copy looked for what was under it in each frame.
- On a skinned model too, since HM5 (section 13): its faces say their blocks.

**What is flat.** `GeometrySheet#picture` gives one picture for all the sheet (`SheetPicture`), and `#shaped` the sheet with only the cuts its shape needs. `FlatMesh` has both, and `FlatMesh#cut` is the old one, for who draws it with a program that does not take the holes.

- **An image with no shading** is drawn by the game with vertices that have no room for the holes. With holes it goes with `flat_image`, a program of the mod that gives the same pixels. So does the background of a label.
- **A fluid** makes its picture with no waves when as many blocks are gone everywhere. The pattern stays still while the waves go under it; before, a steep wave changed it. The end of a smear goes by the waves, as it can be the top of one.
- **Extruded:** `DeformedVaos#holed`.
- **A text** has no overlay, so its letters tell their place in the light (`Lane.LIT`). The text programs of the shader packs take the holes too (`PackHolePrograms`).

**Mended from HM3:** whether a quad fits in the box its amounts are told in was looked at in the space of the quad, and not in the one of the body. What a limb holds could get a box bigger than it needs, and its end dissolved with less detail.

**What was still cut** (the background of a label with a shader pack) was solved in HM7.

16 copies, milliseconds of the processor with the drawing, in a hidden window:

| | Simple, cut | Simple, pixels | Curved, cut | Curved, pixels |
|---|---|---|---|---|
| **An image on a face,** the end of the smear | **73.5** | **4.5** | **102.4** | **14.6** |
| **The same,** *Copy dissolve* | **14.7** | **5.9** | **69.9** | **14.5** |
| A fluid of 24 x 24, the end | 8.2 | 5.8 | 9.1 | 9.3 |
| An image, the end | 2.9 | 3.0 | 3.3 | 3.8 |
| Extruded, the end | 2.3 | 2.6 | 2.5 | 3.0 |
| 24 letters, the end | 3.2 | 3.1 | 3.7 | 4.1 |

So the gain is in what is on a face. The rest was cheap already, and costs about the same.

**Checked out of the game:**

- The way of the cuts gives the very same numbers as before, bit by bit.
- 672 drawings both ways: 7 % of the pixels at most show another surface, on the edges of the blocks. A fluid with steep waves 31 %, for what is said above; with soft ones, 1 %.
- `flat_image` gives the very same pixels as `position_tex_color`, with any alpha.
- The programs of the game and the mod in both orders, Complementary 5.10.1, with Euphoria Patches 1.11.7, and the vanilla one of IRL-CAL, with their text programs.

**Not checked out of the game:** the renderers themselves (images, videos, framebuffers, labels), and models, structures and mobs that hang from a limb; what was drawn is their geometry, by the same classes.

**To see in the game,** with and without a shader pack:

- [ ] An image on the chest and on the back of an actor that dissolves, in Simple and in Curved, and with a Trail of 16 copies: its holes are the ones of the skin.
- [ ] A tree, a block, a mob and a label as body parts of a limb that dissolves.
- [ ] A billboard with *Shading* on and off, curved, cropped, and one that looks at the camera; a video.
- [ ] A framebuffer form with *Dissolve* on itself.
- [ ] An extruded item with *Shading* on and off, and see-through.
- [ ] A fluid of each kind, with waves and with *Dissolve*.
- [ ] A label with a shadow and a background, with several lines, and while its text changes.
- [ ] Something that dissolves and has another thing stuck to it, which hangs from a limb itself.

## 13. HM5 ✅: skinned models, as it is in the code (2026-12-27)

It holds for a BOBJ, the meshes of a scene and the armor an emoticon wears, as they are all a `BOBJModelVAO`.

**A picture for all the mesh.** `SkinnedMesh#holes` gives a `SkinnedHoles.Told`: a picture with a tile for each face, and how many blocks are gone for each bone. `SkinnedMesh#shaped` gives the mesh with only the cuts its shape needs.

- **Each bone is a group.** A mesh is one draw and its bones do not lose as many blocks, so each bone that loses some is a group, as in HM3. A program takes 16 at a time: a mesh with more is drawn in several goes (`SkinnedHoleDraw`), unless as many are gone everywhere.
- **The order is worked out at rest.** The blocks are given where they are on the body and not where the bones pose them, so the picture serves for every pose and every copy.
- **`SkinnedTiles` has what the pose and the pattern do not change:** the blocks, their tiles, and which one is on each texel. With two dissolves of another pattern the order changes with the pose, and only the order is written again.
- **A face that goes with several bones** is cut into its blocks when they do not lose as many, as a triangle can only be of one group.
- **A small face** (up to a pixel) is one texel: it is there or not as one.
- The first 16 rows of the picture have nothing: a real overlay would be there.

**The skinning stays in the graphics card** when nothing moves the points, which is what Simple does. A bone that is stretched needs another matrix for its normals, which `bobj_skinning.vsh` did not take: it takes it now (`BBS_TURNS`) when there is room for both. It also holds for a stretched bone with no dissolve. With a shader pack the skinning is still in the processor, as before, as it has to work out the tangents.

**What is on a face.** `DeformedMesh#blocks` is there for a skinned model, so an image, an item or a body part stuck to it is dissolved as pixels. The mesh is only cut for that when something asks for its faces.

**Something is on purpose not the same.** A big face that goes with two bones that bend is no longer cut by its blocks, so it bends as it does with no dissolve. Before, its surface changed a little when the dissolve started. In Curved the same: the curve cuts what it needs.

**Mended while checking:** a face that is not quite flat is two triangles for the cut, along the other diagonal than the one of the file. The ones of the file were on neither, and all of them was gone. The tile is of the whole face.

`BOBJBoneBoxes` came out of `BOBJModelVAO`, which had 957 lines and has 767.

16 copies of the `steve` emoticon (5016 triangles), milliseconds of the processor with the drawing, in a hidden window:

| | Simple, cut | Simple, pixels | Curved, cut | Curved, pixels |
|---|---|---|---|---|
| ***Copy dissolve*** | **30.9** | **5.8** | **31.6** | **12.7** |
| **The end of the smear** | **21.2** | **6.7** | **28.5** | **24.2** |
| Both | 19.1 | 6.8 | 27.0 | 21.2 |
| Two patterns | 18.2 | 5.0 | 26.3 | 19.8 |
| Two patterns, and another pose in each copy | 20.6 | 11.4 | 29.7 | 26.4 |

What is left in Curved is moving the points, which the dissolve does not change.

**Checked out of the game:**

- The way of the cuts gives the very same numbers as before, bit by bit.
- 56 drawings of each of four models. `steve` shows another surface in 0.02 to 3 % of the pixels, `alex` with its armor in 1.3 to 3.6 %. `steve_simple` 3 to 8 %, nearly all from the bent faces said above: at rest, with the same cut, 4 pixels. A made-up one of 40 bones with faces shared by four of them, 0.7 to 9 %: some tens of pixels in Simple, and in Curved its very long faces, which are cut less.
- What is stuck: the picture and the cut say the same in all the points looked at (about 500,000), on three models.
- The programs of the game and the mod, and the ones of Complementary 5.10.1, with and without Euphoria Patches 1.11.7.

**Not checked out of the game:** a scene (glTF, FBX), and a skinned model with a shader pack on.

**To see in the game,** with and without a shader pack:

- [ ] An emoticon (`steve`, `alex` and the simple ones) that spins or runs, with *Dissolve*, in Simple and in Curved, and a Trail of 16 copies.
- [ ] The same with each piece of armor, one with a trim, and see-through.
- [ ] A scene with several materials, one that glows and one with shape keys: no glow in the holes.
- [ ] An image, an item and a tree on a limb of an emoticon that dissolves.
- [ ] An emoticon stretched by a Smear with no dissolve: its light is as before.
- [ ] Picking a limb in the editor while it dissolves.

## 14. HM6 ✅: outlines, glints, colour effects and framebuffer forms, as it is in the code (2026-12-27)

Until now a form was cut as soon as something went over it. Now nothing that goes over a form changes how it is drawn: `Holes#canBeApart` is gone, and so is all that asked it.

**Colour effects, and what fills a framebuffer form.** They draw the same vertices again with a program of their own. All of those are patched, so it is enough to let them have the holes.

**Glints.** The one of the mod has room for the holes. The one of the game does not: where it tests that its depth is the same as the one under it, it is written with the same shape. The mod draws it over cubic and skinned models too, and there it says the places by an attribute of its own.

**The Visual outline.** Its mask program has the marks of the cubes in the overlay, so the places go in an attribute that is only for them (`bbsHolePlace`, at 15). `HoleSources#slotOf` says which one each program has.

**The Geometry outline.** What goes around something loses the blocks of what it is in front of (`ShellSpace`), as before:

| What | How |
|---|---|
| Cubic models, OBJ, items, blocks, structures | `DeformedVaos` makes the picture of a shell |
| Mobs | Quad by quad, as their body, with up to 16 groups (`ShellHoles`) |
| Skinned models | Each vertex of the hull was made from one of the mesh, so it is in the same place of the same picture (`OutlineHullHoles`) |
| Flat forms, labels, sprites, flat parts of a mob | The sheet has its picture with it (`GeometrySheet#picture`), and all that is written on it asks it for the place |

The silhouettes that hide an outline behind its body go the same way.

**A picture that is made again and again** (two dissolves of another pattern, one of them at the end of a smear) keeps its tiles, and only the order is written: `HolePicture#again`.

**The holes have a texture unit of their own**, apart from the mask of a body, in cards with 32 units or more. With less they share it, and then an outline that has both has no holes.

**What was still cut** (the glint of the game over what is see-through, and what sections 11 to 13 said) was solved in HM7.

16 copies, milliseconds of the processor with the drawing, in a hidden window:

| | Simple, cut | Simple, pixels | Curved, cut | Curved, pixels |
|---|---|---|---|---|
| `steve_bends_3d` with a glow, *Copy dissolve* | 7.1 | 8.9 | 21.1 | 18.3 |
| The same, the end of the smear | 12.3 | 5.0 | 16.4 | 14.1 |
| The same, both | 21.2 | 10.6 | 27.6 | 19.4 |
| The same, two patterns | 11.7 | **16.3** | 16.5 | **26.1** |
| Its outline, both | 13.9 | 7.8 | 26.2 | 22.7 |
| Its outline, two patterns | 6.1 | 7.2 | 16.3 | **20.2** |
| The outline of a mob, end | 20.1 | 4.5 | 73.3 | 55.7 |
| The outline of a mob, both, joints bent | 24.4 | 5.7 | 86.2 | **110.6** |
| **The outline of an image on a face, *Copy dissolve*** | **98.5** | **6.3** | **152.7** | **16.7** |
| The outline of a label, end | 3.9 | 3.2 | 6.5 | 6.8 |

*Two patterns* is dearer than before because what is gone is moved too, and each copy has a picture of its own. The outline of a mob in Curved with its joints bent is dearer for the first of those reasons.

**Checked out of the game:**

- The way of the cuts gives the very same numbers as before, bit by bit.
- A cubic model with a glow and a glint, its outline and its mask, 96 drawings: from 1.1 to 2.5 % of the pixels show another surface, and none is painted in a hole.
- The outline of three skinned models: 1.8 to 4.7 % with `steve`, 4.7 to 14 % with a made-up one of 40 bones, and 9 to 19 % with `steve_simple`. The holes are in the same places; what is different is mostly the edges of the blocks. The cut hull was pushed out from the corners of each block, and this one is from the ones of the face.
- The outline of a mob: 1.4 to 5.4 % with 1 pixel of width, and up to 17 % with 4.
- The outline of flat forms and labels, as a sheet with walls and as a box: 0.5 to 4.5 %, and up to 10 % on a face.
- 56 programs of the game and the mod in both orders, and Complementary 5.10.1 with and without Euphoria Patches 1.11.7, now with its glint.

**Not checked out of the game:** the renderers themselves (what each one hands to the outline and the glint), a filter of blocks, and a structure with an outline.

**To see in the game,** with and without a shader pack:

- [ ] An actor that dissolves with *Color*, a glow and *Enchant Glint*, in Simple and in Curved: no colour or glint in the holes. Then turning each one on and off: the holes stay.
- [ ] The same with *Outline (Geometry)*, with several layers, with walls, with a gradient and luminous: the shells have the holes of the limb.
- [ ] The same with *Outline (Visual)*, around the form and around every cube.
- [ ] Each of them on an emoticon, a zombie with armor, an item, a block and a structure (with a filter of blocks too).
- [ ] A billboard, an extruded image and a label with both outlines, and an image on the chest of the actor.
- [ ] All of it inside of a framebuffer form.
- [ ] A see-through enchanted armor and a see-through structure with a glint.
- [ ] An outline that is hidden behind its body, in a group of forms.

## 15. HM7 ✅: the old way is gone (2026-12-27)

Nothing is cut for a dissolve any more. A face is only cut as much as its **shape** needs, and what is lost is always left out as pixels. When a program does not take the holes, the form is seen whole.

### What was still cut, and how it is solved

| What | How |
|---|---|
| The glint of the game over a see-through form, a structure or a block grid, and over an outline with a shader pack | Its vertices had no room for the place. `PlacedFormats` is the same format with that room at the end, and `PlacedLayer` the same layer with it. The program takes the place from an attribute of its own |
| What some mobs and blocks bring: the starry layer of the end portal, a lightning, the beam of a beacon, a block that moves | The same |
| The background of a label with a shader pack | The same, with the program the pack draws a color with |
| The click on an image with no shading | The same |
| A 17th limb in one draw | How many blocks are gone goes into its own picture (`HolePicture#baked`), so all the ones that do not fit are one group |
| Too many blocks for a picture, or a full page in the middle of a draw | The blocks are bigger there, until they fit |
| A body part of a body part, and something stuck to a limb that bends | The order of its blocks is worked out for each pose |
| A model with shape keys, which the processor writes | It is drawn limb by limb, each one with its holes |

### What is stuck to a surface

An image or a part on a limb needs to know which block is under each place of it. Before, that came from the faces cut into their blocks. Now it is looked up in the same grid the picture is made with (`FaceBlocks`), and what is stuck follows the faces that are really drawn.

### What the review of HM1 to HM7 found

All of these are mended:

1. **Armor on a joint that bends** (since HM3): a quad could be drawn with the holes of a former bend. Its picture was found by where the quad is, and not by how the joint had it.
2. **What is stuck to a bent limb** (since HM2): in 7 of each 100 places it went by the block beside the right one, as the blocks were measured on the bent faces and the ones that are seen on the straight ones.
3. **What is stuck to a skinned limb:** its holes did not notice that the skin moves over the bone.
4. **Pages that are full** waited for the memory of Java to be cleaned before the graphics card let them go. They are let go 2 seconds after they are left. A draw that needs more than a page no longer makes a new one in each frame.
5. **A see-through mob whose record is on another page** than the draw it goes to lost its holes for a frame.
6. **A structure with a filter of blocks**, with clear and solid blocks at once, could note its holes and its outline in the layer of the other ones.
7. **A program put in the place of the one of a layer** that did not take the holes left that layer without them for 5 seconds. It was not seen, as it was cut then; now it would be.
8. **Something with a picture of its own** (a structure) and something written before in the same layer could go in one draw, and one of the two was read as the other. Now they are two draws.

### Limits

- **A program that does not take the holes** shows the form whole. That is what the user chose. It goes for a mod that draws with OpenGL by itself, or in a format of its own.
- **With a shader pack,** a block that moves (a falling block, a piston) and the beam of a beacon are seen whole: Iris only gives the pack what it needs in the format of the game.
- **A graphics card with less than 32 textures at once:** an outline that is hidden behind its body has no holes.
- **More than 16 lights or overlays at once in a crowded draw:** what does not fit is seen whole. It takes a mob with more than 15 limbs that lose a different part, and two overlays.

### Checked out of the game

The pictures of HM6 were kept and compared with the ones of now, with the real renderer:

- Cubic models, with colour effects, glint, mask and outline (192 pictures), and skinned models with their outline (224): **the very same pixels**.
- The outline of mobs: the same but for 14 pixels of 7.6 million, on bent limbs.
- Armor and items: the same with the joints straight. With them bent, closer to the exact cut than before: from 4.0 to 2.7 % of the pixels in the case that changed the most.
- Flat forms, labels, fluids and extruded: the same. What is on a face in Curved changes in some pixels, as it follows the drawn faces.
- Structures: the very same vertices, cut or not.
- A glint, a lightning, a moving block and the portal over the same quads: the same holes, pixel by pixel. So with a mob that is recorded, on another page. With more than 16 limbs, 13 pixels of 1.8 million.
- What is stuck goes by the block that is seen: 19,000 points on a structure, all of them; 318,000 on cubic models, all but 20; 500,000 on skinned ones, all but 0.02 % on `steve` and 1 % on a made-up one with very long faces. With two dissolves that depend on the place, 1 of each 400 is not.
- 82 programs of the game and the mod in both orders of loading, and 14 of Complementary 5.10.1, with and without Euphoria Patches 1.11.7.
- The 39 checks of the project.

It costs the same as HM6: only the pixels were left, and they are drawn in the same way.

**Not checked out of the game:** the renderers themselves, and all of it with a shader pack on.

### To see in the game: the order

The lists of sections 9 to 14 are long. In this order, what matters most comes first, each step without a shader pack and with one:

1. [ ] **The start.** No line of `BBS/Holes` in the log. Then chests, signs, enchanted items and a hurt mob look as always.
2. [ ] **The film of the user:** 16 copies with *Copy dissolve* keyed and *Dissolve*, in Simple and in Curved.
3. [ ] **The actor** with bent elbows and knees, full armor (one enchanted, one with a trim) and an item in each hand.
4. [ ] **What is new in HM7:** an enchanted armor at half opacity, a structure with *Enchant Glint*, opaque and see-through, and a label with a background. Their glint and their background have the same holes.
5. [ ] **What hangs:** an image, a tree and an item on a limb that dissolves and bends, and a part that hangs from another part.
6. [ ] **The other forms:** an emoticon, a zombie with armor, the dragon, a billboard, an extruded image, a fluid.
7. [ ] **What goes over them:** a glow, *Enchant Glint*, both outlines, and a framebuffer form with all of it inside.
8. [ ] **The editor:** clicks through the holes, and the previews of the forms with a shader pack on.
