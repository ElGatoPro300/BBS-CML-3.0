package mchorse.bbs_mod.modifiers.motion;

import org.joml.Vector3f;

/**
 * How a modifier looks at the motion of a form, with its parameters already read.
 *
 * @param window      how far back it looks, in ticks
 * @param frame       which motion counts
 * @param minSpeed    the speed it starts at, in blocks per tick
 * @param speedFade   how much more speed it needs to be complete; 0 is a switch
 * @param cutDistance a longer step (blocks in a tick) is a cut, not motion; 0 disables the check
 * @param manual      the way to leave behind instead of the motion, in blocks, or {@code null} to follow the motion
 * @param manualWorld whether that vector is of the world, or turns with the form
 */
public record MotionSettings(float window, MotionFrame frame, float minSpeed, float speedFade, float cutDistance, Vector3f manual, boolean manualWorld)
{
    /** How far back the past is needed: nothing with a direction by hand. */
    public float reach()
    {
        return this.manual == null ? Math.max(0F, this.window) : 0F;
    }

    /** How much a speed counts, 0 to 1. */
    public float factor(float speed)
    {
        float over = speed - this.minSpeed;

        if (over <= 0F)
        {
            return 0F;
        }

        return this.speedFade <= 0F ? 1F : smooth(over / this.speedFade);
    }

    /** From 0 to 1 with no corner at the ends. */
    static float smooth(float value)
    {
        float x = Math.max(0F, Math.min(1F, value));

        return x * x * (3F - 2F * x);
    }
}
