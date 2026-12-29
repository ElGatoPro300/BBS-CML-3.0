package mchorse.bbs_mod.settings.values.core;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;

import java.util.ArrayList;
import java.util.List;

/** Some bones in order. The list is never changed, only replaced. */
public class ValueBoneNames extends BaseValueBasic<List<String>>
{
    public ValueBoneNames(String id)
    {
        super(id, List.of());
    }

    @Override
    protected List<String> copyValue(List<String> value)
    {
        return List.copyOf(value);
    }

    @Override
    public BaseType toData()
    {
        ListType list = new ListType();

        for (String bone : this.value)
        {
            list.addString(bone);
        }

        return list;
    }

    @Override
    public void fromData(BaseType data)
    {
        List<String> bones = new ArrayList<>();

        if (data instanceof ListType list)
        {
            for (BaseType entry : list)
            {
                if (entry.isString())
                {
                    bones.add(entry.asString());
                }
            }
        }

        this.value = List.copyOf(bones);
    }
}
