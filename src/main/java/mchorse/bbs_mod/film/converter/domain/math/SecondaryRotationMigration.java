package mchorse.bbs_mod.film.converter.domain.math;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** One final pass covers nested forms, attachment offsets, poses and animated values. */
public final class SecondaryRotationMigration
{
    private SecondaryRotationMigration()
    {}

    public static boolean hasSecondary(BaseType data)
    {
        if (data instanceof MapType map)
        {
            if (map.get("r2") instanceof ListType angles)
            {
                for (BaseType angle : angles)
                {
                    if (angle.isNumeric() && angle.asNumeric().doubleValue() != 0D) return true;
                }
            }
            for (String key : map.keys()) if (hasSecondary(map.get(key))) return true;
        }
        else if (data instanceof ListType list)
        {
            for (BaseType child : list) if (hasSecondary(child)) return true;
        }
        return false;
    }

    public static void apply(MapType film, MigrationContext context)
    {
        if (context.unifiesRotations()) visit(film, "$", false, new HashMap<>(), context);
    }

    private static void visit(BaseType data, String path, boolean keyframes,
        Map<String, RotationMigrator.EulerAngles> references, MigrationContext context)
    {
        if (data instanceof MapType map)
        {
            if (map.has("r2"))
            {
                context.path(path);
                references.put(path, RotationMigrator.processTransformMap(map, references.get(path), context));
            }
            for (String key : List.copyOf(map.keys())) visit(map.get(key), path + "." + key, key.equals("keyframes"), references, context);
        }
        else if (data instanceof ListType list)
        {
            int index = 0;
            for (BaseType child : list)
            {
                visit(child, path + (keyframes ? "[]" : "[" + index + "]"), false, references, context);
                index++;
            }
        }
    }
}
