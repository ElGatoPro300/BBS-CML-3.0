package mchorse.bbs_mod.settings.values.core;

import mchorse.bbs_mod.cubic.ik.BoneDriver;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;

import java.util.ArrayList;
import java.util.List;

/** What a bone copies from its controls. The list is never changed, only replaced. */
public class ValueBoneDrivers extends BaseValueBasic<List<BoneDriver>>
{
    public ValueBoneDrivers(String id)
    {
        super(id, List.of());
    }

    @Override
    protected List<BoneDriver> copyValue(List<BoneDriver> value)
    {
        return List.copyOf(value);
    }

    @Override
    public BaseType toData()
    {
        ListType list = new ListType();

        for (BoneDriver driver : this.value)
        {
            list.add(driver.toData());
        }

        return list;
    }

    @Override
    public void fromData(BaseType data)
    {
        List<BoneDriver> drivers = new ArrayList<>();

        if (data instanceof ListType list)
        {
            for (BaseType entry : list)
            {
                if (entry.isMap())
                {
                    drivers.add(BoneDriver.fromData(entry.asMap()));
                }
            }
        }

        this.value = List.copyOf(drivers);
    }
}
