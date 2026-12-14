package mchorse.bbs_mod.modifiers.effects;

/**
 * A modifier that draws ropes from a form. The walk gives it, in stack order, the rope table of
 * the form being drawn (see {@code RopeTable}). Zero-UI.
 */
public interface IRopeModifier
{
    /** Writes the ropes of this modifier onto the table of the target. */
    void contributeRope(RopeTarget target, ModifierEnv env);
}
