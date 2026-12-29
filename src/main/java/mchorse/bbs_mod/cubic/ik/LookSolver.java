package mchorse.bbs_mod.cubic.ik;

import mchorse.bbs_mod.utils.MathUtils;

import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Where a bone that looks at something goes. The bone looks ahead when its target is where the model has it at rest, so no axis has to be
 * chosen: the front is the axis nearest to that direction. Every direction is in the axes the bone is moved in.
 */
public final class LookSolver
{
    private static final float EPS = 1.0e-6F;

    private LookSolver()
    {}

    /** The axis the front of the bone is nearest to: 0 for X, 1 for Y and 2 for Z. */
    public static int getFront(Vector3f rest)
    {
        return new Vector3f(rest).absolute().maxComponent();
    }

    /** The axis of the sideways slide of a bone with this front. */
    public static int getSide(int front)
    {
        return front == 0 ? 2 : 0;
    }

    /** The axis of the slide up and down of a bone with this front. */
    public static int getHeight(int front)
    {
        return front == 1 ? 2 : 1;
    }

    /**
     * How far a bone slides, in pixels; nothing along its front.
     *
     * @param mirrored whether the X of the pose of the bone goes the other way, as the one of a cubic model does; the limits and the result
     *                 are in the numbers of the pose
     */
    public static Vector3f slide(Vector3f rest, Vector3f direction, LookSettings look, boolean mirrored)
    {
        Vector3f slide = new Vector3f();

        if (rest.lengthSquared() < EPS || direction.lengthSquared() < EPS)
        {
            return slide;
        }

        int front = getFront(rest);
        Vector3f ahead = flatten(rest, front, rest.get(front));

        flatten(direction, front, rest.get(front)).sub(ahead, slide).mul(look.travel());

        if (mirrored)
        {
            slide.x = -slide.x;
        }

        int side = getSide(front);
        int height = getHeight(front);

        slide.setComponent(side, clamp(slide.get(side), look.minX(), look.maxX()));
        slide.setComponent(height, clamp(slide.get(height), look.minY(), look.maxY()));

        return slide;
    }

    /** The direction without what it has along the front. A target behind counts as one at the side, or the eye would come back to the middle. */
    private static Vector3f flatten(Vector3f direction, int front, float ahead)
    {
        Vector3f flat = new Vector3f(direction).normalize();
        boolean behind = flat.get(front) * ahead < 0F;

        flat.setComponent(front, 0F);

        return behind && flat.lengthSquared() > EPS ? flat.normalize() : flat;
    }

    /** The turn from the direction at rest to the one of the target, no larger than the limit. */
    public static Quaternionf turn(Vector3f rest, Vector3f direction, LookSettings look)
    {
        Quaternionf turn = new Quaternionf();

        if (rest.lengthSquared() < EPS || direction.lengthSquared() < EPS)
        {
            return turn;
        }

        turn.rotationTo(rest, direction);

        float limit = MathUtils.toRad(Math.max(0F, look.angle()));
        float angle = rest.angle(direction);

        return angle > limit ? new Quaternionf().slerp(turn, limit / angle) : turn;
    }

    private static float clamp(float value, float min, float max)
    {
        return MathUtils.clamp(value, Math.min(min, max), Math.max(min, max));
    }
}
