package mchorse.bbs_mod.film.converter.domain.presets;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.Film2To3Converter;
import mchorse.bbs_mod.film.converter.domain.math.SecondaryRotationMigration;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.film.converter.domain.replays.ActionClipMigrator;
import mchorse.bbs_mod.film.converter.domain.replays.InterpolationMigration;

import java.util.Set;

/** A clip preset: the clips that were copied, of the camera or of the actions timeline. */
public final class ClipPresetMigrator
{
    private static final Set<String> ACTIONS = Set.of(
        "chat", "command", "place_block", "interact_block", "break_block", "use_item", "use_block_item", "inventory", "world_item",
        "drop_item", "spawn_entity", "sound", "projectile", "pickup_item", "interact_entity", "attack", "damage", "swipe", "projectile_attack", "close_container", "mob_death"
    );

    private ClipPresetMigrator()
    {}

    public static MapType convert(MapType preset, MigrationContext context)
    {
        MapType result = preset.copy().asMap();

        InterpolationMigration.visit(result, "$", context);

        ListType clips = new ListType();
        int index = 0;

        for (BaseType data : result.getList("clips"))
        {
            context.path("$.clips[" + index++ + "]");

            if (data instanceof MapType clip)
            {
                boolean action = ACTIONS.contains(clip.getString("type").replaceFirst("^bbs:", ""));

                clips.add(action ? ActionClipMigrator.migrateActionClip(clip, context) : Film2To3Converter.clip(clip, context));
            }
            else
            {
                context.issue("invalid_entry", "clip");
            }
        }

        result.put("clips", clips);
        context.path("$");
        SecondaryRotationMigration.apply(result, context);

        return result;
    }
}
