package mchorse.bbs_mod.settings.value;

import mchorse.bbs_mod.settings.values.core.ValueString;

/** Which gamepad to use, by its GUID and maybe its port, empty for whichever is connected. */
public class ValueGamepadDevice extends ValueString
{
    public ValueGamepadDevice(String id)
    {
        super(id, "");
    }
}
