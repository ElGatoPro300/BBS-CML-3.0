# How to use the Motion Lines modifier

> Operator guide. Design, phases and findings: sections 50 to 55 of [smear-frames-and-motion-lines-blueprint.md](smear-frames-and-motion-lines-blueprint.md). It reads the motion as the [Smear Frames](how-to-modifier-smear-frames.md) does.

It draws **lines behind what moves fast, along the way it came**, as the speed lines of comics and anime. The motion is read from the film (or from the live form), so there is nothing to draw. The form itself is left as it is.

It is in the **Generate** category, for films, animation states and the form editor.

## Quick start

1. Add **Motion Lines** to a replay. A dash already has lines.
2. For a punch, set the scope to **Limbs** and tick the arm. What hangs from it (the forearm, the item, the armor, its body parts) goes along.
3. If there are none, the motion is too slow: lower **Minimum speed**. If they are short, raise **Time window** or **Length**.
4. Key **Enabled** or the **Envelope** if you only want them in some moments.

For several limbs with values of their own, use the limb icon in the header of the panel (**Motion lines by limb**): mark the bones and the values, and it makes a Variables modifier with a track for each one. What you do not give to a limb goes on following the value of the modifier.

## Lines

| Parameter | What it does |
|---|---|
| **Count** | Lines of each piece: the whole form, each body part, or each chosen limb. On a structure they are spread along its longest side, so a thin trunk has its own. |
| **Length** | Times the way it came. Over 1 they go on past where the motion started. |
| **Maximum length** | In blocks. 0 is no limit. It only makes lines shorter: for longer ones, raise *Length* or *Time window*. |
| **Length variation** | How much shorter some are than others. At 0 all are as long as their way. |
| **Seed** | Where each one starts and how long it is. With keyframes they flicker. |

## Shape and colors

| Parameter | What it does |
|---|---|
| **Width** | In blocks of the world, next to the form. |
| **Taper** | 1 ends in a point, 0 keeps the width. |
| **Spread** (X, Y, Z) | How big the place they start from is on each axis: 1 is the form, 0 leaves them all in its middle. On a limb the axes are the ones of its bone. Hold Space while dragging to change the three. |
| **Gap** | Blocks between the form and the start of a line, counted from the side it comes out of. At 0 they start right there. |
| **Start color**, **End color** | With their opacity. The end is see-through by default. |
| **Color source** | *Average of the texture* multiplies both by the average color of what each line leaves from (the limb, the armor, the item, the block of a structure): leave them white to have exactly that one. |
| **Luminous** | They do not take the light of the place. With a shader pack they are drawn after it, so they are as bright as their color and do not glow by themselves: add a Glow in their layer for that. |

## When there are lines

The sections **Motion**, **Tolerance** and **Manual direction**, and the option **Separate bones**, are the ones of the [Smear Frames](how-to-modifier-smear-frames.md#when-it-smears).

- An arm that swings by itself gives lines to the arm and not to the body. A dash gives them to all of it.
- A teleport, a cut or the first tick give none. After a sharp change of direction the old ones get shorter until they are gone, in about a tick.
- With **Manual direction** they are there on a still pose too: for a picture, or for something that only looks as if it moved.

## Colors, glints and other effects on the lines

The lines are in the **render layer 1** and the form in the layer 0, so a color made for the form does not reach them.

| Layers of the effect | It reaches |
|---|---|
| 0 | The form |
| 1 | The lines |
| 0 and 1 | Both |

An effect in the **Limbs** scope reaches the lines that leave from those bones, bone by bone. Give each Motion Lines a layer of its own to paint them apart.

## Order in the stack

| Order | Result |
|---|---|
| Motion Lines, then Trail or Array | Each copy has the lines of its own moment |
| Trail or Array, then Motion Lines | The same, with the values they have now |
| With a Trail in the Limbs scope | Each copy has the lines of the limbs it shows |
| With a Step Interpolation | They stay while the pose is held. The time window has to be one whole step at least |
| Smear Frames, then Motion Lines | The lines leave from the end of the smear. Their *Time window* has to be longer than the one of the smear, or they get very short when a motion starts or stops |
| Motion Lines, then Smear Frames | The lines leave from the form as it is posed, so the smear can cover them: raise *Gap* |
| Two Motion Lines | Both are drawn, the first one under the second |

## Examples

1. **A punch.** Limbs, the arm; window 2; count 12; width 0.02.
2. **A sprint.** Form; minimum speed 0.2; speed range 0.05; window 6.
3. **Lines with a halo.** Two of them with the same count, spread, gap and seed, so they are the same lines: the first one wide, in a color, at 30 % of opacity; the second one thin and white.
4. **Something huge that falls.** Window 10 or more; maximum length 0; width 0.2 or more; cut distance over what it moves in a tick.
5. **Only the lines.** A Color Alpha at 0 in the layer 0: the form is gone and they stay.
6. **A picture.** Manual direction, with Z at 3.

## Limits

| Limit | What happens |
|---|---|
| A form or a limb that is **hidden** (not visible) | It has no lines. To leave only the lines, fade it with a Color Alpha. |
| Something half transparent in the middle of very long lines | The lines of a piece are drawn all of them before it or after it. |
| A glint | It covers a line evenly, also where it fades. |
| A gradient or a mask in an effect | It is measured on the box around the lines, which changes as they do. |
| An outline | It does not go around the lines. |
| A shader pack | What has under 10 % of opacity is not drawn, so a line ends a little before. The luminous ones are not cut. |
| Shadows | Only with a shader pack. With Complementary, Euphoria Patches, BSL, Photon and Bliss they are as faint as the lines; with another one, or with *Shader shadow dithering* off, only what has half of its opacity or more casts one. |
| A framebuffer form | What moves inside of it has its lines in its image. *Luminous* ones there are lit as the image is. |
| A copy that is drawn smaller | Its lines are shorter, and not thinner. |
| A copy of some limbs of a form that has other limbs hidden | It can have fewer lines than the form had. |
| Particles, lights, anchors and trails | They have none. Their body parts do. |
| The first person arm | It has none. |
| Many lines | *Count* is for each piece. 1,000 of them in a turn, or *Separate bones* on a model with many bones, cost frames per second. The length costs nothing. |
