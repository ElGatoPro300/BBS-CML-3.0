package mchorse.bbs_mod.modifiers.renderlayers;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;

/** A stored {@link RenderLayerSet}, written as a list of integers in ascending order. */
public class ValueRenderLayerSet extends BaseValueBasic<RenderLayerSet>
{
    public ValueRenderLayerSet(String id, RenderLayerSet value)
    {
        super(id, value);
    }

    /**
     * Makes another set the default of this value and its value, for a modifier type whose elements do not start in the base
     * layer. Only for a value that was just made.
     */
    public void redefineDefault(RenderLayerSet set)
    {
        this.defaultValue = set;
        this.value = set;
    }

    @Override
    public BaseType toData()
    {
        ListType list = new ListType();

        for (int layer : this.value.toList())
        {
            list.addInt(layer);
        }

        return list;
    }

    @Override
    public void fromData(BaseType data)
    {
        if (!data.isList())
        {
            return;
        }

        ListType list = data.asList();
        RenderLayerSet set = RenderLayerSet.EMPTY;

        for (int i = 0; i < list.size(); i++)
        {
            if (BaseType.isNumeric(list.get(i)))
            {
                set = set.with(list.getInt(i));
            }
        }

        this.value = set;
    }
}
