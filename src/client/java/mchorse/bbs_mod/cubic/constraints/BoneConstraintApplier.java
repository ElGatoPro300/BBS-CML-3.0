package mchorse.bbs_mod.cubic.constraints;

import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.cubic.RigBone;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.ik.RestFrames;
import mchorse.bbs_mod.cubic.render.CubicRenderer.PivotFrame;
import mchorse.bbs_mod.cubic.render.ModelPivotFrames;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.utils.BoneMove;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCacheEntry;
import mchorse.bbs_mod.modifiers.LiveModifierClock;
import mchorse.bbs_mod.modifiers.constraint.ConstraintFrame;
import mchorse.bbs_mod.modifiers.constraint.ConstraintMember;
import mchorse.bbs_mod.modifiers.constraint.ConstraintPose;
import mchorse.bbs_mod.modifiers.constraint.ConstraintReading;
import mchorse.bbs_mod.modifiers.constraint.ConstraintTargets;
import mchorse.bbs_mod.modifiers.constraint.LimbConstraint;
import mchorse.bbs_mod.modifiers.constraint.LimbConstraints;
import mchorse.bbs_mod.modifiers.constraint.LimitRotationGoal;
import mchorse.bbs_mod.modifiers.constraint.SplineIkGoal;
import mchorse.bbs_mod.utils.MathUtils;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Puts the bones of a posed model where their constraints say: the ones above go first, as an eye goes with the head that looks too, and the ones of the
 * same bone in the order of the list.
 */
public final class BoneConstraintApplier
{
    private static final float PIXELS = 16F;
    private static final float SINGULAR = 1.0E-12F;
    /** How close to 1 the product of two turns is when they are the same one. */
    private static final float SAME_TURN = 1.0E-6F;

    private BoneConstraintApplier()
    {}

    /** @param placed where the form is, from what the root of its tree hangs from; {@code null} when it is not in a scene: only the limits act then */
    static void apply(IModel model, ModelForm form, Matrix4f placed)
    {
        List<LimbConstraint> constraints = LimbConstraints.of(form, LiveModifierClock.now()).bones();

        if (!constraints.isEmpty())
        {
            apply(model, constraints, placed, FormUtils.getPath(form), ConstraintMember.getRoot(form).modifierPlayback.getConstraintTargets());
        }
    }

    /** @param path where the form is in its tree */
    public static void apply(IModel model, List<LimbConstraint> constraints, Matrix4f placed, String path, ConstraintTargets targets)
    {
        Quaternionf facing = getFacing(model);
        Matrix4f space = placed == null ? null : new Matrix4f(placed).rotate(facing);

        if (space != null && !(Math.abs(space.determinant()) > SINGULAR))
        {
            space = null;
        }

        List<LimbConstraint> ordered = new ArrayList<>(constraints);

        ordered.sort(Comparator.comparingInt((constraint) -> getDepth(model.getBone(constraint.bone()))));

        for (LimbConstraint constraint : ordered)
        {
            /* Those went with the IK */
            if (constraint.goal() instanceof SplineIkGoal)
            {
                continue;
            }

            RigBone bone = model.getBone(constraint.bone());
            String moved = ConstraintMember.moved(path, constraint.bone());

            if (bone != null && constraint.goal() instanceof LimitRotationGoal limits)
            {
                limit(bone, limits, constraint.influence());
            }
            else if (bone != null && space != null && targets.find(constraint, moved) != null)
            {
                apply(model, bone, constraint, moved, targets, space, facing);
            }
        }
    }

    /**
     * Limits the turn that the bone ends with, and not the one of its pose: its angles are taken on the side nearest to the ones of the pose, which does
     * not jump from a frame to the next, and written back as its orientation. So what the IK or the physics did survives the limit.
     */
    private static void limit(RigBone bone, LimitRotationGoal limits, float influence)
    {
        Vector3f angles = bone.toCompatibleEuler(new Vector3f());

        limits.clamp(angles, bone.fromDegrees());

        Quaternionf limited = bone.orientFromEuler(angles);

        bone.setOrient(influence >= 1F ? limited : new Quaternionf(bone.evaluatedRotation()).slerp(limited, influence));
    }

    private static int getDepth(RigBone bone)
    {
        int depth = 0;

        for (RigBone at = bone; at != null; at = at.getParentBone())
        {
            depth += 1;
        }

        return depth;
    }

    /** The bones of a model are posed looking back, but for the skinned ones, which are turned only when they are captured. */
    public static Quaternionf getFacing(IModel model)
    {
        return model.isFacingFlipped() ? new Quaternionf() : new Quaternionf().rotationY(MathUtils.PI);
    }

    private static void apply(IModel model, RigBone bone, LimbConstraint constraint, String target, ConstraintTargets targets, Matrix4f space, Quaternionf facing)
    {
        Map<String, PivotFrame> frames = new HashMap<>();

        ModelPivotFrames.collect(model, Set.of(bone.getBoneName()), frames, null, true);

        PivotFrame frame = frames.get(bone.getBoneName());

        if (frame == null)
        {
            return;
        }

        /* A bone is turned from how it is at rest: what looks ahead then is its front, whatever axes its rig has */
        Quaternionf rest = RestFrames.get(bone).getUnnormalizedRotation(new Quaternionf()).mul(RestFrames.getRotation(bone));
        Quaternionf front = new Quaternionf(rest).conjugate().mul(new Quaternionf(facing).conjugate());
        Quaternionf turned = space.getUnnormalizedRotation(new Quaternionf());
        ConstraintPose own = new ConstraintPose(
            space.transformPosition(new Vector3f(frame.position())),
            new Quaternionf(turned).mul(frame.worldRotation()).mul(front),
            space.getScale(new Vector3f()).mul(frame.scale()).mul(bone.getBoneTransform().scale)
        );
        ConstraintPose goal = targets.solve(constraint, target, own, () -> getBase(bone, frame, own, space, facing));
        ConstraintPose reached = goal == null ? null : own.towards(goal, constraint.influence());

        if (reached == null || !reached.isFinite())
        {
            return;
        }

        Vector3f moved = space.invert(new Matrix4f()).transformDirection(new Vector3f(reached.place()).sub(own.place()));

        move(bone, frame, moved);
        bone.getBoneTransform().scale.mul(own.getGrowth(reached));

        /* One that is not turned keeps its angles, which the limits that go next read */
        if (Math.abs(own.turn().dot(reached.turn())) < 1F - SAME_TURN)
        {
            Quaternionf world = turned.conjugate().mul(reached.turn()).mul(front.conjugate());

            bone.setOrient(new Quaternionf(frame.parentRotation()).conjugate().mul(world).normalize());
        }
    }

    /** Where the ones above leave a bone: what its pose does is measured from there. */
    private static ConstraintFrame getBase(RigBone bone, PivotFrame frame, ConstraintPose own, Matrix4f space, Quaternionf facing)
    {
        Vector3f moved = RestFrames.getMoved(bone);
        Vector3f grown = RestFrames.getGrown(bone);
        Matrix4f unscale = bone.createUnscaleMatrix();

        if (unscale != null)
        {
            /* It is moved before the scale of the ones above is taken back, and the frame is measured after */
            unscale.invert(new Matrix4f()).transformDirection(moved);
        }

        new Quaternionf(frame.parentRotation()).transform(moved.mul(frame.scale()));

        return new ConstraintFrame(
            new Vector3d(own.place()).sub(new Vector3d(space.transformDirection(moved))),
            space.getUnnormalizedRotation(new Quaternionf()).mul(frame.parentRotation()).mul(getRestTurn(bone, facing)),
            new Vector3f(divide(own.size().x, grown.x), divide(own.size().y, grown.y), divide(own.size().z, grown.z))
        );
    }

    /** What takes back the turn of the ones above at rest from the axes a bone is moved in. */
    private static Quaternionf getRestTurn(RigBone bone, Quaternionf facing)
    {
        return new Quaternionf(facing).mul(RestFrames.get(bone).getUnnormalizedRotation(new Quaternionf())).conjugate();
    }

    /**
     * What a bone says as a target.
     *
     * @param captured where it is, as its model captures it
     */
    public static ConstraintReading read(IModel model, RigBone bone, MatrixCacheEntry captured)
    {
        Quaternionf facing = getFacing(model);
        /* What is attached to a bone is turned around with it in the models that look back */
        Quaternionf above = new Quaternionf(facing).mul(getRestTurn(bone, facing));
        Quaternionf front = new Quaternionf(facing).mul(new Quaternionf(RestFrames.getRotation(bone)).conjugate()).mul(getRestTurn(bone, facing));
        Quaternionf base = captured.origin().getUnnormalizedRotation(new Quaternionf()).mul(above);
        Quaternionf turn = captured.matrix().getUnnormalizedRotation(new Quaternionf()).mul(front);
        BoneMove move = captured.move();
        Vector3d place = move == null ? new Vector3d() : new Quaternionf(above).conjugate().transform(new Vector3d(move.place()));

        return new ConstraintReading(front, new ConstraintFrame(place, base.conjugate().mul(turn), move == null ? new Vector3f(1F) : move.size()));
    }

    /**
     * Moves a bone with what its pose moves it by, so what hangs from it goes too.
     *
     * @param frame where it is, measured with {@link ModelPivotFrames}
     * @param moved how much, in the axes of the frame; it is changed
     */
    public static void move(RigBone bone, PivotFrame frame, Vector3f moved)
    {
        Vector3f scale = frame.scale();
        Matrix4f unscale = bone.createUnscaleMatrix();
        Vector3f local = new Quaternionf(frame.parentRotation()).conjugate().transform(moved);

        local.set(divide(local.x, scale.x), divide(local.y, scale.y), divide(local.z, scale.z));

        if (unscale != null)
        {
            /* It is moved before the scale of the ones above is taken back from it, and the frame is measured after */
            unscale.get3x3(new Matrix3f()).transform(local);
        }

        if (bone instanceof ModelGroup)
        {
            /* In pixels, and to the other side */
            local.mul(-PIXELS, PIXELS, PIXELS);
        }

        bone.getBoneTransform().translate.add(local);
    }

    private static float divide(float value, float scale)
    {
        return Math.abs(scale) < SINGULAR ? 0F : value / scale;
    }
}
