package mchorse.bbs_mod.film;

import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;

/**
 * FILM_REPLAY entry: arms the form's {@link Form#modifierPlayback} for this
 * frame. The model renderer applies onto a pose copy (does not mutate stored pose).
 */
public final class FilmModifierPlayback
{
    private FilmModifierPlayback()
    {
    }

    public static void apply(Form form, Replay replay, float tick)
    {
        if (form == null || replay == null)
        {
            return;
        }

        form.modifierPlayback.set(
            ModifierKeyframeContext.FILM_REPLAY,
            replay.modifierKeyframes,
            tick
        );
    }
}
