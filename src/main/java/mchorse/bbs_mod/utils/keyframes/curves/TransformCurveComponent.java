package mchorse.bbs_mod.utils.keyframes.curves;

import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Vector3f;

import java.util.List;

/** What a keyframe of a transform holds apart. The names are saved. */
public enum TransformCurveComponent
{
    TRANSLATE_X(0, 0), TRANSLATE_Y(0, 1), TRANSLATE_Z(0, 2),
    ROTATE_X(1, 0), ROTATE_Y(1, 1), ROTATE_Z(1, 2),
    SCALE_X(2, 0), SCALE_Y(2, 1), SCALE_Z(2, 2),
    PIVOT_X(3, 0), PIVOT_Y(3, 1), PIVOT_Z(3, 2),
    /** A quaternion turns as a whole: its four numbers mean nothing apart. */
    ROTATION(4, 0),
    ROTATE2_X(5, 0), ROTATE2_Y(5, 1), ROTATE2_Z(5, 2),
    BEND_X(6, 0), BEND_Y(6, 1), BEND_Z(6, 2),
    /** What a bone has besides its transform: fix, color, lighting, texture and visibility. */
    STYLE(7, 0);

    public static final List<TransformCurveComponent> ALL = List.of(values());

    private final int group;
    private final int axis;

    TransformCurveComponent(int group, int axis)
    {
        this.group = group;
        this.axis = axis;
    }

    public int getAxis()
    {
        return this.axis;
    }

    public boolean supports(Transform transform)
    {
        if (this.group == 4) return transform.rotationMode == Transform.RotationMode.QUATERNION;
        if (this.group == 1) return transform.rotationMode == Transform.RotationMode.EULER;
        if (this.group >= 6) return transform instanceof PoseTransform;

        return true;
    }

    /** Whether it is one number, with a curve of its own, and not something blended as a whole. */
    public boolean isNumber()
    {
        return this != ROTATION && this != STYLE;
    }

    /** Whether the number is kept in radians. */
    public boolean isRadians()
    {
        return this.group == 1 || this.group == 5;
    }

    public boolean isAngle()
    {
        return this.isRadians() || this.group == 6;
    }

    public float get(Transform transform)
    {
        return this.vector(transform).get(this.axis);
    }

    public void set(Transform transform, float value)
    {
        this.vector(transform).setComponent(this.axis, value);
    }

    /** The number as it is shown: angles in degrees. */
    public double toDisplay(double value)
    {
        return this.isRadians() ? Math.toDegrees(value) : value;
    }

    public double fromDisplay(double value)
    {
        return this.isRadians() ? Math.toRadians(value) : value;
    }

    /** The angle, moved by whole turns, that is the closest to the previous one. */
    public static float closestAngle(float previous, float angle)
    {
        float turn = MathUtils.toRad(360F);

        return angle - turn * Math.round((angle - previous) / turn);
    }

    public void copy(Transform from, Transform to)
    {
        if (this == ROTATION)
        {
            to.quat.set(from.quat);
            to.rotationMode = from.rotationMode;
        }
        else if (this == STYLE)
        {
            ((PoseTransform) to).copyStyle((PoseTransform) from);
        }
        else
        {
            this.set(to, this.get(from));
        }
    }

    public boolean isSame(Transform a, Transform b)
    {
        if (this == ROTATION) return a.rotationMode == b.rotationMode && a.quat.equals(b.quat);
        if (this == STYLE) return ((PoseTransform) a).isSameStyle((PoseTransform) b);

        return this.get(a) == this.get(b);
    }

    private Vector3f vector(Transform transform)
    {
        return switch (this.group)
        {
            case 0 -> transform.translate;
            case 1 -> transform.rotate;
            case 2 -> transform.scale;
            case 5 -> transform.rotate2;
            case 6 -> ((PoseTransform) transform).bend;
            default -> transform.pivot;
        };
    }
}
