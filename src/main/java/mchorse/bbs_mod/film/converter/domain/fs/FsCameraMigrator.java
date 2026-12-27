package mchorse.bbs_mod.film.converter.domain.fs;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.film.converter.domain.tracks.FsFields;
import mchorse.bbs_mod.film.converter.domain.tracks.ImageSizes;

import java.util.Map;

/** The clips of the camera timeline. */
public final class FsCameraMigrator
{
    private FsCameraMigrator()
    {}

    public static ListType migrate(ListType clips, FsReferences references, ImageSizes sizes, MigrationContext context)
    {
        FsOverlayClipMigrator overlays = new FsOverlayClipMigrator(sizes);
        ListType result = new ListType();

        for (int i = 0; i < clips.size(); i++)
        {
            context.path("$.camera[" + i + "]");

            if (clips.get(i) instanceof MapType clip)
            {
                FsFields.drop(clip, "noise", false, context);
                channels(clip, context);
                target(clip, references, context);
                result.add(overlays.migrate(clip, context));
                context.addCameraClip();
            }
            else
            {
                context.issue("invalid_entry", "clip");
            }
        }

        return result;
    }

    private static void channels(MapType clip, MigrationContext context)
    {
        for (Map.Entry<String, BaseType> entry : clip)
        {
            if (entry.getValue() instanceof MapType value)
            {
                if (value.get("keyframes") instanceof ListType)
                {
                    FsTrackFlattener.convert(value, context);
                }
                else
                {
                    channels(value, context);
                }
            }
        }
    }

    /** The replay a clip follows, and the bone of it for the tracker. */
    private static void target(MapType clip, FsReferences references, MigrationContext context)
    {
        BaseType selector = clip.get("selector");

        if (selector == null)
        {
            return;
        }

        int replay = references.replay(selector);

        if (replay == FsReferences.NONE && !references.isEmpty(selector))
        {
            context.issue("missing_target", "selector");
        }

        if (clip.has("group"))
        {
            String group = clip.getString("group");
            String resolved = replay == FsReferences.NONE ? "" : references.attachment(selector, group);

            if (resolved == null)
            {
                context.issue("missing_target", "group");
            }

            clip.putString("group", resolved == null ? "" : resolved);
        }

        clip.putInt("selector", replay);
    }
}
