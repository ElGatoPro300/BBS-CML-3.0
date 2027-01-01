package mchorse.bbs_mod.cubic.ik;

import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.cubic.constraints.BoneConstraintApplier;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.path.PathPoints;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.utils.MathUtils;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.List;

/** Makes the curve that a chain of bones is over already, for a Spline IK that is being set up. */
public final class SplineCurveMaker
{
    /**
     * @param bone   the bone the path has to hang from, empty for the model itself: what the chain hangs from, so it does not carry its own curve
     * @param points from there
     */
    public record Curve(String bone, PathPoints points)
    {}

    private SplineCurveMaker()
    {}

    /**
     * It poses the model, so it is not to be asked for in the middle of a draw.
     *
     * @param tip    the last bone of the chain
     * @param length how many bones it has
     * @param detail how many samples each piece of the path has
     * @return {@code null} when the model has no such chain
     */
    public static Curve create(ModelFormRenderer renderer, IEntity entity, float transition, String tip, int length, int detail)
    {
        MatrixCache bones = renderer.getModel() == null ? null : renderer.getSolvedBones(entity, transition);
        IModel model = bones == null ? null : renderer.getModel().model;

        if (model == null || model.getBone(tip) == null)
        {
            return null;
        }

        List<String> ids = ModelIKCache.chainIdsFor(model, tip, length);
        List<Vector3f> joints = SplineIkApplier.getJoints(model, ids);
        String parent = model.getParentGroupKey(ids.get(0));
        String bone = parent == null || parent.equals(ids.get(0)) ? "" : parent;
        Matrix4f hold = bones.get(bone).attachment();

        if (joints.isEmpty())
        {
            return null;
        }

        /* From the axes the bones are posed in to the ones of what hangs from the bone */
        Matrix4f back = (hold == null ? new Matrix4f().rotateY(MathUtils.PI) : new Matrix4f(hold)).invert()
            .rotateY(MathUtils.PI).rotate(BoneConstraintApplier.getFacing(model).conjugate());

        joints.forEach(back::transformPosition);

        return back.isFinite() ? new Curve(bone, CurveFit.create(joints, detail)) : null;
    }
}
