package mchorse.bbs_mod.modifiers.trail;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.motion.MotionShape;
import mchorse.bbs_mod.modifiers.motion.MotionSource;

/** What whoever draws an actor knows of its motion, for its copies to show only what moved ({@link CopyMoves}). */
public interface CopyMotion
{
    /** @param time on the clock of the copies */
    MotionSource source(Form form, double time);

    /** How big the limbs of a form are. */
    MotionShape shape(Form form);

    /** Whether a form always faces the camera. */
    boolean facesCamera(Form form);
}
