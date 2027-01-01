package mchorse.bbs_mod.modifiers.constraint;

import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.modifiers.constraint.ConstraintTarget.Status;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * A constraint on a body part or a bone, with its place in the tree.
 *
 * @param form    the one it is on, or the one of its bone
 * @param moved   what it is on
 * @param problem why it can do nothing whatever its target is, or {@code null}
 */
public record ConstraintNode(Form form, LimbConstraint constraint, String moved, Status problem)
{
    /** All the ones of a tree that have a target. */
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

            constraints.base().forEach((constraint) -> nodes.add(new ConstraintNode(form, constraint, ConstraintMember.moved(path, ""), image)));
            constraints.bones().stream().filter((constraint) -> constraint.goal().needsTarget()).forEach((constraint) -> nodes.add(
                new ConstraintNode(form, constraint, ConstraintMember.moved(path, constraint.bone()), image == null && !(form instanceof ModelForm) ? Status.BONE : image)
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

    /** The first of what it moves, which takes all the rest with it: for a chain, the bone it starts at. */
    public String top(ConstraintMember.BoneParents parents)
    {
        String bone = this.constraint.bone();

        for (int i = 1; !bone.isEmpty() && i != this.constraint.goal().getChain(); i++)
        {
            String parent = parents.getParent(this.form, bone);

            if (parent == null || parent.isEmpty())
            {
                break;
            }

            bone = parent;
        }

        return ConstraintMember.moved(FormUtils.getPath(this.form), bone);
    }

    public boolean needsPath()
    {
        return this.constraint.source() instanceof ConstraintModifier modifier && modifier.needsPath();
    }

    /** What its form says about a target, or {@code null} when the constraint does not ask for it. */
    public ConstraintReading read(Supplier<ConstraintReading> reading)
    {
        return this.constraint.goal().readsSpace() ? reading.get() : null;
    }

    public ConstraintTargets.Key key()
    {
        return new ConstraintTargets.Key(this.constraint.source().instanceId.get(), this.moved);
    }
}
