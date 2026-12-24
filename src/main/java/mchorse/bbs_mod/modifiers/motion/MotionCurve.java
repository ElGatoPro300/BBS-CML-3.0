package mchorse.bbs_mod.modifiers.motion;

import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryKey;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The way of a bone as one line that can be asked at any place of it, and not only at the steps it is known at: between two of them it turns around the point
 * it turned around, so a hand follows an arc and not its chord. Zero-UI.
 */
public final class MotionCurve
{
    /** A turn (radians) that is a straight line for anybody who looks at it. */
    private static final float LINE = 0.01F;

    private final String bone;
    /** {@code null} for a way by hand. */
    private final MotionPath path;
    /** How much of the way each step is at: 0 for the present, 1 for the last one. */
    private final float[] clock;
    /** What is left behind by hand, in the space of the root. */
    private final Vector3f behind;
    /** How much it turns in all, in radians. */
    private final float bend;

    /** How far a motion can go on: one that shrinks what it moves has to stop when there is nothing left, or it would come out on the other side. */
    private static float within(Matrix3f size, float part)
    {
        float least = Math.min(size.m00, Math.min(size.m11, size.m22));

        return part > 1F && least < 1F ? Math.min(part, Math.max(1F, 1F / (1F - least))) : part;
    }

    /** The part of a motion: it turns around the same axis, and goes along it, by that much of both. */
    private static Matrix4f fraction(Matrix4f motion, float part)
    {
        Quaternionf turn = motion.getUnnormalizedRotation(new Quaternionf());

        if (turn.w < 0F)
        {
            turn.set(-turn.x, -turn.y, -turn.z, -turn.w);
        }

        float sin = (float) Math.sqrt(turn.x * turn.x + turn.y * turn.y + turn.z * turn.z);
        float angle = 2F * (float) Math.atan2(sin, turn.w);

        if (!(angle > LINE))
        {
            return new Matrix4f().lerp(motion, within(motion.get3x3(new Matrix3f()), part));
        }

        Vector3f axis = new Vector3f(turn.x, turn.y, turn.z).div(sin);
        Vector3f move = motion.getTranslation(new Vector3f());
        Vector3f along = new Vector3f(axis).mul(move.dot(axis));
        Vector3f across = new Vector3f(move).sub(along);
        Vector3f pivot = new Vector3f(axis).cross(across).div((float) Math.tan(angle * 0.5F)).add(across).mul(0.5F);
        /* What is not a turn: a bone that changes its size */
        Matrix3f size = turn.conjugate(new Quaternionf()).get(new Matrix3f()).mul(motion.get3x3(new Matrix3f()));

        part = within(size, part);
        size = new Matrix3f().lerp(size, part);

        return new Matrix4f().translation(pivot).translate(along.mul(part)).rotate(angle * part, axis).translate(pivot.negate()).mul(new Matrix4f().set(size));
    }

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

    /** The way by hand, the same for every bone. */
    public MotionCurve(PieceMotion motion)
    {
        this.bone = "";
        this.path = null;
        this.clock = motion.clock();
        this.behind = new Vector3f(motion.direction()).mul(-motion.length() / motion.unit());
        this.bend = 0F;
    }

    /** How much it turns in all, in radians. */
    public float bend()
    {
        return this.bend;
    }

    public boolean isLine()
    {
        return this.bend <= LINE;
    }

    /**
     * @param part how far back: 0 is the present and 1 the start of the way; over 1 it goes on as in its last half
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
        Matrix4f start = this.path.step(this.bone, from);
        Matrix4f motion = new Matrix4f(this.path.step(this.bone, to)).mul(new Matrix4f(start).invert());
        float share = (part - this.clock[from]) / (this.clock[to] - this.clock[from]);

        /* A bone that was flattened has no way back */
        return motion.isFinite() ? fraction(motion, share).mul(start) : new Matrix4f(start).lerp(this.path.step(this.bone, to), share);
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
