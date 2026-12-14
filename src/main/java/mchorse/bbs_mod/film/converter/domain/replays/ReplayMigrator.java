package mchorse.bbs_mod.film.converter.domain.replays;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.forms.AnchorMigrator;
import mchorse.bbs_mod.film.converter.domain.forms.BlockRepeatMigrator;
import mchorse.bbs_mod.film.converter.domain.forms.FormMigrator;
import mchorse.bbs_mod.film.converter.domain.forms.LightingMigrator;
import mchorse.bbs_mod.film.converter.domain.forms.PoseTransformMigrator;
import mchorse.bbs_mod.film.converter.domain.forms.SurfaceTrackMigrator;
import mchorse.bbs_mod.film.converter.domain.forms.VideoTrackMigrator;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;

public final class ReplayMigrator
{
    private ReplayMigrator()
    {}

    public static MapType migrateReplay(MapType replay, MigrationContext context)
    {
        if (replay == null)
        {
            return null;
        }

        MapType migrated = replay.copy().asMap();
        if (migrated.get("keyframes") instanceof MapType tracks)
        {
            ActionTrackMigrator.apply(tracks, context);
            ShadowTrackMigrator.apply(tracks, context);
        }

        /* The group path and the group ids are settled for the whole film by ReplayGroupMigrator */

        if (migrated.has("form") && migrated.get("form") instanceof MapType formMap)
        {
            migrated.put("form", FormMigrator.migrateForm(formMap, context));
        }

        if (migrated.has("properties") && migrated.get("properties") instanceof MapType propertiesMap)
        {
            MapType properties = PoseToLimbsMigrator.migrateFormProperties(propertiesMap, context);
            LightingMigrator.tracks(properties, context);
            SurfaceTrackMigrator.migrate(properties, replay.getMap("form"), context);
            VideoTrackMigrator.migrate(properties, replay.getMap("form"), context);
            BlockRepeatMigrator.tracks(properties, context);
            AnchorMigrator.tracks(properties, context);
            for (String key : properties.keys())
            {
                if (properties.get(key) instanceof MapType channel) PoseTransformMigrator.track(channel, context);
            }
            migrated.put("properties", properties);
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
