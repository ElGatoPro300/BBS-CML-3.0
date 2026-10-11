package mchorse.bbs_mod.film;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;

import java.util.Objects;

/**
 * FILM_REPLAY entry: arms the form's {@link Form#modifierPlayback} for this
 * frame. Context-only modifiers are evaluated from
 * {@link Replay#contextModifiers} (source) — they are never written onto the
 * entity form copy. Form-owned slots are still synced so the entity copy
 * matches {@code replay.form}.
 *
 * <p>Each properties pass should {@link #clearTree(Form)} all tracked forms
 * before re-arming active replays so skipped/paused entities leave no stale
 * {@code FILM_REPLAY} frame.
 */
public final class FilmModifierPlayback
{
    private FilmModifierPlayback()
    {
    }

    /**
     * Clears {@link Form#modifierPlayback} on {@code form} and every nested
     * body-part form. Safe for {@code null}.
     */
    public static void clearTree(Form form)
    {
        if (form == null)
        {
            return;
        }

        form.modifierPlayback.clear();

        for (BodyPart part : form.parts.getAllTyped())
        {
            clearTree(part.getForm());
        }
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
