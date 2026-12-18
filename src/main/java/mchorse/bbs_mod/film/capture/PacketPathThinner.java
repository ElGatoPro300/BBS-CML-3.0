package mchorse.bbs_mod.film.capture;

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
