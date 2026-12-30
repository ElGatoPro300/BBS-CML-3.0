package mchorse.bbs_mod.cubic.round;

import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * How the edges of a box are rounded: each edge is a quarter of a cylinder and each corner an eighth of a sphere. Every point stays on the face it was on, so a face keeps its picture, and it
 * is still made of faces of 4 corners. A side that is kept sharp stays where it is, and the edges that go to it go straight up to it. It never changes. Zero-UI.
 */
public final class CubeRounding
{
    /** Two cuts closer than this part of the box are one. */
    private static final float SAME = 1.0E-5F;
    private static final double EIGHTH = Math.PI / 4D;

    private final Vector3f min;
    private final Vector3f max;
    private final float radius;
    private final int segments;
    /** The sides kept sharp: the lesser ones of X, Y and Z, then the greater ones. */
    private final boolean[] sharp;
    /** Where the faces are cut along each axis, in order. */
    private final float[][] cuts = new float[3][];

    /** A corner of a face, and where it was on it: how far to its second corner and how far to its last one, 0 to 1. */
    public record Point(Vector3f position, Vector3f normal, float along, float across)
    {}

    /**
     * @param radius   how far from the edge it starts, in the units of the box; as much as there is room for
     * @param segments how many faces there are from each side of an edge to its middle
     * @param sharp    the sides kept sharp: the lesser ones of X, Y and Z, then the greater ones
     * @return the rounding, or {@code null} when there is nothing to round
     */
    public static CubeRounding of(Vector3f min, Vector3f max, float radius, int segments, boolean[] sharp)
    {
        float most = room(new Vector3f(max).sub(min), radius, sharp);
        int axes = 0;

        for (int axis = 0; axis < 3; axis++)
        {
            axes += sharp[axis] && sharp[axis + 3] ? 0 : 1;
        }

        /* An edge is between two axes */
        return axes < 2 || !(most > 0F) ? null : new CubeRounding(min, max, most, Math.max(1, segments), sharp);
    }

    /** @return the radius, or as much of it as there is room for in a box of that size */
    public static float room(Vector3f size, float radius, boolean[] sharp)
    {
        float most = radius;

        for (int axis = 0; axis < 3; axis++)
        {
            int rounded = (sharp[axis] ? 0 : 1) + (sharp[axis + 3] ? 0 : 1);

            most = rounded > 0 ? Math.min(most, size.get(axis) / rounded) : most;
        }

        return most;
    }

    private CubeRounding(Vector3f min, Vector3f max, float radius, int segments, boolean[] sharp)
    {
        this.min = new Vector3f(min);
        this.max = new Vector3f(max);
        this.radius = radius;
        this.segments = segments;
        this.sharp = sharp.clone();

        for (int axis = 0; axis < 3; axis++)
        {
            this.cuts[axis] = this.cutsOf(axis);
        }
    }

    /** The same around a box this much bigger on every side, so there is the same room between both everywhere. */
    public CubeRounding grown(float amount)
    {
        return new CubeRounding(new Vector3f(this.min).sub(amount, amount, amount), new Vector3f(this.max).add(amount, amount, amount), this.radius + amount, this.segments, this.sharp);
    }

    private float[] cutsOf(int axis)
    {
        float min = this.min.get(axis);
        float max = this.max.get(axis);
        float same = (max - min) * SAME;
        List<Float> cuts = new ArrayList<>();

        cuts.add(min);

        for (int i = 1; i <= this.segments && !this.sharp[axis]; i++)
        {
            cuts.add(min + this.radius * i / this.segments);
        }

        for (int i = this.segments; i > 0 && !this.sharp[axis + 3]; i--)
        {
            cuts.add(max - this.radius * i / this.segments);
        }

        cuts.add(max);

        List<Float> kept = new ArrayList<>();

        for (float cut : cuts)
        {
            if (kept.isEmpty() || cut - kept.get(kept.size() - 1) > same)
            {
                kept.add(cut);
            }
        }

        /* The last one is the side, not something close to it */
        kept.set(kept.size() - 1, max);

        float[] array = new float[kept.size()];

        for (int i = 0; i < array.length; i++)
        {
            array[i] = kept.get(i);
        }

        return array;
    }

    public float getRadius()
    {
        return this.radius;
    }

    /** Whether a side is kept sharp: the lesser ones of X, Y and Z, then the greater ones. */
    public boolean isSharp(int side)
    {
        return this.sharp[side];
    }

    /** @return where the faces are cut along an axis, in order, both sides among them. It is read and never changed */
    public float[] cuts(int axis)
    {
        return this.cuts[axis];
    }

    /**
     * Takes a point of a side of the box to where the rounding has it.
     *
     * @param point  it is changed in place
     * @param side   which one: the axis for a lesser side, the axis and 3 for a greater one
     * @param normal where the surface faces there
     */
    public void round(Vector3f point, int side, Vector3f normal)
    {
        Vector3f out = new Vector3f();
        Vector3f core = new Vector3f(point);
        float most = 0F;

        for (int axis = 0; axis < 3; axis++)
        {
            float less = this.sharp[axis] ? 0F : (this.min.get(axis) + this.radius - point.get(axis)) / this.radius;
            float more = this.sharp[axis + 3] ? 0F : (point.get(axis) - this.max.get(axis) + this.radius) / this.radius;

            /* Even steps on the face are even steps of the turn, so the picture is as wide all along it */
            float off = more > 0F ? (float) Math.tan(Math.min(1F, more) * EIGHTH) : less > 0F ? (float) -Math.tan(Math.min(1F, less) * EIGHTH) : 0F;

            if (off != 0F)
            {
                out.setComponent(axis, off);
                core.setComponent(axis, off > 0F ? this.max.get(axis) - this.radius : this.min.get(axis) + this.radius);
                most = Math.max(most, Math.abs(off));
            }
        }

        normal.zero().setComponent(side % 3, side < 3 ? -1F : 1F);

        if (most > 0F)
        {
            out.normalize();

            /* On a side that is sharp the points go in with the edges around it, and it stays flat */
            point.set(core).fma(this.radius * most, out);

            if (!this.sharp[side])
            {
                normal.set(out);
            }
        }
    }

    /**
     * Cuts a whole side of the box in the faces it is made of.
     *
     * @param a its corners, going around it
     * @return the four corners of each one, going around as the side does
     */
    public List<Point[]> face(Vector3f a, Vector3f b, Vector3f d, int side)
    {
        int first = axisOf(a, b);
        int second = axisOf(a, d);
        float[] along = this.parts(first, b.get(first) < a.get(first));
        float[] across = this.parts(second, d.get(second) < a.get(second));
        Point[][] points = new Point[along.length][across.length];

        for (int i = 0; i < along.length; i++)
        {
            for (int j = 0; j < across.length; j++)
            {
                Vector3f point = new Vector3f(a).setComponent(first, along[i]).setComponent(second, across[j]);
                Vector3f normal = new Vector3f();

                this.round(point, side, normal);
                points[i][j] = new Point(point, normal, partOf(along, i), partOf(across, j));
            }
        }

        List<Point[]> faces = new ArrayList<>();

        for (int i = 1; i < along.length; i++)
        {
            for (int j = 1; j < across.length; j++)
            {
                faces.add(new Point[] {points[i - 1][j - 1], points[i][j - 1], points[i][j], points[i - 1][j]});
            }
        }

        return faces;
    }

    private static int axisOf(Vector3f a, Vector3f b)
    {
        return new Vector3f(b).sub(a).absolute().maxComponent();
    }

    private float[] parts(int axis, boolean back)
    {
        float[] parts = this.cuts[axis].clone();

        for (int i = 0; back && i < parts.length; i++)
        {
            parts[i] = this.cuts[axis][parts.length - 1 - i];
        }

        return parts;
    }

    private static float partOf(float[] parts, int index)
    {
        return (parts[index] - parts[0]) / (parts[parts.length - 1] - parts[0]);
    }
}
