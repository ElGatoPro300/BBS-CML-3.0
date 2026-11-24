package mchorse.bbs_mod.modifiers.trail;

import mchorse.bbs_mod.utils.interps.IInterp;
import mchorse.bbs_mod.utils.interps.InterpContext;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

/**
 * The curve of a Trail transition: either an interpolation (any of the
 * clips' interpolations, with their arguments) or a keyframed curve, like the
 * envelope of the clips. The keyframed curve is drawn over the progress in
 * percent (x from 0 to 100) with the factor as y. Zero-UI.
 */
public final class TrailTransitionCurve implements IInterp
{
    /** Width of the keyframed curve: x runs from 0 to this value. */
    public static final double CHANNEL_WIDTH = 100D;

    private final IInterp interpolation;
    private final KeyframeChannel<Double> channel;

    private TrailTransitionCurve(IInterp interpolation, KeyframeChannel<Double> channel)
    {
        this.interpolation = interpolation;
        this.channel = channel;
    }

    /**
     * @param channel the keyframed curve to use instead of the interpolation, or {@code null}
     */
    public static IInterp of(IInterp interpolation, KeyframeChannel<Double> channel)
    {
        if (channel == null || channel.isEmpty())
        {
            return interpolation;
        }

        return new TrailTransitionCurve(interpolation, channel);
    }

    @Override
    public double interpolate(InterpContext context)
    {
        double progress = Math.max(0D, Math.min(1D, context.x));
        double value = this.channel.interpolate((float) (progress * CHANNEL_WIDTH)).doubleValue();

        return context.a + (context.b - context.a) * value;
    }

    @Override
    public String getKey()
    {
        return "trail_transition";
    }

    @Override
    public int getKeyCode()
    {
        return 0;
    }
}
