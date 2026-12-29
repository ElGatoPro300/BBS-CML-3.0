package mchorse.bbs_mod.models.editor;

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
        for (String key : new String[]{"fp_main", "fp_off"})
        {
            renameAttachment(result.getMap(key), from, to);
        }
        for (String key : result.getMap("armor_slots").keys())
        {
            renameAttachment(result.getMap("armor_slots").getMap(key), from, to);
        }
        MapType curves = result.getMap("ik_curves");
        if (curves.has(from))
        {
            curves.put(to, curves.get(from));
            curves.remove(from);
        }
        MapType sneak = result.getMap("sneaking_pose");
        if (sneak.has(from))
        {
            sneak.put(to, sneak.get(from));
            sneak.remove(from);
        }
        return result;
    }

    private static void renameAttachment(MapType attachment, String from, String to)
    {
        if (from.equals(attachment.getString("group")))
        {
            attachment.putString("group", to);
        }
    }
}
