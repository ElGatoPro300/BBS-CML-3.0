package mchorse.bbs_mod.settings.values.ui;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;

import java.util.HashMap;
import java.util.Map;

/** Colors the user gave to timeline tracks, by track id. */
public class ValueTrackColors extends BaseValueBasic<Map<String, Integer>>
{
    public ValueTrackColors(String id)
    {
        super(id, new HashMap<>());
    }

    public Integer getColor(String track)
    {
        return this.value.get(track);
    }

    /** Null gives the track its own color back. */
    public void setColor(String track, Integer color)
    {
        BaseValue.edit(this, (v) ->
        {
            if (color == null)
            {
                this.value.remove(track);
            }
            else
            {
                this.value.put(track, color);
            }
        });
    }

    @Override
    protected Map<String, Integer> copyValue(Map<String, Integer> value)
    {
        return value == null ? new HashMap<>() : new HashMap<>(value);
    }

    @Override
    public BaseType toData()
    {
        MapType map = new MapType();

        this.value.forEach(map::putInt);

        return map;
    }

    @Override
    public void fromData(BaseType data)
    {
        this.value.clear();

        if (data == null || !data.isMap())
        {
            return;
        }

        for (String key : data.asMap().keys())
        {
            BaseType entry = data.asMap().get(key);

            if (entry.isNumeric())
            {
                this.value.put(key, entry.asNumeric().intValue());
            }
        }
    }
}
