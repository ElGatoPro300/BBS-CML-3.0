package mchorse.bbs_mod.film.converter.domain.tracks;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.utils.interps.IInterp;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.IKeyframeFactory;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.Collection;
import java.util.Set;
import java.util.TreeSet;

/** Reading and writing the data of keyframe channels without going through a film. */
public final class FsChannels
{
    /** How long before a sudden change the value before it is written. */
    private static final float INSTANT = 0.01F;

    private FsChannels()
    {}

    /**
     * The ticks at which something made of these channels has to be written so nothing gets lost between them: the whole ones, and
     * both sides of the ones where the value can change at once.
     */
    public static Set<Float> ticks(int first, int last, Collection<? extends KeyframeChannel<?>> channels)
    {
        Set<Float> ticks = new TreeSet<>();

        for (int tick = first; tick <= last; tick++)
        {
            ticks.add((float) tick);
        }

        for (KeyframeChannel<?> channel : channels)
        {
            Keyframe<?> previous = null;

            for (Keyframe<?> key : channel.getKeyframes())
            {
                float tick = key.getTick();

                if (previous != null && (jumps(previous) || jumps(key)) && tick - INSTANT > first && tick <= last)
                {
                    ticks.add(tick - INSTANT);
                    ticks.add(tick);
                }

                previous = key;
            }
        }

        return ticks;
    }

    /** Whether a keyframe does not arrive to the next one, or does not even go through its own value. */
    private static boolean jumps(Keyframe<?> key)
    {
        IInterp interp = key.getInterpolation().getInterp();

        return interp == Interpolations.CONST || interp == Interpolations.BSPLINE;
    }

    /** The channel as the player reads it, to sample it. */
    public static <T> KeyframeChannel<T> read(MapType data, IKeyframeFactory<T> factory)
    {
        KeyframeChannel<T> channel = new KeyframeChannel<>("", factory);

        if (!data.getList("keyframes").isEmpty())
        {
            channel.fromData(data);
        }

        return channel;
    }

    public static KeyframeChannel<Double> numbers(MapType data)
    {
        return read(data, KeyframeFactories.DOUBLE);
    }

    /** An empty channel of a type; see {@link #hold(MapType, float, BaseType)}. */
    public static MapType create(String type)
    {
        MapType channel = new MapType();

        channel.putString("type", type);
        channel.put("keyframes", new ListType());

        return channel;
    }

    /** Adds a keyframe that holds its value until the next one, unless it says the same as the one before. */
    public static void hold(MapType channel, float tick, BaseType value)
    {
        ListType keys = channel.getList("keyframes");

        if (!keys.isEmpty() && value.equals(keys.getMap(keys.size() - 1).get("value")))
        {
            return;
        }

        MapType key = new MapType();

        key.putFloat("tick", tick);
        key.put("value", value.copy());
        key.putString("interp", Interpolations.CONST.getKey());
        keys.add(key);
    }

    /** Adds the value of one more tick to a channel sampled tick by tick, where a value that stays takes only its two ends. */
    public static void sample(MapType channel, float tick, BaseType value)
    {
        ListType keys = channel.getList("keyframes");
        int size = keys.size();

        if (size > 1 && value.equals(keys.getMap(size - 1).get("value")) && value.equals(keys.getMap(size - 2).get("value")))
        {
            keys.getMap(size - 1).putFloat("tick", tick);

            return;
        }

        MapType key = new MapType();

        key.putFloat("tick", tick);
        key.put("value", value);
        keys.add(key);
    }

    /** The tick of the last keyframe, 0 for an empty channel. */
    public static float lastTick(MapType channel)
    {
        float last = 0F;

        for (BaseType key : channel.getList("keyframes"))
        {
            last = key instanceof MapType map ? Math.max(last, map.getFloat("tick")) : last;
        }

        return last;
    }
}
