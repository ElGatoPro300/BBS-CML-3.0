package mchorse.bbs_mod.utils.keyframes.factories;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.utils.interps.IInterp;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.curves.TransformCurveComponent;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import mchorse.bbs_mod.utils.pose.Transform;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class PoseKeyframeFactory implements IKeyframeFactory<Pose>, IOverlayChannelProvider
{
    private final Set<String> keys = new HashSet<>();

    private Pose i = new Pose();

    @Override
    public Pose fromData(BaseType data)
    {
        Pose pose = new Pose();

        if (data.isMap())
        {
            pose.fromData(data.asMap());
        }

        return pose;
    }

    @Override
    public BaseType toData(Pose value)
    {
        return value == null ? new MapType() : value.toData();
    }

    @Override
    public Pose createEmpty()
    {
        return new Pose();
    }

    @Override
    public Pose copy(Pose value)
    {
        return value == null ? new Pose() : value.copy();
    }

    @Override
    public Pose interpolate(Keyframe<Pose> preA, Keyframe<Pose> a, Keyframe<Pose> b, Keyframe<Pose> postB, IInterp interpolation, float x)
    {
        if (a.curves.hasTiming())
        {
            float progress = (float) a.curves.sampleTiming(a.getInterpolation(), x);

            Pose result = this.interpolate(a.getValue(), a.getValue(), b.getValue(), b.getValue(), Interpolations.LINEAR, progress);

            for (String bone : this.keys)
            {
                result.get(bone).visible = x < 1F ? a.getValue().get(bone).visible : b.getValue().get(bone).visible;
                result.get(bone).copyTexture(x < 1F ? a.getValue().get(bone) : b.getValue().get(bone));
            }

            return result;
        }

        Pose result = this.interpolate(preA.getValue(), a.getValue(), b.getValue(), postB.getValue(), interpolation, x);

        if (!a.curves.isEmpty())
        {
            for (String bone : this.keys)
            {
                TransformCurveComponent.apply(a.curves, bone, a.getValue().get(bone), b.getValue().get(bone), result.get(bone), x);
            }
        }

        return result;
    }

    @Override
    public Pose interpolate(Pose preA, Pose a, Pose b, Pose postB, IInterp interpolation, float x)
    {
        this.keys.clear();

        if (preA != a && preA != null) this.keys.addAll(preA.transforms.keySet());
        if (a != null) this.keys.addAll(a.transforms.keySet());
        if (b != null) this.keys.addAll(b.transforms.keySet());
        if (postB != b && postB != null) this.keys.addAll(postB.transforms.keySet());

        for (PoseTransform value : this.i.transforms.values())
        {
            value.identity();
        }

        for (String key : this.keys)
        {
            Transform transform = this.i.get(key);
            Transform preATransform = preA.get(key);
            Transform aTransform = a.get(key);
            Transform bTransform = b.get(key);
            Transform postBTransform = postB.get(key);

            transform.lerp(preATransform, aTransform, bTransform, postBTransform, interpolation, x);
        }

        return this.i;
    }

    /**
     * <p><b>Partial overlay provider:</b> only transform <em>mask</em> channel ids
     * (T/R/S/P × axes). Bone selection and additive apply stay on the Replay
     * binding + {@code ModifierTransformShakeApply} — do <em>not</em> treat this
     * as a template for full per-bone {@link #readOverlayChannel}/
     * {@link #writeOverlayChannel} (defaults no-op).
     */
    @Override
    public List<String> listOverlayChannels(Object value)
    {
        return KeyframeOverlayChannels.POSE_TRANSFORM_IDS;
    }

    @Override
    public List<String> defaultOverlayChannels(Object value)
    {
        return KeyframeOverlayChannels.POSE_TRANSFORM_DEFAULT_IDS;
    }
}
