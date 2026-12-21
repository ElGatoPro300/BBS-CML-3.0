package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.utils.interps.Lerps;

import java.util.ArrayList;
import java.util.List;

/**
 * Thins the path of a moving source: the places a looped packet came at, one every {@code interval} ticks, become the fewest keys
 * that put a place back within a tolerance when the engine goes between them in a straight line, as it does between keys. The first and
 * the last place are always kept. Pure Java.
 */
public final class PacketPathThinner
{
    /** How far, in blocks, a place may be from the line between its keys and still be left out. */
    public static final double TOLERANCE = 0.03D;

    private PacketPathThinner()
    {}

    /**
     * One key of the path.
     *
     * @param tick the tick of the packet the place is from
     */
    public record Key(int tick, double x, double y, double z)
    {}

    /**
     * The same path with the keys of a smooth interpolation (a Catmull-Rom, as the film's Hermite is). The keys start as far apart as they
     * can be at an even distance, which is what a curve of one curvature (a circle, a helix, a bend) needs, and keys are added where a
     * place is not put back within the tolerance (the ends of the path need them, as the engine has no neighbour there), measured with
     * the engine's own formula. The fewest keys of the distances that were tried are kept.
     *
     * @param limit the most keys that are worth it: the keys of the straight-line thinning; a path that needs as many is not smooth
     * @return the keys, or {@code null} when they would not be fewer than {@code limit}
     */
    public static List<Key> thinSmooth(List<double[]> places, int start, int interval, double tolerance, int limit)
    {
        int count = places.size();

        if (count < 4 || limit <= 3)
        {
            return null;
        }

        List<Integer> best = null;
        int last = -1;

        /* The number of even keys grows by a fifth each time, so the distances tried are few */
        for (double wanted = 3D; wanted < limit; wanted = Math.max(wanted + 1D, wanted * 1.2D))
        {
            int step = (int) Math.max(1D, Math.ceil((count - 1) / (wanted - 1D)));

            if (step == last)
            {
                continue;
            }

            last = step;

            List<Integer> keys = refine(places, step, tolerance, best == null ? limit : best.size());

            if (keys != null)
            {
                best = keys;
            }
        }

        if (best == null)
        {
            return null;
        }

        List<Key> result = new ArrayList<>();

        for (int index : best)
        {
            double[] p = places.get(index);

            result.add(new Key(start + index * interval, p[0], p[1], p[2]));
        }

        return result;
    }

    /**
     * Keys at every {@code step}-th place and the last, with a key added at the worst place until every place is within the tolerance.
     *
     * @return the positions of the keys, or {@code null} when they reach {@code limit}
     */
    private static List<Integer> refine(List<double[]> places, int step, double tolerance, int limit)
    {
        int count = places.size();
        List<Integer> keys = new ArrayList<>();

        for (int index = 0; index < count; index += step)
        {
            keys.add(index);
        }

        if (keys.get(keys.size() - 1) != count - 1)
        {
            keys.add(count - 1);
        }

        while (keys.size() < limit)
        {
            double worst = 0D;
            int at = -1;

            for (int k = 0; k + 1 < keys.size(); k++)
            {
                int a = keys.get(k);
                int b = keys.get(k + 1);
                double[] pa = places.get(a);
                double[] pb = places.get(b);
                double[] before = places.get(k > 0 ? keys.get(k - 1) : a);
                double[] after = places.get(k + 2 < keys.size() ? keys.get(k + 2) : b);

                for (int i = a + 1; i < b; i++)
                {
                    double x = (double) (i - a) / (b - a);
                    double[] p = places.get(i);
                    double dx = p[0] - Lerps.cubicHermite(before[0], pa[0], pb[0], after[0], x);
                    double dy = p[1] - Lerps.cubicHermite(before[1], pa[1], pb[1], after[1], x);
                    double dz = p[2] - Lerps.cubicHermite(before[2], pa[2], pb[2], after[2], x);
                    double distance = dx * dx + dy * dy + dz * dz;

                    if (distance > worst)
                    {
                        worst = distance;
                        at = i;
                    }
                }
            }

            if (at < 0 || worst <= tolerance * tolerance)
            {
                return keys;
            }

            keys.add(at);
            keys.sort(Integer::compare);
        }

        return null;
    }

    /**
     * @param places   the place of each packet, in order
     * @param start    the tick of the first
     * @param interval the ticks between two
     */
    public static List<Key> thin(List<double[]> places, int start, int interval, double tolerance)
    {
        int count = places.size();
        boolean[] keep = new boolean[count];
        List<int[]> stack = new ArrayList<>();

        if (count == 0)
        {
            return new ArrayList<>();
        }

        keep[0] = true;
        keep[count - 1] = true;

        if (count > 2)
        {
            stack.add(new int[] {0, count - 1});
        }

        /* Ramer-Douglas-Peucker over the time: the distance of a place to where the line of its two ends puts it at its own tick */
        while (!stack.isEmpty())
        {
            int[] span = stack.remove(stack.size() - 1);
            double[] a = places.get(span[0]);
            double[] b = places.get(span[1]);
            double worst = 0D;
            int at = -1;

            for (int i = span[0] + 1; i < span[1]; i++)
            {
                double t = (double) (i - span[0]) / (span[1] - span[0]);
                double[] p = places.get(i);
                double dx = p[0] - (a[0] + (b[0] - a[0]) * t);
                double dy = p[1] - (a[1] + (b[1] - a[1]) * t);
                double dz = p[2] - (a[2] + (b[2] - a[2]) * t);
                double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);

                if (distance > worst)
                {
                    worst = distance;
                    at = i;
                }
            }

            if (at >= 0 && worst > tolerance)
            {
                keep[at] = true;
                stack.add(new int[] {span[0], at});
                stack.add(new int[] {at, span[1]});
            }
        }

        List<Key> keys = new ArrayList<>();

        for (int i = 0; i < count; i++)
        {
            if (keep[i])
            {
                double[] p = places.get(i);

                keys.add(new Key(start + i * interval, p[0], p[1], p[2]));
            }
        }

        return keys;
    }
}
