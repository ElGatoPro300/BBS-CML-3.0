package mchorse.bbs_mod.film.converter.domain;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.clips.CameraClipMigrator;
import mchorse.bbs_mod.film.converter.domain.clips.ScreenEffectsConsolidator;
import mchorse.bbs_mod.film.converter.domain.math.SecondaryRotationMigration;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.film.converter.domain.replays.InterpolationMigration;
import mchorse.bbs_mod.film.converter.domain.replays.ReplayGroupMigrator;
import mchorse.bbs_mod.film.converter.domain.replays.ReplayMigrator;

import java.util.List;

/** Pure mapping; callers own input classification, IO and runtime validation. */
public final class Film2To3Converter
{
    public MapType convert(MapType legacy, MigrationContext context)
    {
        legacy = legacy.copy().asMap();
        InterpolationMigration.visit(legacy, "$", context);
        MapType result = legacy.copy().asMap();
        ListType camera = new ListType();
        this.clips(legacy.getList("camera"), camera, "camera", context);
        this.clips(legacy.getList("screen"), camera, "screen", context);
        result.put("camera", camera);
        ListType replays = new ListType();
        int index = 0;
        for (BaseType data : legacy.getList("replays"))
        {
            context.path("$.replays[" + index++ + "]");
            if (data instanceof MapType replay)
            {
                replays.add(ReplayMigrator.migrateReplay(replay, context));
            }
            else
            {
                context.issue("invalid_entry", "replay");
            }
        }
        ReplayGroupMigrator.apply(replays);
        result.put("replays", replays);
        if (!result.has("time_spent_active") && result.has("totalTimeWorked"))
        {
            result.put("time_spent_active", result.get("totalTimeWorked").copy());
        }
        context.path("$");
        if (!result.has("time_spent_active")) result.putLong("time_spent_active", 0L);
        for (String key : List.of("projectData", "contributors"))
        {
            if (result.has(key))
            {
                context.issue("archived_field", key);
                result.remove(key);
            }
        }
        for (String key : List.of("schema_version", "screen", "totalTimeWorked"))
        {
            result.remove(key);
        }
        context.path("$");
        SecondaryRotationMigration.apply(result, context);
        context.path("$");
        return result;
    }

    /** One clip of the camera or of the screen timeline. */
    public static MapType clip(MapType clip, MigrationContext context)
    {
        return ScreenEffectsConsolidator.isScreenClipType(clip.getString("type"))
            ? ScreenEffectsConsolidator.migrate(clip, context)
            : CameraClipMigrator.migrateCameraClip(clip, context);
    }

    private void clips(ListType clips, ListType target, String section, MigrationContext context)
    {
        int index = 0;
        for (BaseType data : clips)
        {
            String path = "$." + section + "[" + index++ + "]";
            context.path(path);
            if (!(data instanceof MapType clip))
            {
                context.issue("invalid_entry", "clip");
                continue;
            }
            MapType converted = clip(clip, context);
            if (!converted.has("id"))
            {
                converted.putString("id", "cml2-" + section + "-" + (index - 1));
            }
            target.add(converted);
        }
    }
}
