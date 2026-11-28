package mchorse.bbs_mod.film.converter.domain.clips;

import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;

import java.util.Set;

public final class ImageClipMigrator
{
    private static final Set<String> REMOVED_KEYS = Set.of(
        "blend_from",
        "blend_to",
        "blend"
    );

    private ImageClipMigrator()
    {}

    public static MapType migrate(MapType clip, MigrationContext context)
    {
        if (clip == null)
        {
            return null;
        }

        MapType migrated = clip.copy().asMap();
        migrated.putString("type", "bbs:image");

        for (String key : REMOVED_KEYS)
        {
            if (migrated.has(key)) context.issue("archived_field", key);
            migrated.remove(key);
        }

        if (!migrated.has("uniform_size"))
        {
            migrated.putBool("uniform_size", true);
        }

        if (!migrated.has("blend_mode"))
        {
            migrated.putInt("blend_mode", 0);
        }

        return migrated;
    }
}
