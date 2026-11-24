package mchorse.bbs_mod.modifiers.effects;

import mchorse.bbs_mod.forms.forms.Form;

/**
 * Capability of a modifier that changes replay or clip channels. The overlay
 * walks run it, in stack order, for whichever of the three overlays they are
 * computing; a modifier implements the ones it takes part in (the others keep
 * their default and contribute nothing).
 *
 * <p>A numeric channel is <b>folded</b> through the stack: each modifier receives the value the ones before it left and returns the
 * new one. A modifier that only adds implements the delta (the default fold adds it); one that sets or mixes the value (Replace)
 * implements the fold itself.</p>
 */
public interface IChannelModifier
{
    /** Overlays the runtime values of the form's properties (replay form-value bindings). */
    default void overlayFormProperties(Form form, ModifierEnv env)
    {
    }

    /** What this modifier adds to a numeric replay track (position, angles, sticks). */
    default double replayTrackDelta(String trackId, ModifierEnv env)
    {
        return 0D;
    }

    /** The value of a numeric replay track after this modifier, given the value the modifiers before it left. */
    default double applyReplayTrack(String trackId, double value, ModifierEnv env)
    {
        return value + this.replayTrackDelta(trackId, env);
    }

    /** What this modifier adds to a numeric channel of a clip. */
    default double clipTrackDelta(String clipUid, String trackId, ModifierEnv env)
    {
        return 0D;
    }

    /** The value of a numeric channel of a clip after this modifier, given the value the modifiers before it left. */
    default double applyClipTrack(String clipUid, String trackId, double value, ModifierEnv env)
    {
        return value + this.clipTrackDelta(clipUid, trackId, env);
    }
}
