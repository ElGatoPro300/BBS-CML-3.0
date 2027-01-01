package mchorse.bbs_mod.modifiers.constraint;

import mchorse.bbs_mod.forms.forms.PathForm;
import mchorse.bbs_mod.utils.MathUtils;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Turns a side of something to its target.
 *
 * @param forward the side that looks
 * @param up      the side that stays up, for {@link LookAtWay#UP} and {@link LookAtWay#SLIDE}
 * @param axis    the one it turns around, for {@link LookAtWay#AXIS}
 * @param limit   how far it can turn from how it is, in degrees
 * @param offset  of the point that it looks at, from the target, in its axes and in blocks
 * @param slide   how it slides, for {@link LookAtWay#SLIDE}
 */
public record LookAtGoal(LookAtWay way, ConstraintAxis forward, ConstraintAxis up, ConstraintAxis axis, float limit, Vector3f offset, Slide slide) implements ConstraintGoal
{
    private static final float EPSILON = 1E-6F;
    /** How near to straight up it can look before what is up says nothing. */
    private static final float STEEP = 1E-3F;
    private static final float PIXELS = 16F;

    /**
     * In pixels, with the top up: to its left and up are positive.
     *
     * @param travel how far it goes for a target that is right at its side
     */
    public record Slide(float travel, float minX, float maxX, float minY, float maxY)
    {}

    @Override
    public ConstraintPose solve(ConstraintPose own, Matrix4f target, PathForm path)
    {
        Vector3f way = target.getUnnormalizedRotation(new Quaternionf()).transform(new Vector3f(this.offset)).add(target.getTranslation(new Vector3f())).sub(own.place());

        if (way.lengthSquared() < EPSILON)
        {
            return null;
        }

        way.normalize();

        ConstraintPose goal = this.way == LookAtWay.SLIDE ? this.slide(own, way) : this.turn(own, way);

        return goal == null || !goal.isFinite() ? null : goal;
    }

    private ConstraintPose turn(ConstraintPose own, Vector3f way)
    {
        Quaternionf turn = switch (this.way)
        {
            case LEAST -> new Quaternionf().rotationTo(own.turn().transform(this.forward.get()), way).mul(own.turn());
            case AXIS -> this.turnAround(own, way);
            default -> this.turnUp(own, way);
        };

        if (turn == null)
        {
            return null;
        }

        float angle = 2F * (float) Math.acos(Math.min(1F, Math.abs(own.turn().dot(turn))));
        float limit = MathUtils.toRad(Math.max(0F, this.limit));

        return new ConstraintPose(own.place(), angle > limit ? own.turn().slerp(turn, limit / angle, new Quaternionf()) : turn, own.size());
    }

    private Quaternionf turnUp(ConstraintPose own, Vector3f way)
    {
        Vector3f top = across(new Vector3f(0F, 1F, 0F), way);

        if (top.length() < STEEP)
        {
            /* Straight up or down, its own top is the one that turns it the least */
            top = across(own.turn().transform(this.getTop()), way);
        }

        if (top.length() < STEEP)
        {
            return null;
        }

        top.normalize();

        return new Matrix3f(top.cross(way, new Vector3f()), top, way).getUnnormalizedRotation(new Quaternionf()).mul(ConstraintAxis.getTurn(this.forward, this.up));
    }

    private Quaternionf turnAround(ConstraintPose own, Vector3f way)
    {
        Vector3f axis = own.turn().transform(this.axis.get());
        Vector3f from = across(own.turn().transform(this.forward.get()), axis);
        Vector3f to = across(way, axis);

        /* A target over the axis is at no side of it */
        if (from.length() < STEEP || to.length() < STEEP)
        {
            return null;
        }

        return new Quaternionf().rotationAxis(from.angleSigned(to, axis), axis).mul(own.turn());
    }

    private ConstraintPose slide(ConstraintPose own, Vector3f way)
    {
        Vector3f front = this.forward.get();
        Vector3f top = this.getTop();
        Vector3f local = new Quaternionf(own.turn()).conjugate().transform(new Vector3f(way));
        Vector3f flat = across(local, front);

        /* A target behind counts as one at the side, or the eye would come back to the middle */
        if (local.dot(front) < 0F && flat.lengthSquared() > EPSILON)
        {
            flat.normalize();
        }

        flat.mul(this.slide.travel);

        Vector3f side = top.cross(front, new Vector3f());
        float x = clamp(flat.dot(side), this.slide.minX, this.slide.maxX);
        float y = clamp(flat.dot(top), this.slide.minY, this.slide.maxY);
        Vector3f moved = side.mul(x).fma(y, top).div(PIXELS).mul(own.size());

        return new ConstraintPose(own.turn().transform(moved).add(own.place()), own.turn(), own.size());
    }

    /** The side that stays up. On the line of the one that looks it says nothing, and the next one is taken, as its turn does. */
    private Vector3f getTop()
    {
        return ConstraintAxis.getTop(this.forward, this.up);
    }

    /** What a direction has across another one. */
    private static Vector3f across(Vector3f direction, Vector3f axis)
    {
        return new Vector3f(direction).fma(-direction.dot(axis), axis);
    }

    private static float clamp(float value, float a, float b)
    {
        return MathUtils.clamp(value, Math.min(a, b), Math.max(a, b));
    }
}
