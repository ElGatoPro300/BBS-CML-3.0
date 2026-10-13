package mchorse.bbs_mod.utils.keyframes.factories;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.DoubleType;
import mchorse.bbs_mod.utils.interps.IInterp;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.BezierUtils;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

import java.util.List;

public class DoubleKeyframeFactory implements IKeyframeFactory<Double>
{
    @Override
    public Double fromData(BaseType data)
    {
        return data.isNumeric() ? data.asNumeric().doubleValue() : 0D;
    }

    @Override
    public BaseType toData(Double value)
    {
        return new DoubleType(value);
    }

    @Override
    public Double createEmpty()
    {
        return 0D;
    }

    @Override
    public Double copy(Double value)
    {
        return value;
    }

    @Override
    public Double interpolate(Keyframe<Double> preA, Keyframe<Double> a, Keyframe<Double> b, Keyframe<Double> postB, IInterp interpolation, float x)
    {
        if (interpolation.has(Interpolations.BEZIER))
        {
            return BezierUtils.get(
                a.getValue(), b.getValue(),
                a.getTick(), b.getTick(),
                a.rx, a.ry,
                b.lx, b.ly,
                x
            );
        }

        return NumericSplineSampling.sample(preA, a, b, postB, interpolation, x);
    }

    @Override
    public Double interpolate(Double preA, Double a, Double b, Double postB, IInterp interpolation, float x)
    {
        return interpolation.interpolate(preA, a, b, postB, x);
    }

    @Override
    public double getY(Double value)
    {
        return value;
    }

    @Override
    public Object yToValue(double y)
    {
        return y;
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
            ? ScalarKeyframeOverlay.writeDouble(channelValue)
            : value;
    }
}
