package mchorse.bbs_mod.cubic.ik.solver;

import mchorse.bbs_mod.utils.joml.Matrices;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Goal alignment, pole twisting, analytic extension breaking, tip-twist relief,
 * and pole-bias construction for {@link IKTreeSolver}.
 */
final class IKTreePrePose
{
    private static final float EPS = 1.0E-6F;
    private static final float POLE_BIAS = 0.25F;
    private static final float POLE_BIAS_SETTLE = 0.05F;

    private IKTreePrePose()
    {}

    static void relieveTipTwist(IKTree tree, int e)
    {
        IKTree.Effector effector = tree.effectors[e];

        if (effector.orientGoal == null)
        {
            return;
        }

        IKJoint last = tree.joints[effector.joint];

        for (int c = 0; c < 3; c++)
        {
            if (IKLinearSolver.movableWeight(last, c) <= 0F)
            {
                return;
            }
        }

        Vector3f axis = new Vector3f(effector.position).sub(last.position);

        if (axis.lengthSquared() < EPS * EPS)
        {
            return;
        }

        axis.normalize();

        Quaternionf missing = new Quaternionf(effector.orientGoal).mul(new Quaternionf(last.worldRotation).conjugate());
        Quaternionf twist = Matrices.twistAbout(missing, axis);

        if (Math.abs(twist.w) > 1F - 1.0E-7F)
        {
            return;
        }

        tree.rotateJointWorld(effector.joint, twist);
    }

    static float alignToGoal(IKTree tree, int e)
    {
        int rootIndex = tree.rootOf(e);
        IKJoint root = tree.joints[rootIndex];

        if (!fullyMovable(root))
        {
            return 0F;
        }

        IKTree.Effector effector = tree.effectors[e];
        Vector3f effectorDir = new Vector3f(effector.position).sub(root.position);
        Vector3f goalDir = new Vector3f(effector.goal).sub(root.position);

        if (effectorDir.lengthSquared() < EPS * EPS || goalDir.lengthSquared() < EPS * EPS)
        {
            return 0F;
        }

        effectorDir.normalize();
        goalDir.normalize();

        float angle = effectorDir.angle(goalDir);
        float excess = angle - (float) (Math.PI / 2D);

        if (excess <= 0F)
        {
            return 0F;
        }

        Vector3f axis = new Vector3f(effectorDir).cross(goalDir);

        if (axis.lengthSquared() < EPS * EPS)
        {
            axis = stablePerpendicular(effectorDir);
        }
        else
        {
            axis.normalize();
        }

        tree.rotateJointWorld(rootIndex, new Quaternionf().rotationAxis(excess, axis.x, axis.y, axis.z));

        return (float) Math.toDegrees(excess);
    }

    static float applyPole(IKTree tree, IKTreeSolver.Pole pole)
    {
        int e = effectorUnder(tree, pole.rootJoint());

        if (e < 0 || pole.materialUp() == null)
        {
            return 0F;
        }

        IKJoint root = tree.joints[pole.rootJoint()];

        if (!fullyMovable(root))
        {
            return 0F;
        }

        Vector3f goal = tree.effectors[e].goal;
        Vector3f axis = new Vector3f(goal).sub(root.position);

        if (axis.lengthSquared() < EPS * EPS)
        {
            return 0F;
        }

        axis.normalize();

        Vector3f up = perpendicular(root.worldRotation.transform(new Vector3f(pole.materialUp())), axis);
        Vector3f poleDir = perpendicular(new Vector3f(pole.polePoint()).sub(root.position), axis);

        if (up == null || poleDir == null)
        {
            return 0F;
        }

        float twist = (float) Math.atan2(new Vector3f(up).cross(poleDir).dot(axis), up.dot(poleDir)) + pole.poleAngle();

        if (Math.abs(twist) < EPS)
        {
            return 0F;
        }

        tree.rotateJointWorld(pole.rootJoint(), new Quaternionf().rotationAxis(twist, axis.x, axis.y, axis.z));

        return (float) Math.toDegrees(twist);
    }

    /**
     * Solves a limb with a pole (two bones that turn freely) with the formula, whatever its pose is. The iterations start from the pose and
     * leave the elbow a bit out of the plane of the pole, so changing from one way to the other as the limb gets straight made it jump.
     *
     * @return whether it was solved, elbow and pole angle included. Not for a tip that has to turn too: that one is iterated
     */
    static boolean solveLimb(IKTree tree, int e, IKTreeSolver.Pole pole)
    {
        IKTree.Effector effector = tree.effectors[e];
        int elbowIndex = effector.joint;
        int rootIndex = tree.parentIndex[elbowIndex];

        if (rootIndex < 0 || tree.parentIndex[rootIndex] >= 0 || effector.orientGoal != null || pole == null || pole.polePoint() == null || pole.materialUp() == null
            || !fullyMovable(tree.joints[rootIndex]) || !fullyMovable(tree.joints[elbowIndex]))
        {
            return false;
        }

        Vector3f root = tree.joints[rootIndex].position;
        Vector3f goalDir = new Vector3f(effector.goal).sub(root);
        float goalDistance = goalDir.length();

        if (goalDistance < EPS)
        {
            return false;
        }

        goalDir.div(goalDistance);

        Vector3f side = perpendicular(new Vector3f(pole.polePoint()).sub(root), goalDir);

        if (side == null)
        {
            return false;
        }

        side.rotateAxis(pole.poleAngle(), goalDir.x, goalDir.y, goalDir.z);

        if (!analyticPrePose(tree, e, rootIndex, elbowIndex, goalDir, goalDistance, side, pole.materialUp(), true))
        {
            return false;
        }

        /* The fold is in the plane of the pole: what the pose turns the second bone out of it is left */
        Vector3f elbow = tree.joints[elbowIndex].position;
        Vector3f tipDir = new Vector3f(effector.position).sub(elbow);
        Vector3f tipTarget = new Vector3f(effector.goal).sub(elbow);

        if (tipTarget.lengthSquared() > EPS * EPS)
        {
            tree.rotateJointWorld(elbowIndex, new Quaternionf().rotationTo(tipDir, tipTarget));
        }

        return true;
    }

    static boolean breakExtension(IKTree tree, int e, IKTreeSolver.Pole pole)
    {
        IKTree.Effector effector = tree.effectors[e];
        int rootIndex = tree.rootOf(e);
        Vector3f root = tree.joints[rootIndex].position;
        float reach = tree.reach(e);
        float goalDistance = root.distance(effector.goal);

        if (reach < EPS)
        {
            return false;
        }

        boolean straight = root.distance(effector.position) >= reach * 0.999F;
        int elbowIndex = childTowards(tree, rootIndex, effector.joint);

        if (elbowIndex < 0)
        {
            return false;
        }

        Vector3f goalDir = new Vector3f(effector.goal).sub(root);

        if (goalDir.lengthSquared() < EPS * EPS)
        {
            return false;
        }

        goalDir.normalize();

        Vector3f side = pole == null || pole.polePoint() == null ? null : perpendicular(new Vector3f(pole.polePoint()).sub(root), goalDir);

        if (side != null && fullyMovable(tree.joints[rootIndex]) && fullyMovable(tree.joints[elbowIndex]))
        {
            boolean wrongSide = false;

            if (!straight)
            {
                Vector3f elbowPerp = perpendicular(new Vector3f(tree.joints[elbowIndex].position).sub(root), goalDir);

                wrongSide = elbowPerp != null && elbowPerp.dot(side) < 0F;
            }

            if (straight || wrongSide)
            {
                return analyticPrePose(tree, e, rootIndex, elbowIndex, goalDir, goalDistance, side, pole.materialUp(), false);
            }

            return false;
        }

        if (!straight || goalDistance >= reach * 0.999F)
        {
            return false;
        }

        Vector3f desiredTip;

        if (side != null)
        {
            desiredTip = new Vector3f(side).negate();
        }
        else
        {
            Vector3f chainDir = new Vector3f(effector.position).sub(root).normalize();

            desiredTip = perpendicular(new Vector3f(effector.goal).sub(effector.position), chainDir);

            if (desiredTip == null)
            {
                desiredTip = stablePerpendicular(goalDir).negate();
            }
        }

        IKJoint elbow = tree.joints[elbowIndex];
        Vector3f lever = new Vector3f(effector.position).sub(elbow.position);

        if (lever.lengthSquared() < EPS * EPS)
        {
            return false;
        }

        if (fullyMovable(elbow))
        {
            Vector3f bendAxis = new Vector3f(lever).cross(desiredTip);

            if (bendAxis.lengthSquared() < EPS * EPS)
            {
                return false;
            }

            bendAxis.normalize();
            tree.rotateJointWorld(elbowIndex, new Quaternionf().rotationAxis(0.02F, bendAxis.x, bendAxis.y, bendAxis.z));

            return true;
        }

        Vector3f axis = new Vector3f();
        Vector3f effect = new Vector3f();
        int best = -1;
        float bestScore = 0F;

        for (int c = 0; c < 3; c++)
        {
            if (IKLinearSolver.movableWeight(elbow, c) <= 0F)
            {
                continue;
            }

            float score = tree.channelAxis(elbowIndex, c, axis).cross(lever, effect).dot(desiredTip);

            if (Math.abs(score) > Math.abs(bestScore))
            {
                best = c;
                bestScore = score;
            }
        }

        if (best < 0 || Math.abs(bestScore) < EPS)
        {
            return false;
        }

        IKJoint.set(elbow.angles, best, IKJoint.get(elbow.angles, best) + Math.signum(bestScore) * 0.02F);
        elbow.clampLimits();
        tree.forward();

        return true;
    }

    static IKTreeSolver.PoleBias[] buildBiases(IKTree tree, IKTreeSolver.Pole[] poles)
    {
        if (poles == null)
        {
            return null;
        }

        List<IKTreeSolver.PoleBias> biases = null;

        for (IKTreeSolver.Pole pole : poles)
        {
            if (pole == null || pole.polePoint() == null)
            {
                continue;
            }

            int e = effectorUnder(tree, pole.rootJoint());

            if (e < 0)
            {
                continue;
            }

            IKTree.Effector effector = tree.effectors[e];
            int rootIndex = pole.rootJoint();
            int elbowIndex = childTowards(tree, rootIndex, effector.joint);

            if (elbowIndex < 0 || (fullyMovable(tree.joints[rootIndex]) && fullyMovable(tree.joints[elbowIndex])))
            {
                continue;
            }

            Vector3f root = tree.joints[rootIndex].position;
            Vector3f goalDir = new Vector3f(effector.goal).sub(root);
            float goalDistance = goalDir.length();

            if (goalDistance < EPS)
            {
                continue;
            }

            goalDir.div(goalDistance);

            Vector3f side = perpendicular(new Vector3f(pole.polePoint()).sub(root), goalDir);

            if (side == null)
            {
                continue;
            }

            int count = 0;

            for (int j = effector.joint; j != rootIndex; j = tree.parentIndex[j])
            {
                count++;
            }

            int[] path = new int[count];
            int fill = count;

            for (int j = effector.joint; j != rootIndex; j = tree.parentIndex[j])
            {
                path[--fill] = j;
            }

            float totalArc = effector.startPosition.distance(tree.joints[effector.joint].startPosition);

            for (int k = 0; k < count; k++)
            {
                int above = k == 0 ? rootIndex : path[k - 1];

                totalArc += tree.joints[path[k]].startPosition.distance(tree.joints[above].startPosition);
            }

            float arc = 0F;

            for (int k = 0; k < count; k++)
            {
                int above = k == 0 ? rootIndex : path[k - 1];

                arc += tree.joints[path[k]].startPosition.distance(tree.joints[above].startPosition);

                float a = arc;
                float b = totalArc - arc;

                if (a < EPS || b < EPS)
                {
                    continue;
                }

                float cosBeta = Math.min(1F, Math.max(-0.5F, (goalDistance * goalDistance + a * a - b * b) / (2F * goalDistance * a)));
                float sinBeta = (float) Math.sqrt(Math.max(0F, 1F - cosBeta * cosBeta));
                Vector3f target = new Vector3f(root).fma(a * cosBeta, goalDir).fma(a * sinBeta, side);
                boolean[] moved = new boolean[tree.joints.length];

                for (int j = tree.parentIndex[path[k]]; j >= 0; j = tree.parentIndex[j])
                {
                    moved[j] = true;

                    if (j == rootIndex)
                    {
                        break;
                    }
                }

                if (biases == null)
                {
                    biases = new ArrayList<>();
                }

                biases.add(new IKTreeSolver.PoleBias(path[k], target, POLE_BIAS * effector.weight, POLE_BIAS_SETTLE * a, moved));
            }
        }

        return biases == null ? null : biases.toArray(new IKTreeSolver.PoleBias[0]);
    }

    /** @param limb whether this is all the solving of two bones, or where the iterations of a chain start */
    private static boolean analyticPrePose(
        IKTree tree,
        int e,
        int rootIndex,
        int elbowIndex,
        Vector3f goalDir,
        float goalDistance,
        Vector3f side,
        Vector3f materialUp,
        boolean limb
    )
    {
        IKTree.Effector effector = tree.effectors[e];
        Vector3f root = new Vector3f(tree.joints[rootIndex].position);
        Vector3f elbowOffset = new Vector3f(tree.joints[elbowIndex].position).sub(root);
        float a = elbowOffset.length();
        float b = tree.joints[elbowIndex].position.distance(effector.position);

        if (a < EPS || b < EPS || goalDistance < EPS)
        {
            return false;
        }

        float cosBeta = Math.min(1F, Math.max(limb ? -1F : -0.5F, (goalDistance * goalDistance + a * a - b * b) / (2F * goalDistance * a)));
        float sinBeta = (float) Math.sqrt(Math.max(0F, 1F - cosBeta * cosBeta));
        Vector3f elbowTarget = new Vector3f(goalDir).mul(cosBeta).fma(sinBeta, side);

        tree.rotateJointWorld(rootIndex, new Quaternionf().rotationTo(elbowOffset.div(a), elbowTarget));

        if (materialUp != null)
        {
            Vector3f up = perpendicular(tree.joints[rootIndex].worldRotation.transform(new Vector3f(materialUp)), elbowTarget);
            /* The side, turned as much as the bone. Taken from the side itself it changes its sign when the bone is square to the goal, and the bone turned around */
            Vector3f sidePerp = limb ? new Vector3f(side).mul(cosBeta).fma(-sinBeta, goalDir) : perpendicular(new Vector3f(side), elbowTarget);

            if (up != null && sidePerp != null)
            {
                float roll = (float) Math.atan2(new Vector3f(up).cross(sidePerp).dot(elbowTarget), up.dot(sidePerp));

                if (Math.abs(roll) >= EPS)
                {
                    tree.rotateJointWorld(rootIndex, new Quaternionf().rotationAxis(roll, elbowTarget.x, elbowTarget.y, elbowTarget.z));
                }
            }
        }

        Vector3f normal = new Vector3f(goalDir).cross(side).normalize();
        int foldable = 0;

        for (int j = elbowIndex; j >= 0; j = j == tree.effectors[e].joint ? -1 : childTowards(tree, j, tree.effectors[e].joint))
        {
            if (fullyMovable(tree.joints[j]))
            {
                foldable++;
            }
        }

        int remaining = foldable;

        for (int j = elbowIndex; j >= 0 && remaining > 0; j = j == tree.effectors[e].joint ? -1 : childTowards(tree, j, tree.effectors[e].joint))
        {
            if (!fullyMovable(tree.joints[j]))
            {
                continue;
            }

            Vector3f pivot = tree.joints[j].position;
            Vector3f tipDir = new Vector3f(effector.position).sub(pivot);
            Vector3f tipTarget = new Vector3f(effector.goal).sub(pivot);

            if (tipDir.lengthSquared() > EPS * EPS && tipTarget.lengthSquared() > EPS * EPS)
            {
                float fold = (float) Math.atan2(new Vector3f(tipDir).cross(tipTarget).dot(normal), tipDir.dot(tipTarget)) / remaining;

                if (Math.abs(fold) >= EPS)
                {
                    tree.rotateJointWorld(j, new Quaternionf().rotationAxis(fold, normal.x, normal.y, normal.z));
                }
            }

            remaining--;
        }

        return true;
    }

    private static boolean fullyMovable(IKJoint joint)
    {
        for (int c = 0; c < 3; c++)
        {
            if (joint.locked[c] || joint.limited[c] || joint.weight(c) <= 0F)
            {
                return false;
            }
        }

        return true;
    }

    private static int effectorUnder(IKTree tree, int joint)
    {
        for (int e = 0; e < tree.effectors.length; e++)
        {
            if (tree.moves(e, joint))
            {
                return e;
            }
        }

        return -1;
    }

    private static int childTowards(IKTree tree, int from, int descendant)
    {
        int j = descendant;
        int previous = -1;

        while (j >= 0 && j != from)
        {
            previous = j;
            j = tree.parentIndex[j];
        }

        return j == from ? previous : -1;
    }

    private static Vector3f perpendicular(Vector3f v, Vector3f axis)
    {
        v.fma(-v.dot(axis), axis);

        return v.lengthSquared() < EPS * EPS ? null : v.normalize();
    }

    private static Vector3f stablePerpendicular(Vector3f dir)
    {
        Vector3f perp = new Vector3f(dir).cross(0F, 0F, 1F);

        if (perp.lengthSquared() < EPS * EPS)
        {
            perp.set(dir).cross(0F, 1F, 0F);
        }

        return perp.normalize();
    }
}
