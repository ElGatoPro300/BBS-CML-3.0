package mchorse.bbs_mod.settings.values.ui;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;

import java.util.HashMap;
import java.util.Map;

/** Names the user gave to timeline tracks, by track id. */
public class ValueTrackTitles extends BaseValueBasic<Map<String, String>>
{
    public ValueTrackTitles(String id)
    {
        super(id, new HashMap<>());
    }

    public String getTitle(String track)
    {
        return this.value.get(track);
    }

    /** A blank title gives the track its own name back. */
    public void setTitle(String track, String title)
    {
        BaseValue.edit(this, (v) ->
        {
            if (title == null || title.isBlank())
            {
                this.value.remove(track);
            }
            else
            {
                this.value.put(track, title);
            }
        });
    }

    @Override
    protected Map<String, String> copyValue(Map<String, String> value)
    {
        return value == null ? new HashMap<>() : new HashMap<>(value);
    }

    @Override
    public BaseType toData()
    {
        MapType map = new MapType();

        this.value.forEach(map::putString);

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

            if (entry.isString())
            {
                this.value.put(key, entry.asString());
            }
        }
    }
}
