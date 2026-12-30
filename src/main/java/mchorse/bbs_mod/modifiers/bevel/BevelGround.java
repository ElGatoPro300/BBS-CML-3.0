package mchorse.bbs_mod.modifiers.bevel;

import mchorse.bbs_mod.cubic.round.CubeRounding;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometrySheet;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/**
 * A rounded box something flat is on (a face on a head). The image has no edges of its own to round: it goes along the side it is on, as far from it as it was, and what goes past an edge turns
 * around it. Zero-UI.
 *
 * @param rising for each side of the box, whether its faces are cut in triangles along the diagonal where both axes of the side grow
 * @param toDraw from the space of the box to where it is drawn
 */
public record BevelGround(CubeRounding rounding, boolean[] rising, Matrix4f toDraw)
{
    /** How far in front of a side an image can be and still be on it, in blocks: farther it is something the limb holds. */
    private static final float ABOVE = 2F / 16F;
    private static final float UNDER = 1F / 16F;
    /** How much of a side an image can go past it: a pair of wings is on a back and does not go around it. */
    private static final float PAST = 0.75F;
    /** The same for a frame: most of it is empty, and what is seen can be in any part of it. */
    private static final float FRAME_PAST = 2F;
    /** What is on the side itself goes this far in front of it, in blocks, or both would be at the same depth. */
    private static final float LIFT = 1F / 8192F;
    /** The cosine of the most an image can be turned from a side. */
    private static final float ALONG = 0.95F;
    /** From where an edge of the image is taken to go along one of the box. */
    private static final float SAME = 0.9999F;
    /** The parts of an image that is turned on its side. */
    private static final int PARTS = 24;
    /** Parts of a block two points are told apart in, or the camera would change them a little in each frame. */
    private static final float SNAP = 65536F;

    /** An image in the space of a box, and the side it is on. */
    private record Place(BevelGround ground, Matrix4f toBox, int side, float away)
    {}

    /**
     * @param grounds the boxes it can be on
     * @param matrix  where the image is drawn
     * @param quadXY  its corners: top left, top right, bottom left, bottom right, each x then y
     * @param frame   whether it is the frame of a picture, which is bigger than what is seen of it, and not an image by itself
     * @return the image along the nearest of them, or {@code null} when it is on none
     */
    public static GeometrySheet sheet(List<BevelGround> grounds, Matrix4f matrix, float[] quadXY, boolean frame)
    {
        Place place = null;

        for (BevelGround ground : grounds)
        {
            Place other = ground.place(matrix, quadXY, frame);

            if (other != null && (place == null || Math.abs(other.away()) < Math.abs(place.away())))
            {
                place = other;
            }
        }

        return place == null ? null : place.ground().along(place, quadXY);
    }

    private static float low(CubeRounding rounding, int axis)
    {
        return rounding.cuts(axis)[0];
    }

    private static float high(CubeRounding rounding, int axis)
    {
        return rounding.cuts(axis)[rounding.cuts(axis).length - 1];
    }

    /** How far in front of a side a point is. */
    private static float away(CubeRounding rounding, int side, Vector3f point)
    {
        int axis = side % 3;

        return side < 3 ? low(rounding, axis) - point.get(axis) : point.get(axis) - high(rounding, axis);
    }

    private Place place(Matrix4f matrix, float[] quadXY, boolean frame)
    {
        Matrix4f toBox = new Matrix4f(this.toDraw).invert().mul(matrix);
        Vector3f center = toBox.transformPosition(new Vector3f((quadXY[0] + quadXY[2]) / 2F, (quadXY[1] + quadXY[5]) / 2F, 0F));
        Vector3f normal = toBox.transformDirection(new Vector3f(1F, 0F, 0F)).cross(toBox.transformDirection(new Vector3f(0F, 1F, 0F))).normalize();

        if (!center.isFinite() || !normal.isFinite())
        {
            return null;
        }

        int axis = new Vector3f(normal).absolute().maxComponent();
        int side = center.get(axis) * 2F < low(this.rounding, axis) + high(this.rounding, axis) ? axis : axis + 3;
        float away = away(this.rounding, side, center);

        if (Math.abs(normal.get(axis)) < ALONG || this.rounding.isSharp(side) || away > ABOVE || away < -Math.min(UNDER, this.rounding.getRadius() / 2F))
        {
            return null;
        }

        for (int i = 0; i < 3; i++)
        {
            float low = low(this.rounding, i);
            float high = high(this.rounding, i);
            float past = (high - low) * (frame ? FRAME_PAST : PAST);
            float beside = frame ? (high - low) * PAST : UNDER;

            if (i != axis && (center.get(i) < low - beside || center.get(i) > high + beside))
            {
                return null;
            }

            for (int corner = 0; i != axis && corner < 4; corner++)
            {
                float at = toBox.transformPosition(new Vector3f(quadXY[corner * 2], quadXY[corner * 2 + 1], 0F)).get(i);

                if (at < low - past || at > high + past)
                {
                    return null;
                }
            }
        }

        return new Place(this, toBox, side, away);
    }

    private GeometrySheet along(Place place, float[] quadXY)
    {
        CubeRounding around = this.rounding.grown(Math.abs(place.away()) < LIFT ? LIFT : place.away());
        float[] xs = lines(place, around, Math.min(quadXY[0], quadXY[2]), Math.max(quadXY[0], quadXY[2]), true);
        float[] ys = lines(place, around, Math.min(quadXY[1], quadXY[5]), Math.max(quadXY[1], quadXY[5]), false);

        if (xs == null || ys == null)
        {
            return null;
        }

        Matrix4f back = new Matrix4f(place.toBox()).invert();
        Matrix4f normals = new Matrix4f(place.toBox()).transpose3x3();
        float[] points = new float[xs.length * ys.length * 3];
        float[] facing = new float[points.length];

        for (int i = 0; i < points.length / 3; i++)
        {
            Vector3f point = place.toBox().transformPosition(new Vector3f(xs[i % xs.length], ys[i / xs.length], 0F));
            Vector3f normal = new Vector3f();
            /* One that is not quite parallel to the side is not as far from it everywhere */
            float more = away(this.rounding, place.side(), point) - place.away();
            CubeRounding under = Math.abs(more) < 1F / SNAP ? around : around.grown(more);

            point.setComponent(place.side() % 3, place.side() < 3 ? low(under, place.side() % 3) : high(under, place.side() % 3));
            round(under, place.side(), point, normal);
            back.transformPosition(point);
            normals.transformDirection(normal).normalize();

            for (int axis = 0; axis < 3; axis++)
            {
                points[i * 3 + axis] = Math.round(point.get(axis) * SNAP) / SNAP;
                facing[i * 3 + axis] = normal.get(axis);
            }
        }

        /* The surface is told by the side the plane has its z on, which may be the one that looks into the box */
        Vector3f out = new Vector3f().setComponent(place.side() % 3, place.side() < 3 ? -1F : 1F);

        if (normals.transformDirection(out).z < 0F)
        {
            for (int i = 0; i < facing.length; i++)
            {
                facing[i] = -facing[i];
            }
        }

        GeometrySheet sheet = new GeometrySheet(xs, ys, points, facing);
        /* The faces of an image are cut from its bottom left to its top right */
        Vector3f cut = place.toBox().transformDirection(new Vector3f(quadXY[2] - quadXY[4], quadXY[3] - quadXY[5], 0F));
        int side = place.side();

        return cut.get((side + 1) % 3) * cut.get((side + 2) % 3) > 0F == this.rising[side] ? sheet : sheet.crossed();
    }

    /** Takes a point in front of a side to where the rounding has it: the ones past an edge go down the next side. */
    private static void round(CubeRounding rounding, int side, Vector3f point, Vector3f normal)
    {
        int axis = side % 3;
        int next = -1;
        float most = 0F;

        for (int i = 0; i < 3; i++)
        {
            float less = low(rounding, i) - point.get(i);
            float more = point.get(i) - high(rounding, i);
            int other = more > less ? i + 3 : i;

            if (i != axis && Math.max(less, more) > 0F && !rounding.isSharp(other))
            {
                next = Math.max(less, more) > most ? other : next;
                most = Math.max(most, Math.max(less, more));
                point.setComponent(i, more > less ? high(rounding, i) : low(rounding, i));
            }
        }

        if (next >= 0)
        {
            point.setComponent(axis, side < 3 ? Math.min(low(rounding, axis) + most, high(rounding, axis)) : Math.max(high(rounding, axis) - most, low(rounding, axis)));
        }

        rounding.round(point, next >= 0 ? next : side, normal);
    }

    /** @return where the image is cut along one of its edges: where the box is, so both have the same faces, or {@code null} for an image with nothing in it */
    private static float[] lines(Place place, CubeRounding around, float from, float to, boolean x)
    {
        if (!(to > from))
        {
            return null;
        }

        Vector3f way = place.toBox().transformDirection(new Vector3f(x ? 1F : 0F, x ? 0F : 1F, 0F));
        int axis = new Vector3f(way).absolute().maxComponent();
        TreeSet<Float> lines = new TreeSet<>();

        if (Math.abs(way.get(axis)) < way.length() * SAME)
        {
            for (int i = 1; i < PARTS; i++)
            {
                lines.add(from + (to - from) * i / PARTS);
            }
        }
        else
        {
            float start = place.toBox().m30() * (axis == 0 ? 1F : 0F) + place.toBox().m31() * (axis == 1 ? 1F : 0F) + place.toBox().m32() * (axis == 2 ? 1F : 0F);

            for (float cut : around.cuts(axis))
            {
                lines.add((cut - start) / way.get(axis));
            }

            int front = place.side() % 3;

            for (float cut : around.cuts(front))
            {
                float past = place.side() < 3 ? cut - low(around, front) : high(around, front) - cut;

                lines.add((low(around, axis) - past - start) / way.get(axis));
                lines.add((high(around, axis) + past - start) / way.get(axis));
            }
        }

        List<Float> kept = new ArrayList<>();
        float same = (to - from) / 4096F;

        kept.add(from);

        for (float line : lines)
        {
            if (line - kept.get(kept.size() - 1) > same && to - line > same)
            {
                kept.add(line);
            }
        }

        kept.add(to);

        float[] array = new float[kept.size()];

        for (int i = 0; i < array.length; i++)
        {
            array[i] = kept.get(i);
        }

        return array;
    }
}
