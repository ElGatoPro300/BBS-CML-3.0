package mchorse.bbs_mod.cubic.ik;

import mchorse.bbs_mod.forms.path.PathCurve;
import mchorse.bbs_mod.forms.path.PathCurveKind;
import mchorse.bbs_mod.forms.path.PathPoint;
import mchorse.bbs_mod.forms.path.PathPoints;

import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/** Makes the curve of a chain of bones as it is now, with as few points as it can: laid over it, the chain does not move. Pure Java. */
public final class CurveFit
{
    /** How many bones there are between two points when the chain is straight. */
    private static final int STEP = 3;
    /** How far a joint can end from where it was, as a part of the length of the chain. */
    private static final float ERROR = 0.005F;

    private CurveFit()
    {}

    /**
     * @param joints where the bones start, and where the last one ends; at least two
     * @param detail how many samples each piece of the curve has
     */
    public static PathPoints create(List<Vector3f> joints, int detail)
    {
        int last = joints.size() - 1;
        float[] lengths = new float[last];
        float length = 0F;
        TreeSet<Integer> picked = new TreeSet<>(List.of(0, last));

        for (int i = 0; i < last; i++)
        {
            lengths[i] = joints.get(i).distance(joints.get(i + 1));
            length += lengths[i];

            if (i > 0 && i % STEP == 0 && last - i >= STEP - 1)
            {
                picked.add(i);
            }
        }

        while (true)
        {
            PathPoints points = new PathPoints();

            picked.forEach((index) -> points.add(new PathPoint(joints.get(index).x, joints.get(index).y, joints.get(index).z)));

            int worst = getWorst(joints, lengths, points, detail, picked, length * ERROR);

            if (worst < 0 || points.size() >= PathPoints.MAX)
            {
                return points;
            }

            picked.add(worst);
        }
    }

    /** @return the joint that is the furthest from where the chain leaves it, among the ones without a point, or -1 when it stays as it was */
    private static int getWorst(List<Vector3f> joints, float[] lengths, PathPoints points, int detail, TreeSet<Integer> picked, float allowed)
    {
        CurveChainSolver solver = CurveChainSolver.along(getSamples(PathCurve.create(points, false, PathCurveKind.THROUGH, detail, false)));

        if (!solver.hasCurve())
        {
            return -1;
        }

        List<Vector3f> places = solver.solve(lengths);
        boolean moved = false;
        float most = -1F;
        int worst = -1;

        for (int i = 0; i < joints.size(); i++)
        {
            float distance = places.get(i).distance(joints.get(i));

            moved |= distance > allowed;

            if (distance > most && !picked.contains(i))
            {
                most = distance;
                worst = i;
            }
        }

        return moved ? worst : -1;
    }

    /** A curve as straight pieces. */
    public static List<Vector3f> getSamples(PathCurve curve)
    {
        List<Vector3f> samples = new ArrayList<>(curve.getSize());

        for (int i = 0; i < curve.getSize(); i++)
        {
            samples.add(curve.getPoint(i));
        }

        return samples;
    }
}
