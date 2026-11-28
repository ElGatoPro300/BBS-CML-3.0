package mchorse.bbs_mod.film.converter.domain.forms;

import mchorse.bbs_mod.data.MatrixData;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Matrix4f;

import java.util.Map;

/** Converts only identified anchor values; scene evaluation remains with the host. */
public final class AnchorMigrator
{
    public static void migrate(MapType anchor, MigrationContext context)
    {
        if (!anchor.has("transform")) return;
        if (validOffset(anchor.get("offset")))
        {
            context.issue("channel_collision", "anchor.offset");
            anchor.remove("transform");
            return;
        }
        if (anchor.has("offset")) context.issue("invalid_entry", "anchor.offset");
        if (!(anchor.get("transform") instanceof MapType data))
        {
            context.issue("invalid_entry", "anchor.transform");
            return;
        }
        Transform transform = new Transform();
        transform.fromData(data);
        Matrix4f matrix = transform.createMatrix();
        if (!matrix.isFinite() || !matrix.isAffine())
        {
            context.issue("invalid_entry", "anchor.transform");
            return;
        }
        anchor.put("offset", MatrixData.toData(matrix));
        anchor.remove("transform");
    }

    public static void tracks(MapType properties, MigrationContext context)
    {
        String path = context.getPath();
        for (Map.Entry<String, BaseType> entry : properties)
        {
            String name = entry.getKey();
            if (!name.equals("anchor") && !name.endsWith("/anchor")) continue;
            if (!(entry.getValue() instanceof MapType channel)) continue;
            int index = 0;
            boolean legacy = false;
            for (BaseType data : channel.getList("keyframes"))
            {
                context.path(path + ".properties." + name + ".keyframes[" + index++ + "].value");
                if (data instanceof MapType key && key.get("value") instanceof MapType anchor)
                {
                    legacy |= anchor.has("transform");
                    migrate(anchor, context);
                }
            }
            /* Native matrix blending differs from the old same-target TRS interpolation. */
            context.path(path + ".properties." + name);
            if (legacy && channel.getList("keyframes").size() > 1) context.issue("approximation", "anchor.interpolation");
        }
        context.path(path);
    }

    private static boolean validOffset(BaseType data)
    {
        if (!(data instanceof ListType list) || list.size() != 16) return false;
        for (BaseType component : list)
        {
            if (!component.isNumeric() || !Float.isFinite(component.asNumeric().floatValue())) return false;
        }
        return list.getFloat(3) == 0F && list.getFloat(7) == 0F && list.getFloat(11) == 0F && list.getFloat(15) == 1F;
    }

    private AnchorMigrator()
    {}
}
