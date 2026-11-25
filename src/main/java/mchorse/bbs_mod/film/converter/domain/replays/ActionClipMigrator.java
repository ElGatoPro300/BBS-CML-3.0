package mchorse.bbs_mod.film.converter.domain.replays;

import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;

public final class ActionClipMigrator
{
    private ActionClipMigrator()
    {}

    public static MapType migrateActionClip(MapType clip, MigrationContext context)
    {
        if (clip == null)
        {
            return null;
        }

        MapType migrated = clip.copy().asMap();
        String type = migrated.getString("type", "");

        if (!type.contains(":"))
        {
            migrated.putString("type", "bbs:" + type);
        }

        /* CML 2 drops spawned a stack without consuming a recorded inventory. */
        if (migrated.getString("type").equals("bbs:drop_item") && !migrated.has("consume_ownership"))
        {
            migrated.putBool("consume_ownership", false);
        }

        context.addActionClip();

        return migrated;
    }
}
