package mchorse.bbs_mod.settings.values.core;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.settings.values.base.BaseValue;

/** Preserves unavailable addon data without exposing an editable or executable channel. */
public final class ValueOpaque extends BaseValue
{
    private BaseType data;

    public ValueOpaque(String id, BaseType data)
    {
        super(id);
        this.fromData(data);
        this.invisible();
    }

    @Override
    public BaseType toData()
    {
        return this.data.copy();
    }

    @Override
    public void fromData(BaseType data)
    {
        this.data = data.copy();
    }
}
