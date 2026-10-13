package mchorse.bbs_mod.utils.keyframes.factories;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ByteType;
import mchorse.bbs_mod.utils.interps.IInterp;

import java.util.List;

public class BooleanKeyframeFactory implements IKeyframeFactory<Boolean>
{
    @Override
    public Boolean fromData(BaseType data)
    {
        return data.isNumeric() && data.asNumeric().boolValue();
    }

    @Override
    public BaseType toData(Boolean value)
    {
        return new ByteType(value);
    }

    @Override
    public Boolean createEmpty()
    {
        return false;
    }

    @Override
    public Boolean copy(Boolean value)
    {
        return value;
    }

    @Override
    public Boolean interpolate(Boolean preA, Boolean a, Boolean b, Boolean postB, IInterp interpolation, float x)
    {
        return a;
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
            ? ScalarKeyframeOverlay.writeBool(channelValue)
            : value;
    }
}
