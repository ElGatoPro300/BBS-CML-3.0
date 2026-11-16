package mchorse.bbs_mod.film.variables;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeSet;

/**
 * The groups the author made in one store of the variables timeline, with how each one looks (so an empty group survives, and a
 * group keeps its color). A track points to its group by name ({@link VariableTrack#group}). The key {@code ""} was the default group
 * of films saved before the root existed: it is ignored (its data is kept in the file, not used). Tracks with no group sit at the root
 * of the timeline. Sparse: written only when not empty. Zero-UI.
 */
public class VariableGroupNames extends BaseValueBasic<Map<String, VariableGroupNames.Style>>
{
    /** The look of a group: a title (the default group only; a group of the author is titled by its name) and a color (-1 is automatic). */
    public record Style(String title, int color)
    {
        public static final Style NONE = new Style("", -1);
    }

    public VariableGroupNames(String id)
    {
        super(id, new LinkedHashMap<>());
    }

    @Override
    protected Map<String, Style> copyValue(Map<String, Style> value)
    {
        return value == null ? new LinkedHashMap<>() : new LinkedHashMap<>(value);
    }

    /** The names of the groups of the author, sorted (not the default group). */
    public TreeSet<String> names()
    {
        TreeSet<String> names = new TreeSet<>();

        for (String name : this.get().keySet())
        {
            if (!name.isEmpty())
            {
                names.add(name);
            }
        }

        return names;
    }

    public Style style(String name)
    {
        return this.get().getOrDefault(name, Style.NONE);
    }

    @Override
    public BaseType toData()
    {
        ListType list = new ListType();

        for (Map.Entry<String, Style> entry : this.value.entrySet())
        {
            MapType map = new MapType();

            map.putString("name", entry.getKey());

            if (!entry.getValue().title().isEmpty())
            {
                map.putString("title", entry.getValue().title());
            }

            if (entry.getValue().color() >= 0)
            {
                map.putInt("color", entry.getValue().color());
            }

            list.add(map);
        }

        return list;
    }

    @Override
    public void fromData(BaseType data)
    {
        this.value.clear();

        if (!data.isList())
        {
            return;
        }

        for (BaseType type : data.asList())
        {
            if (type.isString())
            {
                this.value.put(type.asString(), Style.NONE);
            }
            else if (type.isMap() && type.asMap().has("name"))
            {
                MapType map = type.asMap();

                this.value.put(map.getString("name"), new Style(map.getString("title", ""), map.has("color") ? map.getInt("color") : -1));
            }
        }
    }
}
