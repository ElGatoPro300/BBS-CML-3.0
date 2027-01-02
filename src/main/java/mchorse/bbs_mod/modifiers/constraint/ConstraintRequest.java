package mchorse.bbs_mod.modifiers.constraint;

import mchorse.bbs_mod.modifiers.model.Modifier;

/**
 * What one constraint asks for at a moment. Who applies it is the stage of what is constrained.
 *
 * @param source    the constraint, which tells what depends on itself
 * @param actor     the replay of the target, by its place in the film
 * @param member    the bone or the body part of the target, empty for the replay itself
 * @param influence how much of it, from 0 to 1
 * @param places    whether it changes where the actor is, so its shadow does not stay under its movement
 */
public record ConstraintRequest(Modifier source, int actor, String member, float influence, boolean places, ConstraintGoal goal)
{
    /** The target is not in the film. */
    public static final int NO_ACTOR = -1;
}
