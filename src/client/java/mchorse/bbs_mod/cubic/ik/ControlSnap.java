package mchorse.bbs_mod.cubic.ik;

import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.cubic.RigBone;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.render.CubicRenderer.PivotFrame;
import mchorse.bbs_mod.cubic.render.ModelPivotFrames;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.utils.pose.Pose;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

/**
 * Takes the controls of a model to where its pose has the limbs, so turning the IK on does not move them. The bones that slide keep
 * theirs: there is not one place for it.
 */
public final class ControlSnap
{
    private static final float PIXELS = 16F;
    /** A limb straighter than this says nothing about where its joint points to, in blocks. */
    private static final float STRAIGHT = 0.25F / PIXELS;
    /**
     * What is left to the reach of a limb that counts as straight, in parts of its softness. With less, the control goes so far that a foot
     * sinks into the ground when the hips go down.
     */
    private static final float SOFTEST = 0.07F;
    /** The bones of a chain with a joint in the middle. */
    private static final int LIMB = 3;

    private final IModel model;
    private final Pose pose;

    private ControlSnap(IModel model, Pose pose)
    {
        this.model = model;
        this.pose = pose;
    }

    /** @param pose the one the controls are moved in */
    public static void apply(IModel model, ModelForm form, Pose pose)
    {
        ModelIKCache.Compiled compiled = ModelIKCache.compile(model, form);
        List<RigLooks.Look> looks = RigLooks.getTurned(form);

        if (compiled == null && looks.isEmpty())
        {
            return;
        }

        ControlSnap snap = new ControlSnap(model, pose);

        model.resetPose();
        model.applyPose(pose);
        DriverApplier.apply(model, form);

        if (compiled != null)
        {
            compiled.chains().forEach((chain) -> snap.snapChain(chain, form.bones.getBone(chain.tip()).ik.get()));
        }

        looks.forEach(snap::snapLook);

        model.resetPose();
    }

    private void snapChain(ModelIKCache.CompiledChain chain, IKControl control)
    {
        List<String> ids = chain.chainRootToEffector();
        Map<String, PivotFrame> frames = this.collect(getBones(chain));

        if (!frames.keySet().containsAll(ids) || !frames.containsKey(chain.target()))
        {
            return;
        }

        Vector3f root = frames.get(ids.get(0)).position();
        Vector3f end = frames.get(chain.tip()).position();

        this.move(chain.target(), frames.get(chain.target()), this.getGoal(chain, frames, control.softness));

        if (chain.poleTarget().isEmpty())
        {
            return;
        }

        Vector3f line = new Vector3f(end).sub(root);
        Vector3f joint = chain.bend() ? BendLimbApplier.getJoint(this.model, ids, frames) : null;
        Vector3f side;

        if (joint != null)
        {
            side = BendLimbApplier.getSide(this.model, ids, frames);
        }
        else
        {
            boolean limb = chain.classic() && ids.size() == LIMB;

            joint = new Vector3f(frames.get(ids.get((ids.size() - 1) / 2)).position());
            side = limb ? getAcross(new Vector3f(joint).sub(root), line) : new Vector3f();

            if (side.length() < STRAIGHT)
            {
                side = getAcross(this.getRestSide(chain, frames.get(ids.get(0)), limb), line);
            }
        }

        if (side.lengthSquared() == 0F || line.lengthSquared() == 0F)
        {
            return;
        }

        line.normalize();
        side.normalize().rotateAxis((float) -Math.toRadians(control.poleAngle), line.x, line.y, line.z);

        /* As far as it is now. The target can carry it, so its place is read again */
        PivotFrame pole = this.collect(getBones(chain)).get(chain.poleTarget());

        this.move(chain.poleTarget(), pole, side.mul(this.getPoleDistance(chain)).add(joint));
    }

    /** The place of the end, or farther when the limb is so straight that the softness would keep it from getting there. */
    private Vector3f getGoal(ModelIKCache.CompiledChain chain, Map<String, PivotFrame> frames, float softness)
    {
        List<String> ids = chain.chainRootToEffector();
        Vector3f root = frames.get(ids.get(0)).position();
        Vector3f end = new Vector3f(frames.get(ids.get(ids.size() - 1)).position());
        float distance = end.distance(root);
        float reach = chain.bend() && BendLimbApplier.getLimb(this.model, ids) != null ? BendLimbApplier.getReach(this.model, ids, frames) : getReach(ids, frames);
        float soft = Math.min(softness, 1F) * reach;

        if (soft <= 0F || distance <= reach - soft)
        {
            return end;
        }

        /* The other way of IKTreeSolver#softGoal */
        float left = Math.max((reach - distance) / soft, SOFTEST);

        return end.sub(root).normalize(reach - soft - soft * (float) Math.log(left)).add(root);
    }

    private static float getReach(List<String> ids, Map<String, PivotFrame> frames)
    {
        float reach = 0F;

        for (int i = 1; i < ids.size(); i++)
        {
            reach += frames.get(ids.get(i)).position().distance(frames.get(ids.get(i - 1)).position());
        }

        return reach;
    }

    /**
     * Where the pole is from the root when nothing is posed, turned as the root is now.
     *
     * @param own whether the turn of the root itself counts. The solver of the trees takes the pole from the bone above and leaves that turn
     *            as the pose has it.
     */
    private Vector3f getRestSide(ModelIKCache.CompiledChain chain, PivotFrame root, boolean own)
    {
        RigBone bone = this.model.getBone(chain.chainRootToEffector().get(0));
        Matrix4f rest = RestFrames.get(bone);
        Quaternionf turn = rest.getUnnormalizedRotation(new Quaternionf());

        if (own)
        {
            turn.mul(RestFrames.getRotation(bone));
        }

        /* The solvers take it across the limb at rest, before they turn it */
        Vector3f place = rest.getTranslation(new Vector3f());
        Vector3f side = getAcross(this.getRestPlace(chain.poleTarget()).sub(place), this.getRestPlace(chain.tip()).sub(place));

        return new Quaternionf(own ? root.worldRotation() : root.parentRotation()).mul(turn.conjugate()).transform(side);
    }

    private float getPoleDistance(ModelIKCache.CompiledChain chain)
    {
        List<String> ids = chain.chainRootToEffector();
        Vector3f joint = chain.bend() ? this.getRestPlace(ids.get(0)).lerp(this.getRestPlace(chain.tip()), 0.5F) : this.getRestPlace(ids.get((ids.size() - 1) / 2));

        return Math.max(joint.distance(this.getRestPlace(chain.poleTarget())), 1F / PIXELS);
    }

    private Vector3f getRestPlace(String bone)
    {
        return RestFrames.get(this.model.getBone(bone)).getTranslation(new Vector3f());
    }

    /** The control goes in front of the bone as far as it is at rest. */
    private void snapLook(RigLooks.Look look)
    {
        Map<String, PivotFrame> frames = this.collect(List.of(look.bone(), look.target()));
        PivotFrame frame = frames.get(look.bone());
        PivotFrame target = frames.get(look.target());

        if (frame == null || target == null)
        {
            return;
        }

        RigBone bone = this.model.getBone(look.bone());
        Matrix4f rest = RestFrames.get(bone);
        Quaternionf turn = rest.getUnnormalizedRotation(new Quaternionf()).mul(RestFrames.getRotation(bone));
        Vector3f ahead = this.getRestPlace(look.target()).sub(rest.getTranslation(new Vector3f())).mul(frame.scale());

        this.move(look.target(), target, new Quaternionf(frame.worldRotation()).mul(turn.conjugate()).transform(ahead).add(frame.position()));
    }

    private static List<String> getBones(ModelIKCache.CompiledChain chain)
    {
        List<String> bones = new ArrayList<>(chain.chainRootToEffector());

        bones.add(chain.target());
        bones.add(chain.poleTarget());

        return bones;
    }

    private Map<String, PivotFrame> collect(List<String> bones)
    {
        Map<String, PivotFrame> frames = new HashMap<>();

        ModelPivotFrames.collect(this.model, new HashSet<>(bones), frames);

        return frames;
    }

    private void move(String name, PivotFrame frame, Vector3f place)
    {
        RigBone bone = this.model.getBone(name);

        if (frame == null || bone == null || frame.scale().x == 0F || frame.scale().y == 0F || frame.scale().z == 0F)
        {
            return;
        }

        Vector3f way = new Quaternionf(frame.parentRotation()).conjugate().transform(new Vector3f(place).sub(frame.position())).div(frame.scale());

        if (bone instanceof ModelGroup)
        {
            /* The X of a cubic model goes the other way */
            way.mul(-PIXELS, PIXELS, PIXELS);
        }

        this.pose.get(name).translate.add(way);
        bone.getBoneTransform().translate.add(way);
    }

    private static Vector3f getAcross(Vector3f vector, Vector3f axis)
    {
        float length = axis.lengthSquared();

        return length == 0F ? vector : vector.fma(-vector.dot(axis) / length, axis);
    }
}
