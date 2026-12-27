package mchorse.bbs_mod.film.converter.domain.clips;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.joml.Matrices;

import org.joml.Vector3f;

/** The points of a path could be some distance ahead of where they were; 3.0 has points that already are there. */
public final class PathClipMigrator
{
    private PathClipMigrator()
    {}

    public static MapType migrate(MapType clip, MigrationContext context)
    {
        MapType migrated = GenericModifierMigrator.migrate(clip, context);
        boolean moved = false;

        for (BaseType data : migrated.getList("points"))
        {
            if (data instanceof MapType position)
            {
                moved |= move(position);
            }
        }

        /* Between two points that look to different sides the distance went around, not straight */
        if (moved)
        {
            context.issue("approximation", "path.distance");
        }

        return migrated;
    }

    private static boolean move(MapType position)
    {
        MapType point = position.getMap("point");
        MapType angle = position.getMap("angle");
        float distance = angle.getFloat("distance");

        angle.remove("distance");

        if (distance == 0F)
        {
            return false;
        }

        Vector3f look = Matrices.rotation(MathUtils.toRad(angle.getFloat("pitch")), MathUtils.toRad(-angle.getFloat("yaw") - 180F));

        point.putDouble("x", point.getDouble("x") + look.x * distance);
        point.putDouble("y", point.getDouble("y") + look.y * distance);
        point.putDouble("z", point.getDouble("z") + look.z * distance);

        return true;
    }
}
