package mchorse.bbs_mod.film.converter.domain.fs;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.FloatType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * The overlay colors of a form and of its bones, which are Color Paint modifiers in 3.0: both mix the surface with a color, as much as
 * the alpha of the overlay said.
 */
public final class FsOverlayColors
{
    public static final String FIELD = "color_overlay";

    private static final String BONE_FIELD = "overlay";
    private static final String POSE = "pose";
    private static final String MODIFIER = "color_paint";
    /** An overlay that does nothing. */
    private static final int NEUTRAL = 0x00ffffff;
    private static final List<String> PARAMETERS = List.of("intensity", "color_r", "color_g", "color_b");

    private FsOverlayColors()
    {}

    /** @param path the place of the form in the replay */
    public static void migrate(MapType form, String path, FsModifiers modifiers, MigrationContext context)
    {
        int color = form.getInt(FIELD, NEUTRAL);

        form.remove(FIELD);

        if (color >>> 24 != 0)
        {
            write(whole(path, modifiers), color);
        }

        for (Map.Entry<String, BaseType> entry : form)
        {
            boolean pose = entry.getKey().equals(POSE);

            if (!pose && !entry.getKey().startsWith("pose_overlay") || !(entry.getValue() instanceof MapType value))
            {
                continue;
            }

            for (String bone : bones(value))
            {
                if (pose)
                {
                    write(limb(path, bone, modifiers), boneColor(value, bone));
                }
                else
                {
                    context.issue("archived_field", entry.getKey() + "." + bone + "." + BONE_FIELD);
                }
            }
        }
    }

    /** Adds the track of the overlay color of a form to the ones of the modifiers. */
    public static void track(MapType channel, String path, FsModifiers modifiers, MapType keyed, MigrationContext context)
    {
        key(channel, whole(path, modifiers), keyed, FsOverlayColors::color, context);
    }

    /** Adds the overlays the track of a bone has. */
    public static void bone(MapType channel, String bone, String path, FsModifiers modifiers, MapType keyed, MigrationContext context)
    {
        Function<BaseType, Integer> color = (value) -> value instanceof MapType map ? map.getInt(BONE_FIELD, NEUTRAL) : NEUTRAL;

        for (BaseType entry : channel.getList("keyframes"))
        {
            if (entry instanceof MapType key && color.apply(key.get("value")) >>> 24 != 0)
            {
                if (!key(channel, limb(path, bone, modifiers), keyed, color, context))
                {
                    context.issue("channel_collision", bone + "." + BONE_FIELD);
                }

                return;
            }
        }
    }

    /** Adds the overlays of every bone in a track of whole poses. */
    public static void pose(String property, MapType channel, String path, FsModifiers modifiers, MapType keyed, MigrationContext context)
    {
        Set<String> bones = new LinkedHashSet<>();

        for (BaseType entry : channel.getList("keyframes"))
        {
            if (entry instanceof MapType key && key.get("value") instanceof MapType value)
            {
                bones.addAll(bones(value));
            }
        }

        for (String bone : bones)
        {
            if (!property.equals(POSE))
            {
                context.issue("archived_field", property + "." + bone + "." + BONE_FIELD);
            }
            else if (!key(channel, limb(path, bone, modifiers), keyed, (value) -> value instanceof MapType map ? boneColor(map, bone) : NEUTRAL, context))
            {
                context.issue("channel_collision", bone + "." + BONE_FIELD);
            }
        }
    }

    /** The bones of a pose with an overlay that shows. */
    private static Set<String> bones(MapType pose)
    {
        Set<String> bones = new LinkedHashSet<>();

        for (Map.Entry<String, BaseType> entry : pose.getMap(POSE))
        {
            if (entry.getValue() instanceof MapType bone && bone.getInt(BONE_FIELD) >>> 24 != 0)
            {
                bones.add(entry.getKey());
            }
        }

        return bones;
    }

    private static int boneColor(MapType pose, String bone)
    {
        return pose.getMap(POSE).getMap(bone).getInt(BONE_FIELD, NEUTRAL);
    }

    private static int color(BaseType value)
    {
        return value != null && value.isNumeric() ? value.asNumeric().intValue() : NEUTRAL;
    }

    private static MapType whole(String path, FsModifiers modifiers)
    {
        MapType modifier = modifiers.get(path, MODIFIER, "form");

        /* The body parts had their own overlay */
        modifier.put("target", target("form", new ListType()));

        return modifier;
    }

    private static MapType limb(String path, String bone, FsModifiers modifiers)
    {
        MapType modifier = modifiers.get(path, MODIFIER, "bone_" + bone.replace('/', '_'));
        ListType targets = new ListType();

        targets.addString("limb/" + bone);
        modifier.put("target", target("limb", targets));

        return modifier;
    }

    private static MapType target(String scope, ListType targets)
    {
        MapType target = new MapType();

        target.putString("scope", scope);
        target.put("targets", targets);
        target.putBool("include_body_parts", false);

        return target;
    }

    private static void write(MapType modifier, int color)
    {
        for (String parameter : PARAMETERS)
        {
            modifier.putFloat(parameter, component(color, parameter));
        }
    }

    private static boolean key(MapType channel, MapType modifier, MapType keyed, Function<BaseType, Integer> color, MigrationContext context)
    {
        boolean added = true;

        for (String parameter : PARAMETERS)
        {
            added &= FsModifiers.key(keyed, modifier, parameter, channel, (value) -> new FloatType(component(color.apply(value), parameter)), context);
        }

        return added;
    }

    private static float component(int color, String parameter)
    {
        int shift = switch (parameter)
        {
            case "intensity" -> 24;
            case "color_r" -> 16;
            case "color_g" -> 8;
            default -> 0;
        };

        return (color >>> shift & 0xff) / 255F;
    }
}
