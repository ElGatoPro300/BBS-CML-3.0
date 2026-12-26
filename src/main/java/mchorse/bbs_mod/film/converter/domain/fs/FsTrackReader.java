package mchorse.bbs_mod.film.converter.domain.fs;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Reads the tracks of a replay or of an animation state of BBS FS, from the list it writes now or from the map of keys it wrote before. */
public final class FsTrackReader
{
    private static final String TRACKS = "tracks";
    private static final String MATERIALS = "materials.";

    /** The start of a key and the kind of track it stands for; the longer ones first. */
    private static final Map<String, String> PREFIXES = new LinkedHashMap<>();
    /** The keys that are a whole track. */
    private static final List<String> WHOLE_FORM = List.of(FsTrack.IK_CONTROLS, FsTrack.PHYSICS_CONTROLS, FsTrack.WIND_CONTROLS);
    /** A material may have dots in its name, so its property is found by the end of the key. */
    private static final List<String> MATERIAL_PROPERTIES = List.of(
        "color_overlay", "color", "lighting", "culling", "visible", "smoothness", "metallic", "sss", "pixel_emission", "relief"
    );

    static
    {
        PREFIXES.put("constraints.bones.", FsTrack.BONE_CONSTRAINT);
        PREFIXES.put("texture.materials.", FsTrack.MATERIAL_TEXTURE);
        PREFIXES.put("physics_targets/", FsTrack.PHYSICS_TARGET);
        PREFIXES.put("pole_targets/", FsTrack.POLE_TARGET);
        PREFIXES.put("ik_targets/", FsTrack.IK_TARGET);
        PREFIXES.put("pose.bones.", FsTrack.BONE);
    }

    private FsTrackReader()
    {}

    public static List<FsTrack> read(MapType properties, MigrationContext context)
    {
        List<FsTrack> tracks = new ArrayList<>();

        if (properties.get(TRACKS) instanceof ListType list)
        {
            for (BaseType entry : list)
            {
                if (entry instanceof MapType data && data.get("channel") instanceof MapType channel)
                {
                    tracks.add(new FsTrack(data.getString("kind"), data.getString("form"), data.getString("subject"), data.getString("prop"), channel));
                }
                else
                {
                    context.issue("invalid_entry", "track");
                }
            }

            return tracks;
        }

        for (Map.Entry<String, BaseType> entry : properties)
        {
            if (entry.getValue() instanceof MapType channel && !channel.isEmpty())
            {
                tracks.add(parse(entry.getKey(), channel));
            }
        }

        return tracks;
    }

    private static FsTrack parse(String key, MapType channel)
    {
        int split = 0;

        for (int slash = key.indexOf('/'); slash > split && isAddress(key.substring(split, slash)); slash = key.indexOf('/', split))
        {
            split = slash + 1;
        }

        String form = split == 0 ? "" : key.substring(0, split - 1);
        String rest = key.substring(split);

        for (Map.Entry<String, String> prefix : PREFIXES.entrySet())
        {
            if (rest.startsWith(prefix.getKey()))
            {
                return new FsTrack(prefix.getValue(), form, rest.substring(prefix.getKey().length()), "", channel);
            }
        }

        if (WHOLE_FORM.contains(rest))
        {
            return new FsTrack(rest, form, "", "", channel);
        }

        if (rest.startsWith(MATERIALS))
        {
            for (String property : MATERIAL_PROPERTIES)
            {
                if (rest.endsWith("." + property) && rest.length() > MATERIALS.length() + property.length() + 1)
                {
                    String material = rest.substring(MATERIALS.length(), rest.length() - property.length() - 1);

                    return new FsTrack(FsTrack.MATERIAL_PROPERTY, form, material.equals("*") ? "" : material, property, channel);
                }
            }
        }

        return new FsTrack(FsTrack.PROPERTY, form, rest, "", channel);
    }

    private static boolean isAddress(String segment)
    {
        return FsReferences.isId(segment) || segment.matches("[0-9]+");
    }
}
