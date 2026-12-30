# How to use the Smear Frames modifier

> Operator guide. Design, phases and findings: [smear-frames-and-motion-lines-blueprint.md](smear-frames-and-motion-lines-blueprint.md). Lines instead of a stretch: [how-to-modifier-motion-lines.md](how-to-modifier-motion-lines.md). To write another modifier of this kind: [how-to-geometry-modifier.md](how-to-geometry-modifier.md).

What moves fast is **stretched back along the way it came**, as in hand-drawn animation. The motion is read from the film (or from the live form), so there is nothing to draw: add the modifier, and a punch or a dash smears by itself. It goes away when the movement ends.

It is in the **Deform** category, for films, animation states and the form editor.

## Quick start

1. Add **Smear Frames** to a replay. A dash already smears.
2. For a punch, set the scope to **Limbs** and tick the arm. What hangs from it (the forearm, the item, the armor, its body parts) goes along, on the same curve.
3. Change **Mode** to **Curved** if the arm swings: it leaves an arc.
4. Key **Enabled** or the **Envelope** if you only want it in some moments.

For several limbs with values of their own, add a Smear Frames and use the limb icon in the header of its panel (**Change smear by limb...**): mark the bones, and it makes a Variables modifier and a track for each limb. The icon is lit while some limb has values made there.

For **copies of earlier moments**, raise **Copies** in the section of that name. Each copy has its own smear, and needs no other modifier:

- **Reach of the copies** is how far the last one is behind the end of the smear of the form, in time windows (*Time window*). The others are spread evenly from the form to it: more copies are closer together, and a shorter window brings all of them closer. The smear can cover the first ones in a slow motion. At 1 the last one is a whole window behind that end; raise it for a longer trail, with an *Amount* over 1, or when a short window leaves them over the form. Under 1 they get closer, and at 0 they are on it. Under a Step Interpolation it has to be longer than a step.
- **Maximum separation** is the blocks from the form to the first copy, and from one copy to the next, at most: in a fast turn they come closer, and the trail lasts less, so raise *Copies* for a longer one, with more *Reach* for them to keep their distance. 0 is no limit. It is measured half a block away from the joints: for something long, as a sword, use a smaller number.
- **Opacity** and **Size of the last copy** (X, Y and Z; hold Space while dragging to change all three): the ones before go little by little from the form to it. When only a limb is seen the axes are the ones of its bone. A limb changes around its joint, also when it is the only thing a copy shows.
- **Dissolve of the last copy:** each copy loses more blocks than the one before, all over it. It is apart from the *Dissolve* of *Ragged ends*, which only eats the end of each smear, and uses its blocks and its seed. At 1 nothing is left of the last one.
- **Limbs:** the ones that smear, with all that hangs from them, or others. The base transform is the whole form.
- **Hide when still** (on): a copy only shows the limbs and the body parts that moved since then faster than the *Tolerance* of the smear asks for, and what hangs from them. A punch leaves copies of the arm and of what it holds, and a dash of all the actor. How fast a limb goes is seen from the actor, as in the smear: a runner leaves no copies of his arms because he runs. For slower motions, lower the *Minimum speed*. To copy only some limbs, choose them in *Limbs*. Off, the copies are always there, whole.
- **Own tolerance** (off): the copies stop using the *Tolerance* of the smear and have the same values for themselves. Raise the minimum for copies only of the fastest hits, or lower it for copies of what does not smear. The range tells the distance: at the minimum the copies are on the form, and they get to their place as it goes faster. Their opacity does not change with the speed. It needs *Hide when still*.
- The *envelope* and the *entry time* of the smear reach its copies too.
- With less than all the motion (*Motion that counts*) they go with the actor. With a direction by hand they are spread along it, and the last one is past the end of the smear.
- They stand where the Smear is in the list, as the ones of a Trail do: what is above it is copied as it was at that moment, and what is below runs at the present in all of them.

A Smear whose copies are of a Trail and a Variables modifier, made with the menu there was before, goes on as it was, and has **Change copies...** at the top of its panel.

## The two modes

| Mode | What it does | Use it for |
|---|---|---|
| **Simple** (default) | The whole piece is stretched in one direction | Dashes, falls, projectiles, short hits |
| **Curved** | Each point follows its own path. The shoulder stays and the hand is the last one | Swings, spins |

In a straight movement both are the same. A turn is never drawn longer than half a turn.

## Shape

| Parameter | What it does |
|---|---|
| **Amount** | Times the length of the way it travelled. |
| **Maximum length** | In blocks. 0 is no limit. Leave it at 0 for a big form that turns: its far side goes 2 blocks in a very small part of a turn. A body part is measured on the form it hangs from, so a tree in the hands bends as much as who spins with it. |
| **Lead** | 0 leaves it all behind; 1 puts it all in front. |
| **Squash** | How much thinner it gets as it stretches. |
| **Entry time** | Ticks the smear of each limb takes to grow since it starts to move, or since the modifier is switched on. With it, the smear never goes behind where that motion started. 0 is at once. A punch looks good with 2 to 4. |

## When it smears

| Parameter | What it does |
|---|---|
| **Time window** | How many ticks back it looks. More ticks, a longer smear. |
| **Measured by** | What has to be fast: the **speed**, the **rotation** or **either**. |
| **Minimum speed**, **Speed range** | It starts at the first one and is complete when the second one is added. In blocks per tick: walking is about 0.22 and sprinting 0.28. |
| **Minimum rotation**, **Rotation range** | The same in degrees per tick. |
| **Motion that counts** | *World*: everything. *Follow position*: all but the travel of the actor (a spin on a moving horse). *Follow rotation*: only what moves inside the actor (a sword swing while running). *Own motion*: only what the form does from where it hangs. |
| **Manual direction** | A vector instead of the motion. It works on a still pose too. |
| **Separate bones** | Each bone goes by itself, and so do the body parts. For something big that hangs from a limb, as a tree in the hands. |

A teleport or a cut makes no smear, and neither does the way before a sharp change of direction: a ball that bounces smears from the bounce on.

## Body parts that stay on the surface

**Stick body parts** (in Shape, not animated, on by default) is for what is put on the skin: an image or a framebuffer over the eyes, a badge, glasses. They follow the surface they hang from with the same strands and the same holes.

- It is for what is near: all of it inside of the box of the limb, made twice as big. Something flat that lies along a side of that box (an image, a framebuffer) can go much further past it, up to 4 times its longest side from the middle. Something else that is bigger or further (a tree, a sword) smears by itself.
- Any *Strand width* works, on models, emoticons and mobs.
- It follows the closest layer: an image right over the skin goes with the skin, and one over the hat goes with the hat.
- Leave the image a little in front of the skin, about 0.1 pixels. Much further, and it moves away in a curve.
- What a body part does by itself does not smear then.

## Ragged ends

| Parameter | What it does |
|---|---|
| **Irregularity**, **Strand width** (X, Y, Z) | Curved only. Some parts of the end are shorter, and how wide they are on each axis of the limb: 16, 1 and 16 are horizontal bands, 1, 32 and 1 vertical strips. Hold Space while dragging to change the three. |
| **Dissolve** | The end goes away in pixels. |
| **Dissolve start** | How far along the smear it begins. |
| **Pixel block** | The side of what goes away, in pixels of the texture. |
| **Seed** | Another pattern. Key it to make it flicker. |
| **Dissolve pattern** | Moves, rotates and stretches the pattern of what goes away, on the axes of each limb. The *Dissolve* of the copies has it too. |
| **Automatic stagger** | On, the lines of a stretched pattern do not all end at the same place. It adds up with the next one; off, only that one counts. |
| **Pattern stagger** (X, Y, Z) | How far each row slides along each axis, each one its own way. It can be keyed. |

**Lines and not spots:** with 8 in the X of the scale, the holes are 8 pixels long in X. On a limb X is the one of its bone, so turn the pattern, or stretch another axis, until the lines go along the motion. The faces a line points at only show its end. Key the position to make the lines run together, or the stagger from 0 to 10 for each one to go at its own speed. The pixels stay whole: a turned line has steps.

## With other modifiers

The list is read from top to bottom.

| Order | Result |
|---|---|
| Smear, then Trail or Array | Each copy has the smear of its own moment |
| Trail or Array, then Smear | The same, with the values the Smear has now |
| Smear and Step Interpolation, in any order | It goes from the previous held pose to the new one, and stays while the pose is held |
| Smear and Shake | The shake counts as motion |
| Two Smears on one limb | They add up |

## Examples

1. **A punch.** Limbs, the arm; Curved; window 2. Amount from 1 to 2.
2. **A sword swing while running.** The same, with *Motion that counts* in Follow rotation.
3. **A dash that vanishes.** Form; Simple; amount 2; Dissolve 1. For streaks, stretch the *Dissolve pattern* along the dash.
4. **Animation in steps.** Step Interpolation of 2 or 3 ticks and a Smear: a smear frame in each step.
5. **A spin of a head.** Limbs, the head; Curved; *Measured by* Rotation.
6. **A pose for a picture.** Manual direction, with Z at 1.

## Limits

| Limit | What happens |
|---|---|
| Particles, lights, anchors and trails | They have no shape to stretch. Their body parts do smear. |
| A structure or a repeated block that is very big | Over the limit in the settings (*Curved shapes: vertices of a form*, 100,000) it is stretched whole. The panel says so. |
| A form that moves straight towards its own flat face | An image has no thickness, so nothing trails behind. |
| The first person arm | It does not smear. |
| Physics (hair, ropes) after a jump in the film | They cannot be worked out for the past, so they do not count until it plays. |
| What a mob draws outside of its bones (the block of an enderman, the mushrooms of a mooshroom) | It goes with the whole form and not with a chosen limb. The line of a fishing rod is not curved. |
| Very thin strands on a model with thousands of faces | They are drawn as asked, and cost frames per second: a 3D player with 0.25 takes about 9 ms with a common skin, and up to 57 when its outer layer is all full. A wider *Strand width* is much faster. Only a model several times bigger gets wider strands than asked. |
| Big structures, with thin strands or tight curves | They are cut in fewer parts. *Curved shapes: detail* in the settings raises it (up to 8) before a video is rendered, or lowers it to gain frames per second. |
| Colour masks | They are measured where each point is drawn, so on a curve they slide: a little on an arm, and a lot on something big that bends half a turn. Without a mask there is no difference. |
| An FBX or glTF with some parts in centimetres and others in metres | Some of its big faces may stay straight in Curved. |
| The normal emoticons, dissolved with armor | One pixel in four of the armor goes in another place than the one of the skin. |
| The ground | A smear can go through blocks. |
| The hitbox, the shadow on the ground and the name | They do not stretch. The shadow of a shader pack does. |
