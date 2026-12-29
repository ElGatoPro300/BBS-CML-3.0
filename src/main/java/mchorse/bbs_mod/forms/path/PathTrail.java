package mchorse.bbs_mod.forms.path;

import org.joml.Vector3d;
import org.joml.Vector3f;

import java.util.List;

/** Makes the points of a path from the places something went through. */
public final class PathTrail
{
    /** How far, in blocks, the path can be from where it really went. */
    private static final double TOLERANCE = 0.05D;

    private PathTrail()
    {}

    /** @return the points, measured from the first place, or null when it did not move */
    public static PathPoints create(List<Vector3d> places)
    {
        double tolerance = TOLERANCE;

        while (true)
        {
            PathPoints points = create(places, tolerance);

            if (points == null || points.size() < PathPoints.MAX)
            {
                return points;
            }

            tolerance *= 2D;
        }
    }

    private static PathPoints create(List<Vector3d> places, double tolerance)
    {
        boolean[] kept = new boolean[places.size()];

        if (kept.length < PathPoints.MIN)
        {
            return null;
        }

        kept[0] = true;
        kept[kept.length - 1] = true;
        keep(places, kept, 0, kept.length - 1, tolerance);

        PathPoints points = new PathPoints();
        Vector3d origin = places.get(0);
        Vector3f last = null;

        for (int i = 0; i < kept.length; i++)
        {
            if (!kept[i])
            {
                continue;
            }

            Vector3f place = new Vector3d(places.get(i)).sub(origin).get(new Vector3f());

            if (last == null || last.distance(place) > 0.001F)
            {
                points.add(new PathPoint(place.x, place.y, place.z));
                last = place;
            }
        }

        return points.size() < PathPoints.MIN ? null : points;
    }

    /** Keeps the place that is the furthest from the line between two others, and looks at both sides of it again. */
    private static void keep(List<Vector3d> places, boolean[] kept, int from, int to, double tolerance)
    {
        int furthest = -1;
        double most = tolerance;

        for (int i = from + 1; i < to; i++)
        {
            double distance = getDistance(places.get(i), places.get(from), places.get(to));

            if (distance > most)
            {
                most = distance;
                furthest = i;
            }
        }

        if (furthest >= 0)
        {
            kept[furthest] = true;
            keep(places, kept, from, furthest, tolerance);
            keep(places, kept, furthest, to, tolerance);
        }
    }

    private static double getDistance(Vector3d place, Vector3d from, Vector3d to)
    {
        Vector3d way = new Vector3d(to).sub(from);
        double length = way.lengthSquared();
        double along = length == 0D ? 0D : Math.max(0D, Math.min(1D, new Vector3d(place).sub(from).dot(way) / length));

        return way.mul(along).add(from).distance(place);
    }
}
