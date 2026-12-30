package mchorse.bbs_mod.modifiers.wind;

import mchorse.bbs_mod.modifiers.geometry.mesh.BoneDeform;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryEdge;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryKey;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryMesh;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryPoints;
import mchorse.bbs_mod.modifiers.geometry.mesh.MeshDeform;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Bends a piece along its middle line as a stalk: what is before the line starts does not move, and from there on each slice is turned more than the one before. The line never gets
 * longer nor shorter, and the slices keep their size. Zero-UI.
 */
public final class WindBend implements MeshDeform
{
    /** Slices that are worked out; between two of them it is straight. */
    static final int STEPS = 16;

    /** How far from the curve an edge may be, in blocks: a sixth of a texel. */
    private static final float TOLERANCE = 0.01F;
    /** Numbers of a slice: where its middle is, and where its two sides look. */
    private static final int SIZE = 9;

    /** Along the line, and the two sides of the slices, all of length 1. */
    private final Vector3f axis;
    private final Vector3f wind;
    private final Vector3f side;
    /** Where the line starts, and how far along the axis that is. */
    private final Vector3f base;
    private final float from;
    private final float length;
    private final float[] slices = new float[(STEPS + 1) * SIZE];
    /** Where the line goes after its end. */
    private final Vector3f tip = new Vector3f();
    /** The most it turns in a unit of its length. */
    private final float turn;
    private final Matrix4f nearest;

    /** How much a slice leans, in radians. */
    @FunctionalInterface
    interface Lean
    {
        /**
         * @param at   0 to 1 along the line
         * @param dest what it leans to the wind (X) and to its side (Y)
         */
        void at(float at, Vector3f dest);
    }

    /**
     * @param axis   along the line, of length 1
     * @param wind   where the wind blows, of length 1 and square to the axis
     * @param base   where the line starts
     * @param length how long it is, over 0
     */
    WindBend(Vector3f axis, Vector3f wind, Vector3f base, float length, Lean lean)
    {
        this.axis = axis;
        this.wind = wind;
        this.side = new Vector3f(axis).cross(wind);
        this.base = base;
        this.from = base.dot(axis);
        this.length = length;

        Vector3f middle = new Vector3f(base);
        Vector3f leans = new Vector3f();
        Vector3f before = new Vector3f();
        float most = 0F;

        for (int i = 0; i <= STEPS; i++)
        {
            if (i > 0)
            {
                lean.at((i - 0.5F) / STEPS, leans);
                middle.fma(length / STEPS, this.turned(leans).transform(axis, this.tip));
            }

            lean.at((float) i / STEPS, leans);
            most = i == 0 ? 0F : Math.max(most, leans.distance(before));
            before.set(leans);

            Quaternionf turned = this.turned(leans);

            turned.transform(axis, this.tip);
            this.write(i * SIZE, middle);
            this.write(i * SIZE + 3, turned.transform(wind, new Vector3f()));
            this.write(i * SIZE + 6, turned.transform(this.side, new Vector3f()));
        }

        this.turn = most * STEPS / length;
        this.nearest = new Matrix4f().translate(base).rotate(new Quaternionf().rotationTo(axis, middle.sub(base))).translate(-base.x, -base.y, -base.z);
    }

    private Quaternionf turned(Vector3f leans)
    {
        float angle = (float) Math.hypot(leans.x, leans.y);

        if (angle < 1.0E-7F)
        {
            return new Quaternionf();
        }

        Vector3f around = new Vector3f(this.wind).mul(leans.x / angle).fma(leans.y / angle, this.side);

        around.set(new Vector3f(this.axis).cross(around));

        return new Quaternionf().rotationAxis(angle, around.x, around.y, around.z);
    }

    private void write(int at, Vector3f vector)
    {
        this.slices[at] = vector.x;
        this.slices[at + 1] = vector.y;
        this.slices[at + 2] = vector.z;
    }

    @Override
    public Matrix4f nearest()
    {
        return this.nearest;
    }

    @Override
    public int cuts(GeometryEdge edge, BoneDeform bone)
    {
        Vector3f way = bone.toRoot().transformDirection(new Vector3f(edge.b()).sub(edge.a()));
        float turned = Math.abs(way.dot(this.axis)) * this.turn;

        /* An edge strays from its curve by an eighth of its length for each radian it turns */
        return (int) Math.min(GeometryMesh.MAX_PARTS, Math.ceil(Math.sqrt(edge.length() * turned / (8F * TOLERANCE)) - 0.01D));
    }

    @Override
    public void move(GeometryPoints points)
    {
        float[] positions = points.positions();
        Vector3f point = new Vector3f();
        Vector3f moved = new Vector3f();

        for (int i = 0; i < positions.length; i += 3)
        {
            point.set(positions[i], positions[i + 1], positions[i + 2]);

            if (this.move(point, moved))
            {
                positions[i] = moved.x;
                positions[i + 1] = moved.y;
                positions[i + 2] = moved.z;
            }
        }
    }

    /** @return whether the point is after the start of the line; before it nothing moves */
    boolean move(Vector3f point, Vector3f dest)
    {
        float along = point.dot(this.axis) - this.from;

        if (!(along > 0F))
        {
            return false;
        }

        point.sub(this.base);

        float wind = point.dot(this.wind);
        float side = point.dot(this.side);
        float step = Math.min(1F, along / this.length) * STEPS;
        int at = Math.min(STEPS - 1, (int) step);
        float part = step - at;

        for (int axis = 0; axis < 3; axis++)
        {
            float from = this.at(at * SIZE + axis, wind, side);
            float to = this.at((at + 1) * SIZE + axis, wind, side);

            dest.setComponent(axis, from + (to - from) * part);
        }

        if (along > this.length)
        {
            dest.fma(along - this.length, this.tip);
        }

        return true;
    }

    private float at(int index, float wind, float side)
    {
        return this.slices[index] + this.slices[index + 3] * wind + this.slices[index + 6] * side;
    }

    @Override
    public void key(GeometryKey key)
    {
        key.add(this.axis).add(this.wind).add(this.base).add(this.length);

        for (float number : this.slices)
        {
            key.add(number);
        }
    }
}
