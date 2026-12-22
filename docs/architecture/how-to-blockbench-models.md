# Blockbench models in BBS

BBS reads and writes the projects of Blockbench (`.bbmodel`). No addon is needed in Blockbench. The design is in
[`blockbench-models-blueprint.md`](blockbench-models-blueprint.md).

## Use a project as a model

1. Make a folder in `config/bbs/assets/models/` and save the project there from Blockbench.
2. Pick the model in BBS by the name of the folder. Its animations and textures come with it.
3. Go on editing in Blockbench. Each save updates the model in the game.

- If the folder also has another model (`.bbs.json`, `.geo.json`...), that one is used and the project is ignored.
- A `model.png` in the folder replaces the texture of the project. A PNG with the name of a texture replaces that one.
- Animated textures play with the frames, speed and order set in Blockbench. The blend between frames is not drawn.
- Bends, physics and the rest of the settings are saved in `config.json`, never in the project.

## Edit the geometry in BBS

The geometry of a project is read-only in BBS. When the geometry editor is opened, BBS offers to make `model.bbs.json` from it.
The project is not changed, but BBS stops using it. To go back to it, take `model.bbs.json` out of the folder.
Cubes with another texture than the model, or with a negative size, become meshes.

## Export a model to Blockbench

Model editor > tools menu > **Export to Blockbench**. The file goes to `export/models/` in the game folder. Only the models made of
native groups can be exported. Bends, physics and shape keys are not written.

## To check in the game and in Blockbench

- [ ] A folder with only a `.bbmodel` is listed, and is drawn with its texture.
- [ ] A project with several textures shows each one in its place.
- [ ] A project with an animated texture plays it at the speed it has in Blockbench.
- [ ] An animation of a project of Blockbench 4 and one of Blockbench 5 play as they do there.
- [ ] Saving in Blockbench updates the model without leaving the game.
- [ ] The geometry editor offers the conversion. The model looks the same after it, and can be edited and saved.
- [ ] An exported model opens in Blockbench 4 and 5, with its textures and animations.
- [ ] Exporting again asks before replacing the file.
