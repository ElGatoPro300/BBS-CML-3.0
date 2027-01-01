package mchorse.bbs_mod.cubic.constraints;

import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.cubic.RigBone;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.ik.BoneTail;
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
import mchorse.bbs_mod.modifiers.constraint.LookAtGoal;
import mchorse.bbs_mod.modifiers.constraint.SplineIkGoal;
import mchorse.bbs_mod.utils.MathUtils;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Puts the bones of a posed model where their constraints say: the ones above go first, as an eye goes with the head that looks too, and the ones of the
 * same bone in the order of the list. A bone that looks at another one of the model reads where that one is right here, so it goes after what moves it.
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

        for (LimbConstraint constraint : sort(model, constraints, path))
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
            else if (isInside(model, constraint, path))
            {
                /* What is in the model does not need to know where that is */
                if (!targets.isFailed(constraint, moved) && (space != null || placed == null))
                {
                    look(model, bone, constraint, path, space == null ? new Matrix4f().rotate(facing) : space, facing);
                }
            }
            else if (bone != null && space != null && targets.find(constraint, moved) != null)
            {
                apply(model, bone, constraint, moved, targets, space, facing);
            }
        }
    }

    /** The bone of the same form that a constraint goes after, or {@code null} when its target is something else. */
    private static RigBone getTarget(IModel model, LimbConstraint constraint, String path)
    {
        String prefix = path.isEmpty() ? "" : path + "/";

        return constraint.isOwn() && constraint.member().startsWith(prefix) ? model.getBone(constraint.member().substring(prefix.length())) : null;
    }

    /**
     * Whether a bone looks at another one of its model, which is read where the bones are posed. All the others have to be known before. What is attached to
     * a limb that bends is not at the limb, so that one is asked for as it is attached.
     */
    public static boolean isInside(IModel model, LimbConstraint constraint, String path)
    {
        if (!(constraint.goal() instanceof LookAtGoal) || model.getBone(constraint.bone()) == null)
        {
            return false;
        }

        RigBone target = getTarget(model, constraint, path);

        return target != null && !isCarried(target, constraint.bone()) && !(target instanceof ModelGroup group && group.joint != null);
    }

    private static boolean isCarried(RigBone bone, String above)
    {
        for (RigBone at = bone; at != null; at = at.getParentBone())
        {
            if (at.getBoneName().equals(above))
            {
                return true;
            }
        }

        return false;
    }

    private static List<LimbConstraint> sort(IModel model, List<LimbConstraint> constraints, String path)
    {
        List<LimbConstraint> ordered = new ArrayList<>(constraints);

        ordered.sort(Comparator.comparingInt((constraint) -> getDepth(model.getBone(constraint.bone()))));

        if (ordered.size() < 2 || ordered.stream().noneMatch((constraint) -> isInside(model, constraint, path)))
        {
            return ordered;
        }

        Set<LimbConstraint> sorted = Collections.newSetFromMap(new IdentityHashMap<>());
        List<LimbConstraint> result = new ArrayList<>();

        ordered.forEach((constraint) -> visit(model, constraint, ordered, path, sorted, result));

        return result;
    }

    private static void visit(IModel model, LimbConstraint constraint, List<LimbConstraint> ordered, String path, Set<LimbConstraint> sorted, List<LimbConstraint> result)
    {
        if (!sorted.add(constraint))
        {
            return;
        }

        RigBone bone = model.getBone(constraint.bone());
        RigBone target = isInside(model, constraint, path) ? getTarget(model, constraint, path) : null;
        boolean before = true;

        for (LimbConstraint other : ordered)
        {
            boolean same = other.bone().equals(constraint.bone());

            before &= other != constraint;

            if (other != constraint && (same ? before : isCarried(bone, other.bone()) || isCarried(target, other.bone())))
            {
                visit(model, other, ordered, path, sorted, result);
            }
        }

        result.add(constraint);
    }

    /** Looks at another bone of the model, from where both are now. */
    private static void look(IModel model, RigBone bone, LimbConstraint constraint, String path, Matrix4f space, Quaternionf facing)
    {
        RigBone target = getTarget(model, constraint, path);
        LookAtGoal goal = (LookAtGoal) constraint.goal();
        Map<String, PivotFrame> frames = new HashMap<>();

        ModelPivotFrames.collect(model, Set.of(bone.getBoneName(), target.getBoneName()), frames, null, true);

        PivotFrame frame = frames.get(bone.getBoneName());
        PivotFrame seen = frames.get(target.getBoneName());

        if (frame == null || seen == null)
        {
            return;
        }

        ConstraintPose own = getPose(bone, frame, space, facing);
        ConstraintPose other = getPose(target, seen, space, facing);

        if (goal.along() > 0F)
        {
            other.place().add(space.transformDirection(BoneTail.getPosed(model, target, seen).mul(goal.along())));
        }

        /* In the axes of what is attached to it, as the targets that are somewhere else */
        Vector3f sides = ConstraintPose.getSides(ConstraintPose.of(space).size());
        Matrix4f place = new Matrix4f().translation(other.place())
            .rotate(other.turn().mul(ConstraintPose.mirror(getAttachedFront(target, facing).conjugate(), sides))).scale(sides);
        Vector3f ahead = goal.forward().get();

        if (goal.rest())
        {
            Vector3f way = getRestPlace(model, target, goal.along()).sub(RestFrames.get(bone).getTranslation(new Vector3f()));

            if (way.lengthSquared() > SINGULAR)
            {
                ahead = facing.transform(way).normalize();
            }
        }

        reach(bone, frame, own, goal.look(own, place, ahead), constraint.influence(), space, facing);
    }

    /** Where a place along a bone is when the model is at rest. */
    private static Vector3f getRestPlace(IModel model, RigBone bone, float along)
    {
        Matrix4f rest = RestFrames.get(bone);

        return along > 0F
            ? rest.rotate(RestFrames.getRotation(bone), new Matrix4f()).transformPosition(BoneTail.get(model, bone).mul(along))
            : rest.getTranslation(new Vector3f());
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

        ConstraintPose own = getPose(bone, frame, space, facing);

        reach(bone, frame, own, targets.solve(constraint, target, own, () -> getBase(bone, frame, own, space, facing)), constraint.influence(), space, facing);
    }

    /** A bone is turned from how it is at rest: what looks ahead then is its front, whatever axes its rig has. */
    private static Quaternionf getFront(RigBone bone, Quaternionf facing)
    {
        Quaternionf rest = RestFrames.get(bone).getUnnormalizedRotation(new Quaternionf()).mul(RestFrames.getRotation(bone));

        return rest.conjugate().mul(new Quaternionf(facing).conjugate());
    }

    private static ConstraintPose getPose(RigBone bone, PivotFrame frame, Matrix4f space, Quaternionf facing)
    {
        ConstraintPose axes = ConstraintPose.of(space);

        return new ConstraintPose(
            space.transformPosition(new Vector3f(frame.position())),
            axes.turn().mul(ConstraintPose.mirror(new Quaternionf(frame.worldRotation()).mul(getFront(bone, facing)), axes.size())),
            new Vector3f(axes.size()).mul(frame.scale()).mul(bone.getBoneTransform().scale)
        );
    }

    /** Takes a bone as much as the influence says to where all of a constraint would have it, or leaves it when that is nowhere. */
    private static void reach(RigBone bone, PivotFrame frame, ConstraintPose own, ConstraintPose goal, float influence, Matrix4f space, Quaternionf facing)
    {
        ConstraintPose reached = goal == null ? null : own.towards(goal, influence);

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
            ConstraintPose axes = ConstraintPose.of(space);
            Quaternionf world = ConstraintPose.mirror(axes.turn().conjugate().mul(reached.turn()), axes.size()).mul(getFront(bone, facing).conjugate());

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

        ConstraintPose axes = ConstraintPose.of(space);

        new Quaternionf(frame.parentRotation()).transform(moved.mul(frame.scale()));

        return new ConstraintFrame(
            new Vector3d(own.place()).sub(new Vector3d(space.transformDirection(moved))),
            axes.turn().mul(ConstraintPose.mirror(new Quaternionf(frame.parentRotation()).mul(getRestTurn(bone, facing)), axes.size())),
            new Vector3f(divide(own.size().x, grown.x), divide(own.size().y, grown.y), divide(own.size().z, grown.z))
        );
    }

    /** What takes back the turn of the ones above at rest from the axes a bone is moved in. */
    private static Quaternionf getRestTurn(RigBone bone, Quaternionf facing)
    {
        return new Quaternionf(facing).mul(RestFrames.get(bone).getUnnormalizedRotation(new Quaternionf())).conjugate();
    }

    /** The front of a bone in the axes of what is attached to it. */
    private static Quaternionf getAttachedFront(RigBone bone, Quaternionf facing)
    {
        return new Quaternionf(facing).mul(new Quaternionf(RestFrames.getRotation(bone)).conjugate()).mul(getRestTurn(bone, facing));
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
        Quaternionf front = getAttachedFront(bone, facing);
        ConstraintPose from = ConstraintPose.of(captured.origin());
        Quaternionf base = from.turn().mul(ConstraintPose.mirror(above, from.size()));
        Quaternionf turn = ConstraintPose.of(captured.matrix()).turn().mul(ConstraintPose.mirror(front, from.size()));
        BoneMove move = captured.move();
        Vector3d place = move == null ? new Vector3d() : new Quaternionf(above).conjugate().transform(new Vector3d(move.place()));

        return new ConstraintReading(front, new ConstraintFrame(place, ConstraintPose.mirror(base.conjugate().mul(turn), from.size()), move == null ? new Vector3f(1F) : move.size()));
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
