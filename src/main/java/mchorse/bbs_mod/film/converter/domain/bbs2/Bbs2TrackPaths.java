package mchorse.bbs_mod.film.converter.domain.bbs2;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.forms.AnchorMigrator;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.film.converter.domain.tracks.FsConstraintMerger;
import mchorse.bbs_mod.forms.forms.utils.ValueMaterials;
import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Vector3f;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Maps BBS 2 {@code animation} track paths (on a replay or animation state) into 3.0 {@code properties} keys.
 *
 * <p>Examples: {@code pose/head} -> {@code pose.bones.head}, {@code 0/pose/arm} -> {@code 0/pose.bones.arm},
 * {@code material_textures/body} -> {@code materials/body/texture}, {@code ik_controls} -> {@code ik}.
 */
public final class Bbs2TrackPaths
{
    private static final float TICKS = 20F;
    private static final String BONES = "pose.bones.";

    private static final Set<String> UNSUPPORTED_TARGET_PREFIXES = Set.of("ik_targets", "pole_targets", "physics_targets");
    private static final Set<String> UNSUPPORTED_PROPERTIES = Set.of("pickable", "additive_color", "specular");

    private static final Map<String, String> RENAMES = Map.of(
        "shader_shadow", "shaderShadow",
        "ik_controls", "ik",
        "physics_controls", "physics",
        "wind_control", "wind"
    );

    private Bbs2TrackPaths()
    {}

    /**
     * Migrates a BBS 2 {@code animation} map into a 3.0 {@code properties} map.
     *
     * @param animation the BBS 2 {@code animation} map
     * @param rootForm  the root form of the replay (before conversion), used to inspect form types and structure centers
     * @param target    the destination {@code properties} map (may already contain e.g. {@code anchor})
     */
    public static void migrate(MapType animation, MapType rootForm, MapType target, MigrationContext context)
    {
        String path = context.getPath();
        Map<String, Map<String, MapType>> constraints = new LinkedHashMap<>();

        for (Map.Entry<String, BaseType> entry : animation)
        {
            String rawPath = entry.getKey();

            context.path(path + "." + rawPath);

            MapType channel = extractChannel(entry.getValue());

            if (channel == null || channel.getList("keyframes").isEmpty())
            {
                continue;
            }

            ParsedPath parsed = parse(rawPath);

            if (parsed.property.startsWith("constraints/"))
            {
                String bone = parsed.property.substring("constraints/".length());

                if (!bone.isEmpty())
                {
                    Bbs2Values.normalizeChannel(channel, context);
                    String targetKey = parsed.partPath.isEmpty() ? "constraints" : parsed.partPath + "/constraints";

                    constraints.computeIfAbsent(targetKey, (id) -> new LinkedHashMap<>()).put(bone, channel);
                }

                continue;
            }

            MapType form = resolveForm(rootForm, parsed.partPath);
            String mapped = mapProperty(parsed.property, form);

            if (mapped == null)
            {
                context.issue("unsupported_type", rawPath);

                continue;
            }

            String fullKey = parsed.partPath.isEmpty() ? mapped : parsed.partPath + "/" + mapped;

            if (target.has(fullKey))
            {
                context.issue("channel_collision", fullKey);

                continue;
            }

            convertValues(channel, parsed.property, form, context);
            Bbs2Values.normalizeChannel(channel, context);
            checkRotations(channel, fullKey, mapped, context);
            target.put(fullKey, channel);
        }

        context.path(path);

        for (Map.Entry<String, Map<String, MapType>> entry : constraints.entrySet())
        {
            target.put(entry.getKey(), FsConstraintMerger.merge(entry.getValue(), context));
        }
    }

    /** Maps a raw BBS 2 animation path (e.g. {@code pose/head}) to its 3.0 properties key without form-type context. */
    public static String mapSimplePath(String rawPath)
    {
        ParsedPath parsed = parse(rawPath);
        String mapped = mapProperty(parsed.property, null);

        if (mapped == null)
        {
            return null;
        }

        return parsed.partPath.isEmpty() ? mapped : parsed.partPath + "/" + mapped;
    }

    /** Extracts a channel copy from either a raw channel map or an {@code $anim} wrapper. */
    private static MapType extractChannel(BaseType value)
    {
        if (Bbs2Values.isAnimated(value))
        {
            MapType track = Bbs2Values.track(value);

            return track == null ? null : track.copy().asMap();
        }

        if (value instanceof MapType map && map.has("keyframes"))
        {
            return map.copy().asMap();
        }

        return null;
    }

    /** Splits a path into leading numeric body-part indices (e.g. {@code "1/0"}) and the trailing property path. */
    private static ParsedPath parse(String rawPath)
    {
        String[] segments = rawPath.split("/");
        int split = 0;

        while (split < segments.length - 1 && isIndex(segments[split]))
        {
            split++;
        }

        StringBuilder parts = new StringBuilder();

        for (int i = 0; i < split; i++)
        {
            if (i > 0)
            {
                parts.append('/');
            }

            parts.append(segments[i]);
        }

        StringBuilder property = new StringBuilder();

        for (int i = split; i < segments.length; i++)
        {
            if (i > split)
            {
                property.append('/');
            }

            property.append(segments[i]);
        }

        return new ParsedPath(parts.toString(), property.toString());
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

    private static MapType resolveForm(MapType root, String partPath)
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
        if (property.startsWith("pose/"))
        {
            String bone = property.substring("pose/".length());

            return bone.isEmpty() ? null : BONES + bone;
        }

        if (property.startsWith("material_textures/"))
        {
            String material = property.substring("material_textures/".length());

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
        else if (property.equals("anchor") || channel.getString("type").equals("anchor"))
        {
            migrateAnchorChannel(channel, context);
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

    private static void migrateAnchorChannel(MapType channel, MigrationContext context)
    {
        String path = context.getPath();
        ListType keys = channel.getList("keyframes");
        boolean legacy = false;

        for (int i = 0; i < keys.size(); i++)
        {
            if (keys.get(i) instanceof MapType key && key.get("value") instanceof MapType anchor)
            {
                context.path(path + ".keyframes[" + i + "].value");
                legacy |= anchor.has("transform");
                AnchorMigrator.migrate(anchor, context);
            }
        }

        context.path(path);

        if (legacy && keys.size() > 1)
        {
            context.issue("approximation", "anchor.interpolation");
        }
    }

    private static void checkRotations(MapType channel, String fullKey, String mapped, MigrationContext context)
    {
        String type = channel.getString("type");

        if (mapped.startsWith(BONES) || mapped.equals("transform") || type.equals("pose_transform") || type.equals("transform"))
        {
            Bbs2Values.reportTransformRotationJumps(channel, fullKey, context);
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

    private record ParsedPath(String partPath, String property)
    {}
}
