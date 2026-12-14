package mchorse.bbs_mod.settings.values.core;

import mchorse.bbs_mod.cubic.constraints.BoneConstraint;
import mchorse.bbs_mod.cubic.constraints.BoneConstraints;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.utils.FormBone;
import mchorse.bbs_mod.settings.values.base.BaseKeyframeFactoryValue;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.Map;

/**
 * Keyframeable bone constraints on a {@link ModelForm}. Applying a runtime value forwards each entry
 * to the matching bone's {@code constraints} runtime value; the bones the keyframe does not mention
 * go back to their own setting.
 */
public class ValueBoneConstraints extends BaseKeyframeFactoryValue<BoneConstraints>
{
    public ValueBoneConstraints(String id, BoneConstraints value)
    {
        super(id, KeyframeFactories.BONE_CONSTRAINTS, value);
    }

    @Override
    public void setRuntimeValue(BoneConstraints value)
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
                bone.constraints.setRuntimeValue(null);
            }
        }

        if (value == null)
        {
            return;
        }

        for (Map.Entry<String, BoneConstraint> entry : value.controls.entrySet())
        {
            modelForm.bones.getOrCreate(entry.getKey()).constraints.setRuntimeValue(entry.getValue());
        }
    }
}
