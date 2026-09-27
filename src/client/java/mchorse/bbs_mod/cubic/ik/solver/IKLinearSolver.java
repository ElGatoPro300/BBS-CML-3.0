package mchorse.bbs_mod.cubic.ik.solver;

/**
 * Linear algebra helper for Damped Least Squares (DLS) IK normal equations:
 * Solves (J · W^2 · J^T + lambda^2 I) · y = error using Cholesky decomposition (L · L^T = A).
 */
public final class IKLinearSolver
{
    private static final float MAX_STEP = 0.35F;

    private IKLinearSolver()
    {
    }

    /**
     * Solves the damped normal equations over the unfrozen columns and returns
     * the per-channel deltas W · J^T · y, scaled down when the largest entry exceeds MAX_STEP.
     */
    public static float[] solveDeltas(IKTree tree, float[] columns, boolean[] frozen, float[] b, float lambdaSq)
    {
        IKJoint[] joints = tree.joints;
        int n = joints.length;
        int rows = b.length;

        /* A = sum(c · c^T) + lambda^2 I, symmetric rows x rows. */
        float[] a = new float[rows * rows];

        for (int r = 0; r < rows; r++)
        {
            a[r * rows + r] = lambdaSq;
        }

        for (int at = 0; at < n * 3; at++)
        {
            if (frozen[at])
            {
                continue;
            }

            int base = at * rows;

            for (int r = 0; r < rows; r++)
            {
                float cr = columns[base + r];

                if (cr == 0F)
                {
                    continue;
                }

                for (int s = r; s < rows; s++)
                {
                    a[r * rows + s] += cr * columns[base + s];
                }
            }
        }

        float[] y = solveCholesky(a, b, rows);

        if (y == null)
        {
            return null;
        }

        float[] deltas = new float[n * 3];
        float largest = 0F;

        for (int i = 0; i < n; i++)
        {
            IKJoint joint = joints[i];

            for (int c = 0; c < 3; c++)
            {
                int at = i * 3 + c;

                if (frozen[at])
                {
                    continue;
                }

                float w = movableWeight(joint, c);
                float delta = 0F;
                int base = at * rows;

                for (int r = 0; r < rows; r++)
                {
                    delta += columns[base + r] * y[r];
                }

                deltas[at] = w * delta;
                largest = Math.max(largest, Math.abs(deltas[at]));
            }
        }

        if (largest > MAX_STEP)
        {
            float scale = MAX_STEP / largest;

            for (int at = 0; at < n * 3; at++)
            {
                deltas[at] *= scale;
            }
        }

        return deltas;
    }

    /**
     * Solves the symmetric positive-definite system A · y = b by Cholesky decomposition (L · L^T = A).
     */
    public static float[] solveCholesky(float[] a, float[] b, int size)
    {
        /* Decompose A = L · L^T in place (L in the lower triangle). */
        for (int i = 0; i < size; i++)
        {
            for (int j = 0; j <= i; j++)
            {
                float sum = a[Math.min(i, j) * size + Math.max(i, j)];

                for (int m = 0; m < j; m++)
                {
                    sum -= a[i * size + m] * a[j * size + m];
                }

                if (i == j)
                {
                    if (sum <= 0F)
                    {
                        return null;
                    }

                    a[i * size + i] = (float) Math.sqrt(sum);
                }
                else
                {
                    a[i * size + j] = sum / a[j * size + j];
                }
            }
        }

        /* Forward substitution L · z = b, then back substitution L^T · y = z. */
        float[] y = new float[size];

        for (int i = 0; i < size; i++)
        {
            float sum = b[i];

            for (int m = 0; m < i; m++)
            {
                sum -= a[i * size + m] * y[m];
            }

            y[i] = sum / a[i * size + i];
        }

        for (int i = size - 1; i >= 0; i--)
        {
            float sum = y[i];

            for (int m = i + 1; m < size; m++)
            {
                sum -= a[m * size + i] * y[m];
            }

            y[i] = sum / a[i * size + i];
        }

        return y;
    }

    public static float movableWeight(IKJoint joint, int axis)
    {
        if (joint.locked[axis] || (joint.limited[axis] && joint.limitMin[axis] >= joint.limitMax[axis]))
        {
            return 0F;
        }

        return joint.weight(axis);
    }
}
