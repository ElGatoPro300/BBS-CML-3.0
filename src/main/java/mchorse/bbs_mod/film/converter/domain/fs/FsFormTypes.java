package mchorse.bbs_mod.film.converter.domain.fs;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.data.types.StringType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.film.converter.domain.tracks.FsFields;
import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Vector3f;

import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;

/** What only one type of form keeps another way: its fields and the tracks that animate them. */
public final class FsFormTypes
{
    /** The size 3.0 draws the fonts of the assets at. */
    public static final double FONT_SIZE = 11D;

    private static final String FONTS = "assets:fonts/";
    private static final float TICKS = 20F;

    private static final Set<String> UNSUPPORTED_LABEL = Set.of("fontSize", "lineHeight");
    /** The colors BBS FS writes for the marks of a bone nobody chose one for. In 3.0 they have the common one. */
    private static final Map<String, Integer> MARK_COLORS = Map.of("ik_target_color", 0xffffff, "bone_controller_color", 0xffd84d);
    private static final Map<String, String> VIDEO = Map.of("video", "texture", "videoOffset", "video_offset");

    private FsFormTypes()
    {}

    public static void fields(MapType form, MigrationContext context)
    {
        switch (type(form))
        {
            case "label" -> label(form, context);
            case "model" -> model(form);
            case "video" -> video(form);
            case "structure" -> structure(form, context);
            case "mob" -> FsFields.drop(form, "bone_tracks", true, context);
            default -> {}
        }
    }

    /** The name in 3.0 of a property of a form, null when it has none. */
    public static String property(MapType form, String property)
    {
        return switch (type(form))
        {
            case "label" -> UNSUPPORTED_LABEL.contains(property) ? null : property;
            case "video" -> VIDEO.getOrDefault(property, property);
            case "structure" -> property.equals("origin") ? null : property;
            case "mob" -> property.equals("bone_tracks") ? null : property;
            default -> property;
        };
    }

    /**
     * Changes the values of a track of a property.
     *
     * @param form the form it animates, as it was before the conversion
     */
    public static void track(MapType form, String property, MapType channel, MigrationContext context)
    {
        String type = type(form);

        if (type.equals("label") && property.equals("font"))
        {
            channel.putString("type", "string");
            each(channel, "value", (value) -> new StringType(fontName(value, context)));
        }
        else if (type.equals("video") && property.equals("videoOffset"))
        {
            for (String key : new String[] {"value", "ly", "ry"})
            {
                scale(channel, key);
            }
        }
        else if (type.equals("structure") && property.equals("transform"))
        {
            Vector3f origin = origin(form);

            if (origin != null)
            {
                each(channel, "value", (value) -> moved(value, origin));
            }
        }
    }

    /** The name 3.0 gives to a font file: the one of the file, straight inside the folder of fonts. */
    public static String fontName(BaseType link, MigrationContext context)
    {
        if (link == null || !link.isString() || link.asString().isEmpty())
        {
            return "";
        }

        String path = link.asString();
        String name = path.substring(path.lastIndexOf('/') + 1).replaceFirst("(?i)\\.(ttf|otf)$", "");

        if (!path.startsWith(FONTS) || path.indexOf('/', FONTS.length()) >= 0)
        {
            context.issue("approximation", "font." + name);
        }

        return name;
    }

    public static MapType write(Transform transform)
    {
        MapType data = new MapType();

        transform.toData(data);

        return data;
    }

    private static String type(MapType form)
    {
        String id = form == null ? "" : form.getString("id");

        return id.startsWith("bbs:") ? id.substring(4) : id;
    }

    private static void label(MapType form, MigrationContext context)
    {
        String font = fontName(form.get("font"), context);

        form.putString("font", font);
        FsFields.drop(form, "lineHeight", 0, context);

        if (!font.isEmpty() && form.getDouble("fontSize", 9D) != FONT_SIZE)
        {
            context.issue("approximation", "fontSize");
        }

        form.remove("fontSize");
    }

    private static void model(MapType form)
    {
        MapType bones = form.getMap("bones");

        for (String name : bones.keys())
        {
            MapType bone = bones.getMap(name);

            MARK_COLORS.forEach((key, color) ->
            {
                if (bone.has(key) && bone.getInt(key) == color)
                {
                    bone.remove(key);
                }
            });
        }
    }

    private static void video(MapType form)
    {
        for (Map.Entry<String, String> entry : VIDEO.entrySet())
        {
            if (form.has(entry.getKey()))
            {
                form.put(entry.getValue(), form.get(entry.getKey()));
                form.remove(entry.getKey());
            }
        }

        /* From seconds to ticks */
        form.putFloat("video_offset", form.getFloat("video_offset") * TICKS);
    }

    /** The origin moves the structure under its transform, which in 3.0 is a pivot at the same place. */
    private static void structure(MapType form, MigrationContext context)
    {
        Vector3f origin = origin(form);

        form.remove("origin");

        if (origin != null)
        {
            form.put("transform", moved(form.getMap("transform"), origin));

            if (!FsReferences.parts(form).isEmpty())
            {
                /* The parts hang from the transform, and the origin did not move them */
                context.issue("approximation", "origin");
            }
        }
    }

    private static Vector3f origin(MapType form)
    {
        ListType list = form.getList("origin");

        if (list.size() != 3)
        {
            return null;
        }

        Vector3f origin = new Vector3f(list.getFloat(0), list.getFloat(1), list.getFloat(2));

        return origin.lengthSquared() == 0F ? null : origin;
    }

    private static MapType moved(BaseType value, Vector3f origin)
    {
        Transform transform = new Transform();

        if (value instanceof MapType map)
        {
            transform.fromData(map);
        }

        transform.translate.sub(origin);
        transform.pivot.add(origin);

        return write(transform);
    }

    private static void scale(MapType channel, String field)
    {
        for (BaseType key : channel.getList("keyframes"))
        {
            if (key instanceof MapType map && map.has(field))
            {
                map.putFloat(field, map.getFloat(field) * TICKS);
            }
        }
    }

    private static void each(MapType channel, String field, UnaryOperator<BaseType> change)
    {
        for (BaseType key : channel.getList("keyframes"))
        {
            if (key instanceof MapType map)
            {
                map.put(field, change.apply(map.get(field)));
            }
        }
    }
}
