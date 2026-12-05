package mchorse.bbs_mod.film.converter.domain.presets;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.FilmDetector.Kind;
import mchorse.bbs_mod.film.converter.domain.forms.SurfaceEffectsMigrator;
import mchorse.bbs_mod.film.converter.domain.replays.PoseToLimbsMigrator;

/** Tells apart the presets of CML 2 from the ones of version 3 by what only one of the two writes. */
public final class PresetDetector
{
    private PresetDetector()
    {}

    /** @param presets the content of a {@code poses.json} */
    public static Kind poses(MapType presets)
    {
        Kind found = Kind.INVALID;

        for (String name : presets.keys())
        {
            if (presets.get(name) instanceof MapType pose && pose.has("pose"))
            {
                found = join(found, pose(pose));
            }
        }

        return found;
    }

    /** @param preset the content of a keyframe preset */
    public static Kind keyframes(MapType preset)
    {
        Kind found = Kind.INVALID;

        for (String id : preset.keys())
        {
            if (!(preset.get(id) instanceof MapType channel) || !channel.has("keyframes") || !channel.has("type"))
            {
                continue;
            }

            found = join(found, Kind.AMBIGUOUS);

            if (!PoseToLimbsMigrator.normalizeChannelKey(id).equals(id) || SurfaceEffectsMigrator.FIELDS.contains(id.substring(id.lastIndexOf('/') + 1)))
            {
                found = join(found, Kind.LEGACY);
            }
            else if (id.contains(".bones."))
            {
                found = join(found, Kind.MODERN);
            }

            String type = channel.getString("type");

            for (BaseType data : channel.getList("keyframes"))
            {
                if (data instanceof MapType key && key.get("value") instanceof MapType value)
                {
                    if (type.equals("pose"))
                    {
                        found = join(found, pose(value));
                    }
                    else if (type.equals("pose_transform"))
                    {
                        found = join(found, transform(value));
                    }
                }
            }
        }

        return found;
    }

    private static Kind pose(MapType pose)
    {
        Kind found = Kind.AMBIGUOUS;
        MapType bones = pose.getMap("pose");

        for (String bone : bones.keys())
        {
            if (bones.get(bone) instanceof MapType transform)
            {
                found = join(found, transform(transform));
            }
        }

        return found;
    }

    private static Kind transform(MapType transform)
    {
        if (PoseTransformMigrator.isLegacy(transform))
        {
            return Kind.LEGACY;
        }

        /* CML 2 writes neither */
        return transform.has("visible") || transform.has("q") ? Kind.MODERN : Kind.AMBIGUOUS;
    }

    /** One legacy part makes the whole legacy, and else one modern part makes it modern. */
    private static Kind join(Kind a, Kind b)
    {
        if (a == Kind.LEGACY || b == Kind.LEGACY)
        {
            return Kind.LEGACY;
        }

        if (a == Kind.MODERN || b == Kind.MODERN)
        {
            return Kind.MODERN;
        }

        return a == Kind.AMBIGUOUS || b == Kind.AMBIGUOUS ? Kind.AMBIGUOUS : Kind.INVALID;
    }
}
