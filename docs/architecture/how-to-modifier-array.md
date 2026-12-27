# How to use the Array modifier

> Operator guide. Design and phases: [array-modifier-blueprint.md](array-modifier-blueprint.md). The Array shares its copy machinery, variables and rules with the Trail: see [how-to-modifier-trail-variables.md](how-to-modifier-trail-variables.md).

The Array repeats the form as **copies set apart in space**, like the Array modifier of Blender. Copy 0 is the original, so the count includes it. Each copy is the previous one moved by a **step**; copy `i` is the step applied `i` times. The modifiers above the Array shape what is copied; the ones below run once per copy.

## The step

| Part | What it does |
|---|---|
| **Relative offset** (X Y Z) | A factor on the size of the form: its hitbox when it has one, otherwise 1 block (also for a side of the hitbox that is 0). `1` on X puts each copy right next to the previous one. |
| **Constant offset** (X Y Z) | A distance in blocks. |
| **Offset object** | Another replay of the film (chosen in the picker row: click it to open the list, or press the eyedropper and click a replay in the 3D view; Escape cancels), or one limb of its form: its position, turn and scale, **relative to the replay that carries the Array**, are added to the step. Only in a film. |

The three add up. The translation of the step is exact; the rotation of copy `i` is the step rotation `i` times and its scale the step scale to the power `i` (a step that both turns and scales unevenly would need a shear, which a copy cannot draw).

**Offset space**: *Local* (default) measures the translation in the frame of the form, so the array turns with it; *World* keeps its direction. The rotation and scale of an object offset always apply to the copy itself.

## Count

| Fit type | Result |
|---|---|
| **Fixed count** | Draws the number you give, the original included. |
| **Fit length** | Draws as many copies as fit in the *Length* (in blocks): `floor(length / length of the step)`, at least 1. A step of length 0 gives 1. |

Both are capped by the setting **Maximum copies of an Array** (default 1000, no upper limit). A high value can slow the game down on forms with many parts.

## Time

- **Delay** (ticks per copy). By default the copy stays where the step puts it (at the form as it is now) and only its **pose and animation** run `index * delay` ticks behind.
- **Delay the position** also places the copy where the form was that many ticks ago, so the row follows the form like a train. The offset object is read at that instant too (a limb is always read now).
- **Later modifiers use the copy time**: the modifiers below the Array evaluate at the time of each copy.

## Look and scope

Opacity (minimum, fade curve, reverse, fade in), shadows and *Include body parts* work as in the Trail. An Array in the stack of a body part repeats that body part, along the axes of what it hangs from. Scope **Limbs** repeats only what is checked, bones and base transforms, in the form and in its body parts (the scope tree; it is not the tree that picks the offset limb). Per-copy values — opacity, delay, shadow, translate / rotate / scale / pivot and the per-limb deltas — are the same variables as the Trail's, so a Variables rule reaches them with `var.index`, `var.count` and `var.t`.

## Examples

1. **A row.** Count 6, relative X = 1.5: six forms in a line with half a body between them.
2. **A wall that fills a length.** Fit length 12, constant X = 2 (relative X = 0): six copies, and the count follows the length if you key it.
3. **A staircase.** Add a second replay one block up and ahead of the first, choose it as the offset object: every copy is one more step up and forward.
4. **A spiral.** The same, with the second replay turned 20 degrees: each copy turns a little more and the row curls.
5. **Following an arm.** Offset object → the replay, mode *Members*, pick the arm: the step is the arm's transform and moves with its animation.
6. **A train.** Delay 3, *Delay the position*: the copies lag behind the form along its path.
7. **Echoes of the pose.** Delay 4 without *Delay the position*, relative X = 2: a row whose forms are doing what the form did 4, 8, 12 ticks ago.
8. **A fan.** Rule on `var.transform.rotate_y` = `var.index * 15` (it replaces the step rotation) with relative X = 0: copies turn in place.

## Limits

- The offset object needs a **film**: in the form editor and on live forms the row is not offered.
- A limb is read **at the present** (not at the delayed instant of a copy).
- The whole-replay object is read from the **movement keys** of both replays: a transform overlay on them does not move the step.
- With several generators in a stack, the scope, the limbs and the body-part option come from the outermost.
- The enabled switch does not fade the Array (the Trail has a transition for that).
- The step is exact for the translation only; see above for rotation and scale.
