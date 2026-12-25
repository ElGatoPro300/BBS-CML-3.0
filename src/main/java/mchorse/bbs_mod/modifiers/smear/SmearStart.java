package mchorse.bbs_mod.modifiers.smear;

import mchorse.bbs_mod.modifiers.motion.MotionPath;
import mchorse.bbs_mod.modifiers.motion.PieceMotion;

/**
 * How the smear of a limb comes in when it does it little by little. Zero-UI.
 *
 * @param path   the way in the window
 * @param grown  how much of it is there, 0 to 1
 * @param before how far the limb came before the window, in blocks, since that motion started
 */
record SmearStart(MotionPath path, float grown, float before)
{
    /** @return how many times a part of its way the smear can be long without going behind where the motion started */
    float furthest(PieceMotion.Leg leg)
    {
        return leg.to() == this.path.end() ? 1F + this.before / leg.motion().longest() : 1F;
    }
}
