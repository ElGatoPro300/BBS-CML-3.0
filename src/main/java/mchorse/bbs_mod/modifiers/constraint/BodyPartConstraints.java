package mchorse.bbs_mod.modifiers.constraint;

import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Matrix4f;

import java.util.List;

/** Puts a body part where its constraints say. The draw of a form and the walk of its matrices ask here, so they cannot disagree. Pure Java. */
public final class BodyPartConstraints
{
    private static final float SINGULAR = 1.0E-12F;

    private BodyPartConstraints()
    {}

    /**
     * @param form   the form of the body part
     * @param parent what the body part hangs from, from what the root of the tree hangs from
     * @param own    what places the body part there
     * @param live   the clock of a form that nothing armed
     * @return what places it with its constraints: the same one when none of them does something
     */
    public static Transform apply(Form form, Matrix4f parent, Transform own, float live)
    {
        List<LimbConstraint> constraints = LimbConstraints.of(form, live).base();

        if (constraints.isEmpty() || !(Math.abs(parent.determinant()) > SINGULAR))
        {
            return own;
        }

        String moved = ConstraintMember.moved(FormUtils.getPath(form), "");
        ConstraintTargets targets = ConstraintMember.getRoot(form).modifierPlayback.getConstraintTargets();
        Matrix4f before = new Matrix4f(parent).mul(own.createMatrix());
        Matrix4f matrix = before;

        for (LimbConstraint constraint : constraints)
        {
            ConstraintTarget target = targets.find(constraint, moved);
            ConstraintPose pose = ConstraintPose.of(matrix);
            ConstraintPose goal = target == null ? null : constraint.goal().solve(pose, target.place(), target.path());
            Matrix4f placed = goal == null ? null : pose.move(matrix, goal, constraint.influence());

            if (placed != null && placed.isFinite())
            {
                matrix = placed;
            }
        }

        if (matrix == before)
        {
            return own;
        }

        Transform transform = new Transform();

        /* All that is left is a place, a turn and a size: the pivot and the two rotations are already in the matrix */
        transform.setModeQuaternion();
        transform.fromMatrix(new Matrix4f(parent).invert().mul(matrix));

        return transform;
    }
}
