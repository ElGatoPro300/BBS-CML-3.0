package mchorse.bbs_mod.modifiers.motionlines;

import mchorse.bbs_mod.modifiers.motion.MotionCurve;
import mchorse.bbs_mod.modifiers.motion.MotionPath;
import mchorse.bbs_mod.modifiers.motion.PieceMotion;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.List;
import java.util.function.ToDoubleFunction;

/**
 * The way of a bone, at enough places to be drawn as a line, which all the lines that start on it share. After a sharp change of direction, what came before it is a
 * second part of the way, that gets shorter until it is gone. Zero-UI.
 */
final class MotionLineWay
{
    /** The most a line turns between two of its points, in radians. */
    private static final float TURN = (float) Math.toRadians(5D);
    private static final int MAX_PLACES = 128;
    /** A straight one: its width is turned to the camera at each point, and the camera can be next to it. */
    private static final int STRAIGHT = 8;

    private final Matrix4f[] now;
    /** From the last change of direction back, or empty. */
    private final Matrix4f[] before;
    private final String bone;
    private final MotionPath path;
    /** The step of the path the second part starts at. */
    private final int turn;
    private final float opacity;

    /** The one by hand, the same for every bone. */
    static MotionLineWay of(MotionCurve curve, float length)
    {
        return new MotionLineWay(places(curve, 0, Math.max(1F, length)), new Matrix4f[0], "", null, 0, 1F);
    }

    /**
     * @param legs   {@link PieceMotion#legs}, one at least
     * @param length times the way the lines are long
     * @param window how far back the way is looked at, in ticks
     * @param factor how much the motion of a leg counts, 0 to 1
     */
    static MotionLineWay of(String bone, List<PieceMotion.Leg> legs, MotionPath path, float length, float window, ToDoubleFunction<PieceMotion.Leg> factor)
    {
        Matrix4f[] now = new Matrix4f[0];
        Matrix4f[] before = now;
        int turn = 0;
        float opacity = 0F;
        float since = 0F;

        for (int i = 0; i < legs.size(); i++)
        {
            PieceMotion.Leg leg = legs.get(i);
            PieceMotion motion = leg.motion();
            float left = leg.left(since, window);

            since = motion.longest();

            if (!(left > 0F))
            {
                continue;
            }

            /* Only the end of the way goes on past it, and little by little for something that starts */
            float times = i < legs.size() - 1 ? 1F : Math.max(1F, length * motion.steady());
            Matrix4f[] places = places(new MotionCurve(bone, leg.path(), motion), motion.clock().length - 1, times * left);

            opacity = Math.max(opacity, (float) factor.applyAsDouble(leg) * left);

            if (leg.from() == 0)
            {
                now = places;
            }
            else
            {
                before = places;
                turn = leg.from();
            }
        }

        return opacity > 0F ? new MotionLineWay(now, before, bone, path, turn, opacity) : null;
    }

    /** @param steps how many moments it is known at */
    private static Matrix4f[] places(MotionCurve curve, int steps, float times)
    {
        int parts = curve.isLine() ? STRAIGHT : Math.max(steps * 2, (int) Math.ceil(Math.min(MAX_PLACES, curve.bend() * times / TURN)));
        Matrix4f[] places = new Matrix4f[Math.min(MAX_PLACES, parts) + 1];

        for (int i = 0; i < places.length; i++)
        {
            places[i] = curve.at(times * i / (places.length - 1));
        }

        return places;
    }

    private MotionLineWay(Matrix4f[] now, Matrix4f[] before, String bone, MotionPath path, int turn, float opacity)
    {
        this.now = now;
        this.before = before;
        this.bone = bone;
        this.path = path;
        this.turn = turn;
        this.opacity = opacity;
    }

    float opacity()
    {
        return this.opacity;
    }

    /** Where a point that goes with the bone was, from where it is now back; two places at least. */
    Vector3f[] places(Vector3f point)
    {
        Vector3f[] places = new Vector3f[this.now.length + this.before.length];

        for (int i = 0; i < this.now.length; i++)
        {
            places[i] = this.now[i].transformPosition(point, new Vector3f());
        }

        for (int i = 0; i < this.before.length; i++)
        {
            Vector3f place = this.before[i].transformPosition(point, new Vector3f());

            places[this.now.length + i] = this.path.at(this.bone, place, this.turn, place);
        }

        return places;
    }
}
