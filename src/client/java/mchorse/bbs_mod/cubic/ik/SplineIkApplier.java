package mchorse.bbs_mod.cubic.ik;

import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.cubic.RigBone;
import mchorse.bbs_mod.cubic.constraints.BoneConstraintApplier;
import mchorse.bbs_mod.cubic.physics.ModelPhysicsRuntime;
import mchorse.bbs_mod.cubic.render.CubicRenderer.PivotFrame;
import mchorse.bbs_mod.cubic.render.ModelPivotFrames;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.utils.FormBone;
import mchorse.bbs_mod.forms.path.PathCurve;
import mchorse.bbs_mod.modifiers.LiveModifierClock;
import mchorse.bbs_mod.modifiers.constraint.ConstraintMember;
import mchorse.bbs_mod.modifiers.constraint.ConstraintTarget;
import mchorse.bbs_mod.modifiers.constraint.ConstraintTargets;
import mchorse.bbs_mod.modifiers.constraint.LimbConstraint;
import mchorse.bbs_mod.modifiers.constraint.LimbConstraints;
import mchorse.bbs_mod.modifiers.constraint.SplineIkGoal;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

/** Lays the chains of the Spline IK constraints over their paths, among the chains of the IK: the ones that hang from others go after them. */
public final class SplineIkApplier
{
    private static final float EPS = 1.0e-6F;
    /** So that something is left to hang the next bones from. */
    private static final float MIN_SCALE = 0.001F;

    /**
     * @param goal   what the constraint asks for
     * @param amount its influence
     * @param target where the path is, in the axes the model is posed in
     * @param curve  the path
     * @param ids    the bones, from the first one to the one of the constraint
     */
    public record Chain(SplineIkGoal goal, float amount, Matrix4f target, PathCurve curve, List<String> ids)
    {}

    private SplineIkApplier()
    {}

    /** @param placed where the form is, from what the root of its tree hangs from, or {@code null} when it is not known: there are none then */
    static List<Chain> compile(IModel model, ModelForm form, Matrix4f placed)
    {
        List<LimbConstraint> constraints = placed == null ? List.of() : LimbConstraints.of(form, LiveModifierClock.now()).bones();

        if (constraints.isEmpty())
        {
            return List.of();
        }

        Matrix4f space = new Matrix4f(placed).rotate(BoneConstraintApplier.getFacing(model));
        ConstraintTargets targets = ConstraintMember.getRoot(form).modifierPlayback.getConstraintTargets();
        String path = FormUtils.getPath(form);
        List<Chain> chains = new ArrayList<>();

        if (!(Math.abs(space.determinant()) > EPS * EPS))
        {
            return chains;
        }

        space.invert();

        for (LimbConstraint constraint : constraints)
        {
            if (constraint.goal() instanceof SplineIkGoal goal && model.getBone(constraint.bone()) != null)
            {
                ConstraintTarget target = targets.find(constraint, ConstraintMember.moved(path, constraint.bone()));

                if (target != null && target.path() != null)
                {
                    chains.add(new Chain(
                        goal, constraint.influence(), new Matrix4f(space).mul(target.place()), target.path().getCurve(),
                        ModelIKCache.chainIdsFor(model, constraint.bone(), goal.chain())
                    ));
                }
            }
        }

        return chains;
    }

    /** Whether an IK chain or the physics move some bone of a chain: they win, as they go by what the scene asks of them. */
    public static boolean isTaken(IModel model, ModelForm form, String bone, int length)
    {
        List<String> ids = ModelIKCache.chainIdsFor(model, bone, length);
        ModelIKCache.Compiled compiled = ModelIKCache.compile(model, form);

        for (ModelIKCache.CompiledChain chain : compiled == null ? List.<ModelIKCache.CompiledChain>of() : compiled.chains())
        {
            FormBone tip = form.bones.getBone(chain.tip());
            IKControl control = tip == null ? IKControl.DEFAULT : tip.ik.get();

            if (control.enabled && control.weight > 0F && !Collections.disjoint(ids, chain.chainRootToEffector()))
            {
                return true;
            }
        }

        return ModelPhysicsRuntime.isMoving(model, form, ids);
    }

    /** Where the bones of a chain start as they are posed, and where the last one ends. */
    public static List<Vector3f> getJoints(IModel model, List<String> ids)
    {
        Map<String, PivotFrame> frames = collect(model, ids);
        List<Vector3f> joints = new ArrayList<>();

        for (String id : ids)
        {
            if (frames.get(id) == null)
            {
                return List.of();
            }

            joints.add(new Vector3f(frames.get(id).position()));
        }

        String last = ids.get(ids.size() - 1);

        joints.add(getReach(model, last, frames.get(last), null).add(frames.get(last).position()));

        return joints;
    }

    private static Map<String, PivotFrame> collect(IModel model, List<String> ids)
    {
        Map<String, PivotFrame> frames = new HashMap<>();

        ModelPivotFrames.collect(model, new HashSet<>(ids), frames, null, true);

        return frames;
    }

    /** From where a bone starts to where it ends, which is where the next one does. */
    private static Vector3f getReach(IModel model, String id, PivotFrame frame, PivotFrame next)
    {
        if (next != null)
        {
            return new Vector3f(next.position()).sub(frame.position());
        }

        return BoneTail.getPosed(model, model.getBone(id), frame);
    }

    public static void apply(IModel model, Chain chain)
    {
        List<String> ids = chain.ids();
        int count = ids.size();
        List<Vector3f> posed = getJoints(model, ids);
        List<Vector3f> samples = CurveFit.getSamples(chain.curve());

        if (posed.isEmpty())
        {
            return;
        }

        samples.forEach(chain.target()::transformPosition);

        if (chain.goal().keep())
        {
            Vector3f back = new Vector3f(posed.get(0)).sub(samples.get(0));

            samples.forEach((sample) -> sample.add(back));
        }

        CurveChainSolver solver = CurveChainSolver.along(samples);

        if (!solver.hasCurve())
        {
            return;
        }

        float[] lengths = new float[count];

        for (int i = 0; i < count; i++)
        {
            /* Only what each one is of all of them counts when they are stretched */
            lengths[i] = chain.goal().stretch() && chain.goal().even() ? 1F : posed.get(i).distance(posed.get(i + 1));
        }

        CurveChainSolver.Joints joints = chain.goal().stretch() ? solver.stretchJoints(lengths) : solver.solveJoints(lengths);

        pose(model, chain, collect(model, ids), posed, joints);
    }

    private static void pose(IModel model, Chain chain, Map<String, PivotFrame> frames, List<Vector3f> posed, CurveChainSolver.Joints joints)
    {
        List<String> ids = chain.ids();
        float amount = chain.amount();
        PivotFrame first = frames.get(ids.get(0));
        Quaternionf parent = new Quaternionf(first.parentRotation());
        /* The same without the turns around the chain, which are of each bone: carried from one to the next they would change where the chain bends */
        Quaternionf plain = new Quaternionf(parent);
        /* What the points turn is seen the other way around from a model that is mirrored */
        float side = chain.target().determinant3x3() < 0F ? -1F : 1F;
        boolean shaped = chain.goal().stretch() || chain.goal().sized();

        BoneConstraintApplier.move(model.getBone(ids.get(0)), first, new Vector3f(joints.places().get(0)).sub(posed.get(0)).mul(amount));

        for (int i = 0; i < ids.size(); i++)
        {
            RigBone bone = model.getBone(ids.get(i));
            PivotFrame frame = frames.get(ids.get(i));
            PivotFrame next = i + 1 < ids.size() ? frames.get(ids.get(i + 1)) : null;
            Quaternionf back = new Quaternionf(frame.worldRotation()).conjugate();
            Vector3f from = back.transform(new Vector3f(posed.get(i + 1)).sub(posed.get(i)));
            Vector3f way = new Vector3f(joints.places().get(i + 1)).sub(joints.places().get(i));
            float along = joints.getMiddle(i);
            float thickness = chain.goal().sized() ? Math.max(MIN_SCALE, chain.curve().getSize(along)) : 1F;

            if (chain.goal().stretch() && from.lengthSquared() > EPS * EPS)
            {
                thickness = Math.max(MIN_SCALE, thickness * chain.goal().thickness().get(way.length() / from.length()));
            }

            Vector3f growth = getGrowth(from, way.length(), thickness);
            /* From how the model has it, turned as little as possible */
            Quaternionf laid = new Quaternionf(plain).mul(RestFrames.getRotation(bone));
            Quaternionf world = new Quaternionf();

            if (from.lengthSquared() > EPS * EPS && way.lengthSquared() > EPS * EPS)
            {
                laid.premul(new Quaternionf().rotationTo(laid.transform(new Vector3f(from).mul(growth)), way));
                world.rotationAxis((float) Math.toRadians(chain.goal().twist() + side * chain.curve().getRoll(along)), way.normalize());
            }

            world.mul(laid);

            Quaternionf local = new Quaternionf(parent).conjugate().mul(world);

            bone.setOrient(amount >= 1F ? local : bone.evaluatedRotation().slerp(local, amount));

            if (shaped)
            {
                scale(bone, frame, growth.lerp(new Vector3f(1F), 1F - amount), i > 0);
            }

            if (next != null)
            {
                /* What there is between this bone and the next one, like a bend */
                Quaternionf between = back.mul(next.parentRotation(), new Quaternionf());

                parent.set(world).mul(between);
                plain.set(laid).mul(between);
            }
        }
    }

    /** How much a bone grows on each of its axes: as thick as it is told, and along itself as much as it takes to be that long. */
    private static Vector3f getGrowth(Vector3f reach, float length, float thickness)
    {
        Vector3f growth = new Vector3f(thickness);
        int axis = reach.maxComponent();
        float own = Math.abs(reach.get(axis));

        if (own < EPS)
        {
            return growth;
        }

        float across = new Vector3f(reach).setComponent(axis, 0F).length() * thickness;

        return growth.setComponent(axis, Math.max(MIN_SCALE, (float) Math.sqrt(Math.max(0F, length * length - across * across)) / own));
    }

    /** The bones after the first one are as big as they are told, whatever the one above is: what they have of it is measured already. */
    private static void scale(RigBone bone, PivotFrame frame, Vector3f growth, boolean alone)
    {
        Vector3f scale = bone.getBoneTransform().scale.mul(growth);

        if (alone)
        {
            scale.mul(frame.scale());
            bone.setOwnScale(true);
        }
    }
}
