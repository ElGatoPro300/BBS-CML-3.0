package mchorse.bbs_mod.modifiers.motion;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * What is between two places of something that moves. It turns from one to the other around the point it turned around: going straight, what turned half of the
 * way around would be flattened in the middle. Zero-UI.
 */
final class MotionBlend
{
    /** A turn (radians) that is a straight line for anybody who looks at it. */
    static final float LINE = 0.01F;
    /** How little the numbers of a matrix change in something that does not move. */
    private static final float SAME = 1.0E-6F;

    private MotionBlend()
    {}

    /** @param part 0 for the first one and 1 for the other; under 0 and over 1 it goes on */
    static Matrix4f between(Matrix4f from, Matrix4f to, float part)
    {
        if (from == to || from.equals(to, SAME))
        {
            return from;
        }

        Matrix4f motion = new Matrix4f(from).invert().mulLocal(to);

        /* Something that was flattened has no way back */
        return motion.isFinite() ? fraction(motion, part).mul(from) : new Matrix4f(from).lerp(to, part);
    }

    /** @return how much something turned from one place to another, in radians, the short way around */
    static double turned(Matrix4f from, Matrix4f to)
    {
        Quaternionf turn = from.getNormalizedRotation(new Quaternionf()).conjugate().mul(to.getNormalizedRotation(new Quaternionf()));
        double angle = 2D * Math.atan2(Math.sqrt(turn.x * turn.x + turn.y * turn.y + turn.z * turn.z), Math.abs(turn.w));

        /* What was flattened has no way it faces */
        return angle >= 0D ? angle : 0D;
    }

    /** How far a motion can go on, or back: one that shrinks what it moves has to stop when there is nothing left, or it would come out on the other side. */
    private static float within(Matrix3f size, float part)
    {
        float least = Math.min(size.m00, Math.min(size.m11, size.m22));
        float most = Math.max(size.m00, Math.max(size.m11, size.m22));

        if (part < 0F)
        {
            return most > 1F ? Math.max(part, -1F / (most - 1F)) : part;
        }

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
}
