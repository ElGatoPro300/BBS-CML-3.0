package mchorse.bbs_mod.utils.presets;

import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.pose.PosePresetUtils;
import mchorse.bbs_mod.utils.presets.PresetInspection.ClipSummary;
import mchorse.bbs_mod.utils.presets.PresetInspection.Kind;
import mchorse.bbs_mod.utils.presets.PresetInspection.TrackSummary;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Pure domain analyzer that inspects any preset {@link MapType} and builds a
 * {@link PresetInspection} describing its type, timeline span, tracks, or clips.
 */
public final class PresetInspector
{
    public static PresetInspection inspect(String scopeKey, MapType data)
    {
        if (data == null || data.isEmpty())
        {
            return new PresetInspection(Kind.GENERIC, 0F, 0F, 0, false, List.of(), List.of(), List.of());
        }

        if ("modifiers".equals(scopeKey) && data.has("modifiers") && data.get("modifiers").isList())
        {
            return inspectModifiers(data);
        }

        if (data.has("clips") && data.get("clips").isList())
        {
            return inspectClips(data);
        }

        if ("animation_states".equals(scopeKey) || (data.has("properties") && data.get("properties").isMap()))
        {
            return inspectAnimationState(data);
        }

        if (looksLikeKeyframes(data))
        {
            return inspectKeyframes(Kind.KEYFRAMES, data);
        }

        if ("body_parts".equals(scopeKey) || data.has("body_parts") || (data.has("form") && data.get("form").isMap()))
        {
            return inspectBodyPart(data);
        }

        if ("guns".equals(scopeKey) || data.has("projectileTransform"))
        {
            return inspectGun(data);
        }

        if ("layouts".equals(scopeKey) || "particle_layouts".equals(scopeKey))
        {
            return inspectGeneric(Kind.LAYOUT, data);
        }

        return inspectGeneric(Kind.GENERIC, data);
    }

    public static boolean is3DTrack(String id, String type)
    {
        String t = type == null ? "" : type.toLowerCase(Locale.ROOT);
        String name = shortName(id).toLowerCase(Locale.ROOT);

        if (t.equals("transform") || t.equals("pose") || t.equals("pose_transform") || t.equals("color") || t.equals("shape_keys"))
        {
            return true;
        }

        return name.equals("x") || name.equals("y") || name.equals("z")
            || name.equals("rx") || name.equals("ry") || name.equals("rz")
            || name.equals("sx") || name.equals("sy") || name.equals("sz")
            || name.equals("yaw") || name.equals("pitch") || name.equals("headyaw") || name.equals("bodyyaw")
            || name.equals("visible") || name.equals("color") || name.equals("transform") || name.equals("pose");
    }

    public static String shortName(String id)
    {
        if (id == null || id.isEmpty())
        {
            return "";
        }

        int slash = id.lastIndexOf('/');
        String tail = slash >= 0 ? id.substring(slash + 1) : id;
        int dot = tail.lastIndexOf('.');

        return dot >= 0 && tail.contains(".bones.") ? tail.substring(dot + 1) : tail;
    }

    private static boolean looksLikeKeyframes(MapType data)
    {
        for (String key : data.keys())
        {
            BaseType entry = data.get(key);

            if (entry != null && entry.isMap())
            {
                MapType channel = entry.asMap();

                if (channel.has("keyframes") && channel.has("type"))
                {
                    return true;
                }
            }
        }

        return false;
    }

    private static PresetInspection inspectAnimationState(MapType data)
    {
        MapType merged = new MapType();

        if (data.get("properties") instanceof MapType props)
        {
            for (String key : props.keys())
            {
                merged.put(key, props.get(key));
            }
        }

        if (data.get("modifier_keyframes") instanceof MapType mods)
        {
            for (String key : mods.keys())
            {
                merged.put(key, mods.get(key));
            }
        }

        return inspectKeyframes(Kind.ANIMATION_STATE, merged);
    }

    private static PresetInspection inspectKeyframes(Kind kind, MapType data)
    {
        List<RawTrack> rawTracks = new ArrayList<>();
        float minTick = Float.MAX_VALUE;
        float maxTick = -Float.MAX_VALUE;
        int totalKeyframes = 0;
        boolean supports3D = false;

        for (String id : data.keys())
        {
            BaseType entry = data.get(id);

            if (entry == null || !entry.isMap())
            {
                continue;
            }

            MapType channel = entry.asMap();

            if (!channel.has("keyframes") || !channel.has("type"))
            {
                continue;
            }

            String type = channel.getString("type");
            ListType list = channel.getList("keyframes");
            float[] ticks = new float[list.size()];
            int[] colors = "color".equals(type) ? new int[list.size()] : new int[0];

            for (int i = 0; i < list.size(); i++)
            {
                MapType kf = list.getMap(i);
                float tick = kf.getFloat("tick");

                ticks[i] = tick;
                minTick = Math.min(minTick, tick);
                maxTick = Math.max(maxTick, tick);

                if (colors.length > 0 && kf.has("value"))
                {
                    Color c = KeyframeFactories.COLOR.fromData(kf.get("value"));

                    colors[i] = c != null ? c.getARGBColor() : 0xffffffff;
                }
            }

            totalKeyframes += list.size();
            supports3D |= is3DTrack(id, type);
            rawTracks.add(new RawTrack(id, type, ticks, colors, describeTrackDetail(type, list)));
        }

        if (minTick == Float.MAX_VALUE)
        {
            minTick = 0F;
            maxTick = 0F;
        }

        float span = Math.max(0.0001F, maxTick - minTick);
        List<TrackSummary> summaries = new ArrayList<>();

        for (RawTrack raw : rawTracks)
        {
            float[] normalized = new float[raw.ticks.length];

            for (int i = 0; i < raw.ticks.length; i++)
            {
                normalized[i] = raw.ticks.length == 1 && maxTick == minTick
                    ? 0.5F
                    : (raw.ticks[i] - minTick) / span;
            }

            summaries.add(new TrackSummary(
                raw.id,
                shortName(raw.id),
                raw.type,
                raw.ticks.length,
                normalized,
                raw.colors,
                raw.detail
            ));
        }

        return new PresetInspection(kind, minTick, maxTick, totalKeyframes, supports3D, summaries, List.of(), List.of());
    }

    private static String describeTrackDetail(String type, ListType keyframes)
    {
        if (keyframes.isEmpty())
        {
            return "";
        }

        if ("float".equals(type) || "double".equals(type) || "integer".equals(type) || "long".equals(type))
        {
            double min = Double.MAX_VALUE;
            double max = -Double.MAX_VALUE;

            for (int i = 0; i < keyframes.size(); i++)
            {
                double v = keyframes.getMap(i).getDouble("value");

                min = Math.min(min, v);
                max = Math.max(max, v);
            }

            return formatNum(min) + " -> " + formatNum(max);
        }

        if ("pose".equals(type))
        {
            int maxBones = 0;

            for (int i = 0; i < keyframes.size(); i++)
            {
                MapType value = keyframes.getMap(i).getMap("value");

                maxBones = Math.max(maxBones, PosePresetUtils.countModifiedBones(value));
            }

            return maxBones > 0 ? String.valueOf(maxBones) : "";
        }

        return "";
    }

    private static String formatNum(double value)
    {
        if (Math.abs(value - Math.rint(value)) < 0.005D)
        {
            return String.valueOf((long) Math.rint(value));
        }

        return String.format(Locale.ROOT, "%.2f", value);
    }

    private static PresetInspection inspectClips(MapType data)
    {
        ListType list = data.getList("clips");
        List<ClipSummary> clips = new ArrayList<>();
        int minTick = Integer.MAX_VALUE;
        int maxTick = 0;

        for (int i = 0; i < list.size(); i++)
        {
            MapType clip = list.getMap(i);
            String type = clip.getString("type").replaceFirst("^bbs:", "");
            String title = clip.getString("title");
            int tick = clip.getInt("tick");
            int duration = Math.max(1, clip.getInt("duration"));
            int layer = clip.getInt("layer");

            minTick = Math.min(minTick, tick);
            maxTick = Math.max(maxTick, tick + duration);
            clips.add(new ClipSummary(type, title, tick, duration, layer));
        }

        if (minTick == Integer.MAX_VALUE)
        {
            minTick = 0;
        }

        return new PresetInspection(Kind.CLIPS, minTick, maxTick, clips.size(), false, List.of(), clips, List.of());
    }

    private static PresetInspection inspectBodyPart(MapType data)
    {
        List<String> details = new ArrayList<>();
        boolean hasForm = false;

        if (data.has("body_parts") && data.get("body_parts").isList())
        {
            ListType parts = data.getList("body_parts");

            for (int i = 0; i < parts.size(); i++)
            {
                MapType part = parts.getMap(i);

                if (part.get("form") instanceof MapType form)
                {
                    String id = form.getString("id");
                    String bone = part.getString("bone");

                    hasForm = true;
                    details.add(bone.isEmpty() ? id : bone + " -> " + id);
                }
            }
        }
        else if (data.get("form") instanceof MapType form)
        {
            hasForm = true;
            details.add(form.getString("id"));
        }

        return new PresetInspection(Kind.BODY_PART, 0F, 0F, details.size(), hasForm, List.of(), List.of(), details);
    }

    private static PresetInspection inspectGun(MapType data)
    {
        List<String> details = new ArrayList<>();
        boolean hasForm = false;

        for (String key : new String[] {"form", "projectile", "muzzle_flash", "shell"})
        {
            if (data.get(key) instanceof MapType form && !form.getString("id").isEmpty())
            {
                hasForm = true;
                details.add(key + ": " + form.getString("id"));
            }
        }

        return new PresetInspection(Kind.GUN, 0F, 0F, details.size(), hasForm, List.of(), List.of(), details);
    }

    /** A preset of modifiers: each modifier with its type, folder and how many of its tracks have keys; the folded tracks are counted. */
    private static PresetInspection inspectModifiers(MapType data)
    {
        List<PresetInspection.ModifierSummary> modifiers = new ArrayList<>();
        Map<String, Integer> tracksOf = new HashMap<>();
        int tracks = 0;

        if (data.has("channels") && data.get("channels").isMap())
        {
            for (String path : data.getMap("channels").keys())
            {
                String id = ModifierKeyframePaths.extractInstanceId(path);

                tracksOf.merge(id, 1, Integer::sum);
                tracks += 1;
            }
        }

        for (BaseType element : data.getList("modifiers"))
        {
            if (element.isMap())
            {
                MapType modifier = element.asMap();

                modifiers.add(new PresetInspection.ModifierSummary(
                    modifier.getString(ModifierRegistry.INSTANCE.getTypeKey()),
                    modifier.getString("group", ""),
                    tracksOf.getOrDefault(modifier.getString("instance_id"), 0),
                    namesOf(modifier.getString("names", ""))
                ));
            }
        }

        int folded = 0;

        if (data.has("folds") && data.get("folds").isMap())
        {
            MapType folds = data.getMap("folds");

            for (String key : folds.keys())
            {
                folded += folds.getBool(key) ? 1 : 0;
            }
        }

        return new PresetInspection(Kind.MODIFIERS, modifiers, tracks, folded, data.getString("kind", ""));
    }

    /** The names the user gave a modifier, by language: the text it is stored as, read. */
    private static Map<String, String> namesOf(String stored)
    {
        Map<String, String> names = new HashMap<>();
        MapType read = stored.isEmpty() ? null : DataToString.mapFromString(stored);

        if (read != null)
        {
            for (String language : read.keys())
            {
                if (read.get(language).isString() && !read.getString(language).isEmpty())
                {
                    names.put(language, read.getString(language));
                }
            }
        }

        return names;
    }

    private static PresetInspection inspectGeneric(Kind kind, MapType data)
    {
        List<String> details = new ArrayList<>();

        for (String key : data.keys())
        {
            BaseType value = data.get(key);

            if (value == null)
            {
                continue;
            }

            if (value.isList())
            {
                details.add(key + " (" + value.asList().size() + ")");
            }
            else if (value.isMap())
            {
                details.add(key + " (" + value.asMap().size() + ")");
            }
            else
            {
                details.add(key);
            }
        }

        return new PresetInspection(kind, 0F, 0F, details.size(), false, List.of(), List.of(), details);
    }

    private static final class RawTrack
    {
        private final String id;
        private final String type;
        private final float[] ticks;
        private final int[] colors;
        private final String detail;

        private RawTrack(String id, String type, float[] ticks, int[] colors, String detail)
        {
            this.id = id;
            this.type = type;
            this.ticks = ticks;
            this.colors = colors;
            this.detail = detail;
        }
    }

    private PresetInspector()
    {}
}
