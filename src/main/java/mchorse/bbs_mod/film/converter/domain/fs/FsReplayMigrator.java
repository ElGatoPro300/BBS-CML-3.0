package mchorse.bbs_mod.film.converter.domain.fs;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;

import java.util.List;
import java.util.Map;
import java.util.Set;

/** One replay of a BBS FS film: its own fields, its channels, its form with its tracks and its action clips. */
public final class FsReplayMigrator
{
    /** Action clips 3.0 does not have. */
    private static final Set<String> UNSUPPORTED_ACTIONS = Set.of("bbs:release_use_item");
    /** Entity channels 3.0 does not have. */
    private static final List<String> UNSUPPORTED_CHANNELS = List.of("swimming", "riding", "flying", "gliding", "leaning", "roll");

    private FsReplayMigrator()
    {}

    /**
     * @param replay   the replay to change
     * @param original the same replay before the conversion
     */
    public static void migrate(MapType replay, MapType original, FsReferences references, MigrationContext context)
    {
        String path = context.getPath();
        MapType form = original.getMap("form");

        if (replay.has("id"))
        {
            replay.put("uid", replay.get("id"));
            replay.remove("id");
        }

        shadow(replay, context);
        FsFields.drop(replay, "actor_pickup", true, context);

        String bone = replay.getString("axes_preview_bone");
        String resolved = FsReferences.bonePath(form, bone);

        if (resolved == null)
        {
            context.issue("missing_target", bone);
        }

        replay.putString("axes_preview_bone", resolved == null ? "" : resolved);

        if (replay.get("keyframes") instanceof MapType keyframes)
        {
            context.path(path + ".keyframes");
            channels(keyframes, context);
        }

        if (replay.get("properties") instanceof MapType properties)
        {
            context.path(path + ".properties");
            replay.put("properties", FsTrackFlattener.flatten(properties, form, references, context));
        }

        if (replay.get("form") instanceof MapType converted)
        {
            context.path(path + ".form");
            FsFormMigrator.migrate(converted, form, references, context);
        }

        if (replay.get("actions") instanceof ListType actions)
        {
            replay.put("actions", actions(actions, path, context));
        }

        context.path(path);
        context.addReplay();
    }

    /** The offset only counted while the shadow followed the form. */
    private static void shadow(MapType replay, MigrationContext context)
    {
        if (replay.getBool("shadow_follow"))
        {
            MapType offset = replay.getMap("shadow_offset");

            replay.putFloat("shadow_offset_x", offset.getFloat("x"));
            replay.putFloat("shadow_offset_y", offset.getFloat("y"));
            replay.putFloat("shadow_offset_z", offset.getFloat("z"));
        }

        replay.remove("shadow_offset");
        FsFields.drop(replay, "shadow_follow", false, context);
    }

    private static void channels(MapType keyframes, MigrationContext context)
    {
        for (String id : UNSUPPORTED_CHANNELS)
        {
            if (hasMotion(keyframes.getMap(id)))
            {
                context.issue("archived_field", id);
            }

            keyframes.remove(id);
        }

        for (Map.Entry<String, BaseType> entry : keyframes)
        {
            if (entry.getValue() instanceof MapType channel)
            {
                FsTrackFlattener.interpolations(channel, context);
            }
        }
    }

    /** Whether a channel of numbers says anything but zero. */
    private static boolean hasMotion(MapType channel)
    {
        for (BaseType key : channel.getList("keyframes"))
        {
            if (key instanceof MapType map && map.getDouble("value") != 0D)
            {
                return true;
            }
        }

        return false;
    }

    private static ListType actions(ListType actions, String path, MigrationContext context)
    {
        ListType result = new ListType();

        for (int i = 0; i < actions.size(); i++)
        {
            context.path(path + ".actions[" + i + "]");

            if (!(actions.get(i) instanceof MapType action))
            {
                context.issue("invalid_entry", "clip");
            }
            else if (UNSUPPORTED_ACTIONS.contains(action.getString("type")))
            {
                context.issue("unsupported_type", action.getString("type"));
            }
            else
            {
                result.add(action);
                context.addActionClip();
            }
        }

        return result;
    }
}
