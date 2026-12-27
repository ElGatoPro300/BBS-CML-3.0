package mchorse.bbs_mod.film.converter.domain.replays;

import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.film.converter.domain.tracks.FsFields;

import java.util.Map;

public final class ActionClipMigrator
{
    /** Fields an action clip has in CML 2 and not in 3.0, with the value that changes nothing. */
    private static final Map<String, Object> UNSUPPORTED = Map.of("use_ticks", 0, "block_entity_nbt", "");

    private ActionClipMigrator()
    {}

    public static MapType migrateActionClip(MapType clip, MigrationContext context)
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

        /* CML 2 drops spawned a stack without consuming a recorded inventory. */
        if (migrated.getString("type").equals("bbs:drop_item") && !migrated.has("consume_ownership"))
        {
            migrated.putBool("consume_ownership", false);
        }

        /* The same hit, recorded from a projectile. */
        if (migrated.getString("type").equals("bbs:projectile_attack"))
        {
            migrated.putString("type", "bbs:attack");
        }

        /* CML 2 kept the id of the replay that was hit; 3.0 can also hit an entity of the world. */
        if (migrated.get("target") != null && migrated.get("target").isString())
        {
            MapType target = new MapType();

            target.put("replay", migrated.get("target"));
            migrated.put("target", target);
        }

        FsFields.drop(migrated, UNSUPPORTED, context);
        /* It only showed the path of the item in the editor. */
        migrated.remove("trajectory_preview");
        context.addActionClip();

        return migrated;
    }
}
