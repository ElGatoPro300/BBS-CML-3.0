package mchorse.bbs_mod.film.converter.domain.bbs2;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.film.converter.domain.tracks.FsChannels;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.interps.Lerps;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.pose.Transform;

import java.util.Map;

/**
 * Migrates BBS 2 animation {@code layers} onto 3.0 {@code properties}:
 * <ul>
 *   <li>Muted layers are dropped and reported.</li>
 *   <li>Additive layers with a constant weight become {@code transform_overlay} / {@code pose_overlay} tracks (scaled by weight).</li>
 *   <li>Override layers and layers with animated weights are baked tick-by-tick into the target base track (Q1).</li>
 * </ul>
 */
public final class Bbs2Layers
{
    private Bbs2Layers()
    {}

    public static void apply(ListType layers, MapType rootForm, MapType properties, MigrationContext context)
    {
        if (layers == null || layers.isEmpty())
        {
            return;
        }

        int transformOverlayIndex = 0;
        int poseOverlayIndex = 0;

        for (int i = 0; i < layers.size(); i++)
        {
            if (!(layers.get(i) instanceof MapType layer))
            {
                continue;
            }

            if (layer.getBool("mute") || layer.getBool("muted") || (layer.has("enabled") && !layer.getBool("enabled")))
            {
                context.issue("archived_field", "layers.muted");

                continue;
            }

            MapType tracks = layer.get("animation") instanceof MapType anim ? anim
                : layer.get("tracks") instanceof MapType t ? t : new MapType();

            if (tracks.isEmpty())
            {
                continue;
            }

            boolean override = isOverride(layer);
            BaseType rawWeight = layer.get("weight");
            boolean animatedWeight = Bbs2Values.hasTrack(rawWeight);
            double constantWeight = readWeight(rawWeight);

            if (!animatedWeight && constantWeight == 0D)
            {
                continue;
            }

            MapType mappedLayer = new MapType();

            Bbs2TrackPaths.migrate(tracks, rootForm, mappedLayer, context);

            if (!override && !animatedWeight)
            {
                boolean usedTransform = false;
                boolean usedPose = false;

                for (Map.Entry<String, BaseType> entry : mappedLayer)
                {
                    if (!(entry.getValue() instanceof MapType channel))
                    {
                        continue;
                    }

                    String overlayKey = overlayKey(entry.getKey(), transformOverlayIndex, poseOverlayIndex);

                    if (overlayKey == null)
                    {
                        continue;
                    }

                    if (overlayKey.contains("transform_overlay"))
                    {
                        usedTransform = true;
                    }
                    else if (overlayKey.contains("pose_overlay"))
                    {
                        usedPose = true;
                    }

                    properties.put(overlayKey, scaleTransformChannel(channel, (float) constantWeight));
                }

                if (usedTransform)
                {
                    transformOverlayIndex++;
                }

                if (usedPose)
                {
                    poseOverlayIndex++;
                }
            }
            else
            {
                MapType weightChannel = animatedWeight ? Bbs2Values.toChannel(rawWeight, "double", context) : null;

                for (Map.Entry<String, BaseType> entry : mappedLayer)
                {
                    if (entry.getValue() instanceof MapType layerChannel)
                    {
                        bakeLayer(properties, entry.getKey(), layerChannel, override, constantWeight, weightChannel, context);
                    }
                }
            }
        }
    }

    private static boolean isOverride(MapType layer)
    {
        if (layer.getBool("override"))
        {
            return true;
        }

        BaseType mode = layer.get("mode");

        if (mode == null)
        {
            return false;
        }

        if (mode.isString())
        {
            return mode.asString().equalsIgnoreCase("override");
        }

        return mode.isNumeric() && mode.asNumeric().intValue() == 1;
    }

    private static double readWeight(BaseType raw)
    {
        if (raw == null)
        {
            return 1D;
        }

        BaseType val = Bbs2Values.value(raw);

        return val != null && val.isNumeric() ? val.asNumeric().doubleValue() : 1D;
    }

    private static String overlayKey(String key, int transformIndex, int poseIndex)
    {
        int slash = key.lastIndexOf('/');
        String prefix = slash >= 0 ? key.substring(0, slash + 1) : "";
        String leaf = slash >= 0 ? key.substring(slash + 1) : key;

        if (leaf.equals("transform"))
        {
            return prefix + "transform_overlay" + (transformIndex == 0 ? "" : transformIndex);
        }

        if (leaf.startsWith("pose.bones."))
        {
            String bone = leaf.substring("pose.bones.".length());

            return prefix + "pose_overlay" + (poseIndex == 0 ? "" : poseIndex) + ".bones." + bone;
        }

        return null;
    }

    private static MapType scaleTransformChannel(MapType channel, float weight)
    {
        MapType copy = channel.copy().asMap();

        if (Math.abs(weight - 1F) < 1.0E-6F)
        {
            return copy;
        }

        for (BaseType entry : copy.getList("keyframes"))
        {
            if (entry instanceof MapType key && key.get("value") instanceof MapType value)
            {
                Transform t = new Transform();

                t.fromData(value);
                t.translate.mul(weight);
                t.rotate.mul(weight);
                t.rotate2.mul(weight);
                t.scale.set(
                    1F + (t.scale.x - 1F) * weight,
                    1F + (t.scale.y - 1F) * weight,
                    1F + (t.scale.z - 1F) * weight
                );

                MapType out = new MapType();

                t.toData(out);
                key.put("value", out);
            }
        }

        return copy;
    }

    private static void bakeLayer(
        MapType properties,
        String key,
        MapType layerChannel,
        boolean override,
        double constantWeight,
        MapType weightChannel,
        MigrationContext context
    )
    {
        MapType baseChannel = properties.get(key) instanceof MapType existing ? existing : FsChannels.create(layerChannel.getString("type"));
        float last = Math.max(FsChannels.lastTick(baseChannel), FsChannels.lastTick(layerChannel));

        if (weightChannel != null)
        {
            last = Math.max(last, FsChannels.lastTick(weightChannel));
        }

        int end = (int) Math.ceil(last);
        KeyframeChannel<Transform> baseCh = FsChannels.read(baseChannel, KeyframeFactories.TRANSFORM);
        KeyframeChannel<Transform> layerCh = FsChannels.read(layerChannel, KeyframeFactories.TRANSFORM);
        KeyframeChannel<Double> weightCh = weightChannel != null ? FsChannels.numbers(weightChannel) : null;
        String outType = layerChannel.has("type") ? layerChannel.getString("type") : "transform";
        MapType result = FsChannels.create(outType);

        context.baked(end + 1);
        context.issue("approximation", "layers.baked");

        for (int tick = 0; tick <= end; tick++)
        {
            Transform b = baseCh.isEmpty() ? new Transform() : baseCh.interpolate(tick);
            Transform l = layerCh.isEmpty() ? new Transform() : layerCh.interpolate(tick);
            float w = (float) MathUtils.clamp(weightCh != null ? weightCh.interpolate(tick, constantWeight) : constantWeight, 0D, 1D);
            Transform out = new Transform();

            if (override)
            {
                out.translate.set(Lerps.lerp(b.translate.x, l.translate.x, w), Lerps.lerp(b.translate.y, l.translate.y, w), Lerps.lerp(b.translate.z, l.translate.z, w));
                out.rotate.set(Lerps.lerp(b.rotate.x, l.rotate.x, w), Lerps.lerp(b.rotate.y, l.rotate.y, w), Lerps.lerp(b.rotate.z, l.rotate.z, w));
                out.rotate2.set(Lerps.lerp(b.rotate2.x, l.rotate2.x, w), Lerps.lerp(b.rotate2.y, l.rotate2.y, w), Lerps.lerp(b.rotate2.z, l.rotate2.z, w));
                out.scale.set(Lerps.lerp(b.scale.x, l.scale.x, w), Lerps.lerp(b.scale.y, l.scale.y, w), Lerps.lerp(b.scale.z, l.scale.z, w));
            }
            else
            {
                out.translate.set(b.translate.x + l.translate.x * w, b.translate.y + l.translate.y * w, b.translate.z + l.translate.z * w);
                out.rotate.set(b.rotate.x + l.rotate.x * w, b.rotate.y + l.rotate.y * w, b.rotate.z + l.rotate.z * w);
                out.rotate2.set(b.rotate2.x + l.rotate2.x * w, b.rotate2.y + l.rotate2.y * w, b.rotate2.z + l.rotate2.z * w);
                out.scale.set(b.scale.x + (l.scale.x - 1F) * w, b.scale.y + (l.scale.y - 1F) * w, b.scale.z + (l.scale.z - 1F) * w);
            }

            MapType data = new MapType();

            out.toData(data);
            FsChannels.sample(result, tick, data);
        }

        properties.put(key, result);
    }
}
