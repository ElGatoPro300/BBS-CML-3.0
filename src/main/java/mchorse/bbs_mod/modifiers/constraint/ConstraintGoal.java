package mchorse.bbs_mod.modifiers.constraint;

import mchorse.bbs_mod.forms.forms.PathForm;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.function.Supplier;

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

    /** Whether it does nothing without a target. */
    default boolean needsTarget()
    {
        return true;
    }

    /** Whether it reads more than where its target is: the stages work out the space only for the ones that do. */
    default boolean readsSpace()
    {
        return false;
    }

    /** The same as the other one, for a goal that reads the space. */
    default ConstraintPose solve(ConstraintPose own, ConstraintSpace space)
    {
        return null;
    }

    /** The offset that leaves what is constrained where it is, or {@code null} when it has none. */
    default Vector3f getKept(ConstraintPose own, ConstraintSpace space)
    {
        return null;
    }

    /** How far along the bone of its target it goes, from 0 where the bone starts to 1 where it ends. */
    default float getAlong()
    {
        return 0F;
    }

    /**
     * Takes the place of a target along its bone.
     *
     * @param tail from where the bone starts to where it ends, in the axes of the target, asked for only when it is needed; {@code null} when it is no bone
     */
    default Matrix4f reach(Matrix4f target, Supplier<Vector3f> tail)
    {
        Vector3f end = this.getAlong() == 0F ? null : tail.get();

        return end == null ? target : new Matrix4f(target).translate(new Vector3f(end).mul(this.getAlong()));
    }

    /** How many bones it moves, from the one it is on up; 0 for all of them, up to the first one of the model. */
    default int getChain()
    {
        return 1;
    }
}
