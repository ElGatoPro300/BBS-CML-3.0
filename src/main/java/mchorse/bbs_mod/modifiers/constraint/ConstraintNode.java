package mchorse.bbs_mod.modifiers.constraint;

import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.modifiers.constraint.ConstraintTarget.Status;

import java.util.ArrayList;
import java.util.List;

/**
 * A constraint on a body part or a bone, with its place in the tree.
 *
 * @param moved   what it moves
 * @param problem why it can do nothing whatever its target is, or {@code null}
 */
public record ConstraintNode(LimbConstraint constraint, String moved, Status problem)
{
    /** All the ones of a tree. */
    public static List<ConstraintNode> of(Form root, float live)
    {
        List<ConstraintNode> nodes = new ArrayList<>();

        if (LimbConstraints.hasAny(root))
        {
            collect(root, live, nodes);
        }

        return nodes;
    }

    private static void collect(Form form, float live, List<ConstraintNode> nodes)
    {
        LimbConstraints constraints = LimbConstraints.of(form, live);

        if (constraints != LimbConstraints.NONE)
        {
            String path = FormUtils.getPath(form);
            Status image = ConstraintMember.isInImage(form) ? Status.IMAGE : null;

            constraints.base().forEach((constraint) -> nodes.add(new ConstraintNode(constraint, ConstraintMember.moved(path, ""), image)));
            constraints.bones().forEach((constraint) -> nodes.add(
                new ConstraintNode(constraint, ConstraintMember.moved(path, constraint.bone()), image == null && !(form instanceof ModelForm) ? Status.BONE : image)
            ));
        }

        for (BodyPart part : form.parts.getAllTyped())
        {
            if (part.getForm() != null)
            {
                collect(part.getForm(), live, nodes);
            }
        }
    }

    public ConstraintTargets.Key key()
    {
        return new ConstraintTargets.Key(this.constraint.source().instanceId.get(), this.moved);
    }
}
