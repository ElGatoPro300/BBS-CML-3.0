package mchorse.bbs_mod.modifiers.motion;

import org.joml.Vector3f;

/**
 * How a modifier looks at the motion of a form, with its parameters already read.
 *
 * @param window      how far back it looks, in ticks
 * @param frame       which motion counts
 * @param cutDistance a longer step (blocks in a tick) is a cut, not motion; 0 disables the check
 * @param tolerance   from how much motion on it acts
 * @param manual      the way to leave behind instead of the motion, in blocks, or {@code null} to follow the motion
 * @param manualWorld whether that vector is of the world, or turns with the form
 */
public record MotionSettings(float window, MotionFrame frame, float cutDistance, MotionTolerance tolerance, Vector3f manual, boolean manualWorld)
{
    /** How far back the past is needed: nothing with a direction by hand. */
    public float reach()
    {
        return this.manual == null ? Math.max(0F, this.window) : 0F;
    }
}
