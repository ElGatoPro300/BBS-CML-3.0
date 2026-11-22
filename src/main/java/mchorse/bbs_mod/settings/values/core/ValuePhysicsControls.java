package mchorse.bbs_mod.settings.values.core;

import mchorse.bbs_mod.cubic.physics.PhysicsControl;
import mchorse.bbs_mod.cubic.physics.PhysicsControls;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.utils.FormBone;
import mchorse.bbs_mod.settings.values.base.BaseKeyframeFactoryValue;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.Map;

/**
 * Keyframeable physics scalar overrides on a {@link ModelForm}. Applying a runtime value
 * forwards each chain entry to the matching bone's {@code physics} runtime value.
 */
public class ValuePhysicsControls extends BaseKeyframeFactoryValue<PhysicsControls>
{
    public ValuePhysicsControls(String id, PhysicsControls value)
    {
        super(id, KeyframeFactories.PHYSICS, value);
    }

    @Override
    public void setRuntimeValue(PhysicsControls value)
    {
        super.setRuntimeValue(value);

        if (!(this.getParent() instanceof ModelForm modelForm))
        {
            return;
        }

        for (BaseValue entry : modelForm.bones.getAll())
        {
            if (entry instanceof FormBone bone)
            {
                bone.physics.setRuntimeValue(null);
            }
        }

        if (value == null)
        {
            return;
        }

        for (Map.Entry<String, PhysicsControl> entry : value.controls.entrySet())
        {
            modelForm.bones.getOrCreate(entry.getKey()).physics.setRuntimeValue(entry.getValue());
        }
    }
}
