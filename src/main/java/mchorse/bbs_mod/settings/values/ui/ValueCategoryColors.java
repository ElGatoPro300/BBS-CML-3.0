package mchorse.bbs_mod.settings.values.ui;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;

import java.util.HashMap;
import java.util.Map;

/** Immutable per-replay-category custom accent colors stored on a film. */
public final class ValueCategoryColors extends BaseValueBasic<Map<String, Integer>>
{
    public ValueCategoryColors(String id)
    {
        super(id, Map.of());
    }

    public Integer getColor(String category)
    {
        if (category == null || category.isEmpty())
        {
            return null;
        }

        return this.get().get(category);
    }

    public void setColor(String category, int color)
    {
        if (category == null || category.isEmpty())
        {
            return;
        }

        Map<String, Integer> next = new HashMap<>(this.get());

        next.put(category, color | 0xFF000000);
        this.set(next);
    }

    public void removeColor(String category)
    {
        if (category == null || !this.get().containsKey(category))
        {
            return;
        }

        Map<String, Integer> next = new HashMap<>(this.get());

        next.remove(category);
        this.set(next);
    }

    @Override
    protected Map<String, Integer> copyValue(Map<String, Integer> value)
    {
        return value == null ? Map.of() : Map.copyOf(value);
    }

    @Override
    public void set(Map<String, Integer> value, int flag)
    {
        super.set(this.copyValue(value), flag);
    }

    @Override
    public BaseType toData()
    {
        MapType data = new MapType();

        this.get().entrySet().stream()
            .sorted(Map.Entry.comparingByKey())
            .forEach((entry) -> data.putInt(entry.getKey(), entry.getValue()));

        return data;
    }

    @Override
    public void fromData(BaseType data)
    {
        Map<String, Integer> colors = new HashMap<>();

        if (data.isMap())
        {
            MapType map = data.asMap();

            for (String key : map.keys())
            {
                BaseType entry = map.get(key);

                if (entry.isNumeric() && !key.isEmpty())
                {
                    colors.put(key, entry.asNumeric().intValue() | 0xFF000000);
                }
            }
        }

        this.value = this.copyValue(colors);
    }
}
