package mchorse.bbs_mod.modifiers.constraint;

import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.states.AnimationState;
import mchorse.bbs_mod.forms.states.StateParts;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Keeps what the constraints of a form have as a target in the same form, and the tracks of its animation states, while its body parts change places. A body
 * part is known by where it is among the others, so one that goes up, down or away would leave them with another one.
 */
public final class KeptTargets
{
    /**
     * @param owner  the form whose stack has the constraint
     * @param member as it is kept now
     * @param form   the body part of the target, or the one that has its bone
     * @param bone   empty for the body part itself
     */
    private record Target(Form owner, String member, Form form, String bone, Consumer<String> write)
    {}

    private final Form root;
    private final List<Target> targets = new ArrayList<>();

    private KeptTargets(Form root)
    {
        this.root = root;
    }

    /** @param change moves or takes out body parts of the tree */
    public static void keep(Form root, Runnable change)
    {
        KeptTargets kept = new KeptTargets(root);
        StateParts states = new StateParts(root);

        if (root != null)
        {
            kept.collect(root);
        }

        change.run();
        kept.targets.forEach(kept::write);
        states.follow();
    }

    private void collect(Form form)
    {
        for (Modifier modifier : form.modifiers.getAllTyped())
        {
            if (modifier instanceof ConstraintModifier constraint)
            {
                this.addStored(form, constraint);
                this.collectStates(this.root, form, constraint);
            }
        }

        /* A state can have constraints of its own */
        for (AnimationState state : form.states.getAllTyped())
        {
            for (Modifier modifier : state.contextModifiers.getAllTyped())
            {
                if (modifier instanceof ConstraintModifier constraint)
                {
                    this.addStored(form, constraint);
                    this.collectTrack(state.modifierKeyframes, form, constraint);
                }
            }
        }

        for (BodyPart part : form.parts.getAllTyped())
        {
            if (part.getForm() != null)
            {
                this.collect(part.getForm());
            }
        }
    }

    private void addStored(Form owner, ConstraintModifier constraint)
    {
        if (constraint.targetReplay.get().isEmpty())
        {
            this.add(owner, constraint.targetMember.get(), constraint.targetMember::set);
        }
    }

    /** The animation states of any form of the tree can have keyframes for it. */
    private void collectStates(Form at, Form owner, ConstraintModifier constraint)
    {
        for (AnimationState state : at.states.getAllTyped())
        {
            this.collectTrack(state.modifierKeyframes, owner, constraint);
        }

        for (BodyPart part : at.parts.getAllTyped())
        {
            if (part.getForm() != null)
            {
                this.collectStates(part.getForm(), owner, constraint);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private void collectTrack(ModifierKeyframeMaps maps, Form owner, ConstraintModifier constraint)
    {
        KeyframeChannel<?> channel = maps.get(ModifierKeyframePaths.path(constraint.instanceId.get(), ConstraintModifier.TARGET_MEMBER));

        if (channel == null)
        {
            return;
        }

        for (Keyframe<?> keyframe : channel.getKeyframes())
        {
            boolean own = constraint.getText(ModifierKeyframeContext.ANIMATION_STATE, maps, keyframe.getTick(), constraint.targetReplay).isEmpty();

            if (own && keyframe.getValue() instanceof String member)
            {
                this.add(owner, member, (moved) -> ((Keyframe<String>) keyframe).setValue(moved, true));
            }
        }
    }

    private void add(Form owner, String member, Consumer<String> write)
    {
        String path = member.isEmpty() ? null : ConstraintMember.toRoot(FormUtils.getPath(owner), member);

        if (path != null)
        {
            Form form = ConstraintMember.findForm(this.root, path);
            String place = FormUtils.getPath(form);

            this.targets.add(new Target(owner, member, form, path.substring(Math.min(path.length(), place.isEmpty() ? 0 : place.length() + 1)), write));
        }
    }

    /** One whose target is gone is left without it, and not with the one that took its place. */
    private void write(Target target)
    {
        if (!this.isThere(target.owner()))
        {
            return;
        }

        String member = this.isThere(target.form())
            ? ConstraintMember.fromRoot(FormUtils.getPath(target.owner()), StringUtils.combinePaths(FormUtils.getPath(target.form()), target.bone()))
            : "";

        if (!member.equals(target.member()))
        {
            target.write().accept(member);
        }
    }

    private boolean isThere(Form form)
    {
        Form at = form;

        while (at != this.root)
        {
            if (!(at.getParent() instanceof BodyPart part) || part.getManager() == null || !has(part.getManager().getAllTyped(), part))
            {
                return false;
            }

            at = part.getManager().getOwner();
        }

        return true;
    }

    private static boolean has(List<BodyPart> parts, BodyPart part)
    {
        return parts.stream().anyMatch((other) -> other == part);
    }
}
