package mchorse.bbs_mod.utils.keyframes.curves;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.settings.values.base.BaseValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.utils.interps.InterpContext;
import mchorse.bbs_mod.utils.interps.Interpolation;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;

/** Dynamic channels belong to their keyframe, including copy and undo snapshots. */
public class KeyframeCurves extends ValueGroup
{
    private static String channelId(String bone, TransformCurveComponent component)
    {
        return prefix(bone) + component.name();
    }

    static String prefix(String bone)
    {
        if (bone.isEmpty()) return "_";

        String encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(bone.getBytes(StandardCharsets.UTF_8));

        return encoded + "_";
    }

    public KeyframeCurves()
    {
        super("curves");
    }

    public KeyframeTimingCurve findTiming()
    {
        return (KeyframeTimingCurve) this.get("timing");
    }

    public KeyframeTimingCurve getOrCreateTiming()
    {
        KeyframeTimingCurve curve = this.findTiming();

        if (curve == null)
        {
            curve = new KeyframeTimingCurve("timing");
            this.add(curve);
        }

        return curve;
    }

    public boolean hasTiming()
    {
        KeyframeTimingCurve curve = this.findTiming();

        return curve != null && curve.enabled.get();
    }

    public double sampleTiming(Interpolation interpolation, float x)
    {
        if (this.hasTiming()) return this.findTiming().sample(x);

        return interpolation.interpolate(new InterpContext().set(0D, 0D, 1D, 1D, x));
    }

    public KeyframeTimingCurve find(String bone, TransformCurveComponent component)
    {
        return this.findEncoded(prefix(bone), component);
    }

    KeyframeTimingCurve findEncoded(String prefix, TransformCurveComponent component)
    {
        return (KeyframeTimingCurve) this.get(prefix + component.name());
    }

    public KeyframeTimingCurve getOrCreate(String bone, TransformCurveComponent component)
    {
        String id = channelId(bone, component);
        KeyframeTimingCurve curve = (KeyframeTimingCurve) this.get(id);

        if (curve == null)
        {
            curve = new KeyframeTimingCurve(id);
            this.add(curve);
        }

        return curve;
    }

    @Override
    public void copy(BaseValueGroup group)
    {
        if (group == this) return;

        this.fromData(group.toData());
    }

    @Override
    public void fromData(BaseType data)
    {
        this.removeAll();

        if (!data.isMap()) return;

        for (Map.Entry<String, BaseType> entry : data.asMap())
        {
            if (!entry.getValue().isMap()) continue;

            KeyframeTimingCurve curve = new KeyframeTimingCurve(entry.getKey());

            this.add(curve);
            curve.fromData(entry.getValue());
        }
    }
}
