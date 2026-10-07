package mchorse.bbs_mod.film;

import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.runtime.ModifierPosePlayback;

/**
 * FILM_REPLAY playback entry: after form properties are applied for a tick,
 * resolve modifier keyframes from the <em>replay</em> map only.
 * Never reads {@code AnimationState.modifierKeyframes}.
 */
public final class FilmModifierPlayback
{
    private FilmModifierPlayback()
    {
    }

    /**
     * Apply enabled Shake modifiers for {@code tick} onto {@code form}'s pose
     * using {@code replay.modifierKeyframes}.
     */
    public static void apply(Form form, Replay replay, float tick)
    {
        if (replay == null)
        {
            return;
        }

        ModifierPosePlayback.apply(
            form,
            ModifierKeyframeContext.FILM_REPLAY,
            replay.modifierKeyframes,
            tick
        );
    }
}
