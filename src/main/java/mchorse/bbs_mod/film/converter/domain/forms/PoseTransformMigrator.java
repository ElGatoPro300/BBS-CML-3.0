package mchorse.bbs_mod.film.converter.domain.forms;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;

import java.util.List;

/**
 * The transform of one bone of a CML 2 pose. Its color could be a map, which version 3 reads as white, and it carried the
 * paint, the glow and the texture blend of the bone, which version 3 keeps in modifiers, not in poses. Rotations are left to
 * the rotation migration.
 */
public final class PoseTransformMigrator
{
    private static final int WHITE = 0xFFFFFFFF;
    private static final List<String> REMOVED = List.of("paint_color", "glowing_color", "glow_intensity", "glow_radius", "shader_shadow", "texture_blend_to", "texture_blend");

    private PoseTransformMigrator()
    {}

    /** @return whether the transform has anything only CML 2 writes */
    public static boolean isLegacy(MapType transform)
    {
        return transform.get("color") instanceof MapType || REMOVED.stream().anyMatch(transform::has);
    }

    /** Converts every bone of a pose, in place. */
    public static void pose(MapType pose, MigrationContext context)
    {
        MapType bones = pose.getMap("pose");

        for (String bone : bones.keys())
        {
            if (bones.get(bone) instanceof MapType transform)
            {
                migrate(transform, context);
            }
        }
    }

    /** Converts the poses of the static values of a form, whatever the layer they are in. */
    public static void form(MapType form, MigrationContext context)
    {
        for (String key : form.keys())
        {
            if (form.get(key) instanceof MapType value && value.get("pose") instanceof MapType)
            {
                pose(value, context);
            }
        }
    }

    /** Converts the keys of a track of poses or of bone transforms, in place; other tracks are left alone. */
    public static void track(MapType channel, MigrationContext context)
    {
        String type = channel.getString("type");
        boolean pose = type.equals("pose");

        if (!pose && !type.equals("pose_transform"))
        {
            return;
        }

        for (BaseType data : channel.getList("keyframes"))
        {
            if (data instanceof MapType key && key.get("value") instanceof MapType value)
            {
                if (pose)
                {
                    pose(value, context);
                }
                else
                {
                    migrate(value, context);
                }
            }
        }
    }

    public static void migrate(MapType transform, MigrationContext context)
    {
        if (transform.get("color") instanceof MapType color)
        {
            transform.putInt("color", argb(color, context));
        }

        if (hasPaint(transform.get("paint_color")))
        {
            context.issue("archived_field", "pose.paint");
        }

        if (transform.getFloat("glow_intensity") != 0F)
        {
            context.issue("archived_field", "pose.glow");
        }

        if (transform.has("texture_blend_to"))
        {
            context.issue("archived_field", "pose.texture_blend");
        }

        for (String key : REMOVED)
        {
            transform.remove(key);
        }
    }

    private static boolean hasPaint(BaseType paint)
    {
        if (paint instanceof MapType map)
        {
            return map.has("a") ? map.getFloat("a") != 0F : (map.getInt("color") >>> 24) != 0;
        }

        return paint != null && paint.isNumeric() && (paint.asNumeric().intValue() >>> 24) != 0;
    }

    /** The color as one number, with the tint strength of the older saves baked into it as CML 2 did on load. */
    private static int argb(MapType color, MigrationContext context)
    {
        int packed = color.getInt("color", WHITE);
        float alpha = color.has("a") ? color.getFloat("a") : (packed >>> 24) / 255F;
        float strength = color.has("blend_a") ? clamp(color.getFloat("blend_a")) : 1F;
        int result = Math.round(clamp(alpha) * 255F) << 24;

        for (int shift = 0; shift <= 16; shift += 8)
        {
            float channel = packed >> shift & 0xFF;

            result |= Math.round(255F + (channel - 255F) * strength) << shift;
        }

        if (List.of("brightness", "contrast", "hue", "saturation").stream().anyMatch((key) -> color.getFloat(key) != 0F) || color.has("transform"))
        {
            context.issue("archived_field", "pose.color_adjustments");
        }

        return result;
    }

    private static float clamp(float value)
    {
        return Math.max(0F, Math.min(1F, value));
    }
}
