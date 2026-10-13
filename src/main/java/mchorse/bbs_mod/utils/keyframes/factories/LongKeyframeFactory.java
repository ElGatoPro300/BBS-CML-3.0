package mchorse.bbs_mod.utils.keyframes.factories;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.LongType;
import mchorse.bbs_mod.utils.interps.IInterp;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.BezierUtils;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

import java.util.List;

public class LongKeyframeFactory implements IKeyframeFactory<Long>
{
    @Override
    public Long fromData(BaseType data)
    {
        return data.isNumeric() ? data.asNumeric().longValue() : 0L;
    }

    @Override
    public BaseType toData(Long value)
    {
        return new LongType(value);
    }

    @Override
    public Long createEmpty()
    {
        return 0L;
    }

    @Override
    public Long copy(Long value)
    {
        return value;
    }

    @Override
    public Long interpolate(Keyframe<Long> preA, Keyframe<Long> a, Keyframe<Long> b, Keyframe<Long> postB, IInterp interpolation, float x)
    {
        if (interpolation.has(Interpolations.BEZIER))
        {
            return (long) BezierUtils.get(
                a.getValue(), b.getValue(),
                a.getTick(), b.getTick(),
                a.rx, a.ry,
                a.lx, a.ly,
                x
            );
        }

        return IKeyframeFactory.super.interpolate(preA, a, b, postB, interpolation, x);
    }

    @Override
    public Long interpolate(Long preA, Long a, Long b, Long postB, IInterp interpolation, float x)
    {
        return (long) interpolation.interpolate(preA, a, b, postB, x);
    }

    @Override
    public double getY(Long value)
    {
        return value;
    }

    @Override
    public Object yToValue(double y)
    {
        return (long) y;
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
            ? ScalarKeyframeOverlay.writeLong(channelValue)
            : value;
    }
}
