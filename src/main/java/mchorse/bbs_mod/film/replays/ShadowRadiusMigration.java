package mchorse.bbs_mod.film.replays;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.Map;
import java.util.TreeMap;

/**
 * Joins the two number tracks that held the radius of a shadow ({@code shadow_size} along X and {@code shadow_size_z}
 * along Z) into one {@code shadow_size} track of both. It works on the saved data of a replay.
 */
public final class ShadowRadiusMigration
{
    private static final String KEYFRAMES = "keyframes";
    private static final String X = "shadow_size";
    private static final String Z = "shadow_size_z";

    private ShadowRadiusMigration()
    {}

    /** The data of the replay with the joined track, or the same data when there is nothing to join. */
    public static BaseType migrate(BaseType data)
    {
        if (!(data instanceof MapType replay) || !(replay.get(KEYFRAMES) instanceof MapType tracks) || !isOld(tracks))
        {
            return data;
        }

        MapType result = replay.copy().asMap();
        MapType keyframes = result.getMap(KEYFRAMES);
        /* The axis without a track keeps the radius of the replay */
        float baseX = replay.getFloat(X, 0.5F);
        float baseZ = replay.getFloat(Z, baseX);
        KeyframeChannel<Float> x = read(keyframes, X);
        KeyframeChannel<Float> z = read(keyframes, Z);
        TreeMap<Float, MapType> ticks = new TreeMap<>();

        collect(ticks, keyframes, Z);
        collect(ticks, keyframes, X);
        keyframes.remove(X);
        keyframes.remove(Z);

        if (ticks.isEmpty())
        {
            return result;
        }

        ListType joined = new ListType();

        for (Map.Entry<Float, MapType> entry : ticks.entrySet())
        {
            MapType keyframe = entry.getValue();
            ListType value = new ListType();

            value.addFloat(x.isEmpty() ? baseX : x.interpolate(entry.getKey()));
            value.addFloat(z.isEmpty() ? baseZ : z.interpolate(entry.getKey()));
            keyframe.put("value", value);
            joined.add(keyframe);
        }

        MapType channel = new MapType();

        channel.putString("type", "vector2f");
        channel.put(KEYFRAMES, joined);
        keyframes.put(X, channel);

        return result;
    }

    private static boolean isOld(MapType tracks)
    {
        return tracks.has(Z) || tracks.get(X) instanceof MapType x && !x.getString("type").equals("vector2f");
    }

    private static KeyframeChannel<Float> read(MapType tracks, String key)
    {
        KeyframeChannel<Float> channel = new KeyframeChannel<>(key, KeyframeFactories.FLOAT);

        if (tracks.get(key) instanceof MapType data && KeyframeFactories.FACTORIES.containsKey(data.getString("type")))
        {
            channel.fromData(data);
        }

        return channel;
    }

    /** Takes the saved keyframes of a track by tick: each keeps its interpolation. */
    private static void collect(Map<Float, MapType> ticks, MapType tracks, String key)
    {
        if (tracks.get(key) instanceof MapType data && data.get(KEYFRAMES) instanceof ListType list)
        {
            for (BaseType element : list)
            {
                if (element instanceof MapType keyframe)
                {
                    ticks.put(keyframe.getFloat("tick"), keyframe.copy().asMap());
                }
            }
        }
    }
}
