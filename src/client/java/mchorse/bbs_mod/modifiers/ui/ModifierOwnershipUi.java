package mchorse.bbs_mod.modifiers.ui;

import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.states.AnimationState;
import mchorse.bbs_mod.modifiers.ModifierOwnershipTransfer;
import mchorse.bbs_mod.modifiers.ModifierOwnershipTransfer.PromoteTarget;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIContext;

import java.util.ArrayList;
import java.util.List;

/**
 * Client enumeration of keyed film/state contexts for ownership promote (4j).
 *
 * <p>Film matching is by {@code instanceId} keys, not {@code Form} identity:
 * {@link mchorse.bbs_mod.ui.forms.editors.UIFormEditor#edit} copies the form, so
 * {@code replay.form.get() == editorForm} is almost never true while editing.
 */
public final class ModifierOwnershipUi
{
    private ModifierOwnershipUi()
    {
    }

    /**
     * Every animation state on the (possibly copied) form and every open-film
     * replay that still has non-empty channels for this instance — any param
     * track (compact or expanded).
     */
    public static List<PromoteTarget> collectKeyedPromoteTargets(UIContext context, Form form, Modifier modifier)
    {
        List<PromoteTarget> targets = new ArrayList<>();

        if (form == null || modifier == null)
        {
            return targets;
        }

        String instanceId = modifier.instanceId.get();

        if (instanceId == null || instanceId.isEmpty())
        {
            return targets;
        }

        for (AnimationState state : form.states.getList())
        {
            if (state.modifierKeyframes.hasNonEmptyChannelsForInstance(instanceId))
            {
                targets.add(new PromoteTarget(state.contextModifiers, state.modifierKeyframes));
            }
        }

        if (context == null || context.menu == null || context.menu.main == null)
        {
            return targets;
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
                    targets.add(new PromoteTarget(replay.contextModifiers, replay.modifierKeyframes));
                }
            }
        }

        return targets;
    }

    /**
     * Promote form → keyed contexts when keys exist; otherwise hard-remove.
     *
     * @return {@code true} if the modifier left the form stack
     */
    public static boolean removeOrPromoteFromForm(UIContext context, Form form, Modifier modifier)
    {
        if (form == null || modifier == null)
        {
            return false;
        }

        String instanceId = modifier.instanceId.get();
        List<PromoteTarget> targets = collectKeyedPromoteTargets(context, form, modifier);

        if (!targets.isEmpty())
        {
            boolean promoted = ModifierOwnershipTransfer.promoteFormToContexts(form, modifier, targets);

            if (promoted)
            {
                /* Editor edits a FormUtils.copy; strip the same instanceId from
                 * live replay forms so the timeline drops MORPH immediately and
                 * does not double-apply form+context until the palette finishes. */
                stripInstanceFromOpenReplayForms(context, instanceId);
            }

            return promoted;
        }

        form.modifiers.removeModifier(modifier);
        stripInstanceFromOpenReplayForms(context, instanceId);
        ModifierKeyframeUiCleanup.removeChannelsForModifier(context, form, modifier);

        return true;
    }

    private static void stripInstanceFromOpenReplayForms(UIContext context, String instanceId)
    {
        if (context == null || context.menu == null || context.menu.main == null
            || instanceId == null || instanceId.isEmpty())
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
                Form replayForm = replay.form.get();

                if (replayForm == null)
                {
                    continue;
                }

                Modifier live = replayForm.modifiers.findByInstanceId(instanceId);

                if (live != null)
                {
                    replayForm.modifiers.removeModifier(live);
                }
            }
        }
    }
}
