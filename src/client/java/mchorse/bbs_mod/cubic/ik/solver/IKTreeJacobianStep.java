package mchorse.bbs_mod.cubic.ik.solver;

import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Jacobian assembly, damped-least-squares step execution, backtracking line search,
 * and error metrics for {@link IKTreeSolver}.
 */
final class IKTreeJacobianStep
{
    private static final float STALL_STEP = 1.0E-6F;

    private IKTreeJacobianStep()
    {}

    static boolean step(IKTree tree, float lambdaSq, float orientScale, IKTreeSolver.PoleBias[] biases)
    {
        IKJoint[] joints = tree.joints;
        int n = joints.length;
        int k = tree.effectors.length;
        float errorBefore = combinedError(tree, orientScale, biases);

        int[] rowOffset = new int[k];
        int rows = 0;

        for (int e = 0; e < k; e++)
        {
            rowOffset[e] = rows;
            rows += orientScale > 0F && tree.effectors[e].orientGoal != null ? 6 : 3;
        }

        int[] biasOffset = null;

        if (biases != null)
        {
            biasOffset = new int[biases.length];

            for (int p = 0; p < biases.length; p++)
            {
                biasOffset[p] = rows;
                rows += 3;
            }
        }

        float[] b = buildTargetVector(tree, rows, rowOffset, biasOffset, orientScale, biases);
        float[] columns = new float[n * 3 * rows];
        boolean[] frozen = new boolean[n * 3];

        buildJacobianColumns(tree, rows, rowOffset, biasOffset, orientScale, biases, columns, frozen);

        float[] saved = saveAngles(joints);
        float[] deltas = IKLinearSolver.solveDeltas(tree, columns, frozen, b, lambdaSq);

        if (deltas == null)
        {
            return false;
        }

        float largest = applyDeltas(tree, deltas, 1F);

        tree.forward();

        if (combinedError(tree, orientScale, biases) <= errorBefore)
        {
            return largest > STALL_STEP;
        }

        boolean cut = false;

        for (int i = 0; i < n; i++)
        {
            for (int c = 0; c < 3; c++)
            {
                int at = i * 3 + c;

                if (!frozen[at] && deltas[at] != 0F && Math.abs(IKJoint.get(joints[i].angles, c) - (saved[at] + deltas[at])) > 1.0E-7F)
                {
                    frozen[at] = true;
                    cut = true;
                }
            }
        }

        restoreAngles(tree, saved);

        if (cut)
        {
            deltas = IKLinearSolver.solveDeltas(tree, columns, frozen, b, lambdaSq);

            if (deltas != null)
            {
                largest = applyDeltas(tree, deltas, 1F);
                tree.forward();

                if (combinedError(tree, orientScale, biases) <= errorBefore)
                {
                    return largest > STALL_STEP;
                }

                restoreAngles(tree, saved);
            }
        }

        if (deltas != null)
        {
            float scale = 0.5F;

            for (int attempt = 0; attempt < 6; attempt++)
            {
                largest = applyDeltas(tree, deltas, scale);
                tree.forward();

                if (combinedError(tree, orientScale, biases) <= errorBefore)
                {
                    return largest > STALL_STEP;
                }

                restoreAngles(tree, saved);
                scale *= 0.5F;
            }
        }

        tree.forward();

        return false;
    }

    static float worstBiasExcess(IKTree tree, IKTreeSolver.PoleBias[] biases)
    {
        if (biases == null)
        {
            return 0F;
        }

        float worst = 0F;

        for (IKTreeSolver.PoleBias bias : biases)
        {
            worst = Math.max(worst, tree.joints[bias.joint()].position.distance(bias.target()) - bias.settle());
        }

        return worst;
    }

    static float worstOrientation(IKTree tree)
    {
        float worst = 0F;
        Vector3f rotation = new Vector3f();

        for (IKTree.Effector effector : tree.effectors)
        {
            if (effector.orientGoal != null)
            {
                worst = Math.max(worst, orientationError(tree, effector, rotation).length());
            }
        }

        return worst;
    }

    static float worstError(IKTree tree)
    {
        float worst = 0F;

        for (IKTree.Effector effector : tree.effectors)
        {
            worst = Math.max(worst, effector.position.distance(effector.goal));
        }

        return worst;
    }

    private static float[] buildTargetVector(
        IKTree tree,
        int rows,
        int[] rowOffset,
        int[] biasOffset,
        float orientScale,
        IKTreeSolver.PoleBias[] biases
    )
    {
        float[] b = new float[rows];
        Vector3f rotation = new Vector3f();

        for (int e = 0; e < tree.effectors.length; e++)
        {
            IKTree.Effector effector = tree.effectors[e];
            int at = rowOffset[e];

            b[at] = effector.weight * (effector.goal.x - effector.position.x);
            b[at + 1] = effector.weight * (effector.goal.y - effector.position.y);
            b[at + 2] = effector.weight * (effector.goal.z - effector.position.z);

            if (orientScale > 0F && effector.orientGoal != null)
            {
                orientationError(tree, effector, rotation).mul(effector.weight * effector.orientWeight * orientScale);

                b[at + 3] = rotation.x;
                b[at + 4] = rotation.y;
                b[at + 5] = rotation.z;
            }
        }

        if (biases != null)
        {
            for (int p = 0; p < biases.length; p++)
            {
                IKTreeSolver.PoleBias bias = biases[p];
                Vector3f pivot = tree.joints[bias.joint()].position;
                float pull = bias.weight() * orientScale;
                int at = biasOffset[p];

                b[at] = pull * (bias.target().x - pivot.x);
                b[at + 1] = pull * (bias.target().y - pivot.y);
                b[at + 2] = pull * (bias.target().z - pivot.z);
            }
        }

        return b;
    }

    private static void buildJacobianColumns(
        IKTree tree,
        int rows,
        int[] rowOffset,
        int[] biasOffset,
        float orientScale,
        IKTreeSolver.PoleBias[] biases,
        float[] columns,
        boolean[] frozen
    )
    {
        IKJoint[] joints = tree.joints;
        int n = joints.length;
        int k = tree.effectors.length;
        Vector3f axis = new Vector3f();
        Vector3f lever = new Vector3f();

        for (int i = 0; i < n; i++)
        {
            IKJoint joint = joints[i];

            for (int c = 0; c < 3; c++)
            {
                float w = IKLinearSolver.movableWeight(joint, c);

                if (w <= 0F)
                {
                    frozen[i * 3 + c] = true;
                    continue;
                }

                tree.channelAxis(i, c, axis);

                int at = (i * 3 + c) * rows;

                for (int e = 0; e < k; e++)
                {
                    if (!tree.moves(e, i))
                    {
                        continue;
                    }

                    IKTree.Effector effector = tree.effectors[e];
                    int offset = at + rowOffset[e];

                    lever.set(effector.position).sub(joint.position);
                    axis.cross(lever, lever).mul(w * effector.weight);

                    columns[offset] = lever.x;
                    columns[offset + 1] = lever.y;
                    columns[offset + 2] = lever.z;

                    if (orientScale > 0F && effector.orientGoal != null)
                    {
                        float scale = w * effector.weight * effector.orientWeight * orientScale;

                        columns[offset + 3] = axis.x * scale;
                        columns[offset + 4] = axis.y * scale;
                        columns[offset + 5] = axis.z * scale;
                    }
                }

                if (biases != null)
                {
                    for (int p = 0; p < biases.length; p++)
                    {
                        IKTreeSolver.PoleBias bias = biases[p];

                        if (!bias.moved()[i])
                        {
                            continue;
                        }

                        int offset = at + biasOffset[p];

                        lever.set(tree.joints[bias.joint()].position).sub(joint.position);
                        axis.cross(lever, lever).mul(w * bias.weight() * orientScale);

                        columns[offset] = lever.x;
                        columns[offset + 1] = lever.y;
                        columns[offset + 2] = lever.z;
                    }
                }
            }
        }
    }

    private static float combinedError(IKTree tree, float orientScale, IKTreeSolver.PoleBias[] biases)
    {
        float sum = 0F;
        Vector3f rotation = new Vector3f();

        for (IKTree.Effector effector : tree.effectors)
        {
            float distance = effector.position.distance(effector.goal) * effector.weight;

            sum += distance * distance;

            if (orientScale > 0F && effector.orientGoal != null)
            {
                orientationError(tree, effector, rotation);

                float turn = rotation.length() * effector.weight * effector.orientWeight * orientScale;

                sum += turn * turn;
            }
        }

        if (biases != null)
        {
            for (IKTreeSolver.PoleBias bias : biases)
            {
                float pull = tree.joints[bias.joint()].position.distance(bias.target()) * bias.weight() * orientScale;

                sum += pull * pull;
            }
        }

        return (float) Math.sqrt(sum);
    }

    private static Vector3f orientationError(IKTree tree, IKTree.Effector effector, Vector3f dest)
    {
        Quaternionf delta = new Quaternionf(effector.orientGoal).mul(new Quaternionf(tree.joints[effector.joint].worldRotation).conjugate());

        if (delta.w < 0F)
        {
            delta.set(-delta.x, -delta.y, -delta.z, -delta.w);
        }

        float sine = (float) Math.sqrt(Math.max(0F, 1F - delta.w * delta.w));

        if (sine < 1.0E-6F)
        {
            return dest.set(delta.x * 2F, delta.y * 2F, delta.z * 2F);
        }

        float angle = 2F * (float) Math.acos(Math.min(1F, delta.w));

        return dest.set(delta.x, delta.y, delta.z).mul(angle / sine);
    }

    private static float[] saveAngles(IKJoint[] joints)
    {
        float[] saved = new float[joints.length * 3];

        for (int i = 0; i < joints.length; i++)
        {
            for (int c = 0; c < 3; c++)
            {
                saved[i * 3 + c] = IKJoint.get(joints[i].angles, c);
            }
        }

        return saved;
    }

    private static float applyDeltas(IKTree tree, float[] deltas, float scale)
    {
        float largest = 0F;

        for (int i = 0; i < tree.joints.length; i++)
        {
            IKJoint joint = tree.joints[i];

            for (int c = 0; c < 3; c++)
            {
                float delta = deltas[i * 3 + c] * scale;

                if (delta != 0F)
                {
                    largest = Math.max(largest, Math.abs(delta));
                    IKJoint.set(joint.angles, c, IKJoint.get(joint.angles, c) + delta);
                }
            }

            joint.clampLimits();
        }

        return largest;
    }

    private static void restoreAngles(IKTree tree, float[] saved)
    {
        for (int i = 0; i < tree.joints.length; i++)
        {
            IKJoint joint = tree.joints[i];

            for (int c = 0; c < 3; c++)
            {
                IKJoint.set(joint.angles, c, saved[i * 3 + c]);
            }
        }
    }
}
