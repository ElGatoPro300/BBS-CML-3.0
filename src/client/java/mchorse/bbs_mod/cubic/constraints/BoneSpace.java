package mchorse.bbs_mod.cubic.constraints;

import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.cubic.RigBone;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.ik.RestFrames;
import mchorse.bbs_mod.cubic.render.CubicRenderer.PivotFrame;
import mchorse.bbs_mod.forms.renderers.utils.BoneMove;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCacheEntry;
import mchorse.bbs_mod.modifiers.constraint.ConstraintFrame;
import mchorse.bbs_mod.modifiers.constraint.ConstraintPose;
import mchorse.bbs_mod.modifiers.constraint.ConstraintReading;
import mchorse.bbs_mod.utils.MathUtils;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.joml.Vector3f;

/**
 * Where a bone is and looks in the scene, and the other way around: what moving it there is in its own axes. The axes a model is posed in, the ones of a bone at rest
 * and the ones of what is attached to it are not the same, and this is the only place that knows how they go together. The constraints, the IK of the curves and
 * what reads a bone as a target ask here. Nothing in it knows what a constraint asks for.
 */
public final class BoneSpace
{
    private static final float PIXELS = 16F;
    private static final float SINGULAR = 1.0E-12F;

    private BoneSpace()
    {}

    /** The bones of a model are posed looking back, but for the skinned ones, which are turned only when they are captured. */
    public static Quaternionf getFacing(IModel model)
    {
        return model.isFacingFlipped() ? new Quaternionf() : new Quaternionf().rotationY(MathUtils.PI);
    }

    /**
     * Where a bone is in the scene, turned by its front.
     *
     * @param space from the axes the model is posed in to the scene
     */
    static ConstraintPose getPose(RigBone bone, PivotFrame frame, Matrix4f space, Quaternionf facing)
    {
        ConstraintPose axes = ConstraintPose.of(space);

        return new ConstraintPose(
            space.transformPosition(new Vector3f(frame.position())),
            axes.turn().mul(ConstraintPose.mirror(new Quaternionf(frame.worldRotation()).mul(getFront(bone, facing)), axes.size())),
            new Vector3f(axes.size()).mul(frame.scale()).mul(bone.getBoneTransform().scale)
        );
    }

    /** Where the ones above leave a bone: what its pose does is measured from there. */
    static ConstraintFrame getBase(RigBone bone, PivotFrame frame, ConstraintPose own, Matrix4f space, Quaternionf facing)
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

    /** A bone is turned from how it is at rest: what looks ahead then is its front, whatever axes its rig has. */
    static Quaternionf getFront(RigBone bone, Quaternionf facing)
    {
        Quaternionf rest = RestFrames.get(bone).getUnnormalizedRotation(new Quaternionf()).mul(RestFrames.getRotation(bone));

        return rest.conjugate().mul(new Quaternionf(facing).conjugate());
    }

    /** What takes back the turn of the ones above at rest from the axes a bone is moved in. */
    private static Quaternionf getRestTurn(RigBone bone, Quaternionf facing)
    {
        return new Quaternionf(facing).mul(RestFrames.get(bone).getUnnormalizedRotation(new Quaternionf())).conjugate();
    }

    /** The front of a bone in the axes of what is attached to it. */
    static Quaternionf getAttachedFront(RigBone bone, Quaternionf facing)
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
     * @param frame where it is, measured with {@link mchorse.bbs_mod.cubic.render.ModelPivotFrames}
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
