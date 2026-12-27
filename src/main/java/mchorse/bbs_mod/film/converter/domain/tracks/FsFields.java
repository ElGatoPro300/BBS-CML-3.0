package mchorse.bbs_mod.film.converter.domain.tracks;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;

import java.util.Map;

/** Takes out the fields 3.0 has no place for. BBS FS writes every field, so only one that was changed is worth a report. */
public final class FsFields
{
    private FsFields()
    {}

    /** Removes a field, reporting it when its value is not the neutral one. */
    public static void drop(MapType map, String key, Object neutral, MigrationContext context)
    {
        BaseType value = map.get(key);

        if (value == null)
        {
            return;
        }

        if (!isNeutral(value, neutral))
        {
            context.issue("archived_field", key);
        }

        map.remove(key);
    }

    public static void drop(MapType map, Map<String, Object> neutral, MigrationContext context)
    {
        for (Map.Entry<String, Object> entry : neutral.entrySet())
        {
            drop(map, entry.getKey(), entry.getValue(), context);
        }
    }

    /** @param neutral a boolean, a number or a text; an empty text also stands for an empty list or map */
    public static boolean isNeutral(BaseType value, Object neutral)
    {
        if (neutral instanceof Boolean flag)
        {
            return value.isNumeric() && (value.asNumeric().doubleValue() != 0D) == flag;
        }

        if (neutral instanceof Number number)
        {
            return value.isNumeric() && Math.abs(value.asNumeric().doubleValue() - number.doubleValue()) < 1.0E-6D;
        }

        if (value instanceof ListType list)
        {
            return list.isEmpty();
        }

        if (value instanceof MapType map)
        {
            return map.isEmpty();
        }

        return value.isString() && value.asString().equals(neutral);
    }
}
