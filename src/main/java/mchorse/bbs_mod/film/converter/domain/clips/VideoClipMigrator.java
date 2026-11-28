package mchorse.bbs_mod.film.converter.domain.clips;

import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;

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
            if (volume > 1D) context.issue("range_clamped", "volume");
            migrated.putFloat("volume", (float) Math.max(0D, Math.min(1D, volume)));
        }

        /* Migrate legacy cropX, cropY, cropWidth, cropHeight to Vector4f crop */
        if (migrated.has("cropX") || migrated.has("cropY") || migrated.has("cropWidth") || migrated.has("cropHeight"))
        {
            float cropX = (float) (migrated.getDouble("cropX", 0D) / 100D);
            float cropY = (float) (migrated.getDouble("cropY", 0D) / 100D);
            float cropW = (float) (migrated.getDouble("cropWidth", 100D) / 100D);
            float cropH = (float) (migrated.getDouble("cropHeight", 100D) / 100D);

            ListType cropList = new ListType();
            cropList.addFloat(cropX);
            cropList.addFloat(cropY);
            cropList.addFloat(cropW);
            cropList.addFloat(cropH);
            migrated.put("crop", cropList);

            migrated.remove("cropX");
            migrated.remove("cropY");
            migrated.remove("cropWidth");
            migrated.remove("cropHeight");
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
