package mchorse.bbs_mod.modifiers.motionlines;

import mchorse.bbs_mod.modifiers.effects.ModifierEnv;

/**
 * A modifier that draws lines along the way a form came from. The walk gives it, in stack order, the table of the form being drawn (see
 * {@link MotionLinesTable}). It hands over how its lines are and not where: the walk runs before the pose of the form is known. Zero-UI.
 *
 * <p>The table is registered when {@link MotionLinesTable} is first used, so a type that implements this has to name
 * {@link MotionLinesTable#CAPABILITY} where it is registered.</p>
 */
public interface IMotionLinesModifier
{
    /** Writes the lines of this modifier onto the table of the target, on the pieces of the form it reaches. One with no strength writes nothing. */
    void contributeMotionLines(MotionLinesTarget target, ModifierEnv env);
}
