package mchorse.bbs_mod.modifiers.ui;

import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.states.AnimationState;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIContext;

/**
 * Clears / queries modifier keyframe channels when a form modifier instance is
 * removed. Touches open film replays and every animation state on the form.
 *
 * <p>Film lookup is by {@code instanceId} (not {@code Form} identity) because
 * the form editor works on a {@code FormUtils.copy} while keys live on the
 * replay attached to the original form reference.
 */
public final class ModifierKeyframeUiCleanup
{
    private ModifierKeyframeUiCleanup()
    {
    }

    /**
     * {@code true} if any animation state or open film replay still has
     * non-empty keyframe channels for this modifier instance (any param).
     */
    public static boolean hasKeysForModifier(UIContext context, Form form, Modifier modifier)
    {
        if (form == null || modifier == null)
        {
            return false;
        }

        String instanceId = modifier.instanceId.get();

        if (instanceId == null || instanceId.isEmpty())
        {
            return false;
        }

        for (AnimationState state : form.states.getList())
        {
            if (state.modifierKeyframes.hasNonEmptyChannelsForInstance(instanceId))
            {
                return true;
            }
        }

        return hasKeysOnOpenFilms(context, instanceId);
    }

    public static void removeChannelsForModifier(UIContext context, Form form, Modifier modifier)
    {
        if (form == null || modifier == null)
        {
            return;
        }

        String instanceId = modifier.instanceId.get();

        if (instanceId == null || instanceId.isEmpty())
        {
            return;
        }

        for (AnimationState state : form.states.getList())
        {
            state.modifierKeyframes.removeChannelsForInstance(instanceId);
        }

        removeChannelsOnOpenFilms(context, instanceId);
    }

    private static boolean hasKeysOnOpenFilms(UIContext context, String instanceId)
    {
        if (context == null || context.menu == null || context.menu.main == null)
        {
            return false;
        }

        for (UIFilmPanel filmPanel : context.menu.main.getChildren(UIFilmPanel.class))
        {
            Film film = filmPanel.getData();

            if (film == null)
            {
                continue;
            }

            for (Replay replay : film.replays.getList())
            {
                if (replay.modifierKeyframes.hasNonEmptyChannelsForInstance(instanceId))
                {
                    return true;
                }
            }
        }

        return false;
    }

    private static void removeChannelsOnOpenFilms(UIContext context, String instanceId)
    {
        if (context == null || context.menu == null || context.menu.main == null)
        {
            return;
        }

        for (UIFilmPanel filmPanel : context.menu.main.getChildren(UIFilmPanel.class))
        {
            Film film = filmPanel.getData();

            if (film == null)
            {
                continue;
            }

            for (Replay replay : film.replays.getList())
            {
                replay.modifierKeyframes.removeChannelsForInstance(instanceId);
            }
        }
    }
}
