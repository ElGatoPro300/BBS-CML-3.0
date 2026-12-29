package mchorse.bbs_mod.cubic.ik;

import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.cubic.RigBone;
import mchorse.bbs_mod.cubic.render.CubicRenderer.PivotFrame;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Lays a chain of bones over the curve of its points ({@link CurveChainSolver}). */
final class CurveChainApplier
{
    private static final float EPS = 1.0e-6F;
    /** So the ones below can be scaled back. */
    private static final float MIN_SCALE = 0.001F;

    private CurveChainApplier()
    {}

    /** @return the curve of a chain where its points are now, or {@code null} when there is none */
    static CurveChainSolver createSolver(ModelIKCache.CompiledChain chain, Map<String, PivotFrame> frames)
    {
        List<Vector3f> points = new ArrayList<>();
        List<String> bones = new ArrayList<>();

        bones.add(chain.chainRootToEffector().get(0));
        bones.addAll(chain.points());
        bones.add(chain.target());

        for (String bone : bones)
        {
            PivotFrame frame = frames.get(bone);

            if (frame == null)
            {
                return null;
            }

            points.add(frame.position());
        }

        CurveChainSolver solver = new CurveChainSolver(points);

        return solver.hasCurve() ? solver : null;
    }

    static boolean apply(IModel model, ModelIKCache.CompiledChain chain, Map<String, PivotFrame> frames, IKControl control)
    {
        List<String> ids = chain.chainRootToEffector();
        int bones = ids.size() - 1;
        CurveChainSolver solver = createSolver(chain, frames);

        if (solver == null)
        {
            return false;
        }

        float[] lengths = new float[bones];

        for (int i = 0; i < bones; i++)
        {
            if (frames.get(ids.get(i + 1)) == null)
            {
                return false;
            }

            lengths[i] = frames.get(ids.get(i)).position().distance(frames.get(ids.get(i + 1)).position());
        }

        float weight = Math.min(1F, control.weight);
        List<Vector3f> joints = chain.stretch() ? solver.stretch(lengths) : solver.solve(lengths);
        Quaternionf parent = new Quaternionf(frames.get(ids.get(0)).parentRotation());

        for (int i = 0; i < bones; i++)
        {
            PivotFrame frame = frames.get(ids.get(i));
            PivotFrame next = frames.get(ids.get(i + 1));
            RigBone bone = model.getBone(ids.get(i));
            Quaternionf back = new Quaternionf(frame.worldRotation()).conjugate();
            Vector3f from = back.transform(new Vector3f(next.position()).sub(frame.position()));
            Vector3f way = new Vector3f(joints.get(i + 1)).sub(joints.get(i));
            /* From how the model has it, turned as little as possible: a turn around the chain goes on to the bones below */
            Quaternionf world = new Quaternionf(parent).mul(RestFrames.getRotation(bone));

            if (from.lengthSquared() > EPS * EPS && way.lengthSquared() > EPS * EPS)
            {
                world.premul(new Quaternionf().rotationTo(world.transform(new Vector3f(from)), way));

                if (i == 0)
                {
                    world.premul(new Quaternionf().rotationAxis(getTwist(model, chain, frames, control, world, way), way.normalize()));
                }
            }

            turn(bone, new Quaternionf(parent).conjugate().mul(world), weight);
            /* What there is between this bone and the next one, like a bend */
            parent.set(world).mul(back.mul(next.parentRotation(), new Quaternionf()));
        }

        turn(model.getBone(ids.get(bones)), RestFrames.getRotation(model.getBone(ids.get(bones))), weight);

        if (chain.stretch())
        {
            stretch(model, ids, joints, lengths, weight);
        }

        return true;
    }

    /** A bone that scales does it to the ones below too, so each one gets only what it differs from the one above. */
    private static void stretch(IModel model, List<String> ids, List<Vector3f> joints, float[] lengths, float weight)
    {
        float above = 1F;

        for (int i = 0; i < lengths.length; i++)
        {
            if (lengths[i] > EPS)
            {
                float scale = Math.max(MIN_SCALE, 1F + (joints.get(i + 1).distance(joints.get(i)) / lengths[i] - 1F) * weight);

                model.getBone(ids.get(i)).getBoneTransform().scale.mul(scale / above);
                above = scale;
            }
        }
    }

    private static void turn(RigBone bone, Quaternionf local, float weight)
    {
        bone.setOrient(weight >= 1F ? local : bone.evaluatedRotation().slerp(local, weight));
    }

    /** How much the chain turns around itself: the side that has the pole at rest goes to it. */
    private static float getTwist(IModel model, ModelIKCache.CompiledChain chain, Map<String, PivotFrame> frames, IKControl control, Quaternionf world, Vector3f way)
    {
        if (!control.pole)
        {
            return 0F;
        }

        float angle = (float) Math.toRadians(control.poleAngle);
        PivotFrame pole = chain.poleTarget() == null ? null : frames.get(chain.poleTarget());

        if (pole == null)
        {
            return angle;
        }

        String id = chain.chainRootToEffector().get(0);
        RigBone root = model.getBone(id);
        Matrix4f rest = RestFrames.get(root);
        Vector3f side = RestFrames.get(model.getBone(chain.poleTarget())).getTranslation(new Vector3f()).sub(rest.getTranslation(new Vector3f()));

        rest.getUnnormalizedRotation(new Quaternionf()).mul(RestFrames.getRotation(root)).conjugate().transform(side);
        world.transform(side);

        Vector3f axis = new Vector3f(way).normalize();
        Vector3f goal = new Vector3f(pole.position()).sub(frames.get(id).position());

        side.fma(-side.dot(axis), axis);
        goal.fma(-goal.dot(axis), axis);

        /* A pole in line with the chain says nothing */
        if (side.lengthSquared() < EPS || goal.lengthSquared() < EPS)
        {
            return angle;
        }

        return angle + side.angleSigned(goal, axis);
    }
}
