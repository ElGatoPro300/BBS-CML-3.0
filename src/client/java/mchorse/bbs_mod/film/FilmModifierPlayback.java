package mchorse.bbs_mod.film;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;

import java.util.Objects;

/**
 * FILM_REPLAY entry: arms the form's {@link Form#modifierPlayback} for this
 * frame. The model renderer applies onto a pose copy (does not mutate stored pose).
 *
 * <p>Film entities hold a {@link mchorse.bbs_mod.forms.FormUtils#copy} of
 * {@code replay.form}. Timeline / inspector edits mutate the replay form, so this
 * path re-syncs the modifier stack onto the entity form before arming playback.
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

        Form source = replay.form.get();

        if (source != null && source != form)
        {
            syncModifiers(form, source);
        }

        form.modifierPlayback.set(
            ModifierKeyframeContext.FILM_REPLAY,
            replay.modifierKeyframes,
            tick
        );
    }

    private static void syncModifiers(Form target, Form source)
    {
        BaseType sourceData = source.modifiers.toData();

        if (Objects.equals(target.modifiers.toData(), sourceData))
        {
            return;
        }

        target.modifiers.fromData(sourceData);
    }
}
