package mchorse.bbs_mod.settings.values.core;

import mchorse.bbs_mod.cubic.ik.LookSettings;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;

public class ValueBoneLook extends BaseValueBasic<LookSettings>
{
    public ValueBoneLook(String id)
    {
        super(id, LookSettings.DEFAULT);
    }

    @Override
    public BaseType toData()
    {
        return this.value.toData();
    }

    @Override
    public void fromData(BaseType data)
    {
        this.value = data instanceof MapType map ? LookSettings.fromData(map) : LookSettings.DEFAULT;
    }
}
