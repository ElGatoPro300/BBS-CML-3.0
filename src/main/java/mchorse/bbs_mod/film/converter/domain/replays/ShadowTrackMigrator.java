package mchorse.bbs_mod.film.converter.domain.replays;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;

import java.util.function.Function;

/**
 * 2.2 keys the whole shadow in one {@code shadow_size} track of shadow settings (the widths along X and Z and the offsets);
 * 3.0 has a float track for each of them, so that track is split, and the plain number tracks only change their type.
 */
public final class ShadowTrackMigrator
{
    private static final String SIZE = "shadow_size";
    private static final String OPACITY = "shadow_opacity";

    private ShadowTrackMigrator()
    {}

    public static void apply(MapType tracks, MigrationContext context)
    {
        if (tracks.get(SIZE) instanceof MapType size)
        {
            String type = size.getString("type", "");

            if (type.equals("shadow_settings") || type.equals("shadow"))
            {
                split(tracks, size, context);
            }
            else
            {
                size.putString("type", "float");
            }
        }

        if (tracks.get(OPACITY) instanceof MapType opacity)
        {
            opacity.putString("type", "float");
        }
    }

    private static void split(MapType tracks, MapType size, MigrationContext context)
    {
        ListType keyframes = size.get("keyframes") instanceof ListType list ? list : new ListType();

        if (tracks.has("shadow_size_z") || tracks.has("shadow_offset_x") || tracks.has("shadow_offset_y") || tracks.has("shadow_offset_z"))
        {
            context.issue("channel_collision", "shadow_size_z");
            tracks.remove(SIZE);

            return;
        }

        tracks.put(SIZE, channel(keyframes, (settings) -> settings.getFloat("widthX", settings.getFloat("size", 0.5F))));
        tracks.put("shadow_size_z", channel(keyframes, (settings) -> settings.getFloat("widthZ", settings.getFloat("widthX", settings.getFloat("size", 0.5F)))));
        tracks.put("shadow_offset_x", channel(keyframes, (settings) -> settings.getFloat("offsetX")));
        tracks.put("shadow_offset_y", channel(keyframes, (settings) -> settings.getFloat("offsetY")));
        tracks.put("shadow_offset_z", channel(keyframes, (settings) -> settings.getFloat("offsetZ")));
    }

    private static MapType channel(ListType source, Function<MapType, Float> value)
    {
        ListType keys = new ListType();

        for (BaseType element : source)
        {
            if (element instanceof MapType keyframe)
            {
                MapType copy = keyframe.copy().asMap();
                MapType settings = keyframe.get("value") instanceof MapType map ? map : new MapType();

                copy.putFloat("value", value.apply(settings));
                keys.add(copy);
            }
        }

        MapType channel = new MapType();

        channel.putString("type", "float");
        channel.put("keyframes", keys);

        return channel;
    }
}
