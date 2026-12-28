package mchorse.bbs_mod.film.converter.domain.replays;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.data.types.StringType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.utils.interps.Interpolations;

import java.util.List;
import java.util.Map;
import java.util.Set;

/** Uses the installed host's interpolation registry instead of duplicating its IDs. */
public final class InterpolationMigration
{
    /** The interpolations that are not of a keyframe: the ones of a camera clip and of its envelope. */
    private static final List<String> FIELDS = List.of("interp", "interpPoint", "interpAngle", "pre", "post");
    private static final Set<String> IMPROVED = Set.of("akima", "tcb", "nurbs");

    public static String id(BaseType data)
    {
        if (data instanceof MapType map) return map.getString("key", map.getString("type", "linear"));
        if (data instanceof ListType list) return list.isEmpty() ? "linear" : list.getString(0);
        return data != null && data.isString() ? data.asString() : "linear";
    }

    public static ListType arguments(BaseType data)
    {
        if (data instanceof MapType map) return map.getList("args");
        ListType result = new ListType();
        if (data instanceof ListType list)
        {
            for (int i = 1; i < Math.min(5, list.size()); i++) result.add(list.get(i).copy());
        }
        return result;
    }

    public static BaseType normalize(BaseType data, MigrationContext context)
    {
        String id = id(data);
        if (!Interpolations.MAP.containsKey(id))
        {
            context.issue("unsupported_type", "interp." + id);
            return new StringType("linear");
        }
        if (IMPROVED.contains(id)) context.issue("approximation", "interp." + id);
        ListType args = arguments(data);
        if (args.isEmpty()) return new StringType(id);
        if (args.size() != 4) context.issue("invalid_entry", "interp.args");
        ListType complete = new ListType();
        for (int i = 0; i < 4; i++) complete.addDouble(i < args.size() ? args.getDouble(i) : 0D);
        MapType result = new MapType();
        result.putString("key", id);
        result.put("args", complete);
        return result;
    }

    public static void visit(BaseType data, String path, MigrationContext context)
    {
        CustomCurveSampler.apply(data, context);
        walk(data, path, context);
    }

    private static void walk(BaseType data, String path, MigrationContext context)
    {
        if (data instanceof MapType map)
        {
            if (map.has("tick") && map.has("value"))
            {
                context.path(path);
                if (map.has("interp")) map.put("interp", normalize(map.get("interp"), context));
                if (map.getBool("spectrum")) context.issue("approximation", "spectrum");
                if (map.getBool("bend")) context.issue("archived_field", "bend");
            }
            else
            {
                for (String field : FIELDS)
                {
                    if (map.has(field) && !(map.get(field) instanceof MapType value && value.has("keyframes")) && !Interpolations.MAP.containsKey(id(map.get(field))))
                    {
                        context.path(path);
                        map.put(field, normalize(map.get(field), context));
                    }
                }
            }

            for (Map.Entry<String, BaseType> entry : map) walk(entry.getValue(), path + "." + entry.getKey(), context);
        }
        else if (data instanceof ListType list)
        {
            for (int i = 0; i < list.size(); i++) walk(list.get(i), path + "[" + i + "]", context);
        }
    }

    private InterpolationMigration()
    {}
}
