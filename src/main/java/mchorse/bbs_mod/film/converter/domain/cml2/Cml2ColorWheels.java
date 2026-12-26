package mchorse.bbs_mod.film.converter.domain.cml2;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.IntType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.film.converter.domain.replays.KeyframeChannelMigrator;
import mchorse.bbs_mod.film.converter.domain.tracks.FsChannels;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.List;
import java.util.Set;

/**
 * The lift, the gamma and the gain of a color clip. CML 2 had a number for each component; 3.0 has one color for the three, which goes
 * from 0 to 1.
 */
public final class Cml2ColorWheels
{
    private static final String BRIGHTNESS = "grade.brightness";
    private static final List<String> WHEELS = List.of("lift", "gamma", "gain");
    private static final List<String> COMPONENTS = List.of("R", "G", "B");
    private static final double SCALE = 0.25D;

    /**
     * @param channels the tracks of the converted clip, with its brightness already in them
     */
    public static void migrate(MapType source, MapType channels, MigrationContext context)
    {
        for (String wheel : WHEELS)
        {
            List<MapType> components = COMPONENTS.stream().map((component) -> component(source, wheel + component)).toList();

            if (components.stream().noneMatch(Cml2ColorWheels::isUsed))
            {
                continue;
            }

            double lowest = lowest(components);
            double base = 0D;

            /* The lift is added right before the brightness, so what is below 0 can go to it */
            if (wheel.equals("lift") && lowest < 0D)
            {
                base = lowest;
                channels.put(BRIGHTNESS, shift(channels.getMap(BRIGHTNESS), base));
            }

            channels.put("grade." + wheel, join(components, base, wheel, context));
        }
    }

    public static void remove(MapType clip)
    {
        for (String wheel : WHEELS)
        {
            COMPONENTS.forEach((component) -> clip.remove(wheel + component));
        }
    }

    private static MapType component(MapType source, String key)
    {
        return source.has(key) ? KeyframeChannelMigrator.channel(source.get(key), "double", SCALE) : FsChannels.create("double");
    }

    private static boolean isUsed(MapType channel)
    {
        for (BaseType key : channel.getList("keyframes"))
        {
            if (key instanceof MapType map && map.getDouble("value") != 0D)
            {
                return true;
            }
        }

        return false;
    }

    private static int length(List<MapType> channels)
    {
        return (int) Math.ceil(channels.stream().map(FsChannels::lastTick).reduce(0F, Math::max));
    }

    private static double lowest(List<MapType> components)
    {
        List<KeyframeChannel<Double>> channels = components.stream().map(FsChannels::numbers).toList();
        double lowest = 0D;

        for (float tick : FsChannels.ticks(0, length(components), channels))
        {
            for (KeyframeChannel<Double> channel : channels)
            {
                lowest = Math.min(lowest, channel.interpolate(tick, 0D));
            }
        }

        return lowest;
    }

    private static MapType shift(MapType channel, double amount)
    {
        if (channel.getList("keyframes").isEmpty())
        {
            MapType created = FsChannels.create("double");
            MapType key = new MapType();

            key.putFloat("tick", 0F);
            key.putDouble("value", amount);
            created.getList("keyframes").add(key);

            return created;
        }

        for (BaseType data : channel.getList("keyframes"))
        {
            if (data instanceof MapType key)
            {
                key.putDouble("value", key.getDouble("value") + amount);
            }
        }

        return channel;
    }

    /** One track of colors; with the same keyframes in the three components they stay, otherwise it is written tick by tick. */
    private static MapType join(List<MapType> components, double base, String wheel, MigrationContext context)
    {
        List<KeyframeChannel<Double>> channels = components.stream().map(FsChannels::numbers).toList();
        MapType result = FsChannels.create("color");
        Set<Float> ticks = FsChannels.ticks(0, length(components), channels);
        boolean clamped = false;

        for (float tick : ticks)
        {
            for (KeyframeChannel<Double> channel : channels)
            {
                double value = channel.interpolate(tick, 0D) - base;

                clamped |= value < 0D || value > 1D;
            }
        }

        if (clamped)
        {
            context.issue("range_clamped", "grade." + wheel);
        }

        if (isAligned(components))
        {
            for (BaseType data : components.getFirst().getList("keyframes"))
            {
                MapType key = data.copy().asMap();

                key.put("value", color(channels, key.getFloat("tick"), base));
                result.getList("keyframes").add(key);
            }

            return result;
        }

        for (float tick : ticks)
        {
            FsChannels.sample(result, tick, color(channels, tick, base));
        }

        return result;
    }

    /** Whether the components change at the same ticks in the same way, without handles, which are of each value. */
    private static boolean isAligned(List<MapType> components)
    {
        ListType first = components.getFirst().getList("keyframes");

        for (MapType component : components)
        {
            ListType keys = component.getList("keyframes");

            if (keys.size() != first.size())
            {
                return false;
            }

            for (int i = 0; i < keys.size(); i++)
            {
                if (!shape(keys.getMap(i)).equals(shape(first.getMap(i))) || keys.getMap(i).get("interp") != null && keys.getMap(i).get("interp").toString().contains("bezier"))
                {
                    return false;
                }
            }
        }

        return true;
    }

    private static MapType shape(MapType key)
    {
        MapType shape = key.copy().asMap();

        shape.remove("value");

        return shape;
    }

    private static IntType color(List<KeyframeChannel<Double>> channels, float tick, double base)
    {
        int color = Colors.A100;

        for (KeyframeChannel<Double> channel : channels)
        {
            double value = Math.min(1D, Math.max(0D, channel.interpolate(tick, 0D) - base));

            color = color & Colors.A100 | (color << 8 & 0xFFFFFF) | (int) Math.round(value * 255D);
        }

        return new IntType(color);
    }

    private Cml2ColorWheels()
    {}
}
