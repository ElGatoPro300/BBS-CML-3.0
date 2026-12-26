package mchorse.bbs_mod.film.converter.domain.bbs2;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.FloatType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.forms.forms.utils.ValueMaterials;
import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Vector3f;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The tracks of a form: from the names of BBS 2 to the ones of 3.0 ({@code 0/pose/arm} is {@code 0/pose.bones.arm},
 * {@code material_textures/body} is {@code materials/body/texture}).
 */
public final class Bbs2TrackPaths
{
    /** What the path of a bone starts with, after the ones of the body parts. */
    public static final String POSE = "pose/";
    public static final String SECTIONS = "sections";

    private static final String MATERIAL_TEXTURES = "material_textures/";
    private static final String LIGHTING = "lighting";
    private static final float TICKS = 20F;
    private static final String BONES = "pose.bones.";
    private static final String BONE_OVERLAYS = "pose_overlay.bones.";

    private static final Set<String> UNSUPPORTED_TARGET_PREFIXES = Set.of("ik_targets", "pole_targets", "physics_targets");
    private static final Set<String> UNSUPPORTED_PROPERTIES = Set.of("pickable", "additive_color", "specular", "center_x", "center_y", "center_z");

    private static final Map<String, String> RENAMES = Map.of(
        "shader_shadow", "shaderShadow",
        "ik_controls", "ik",
        "physics_controls", "physics",
        "wind_control", "wind"
    );

    /**
     * Reads the tracks of a form with only the keyframes 3.0 can play, still by their path in BBS 2.
     *
     * @param tracks   the tracks, which are not changed
     * @param sections the sections these tracks repeat
     */
    public static Map<String, MapType> read(MapType tracks, List<MapType> sections, MigrationContext context)
    {
        String path = context.getPath();
        Map<String, MapType> result = new LinkedHashMap<>();

        for (Map.Entry<String, BaseType> entry : tracks)
        {
            if (entry.getKey().equals(SECTIONS) || !(entry.getValue() instanceof MapType source) || source.getList("keyframes").isEmpty())
            {
                continue;
            }

            String key = normalize(entry.getKey());
            MapType channel = source.copy().asMap();

            context.path(path + "." + key);
            retype(channel, key);
            Bbs2Values.normalizeChannel(channel, context);
            Bbs2Sections.expand(channel, sections, key, context);
            result.put(key, channel);
        }

        context.path(path);

        return result;
    }

    /**
     * Gives the tracks of a form their names of 3.0.
     *
     * @param tracks the tracks by their path in BBS 2
     * @param form   the form they animate, before its conversion
     * @param target the properties of 3.0
     */
    public static void write(Map<String, MapType> tracks, MapType form, MapType target, MigrationContext context)
    {
        String path = context.getPath();

        for (Map.Entry<String, MapType> entry : tracks.entrySet())
        {
            Path parsed = parse(entry.getKey());
            MapType owner = resolve(form, parsed.parts());
            String mapped = mapProperty(parsed.property(), owner);

            context.path(path + "." + entry.getKey());

            if (mapped == null)
            {
                context.issue("unsupported_type", entry.getKey());

                continue;
            }

            String key = parsed.child(mapped);

            if (target.has(key))
            {
                context.issue("channel_collision", key);

                continue;
            }

            convertValues(entry.getValue(), parsed.property(), owner, context);
            checkRotations(entry.getValue(), key, context);
            target.put(key, entry.getValue());
        }

        context.path(path);
    }

    /** Puts the tracks that go over the transform and the bones of a form, by the path they go over. */
    public static void writeOverlays(Map<String, MapType> overlays, MapType target)
    {
        for (Map.Entry<String, MapType> entry : overlays.entrySet())
        {
            Path parsed = parse(entry.getKey());
            String property = parsed.property();

            target.put(parsed.child(property.startsWith(POSE) ? BONE_OVERLAYS + property.substring(POSE.length()) : property + "_overlay"), entry.getValue());
        }
    }

    /** The names some tracks had before. */
    private static String normalize(String key)
    {
        return key.replace("pose.bones.", POSE).replace("texture.materials.", MATERIAL_TEXTURES).replace("wind_controls", "wind_control");
    }

    /** The lighting was a switch before, and the bones had a plain transform. */
    private static void retype(MapType channel, String key)
    {
        String type = channel.getString("type");

        if (key.endsWith(LIGHTING) && type.equals("boolean"))
        {
            channel.putString("type", "float");

            for (BaseType entry : channel.getList("keyframes"))
            {
                if (entry instanceof MapType map)
                {
                    map.put("value", new FloatType(map.getBool("value") ? 1F : 0F));
                }
            }
        }
        else if (parse(key).property().startsWith(POSE) && type.equals("transform"))
        {
            channel.putString("type", "pose_transform");
        }
    }

    /** Splits a path into the positions of the body parts it goes through and the property of the last form. */
    public static Path parse(String path)
    {
        int split = 0;

        while (path.indexOf('/', split) > split && isIndex(path.substring(split, path.indexOf('/', split))))
        {
            split = path.indexOf('/', split) + 1;
        }

        return new Path(split == 0 ? "" : path.substring(0, split - 1), path.substring(split));
    }

    private static boolean isIndex(String segment)
    {
        if (segment.isEmpty())
        {
            return false;
        }

        for (int i = 0; i < segment.length(); i++)
        {
            char c = segment.charAt(i);

            if (c < '0' || c > '9')
            {
                return false;
            }
        }

        return true;
    }

    /** The form some body parts lead to, or {@code null}. */
    public static MapType resolve(MapType root, String partPath)
    {
        if (root == null || partPath.isEmpty())
        {
            return root;
        }

        MapType current = root;

        for (String segment : partPath.split("/"))
        {
            int index = Integer.parseInt(segment);
            ListType parts = Bbs2FormMigrator.partsOf(current);

            if (index < 0 || index >= parts.size() || !(parts.get(index) instanceof MapType part))
            {
                return null;
            }

            current = part.getMap("form");
        }

        return current;
    }

    private static String mapProperty(String property, MapType form)
    {
        if (property.startsWith(POSE))
        {
            String bone = property.substring(POSE.length());

            return bone.isEmpty() ? null : BONES + bone;
        }

        if (property.startsWith(MATERIAL_TEXTURES))
        {
            String material = property.substring(MATERIAL_TEXTURES.length());

            return material.isEmpty() ? null : "materials/" + ValueMaterials.key(material) + "/texture";
        }

        for (String prefix : UNSUPPORTED_TARGET_PREFIXES)
        {
            if (property.equals(prefix) || property.startsWith(prefix + "/"))
            {
                return null;
            }
        }

        if (UNSUPPORTED_PROPERTIES.contains(property))
        {
            return null;
        }

        String formType = Bbs2FormMigrator.formType(form);

        if (formType.equals("video"))
        {
            if (property.equals("video"))
            {
                return "texture";
            }

            if (property.equals("videoOffset"))
            {
                return "video_offset";
            }
        }

        return RENAMES.getOrDefault(property, property);
    }

    private static void convertValues(MapType channel, String property, MapType form, MigrationContext context)
    {
        String formType = Bbs2FormMigrator.formType(form);

        if (property.equals("pose") || channel.getString("type").equals("pose"))
        {
            for (BaseType entry : channel.getList("keyframes"))
            {
                if (entry instanceof MapType key && key.get("value") instanceof MapType pose)
                {
                    key.put("value", Bbs2FormMigrator.flattenPose(pose));
                }
            }
        }
        else if (formType.equals("video") && property.equals("videoOffset"))
        {
            for (String field : new String[] {"value", "ly", "ry"})
            {
                scaleChannel(channel, field, TICKS);
            }
        }
        else if (formType.equals("structure") && property.equals("transform"))
        {
            Vector3f center = Bbs2FormMigrator.structureCenter(form);

            if (center != null)
            {
                for (BaseType entry : channel.getList("keyframes"))
                {
                    if (entry instanceof MapType key)
                    {
                        key.put("value", shiftTransform(key.get("value"), center));
                    }
                }
            }
        }
    }

    private static void checkRotations(MapType channel, String key, MigrationContext context)
    {
        String type = channel.getString("type");

        if (type.equals("pose_transform") || type.equals("transform"))
        {
            Bbs2Values.reportTransformRotationJumps(channel, key, context);
        }
    }

    private static void scaleChannel(MapType channel, String field, float factor)
    {
        for (BaseType entry : channel.getList("keyframes"))
        {
            if (entry instanceof MapType key && key.has(field))
            {
                key.putFloat(field, key.getFloat(field) * factor);
            }
        }
    }

    private static MapType shiftTransform(BaseType value, Vector3f center)
    {
        Transform transform = new Transform();

        if (value instanceof MapType map)
        {
            transform.fromData(map);
        }

        transform.translate.sub(center);
        transform.pivot.add(center);

        MapType out = new MapType();

        transform.toData(out);

        return out;
    }

    private Bbs2TrackPaths()
    {}

    /**
     * @param parts    the positions of the body parts, joined with slashes; empty for the form itself
     * @param property the rest of the path
     */
    public record Path(String parts, String property)
    {
        /** The path of another property of the same form. */
        private String child(String property)
        {
            return this.parts.isEmpty() ? property : this.parts + "/" + property;
        }
    }
}
