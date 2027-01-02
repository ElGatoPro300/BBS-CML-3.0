package mchorse.bbs_mod.modifiers.types.constraint;

import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.constraint.ConstraintMember;
import mchorse.bbs_mod.modifiers.constraint.ConstraintModifier;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.types.color.ReplayChoice;

import java.util.List;

/**
 * The target of a constraint as it is chosen: a part of another replay, or one of the same form. The second one is kept without a replay and from the
 * form the constraint is in ({@link ConstraintMember}); here it is always from the root of the form.
 *
 * @param replay {@code null} for the same form, and for a replay that is not there any more
 * @param form   the root of the form of the target, or {@code null}
 * @param member from that root
 * @param own    whether it is in the same form
 */
public record TargetChoice(Replay replay, Form form, String member, boolean own)
{
    /** @param owner the form whose stack the constraint is in; the root for the ones of a film */
    public static TargetChoice of(Film film, Form owner, String uid, String member)
    {
        if (!uid.isEmpty())
        {
            Replay replay = ReplayChoice.find(film, uid);

            return new TargetChoice(replay, replay == null ? null : replay.form.get(), member, false);
        }

        if (member.isEmpty() || owner == null)
        {
            return new TargetChoice(null, null, "", false);
        }

        String path = ConstraintMember.toRoot(FormUtils.getPath(owner), member);

        return new TargetChoice(null, ConstraintMember.getRoot(owner), path == null ? member : path, true);
    }

    /** How a part of the same form is kept. */
    public static String keep(Form owner, String member)
    {
        return ConstraintMember.fromRoot(FormUtils.getPath(owner), member);
    }

    /** The form of a tree whose stack has a modifier, or the root for one that is not in the tree: the stack of a film is of the root. */
    public static Form findOwner(Form root, String instance)
    {
        Form owner = root == null ? null : search(root, instance);

        return owner == null ? root : owner;
    }

    /** The constraint of a replay with an id, from the list of its form, of some of its body parts or of the film; {@code null} for none. */
    public static ConstraintModifier findConstraint(Replay replay, String instance)
    {
        Form owner = replay == null ? null : findOwner(replay.form.get(), instance);

        if (owner == null)
        {
            return null;
        }

        for (ModifierStack stack : List.of(owner.modifiers, replay.contextModifiers))
        {
            if (stack.findByInstanceId(instance) instanceof ConstraintModifier constraint)
            {
                return constraint;
            }
        }

        return null;
    }

    private static Form search(Form form, String instance)
    {
        for (Modifier modifier : form.modifiers.getAllTyped())
        {
            if (modifier.instanceId.get().equals(instance))
            {
                return form;
            }
        }

        for (BodyPart part : form.parts.getAllTyped())
        {
            Form owner = part.getForm() == null ? null : search(part.getForm(), instance);

            if (owner != null)
            {
                return owner;
            }
        }

        return null;
    }
}
