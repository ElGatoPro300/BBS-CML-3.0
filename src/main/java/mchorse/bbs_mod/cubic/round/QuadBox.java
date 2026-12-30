package mchorse.bbs_mod.cubic.round;

import org.joml.Matrix3f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * A box somebody drew face by face, wherever it is and however it is turned. It is found by its faces, and gives the rounded ones to draw instead. A side without a face stays sharp: there the
 * box goes on in another one (two blocks together), and next to it there would be a hole. Zero-UI.
 */
public final class QuadBox
{
    /** Two points closer than this part of the shortest edge are the same one. */
    private static final float SAME = 1.0E-3F;
    /** The cosine from which a way goes against a normal. */
    private static final float AGAINST = -0.5F;

    /** @param weights how much of each corner of the face it was on it has */
    @FunctionalInterface
    public interface Sink
    {
        /** Four in a row are a face, going around as the one it was on. */
        void corner(Vector3f position, Vector3f normal, float[] weights);
    }

    /**
     * A face that is a whole side of the box.
     *
     * @param corners the corner of the box each one of its corners is, a bit for each edge
     */
    private record Side(int quad, int side, int[] corners)
    {}

    private final Vector3f origin;
    private final Vector3f[] edges;
    private final List<Side> sides = new ArrayList<>();
    private final boolean[] sharp = {true, true, true, true, true, true};
    /** Where each side faces, as whoever drew it said. */
    private final Vector3f[] normals = new Vector3f[6];

    /**
     * Finds the boxes among some faces.
     *
     * @param corners four of each face, one face after the other
     * @param normals the ones of the corners; zero for none
     * @param window  how many faces after the first one of a box the others can be
     * @return the box each face is a side of, or {@code null}
     */
    public static QuadBox[] find(List<Vector3f> corners, List<Vector3f> normals, int window)
    {
        int quads = corners.size() / 4;
        QuadBox[] boxes = new QuadBox[quads];

        for (int i = 0; i < quads; i++)
        {
            int end = Math.min(quads, i + window);

            if (boxes[i] != null || !isFace(corners, i))
            {
                continue;
            }

            Vector3f normal = normalOf(corners, normals, i);

            for (int j = i + 1; j < end && boxes[i] == null; j++)
            {
                QuadBox box = boxes[j] != null || !isFace(corners, j) ? null : of(corners, normal, i, normalOf(corners, normals, j), j);

                if (box == null)
                {
                    continue;
                }

                for (int quad = i; quad < end; quad++)
                {
                    if (boxes[quad] == null && box.take(corners, normals, quad))
                    {
                        boxes[quad] = box;
                    }
                }
            }
        }

        return boxes;
    }

    /** Whether it has two edges that go to different places, and the other two are like them. */
    private static boolean isFace(List<Vector3f> corners, int quad)
    {
        Vector3f a = corners.get(quad * 4);
        Vector3f b = corners.get(quad * 4 + 1);
        Vector3f c = corners.get(quad * 4 + 2);
        Vector3f d = corners.get(quad * 4 + 3);
        float shortest = Math.min(a.distance(b), a.distance(d));

        return shortest > 0F && new Vector3f(b).add(d).sub(a).distance(c) < shortest * SAME;
    }

    private static Vector3f normalOf(List<Vector3f> corners, List<Vector3f> normals, int quad)
    {
        Vector3f normal = new Vector3f(normals.get(quad * 4));

        if (!(normal.lengthSquared() > 0F))
        {
            Vector3f a = corners.get(quad * 4);

            normal.set(corners.get(quad * 4 + 1)).sub(a).cross(new Vector3f(corners.get(quad * 4 + 3)).sub(a));
        }

        return normal.normalize();
    }

    /** @return the box two faces are of: they share an edge, and each one is behind the other */
    private static QuadBox of(List<Vector3f> corners, Vector3f firstNormal, int first, Vector3f secondNormal, int second)
    {
        for (int i = 0; i < 4; i++)
        {
            Vector3f from = corners.get(first * 4 + i);
            Vector3f to = corners.get(first * 4 + (i + 1) % 4);
            Vector3f across = new Vector3f(corners.get(first * 4 + (i + 3) % 4)).sub(from);
            float same = SAME * Math.min(from.distance(to), across.length());

            for (int j = 0; j < 4; j++)
            {
                boolean along = corners.get(second * 4 + j).distance(from) < same && corners.get(second * 4 + (j + 1) % 4).distance(to) < same;
                boolean back = corners.get(second * 4 + j).distance(to) < same && corners.get(second * 4 + (j + 1) % 4).distance(from) < same;

                if (!along && !back)
                {
                    continue;
                }

                Vector3f depth = new Vector3f(corners.get(second * 4 + (along ? j + 3 : j + 2) % 4)).sub(from);

                return isAgainst(depth, firstNormal) && isAgainst(across, secondNormal) ? new QuadBox(from, new Vector3f(to).sub(from), across, depth) : null;
            }
        }

        return null;
    }

    private static boolean isAgainst(Vector3f way, Vector3f normal)
    {
        return way.dot(normal) < AGAINST * way.length();
    }

    private QuadBox(Vector3f origin, Vector3f... edges)
    {
        this.origin = new Vector3f(origin);
        this.edges = edges;
    }

    /** Takes a face if it is a whole side. */
    private boolean take(List<Vector3f> corners, List<Vector3f> normals, int quad)
    {
        float same = SAME * Math.min(this.edges[0].length(), Math.min(this.edges[1].length(), this.edges[2].length()));
        int[] found = new int[4];
        int all = 7;
        int any = 0;

        for (int i = 0; i < 4; i++)
        {
            found[i] = this.cornerOf(corners.get(quad * 4 + i), same);

            if (found[i] < 0)
            {
                return false;
            }

            all &= found[i];
            any |= found[i];
        }

        /* On a side one of the bits is the same in the four corners, and the opposite ones are different in the other two */
        int still = all | ~any & 7;

        if (Integer.bitCount(still) != 1 || (found[0] ^ found[2]) != (7 & ~still) || (found[1] ^ found[3]) != (7 & ~still) || found[0] == found[1] || found[0] == found[3])
        {
            return false;
        }

        int axis = Integer.numberOfTrailingZeros(still);
        int side = all == 0 ? axis : axis + 3;

        this.sides.add(new Side(quad, side, found));
        this.sharp[side] = false;

        if (this.normals[side] == null)
        {
            this.normals[side] = normalOf(corners, normals, quad);
        }

        return true;
    }

    private int cornerOf(Vector3f point, float same)
    {
        Vector3f corner = new Vector3f();

        for (int bits = 0; bits < 8; bits++)
        {
            if (this.corner(bits, corner).distance(point) < same)
            {
                return bits;
            }
        }

        return -1;
    }

    /** @param bits a bit for each edge: whether it is at the end of it */
    public Vector3f corner(int bits, Vector3f to)
    {
        to.set(this.origin);

        for (int axis = 0; axis < 3; axis++)
        {
            if ((bits & 1 << axis) != 0)
            {
                to.add(this.edges[axis]);
            }
        }

        return to;
    }

    /** Whether nobody drew that side: the three of the start of each edge, then the ones of the end. */
    public boolean isOpen(int side)
    {
        return this.sharp[side];
    }

    /** @return as much of a radius as there is room for, in the units it was drawn in */
    public float room(float radius)
    {
        return CubeRounding.room(new Vector3f(this.edges[0].length(), this.edges[1].length(), this.edges[2].length()), radius, this.sharp);
    }

    /** @return where a side faces */
    public Vector3f normal(int side)
    {
        if (this.normals[side] == null)
        {
            Vector3f opposite = this.normals[(side + 3) % 6];

            this.normals[side] = opposite != null ? new Vector3f(opposite).negate() : new Vector3f(this.edges[side % 3]).normalize(side < 3 ? -1F : 1F);
        }

        return this.normals[side];
    }

    /**
     * @param quad     a face that was found to be of the box
     * @param normal   the one it is drawn with
     * @param toUnits  from where the box is drawn to the units of the radius
     * @param radius   how far from the edge it starts
     * @param segments how many faces there are from each side of an edge to its middle
     * @return whether it was rounded: the ones with nothing to round are left to whoever has them
     */
    public boolean round(int quad, Vector3f normal, Matrix3f toUnits, float radius, int segments, Sink sink)
    {
        Side side = this.sides.stream().filter((each) -> each.quad() == quad).findFirst().orElseThrow();
        Vector3f size = new Vector3f();

        for (int axis = 0; axis < 3; axis++)
        {
            size.setComponent(axis, RoundedSides.snap(toUnits.transform(this.edges[axis], new Vector3f()).length()));
        }

        List<CubeRounding.Point[]> faces = RoundedSides.of(size, radius, segments, this.sharp, side.side(), side.corners()[0], side.corners()[1], side.corners()[3]);
        /* One that is seen from inside */
        float facing = normal.dot(this.normal(side.side())) < 0F ? -1F : 1F;
        Vector3f position = new Vector3f();
        Vector3f turned = new Vector3f();
        float[] weights = new float[4];

        for (CubeRounding.Point[] face : faces)
        {
            for (CubeRounding.Point point : face)
            {
                position.set(this.origin);
                turned.zero();

                for (int axis = 0; axis < 3; axis++)
                {
                    float out = point.normal().get(axis);

                    position.fma(point.position().get(axis) / size.get(axis), this.edges[axis]);

                    if (out != 0F)
                    {
                        turned.fma(Math.abs(out) * facing, this.normal(out < 0F ? axis : axis + 3));
                    }
                }

                weights[0] = (1F - point.along()) * (1F - point.across());
                weights[1] = point.along() * (1F - point.across());
                weights[2] = point.along() * point.across();
                weights[3] = (1F - point.along()) * point.across();
                sink.corner(position, turned.normalize(), weights);
            }
        }

        return !faces.isEmpty();
    }
}
