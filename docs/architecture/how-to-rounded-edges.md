# How to: Rounded edges (the Bevel modifier)

`BevelModifier` rounds the edges of the boxes a form is made of, or the ones of some limbs. It is the first **edit** ([how-to-geometry-modifier.md](how-to-geometry-modifier.md)): it gives other faces, and the bend of the joints and the deforms work on those. The size has tracks and variables; the smoothness (`segments`) is stored, because between 2 and 3 faces there is nothing.

## Who asks for what

| Step | Who |
|---|---|
| The modifiers of a form, in stack order; the ones that reach the same bone add up, and the smoothest wins | `BevelTable` (a capability) |
| What each bone gets in the frame. The size goes by steps of 1/16 of a pixel, so an animated one does not make endless copies | `BevelPlan` |
| Reading it from the client. It answers nothing out of the render thread, or while a modifier is being read | `FormBevels` |

## How each form does it

| Form | How |
|---|---|
| Cubic models | `ModelManager.getModel(ModelForm)` gives a copy with its edges rounded (`RoundedModels`, `ModelRounder`). Whatever needs the model of a form has to call that one, not the one with the id |
| The cube of the basic shapes | `ShapeSpec.rounded` |
| Mobs and what they wear | Each cube as it is drawn: `ModelPartMixin` and `MobBevel` |
| Items, a block, block entities | `CustomVertexConsumerProvider.rounding`. It has to be opened **inside** the lambda that draws, or a draw that waits in a queue loses it |
| Grids of blocks and structures | The baked buffers, once for each size: `BakedRounding` |

Models of bones and skin (BOBJ), the other shapes, and the flat forms have no boxes. `FormCapabilities.hasBoxes` says so and the inspector tells it.

## The surface

- **`CubeRounding`** takes each point of a side of the box to its place on the rounding. Points never change side, so each side keeps its picture and is still made of faces of 4 corners. Even steps on the side are even steps of the turn, so nothing stretches.
- **`QuadBox`** finds the boxes among faces somebody else drew, wherever they are and however they are turned: two faces that share an edge, each one behind the other. The faces go out in the order they came, and what each vertex has is mixed from the four corners.
- **A side without a face stays sharp**, or there would be a hole next to it. In a wall that is what makes it one piece. Where an edge ends against a block that has no face behind it either, `BakedRounding` adds a small one.
- **In a model** the same side of two cubes of a limb stays sharp too, and the same side of a bone and its parent when the bone turns on it. Those cubes take the biggest size of them all, or there would be a step. The limbs that bend are cut later, by `BendCutter`.
- **What is left alone:** flat cubes, and faces that are not the sides of a box. The size is never more than there is room for.

## The rest

- **The copies.** `RoundedModels` makes one for each plan, apart from the drawing. Forms with the same plan share it, and it goes away 10 seconds after the last use. While a video is recorded it is waited for. The animator goes on from one copy to the next (`ModelManager.areAlike`).
- **An image on a limb** (a framebuffer, a billboard or a video over a face) has no edges of its own, so it goes along the box it is on. `ModelFormRenderer` tells the boxes of the bone (`BevelGrounds`), and `BevelGround` gives the `GeometrySheet` the image, its glint and its outline are drawn on, cut where the box is. It has to be parallel to a side, less than 2 pixels from it and not much bigger, or it stays flat. A framebuffer can be much bigger, as most of its frame is empty. It is cut in the same triangles as the box and lifted by 1/8192 of a block: more opens a gap at the edge of a head with no face of its own. What stays flat: wings, a sign in a hand, one that turns to the camera. In the Form scope it follows only with the body parts included. Only cubic models tell their boxes.
- **The outline.** Models and mobs round the shell with the size and the width of the outline. The shell of items, blocks and structures keeps its corners.
- **Older files.** `BevelMigration` turns `round_size` and `round_segments` into a modifier with a fixed id, so loading twice never gives two.
