package mchorse.bbs_mod.modifiers.constraint;

import mchorse.bbs_mod.modifiers.model.Modifier;

/** Receives what the constraints ask for: the ones of a whole replay go to one place, and the ones of its body parts and bones to another. */
@FunctionalInterface
public interface ConstraintSink
{
    /**
     * @param uid       the replay of the target, empty for the form the constraint is in
     * @param member    the bone or the body part of the target
     * @param influence how much of the constraint, from 0 to 1
     * @param places    whether it changes where what it is on is
     */
    void contribute(Modifier source, String uid, String member, float influence, boolean places, ConstraintGoal goal);
}
