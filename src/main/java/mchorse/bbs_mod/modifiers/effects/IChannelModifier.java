package mchorse.bbs_mod.modifiers.effects;

/**
 * Capability of a modifier that adds to numeric replay or clip channels (the
 * position, angles and form properties of a replay, the channels of a clip).
 * The overlay walks run it in stack order and sum the deltas. The exact shape
 * may be refined in the phase that moves the Shake onto it.
 */
public interface IChannelModifier
{
    /**
     * @param channelId the channel, as the overlay names it
     * @param base      the value before this modifier
     * @return the amount this modifier adds (0 for none)
     */
    double channelDelta(String channelId, double base, ModifierEnv env);
}
