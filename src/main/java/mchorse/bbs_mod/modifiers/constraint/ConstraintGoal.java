package mchorse.bbs_mod.modifiers.constraint;

import mchorse.bbs_mod.forms.forms.PathForm;

import org.joml.Matrix4f;

/** The maths of a constraint, the same for a whole replay, a body part and a bone. */
@FunctionalInterface
public interface ConstraintGoal
{
    /**
     * @param own    where what is constrained is, after what goes before in the list
     * @param target where its target is, in the same axes
     * @param path   the target when it is a path, or {@code null}
     * @return what all of the constraint would do, or {@code null} when it cannot be known
     */
    ConstraintPose solve(ConstraintPose own, Matrix4f target, PathForm path);

    /** How many bones it moves, from the one it is on up; 0 for all of them, up to the first one of the model. */
    default int getChain()
    {
        return 1;
    }
}
