package mchorse.bbs_mod.cubic.ik.solver;

import mchorse.bbs_mod.utils.joml.Matrices;

import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * An IK tree in world (model) space: union of one or more overlapping chains.
 */
public final class IKTree
{
    /** Joints in parents-first order (a joint's ancestor sits earlier in the array). */
    public final IKJoint[] joints;

    /** Index of each joint's nearest captured ancestor; -1 = a root of the forest. */
    public final int[] parentIndex;

    /** Captured parent frame of each joint (its MODEL parent's world rotation at capture). */
    public final Quaternionf[] startParentRotation;

    /** One per merged chain: where its effector is and what it wants. */
    public final Effector[] effectors;

    /**
     * A chain's positional and orientational goal inside the tree.
     */
    public static final class Effector
    {
        /** Index of the chain's last directed joint in {@link #joints}. */
        public final int joint;

        /** World effector position at capture. */
        public final Vector3f startPosition = new Vector3f();

        /** World effector position at the current angles, refreshed by {@link #forward()}. */
        public final Vector3f position = new Vector3f();

        /** The goal this effector reaches for, world space. */
        public final Vector3f goal = new Vector3f();

        /** Solve priority, 0..1. */
        public float weight = 1F;

        /** Desired world orientation of {@link #joint}; {@code null} = position only. */
        public Quaternionf orientGoal;

        /** Length units one radian of orientation error is worth; scales the orientation rows. */
        public float orientWeight = 1F;

        public Effector(int joint)
        {
            this.joint = joint;
        }
    }

    /** [effector][joint]: whether the joint's turn moves that effector (tree ancestry). */
    private final boolean[][] moves;

    public IKTree(int jointCount, int effectorCount)
    {
        this.joints = new IKJoint[jointCount];
        this.parentIndex = new int[jointCount];
        this.startParentRotation = new Quaternionf[jointCount];
        this.effectors = new Effector[effectorCount];
        this.moves = new boolean[effectorCount][jointCount];

        for (int i = 0; i < jointCount; i++)
        {
            this.joints[i] = new IKJoint();
            this.parentIndex[i] = -1;
            this.startParentRotation[i] = new Quaternionf();
        }
    }

    /** Sets effector {@code e} to ride joint {@code joint}; call after parentIndex is filled. */
    public Effector effector(int e, int joint)
    {
        Effector effector = new Effector(joint);

        this.effectors[e] = effector;

        for (int j = joint; j >= 0; j = this.parentIndex[j])
        {
            this.moves[e][j] = true;
        }

        return effector;
    }

    /** Whether turning joint {@code joint} moves effector {@code e}. */
    public boolean moves(int e, int joint)
    {
        return this.moves[e][joint];
    }

    /** Total captured arc length from the given chain root joint down to effector {@code e} — its reach. */
    public float reach(int e)
    {
        Effector effector = this.effectors[e];
        float total = effector.startPosition.distance(this.joints[effector.joint].startPosition);
        int j = effector.joint;

        while (this.parentIndex[j] >= 0)
        {
            int parent = this.parentIndex[j];

            total += this.joints[j].startPosition.distance(this.joints[parent].startPosition);
            j = parent;
        }

        return total;
    }

    /** The forest-root joint the effector's branch hangs from. */
    public int rootOf(int e)
    {
        int j = this.effectors[e].joint;

        while (this.parentIndex[j] >= 0)
        {
            j = this.parentIndex[j];
        }

        return j;
    }

    /**
     * Re-poses the whole tree from the current {@link IKJoint#angles}.
     */
    public void forward()
    {
        for (int i = 0; i < this.joints.length; i++)
        {
            IKJoint joint = this.joints[i];
            int parent = this.parentIndex[i];

            if (parent < 0)
            {
                joint.position.set(joint.startPosition);
                joint.parentRotation.set(this.startParentRotation[i]);
            }
            else
            {
                IKJoint ancestor = this.joints[parent];
                Quaternionf delta = delta(ancestor);

                joint.parentRotation.set(delta).mul(this.startParentRotation[i]);

                Vector3f segment = new Vector3f(joint.startPosition).sub(ancestor.startPosition);

                delta.transform(segment);
                joint.position.set(ancestor.position).add(segment);
            }

            joint.worldRotation.set(joint.parentRotation).mul(Matrices.toLocalRotationZYXRadians(joint.angles));
        }

        for (Effector effector : this.effectors)
        {
            IKJoint last = this.joints[effector.joint];
            Vector3f segment = new Vector3f(effector.startPosition).sub(last.startPosition);

            delta(last).transform(segment);
            effector.position.set(last.position).add(segment);
        }
    }

    /** How far the joint's world rotation moved from capture: {@code worldRot · startWorldRot⁻¹}. */
    private static Quaternionf delta(IKJoint joint)
    {
        return new Quaternionf(joint.worldRotation).mul(new Quaternionf(joint.startWorldRotation).conjugate());
    }

    /**
     * The world axis the given rotation channel currently turns about — the Jacobian column direction.
     */
    public Vector3f channelAxis(int jointIndex, int axis, Vector3f dest)
    {
        IKJoint joint = this.joints[jointIndex];

        if (axis == 0)
        {
            return joint.worldRotation.transform(dest.set(1F, 0F, 0F));
        }

        if (axis == 1)
        {
            return new Quaternionf(joint.parentRotation).rotateZ(joint.angles.z).transform(dest.set(0F, 1F, 0F));
        }

        return joint.parentRotation.transform(dest.set(0F, 0F, 1F));
    }

    /**
     * Rigidly rotates joint {@code index} — and with it everything below — by the world rotation {@code delta}.
     */
    public void rotateJointWorld(int index, Quaternionf delta)
    {
        IKJoint joint = this.joints[index];
        Quaternionf world = new Quaternionf(delta).mul(joint.worldRotation);
        Quaternionf local = new Quaternionf(joint.parentRotation).conjugate().mul(world);

        Matrices.toCompatibleEulerZYXRadians(local, joint.angles, joint.angles);
        joint.clampLimits();
        this.forward();
    }
}
