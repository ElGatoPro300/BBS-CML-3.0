package mchorse.bbs_mod.film.converter.domain.clips;

import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;

public final class CameraClipMigrator
{
    private CameraClipMigrator()
    {}

    public static MapType migrateCameraClip(MapType clip, MigrationContext context)
    {
        if (clip == null)
        {
            return null;
        }

        String rawType = clip.getString("type", "");
        String baseType = rawType.startsWith("bbs:") ? rawType.substring(4) : rawType;

        MapType migrated = switch (baseType)
        {
            case "image" -> ImageClipMigrator.migrate(clip, context);
            case "video" -> VideoClipMigrator.migrate(clip, context);
            case "hotbar" -> HotbarClipMigrator.migrate(clip, context);
            case "bossbar", "boss_bar" -> BossBarClipMigrator.migrate(clip, context);
            case "subtitle" -> SubtitleClipMigrator.migrate(clip, context);
            case "audio" -> AudioClipMigrator.migrate(clip, context);
            case "curve" -> CurveClipMigrator.migrate(clip, context);
            case "path" -> PathClipMigrator.migrate(clip, context);
            default -> GenericModifierMigrator.migrate(clip, context);
        };

        /* 3.0 has no graph of nodes for the screen */
        if (baseType.equals("screen_node"))
        {
            context.issue("unsupported_type", "bbs:screen_node");
        }

        context.addCameraClip();

        return migrated;
    }
}
