package mchorse.bbs_mod.film.converter.domain.fs;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.forms.AnchorMigrator;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;

import java.util.Objects;

/**
 * An anchor: the replay it hangs from (an id in BBS FS, a position in 3.0), the bone and which components of it the form follows.
 * BBS FS turns position, rotation and scale on and off one by one; 3.0 has the whole matrix, the matrix without its scale and the
 * position alone.
 */
public final class FsAnchorMigrator
{
    public static final String CHANNEL_TYPE = "anchor";

    private FsAnchorMigrator()
    {}

    public static void migrate(MapType anchor, FsReferences references, MigrationContext context)
    {
        BaseType actor = anchor.get("actor");
        int replay = references.replay(actor);
        String attachment = "";

        if (replay != FsReferences.NONE)
        {
            attachment = references.attachment(actor, anchor.getString("attachment"));
        }
        else if (!references.isEmpty(actor))
        {
            context.issue("missing_target", "anchor.actor");
        }

        if (attachment == null)
        {
            context.issue("missing_target", "anchor.attachment");
            attachment = "";
        }

        if (!follow(anchor, replay != FsReferences.NONE, context))
        {
            replay = FsReferences.NONE;
            attachment = "";
        }

        anchor.putInt("actor", replay);
        anchor.putString("attachment", attachment);
        AnchorMigrator.migrate(anchor, context);
    }

    /**
     * Turns what is inherited into the two switches of 3.0. An anchor from before the split already has them.
     *
     * @return whether the form still hangs from its target
     */
    private static boolean follow(MapType anchor, boolean target, MigrationContext context)
    {
        if (!anchor.has("inheritPosition") && !anchor.has("inheritRotation") && !anchor.has("inheritScale"))
        {
            return true;
        }

        boolean position = anchor.getBool("inheritPosition", true);
        boolean rotation = anchor.getBool("inheritRotation", true);
        boolean scale = anchor.getBool("inheritScale", true);

        anchor.remove("inheritPosition");
        anchor.remove("inheritRotation");
        anchor.remove("inheritScale");
        anchor.putBool("translate", position && !rotation);
        anchor.putBool("scale", position && rotation && !scale);

        if (target && (position ? !rotation && scale : rotation || scale))
        {
            context.issue("approximation", "anchor.inherit");
        }

        /* Without the position, hanging the form would take it to the place of the target: it stays where it is */
        return position;
    }

    /** Every anchor of a channel of anchors. */
    public static void channel(MapType channel, FsReferences references, MigrationContext context)
    {
        String path = context.getPath();
        ListType keys = channel.getList("keyframes");
        MapType previous = null;
        boolean blended = false;

        for (int i = 0; i < keys.size(); i++)
        {
            if (keys.get(i) instanceof MapType key && key.get("value") instanceof MapType anchor)
            {
                context.path(path + ".keyframes[" + i + "].value");
                migrate(anchor, references, context);

                blended |= previous != null && previous.getInt("actor") == anchor.getInt("actor")
                    && previous.getString("attachment").equals(anchor.getString("attachment"))
                    && !Objects.equals(previous.get("offset"), anchor.get("offset"));
                previous = anchor;
            }
        }

        context.path(path);

        if (blended)
        {
            /* BBS FS mixes the offsets of one target component by component, 3.0 mixes the matrices */
            context.issue("approximation", "anchor.interpolation");
        }
    }
}
