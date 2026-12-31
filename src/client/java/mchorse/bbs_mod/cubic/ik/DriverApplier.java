package mchorse.bbs_mod.cubic.ik;

import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.cubic.RigBone;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.utils.FormBone;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/** Gives the bones what they copy from their controls. The controls count as the pose has them, so the order of the bones does not matter. */
final class DriverApplier
{
    private static final float PIXELS = 16F;

    private record Change(RigBone bone, DriverChannel channel, float value)
    {}

    private DriverApplier()
    {}

    static void apply(IModel model, ModelForm form)
    {
        List<Change> changes = null;

        for (BaseValue value : form.bones.getAll())
        {
            if (!(value instanceof FormBone formBone) || formBone.drivers.get().isEmpty())
            {
                continue;
            }

            RigBone bone = model.getBone(formBone.getId());

            for (BoneDriver driver : formBone.drivers.get())
            {
                RigBone control = bone == null || driver.control().isEmpty() ? null : model.getBone(driver.control());

                if (control != null && control != bone)
                {
                    changes = changes == null ? new ArrayList<>() : changes;

                    float given = driver.getValue(read(control, driver.from()));

                    if (driver.shared())
                    {
                        float before = getSum(changes, bone, driver.to());

                        given = driver.limit(before + given) - before;
                    }

                    changes.add(new Change(bone, driver.to(), given));
                }
            }
        }

        if (changes != null)
        {
            for (Change change : changes)
            {
                add(change.bone(), change.channel(), change.value());
            }
        }
    }

    private static float getSum(List<Change> changes, RigBone bone, DriverChannel channel)
    {
        float sum = 0F;

        for (Change change : changes)
        {
            sum += change.bone() == bone && change.channel() == channel ? change.value() : 0F;
        }

        return sum;
    }

    private static float read(RigBone bone, DriverChannel channel)
    {
        ModelGroup group = bone instanceof ModelGroup cubic ? cubic : null;
        Transform transform = bone.getBoneTransform();
        int axis = channel.getAxis();

        return switch (channel.getKind())
        {
            case MOVE -> group == null ? transform.translate.get(axis) * PIXELS : transform.translate.get(axis) - group.initial.translate.get(axis);
            case TURN -> (bone.toCompatibleEuler(new Vector3f()).get(axis) - (group == null ? 0F : group.initial.rotate.get(axis))) / bone.fromDegrees();
            case SCALE -> transform.scale.get(axis) - (group == null ? 1F : group.initial.scale.get(axis));
            case BEND -> group == null ? 0F : group.bend.get(axis);
        };
    }

    private static void add(RigBone bone, DriverChannel channel, float value)
    {
        ModelGroup group = bone instanceof ModelGroup cubic ? cubic : null;
        Transform transform = bone.getBoneTransform();
        int axis = channel.getAxis();

        switch (channel.getKind())
        {
            case MOVE -> add(transform.translate, axis, group == null ? value / PIXELS : value);
            case TURN ->
            {
                if (transform.rotationMode == Transform.RotationMode.QUATERNION)
                {
                    Vector3f euler = bone.toCompatibleEuler(new Vector3f());

                    transform.rotationMode = Transform.RotationMode.EULER;
                    transform.rotate.set(euler);
                    transform.rotate2.zero();
                }

                add(transform.rotate, axis, value * bone.fromDegrees());
            }
            case SCALE -> add(transform.scale, axis, value);
            case BEND ->
            {
                if (group != null)
                {
                    add(group.bend, axis, value);
                }
            }
        }
    }

    private static void add(Vector3f vector, int axis, float value)
    {
        vector.setComponent(axis, vector.get(axis) + value);
    }
}
