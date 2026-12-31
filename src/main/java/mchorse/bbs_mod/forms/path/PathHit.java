package mchorse.bbs_mod.forms.path;

import org.joml.Vector2f;
import org.joml.Vector3f;

import java.util.List;

/**
 * What of a path is under the pointer: one of its points, or a place of its curve.
 *
 * @param point the index of the point, or -1 for the curve
 * @param mark  where it is among the points: 1.5 is halfway from the second one to the third one
 */
public record PathHit(int point, float mark, Vector3f place)
{
    /** How near, in pixels, the pointer has to be. */
    private static final float POINT = 7F;
    private static final float CURVE = 6F;

    /** @return null when there is nothing; a point wins over the curve that goes through it */
    public static PathHit find(PathView view, List<PathPoint> points, PathCurve curve, float x, float y)
    {
        PathHit hit = findPoint(view, points, x, y);

        return hit == null ? findCurve(view, curve, x, y) : hit;
    }

    private static PathHit findPoint(PathView view, List<PathPoint> points, float x, float y)
    {
        PathHit hit = null;
        float best = POINT;

        for (int i = 0; i < points.size(); i++)
        {
            Vector2f seen = view.project(points.get(i).getPlace());

            if (seen != null && seen.distance(x, y) <= best)
            {
                best = seen.distance(x, y);
                hit = new PathHit(i, i, new Vector3f(points.get(i).getPlace()));
            }
        }

        return hit;
    }

    private static PathHit findCurve(PathView view, PathCurve curve, float x, float y)
    {
        PathHit hit = null;
        float best = CURVE;

        for (int i = 0; i < curve.getSize() - 1; i++)
        {
            Vector3f from = curve.getPoint(i);
            Vector3f to = curve.getPoint(i + 1);
            Vector2f a = view.project(from);
            Vector2f b = view.project(to);

            if (a == null || b == null)
            {
                continue;
            }

            Vector2f way = new Vector2f(b).sub(a);
            float along = way.lengthSquared() == 0F ? 0F : Math.max(0F, Math.min(1F, new Vector2f(x, y).sub(a).dot(way) / way.lengthSquared()));
            float distance = way.mul(along).add(a).distance(x, y);

            if (distance <= best)
            {
                /* Half of it on the screen is not half of it when one end is farther */
                float near = view.getDepth(from);
                float amount = along * near / (view.getDepth(to) + along * (near - view.getDepth(to)));

                best = distance;
                hit = new PathHit(-1, curve.getMark(i) + (curve.getMark(i + 1) - curve.getMark(i)) * amount, from.lerp(to, amount));
            }
        }

        return hit;
    }

    public boolean isPoint()
    {
        return this.point >= 0;
    }
}
