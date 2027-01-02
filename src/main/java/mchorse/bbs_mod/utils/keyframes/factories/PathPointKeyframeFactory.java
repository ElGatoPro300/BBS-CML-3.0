package mchorse.bbs_mod.utils.keyframes.factories;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.forms.path.PathPointTransform;
import mchorse.bbs_mod.utils.interps.IInterp;
import mchorse.bbs_mod.utils.pose.Transform;

/** The keyframes of a point of a path: the ones of a transform, with its two handles ({@link PathPointTransform}). */
public class PathPointKeyframeFactory extends TransformKeyframeFactory
{
    private final PathPointTransform interpolated = new PathPointTransform();

    @Override
    public Transform fromData(BaseType data)
    {
        Transform transform = this.createEmpty();

        if (data.isMap())
        {
            transform.fromData(data.asMap());
        }

        return transform;
    }

    @Override
    public Transform createEmpty()
    {
        return new PathPointTransform();
    }

    @Override
    public Transform copy(Transform value)
    {
        return new PathPointTransform(value);
    }

    @Override
    public Transform interpolate(Transform preA, Transform a, Transform b, Transform postB, IInterp interpolation, float x)
    {
        this.interpolated.lerp(preA, a, b, postB, interpolation, x);

        return this.interpolated;
    }
}
