package mchorse.bbs_mod.utils.keyframes.factories;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.FloatType;
import mchorse.bbs_mod.utils.interps.IInterp;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.BezierUtils;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

import java.util.List;

public class FloatKeyframeFactory implements IKeyframeFactory<Float>
{
    @Override
    public Float fromData(BaseType data)
    {
        return data.isNumeric() ? data.asNumeric().floatValue() : 0F;
    }

    @Override
    public BaseType toData(Float value)
    {
        return new FloatType(value);
    }

    @Override
    public Float createEmpty()
    {
        return 0F;
    }

    @Override
    public Float copy(Float value)
    {
        return value;
    }

    @Override
    public Float interpolate(Keyframe<Float> preA, Keyframe<Float> a, Keyframe<Float> b, Keyframe<Float> postB, IInterp interpolation, float x)
    {
        if (interpolation.has(Interpolations.BEZIER))
        {
            return (float) BezierUtils.get(
                a.getValue(), b.getValue(),
                a.getTick(), b.getTick(),
                a.rx, a.ry,
                a.lx, a.ly,
                x
            );
        }

        return (float) NumericSplineSampling.sample(preA, a, b, postB, interpolation, x);
    }

    @Override
    public Float interpolate(Float preA, Float a, Float b, Float postB, IInterp interpolation, float x)
    {
        return (float) interpolation.interpolate(preA, a, b, postB, x);
    }

    @Override
    public double getY(Float value)
    {
        return value;
    }

    @Override
    public Object yToValue(double y)
    {
        return (float) y;
    }

    @Override
    public boolean supportsKeyframeOverlay()
    {
        return true;
    }

    @Override
    public List<String> listOverlayChannels(Object value)
    {
        return ScalarKeyframeOverlay.channels();
    }

    @Override
    public float readOverlayChannel(Object value, String channelId)
    {
        return ScalarKeyframeOverlay.isScalarChannel(channelId)
            ? ScalarKeyframeOverlay.readNumber(value)
            : 0F;
    }

    @Override
    public Object writeOverlayChannel(Object value, String channelId, float channelValue)
    {
        return ScalarKeyframeOverlay.isScalarChannel(channelId)
            ? ScalarKeyframeOverlay.writeFloat(channelValue)
            : value;
    }
}
