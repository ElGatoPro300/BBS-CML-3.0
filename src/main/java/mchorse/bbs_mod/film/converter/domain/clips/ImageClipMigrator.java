package mchorse.bbs_mod.film.converter.domain.clips;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.film.converter.domain.replays.KeyframeChannelMigrator;
import mchorse.bbs_mod.film.converter.domain.tracks.FsChannels;

import java.util.List;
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

        boolean keyed = clip.getBool("use_keyframes", true);
        MapType uniform = migrated.getMap("uniform");

        /* The two pictures only showed while one was turning into the other */
        if (keyed ? blends(clip.get("blend")) : blends(uniform.get("blend")))
        {
            context.issue("archived_field", "blend");
        }

        REMOVED_KEYS.forEach(migrated::remove);
        uniform.remove("blend");

        /* An image with no size written filled the picture, and in 3.0 it does not */
        if (keyed && !clip.getBool("uniform_seeded"))
        {
            uniform = new MapType();
        }

        for (String key : List.of("width", "height"))
        {
            if (!uniform.has(key))
            {
                uniform.putDouble(key, 100D);
            }
        }

        /* The older films had one value where there is a track now */
        for (String key : List.of("color", "linear", "mipmap", "resizeCrop"))
        {
            if (clip.has(key) && clip.get(key).isNumeric())
            {
                migrated.put(key, KeyframeChannelMigrator.channel(clip.get(key), key.equals("color") ? "color" : "boolean", 1D));
            }
        }

        migrated.put("uniform", uniform);
        migrated.putBool("uniform_seeded", true);
        migrated.putBool("use_keyframes", keyed);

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

    private static boolean blends(BaseType data)
    {
        return data != null && FsChannels.numbers(KeyframeChannelMigrator.channel(data, "double", 1D)).getKeyframes().stream().anyMatch((key) -> key.getValue() > 0D);
    }
}
