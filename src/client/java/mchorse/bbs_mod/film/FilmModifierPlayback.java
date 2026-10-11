package mchorse.bbs_mod.film;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;

import java.util.Objects;

/**
 * FILM_REPLAY entry: arms the form's {@link Form#modifierPlayback} for this
 * frame. Context-only modifiers are evaluated from
 * {@link Replay#contextModifiers} (source) — they are never written onto the
 * entity form copy. Form-owned slots are still synced so the entity copy
 * matches {@code replay.form}.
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
            syncFormModifiers(form, source);
        }

        form.modifierPlayback.set(
            ModifierKeyframeContext.FILM_REPLAY,
            replay.modifierKeyframes,
            tick,
            replay.contextModifiers
        );
    }

    private static void syncFormModifiers(Form target, Form source)
    {
        BaseType sourceData = source.modifiers.toData();

        if (Objects.equals(target.modifiers.toData(), sourceData))
        {
            return;
        }

        target.modifiers.fromData(sourceData);
    }
}
