package mchorse.bbs_mod.modifiers.constraint;

import mchorse.bbs_mod.forms.forms.PathForm;
import mchorse.bbs_mod.forms.path.PathCurve;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Goes to a place of a path.
 *
 * @param along    how far: from 0 to 1 of the path, or blocks from its start
 * @param distance whether it is in blocks
 * @param follow   whether it turns with the curve
 * @param axes     what puts the front and the top of the form where the ones of the curve are
 * @param sized    whether it takes the size of the points
 * @param offset   from the place on the path, in its axes and in blocks
 */
public record FollowPathGoal(float along, boolean distance, boolean follow, Quaternionf axes, boolean sized, Vector3f offset) implements ConstraintGoal
{
    @Override
    public ConstraintPose solve(ConstraintPose own, Matrix4f target, PathForm path)
    {
        if (path == null)
        {
            return null;
        }

        PathCurve curve = path.getCurve();
        float progress = this.along;

        if (this.distance)
        {
            progress = curve.getLength() == 0F ? 0F : progress / curve.getLength();
        }

        Matrix4f place = new Matrix4f(target).mul(curve.getMatrix(progress, false));
        ConstraintPose there = ConstraintPose.of(place);
        Vector3f moved = new Vector3f(this.offset).mul(ConstraintPose.getSides(there.size()));
        ConstraintPose goal = new ConstraintPose(
            there.turn().transform(moved).add(there.place()),
            this.follow ? there.turn().mul(ConstraintPose.mirror(this.axes, own.size())) : own.turn(),
            this.sized ? own.size().mul(curve.getSize(progress), new Vector3f()) : own.size()
        );

        return goal.isFinite() ? goal : null;
    }
}
