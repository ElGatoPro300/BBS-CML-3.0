package mchorse.bbs_mod.modifiers.constraint;

import mchorse.bbs_mod.forms.forms.PathForm;

import org.joml.Matrix4f;

/**
 * Lays a chain of bones over a path. It is not one pose but the ones of all its bones, which depend on each other, so the stage of the IK does it: for
 * anything that is not a bone it does nothing.
 *
 * @param chain   how many bones, from the last one up; 0 for all of them
 * @param keep    whether the chain starts where it is and the path comes to it, instead of going to the start of the path
 * @param stretch whether the bones change their length to end where the path does
 * @param sized   whether they are as thick as the size of the points
 * @param twist   how much the chain is turned around itself, in degrees
 * @param even    whether all of the bones that are stretched cover as much of the path, and not each one as its length
 * @param thickness how thick the stretched ones are
 */
public record SplineIkGoal(int chain, boolean keep, boolean stretch, boolean sized, float twist, boolean even, SplineThickness thickness) implements ConstraintGoal
{
    @Override
    public ConstraintPose solve(ConstraintPose own, Matrix4f target, PathForm path)
    {
        return null;
    }

    @Override
    public int getChain()
    {
        return this.chain;
    }
}
