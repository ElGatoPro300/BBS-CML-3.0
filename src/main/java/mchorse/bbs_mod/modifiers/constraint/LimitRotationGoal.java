package mchorse.bbs_mod.modifiers.constraint;

import mchorse.bbs_mod.forms.forms.PathForm;
import mchorse.bbs_mod.utils.MathUtils;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Keeps the angles of a bone between some limits. It has no target and no pose to reach: the limits are on the angles of the pose of the bone, which only
 * the stage of the bones knows.
 *
 * @param limited the axes that are limited
 * @param min     in degrees
 */
public record LimitRotationGoal(CopyAxes limited, Vector3f min, Vector3f max) implements ConstraintGoal
{
    @Override
    public ConstraintPose solve(ConstraintPose own, Matrix4f target, PathForm path)
    {
        return null;
    }

    @Override
    public boolean needsTarget()
    {
        return false;
    }

    /**
     * An axis that is not limited stays free.
     *
     * @param angles the ones of the bone, which are changed
     * @param unit   what a degree is in them
     */
    public void clamp(Vector3f angles, float unit)
    {
        for (int i = 0; i < 3; i++)
        {
            if (this.limited.has(i))
            {
                float a = this.min.get(i) * unit;
                float b = this.max.get(i) * unit;

                angles.setComponent(i, MathUtils.clamp(angles.get(i), Math.min(a, b), Math.max(a, b)));
            }
        }
    }
}
