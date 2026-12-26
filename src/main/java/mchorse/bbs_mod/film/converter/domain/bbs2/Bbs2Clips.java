package mchorse.bbs_mod.film.converter.domain.bbs2;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.DoubleType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;

/** What every clip of BBS 2 has, on the camera or in the actions of a replay. */
public final class Bbs2Clips
{
    private static final String PREFIX = "bbs:";
    private static final String[] FIELDS = {"tick", "duration", "layer", "enabled", "title", "uid", "envelope"};
    /** The envelope that takes its factor from a track. */
    private static final int MODE_FACTOR = 3;

    /** Gives a clip the name of its identity and the envelope of 3.0. */
    public static void normalize(MapType clip, MigrationContext context)
    {
        if (clip.has("uuid"))
        {
            clip.put("uid", clip.get("uuid"));
            clip.remove("uuid");
        }

        if (clip.get("envelope") instanceof MapType envelope)
        {
            envelope(envelope, context);
        }
    }

    /** A clip of another type at the same place, with the same name and envelope. */
    public static MapType create(MapType source, String type)
    {
        MapType clip = new MapType();

        clip.putString("type", type);

        for (String field : FIELDS)
        {
            if (source.has(field))
            {
                clip.put(field, source.get(field).copy());
            }
        }

        return clip;
    }

    /** The type without the name of the mod. */
    public static String type(MapType clip)
    {
        String type = clip.getString("type");

        return type.startsWith(PREFIX) ? type.substring(PREFIX.length()) : type;
    }

    public static int duration(MapType clip)
    {
        return Math.max(1, clip.getInt("duration", 1));
    }

    public static boolean hasEnvelope(MapType clip)
    {
        return clip.getMap("envelope").getBool("enabled");
    }

    /** Whether two clips are ever seen at the same time. */
    public static boolean overlap(MapType a, MapType b)
    {
        return a.getInt("tick") < b.getInt("tick") + duration(b) && b.getInt("tick") < a.getInt("tick") + duration(a);
    }

    private static void envelope(MapType envelope, MigrationContext context)
    {
        BaseType factor = envelope.get("factor");
        BaseType old = envelope.get("channel");
        BaseType interpolation = envelope.get("interpolation");

        if (interpolation != null)
        {
            envelope.put("pre", interpolation.copy());
            envelope.put("post", interpolation.copy());
            envelope.remove("interpolation");
        }

        envelope.remove("factor");
        envelope.remove("channel");

        if (envelope.getInt("mode") != MODE_FACTOR && !envelope.getBool("keyframes"))
        {
            return;
        }

        MapType channel;

        if (!Bbs2Values.hasTrack(factor) && old instanceof MapType track && !track.getList("keyframes").isEmpty())
        {
            channel = track.copy().asMap();
            channel.putString("type", "double");
            Bbs2Values.normalizeChannel(channel, context);
        }
        else
        {
            channel = Bbs2Values.toChannel(factor == null ? new DoubleType(1D) : factor, "double", context);
        }

        envelope.putInt("mode", 0);
        envelope.putBool("keyframes", true);
        envelope.put("channel", channel);
    }

    private Bbs2Clips()
    {}
}
