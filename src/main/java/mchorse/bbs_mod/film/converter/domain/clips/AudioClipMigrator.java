package mchorse.bbs_mod.film.converter.domain.clips;

import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;

public final class AudioClipMigrator
{
    private AudioClipMigrator()
    {}

    public static MapType migrate(MapType clip, MigrationContext context)
    {
        if (clip == null)
        {
            return null;
        }

        MapType migrated = clip.copy().asMap();
        migrated.putString("type", "bbs:audio");

        if (migrated.has("volume"))
        {
            migrated.putFloat("volume", (float) Math.max(0D, migrated.getDouble("volume", 100D) / 100D));
        }

        return migrated;
    }
}
