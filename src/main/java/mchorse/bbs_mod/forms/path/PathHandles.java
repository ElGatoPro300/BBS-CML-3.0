package mchorse.bbs_mod.forms.path;

import org.joml.Vector3f;

/**
 * The handles of the points of a Bezier path: where the curve goes to from a point, and where it comes from to it. They are measured from the point, in the
 * axes of the path. All of it is pure maths, and what changes something changes only the points it is given.
 */
public final class PathHandles
{
    /** Which one of the two handles of a point. */
    public enum Side
    {
        BEFORE,
        AFTER;

        public Side getOther()
        {
            return this == BEFORE ? AFTER : BEFORE;
        }
    }

    private static final float EPS = 1.0e-5F;

    private PathHandles()
    {}

    /** Whether the curve has something at a side of a point: the ends of an open path have one handle. */
    public static boolean exists(int size, int index, boolean closed, Side side)
    {
        return closed || (side == Side.BEFORE ? index > 0 : index < size - 1);
    }

    private static PathPoint getNeighbour(PathPoints points, int index, boolean closed, Side side)
    {
        int size = points.size();

        return exists(size, index, closed, side) ? points.get(Math.floorMod(index + (side == Side.BEFORE ? -1 : 1), size)) : null;
    }

    /** Where a handle is, from its point. */
    public static Vector3f get(PathPoints points, int index, boolean closed, Side side)
    {
        PathPoint point = points.get(index);

        return switch (point.handles)
        {
            case AUTOMATIC -> getAutomatic(points, index, closed, side);
            case VECTOR -> getVector(points, index, closed, side);
            case ALIGNED -> getAligned(point, side);
            default -> new Vector3f(point.getHandle(side));
        };
    }

    /** The one that gives the same curve as {@link PathSpline}: its pieces are also Bezier curves. */
    private static Vector3f getAutomatic(PathPoints points, int index, boolean closed, Side side)
    {
        Vector3f place = points.get(index).getPlace();
        Vector3f near = getPlace(getNeighbour(points, index, closed, side), place);
        Vector3f far = getPlace(getNeighbour(points, index, closed, side.getOther()), place);

        if (near == null)
        {
            /* Past the end it goes straight on, and between two points that are together there is nothing */
            return far == null || exists(points.size(), index, closed, side) ? new Vector3f() : getAutomatic(points, index, closed, side.getOther()).negate();
        }

        Vector3f way = new Vector3f(near).sub(place);

        if (far == null)
        {
            return way.div(3F);
        }

        float a = (float) Math.sqrt(far.distance(place));
        float b = (float) Math.sqrt(near.distance(place));

        /* From the point, it loses what goes with its own place */
        return way.mul(a * a).fma(-b * b, new Vector3f(far).sub(place)).div(3F * a * (a + b));
    }

    /** The place of a neighbour, or {@code null} when it is together with the point and says nothing. */
    private static Vector3f getPlace(PathPoint neighbour, Vector3f place)
    {
        return neighbour == null || neighbour.getPlace().distance(place) <= EPS ? null : neighbour.getPlace();
    }

    private static Vector3f getVector(PathPoints points, int index, boolean closed, Side side)
    {
        Vector3f place = points.get(index).getPlace();
        PathPoint near = getNeighbour(points, index, closed, side);

        if (near != null)
        {
            return new Vector3f(near.getPlace()).sub(place).div(3F);
        }

        PathPoint far = getNeighbour(points, index, closed, side.getOther());

        return far == null ? new Vector3f() : new Vector3f(place).sub(far.getPlace()).div(3F);
    }

    /** The two are always on one line, also when what says them does not have them so. */
    private static Vector3f getAligned(PathPoint point, Side side)
    {
        Vector3f own = new Vector3f(point.getHandle(side));
        float length = own.length();

        if (length <= EPS)
        {
            return own;
        }

        Vector3f way = own.div(length, new Vector3f());
        Vector3f other = point.getHandle(side.getOther());

        if (other.length() > EPS)
        {
            way.fma(-1F / other.length(), other);

            /* Both to the same side: each one is as good, and the line of the one after is taken */
            if (way.length() <= EPS)
            {
                way.set(point.getHandle(Side.AFTER)).normalize().mul(side == Side.AFTER ? 1F : -1F);
            }
        }

        return way.normalize(length);
    }

    /** Moves a handle by hand. One that came from the points next to it is not worked out any more. */
    public static void move(PathPoints points, int index, boolean closed, Side side, Vector3f place)
    {
        PathPoint point = points.get(index);
        Vector3f other = get(points, index, closed, side.getOther());

        point.handles = point.handles.toMoved();

        if (point.handles == HandleKind.ALIGNED && place.length() > EPS)
        {
            other = new Vector3f(place).normalize(-other.length());
        }

        point.getHandle(side).set(place);
        point.getHandle(side.getOther()).set(other);
    }

    /** Pulls both handles of a point out of it, one to each side. */
    public static void pull(PathPoint point, Side side, Vector3f place)
    {
        point.handles = HandleKind.ALIGNED;
        point.getHandle(side).set(place);
        point.getHandle(side.getOther()).set(place).negate();
    }

    /** Gives a point another kind of handles. They stay where they are, when the kind lets them. */
    public static void change(PathPoints points, int index, boolean closed, HandleKind kind)
    {
        PathPoint point = points.get(index);
        Vector3f before = get(points, index, closed, Side.BEFORE);
        Vector3f after = get(points, index, closed, Side.AFTER);

        point.clearHandles();
        point.handles = kind;

        if (!kind.isDerived())
        {
            point.getHandle(Side.BEFORE).set(before);
            point.getHandle(Side.AFTER).set(after);
            before = get(points, index, closed, Side.BEFORE);
            after = get(points, index, closed, Side.AFTER);
            point.getHandle(Side.BEFORE).set(before);
            point.getHandle(Side.AFTER).set(after);
        }
    }

    /**
     * Gets the points ready for a Bezier curve that is as the one they had. Handles that somebody gave are not touched, as the path had them before.
     *
     * @param from the curve they had
     */
    public static void keepShape(PathPoints points, PathCurveKind from)
    {
        if (from != PathCurveKind.THROUGH && from != PathCurveKind.STRAIGHT || points.getList().stream().anyMatch((point) -> !point.handles.isDerived()))
        {
            return;
        }

        points.getList().forEach((point) -> point.handles = from == PathCurveKind.STRAIGHT ? HandleKind.VECTOR : HandleKind.AUTOMATIC);
    }

    /**
     * Cuts a piece of the curve in two, which stays as it is: the handles at its ends get shorter.
     *
     * @param index the point the piece starts at
     * @param x     where it is cut, from 0 to 1
     * @return the point that goes there, which is not put among the others
     */
    public static PathPoint split(PathPoints points, int index, float x, boolean closed)
    {
        int next = (index + 1) % points.size();
        PathPoint from = points.get(index);
        PathPoint to = points.get(next);
        PathPoint point = new PathPoint();

        point.setTurn(from.getTurn() + (to.getTurn() - from.getTurn()) * x);
        point.setSize(from.getSize() + (to.getSize() - from.getSize()) * x);

        if (isStraight(from, to))
        {
            point.handles = HandleKind.VECTOR;
            from.getPlace().lerp(to.getPlace(), x, point.getPlace());

            return point;
        }

        Vector3f a = new Vector3f(from.getPlace()).add(get(points, index, closed, Side.AFTER));
        Vector3f b = new Vector3f(to.getPlace()).add(get(points, next, closed, Side.BEFORE));
        Vector3f middle = a.lerp(b, x, new Vector3f());

        from.getPlace().lerp(a, x, a);
        b.lerp(to.getPlace(), x);

        Vector3f before = a.lerp(middle, x, new Vector3f());
        Vector3f after = middle.lerp(b, x, new Vector3f());

        before.lerp(after, x, point.getPlace());
        point.handles = HandleKind.ALIGNED;
        before.sub(point.getPlace(), point.getHandle(Side.BEFORE));
        after.sub(point.getPlace(), point.getHandle(Side.AFTER));
        give(points, index, closed, Side.AFTER, a.sub(from.getPlace()));
        give(points, next, closed, Side.BEFORE, b.sub(to.getPlace()));

        return point;
    }

    /** Gives a point one handle, and leaves the other one where it is. */
    private static void give(PathPoints points, int index, boolean closed, Side side, Vector3f place)
    {
        PathPoint point = points.get(index);
        Vector3f other = get(points, index, closed, side.getOther());

        point.handles = point.handles.toMoved();
        point.getHandle(side).set(place);
        point.getHandle(side.getOther()).set(other);
    }

    private static boolean isStraight(PathPoint from, PathPoint to)
    {
        return from.handles == HandleKind.VECTOR && to.handles == HandleKind.VECTOR;
    }

    /** @param detail how many samples each piece has; the points are among them */
    static float[][] sample(PathPoints points, boolean closed, int detail)
    {
        float[][] control = points.toControl();
        int count = control.length;
        int pieces = closed ? count : count - 1;
        float[][] samples = new float[pieces * detail + 1][];

        for (int i = 0; i < pieces; i++)
        {
            int next = (i + 1) % count;
            float[] before = closed || i > 0 ? control[(i + count - 1) % count] : null;
            float[] after = closed || i + 2 < count ? control[(i + 2) % count] : null;
            boolean straight = isStraight(points.get(i), points.get(next));
            Vector3f a = points.get(i).getPlace();
            Vector3f d = points.get(next).getPlace();
            Vector3f b = get(points, i, closed, Side.AFTER).add(a);
            Vector3f c = get(points, next, closed, Side.BEFORE).add(d);

            for (int j = 0; j < detail; j++)
            {
                float x = j / (float) detail;
                float y = 1F - x;
                /* The handles say nothing of the turn and the size, which go as in the curve through the points */
                float[] sample = j == 0 ? control[i].clone() : straight ? PathSpline.sample(null, control[i], control[next], null, x) : PathSpline.sample(before, control[i], control[next], after, x);

                if (j > 0)
                {
                    Vector3f place = new Vector3f(a).mul(y * y * y).fma(3F * y * y * x, b).fma(3F * y * x * x, c).fma(x * x * x, d);

                    sample[0] = place.x;
                    sample[1] = place.y;
                    sample[2] = place.z;
                }

                samples[i * detail + j] = sample;
            }
        }

        samples[samples.length - 1] = control[closed ? 0 : count - 1].clone();

        return samples;
    }
}
