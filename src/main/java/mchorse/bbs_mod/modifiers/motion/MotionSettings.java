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
    /** A shorter vector (blocks) says nothing. */
    private static final float NOTHING = 1.0E-4F;

    /** The same with another tolerance. */
    public MotionSettings withTolerance(MotionTolerance tolerance)
    {
        return new MotionSettings(this.window, this.frame, this.cutDistance, tolerance, this.manual, this.manualWorld);
    }

    /** How far back the past is needed: nothing with a direction by hand. */
    public float reach()
    {
        return this.manual == null ? Math.max(0F, this.window) : 0F;
    }

    /** @return what is left behind by hand, in the space of the root of the form: as long in blocks as it is written, whatever the size the form is drawn with. {@code null} for nothing */
    public Vector3f behind(MotionPath path)
    {
        Vector3f behind = this.manualWorld ? path.fromWorld(this.manual) : new Vector3f(this.manual);
        float size = behind == null ? 0F : behind.length();
        float unit = size > NOTHING ? path.blocks(new Vector3f(behind).div(size)) : 0F;

        return unit > NOTHING ? behind.mul(this.manual.length() / unit / size) : null;
    }
}
