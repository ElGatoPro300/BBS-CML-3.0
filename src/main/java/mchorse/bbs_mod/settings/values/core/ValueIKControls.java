package mchorse.bbs_mod.settings.values.core;

import mchorse.bbs_mod.cubic.ik.IKControl;
import mchorse.bbs_mod.cubic.ik.IKControls;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.utils.FormBone;
import mchorse.bbs_mod.settings.values.base.BaseKeyframeFactoryValue;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.Map;

/**
 * Keyframeable IK scalar overrides on a {@link ModelForm}. Applying a runtime value
 * forwards each chain entry to the matching bone's {@code ik} runtime value.
 */
public class ValueIKControls extends BaseKeyframeFactoryValue<IKControls>
{
    public ValueIKControls(String id, IKControls value)
    {
        super(id, KeyframeFactories.IK, value);
    }

    @Override
    public void setRuntimeValue(IKControls value)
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
                bone.ik.setRuntimeValue(null);
            }
        }

        if (value == null)
        {
            return;
        }

        for (Map.Entry<String, IKControl> entry : value.controls.entrySet())
        {
            modelForm.bones.getOrCreate(entry.getKey()).ik.setRuntimeValue(entry.getValue());
        }
    }
}
