package mchorse.bbs_mod.film.converter.domain.replays;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.film.replays.PerLimbService;

import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

public final class PoseToLimbsMigrator
{
    private PoseToLimbsMigrator()
    {}

    public static String normalizeChannelKey(String key)
    {
        String normalized = key.startsWith("bodyparts/") ? key.substring(10) : key;
        int colon = normalized.indexOf(':');
        if (colon < 0 || colon == normalized.length() - 1)
        {
            return normalized;
        }
        int slash = normalized.lastIndexOf('/', colon);
        String pose = normalized.substring(slash + 1, colon);
        return PerLimbService.isPoseName(pose)
            ? normalized.substring(0, colon) + ".bones." + normalized.substring(colon + 1)
            : normalized;
    }

    public static MapType migrateFormProperties(MapType source, MigrationContext context)
    {
        MapType result = new MapType();
        Set<String> legacyLayers = new TreeSet<>();
        /* Native destination paths take precedence regardless of source insertion order. */
        for (Map.Entry<String, BaseType> entry : source)
        {
            if (entry.getKey().equals(normalizeChannelKey(entry.getKey())))
            {
                result.put(entry.getKey(), entry.getValue().copy());
            }
        }
        for (Map.Entry<String, BaseType> entry : source)
        {
            String key = normalizeChannelKey(entry.getKey());
            if (result.has(key) && !key.equals(entry.getKey()))
            {
                context.issue("channel_collision", key);
                continue;
            }
            BaseType channel = entry.getValue();
            result.put(key, channel.copy());
            if (PerLimbService.isPoseBoneChannel(key))
            {
                context.addPoseChannel();
                if (entry.getKey().contains(":")) legacyLayers.add(PerLimbService.parsePoseBonePath(key).propertyKey());
            }
        }
        /* Legacy limb-only layers start from an empty runtime pose, not the static pose. */
        for (String layer : legacyLayers)
        {
            if (result.get(layer) instanceof MapType existing && !existing.getList("keyframes").isEmpty()) continue;
            MapType channel = new MapType();
            MapType key = new MapType();
            ListType keys = new ListType();
            key.putFloat("tick", 0F);
            key.put("value", new MapType());
            keys.add(key);
            channel.putString("type", "pose");
            channel.put("keyframes", keys);
            result.put(layer, channel);
        }
        /* Transform rotations are radians. CML 3 reads legacy r2 natively. */
        return result;
    }
}
