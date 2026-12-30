# How to: Rounded edges

The cubes of a cubic model, and the cube of the basic shapes, can have rounded edges. The form saves a size in pixels and how many faces each edge has (`ModelForm.roundSize`, `roundSegments`), without tracks. Code: `cubic/round` (no UI) and `cubic/model/RoundedModels`.

- **The surface.** `CubeRounding` takes each point of a side of the box to its place on the rounding. Points never change side, so each side keeps its picture and is still made of faces of 4 corners. Even steps on the side are even steps of the turn, so nothing stretches.
- **The normals.** `ModelVertex.normal` is `null` in every other model, and `ModelQuad.normalOf` gives the one of the face. A cube without rounding is drawn with the same numbers as before.
- **The sides that stay sharp** (`ModelRounder`). A side without a face, the same side of two cubes of a limb, and the same side of the cubes of a bone and its parent when the bone turns on it (an elbow of two bones). The limbs that bend are cut later, by `BendCutter`, as always.
- **What is left alone.** Flat cubes, and cubes whose faces are not the sides of a box (sculpted ones). The size is never more than half of the cube. A layer with inflation is rounded around the one under it.
- **A copy for each size.** `RoundedModels` reads the model again and rounds that copy, apart from the drawing. Forms with the same size share it, and it goes away 10 seconds after the last use. While a video is recorded it is waited for.
- **One way to ask.** Whatever needs the model of a form has to call `ModelManager.getModel(ModelForm)`, not the one with the id, or it gets the sharp one.
- **The outline.** `ModelCube.getSides` still gives the whole sides. The shell is made from them, and `OutlineRoundShell` rounds it with the size and the width of the outline, so it is as wide in the corners.
