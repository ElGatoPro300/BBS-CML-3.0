package mchorse.bbs_mod.film.converter.domain.clips;

import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;

import java.util.List;

public final class VideoClipMigrator
{
    private VideoClipMigrator()
    {}

    public static MapType migrate(MapType clip, MigrationContext context)
    {
        if (clip == null)
        {
            return null;
        }

        MapType migrated = clip.copy().asMap();
        migrated.putString("type", "bbs:video");

        /* Migrate legacy loops boolean to loop */
        if (migrated.has("loops"))
        {
            boolean loops = migrated.getBool("loops", false);
            migrated.putBool("loop", loops);
            migrated.remove("loops");
        }

        if (migrated.has("volume"))
        {
            double volume = migrated.getDouble("volume") / 100D;
            migrated.putFloat("volume", (float) Math.max(0D, volume));
        }

        MapType uniform = new MapType();

        /* A video was placed from the middle of the picture, and with no size it filled it */
        boolean full = clip.getInt("width", 100) == 0 && clip.getInt("height", 100) == 0;

        uniform.putDouble("x", clip.getDouble("x"));
        uniform.putDouble("y", clip.getDouble("y"));
        uniform.putDouble("width", full ? 100D : clip.getDouble("width", 100D));
        uniform.putDouble("height", full ? 100D : clip.getDouble("height", 100D));
        uniform.putDouble("opacity", clip.getDouble("opacity", 1D));
        migrated.put("uniform", uniform);
        migrated.putBool("uniform_seeded", true);
        migrated.putBool("use_keyframes", false);

        for (String key : List.of("x", "y", "width", "height", "opacity"))
        {
            migrated.remove(key);
        }

        /* The size was a part of the one of the video, whose sides the picture did not have to have */
        context.issue("approximation", "video.size");

        /* 3.0 cuts pixels, and how many the video has is not in the film */
        for (String key : List.of("cropX", "cropY", "cropWidth", "cropHeight"))
        {
            if (clip.getInt(key) != 0)
            {
                context.issue("archived_field", key);
            }

            migrated.remove(key);
        }

        /* Migrate video path to audio link */
        if (migrated.has("video") && !migrated.has("audio"))
        {
            String videoPath = migrated.getString("video", "");
            migrated.putString("audio", videoPath);
            migrated.remove("video");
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
