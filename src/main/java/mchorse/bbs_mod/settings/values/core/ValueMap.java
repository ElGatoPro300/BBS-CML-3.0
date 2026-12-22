package mchorse.bbs_mod.settings.values.core;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;

/** Data by key that keeps the entries its editor does not know. The map is not edited in place: the setters put another one in its place. */
public class ValueMap extends BaseValueBasic<MapType>
{
    public ValueMap(String id)
    {
        super(id, new MapType());
    }

    public void put(String key, BaseType data)
    {
        MapType map = this.value.copy().asMap();

        map.put(key, data);
        this.set(map);
    }

    /** Writes the keys of the data over the ones the entry has. */
    public void merge(String key, MapType data)
    {
        MapType entry = this.value.getMap(key).copy().asMap();

        for (String name : data.keys())
        {
            entry.put(name, data.get(name));
        }

        this.put(key, entry);
    }

    public void remove(String key)
    {
        MapType map = this.value.copy().asMap();

        map.remove(key);
        this.set(map);
    }

    @Override
    protected MapType copyValue(MapType value)
    {
        return value.copy().asMap();
    }

    @Override
    public BaseType toData()
    {
        return this.value.copy();
    }

    @Override
    public void fromData(BaseType data)
    {
        this.value = data != null && data.isMap() ? data.copy().asMap() : new MapType();
    }
}
