package mchorse.bbs_mod.cubic.ik.solver;

import org.joml.Vector3f;

/**
 * Damped-least-squares IK over channel angles for an {@link IKTree}.
 */
public final class IKTreeSolver
{
    private static final float EPS = 1.0E-6F;
    private static final float MIN_PROGRESS = 1.0E-3F;
    private static final int MIN_ITERATIONS = 8;
    private static final float ORIENT_FINISH = 0.05F;

    public record Params(int maxIterations, float tolerance, float dampingRatio)
    {
        public static final Params DEFAULT = new Params(64, 1.0E-4F, 0.1F);
    }

    public record Pole(int rootJoint, Vector3f polePoint, float poleAngle, Vector3f materialUp)
    {}

    public record Result(boolean reached, float error, int iterations, float alignDeg, boolean broke, boolean stalled, float poleTwistDeg)
    {}

    record PoleBias(int joint, Vector3f target, float weight, float settle, boolean[] moved)
    {}

    private IKTreeSolver()
    {}

    public static Result solve(IKTree tree, Pole[] poles, Params params)
    {
        tree.forward();

        boolean single = tree.effectors.length == 1;
        float alignDeg = 0F;

        if (single)
        {
            alignDeg = alignToGoal(tree, 0);
        }

        if (poles != null)
        {
            for (Pole pole : poles)
            {
                if (pole != null && pole.polePoint() != null)
                {
                    applyPole(tree, pole);
                }
            }
        }

        /* Nothing is left to do after it: the steps, or one more turn to the pole, would only move the elbow away */
        boolean limb = single && IKTreePrePose.solveLimb(tree, 0, firstPole(poles));
        boolean broke = limb;

        if (single && !limb)
        {
            broke = breakExtension(tree, 0, firstPole(poles));
        }

        float damping = params.dampingRatio() * largestReach(tree);
        float lambdaSq = damping * damping;
        int columns = countColumns(tree);
        int iterations = 0;

        PoleBias[] biases = IKTreePrePose.buildBiases(tree, poles);
        boolean hasOrient = false;

        for (IKTree.Effector effector : tree.effectors)
        {
            hasOrient |= effector.orientGoal != null;
        }

        if ((hasOrient || biases != null) && columns > 0)
        {
            int budget = params.maxIterations() / 2;

            while (iterations < budget
                && (IKTreeJacobianStep.worstError(tree) > params.tolerance()
                    || IKTreeJacobianStep.worstOrientation(tree) > 0.01F
                    || IKTreeJacobianStep.worstBiasExcess(tree, biases) > 0F))
            {
                iterations++;

                if (!IKTreeJacobianStep.step(tree, lambdaSq, 1F, biases))
                {
                    break;
                }
            }
        }

        float previousError = IKTreeJacobianStep.worstError(tree);

        while (!limb && iterations < params.maxIterations() && IKTreeJacobianStep.worstError(tree) > params.tolerance() && columns > 0)
        {
            iterations++;

            if (!IKTreeJacobianStep.step(tree, lambdaSq, ORIENT_FINISH, biases))
            {
                break;
            }

            float error = IKTreeJacobianStep.worstError(tree);

            if (iterations >= MIN_ITERATIONS && previousError - error < previousError * MIN_PROGRESS)
            {
                break;
            }

            previousError = error;
        }

        float poleTwistDeg = 0F;

        if (single && !limb && poles != null)
        {
            for (Pole pole : poles)
            {
                if (pole != null && pole.polePoint() != null)
                {
                    poleTwistDeg = Math.max(poleTwistDeg, Math.abs(applyPole(tree, pole)));
                }
            }
        }

        if (single)
        {
            IKTreePrePose.relieveTipTwist(tree, 0);
        }

        float worst = IKTreeJacobianStep.worstError(tree);
        boolean reached = worst <= params.tolerance();

        return new Result(reached, worst, iterations, alignDeg, broke, !reached && iterations >= params.maxIterations(), poleTwistDeg);
    }

    public static Vector3f softGoal(Vector3f rootPosition, float reach, Vector3f target, float softness)
    {
        Vector3f goal = new Vector3f(target);
        float distance = rootPosition.distance(target);

        if (distance < EPS || reach < EPS)
        {
            return goal;
        }

        Vector3f direction = new Vector3f(target).sub(rootPosition).div(distance);

        if (softness > EPS)
        {
            float soft = Math.min(softness, 1F) * reach;
            float hardRange = reach - soft;

            if (distance > hardRange)
            {
                float effective = reach - soft * (float) Math.exp(-(distance - hardRange) / soft);

                goal.set(rootPosition).fma(Math.min(effective, reach), direction);
            }
        }
        else if (distance > reach)
        {
            goal.set(rootPosition).fma(reach, direction);
        }

        return goal;
    }

    public static float alignToGoal(IKTree tree, int e)
    {
        return IKTreePrePose.alignToGoal(tree, e);
    }

    public static float applyPole(IKTree tree, Pole pole)
    {
        return IKTreePrePose.applyPole(tree, pole);
    }

    public static boolean breakExtension(IKTree tree, int e, Pole pole)
    {
        return IKTreePrePose.breakExtension(tree, e, pole);
    }

    private static Pole firstPole(Pole[] poles)
    {
        return poles == null || poles.length == 0 ? null : poles[0];
    }

    private static float largestReach(IKTree tree)
    {
        float largest = 0F;

        for (int e = 0; e < tree.effectors.length; e++)
        {
            largest = Math.max(largest, tree.reach(e));
        }

        return largest;
    }

    private static int countColumns(IKTree tree)
    {
        int columns = 0;

        for (IKJoint joint : tree.joints)
        {
            for (int c = 0; c < 3; c++)
            {
                if (IKLinearSolver.movableWeight(joint, c) > 0F)
                {
                    columns++;
                }
            }
        }

        return columns;
    }
}
