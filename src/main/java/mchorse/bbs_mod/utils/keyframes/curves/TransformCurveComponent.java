package mchorse.bbs_mod.utils.keyframes.curves;

import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Vector3f;

import java.util.List;

/** Quaternion rotation uses one timing channel to preserve orientation. */
public enum TransformCurveComponent
{
    TRANSLATE_X(0, 0), TRANSLATE_Y(0, 1), TRANSLATE_Z(0, 2),
    ROTATE_X(1, 0), ROTATE_Y(1, 1), ROTATE_Z(1, 2),
    SCALE_X(2, 0), SCALE_Y(2, 1), SCALE_Z(2, 2),
    PIVOT_X(3, 0), PIVOT_Y(3, 1), PIVOT_Z(3, 2),
    ROTATION(4, 0),
    ROTATE2_X(5, 0), ROTATE2_Y(5, 1), ROTATE2_Z(5, 2);

    private static final List<TransformCurveComponent> COMPONENTS = List.of(values());

    private final int group;
    private final int axis;

    public static void apply(KeyframeCurves curves, String bone, Transform a, Transform b, Transform result, float x)
    {
        if (curves.isEmpty()) return;

        String prefix = KeyframeCurves.prefix(bone);

        for (TransformCurveComponent component : COMPONENTS)
        {
            KeyframeTimingCurve curve = curves.findEncoded(prefix, component);

            if (curve == null || !curve.enabled.get() || !component.supports(a) || !component.supports(b)) continue;

            if (component.group == 4)
            {
                float progress = (float) curve.sample(x);

                result.quat.set(a.createPrimaryRotation().slerp(b.createPrimaryRotation(), progress));
                result.rotationMode = Transform.RotationMode.QUATERNION;
            }
            else
            {
                float start = component.vector(a).get(component.axis);
                float end = component.vector(b).get(component.axis);

                component.vector(result).setComponent(component.axis, (float) curve.value(start, end, x));
            }
        }
    }

    TransformCurveComponent(int group, int axis)
    {
        this.group = group;
        this.axis = axis;
    }

    public boolean supports(Transform transform)
    {
        if (this.group == 4) return transform.rotationMode == Transform.RotationMode.QUATERNION;
        if (this.group == 1) return transform.rotationMode == Transform.RotationMode.EULER;

        return true;
    }

    public boolean isEulerRotation()
    {
        return this.group == 1;
    }

    public float get(Transform transform)
    {
        return this.vector(transform).get(this.axis);
    }

    public void set(Transform transform, float value)
    {
        this.vector(transform).setComponent(this.axis, value);
    }

    private Vector3f vector(Transform transform)
    {
        return switch (this.group)
        {
            case 0 -> transform.translate;
            case 1 -> transform.rotate;
            case 2 -> transform.scale;
            case 5 -> transform.rotate2;
            default -> transform.pivot;
        };
    }


}
