package mchorse.bbs_mod.models.editor;

import mchorse.bbs_mod.cubic.animation.gecko.config.GeckoAnimationsConfig;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.data.types.StringType;

/** Renames only known bone-reference channels, leaving user text and extension fields intact. */
public final class ModelBoneReferences
{
    private ModelBoneReferences() {}

    public static MapType rename(MapType config, String from, String to)
    {
        MapType result = config.copy().asMap();
        for (String key : new String[]{"head", "anchor"})
        {
            if (from.equals(result.getString(key)))
            {
                result.putString(key, to);
            }
        }
        if (from.equals(result.getMap("look_at").getString("head")))
        {
            result.getMap("look_at").putString("head", to);
        }
        for (String key : new String[]{"items_main", "items_off", "disabledBones", "ik_bones", "ik_looks"})
        {
            ListType list = result.getList(key);
            for (int i = 0; i < list.size(); i++)
            {
                BaseType item = list.get(i);
                if (item.isString() && from.equals(item.asString()))
                {
                    list.elements.set(i, new StringType(to));
                }
                else if (item.isMap()) renameAttachment(item.asMap(), from, to);
            }
        }
        for (String key : new String[]{"fp_main", "fp_offhand"})
        {
            renameAttachment(result.getMap(key), from, to);
        }
        for (String key : result.getMap("armor_slots").keys())
        {
            renameAttachment(result.getMap("armor_slots").getMap(key), from, to);
        }
        for (String key : new String[]{"ik_curves", "bends", "bend_follow", "bend_geometry"})
        {
            renameKey(result.getMap(key), from, to);
        }
        for (String key : new String[]{"picking_overrides", "flipped_parts"})
        {
            MapType bones = result.getMap(key);
            renameKey(bones, from, to);
            for (String bone : bones.keys())
            {
                if (from.equals(bones.getString(bone))) bones.putString(bone, to);
            }
        }
        renameKey(result.getMap("sneaking_pose").getMap("pose"), from, to);
        renameKey(result.getMap("actions").getMap(GeckoAnimationsConfig.DATA_KEY).getMap("limbs"), from, to);
        return result;
    }

    /** For a map by bone. */
    private static void renameKey(MapType map, String from, String to)
    {
        if (map.has(from))
        {
            map.put(to, map.get(from));
            map.remove(from);
        }
    }

    private static void renameAttachment(MapType attachment, String from, String to)
    {
        if (from.equals(attachment.getString("group")))
        {
            attachment.putString("group", to);
        }
    }
}
