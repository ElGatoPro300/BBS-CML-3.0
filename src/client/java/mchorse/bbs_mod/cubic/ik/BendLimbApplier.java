package mchorse.bbs_mod.cubic.ik;

import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.ik.solver.IKTreeSolver;
import mchorse.bbs_mod.cubic.render.CubicRenderer.PivotFrame;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;
import java.util.Map;

/** Solves a chain of a limb and its end with the joint inside the limb ({@link BendLimbSolver}). */
final class BendLimbApplier
{
    private static final float PIXELS = 16F;

    private BendLimbApplier()
    {}

    /** @return the limb of a chain that can be solved with its bend, or {@code null} */
    static ModelGroup getLimb(IModel model, List<String> chainIds)
    {
        if (chainIds.size() != 2 || !(model instanceof Model cubic))
        {
            return null;
        }

        ModelGroup limb = cubic.getGroup(chainIds.get(0));
        ModelGroup end = cubic.getGroup(chainIds.get(1));

        if (limb == null || end == null || end.parent != limb || end.limbPart || !end.followsBend)
        {
            return null;
        }

        return limb.joint == null || !createSolver(limb, end).canFold() ? null : limb;
    }

    static boolean apply(IModel model, List<String> chainIds, Map<String, PivotFrame> frames, Vector3f target, Vector3f polePoint, float poleAngle, float softness, float weight)
    {
        ModelGroup limb = getLimb(model, chainIds);
        PivotFrame frame = limb == null ? null : frames.get(limb.id);

        if (frame == null)
        {
            return false;
        }

        int fold = BendLimbSolver.getFold(limb.joint);
        BendLimbSolver solver = createSolver(limb, ((Model) model).getGroup(chainIds.get(1)));
        /* What the joint takes besides the pose */
        float given = limb.getBendAngle(new Vector3f()).get(fold) - limb.bend.get(fold) + limb.joint.rest.get(fold);
        float current = solver.clamp(given + limb.bend.get(fold));
        Quaternionf rotation = limb.evaluatedRotation();
        Vector3f goal = IKTreeSolver.softGoal(new Vector3f(), solver.getReach(), toParent(frame, target), softness);
        BendLimbSolver.Solution solution = solver.solve(goal, polePoint == null ? null : toParent(frame, polePoint), poleAngle, rotation, current);

        limb.orient = rotation.slerp(solution.rotation(), weight);
        limb.bend.setComponent(fold, current + (solution.angle() - current) * weight - given);

        return true;
    }

    /** The place of the joint of a chain that is solved with its bend, or {@code null}. */
    static Vector3f getJoint(IModel model, List<String> chainIds, Map<String, PivotFrame> frames)
    {
        ModelGroup limb = getLimb(model, chainIds);
        PivotFrame frame = limb == null ? null : frames.get(limb.id);

        if (frame == null)
        {
            return null;
        }

        Vector3f joint = limb.evaluatedRotation().transform(getJoint(limb).mul(limb.createScale(limb.current.scale))).mul(frame.scale()).div(PIXELS);

        return frame.parentRotation().transform(joint).add(frame.position());
    }

    /** Where the joint of a chain that is solved with its bend sticks out to, also when the limb is straight. */
    static Vector3f getSide(IModel model, List<String> chainIds, Map<String, PivotFrame> frames)
    {
        ModelGroup limb = getLimb(model, chainIds);
        int fold = BendLimbSolver.getFold(limb.joint);
        BendLimbSolver solver = createSolver(limb, ((Model) model).getGroup(chainIds.get(1)));
        Vector3f side = solver.getSide(solver.clamp(limb.getBendAngle(new Vector3f()).get(fold) + limb.joint.rest.get(fold)));

        return frames.get(limb.id).parentRotation().transform(limb.evaluatedRotation().transform(side));
    }

    /** How far the end of a chain that is solved with its bend can get. */
    static float getReach(IModel model, List<String> chainIds, Map<String, PivotFrame> frames)
    {
        ModelGroup limb = getLimb(model, chainIds);

        return createSolver(limb, ((Model) model).getGroup(chainIds.get(1))).getReach() * frames.get(limb.id).scale().x / PIXELS;
    }

    static BendLimbSolver createSolver(ModelGroup limb, ModelGroup end)
    {
        Vector3f translate = end.current.translate;
        Vector3f pivot = end.current.pivot;

        /* The X of a translation is mirrored, as in ICubicRenderer#translateGroup */
        Vector3f place = new Vector3f(2F * pivot.x - translate.x, translate.y, translate.z).sub(limb.current.pivot);

        return new BendLimbSolver(limb.joint, getJoint(limb), place, limb.createScale(limb.current.scale));
    }

    private static Vector3f getJoint(ModelGroup limb)
    {
        Vector3f joint = new Vector3f().setComponent(limb.joint.axis, limb.joint.offset);

        return limb.joint.frame.transform(joint).add(limb.initial.pivot).sub(limb.current.pivot);
    }

    /** From the space of the model to pixels from the pivot of the limb, in the axes of its parent. */
    private static Vector3f toParent(PivotFrame frame, Vector3f place)
    {
        Vector3f local = new Quaternionf(frame.parentRotation()).conjugate().transform(new Vector3f(place).sub(frame.position()));

        return local.mul(divide(frame.scale().x), divide(frame.scale().y), divide(frame.scale().z));
    }

    private static float divide(float scale)
    {
        return Math.abs(scale) < 1.0e-6F ? PIXELS : PIXELS / scale;
    }
}
