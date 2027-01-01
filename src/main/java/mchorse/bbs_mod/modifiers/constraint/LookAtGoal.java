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
 * @param rest    whether what looks is not that side but where the target is when its model is at rest, for a bone that looks at another one
 * @param forward the side that looks
 * @param up      the side that stays up, for {@link LookAtWay#UP} and {@link LookAtWay#SLIDE}
 * @param axis    the one it turns around, for {@link LookAtWay#AXIS}
 * @param limit   how far it can turn from how it is, in degrees
 * @param offset  of the point that it looks at, from the target, in its axes and in blocks
 * @param slide   how it slides, for {@link LookAtWay#SLIDE}
 * @param along   see {@link #getAlong}
 */
public record LookAtGoal(LookAtWay way, boolean rest, ConstraintAxis forward, ConstraintAxis up, ConstraintAxis axis, float limit, Vector3f offset, Slide slide, float along) implements ConstraintGoal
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
    public float getAlong()
    {
        return this.along;
    }

    @Override
    public ConstraintPose solve(ConstraintPose own, Matrix4f target, PathForm path)
    {
        return this.look(own, target, this.forward.get());
    }

    /** @param ahead what looks, in the axes of what is turned */
    public ConstraintPose look(ConstraintPose own, Matrix4f target, Vector3f ahead)
    {
        ConstraintPose seen = ConstraintPose.of(target);
        Vector3f way = new Vector3f(seen.place()).sub(own.place());

        /* What has no size has no turn either, and it still is somewhere: a guide can be hidden so */
        if (seen.turn().isFinite())
        {
            way.add(seen.turn().transform(new Vector3f(this.offset).mul(ConstraintPose.getSides(seen.size()))));
        }

        if (way.lengthSquared() < EPSILON)
        {
            return null;
        }

        way.normalize();

        ConstraintPose goal = this.way == LookAtWay.SLIDE ? this.slide(own, way, ahead) : this.turn(own, way, seenFrom(own, ahead));

        return goal == null || !goal.isFinite() ? null : goal;
    }

    /** A side of something in the axes of its turn, where the ones of what is mirrored go the other way. */
    private static Vector3f seenFrom(ConstraintPose own, Vector3f side)
    {
        return new Vector3f(side).mul(ConstraintPose.getSides(own.size()));
    }

    private ConstraintPose turn(ConstraintPose own, Vector3f way, Vector3f ahead)
    {
        Quaternionf turn = switch (this.way)
        {
            case LEAST -> new Quaternionf().rotationTo(own.turn().transform(new Vector3f(ahead)), way).mul(own.turn());
            case AXIS -> this.turnAround(own, way, ahead);
            default -> this.turnUp(own, way, ahead);
        };

        if (turn == null)
        {
            return null;
        }

        float angle = 2F * (float) Math.acos(Math.min(1F, Math.abs(own.turn().dot(turn))));
        float limit = MathUtils.toRad(Math.max(0F, this.limit));

        return new ConstraintPose(own.place(), angle > limit ? own.turn().slerp(turn, limit / angle, new Quaternionf()) : turn, own.size());
    }

    private Quaternionf turnUp(ConstraintPose own, Vector3f way, Vector3f ahead)
    {
        Vector3f top = across(new Vector3f(0F, 1F, 0F), way);
        Vector3f upper = seenFrom(own, this.getTop());

        if (top.length() < STEEP)
        {
            /* Straight up or down, its own top is the one that turns it the least */
            top = across(own.turn().transform(new Vector3f(upper)), way);
        }

        if (top.length() < STEEP)
        {
            return null;
        }

        Vector3f side = across(upper, ahead);

        return side.length() < STEEP ? null : getAxes(way, top).mul(getAxes(ahead, side).conjugate());
    }

    private Quaternionf turnAround(ConstraintPose own, Vector3f way, Vector3f ahead)
    {
        Vector3f axis = own.turn().transform(seenFrom(own, this.axis.get()));
        Vector3f from = across(own.turn().transform(new Vector3f(ahead)), axis);
        Vector3f to = across(way, axis);

        /* A target over the axis is at no side of it */
        if (from.length() < STEEP || to.length() < STEEP)
        {
            return null;
        }

        return new Quaternionf().rotationAxis(from.angleSigned(to, axis), axis).mul(own.turn());
    }

    /** The turn that takes Z to a direction and Y to the one that is up, which is straight across it. */
    private static Quaternionf getAxes(Vector3f way, Vector3f top)
    {
        Vector3f up = new Vector3f(top).normalize();

        return new Matrix3f(up.cross(way, new Vector3f()), up, way).getUnnormalizedRotation(new Quaternionf());
    }

    private ConstraintPose slide(ConstraintPose own, Vector3f way, Vector3f ahead)
    {
        Vector3f front = this.forward.get();
        Vector3f top = this.getTop();
        /* Two eyes that look ahead at rest are in the middle, though their target is between them */
        Vector3f flat = flatten(seenFrom(own, new Quaternionf(own.turn()).conjugate().transform(new Vector3f(way))), front).sub(flatten(ahead, front)).mul(this.slide.travel);

        Vector3f side = top.cross(front, new Vector3f());
        float x = clamp(flat.dot(side), this.slide.minX, this.slide.maxX);
        float y = clamp(flat.dot(top), this.slide.minY, this.slide.maxY);
        Vector3f moved = side.mul(x).fma(y, top).div(PIXELS).mul(own.size());

        return new ConstraintPose(own.turn().transform(moved).add(own.place()), own.turn(), own.size());
    }

    /** What a direction has across the front. A target behind counts as one at the side, or the eye would come back to the middle. */
    private static Vector3f flatten(Vector3f direction, Vector3f front)
    {
        Vector3f flat = across(direction, front);

        return direction.dot(front) < 0F && flat.lengthSquared() > EPSILON ? flat.normalize() : flat;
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
