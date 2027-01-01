package mchorse.bbs_mod.utils.keyframes.factories;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.utils.interps.IInterp;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeSegment;
import mchorse.bbs_mod.utils.keyframes.curves.TransformChannelSampler;
import mchorse.bbs_mod.utils.pose.Transform;

public class TransformKeyframeFactory implements IKeyframeFactory<Transform>
{
    private Transform i = new Transform();

    @Override
    public Transform fromData(BaseType data)
    {
        Transform transform = new Transform();

        if (data.isMap())
        {
            transform.fromData(data.asMap());
        }

        return transform;
    }

    @Override
    public BaseType toData(Transform value)
    {
        return value == null ? new MapType() : value.toData();
    }

    @Override
    public Transform createEmpty()
    {
        return new Transform();
    }

    @Override
    public Transform copy(Transform value)
    {
        return value == null ? new Transform() : value.copy();
    }

    @Override
    public Transform interpolate(Keyframe<Transform> preA, Keyframe<Transform> a, Keyframe<Transform> b, Keyframe<Transform> postB, IInterp interpolation, float x)
    {
        if (a.curves.hasTiming())
        {
            float progress = (float) a.curves.sampleTiming(a.getInterpolation(), x);

            return this.interpolate(a.getValue(), a.getValue(), b.getValue(), b.getValue(), Interpolations.LINEAR, progress);
        }

        return this.interpolate(preA.getValue(), a.getValue(), b.getValue(), postB.getValue(), interpolation, x);
    }

    @Override
    public void resolve(KeyframeSegment<Transform> segment, Transform value)
    {
        TransformChannelSampler.resolve(segment, value);
    }

    @Override
    public Transform interpolate(Transform preA, Transform a, Transform b, Transform postB, IInterp interpolation, float x)
    {
        this.i.lerp(preA, a, b, postB, interpolation, x);

        return this.i;
    }
}
