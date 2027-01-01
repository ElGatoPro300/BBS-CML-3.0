package mchorse.bbs_mod.forms.forms.utils;

import mchorse.bbs_mod.cubic.constraints.BoneConstraint;
import mchorse.bbs_mod.cubic.ik.IKControl;
import mchorse.bbs_mod.cubic.ik.IKMode;
import mchorse.bbs_mod.cubic.ik.JointDoF;
import mchorse.bbs_mod.cubic.physics.PhysicsControl;
import mchorse.bbs_mod.settings.values.core.ValueBoneConstraint;
import mchorse.bbs_mod.settings.values.core.ValueBoneDrivers;
import mchorse.bbs_mod.settings.values.core.ValueBoneIK;
import mchorse.bbs_mod.settings.values.core.ValueBoneLook;
import mchorse.bbs_mod.settings.values.core.ValueBoneNames;
import mchorse.bbs_mod.settings.values.core.ValueBonePhysics;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueJointDoF;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;

/**
 * One bone of a model form, as a group of the bone's own properties.
 */
public class FormBone extends ValueGroup
{
    /** A mark with no color of its own: it has the common one of the overlay. */
    public static final int NO_COLOR = -1;

    /* The IK chain this bone is the tip of. The addresses and modes are the chain's structure;
     * the animatable scalars (weight, softness, pole angle, enabled) live in ik. */
    public final ValueString ikTarget = new ValueString("ik_target", "");
    public final ValueString ikPoleTarget = new ValueString("ik_pole_target", "");
    public final ValueInt ikChainLength = new ValueInt("ik_chain_length", 0);
    public final ValueBoolean ikTipRotation = new ValueBoolean("ik_tip_rotation", false);
    public final ValueBoolean ikStretch = new ValueBoolean("ik_stretch", false);
    public final ValueBoolean ikSquash = new ValueBoolean("ik_squash", false);
    public final ValueBoolean ikClassic = new ValueBoolean("ik_classic", false);
    /** The chain folds the joint inside its limb (an elbow or a knee of one bone). */
    public final ValueBoolean ikBend = new ValueBoolean("ik_bend", false);
    /** How the bone goes after its target: as the tip of a chain, looking at it, or as the end of a chain over a curve ({@link IKMode}). */
    public final ValueString ikMode = new ValueString("ik_mode", "");
    public final ValueBoneLook ikLook = new ValueBoneLook("ik_look");
    /** The bones the curve goes through before its target. */
    public final ValueBoneNames ikPoints = new ValueBoneNames("ik_points");
    /** What the bone copies from other ones, its controls. */
    public final ValueBoneDrivers drivers = new ValueBoneDrivers("drivers");
    /** The color of the mark of the target of the chain, to tell one from another. */
    public final ValueInt ikTargetColor = new ValueInt("ik_target_color", NO_COLOR).color();
    /** Whether the bone has a mark of its own to click, as the hip, though no chain goes after it. */
    public final ValueBoolean boneController = new ValueBoolean("bone_controller", false);
    public final ValueInt boneControllerColor = new ValueInt("bone_controller_color", NO_COLOR).color();
    public final ValueBoneIK ik = new ValueBoneIK("ik", new IKControl());

    /** The bone's joint freedom for any IK chain that solves through it (locks, limits, stiffness). */
    public final ValueJointDoF joint = new ValueJointDoF("joint", new JointDoF());

    /** The rotation limits that the bones had before Limit Rotation. Only what loads or converts old data has something here: {@code LimitRotationMigration} takes it. */
    public final ValueBoneConstraint constraints = new ValueBoneConstraint("constraints", new BoneConstraint());

    /* The physics chain this bone is the root of (physicsEnd names the chain's last bone
     * down the hierarchy). The addresses and the simulation's configuration are static; the
     * animatable scalars (weight, gravity, damping, stiffness, enabled) live in physics. */
    public final ValueString physicsEnd = new ValueString("physics_end", "");
    public final ValueString physicsTargetBone = new ValueString("physics_target_bone", "");
    public final ValueInt physicsIterations = new ValueInt("physics_iterations", 4);
    public final ValueBoolean physicsCollisions = new ValueBoolean("physics_collisions", false);
    public final ValueFloat physicsRadius = new ValueFloat("physics_radius", 0.1F);
    public final ValueBoolean physicsRelativeGravity = new ValueBoolean("physics_relative_gravity", false);
    public final ValueFloat physicsGravityRotateX = new ValueFloat("physics_gravity_rotate_x", 0F);
    public final ValueFloat physicsGravityRotateY = new ValueFloat("physics_gravity_rotate_y", 0F);
    public final ValueFloat physicsGravityRotateZ = new ValueFloat("physics_gravity_rotate_z", 0F);
    public final ValueBonePhysics physics = new ValueBonePhysics("physics", new PhysicsControl());

    public FormBone(String id)
    {
        super(id);

        this.ikTarget.invisible();
        this.ikPoleTarget.invisible();
        this.ikChainLength.invisible();
        this.ikTipRotation.invisible();
        this.ikStretch.invisible();
        this.ikSquash.invisible();
        this.ikClassic.invisible();
        this.ikBend.invisible();
        this.ikMode.invisible();
        this.ikLook.invisible();
        this.ikPoints.invisible();
        this.drivers.invisible();
        this.ikTargetColor.invisible();
        this.boneController.invisible();
        this.boneControllerColor.invisible();
        this.ik.invisible();
        this.joint.invisible();
        this.constraints.invisible();
        this.physicsEnd.invisible();
        this.physicsTargetBone.invisible();
        this.physicsIterations.invisible();
        this.physicsCollisions.invisible();
        this.physicsRadius.invisible();
        this.physicsRelativeGravity.invisible();
        this.physicsGravityRotateX.invisible();
        this.physicsGravityRotateY.invisible();
        this.physicsGravityRotateZ.invisible();
        this.physics.invisible();

        this.add(this.ikTarget);
        this.add(this.ikPoleTarget);
        this.add(this.ikChainLength);
        this.add(this.ikTipRotation);
        this.add(this.ikStretch);
        this.add(this.ikSquash);
        this.add(this.ikClassic);
        this.add(this.ikBend);
        this.add(this.ikMode);
        this.add(this.ikLook);
        this.add(this.ikPoints);
        this.add(this.drivers);
        this.add(this.ikTargetColor);
        this.add(this.boneController);
        this.add(this.boneControllerColor);
        this.add(this.ik);
        this.add(this.joint);
        this.add(this.constraints);
        this.add(this.physicsEnd);
        this.add(this.physicsTargetBone);
        this.add(this.physicsIterations);
        this.add(this.physicsCollisions);
        this.add(this.physicsRadius);
        this.add(this.physicsRelativeGravity);
        this.add(this.physicsGravityRotateX);
        this.add(this.physicsGravityRotateY);
        this.add(this.physicsGravityRotateZ);
        this.add(this.physics);
    }

    public boolean hasPhysicsChain()
    {
        return !this.physicsEnd.get().isEmpty();
    }

    public IKMode getMode()
    {
        return IKMode.of(this.ikMode.get());
    }

    /** The bones that take part, from this one up; 0 is all of them. Only this one looks. */
    public int getChainLength()
    {
        return this.getMode() == IKMode.LOOK ? 1 : this.ikChainLength.get();
    }

    public boolean hasChain()
    {
        return !this.ikTarget.get().isEmpty();
    }

    @Override
    public boolean isDefault()
    {
        return !this.hasChain()
            && this.ikPoleTarget.get().isEmpty()
            && this.ikChainLength.get() == 0
            && !this.ikTipRotation.get()
            && !this.ikStretch.get()
            && !this.ikSquash.get()
            && !this.ikClassic.get()
            && !this.ikBend.get()
            && this.ikMode.get().isEmpty()
            && this.ikLook.isDefault()
            && this.ikPoints.get().isEmpty()
            && this.drivers.get().isEmpty()
            && this.ikTargetColor.get() == NO_COLOR
            && !this.boneController.get()
            && this.boneControllerColor.get() == NO_COLOR
            && this.ik.get().isDefault()
            && this.joint.get().isFree()
            && this.constraints.getOriginalValue().isDefault()
            && !this.hasPhysicsChain()
            && this.physicsTargetBone.get().isEmpty()
            && this.physicsIterations.get() == 4
            && !this.physicsCollisions.get()
            && this.physicsRadius.get() == 0.1F
            && !this.physicsRelativeGravity.get()
            && this.physicsGravityRotateX.get() == 0F
            && this.physicsGravityRotateY.get() == 0F
            && this.physicsGravityRotateZ.get() == 0F
            && this.physics.get().isDefault();
    }
}
