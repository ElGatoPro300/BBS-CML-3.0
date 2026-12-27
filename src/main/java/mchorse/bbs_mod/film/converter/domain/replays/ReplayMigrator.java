package mchorse.bbs_mod.film.converter.domain.replays;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.cml2.Cml2FormMigrator;
import mchorse.bbs_mod.film.converter.domain.cml2.Cml2TrackMigrator;
import mchorse.bbs_mod.film.converter.domain.forms.FormMigrator;
import mchorse.bbs_mod.film.converter.domain.fs.FsModifiers;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.film.converter.domain.tracks.FsFields;

import java.util.Map;

public final class ReplayMigrator
{
    /** Fields a replay has in CML 2 and not in 3.0, with the value that changes nothing. */
    private static final Map<String, Object> UNSUPPORTED = Map.of(
        "drop_items_on_death", false, "inventory", "", "drop_velocity_min_x", -0.1F, "drop_velocity_max_x", 0.1F,
        "drop_velocity_min_y", 0.1F, "drop_velocity_max_y", 0.25F, "drop_velocity_min_z", -0.1F, "drop_velocity_max_z", 0.1F
    );

    private ReplayMigrator()
    {}

    public static MapType migrateReplay(MapType replay, MigrationContext context)
    {
        if (replay == null)
        {
            return null;
        }

        String path = context.getPath();
        MapType migrated = replay.copy().asMap();
        FsModifiers modifiers = new FsModifiers("cml2");

        FsFields.drop(migrated, UNSUPPORTED, context);

        if (migrated.get("keyframes") instanceof MapType tracks)
        {
            ActionTrackMigrator.apply(tracks, replay.getList("actions"), replay.getBool("actor"), context);
            ShadowTrackMigrator.apply(tracks, context);
        }

        /* The group path and the group ids are settled for the whole film by ReplayGroupMigrator */

        if (migrated.has("properties") && migrated.get("properties") instanceof MapType propertiesMap)
        {
            Cml2TrackMigrator.holder(migrated, propertiesMap, replay.getMap("form"), "", modifiers, context);
        }

        if (replay.get("form") instanceof MapType original)
        {
            context.path(path + ".form");
            MapType form = FormMigrator.migrateForm(original, context);

            Cml2FormMigrator.migrate(form, original, "", modifiers, context);
            modifiers.write(form);
            migrated.put("form", form);
            context.path(path);
        }

        if (migrated.has("actions") && migrated.get("actions") instanceof ListType actionsList)
        {
            ListType migratedActions = new ListType();

            for (BaseType actionElement : actionsList)
            {
                if (actionElement instanceof MapType actionMap)
                {
                    migratedActions.add(ActionClipMigrator.migrateActionClip(actionMap, context));
                }
            }

            migrated.put("actions", migratedActions);
        }

        context.addReplay();

        return migrated;
    }
}
