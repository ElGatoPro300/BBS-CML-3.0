package mchorse.bbs_mod.textures;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.IntArrayType;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;

import java.util.Arrays;

/** Packed ARGB data persisted through the same Value tree as document metadata. */
public final class ValuePixels extends BaseValueBasic<int[]>
{
    public ValuePixels(String id)
    {
        super(id, new int[0]);
    }

    @Override
    protected int[] copyValue(int[] value)
    {
        return value.clone();
    }

    @Override
    public BaseType toData()
    {
        return new IntArrayType(this.value.clone());
    }

    @Override
    public void fromData(BaseType data)
    {
        if (data instanceof IntArrayType array)
        {
            this.set(array.value.clone());
        }
    }

    @Override
    public boolean isDefault()
    {
        return Arrays.equals(this.value, this.defaultValue);
    }
}
