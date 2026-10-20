package mchorse.bbs_mod.modifiers.effects;

import mchorse.bbs_mod.forms.forms.Form;

/**
 * Capability of a modifier that adds to replay or clip channels. The overlay
 * walks run it, in stack order, for whichever of the three overlays they are
 * computing; a modifier implements the ones it takes part in (the others keep
 * their default and contribute nothing).
 */
public interface IChannelModifier
{
    /** Overlays the runtime values of the form's properties (replay form-value bindings). */
    default void overlayFormProperties(Form form, ModifierEnv env)
    {
    }

    /**
     * What this modifier adds to a numeric replay track (position, angles,
     * sticks); the walk sums the answers of the stack.
     */
    default double replayTrackDelta(String trackId, ModifierEnv env)
    {
        return 0D;
    }

    /** What this modifier adds to a numeric channel of a clip. */
    default double clipTrackDelta(String clipUid, String trackId, ModifierEnv env)
    {
        return 0D;
    }
}
