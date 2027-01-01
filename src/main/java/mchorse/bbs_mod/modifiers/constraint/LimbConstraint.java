package mchorse.bbs_mod.modifiers.constraint;

import mchorse.bbs_mod.modifiers.model.Modifier;

/**
 * What one constraint asks for on a body part, or on a bone of it, at a moment.
 *
 * @param bone      the bone, empty for the body part itself
 * @param uid       the replay of the target, empty for one in the same form
 * @param member    the bone or the body part of the target, from the root of its form
 * @param influence how much of it, over 0 and up to 1
 */
public record LimbConstraint(Modifier source, String bone, String uid, String member, float influence, ConstraintGoal goal)
{
    public boolean isOwn()
    {
        return this.uid.isEmpty() && this.goal.needsTarget();
    }
}
