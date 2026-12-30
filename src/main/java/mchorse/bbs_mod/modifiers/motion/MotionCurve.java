package mchorse.bbs_mod.modifiers.motion;

import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryKey;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * The way of a bone as one line that can be asked at any place of it, and not only at the steps it is known at: between two of them it turns around the point
 * it turned around, so a hand follows an arc and not its chord. Zero-UI.
 */
public final class MotionCurve
{
    /** The least part of the way that tells how it goes on ahead of the present: in a shorter one a turn is too small to be told from a straight line. */
    private static final float AHEAD = 0.1F;

    private final String bone;
    /** {@code null} for a way by hand. */
    private final MotionPath path;
    /** How much of the way each step is at: 0 for the present, 1 for the last one. */
    private final float[] clock;
    /** What is left behind by hand, in the space of the root. */
    private final Vector3f behind;
    /** How much it turns in all, in radians. */
    private final float bend;

    /** The way of a bone in the motion of everything that goes with it. */
    public MotionCurve(String bone, MotionPath path, PieceMotion motion)
    {
        this.bone = bone;
        this.path = path;
        this.clock = motion.clock();
        this.behind = null;
        /* Something thrown that does not turn follows a way that does */
        this.bend = Math.max((float) Math.toRadians(path.turn(bone, this.clock.length - 1)), motion.turned());
    }

    /** @param behind what is left behind by hand, the same for every bone, in the space of the root */
    public MotionCurve(Vector3f behind)
    {
        this.bone = "";
        this.path = null;
        this.clock = new float[] {0F, 1F};
        this.behind = behind;
        this.bend = 0F;
    }

    /** How much it turns in all, in radians. */
    public float bend()
    {
        return this.bend;
    }

    public boolean isLine()
    {
        return this.bend <= MotionBlend.LINE;
    }

    /**
     * @param part how far back: 0 is the present and 1 the start of the way; over 1 it goes on as in its last half, and under 0 as it goes now
     * @return from where the bone is now to where it was, in the space of the root
     */
    public Matrix4f at(float part)
    {
        if (this.path == null)
        {
            return new Matrix4f().translation(new Vector3f(this.behind).mul(part));
        }

        int end = this.clock.length - 1;
        int from = 0;

        /* Past the start it goes on as in the whole second half: the last steps can be almost still, and what they do is no guide of where it came from */
        while (from < end - 1 && this.clock[from + 1] <= (part >= 1F ? 0.5F : part))
        {
            from += 1;
        }

        int to = part >= 1F ? end : from + 1;

        /* Something that has just stopped did not move in its last steps, and they do not tell where it was going */
        while (part < 0F && to < end && this.clock[to] < AHEAD)
        {
            to += 1;
        }

        float share = (part - this.clock[from]) / (this.clock[to] - this.clock[from]);

        return MotionBlend.between(this.path.step(this.bone, from), this.path.step(this.bone, to), share);
    }

    /** Everything {@link #at} depends on. */
    public void key(GeometryKey key)
    {
        for (float part : this.clock)
        {
            key.add(part);
        }

        if (this.path == null)
        {
            key.add(this.behind);

            return;
        }

        for (int step = 1; step < this.clock.length; step++)
        {
            key.add(this.path.step(this.bone, step));
        }
    }
}
