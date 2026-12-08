package mchorse.bbs_mod.film.converter.domain.presets;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.FilmDetector.Kind;
import mchorse.bbs_mod.film.converter.domain.clips.ScreenEffectsConsolidator;
import mchorse.bbs_mod.film.converter.domain.forms.PoseTransformMigrator;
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

    /** @param preset the content of a clip preset */
    public static Kind clips(MapType preset)
    {
        Kind found = Kind.INVALID;

        for (BaseType data : preset.getList("clips"))
        {
            if (!(data instanceof MapType clip))
            {
                continue;
            }

            String type = clip.getString("type").replaceFirst("^bbs:", "");
            boolean placed = type.equals("subtitle") || type.equals("image") || type.equals("video");

            if (ScreenEffectsConsolidator.isScreenClipType(type) && !type.equals("effects"))
            {
                found = join(found, Kind.LEGACY);
            }
            else if (placed)
            {
                found = join(found, clip.has("placement") ? Kind.MODERN : Kind.LEGACY);
            }
            else
            {
                found = join(found, Kind.AMBIGUOUS);
            }
        }

        return found;
    }

    /** @param preset the content of a body part preset */
    public static Kind bodyParts(MapType preset)
    {
        if (!preset.has("body_parts"))
        {
            return preset.get("form") instanceof MapType form ? form(form) : Kind.INVALID;
        }

        Kind found = Kind.INVALID;

        for (BaseType data : preset.getList("body_parts"))
        {
            if (data instanceof MapType part && part.get("form") instanceof MapType form)
            {
                found = join(found, form(form));
            }
        }

        return found;
    }

    /** @param preset the content of an animation state preset */
    public static Kind animationState(MapType preset)
    {
        if (!(preset.get("properties") instanceof MapType properties))
        {
            return Kind.INVALID;
        }

        Kind found = join(keyframes(properties), Kind.AMBIGUOUS);

        /* Only version 3 states have modifiers */
        return found != Kind.LEGACY && preset.has("modifier_keyframes") ? Kind.MODERN : found;
    }

    /** @param preset the content of a gun preset */
    public static Kind gun(MapType preset)
    {
        Kind found = Kind.INVALID;

        for (String key : GunPresetMigrator.FORMS)
        {
            if (preset.get(key) instanceof MapType form && !form.getString("id").isEmpty())
            {
                found = join(found, form(form));
            }
        }

        if (GunPresetMigrator.UNREAD.stream().anyMatch(preset::has))
        {
            return Kind.LEGACY;
        }

        return preset.has("projectileTransform") ? join(found, Kind.AMBIGUOUS) : found;
    }

    private static Kind form(MapType form)
    {
        String id = form.getString("id");

        if ((!id.isEmpty() && !id.contains(":")) || form.has("bodyParts") || SurfaceEffectsMigrator.FIELDS.stream().anyMatch(form::has))
        {
            return Kind.LEGACY;
        }

        Kind found = Kind.AMBIGUOUS;

        for (String key : form.keys())
        {
            if (form.get(key) instanceof MapType value && value.get("pose") instanceof MapType)
            {
                found = join(found, pose(value));
            }
        }

        for (BaseType data : form.getList("parts"))
        {
            if (data instanceof MapType part && part.get("form") instanceof MapType child)
            {
                found = join(found, form(child));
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
