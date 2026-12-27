package mchorse.bbs_mod.film.converter.domain.bbs2;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.film.converter.domain.tracks.FsChannels;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.interps.Lerps;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import mchorse.bbs_mod.utils.pose.Transform;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The animation layers of BBS 2, which go over the transforms of the form one after another: each one adds to what is below or
 * takes it towards its own values, as much as its weight says. What the additive layers on top add becomes one overlay track of
 * 3.0, and the layers up to the last one that overrides end up in the track of the form itself.
 */
public final class Bbs2Layers
{
    private static final String TRANSFORM = "transform";
    private static final String POSE_TRANSFORM = "pose_transform";

    /** The fields of a bone that an additive layer leaves alone. */
    private static final String[] APPEARANCE = {"fix", "color", "lighting"};
    private static final String[] VALUE_HANDLES = {"ly", "ry", "ly_m", "ry_m"};

    private final Map<String, MapType> tracks;
    private final MapType form;
    private final MigrationContext context;

    /** The layers that animate each path, from the bottom to the top. */
    private final Map<String, List<Layer>> layers = new LinkedHashMap<>();

    /**
     * Applies the layers of a replay.
     *
     * @param layers the layers, as they are saved
     * @param tracks the tracks of the form by their path in BBS 2, which get what the overriding layers do
     * @param form   the form of the replay, before its conversion
     * @return the overlays by the path they go over
     */
    public static Map<String, MapType> apply(ListType layers, Map<String, MapType> tracks, MapType form, MigrationContext context)
    {
        Bbs2Layers stack = new Bbs2Layers(tracks, form, context);
        String path = context.getPath();

        for (int i = 0; i < layers.size(); i++)
        {
            context.path(path + "[" + i + "]");

            if (layers.get(i) instanceof MapType layer)
            {
                stack.read(layer);
            }
            else
            {
                context.issue("invalid_entry", "layer");
            }
        }

        context.path(path);

        return stack.fold();
    }

    private static KeyframeChannel<? extends Transform> sampler(MapType channel)
    {
        return channel.getString("type").equals(TRANSFORM)
            ? FsChannels.read(channel, KeyframeFactories.TRANSFORM)
            : FsChannels.read(channel, KeyframeFactories.POSE_TRANSFORM);
    }

    private static int first(List<KeyframeChannel<?>> channels)
    {
        float first = Float.POSITIVE_INFINITY;

        for (KeyframeChannel<?> channel : channels)
        {
            for (Keyframe<?> key : channel.getKeyframes())
            {
                first = Math.min(first, key.getTick());
            }
        }

        return first == Float.POSITIVE_INFINITY ? 0 : (int) Math.floor(first);
    }

    private static int last(List<KeyframeChannel<?>> channels)
    {
        float last = Float.NEGATIVE_INFINITY;

        for (KeyframeChannel<?> channel : channels)
        {
            for (Keyframe<?> key : channel.getKeyframes())
            {
                last = Math.max(last, key.getTick());
            }
        }

        return last == Float.NEGATIVE_INFINITY ? 0 : (int) Math.ceil(last);
    }

    private static void add(Transform target, Transform value, float weight)
    {
        target.translate.add(value.translate.x * weight, value.translate.y * weight, value.translate.z * weight);
        target.rotate.add(value.rotate.x * weight, value.rotate.y * weight, value.rotate.z * weight);
        target.scale.add((value.scale.x - 1F) * weight, (value.scale.y - 1F) * weight, (value.scale.z - 1F) * weight);
    }

    private static void blend(Transform target, Transform value, float weight)
    {
        target.translate.lerp(value.translate, weight);
        target.rotate.lerp(value.rotate, weight);
        target.scale.lerp(value.scale, weight);

        if (target instanceof PoseTransform bone && value instanceof PoseTransform other)
        {
            bone.fix = Lerps.lerp(bone.fix, other.fix, weight);
            bone.lighting = Lerps.lerp(bone.lighting, other.lighting, weight);
            bone.color.r = Lerps.lerp(bone.color.r, other.color.r, weight);
            bone.color.g = Lerps.lerp(bone.color.g, other.color.g, weight);
            bone.color.b = Lerps.lerp(bone.color.b, other.color.b, weight);
            bone.color.a = Lerps.lerp(bone.color.a, other.color.a, weight);
        }
    }

    private static MapType write(Transform transform)
    {
        MapType data = new MapType();

        transform.toData(data);

        return data;
    }

    private Bbs2Layers(Map<String, MapType> tracks, MapType form, MigrationContext context)
    {
        this.tracks = tracks;
        this.form = form;
        this.context = context;
    }

    private void read(MapType layer)
    {
        MapType keyframes = layer.getMap("keyframes");

        if (layer.getBool("mute"))
        {
            this.context.issue("archived_field", "layer.muted");

            return;
        }

        boolean override = layer.getBool("override");
        KeyframeChannel<Double> weight = FsChannels.numbers(Bbs2Values.numbers(layer.get("weight"), 1D, this.context));
        boolean animated = Bbs2Values.hasTrack(layer.get("weight"));

        for (Map.Entry<String, MapType> entry : Bbs2TrackPaths.read(keyframes, Bbs2Sections.read(keyframes.get("sections")), this.context).entrySet())
        {
            String type = entry.getValue().getString("type");

            /* BBS 2 does not mix the rest of the values: a layer with one of them does nothing */
            if (!type.equals(TRANSFORM) && !type.equals(POSE_TRANSFORM))
            {
                this.context.issue("unsupported_type", "layer." + entry.getKey());
            }
            else if (animated || weight.interpolate(0F, 1D) != 0D)
            {
                this.layers.computeIfAbsent(entry.getKey(), (key) -> new ArrayList<>()).add(new Layer(entry.getValue(), override, animated, weight));
            }
        }
    }

    private Map<String, MapType> fold()
    {
        Map<String, MapType> overlays = new LinkedHashMap<>();

        for (Map.Entry<String, List<Layer>> entry : this.layers.entrySet())
        {
            List<Layer> stack = entry.getValue();
            int top = 0;

            for (int i = 0; i < stack.size(); i++)
            {
                top = stack.get(i).override ? i + 1 : top;
            }

            if (top > 0)
            {
                this.tracks.put(entry.getKey(), this.override(entry.getKey(), stack.subList(0, top)));
            }

            if (top < stack.size())
            {
                overlays.put(entry.getKey(), this.overlay(stack.subList(top, stack.size())));
            }
        }

        return overlays;
    }

    /** The track of the form with the layers over it. */
    private MapType override(String path, List<Layer> stack)
    {
        MapType base = this.tracks.get(path);
        int bottom = 0;

        /* A layer that overrides at its full weight leaves nothing of what is below: its keyframes are the track */
        for (int i = 0; i < stack.size(); i++)
        {
            Layer layer = stack.get(i);

            if (layer.override && !layer.animated && layer.weight(0F) >= 1F)
            {
                base = layer.channel.copy().asMap();
                bottom = i + 1;
            }
        }

        List<Layer> rest = stack.subList(bottom, stack.size());

        if (rest.isEmpty())
        {
            return base;
        }

        String type = rest.get(0).channel.getString("type");
        KeyframeChannel<? extends Transform> channel = base == null ? null : sampler(base);
        Transform still = this.still(path, type);
        List<KeyframeChannel<?>> channels = new ArrayList<>();
        MapType result = FsChannels.create(type);

        if (channel != null)
        {
            channels.add(channel);
        }

        rest.forEach((layer) -> layer.collect(channels));

        for (float tick : FsChannels.ticks(first(channels), last(channels), channels))
        {
            Transform value = channel == null || channel.isEmpty() ? still.copy() : channel.interpolate(tick).copy();

            for (Layer layer : rest)
            {
                Transform over = layer.sampler.interpolate(tick);

                if (layer.override)
                {
                    blend(value, over, layer.weight(tick));
                }
                else
                {
                    add(value, over, layer.weight(tick));
                }
            }

            FsChannels.sample(result, tick, write(value));
        }

        this.context.baked(result.getList("keyframes").size());

        return result;
    }

    /** What the layers add, as one track. */
    private MapType overlay(List<Layer> stack)
    {
        Layer first = stack.get(0);

        if (stack.size() == 1 && !first.animated)
        {
            return first.scaled();
        }

        String type = first.channel.getString("type");
        List<KeyframeChannel<?>> channels = new ArrayList<>();
        MapType result = FsChannels.create(type);

        stack.forEach((layer) -> layer.collect(channels));

        for (float tick : FsChannels.ticks(first(channels), last(channels), channels))
        {
            Transform value = type.equals(TRANSFORM) ? new Transform() : new PoseTransform();

            for (Layer layer : stack)
            {
                add(value, layer.sampler.interpolate(tick), layer.weight(tick));
            }

            FsChannels.sample(result, tick, write(value));
        }

        this.context.baked(result.getList("keyframes").size());

        return result;
    }

    /** The value the form has when nothing animates it. */
    private Transform still(String path, String type)
    {
        Bbs2TrackPaths.Path parsed = Bbs2TrackPaths.parse(path);
        MapType form = Bbs2TrackPaths.resolve(this.form, parsed.parts());
        Transform transform = type.equals(TRANSFORM) ? new Transform() : new PoseTransform();
        BaseType data = null;

        if (form != null && type.equals(TRANSFORM))
        {
            data = Bbs2Values.first(form.get(parsed.property()));
        }
        else if (form != null && form.get("pose") instanceof MapType pose)
        {
            data = Bbs2FormMigrator.flattenPose(pose).getMap("pose").get(parsed.property().substring(Bbs2TrackPaths.POSE.length()));
        }

        if (data instanceof MapType map)
        {
            transform.fromData(map);
        }

        return transform;
    }

    /**
     * What a layer does to one path.
     *
     * @param animated whether its weight changes
     */
    private record Layer(MapType channel, boolean override, boolean animated, KeyframeChannel<Double> weights, KeyframeChannel<? extends Transform> sampler)
    {
        private Layer(MapType channel, boolean override, boolean animated, KeyframeChannel<Double> weights)
        {
            this(channel, override, animated, weights, Bbs2Layers.sampler(channel));
        }

        private float weight(float tick)
        {
            float weight = this.weights.interpolate(tick, 1D).floatValue();

            return this.override ? MathUtils.clamp(weight, 0F, 1F) : weight;
        }

        /** Gathers the channels that change what this layer does, to know how long it moves. */
        private void collect(List<KeyframeChannel<?>> channels)
        {
            channels.add(this.sampler);

            if (this.animated)
            {
                channels.add(this.weights);
            }
        }

        /** The same keyframes with as much of the values as the weight says. */
        private MapType scaled()
        {
            MapType copy = this.channel.copy().asMap();
            float weight = this.weight(0F);

            for (BaseType entry : copy.getList("keyframes"))
            {
                if (!(entry instanceof MapType key))
                {
                    continue;
                }

                Transform value = this.channel.getString("type").equals(TRANSFORM) ? new Transform() : new PoseTransform();
                Transform source = value.copy();

                source.fromData(key.getMap("value"));
                Bbs2Layers.add(value, source, weight);

                MapType data = write(value);

                for (String field : APPEARANCE)
                {
                    data.remove(field);
                }

                key.put("value", data);

                for (String handle : VALUE_HANDLES)
                {
                    scale(key, handle, weight);
                }
            }

            return copy;
        }

        private static void scale(MapType key, String field, float weight)
        {
            if (weight == 1F)
            {
                return;
            }

            if (key.get(field) instanceof ListType list)
            {
                ListType scaled = new ListType();

                for (int i = 0; i < list.size(); i++)
                {
                    scaled.addFloat(list.getFloat(i) * weight);
                }

                key.put(field, scaled);
            }
            else if (key.has(field))
            {
                key.putFloat(field, key.getFloat(field) * weight);
            }
        }
    }
}
