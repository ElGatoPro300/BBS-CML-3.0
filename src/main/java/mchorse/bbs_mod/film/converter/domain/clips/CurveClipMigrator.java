package mchorse.bbs_mod.film.converter.domain.clips;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.film.converter.domain.replays.KeyframeChannelMigrator;

public final class CurveClipMigrator
{
    public static MapType migrate(MapType source, MigrationContext context)
    {
        MapType result = source.copy().asMap();
        result.putString("type", "bbs:curve");
        MapType channels = result.getMap("channels");
        if (source.has("key") && source.has("channel"))
        {
            String id = source.getString("key");
            if (!channels.has(id)) channels.put(id, source.get("channel").copy());
            else context.issue("channel_collision", id);
            result.remove("key");
            result.remove("channel");
        }
        /* CML 2 kept the sky out of the other tracks */
        if (source.has("chroma_sky"))
        {
            if (!channels.has("chroma_sky") && !KeyframeChannelMigrator.channel(source.get("chroma_sky"), "chroma_sky", 1D).getList("keyframes").isEmpty())
            {
                channels.put("chroma_sky", source.get("chroma_sky").copy());
            }

            result.remove("chroma_sky");
        }

        if (channels.has("chroma_sky"))
        {
            MapType legacy = KeyframeChannelMigrator.channel(channels.get("chroma_sky"), "chroma_sky", 1D);
            split(legacy, channels, "enabled", "boolean", context);
            split(legacy, channels, "terrain", "boolean", context);
            split(legacy, channels, "clouds", "boolean", context);
            split(legacy, channels, "billboard", "double", context);
            split(legacy, channels, "color", "color", context);
            channels.remove("chroma_sky");
        }
        result.put("channels", channels);
        return result;
    }

    private static void split(MapType legacy, MapType channels, String field, String type, MigrationContext context)
    {
        String id = "chroma_sky_" + field;
        if (channels.has(id))
        {
            context.issue("channel_collision", id);
            return;
        }
        MapType channel = legacy.copy().asMap();
        channel.putString("type", type);
        ListType keys = new ListType();
        for (BaseType data : legacy.getList("keyframes"))
        {
            MapType key = data.asMap().copy().asMap();
            if (!(key.get("value") instanceof MapType value))
            {
                context.issue("invalid_entry", "chroma_sky.value");
                continue;
            }
            if (field.equals("color")) key.putInt("value", value.getInt(field, 0x757575) | 0xFF000000);
            else if (field.equals("billboard")) key.putDouble("value", value.getDouble(field, 0D));
            else key.putBool("value", value.getBool(field, !field.equals("enabled")));
            keys.add(key);
        }
        channel.put("keyframes", keys);
        channels.put(id, channel);
    }

    private CurveClipMigrator()
    {}
}
