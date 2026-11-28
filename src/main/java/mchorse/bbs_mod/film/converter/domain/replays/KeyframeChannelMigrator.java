package mchorse.bbs_mod.film.converter.domain.replays;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;

public final class KeyframeChannelMigrator
{
    private KeyframeChannelMigrator()
    {}

    public static boolean isChannel(BaseType source)
    {
        return source instanceof ListType || source instanceof MapType map && map.has("keyframes");
    }

    public static MapType channel(BaseType source, String type, double multiplier)
    {
        MapType result = source instanceof MapType map ? map.copy().asMap() : new MapType();
        ListType keys = source instanceof ListType list ? list : result.getList("keyframes");
        if (!isChannel(source))
        {
            keys = new ListType();
            if (source != null)
            {
                MapType key = new MapType();
                key.putFloat("tick", 0F);
                key.put("value", source.copy());
                keys.add(key);
            }
        }
        result.putString("type", type);
        result.put("keyframes", migrateChannel(keys, 0F, multiplier));
        return result;
    }

    public static ListType migrateChannel(ListType sourceList, float tickOffset, double valueMultiplier)
    {
        if (sourceList == null)
        {
            return new ListType();
        }

        ListType targetList = new ListType();

        for (BaseType element : sourceList)
        {
            if (element instanceof MapType keyframeMap)
            {
                MapType migrated = keyframeMap.copy().asMap();

                if (tickOffset != 0F && migrated.has("tick"))
                {
                    float currentTick = migrated.getFloat("tick", 0F);

                    migrated.putFloat("tick", currentTick + tickOffset);
                }

                if (valueMultiplier != 1D && migrated.has("value"))
                {
                    BaseType val = migrated.get("value");

                    if (val != null && val.isNumeric())
                    {
                        migrated.putDouble("value", val.asNumeric().doubleValue() * valueMultiplier);
                        scaleHandle(migrated, "ly", valueMultiplier);
                        scaleHandle(migrated, "ry", valueMultiplier);
                        scaleHandles(migrated, "ly_m", valueMultiplier);
                        scaleHandles(migrated, "ry_m", valueMultiplier);
                    }
                }

                targetList.add(migrated);
            }
        }

        return targetList;
    }

    private static void scaleHandle(MapType key, String id, double multiplier)
    {
        if (key.has(id) && key.get(id).isNumeric())
        {
            key.putDouble(id, key.getDouble(id) * multiplier);
        }
    }

    private static void scaleHandles(MapType key, String id, double multiplier)
    {
        if (key.has(id))
        {
            ListType target = new ListType();
            for (BaseType value : key.getList(id)) target.addDouble(value.asNumeric().doubleValue() * multiplier);
            key.put(id, target);
        }
    }

    public static void copyChannelIfExists(MapType source, MapType target, String sourceKey, String targetKey)
    {
        if (source != null && target != null && source.has(sourceKey))
        {
            target.put(targetKey, source.get(sourceKey).copy());
        }
    }
}
