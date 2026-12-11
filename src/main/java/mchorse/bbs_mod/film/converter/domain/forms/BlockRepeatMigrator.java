package mchorse.bbs_mod.film.converter.domain.forms;

import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;

import java.util.ArrayList;
import java.util.List;

/** Maps the centered block repeat of 2.2 (`repeat_center_*`) to the symmetric repeat of 3.0 (`repeat_symmetric_*`). */
public final class BlockRepeatMigrator
{
    private static final String[] AXES = {"x", "y", "z"};
    private static final String OLD = "repeat_center_";
    private static final String NEW = "repeat_symmetric_";

    private BlockRepeatMigrator()
    {}

    /** Moves the static values of a form. */
    public static void form(MapType form, MigrationContext context)
    {
        for (String axis : AXES)
        {
            if (!form.has(OLD + axis))
            {
                continue;
            }

            if (form.has(NEW + axis))
            {
                context.issue("channel_collision", NEW + axis);
            }
            else
            {
                form.put(NEW + axis, form.get(OLD + axis).copy());
            }

            form.remove(OLD + axis);
        }
    }

    /** Renames the tracks of a replay, whatever the body part they belong to. */
    public static void tracks(MapType properties, MigrationContext context)
    {
        List<String> keys = new ArrayList<>(properties.keys());

        for (String key : keys)
        {
            for (String axis : AXES)
            {
                if (!key.equals(OLD + axis) && !key.endsWith("/" + OLD + axis))
                {
                    continue;
                }

                String target = key.substring(0, key.length() - (OLD + axis).length()) + NEW + axis;

                if (properties.has(target))
                {
                    context.issue("channel_collision", target);
                }
                else
                {
                    properties.put(target, properties.get(key).copy());
                }

                properties.remove(key);
            }
        }
    }
}
