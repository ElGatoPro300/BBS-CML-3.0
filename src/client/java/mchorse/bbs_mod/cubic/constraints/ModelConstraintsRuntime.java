package mchorse.bbs_mod.cubic.constraints;

import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.cubic.RigBone;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.utils.FormBone;
import mchorse.bbs_mod.modifiers.ModifiersFeatures;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.utils.MathUtils;

import org.joml.Vector3f;

/** The last stage of a model's pose: holds every constrained bone inside its rotation limits, after FK, IK and physics have posed it. */
public final class ModelConstraintsRuntime
{
    private ModelConstraintsRuntime()
    {}

    /**
     * Clamps the evaluated rotation of each constrained bone, not its FK channels: the rotation is decomposed to the euler branch nearest the channels
     * (stable from frame to frame), clamped per axis and written back as the bone's orientation, so an IK or physics result survives the limit
     * instead of being replaced by the clamped FK pose. The limits are in degrees whatever unit the rig keeps its channels in.
     */
    public static void apply(IModel model, ModelForm form)
    {
        if (model == null || form == null || !ModifiersFeatures.areConstraintsEnabled())
        {
            return;
        }

        for (BaseValue value : form.bones.getAll())
        {
            if (!(value instanceof FormBone formBone))
            {
                continue;
            }

            BoneConstraint constraint = formBone.constraints.get();
            RigBone bone = constraint.isActive() ? model.getBone(formBone.getId()) : null;

            if (bone != null)
            {
                Vector3f euler = bone.toCompatibleEuler(new Vector3f());

                clamp(euler, constraint, bone.fromDegrees());
                bone.setOrient(bone.orientFromEuler(euler));
            }
        }
    }

    /** An axis whose switch is off stays free instead of being pinned to whatever its unused limits say. */
    private static void clamp(Vector3f euler, BoneConstraint constraint, float scale)
    {
        if (constraint.limitX)
        {
            euler.x = clampAxis(euler.x, constraint.minX * scale, constraint.maxX * scale);
        }

        if (constraint.limitY)
        {
            euler.y = clampAxis(euler.y, constraint.minY * scale, constraint.maxY * scale);
        }

        if (constraint.limitZ)
        {
            euler.z = clampAxis(euler.z, constraint.minZ * scale, constraint.maxZ * scale);
        }
    }

    private static float clampAxis(float value, float min, float max)
    {
        return min > max ? MathUtils.clamp(value, max, min) : MathUtils.clamp(value, min, max);
    }
}
