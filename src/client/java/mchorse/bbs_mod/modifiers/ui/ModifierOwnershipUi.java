package mchorse.bbs_mod.modifiers.ui;

import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.states.AnimationState;
import mchorse.bbs_mod.modifiers.ModifierBodyPartPromotion;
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
     * Explicit "Move to film": the modifier leaves the form and is cloned (same
     * instance id, keys kept) into the current context and every keyed one,
     * anchored so it keeps its visual position.
     *
     * @return {@code true} if the modifier left the form stack
     */
    public static boolean moveFormToContexts(UIContext context, Form form, Modifier modifier, PromoteTarget current)
    {
        if (form == null || modifier == null || current == null || current.contextStack() == null)
        {
            return false;
        }

        List<PromoteTarget> targets = collectKeyedPromoteTargets(context, form, modifier);

        targets.removeIf((target) -> target.contextStack() == current.contextStack());
        targets.add(0, current);

        if (!ModifierOwnershipTransfer.promoteFormToContexts(form, modifier, targets))
        {
            return false;
        }

        stripInstanceFromOpenReplayForms(context, modifier.instanceId.get());

        return true;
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

    /**
     * Explicit "Move to film/state" for a modifier stored in a nested body-part
     * form: retargeted clone (same instance id, keys kept) into the current
     * context and every keyed one, then removed from the nested form.
     */
    public static ModifierBodyPartPromotion.Result moveNestedToContexts(
        UIContext context,
        Form root,
        Form owner,
        String prefix,
        Modifier modifier,
        PromoteTarget current
    )
    {
        if (root == null || owner == null || modifier == null || current == null
            || current.contextStack() == null || !ModifierBodyPartPromotion.canRetarget(modifier))
        {
            return ModifierBodyPartPromotion.Result.NONE;
        }

        List<PromoteTarget> targets = collectKeyedPromoteTargets(context, root, modifier);

        targets.removeIf((target) -> target.contextStack() == current.contextStack());
        targets.add(0, current);

        ModifierBodyPartPromotion.Result result = ModifierBodyPartPromotion.promote(owner, prefix, modifier, targets);

        if (result != ModifierBodyPartPromotion.Result.NONE)
        {
            stripInstanceFromOpenReplayForms(context, modifier.instanceId.get());
        }

        return result;
    }

    /**
     * Removes a modifier stored in a nested body-part form. With keys it is
     * promoted to the keyed contexts, retargeted to the body part; Replay / Clip
     * scope cannot be retargeted yet, so those are removed together with their
     * keys.
     *
     * @param root   replay root form
     * @param prefix body-part chain from {@code root} to {@code owner}
     */
    public static ModifierBodyPartPromotion.Result removeOrPromoteNested(
        UIContext context,
        Form root,
        Form owner,
        String prefix,
        Modifier modifier
    )
    {
        if (root == null || owner == null || modifier == null)
        {
            return ModifierBodyPartPromotion.Result.NONE;
        }

        String instanceId = modifier.instanceId.get();
        List<PromoteTarget> targets = collectKeyedPromoteTargets(context, root, modifier);

        if (!targets.isEmpty() && ModifierBodyPartPromotion.canRetarget(modifier))
        {
            ModifierBodyPartPromotion.Result result = ModifierBodyPartPromotion.promote(owner, prefix, modifier, targets);

            if (result != ModifierBodyPartPromotion.Result.NONE)
            {
                stripInstanceFromOpenReplayForms(context, instanceId);

                return result;
            }
        }

        owner.modifiers.removeModifier(modifier);
        stripInstanceFromOpenReplayForms(context, instanceId);
        ModifierKeyframeUiCleanup.removeChannelsForModifier(context, root, modifier);

        return ModifierBodyPartPromotion.Result.NONE;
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

                stripInstance(replayForm, instanceId);
            }
        }
    }

    /** Removes the instance from every form of the tree (root or nested). */
    private static void stripInstance(Form form, String instanceId)
    {
        Modifier live = form.modifiers.findByInstanceId(instanceId);

        if (live != null)
        {
            form.modifiers.removeModifier(live);
        }

        for (BodyPart part : form.parts.getAllTyped())
        {
            if (part.getForm() != null)
            {
                stripInstance(part.getForm(), instanceId);
            }
        }
    }
}
