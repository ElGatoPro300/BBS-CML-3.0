# How to write a geometry modifier

> Author guide. It covers what is particular to a modifier that **changes the shape** of a form. The rest (type, registry, tracks, panel, languages) is in [how-to-modifier.md](how-to-modifier.md).
> Design: section 7 of [smear-frames-and-motion-lines-blueprint.md](smear-frames-and-motion-lines-blueprint.md). The Smear Frames ([how to use them](how-to-modifier-smear-frames.md)) is the one that is built on it.

A **deform** (a smear, a twist, a taper) moves the points that are drawn, in each frame. It is written once, without imports of the game, and works on every form: the maths sees faces and never asks what form they are of.

An **edit** (a bevel, a subdivision, voxels) makes other faces before that. The only one there is rounds the edges: [how-to-rounded-edges.md](how-to-rounded-edges.md). Sections 18, 22 and 24 of the blueprint say what others need.

## The way of a draw

| Step | Who | What it knows |
|---|---|---|
| 1. `IGeometryModifier#contributeGeometry` | Your modifier, in the walk of the stack | Its parameters. **Not the pose**: it does not exist yet |
| 2. `GeometryEffect#prepare` | Your effect, for each piece and draw | The piece as it is posed, and what the form offers (`GeometryContext`) |
| 3. `GeometryDeform` | Your deform | The answer: a matrix, or a `MeshDeform` that moves points |

A **piece** (`GeometryPiece`) is what is deformed as one thing: the whole form, or a limb with what hangs from it. `PieceReach` works out the pieces from the scope, the limbs and their weights.

**Everything is in the space of the root of the form**, in blocks. The Y axis is up.

## A whole example: a twist

It turns the form around its vertical axis, nothing at the bottom and `degrees` at the top.

The modifier hands over an effect with its parameters read. With no strength it writes nothing, and the form pays nothing:

```java
package example.twist;

import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.geometry.GeometryTarget;
import mchorse.bbs_mod.modifiers.geometry.IGeometryModifier;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.runtime.PieceReach;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;

public class TwistModifier extends Modifier implements IGeometryModifier
{
    public static final Link ID = new Link("example", "twist");

    public final ValueFloat degrees = new ValueFloat("degrees", 90F);

    public TwistModifier()
    {
        this.add(this.degrees);
    }

    @Override
    public Link getType()
    {
        return ID;
    }

    @Override
    public void contributeGeometry(GeometryTarget target, ModifierEnv env)
    {
        float degrees = this.keyedFloat(env, "degrees", this.degrees.get()) * this.strengthAt(env);

        if (degrees != 0F)
        {
            target.table().contribute(this.instanceId.get(), new TwistEffect(degrees), PieceReach.of(this, env, target.prefix(), false));
        }
    }
}
```

The effect measures the piece. `context.mesh()` is false for a form that cannot move its points one by one (one that is too big, or one of an addon): it gives a matrix then, and never asks what form it is:

```java
package example.twist;

import mchorse.bbs_mod.modifiers.geometry.GeometryContext;
import mchorse.bbs_mod.modifiers.geometry.GeometryDeform;
import mchorse.bbs_mod.modifiers.geometry.GeometryEffect;
import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;

import org.joml.Matrix4f;
import org.joml.Vector3f;

public record TwistEffect(float degrees) implements GeometryEffect
{
    @Override
    public GeometryDeform prepare(GeometryPiece piece, GeometryContext context)
    {
        Vector3f up = new Vector3f(0F, 1F, 0F);
        Vector3f centre = piece.centre(new Vector3f());
        float bottom = piece.min(up);
        float height = piece.max(up) - bottom;
        float turn = (float) Math.toRadians(this.degrees) * piece.weight();

        if (!(height > 0F) || turn == 0F)
        {
            return null;
        }

        /* What the middle does: for what goes with the piece and cannot be twisted */
        Matrix4f middle = new Matrix4f().translate(centre.x, 0F, centre.z).rotateY(turn * 0.5F).translate(-centre.x, 0F, -centre.z);

        return context.mesh() ? new TwistDeform(centre.x, centre.z, bottom, turn / height, middle) : () -> middle;
    }
}
```

The deform says how much an edge has to be cut, moves the points, and writes what it depends on:

```java
package example.twist;

import mchorse.bbs_mod.modifiers.geometry.mesh.BoneDeform;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryEdge;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryKey;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryPoints;
import mchorse.bbs_mod.modifiers.geometry.mesh.MeshDeform;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/** @param turn radians in each block of height */
public record TwistDeform(float x, float z, float bottom, float turn, Matrix4f nearest) implements MeshDeform
{
    /** An edge that turns more than this is seen as straight pieces. */
    private static final float STEP = (float) Math.toRadians(10D);

    @Override
    public int cuts(GeometryEdge edge, BoneDeform bone)
    {
        Vector3f a = bone.toRoot().transformPosition(edge.a(), new Vector3f());
        Vector3f b = bone.toRoot().transformPosition(edge.b(), new Vector3f());

        return (int) Math.ceil(Math.abs((b.y - a.y) * this.turn) / STEP);
    }

    @Override
    public void move(GeometryPoints points)
    {
        float[] positions = points.positions();

        for (int i = 0; i < positions.length; i += 3)
        {
            float angle = (positions[i + 1] - this.bottom) * this.turn;
            float sin = (float) Math.sin(angle);
            float cos = (float) Math.cos(angle);
            float x = positions[i] - this.x;
            float z = positions[i + 2] - this.z;

            positions[i] = this.x + x * cos + z * sin;
            positions[i + 2] = this.z - x * sin + z * cos;
        }
    }

    @Override
    public void key(GeometryKey key)
    {
        key.add(this.x).add(this.z).add(this.bottom).add(this.turn);
    }
}
```

That is all of it. The engine cuts the faces, turns the normals, keeps the joints closed, takes the body parts of a limb along (`CarriedDeform`) and gives the shape to every pass: glint, colours, both outlines, armor, held items, half transparent draws and the shadow of a shader pack. The example is compiled and run through
the four ways a form is drawn.

**The type has to name the table** in its constructor, or the first draw has no effect:

```java
    public TwistModifierType()
    {
        Objects.requireNonNull(GeometryTable.CAPABILITY);
    }
```

It also returns `ModifierUiCategory.DEFORM`, the scopes Form and Limb, and in `evaluateFormSupport` says no to a form with neither a body nor body parts (`SmearModifierType` has it).

## Rules

| Rule | Why |
|---|---|
| **`cuts` and `blocks` only look at the edge**, and give the same with its ends the other way around | Two faces that share it are asked apart. If they were cut differently there would be a gap |
| **`key` has everything the result depends on**, but the bone | A mesh is kept and used again while its key is the same. What is left out shows as a deform that does not update |
| **Never read what another modifier did** | The boxes of a piece are the ones of the pose, before any deform. The order of the stack does the rest |
| **An effect and a deform never change** once made | All the passes of a frame share them, and the draws that wait in a queue use them later. Records are the easy way |
| **Multiply by `piece.weight()`** | It is how a limb that is keyed comes in little by little |
| **Give `nearest()`** when there is no matrix | What cannot move its points (a light or particles hung from a limb, a structure that is too big) takes it. Without it, it stays where it was |
| **A deform is `null` when it does nothing** | Then nothing is cut nor kept |
| **Do not make small arrays inside of the loop of the points** | Java 25 crashed the game while it optimized one |
| **Do not count on the vertices of the file** | The cuts add some, and an edit will add more. A point is known by its place: `GeometryPoints#rest` is where it is on the body with nothing done to it |

A point sent to something that is not a number stays where it was, and any number of cuts is taken to 1 to 16.

## More than moving points

- **To leave parts out** (a dissolve): `choosesBlocks`, `blocks` (how many along an edge) and `keeps` (whether one is drawn). Decide by the place at rest, so the pattern does not slide. A deform can have a **matrix** and leave blocks out too: `move` is not called then. See `SmearTip` and `SmearDissolve`.
- **To follow the motion**: extend `MotionModifier`, which has its parameters and its panel, say how many ticks back in `GeometryEffect#motionWindow`, and ask `context.motion()`. See `SmearEffect`.
- **Other values for some limbs** (by a rule): `GeometryEffect#of(limb)`. See `SmearByLimb`.
- **Another deform for each bone of a piece**: `GeometryDeform#of(bone)`. See `SmearLimbs`.
- **Something small stuck to the surface** (strands): give a copy with a bigger size in `GeometryDeform#grained`, and ask for the cuts with `GeometryGrain.parts`. In a model with thousands of faces it would need millions of cells. See `SmearCurve`.
- **To move the cells apart** (`splits`): only on cubic models and on what the game draws (mobs, items, blocks, text, armor). Flat forms and skinned models go on sharing their points. Nobody uses it yet: it is for a Build modifier.

## A new form, or one of an addon

A form gets the **matrices** with nothing done, if it draws from the stack of its renderer. To be measured well it overrides `FormRenderer#measureShape`. To have its points moved it draws through `CustomVertexConsumerProvider` and says how many faces it has in `FormRenderer#faceCount`;
if it does not, the panel of the Smear says that it is only stretched. A renderer with buffers of its own takes one of the adapters of section 7 of the blueprint.

## Before it is done

- Two boxes that share an edge, twisted a lot: no gap between them.
- With the parameter at 0, and with the modifier off: the form is as it was, and nothing is cut.
- A joint that bends, a limb with half its weight, and two of your modifiers one after the other, in both orders.
- A cubic model, an emoticon, a mob, an image and a block. With an outline (Geometry), half transparent and with a shader pack.
- The time of it with a model of many triangles.

## What is stuck to a limb

`GeometryEffect#sticksBodyParts` takes along the body parts that are over a limb (`FormGeometry#isOver`), in every scope, and `MeshDeform#sticks` makes them follow the faces as they are drawn (`GeometrySurface`) instead of the same maths. Every deform of the chain has to stick for that. A renderer gives those faces with `GeometrySource#surface`; without them, a deform that measures something on the limb asks for it with `GeometryPoints#ofLimb`. A deform that leaves blocks out says with `MeshDeform#sticksBlocks` that what is stuck loses the ones the faces lose. `SmearCurve` is the example.
