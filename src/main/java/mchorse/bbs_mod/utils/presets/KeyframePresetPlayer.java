package mchorse.bbs_mod.utils.presets;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.obj.shapes.ShapeKeys;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.IKeyframeFactory;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import mchorse.bbs_mod.utils.pose.Transform;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Pure domain runtime evaluator for looping keyframe / animation-state presets.
 * Deserializes channels via {@link KeyframeFactories} and interpolates transform,
 * pose, bone pose_transform, color, visibility, and shape keys at any tick.
 */
public final class KeyframePresetPlayer
{
    public static final class FrameState
    {
        public final Transform transform = new Transform();
        public final Pose pose = new Pose();
        public final Color color = Color.white();
        public final ShapeKeys shapeKeys = new ShapeKeys();
        public boolean visible = true;
        public boolean hasTransform;
        public boolean hasPose;
        public boolean hasColor;
        public boolean hasVisible;
        public boolean hasShapeKeys;

        public void reset()
        {
            this.transform.identity();
            this.pose.transforms.clear();
            this.color.set(1F, 1F, 1F, 1F);
            this.shapeKeys.shapeKeys.clear();
            this.visible = true;
            this.hasTransform = false;
            this.hasPose = false;
            this.hasColor = false;
            this.hasVisible = false;
            this.hasShapeKeys = false;
        }
    }

    private final List<ChannelEntry> channels = new ArrayList<>();
    private float minTick;
    private float maxTick;
    private float durationTicks;
    private boolean hasVisualChannels;

    @SuppressWarnings({"rawtypes", "unchecked"})
    public void load(MapType data)
    {
        this.channels.clear();
        this.minTick = 0F;
        this.maxTick = 0F;
        this.durationTicks = 0F;
        this.hasVisualChannels = false;

        if (data == null || data.isEmpty())
        {
            return;
        }

        MapType source = data.get("properties") instanceof MapType props ? props : data;
        float min = Float.MAX_VALUE;
        float max = -Float.MAX_VALUE;

        for (String id : source.keys())
        {
            BaseType entry = source.get(id);

            if (entry == null || !entry.isMap())
            {
                continue;
            }

            MapType map = entry.asMap();

            if (!map.has("keyframes") || !map.has("type"))
            {
                continue;
            }

            String type = map.getString("type");
            IKeyframeFactory factory = KeyframeFactories.FACTORIES.get(type);

            if (factory == null)
            {
                continue;
            }

            KeyframeChannel channel = new KeyframeChannel(id, factory);

            channel.fromData(map);

            if (channel.isEmpty())
            {
                continue;
            }

            List<Keyframe> list = channel.getKeyframes();

            min = Math.min(min, list.get(0).getTick());
            max = Math.max(max, list.get(list.size() - 1).getTick());

            if (PresetInspector.is3DTrack(id, type))
            {
                this.hasVisualChannels = true;
            }

            this.channels.add(new ChannelEntry(id, PresetInspector.shortName(id), type, channel));
        }

        if (min != Float.MAX_VALUE)
        {
            this.minTick = min;
            this.maxTick = max;
            this.durationTicks = Math.max(0F, max - min);
        }
    }

    public boolean isEmpty()
    {
        return this.channels.isEmpty();
    }

    public boolean hasVisualChannels()
    {
        return this.hasVisualChannels;
    }

    public float getDurationTicks()
    {
        return this.durationTicks;
    }

    public float getMinTick()
    {
        return this.minTick;
    }

    public void evaluate(float localTick, FrameState out)
    {
        out.reset();

        if (this.channels.isEmpty())
        {
            return;
        }

        float absoluteTick = this.minTick + localTick;
        boolean hasNumericPos = false;
        float baseX = 0F;
        float baseY = 0F;
        float baseZ = 0F;

        for (ChannelEntry entry : this.channels)
        {
            Object value = entry.channel.interpolate(absoluteTick);

            if (value == null)
            {
                continue;
            }

            String type = entry.type;
            String shortName = entry.shortName.toLowerCase(Locale.ROOT);

            if (value instanceof Transform t && ("transform".equals(type) || shortName.startsWith("transform")))
            {
                if (!out.hasTransform)
                {
                    out.transform.copy(t);
                    out.hasTransform = true;
                }
                else
                {
                    out.transform.translate.add(t.translate);
                    out.transform.rotate.add(t.rotate);
                    out.transform.rotate2.add(t.rotate2);
                    out.transform.scale.mul(t.scale);
                }
            }
            else if (value instanceof Pose p)
            {
                out.pose.copy(p);
                out.hasPose = true;
            }
            else if (value instanceof PoseTransform pt)
            {
                out.pose.transforms.put(entry.shortName, (PoseTransform) pt.copy());
                out.hasPose = true;
            }
            else if (value instanceof Color c)
            {
                out.color.copy(c);
                out.hasColor = true;
            }
            else if (value instanceof Boolean b && "visible".equals(shortName))
            {
                out.visible = b;
                out.hasVisible = true;
            }
            else if (value instanceof ShapeKeys sk)
            {
                out.shapeKeys.shapeKeys.clear();
                out.shapeKeys.shapeKeys.putAll(sk.shapeKeys);
                out.hasShapeKeys = true;
            }
            else if (value instanceof Number num)
            {
                float f = num.floatValue();
                float first = this.firstNumber(entry.channel);

                if ("x".equals(shortName))
                {
                    baseX = f - first;
                    hasNumericPos = true;
                }
                else if ("y".equals(shortName))
                {
                    baseY = f - first;
                    hasNumericPos = true;
                }
                else if ("z".equals(shortName))
                {
                    baseZ = f - first;
                    hasNumericPos = true;
                }
                else if ("rx".equals(shortName) || "pitch".equals(shortName))
                {
                    out.transform.rotate.x = (float) Math.toRadians(f);
                    out.hasTransform = true;
                }
                else if ("ry".equals(shortName) || "yaw".equals(shortName) || "bodyyaw".equals(shortName))
                {
                    out.transform.rotate.y = (float) Math.toRadians(f);
                    out.hasTransform = true;
                }
                else if ("rz".equals(shortName))
                {
                    out.transform.rotate.z = (float) Math.toRadians(f);
                    out.hasTransform = true;
                }
                else if ("sx".equals(shortName))
                {
                    out.transform.scale.x = f;
                    out.hasTransform = true;
                }
                else if ("sy".equals(shortName))
                {
                    out.transform.scale.y = f;
                    out.hasTransform = true;
                }
                else if ("sz".equals(shortName))
                {
                    out.transform.scale.z = f;
                    out.hasTransform = true;
                }
            }
        }

        if (hasNumericPos)
        {
            out.transform.translate.add(baseX, baseY, baseZ);
            out.hasTransform = true;
        }
    }

    private float firstNumber(KeyframeChannel<?> channel)
    {
        if (channel.isEmpty())
        {
            return 0F;
        }

        Object v = channel.getKeyframes().get(0).getValue();

        return v instanceof Number n ? n.floatValue() : 0F;
    }

    private static final class ChannelEntry
    {
        private final String id;
        private final String shortName;
        private final String type;
        private final KeyframeChannel<?> channel;

        private ChannelEntry(String id, String shortName, String type, KeyframeChannel<?> channel)
        {
            this.id = id;
            this.shortName = shortName;
            this.type = type;
            this.channel = channel;
        }
    }
}
