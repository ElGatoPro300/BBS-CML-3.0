package mchorse.bbs_mod.forms.forms.utils;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure domain Catmull-Rom spline subdivision for smoothing ribbon trail samples
 * without engine dependencies.
 */
public final class TrailSpline
{
    public record RibbonPoint(
        double topX,
        double topY,
        double topZ,
        double botX,
        double botY,
        double botZ,
        float tick,
        boolean stop
    )
    {}

    public static List<RibbonPoint> buildPoints(List<RibbonPoint> raw, int subdivisions)
    {
        if (subdivisions <= 0 || raw.size() < 2)
        {
            return raw;
        }

        int steps = Math.max(1, Math.min(8, subdivisions)) + 1;
        List<RibbonPoint> out = new ArrayList<>(raw.size() * steps);
        int runStart = 0;

        while (runStart < raw.size())
        {
            RibbonPoint first = raw.get(runStart);

            if (first.stop())
            {
                out.add(first);
                runStart += 1;

                continue;
            }

            int runEnd = runStart;

            while (runEnd < raw.size() && !raw.get(runEnd).stop())
            {
                runEnd += 1;
            }

            subdivideRun(raw, runStart, runEnd, steps, out);
            runStart = runEnd;
        }

        return out;
    }

    private static void subdivideRun(List<RibbonPoint> raw, int start, int end, int steps, List<RibbonPoint> out)
    {
        int count = end - start;

        if (count == 1)
        {
            out.add(raw.get(start));

            return;
        }

        for (int i = 0; i < count - 1; i++)
        {
            RibbonPoint p0 = raw.get(start + Math.max(0, i - 1));
            RibbonPoint p1 = raw.get(start + i);
            RibbonPoint p2 = raw.get(start + i + 1);
            RibbonPoint p3 = raw.get(start + Math.min(count - 1, i + 2));

            int maxStep = (i == count - 2) ? steps : steps - 1;

            for (int s = 0; s <= maxStep; s++)
            {
                double t = (double) s / (double) steps;

                if (s == 0)
                {
                    out.add(p1);
                }
                else if (s == steps)
                {
                    out.add(p2);
                }
                else
                {
                    out.add(new RibbonPoint(
                        catmullRom(p0.topX(), p1.topX(), p2.topX(), p3.topX(), t),
                        catmullRom(p0.topY(), p1.topY(), p2.topY(), p3.topY(), t),
                        catmullRom(p0.topZ(), p1.topZ(), p2.topZ(), p3.topZ(), t),
                        catmullRom(p0.botX(), p1.botX(), p2.botX(), p3.botX(), t),
                        catmullRom(p0.botY(), p1.botY(), p2.botY(), p3.botY(), t),
                        catmullRom(p0.botZ(), p1.botZ(), p2.botZ(), p3.botZ(), t),
                        (float) (p1.tick() + (p2.tick() - p1.tick()) * t),
                        false
                    ));
                }
            }
        }
    }

    private static double catmullRom(double p0, double p1, double p2, double p3, double t)
    {
        double t2 = t * t;
        double t3 = t2 * t;

        return 0.5D * (
            (2D * p1)
            + (-p0 + p2) * t
            + (2D * p0 - 5D * p1 + 4D * p2 - p3) * t2
            + (-p0 + 3D * p1 - 3D * p2 + p3) * t3
        );
    }

    private TrailSpline()
    {}
}
