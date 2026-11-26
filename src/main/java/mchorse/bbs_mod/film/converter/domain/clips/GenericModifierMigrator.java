package mchorse.bbs_mod.film.converter.domain.clips;

import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;

public final class GenericModifierMigrator
{
    private GenericModifierMigrator()
    {}

    public static MapType migrate(MapType clip, MigrationContext context)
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

        return migrated;
    }
}
