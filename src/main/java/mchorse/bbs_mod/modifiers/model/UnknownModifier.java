package mchorse.bbs_mod.modifiers.model;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.modifiers.runtime.ModifierContext;
import mchorse.bbs_mod.resources.Link;

/**
 * Placeholder for a modifier whose type is not registered (e.g. its addon was
 * removed). Keeps the raw data so saving does not drop it, and never evaluates.
 */
public class UnknownModifier extends Modifier
{
    private final Link type;
    private MapType raw;

    public UnknownModifier(Link type)
    {
        this.type = type;
    }

    @Override
    public Link getType()
    {
        return this.type;
    }

    @Override
    public void evaluate(ModifierContext context)
    {}

    @Override
    public BaseType toData()
    {
        MapType data = this.raw == null ? new MapType() : (MapType) this.raw.copy();

        data.combine(super.toData().asMap());

        return data;
    }

    @Override
    public void fromData(BaseType data)
    {
        super.fromData(data);

        this.raw = data.isMap() ? (MapType) data.copy() : null;
    }
}
