package mchorse.bbs_mod.utils.keyframes.factories;

import java.util.List;

/**
 * Shared Replay overlay helpers for single-channel numeric / bool factories.
 */
final class ScalarKeyframeOverlay
{
    private ScalarKeyframeOverlay()
    {
    }

    static List<String> channels()
    {
        return KeyframeOverlayChannels.SCALAR_IDS;
    }

    static boolean isScalarChannel(String channelId)
    {
        return KeyframeOverlayChannels.SCALAR.equals(channelId);
    }

    static float readNumber(Object value)
    {
        if (value instanceof Number number)
        {
            return number.floatValue();
        }

        if (value instanceof Boolean bool)
        {
            return bool ? 1F : 0F;
        }

        return 0F;
    }

    static Float writeFloat(float channelValue)
    {
        return channelValue;
    }

    static Double writeDouble(float channelValue)
    {
        return (double) channelValue;
    }

    static Integer writeInt(float channelValue)
    {
        return Math.round(channelValue);
    }

    static Long writeLong(float channelValue)
    {
        return (long) Math.round(channelValue);
    }

    static Boolean writeBool(float channelValue)
    {
        return channelValue >= KeyframeOverlayChannels.BOOL_THRESHOLD;
    }
}
