package mchorse.bbs_mod.film.replays;

import mchorse.bbs_mod.api.FormPropertyAliases;
import mchorse.bbs_mod.api.FormPropertyInterceptors;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.capture.nbt.NbtTrackId;
import mchorse.bbs_mod.film.capture.nbt.NbtTrackValue;
import mchorse.bbs_mod.film.capture.nbt.NbtValueKind;
import mchorse.bbs_mod.film.capture.nbt.WorldTimeTrack;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.settings.values.base.BaseKeyframeFactoryValue;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueOpaque;
import mchorse.bbs_mod.settings.values.core.ValuePose;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.KeyframeSegment;
import mchorse.bbs_mod.utils.keyframes.factories.IKeyframeFactory;
import mchorse.bbs_mod.utils.keyframes.factories.IOverlayChannelProvider;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import mchorse.bbs_mod.utils.pose.Transform;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

public class FormProperties extends ValueGroup
{
    private static final Pattern COLOR_TRACK = Pattern.compile("(?:\\d+/)*color");

    public final Map<String, KeyframeChannel> properties = new HashMap<>();

    public static void applyColorMetadata(Form form, KeyframeSegment<?> segment)
    {
        form.noshadingOpacity.setRuntimeValue(segment == null ? null : segment.getClosest().isNoshadingOpacity());
    }

    public FormProperties(String id)
    {
        super(id);
    }

    public void shift(float tick)
    {
        for (KeyframeChannel<?> value : this.properties.values())
        {
            for (Keyframe<?> keyframe : value.getKeyframes())
            {
                keyframe.setTick(keyframe.getTick() + tick);
            }
        }
    }

    public KeyframeChannel getOrCreate(Form form, String key)
    {
        key = FormPropertyAliases.resolvePath(key);
        BaseValue value = this.get(key);
        BaseValue property = FormUtils.getProperty(form, key);

        if (value instanceof ValueOpaque)
        {
            return null;
        }

        if (value instanceof KeyframeChannel channel)
        {
            adapt(channel, property);

            return channel;
        }

        if (property != null)
        {
            return this.create(property);
        }

        if (PerLimbService.isPoseBoneChannel(key))
        {
            return this.registerChannel(key, KeyframeFactories.POSE_TRANSFORM);
        }

        return null;
    }

    public KeyframeChannel create(BaseValue property)
    {
        if (property.isVisible() && property instanceof BaseKeyframeFactoryValue<?> keyframeFactoryValue)
        {
            String key = FormUtils.getPropertyPath(property);
            IKeyframeFactory factory = keyframeFactoryValue.getFactory();

            if (factory == KeyframeFactories.TRANSFORM && PerLimbService.isPoseBoneChannel(key))
            {
                factory = KeyframeFactories.POSE_TRANSFORM;
            }

            KeyframeChannel channel = new KeyframeChannel(key, factory);

            this.properties.put(key, channel);
            this.add(channel);

            return channel;
        }

        return null;
    }

    /** Gives some tracks another id, all at once, so two of them can take the one of each other. The empty ones are made again when they are needed. */
    public void rename(Map<String, String> ids)
    {
        if (ids.isEmpty())
        {
            return;
        }

        List<KeyframeChannel> channels = new ArrayList<>();

        this.preNotify();

        for (Map.Entry<String, String> entry : ids.entrySet())
        {
            KeyframeChannel channel = this.properties.remove(entry.getKey());

            if (channel != null)
            {
                this.remove(channel);
                channel.setId(entry.getValue());

                if (!channel.isEmpty())
                {
                    channels.add(channel);
                }
            }
        }

        for (KeyframeChannel channel : channels)
        {
            this.properties.put(channel.getId(), channel);
            this.add(channel);
        }

        this.postNotify();
    }

    public KeyframeChannel registerChannel(String key, IKeyframeFactory factory)
    {
        KeyframeChannel channel = this.properties.get(key);

        if (channel == null)
        {
            channel = new KeyframeChannel(key, factory);

            this.properties.put(key, channel);
            this.add(channel);
        }

        return channel;
    }

    public void applyProperties(Form form, float tick)
    {
        this.applyProperties(form, tick, 1F);
    }

    /**
     * The time a channel is read at: the tick, or a stepped one. {@code pose} is true for the channels of the pose of a limb
     * (a bone track or a whole pose), false for the other properties.
     */
    public interface ChannelTick
    {
        public float of(KeyframeChannel channel, boolean pose, float tick);

        /**
         * The time one component of a property that holds several numbers (a shape key) is read at, when it is not the one of
         * the whole property. The default is the time of the property.
         */
        public default float ofComponent(KeyframeChannel channel, String componentId, float tick)
        {
            return this.of(channel, false, tick);
        }

        /** Whether components can be read at their own time (the stack has a Step that could select some). */
        public default boolean perComponent()
        {
            return false;
        }
    }

    public void applyProperties(Form form, float tick, float blend)
    {
        this.applyProperties(form, tick, blend, null, true, null);
    }

    public void applyProperties(Form form, float tick, float blend, ChannelTick channelTick)
    {
        this.applyProperties(form, tick, blend, channelTick, true, null);
    }

    public void applyProperties(Form form, float tick, float blend, boolean resetUntargetedPoseLayers)
    {
        this.applyProperties(form, tick, blend, null, resetUntargetedPoseLayers, null);
    }

    public void applyProperties(Form form, float tick, float blend, boolean resetUntargetedPoseLayers, KeyframeChannel<?> omitted)
    {
        this.applyProperties(form, tick, blend, null, resetUntargetedPoseLayers, omitted);
    }

    public void applyProperties(Form form, float tick, float blend, ChannelTick channelTick, boolean resetUntargetedPoseLayers, KeyframeChannel<?> omitted)
    {
        if (form == null)
        {
            return;
        }

        float clampedBlend = MathUtils.clamp(blend, 0F, 1F);
        List<KeyframeChannel> poseBoneChannels = new ArrayList<>();

        for (KeyframeChannel value : this.properties.values())
        {
            if (value == omitted)
            {
                continue;
            }
            if (!PerLimbService.isPoseBoneChannel(value.getId()))
            {
                this.applyProperty(channelTick == null ? tick : channelTick.of(value, value.getFactory() == KeyframeFactories.POSE, tick), form, value, clampedBlend, channelTick == null || !channelTick.perComponent() ? null : channelTick, tick);
            }
            else
            {
                poseBoneChannels.add(value);
            }
        }

        Set<String> processedLayers = new HashSet<>();

        for (KeyframeChannel value : poseBoneChannels)
        {
            PerLimbService.PoseBonePath poseBonePath = PerLimbService.parsePoseBonePath(value.getId());

            if (poseBonePath != null)
            {
                String poseKey = poseBonePath.propertyKey();
                if (resetUntargetedPoseLayers && processedLayers.add(poseKey) && !this.properties.containsKey(poseKey))
                {
                    BaseValue pose = FormUtils.getProperty(form, poseKey);
                    if (pose instanceof ValuePose valuePose)
                    {
                        valuePose.setRuntimeValue(null);
                    }
                }
            }
        }

        for (KeyframeChannel value : poseBoneChannels)
        {
            this.applyProperty(channelTick == null ? tick : channelTick.of(value, true, tick), form, value, clampedBlend);
        }
    }

    public void applyPreviewProperty(Form form, KeyframeChannel channel, float tick)
    {
        this.applyProperty(tick, form, channel, 1F);
    }

    private void applyProperty(float tick, Form form, KeyframeChannel value, float blend)
    {
        this.applyProperty(tick, form, value, blend, null, tick);
    }

    /**
     * @param components when not {@code null}, the components of a property that holds several numbers are read at the time
     *                   this says, apart from the one of the whole property ({@code tick})
     * @param realTick   the tick before any stepping
     */
    private void applyProperty(float tick, Form form, KeyframeChannel value, float blend, ChannelTick components, float realTick)
    {
        /* The track of an NBT key or of a data entry is not a property of the form: it gives the mob its values */
        if (NbtTrackId.isAnyTrack(value.getId()))
        {
            this.applyTrack(form, value, tick);

            return;
        }

        if (FormPropertyInterceptors.intercept(form, value, tick, blend))
        {
            return;
        }

        PerLimbService.PoseBonePath poseBonePath = PerLimbService.parsePoseBonePath(value.getId());

        if (poseBonePath != null)
        {
            String bone = poseBonePath.bone();
            BaseValue poseValue = FormUtils.getProperty(form, poseBonePath.propertyKey());

            if (poseValue instanceof ValuePose pose)
            {
                KeyframeSegment segment = value.find(tick);

                if (segment != null)
                {
                    /* Copy on write */
                    if (pose.getRuntimeValue() == null)
                    {
                        pose.setRuntimeValue(pose.getOriginalValue().copy());
                    }

                    PoseTransform transform = pose.get().get(bone);
                    boolean isNew = transform == null;

                    if (isNew)
                    {
                        transform = new PoseTransform();
                        pose.get().transforms.put(bone, transform);
                    }

                    Transform interpolated = (Transform) this.interpolateValue(value, new PoseTransform(), segment, blend);

                    transform.add(interpolated);
                }
            }

            return;
        }

        BaseValueBasic property = FormUtils.getProperty(form, value.getId());

        if (property == null)
        {
            return;
        }

        adapt(value, property);

        KeyframeSegment segment = value.find(tick);

        boolean colorTrack = isColorTrack(value.getId());

        if (segment != null)
        {
            /* Always sync true and false from the colour keyframe, so toggling it off does not leave the runtime on. */
            if (colorTrack)
            {
                applyColorMetadata(form, segment);
            }

            Object interpolated = this.interpolateValue(value, property.get(), segment, blend);

            if (components != null)
            {
                interpolated = this.mixComponents(value, interpolated, components, realTick, tick);
            }

            property.setRuntimeValue(interpolated);
        }
        else if (blend >= 1F)
        {
            if (colorTrack)
            {
                applyColorMetadata(form, null);
            }

            property.setRuntimeValue(null);
        }
    }

    /** Gives the mob form the value of an NBT track or of a data track at the tick, or takes it away when the track has none. */
    private void applyTrack(Form form, KeyframeChannel value, float tick)
    {
        if (!(form instanceof MobForm mob))
        {
            return;
        }

        String id = value.getId();
        boolean nbt = NbtTrackId.isTrack(id);
        String key = nbt ? NbtTrackId.flatKey(id) : NbtTrackId.dataName(id);
        KeyframeSegment segment = value.find(tick);

        boolean worldTime = this.getParent() instanceof Replay replay ? replay.isWorldTime(id) : WorldTimeTrack.isByDefault(id);

        mob.trackValues.setWorldTime(id, worldTime && segment != null ? worldTimeElapsed(value, tick) : null);

        if (segment == null)
        {
            if (nbt) mob.trackValues.removeNbt(key);
            else mob.trackValues.removeData(key);

            return;
        }

        Object interpolated = segment.createInterpolated();

        if (!nbt)
        {
            mob.trackValues.putData(key, interpolated);

            return;
        }

        /* The track of a key that can be absent: its keyframe says whether the key is there and its value */
        if (interpolated instanceof NbtTrackValue track)
        {
            BaseType present = track.toType();

            if (!track.enabled())
            {
                mob.trackValues.putAbsent(key);
            }
            else if (present == null)
            {
                mob.trackValues.removeNbt(key);
            }
            else
            {
                mob.trackValues.putNbt(key, present);
            }

            return;
        }

        BaseType type = nbtKind(id, value.getFactory()).toType(interpolated);

        if (type == null)
        {
            mob.trackValues.removeNbt(key);
        }
        else
        {
            mob.trackValues.putNbt(key, type);
        }
    }

    private static long worldTimeElapsed(KeyframeChannel<?> channel, float tick)
    {
        List<Float> ticks = new ArrayList<>();
        List<Long> values = new ArrayList<>();

        for (Keyframe<?> keyframe : channel.getKeyframes())
        {
            Object held = keyframe.getValue() instanceof NbtTrackValue track ? track.payload() : keyframe.getValue();

            ticks.add(keyframe.getTick());
            values.add(held instanceof Number number ? number.longValue() : 0L);
        }

        return WorldTimeTrack.elapsed(ticks, values, tick);
    }

    /** The NBT kind a track holds: the mark of its id (byte, short, complex), else what its keyframes are. */
    private static NbtValueKind nbtKind(String id, IKeyframeFactory factory)
    {
        NbtValueKind marked = NbtTrackId.markedKind(id);

        if (marked != null)
        {
            return marked;
        }

        if (factory == KeyframeFactories.INTEGER)
        {
            return NbtValueKind.INT;
        }
        else if (factory == KeyframeFactories.LONG)
        {
            return NbtValueKind.LONG;
        }
        else if (factory == KeyframeFactories.FLOAT)
        {
            return NbtValueKind.FLOAT;
        }
        else if (factory == KeyframeFactories.DOUBLE)
        {
            return NbtValueKind.DOUBLE;
        }

        return NbtValueKind.STRING;
    }

    /** A component that is read at another time than the whole property takes its value from that time (shape keys). */
    private Object mixComponents(KeyframeChannel value, Object interpolated, ChannelTick components, float realTick, float wholeTick)
    {
        IOverlayChannelProvider provider = IOverlayChannelProvider.of(value.getFactory());

        if (provider == null || interpolated == null)
        {
            return interpolated;
        }

        List<String> ids = provider.listOverlayChannels(interpolated);

        if (ids.size() <= 1)
        {
            return interpolated;
        }

        IKeyframeFactory factory = value.getFactory();
        Object mixed = null;

        for (String id : ids)
        {
            float own = components.ofComponent(value, id, realTick);

            if (own == wholeTick)
            {
                continue;
            }

            KeyframeSegment other = value.find(own);

            if (other == null)
            {
                continue;
            }

            if (mixed == null)
            {
                mixed = factory.copy(interpolated);
            }

            mixed = provider.writeOverlayChannel(mixed, id, provider.readOverlayChannel(other.createInterpolated(), id));
        }

        return mixed == null ? interpolated : mixed;
    }

    /**
     * The colour track of a form or of one of its body parts (the carrier of the no shading flag): {@code color}, {@code 0/color}...
     * A colour of something inside a form (a material, an addon's value) is not it.
     */
    public static boolean isColorTrack(String id)
    {
        return COLOR_TRACK.matcher(id).matches();
    }

    /** A channel saved with another factory than the one its property has now takes the one of the property when it can. */
    private static void adapt(KeyframeChannel channel, BaseValue property)
    {
        if (property instanceof BaseKeyframeFactoryValue<?> factoryValue && channel.getFactory() != factoryValue.getFactory())
        {
            channel.convert(factoryValue.getFactory());
        }
    }

    private Object interpolateValue(KeyframeChannel value, Object current, KeyframeSegment segment, float blend)
    {
        if (blend < 1F)
        {
            IKeyframeFactory factory = value.getFactory();
            Object v = factory.copy(current);
            Object a = factory.copy(segment.createInterpolated());
            Object interpolated = factory.interpolate(v, v, a, a, Interpolations.LINEAR, blend);

            return factory.copy(interpolated);
        }

        return segment.createInterpolated();
    }

    public void resetProperties(Form form)
    {
        if (form == null)
        {
            return;
        }

        if (form instanceof MobForm mob)
        {
            mob.trackValues.clear();
        }

        for (KeyframeChannel value : this.properties.values())
        {
            BaseValueBasic property = FormUtils.getProperty(form, value.getId());

            /* A channel with no property of the form (a bone track, an NBT track) says nothing about the others */
            if (property == null)
            {
                continue;
            }

            property.setRuntimeValue(null);
        }
    }

    /** Takes a channel away, with its keyframes; false when there is none of that id. */
    public boolean removeChannel(String id)
    {
        KeyframeChannel channel = this.properties.remove(id);

        if (channel == null)
        {
            return false;
        }

        this.remove(channel);

        return true;
    }

    public void cleanUp()
    {
        Iterator<KeyframeChannel> it = this.properties.values().iterator();

        while (it.hasNext())
        {
            KeyframeChannel next = it.next();

            if (next.isEmpty())
            {
                it.remove();
                this.remove(next);
            }
        }
    }

    @Override
    public void fromData(BaseType data)
    {
        this.removeAll();
        this.properties.clear();

        if (!data.isMap())
        {
            return;
        }

        MapType map = data.asMap();

        for (String original : map.keys())
        {
            String key = FormPropertyAliases.resolvePath(original);

            if (!key.equals(original) && map.has(key))
            {
                continue;
            }

            MapType mapType = map.getMap(original);

            if (mapType.isEmpty())
            {
                continue;
            }

            if (!KeyframeFactories.FACTORIES.containsKey(mapType.getString("type")))
            {
                this.add(new ValueOpaque(key, mapType));
                continue;
            }

            KeyframeChannel property = new KeyframeChannel(key, null);

            property.fromData(mapType);

            /* Patch 1.1.1 changes to lighting property */
            if (key.endsWith("lighting") && property.getFactory() == KeyframeFactories.BOOLEAN)
            {
                KeyframeChannel newProperty = new KeyframeChannel(key, KeyframeFactories.FLOAT);

                for (Object keyframe : property.getKeyframes())
                {
                    Keyframe kf = (Keyframe) keyframe;
                    Boolean v = (Boolean) kf.getValue();

                    newProperty.insert(kf.getTick(), v ? 1F : 0F);
                }

                property = newProperty;
            }

            /* Convert transform to pose_transform for pose bone channels */
            if (property.getFactory() == KeyframeFactories.TRANSFORM && PerLimbService.isPoseBoneChannel(key))
            {
                KeyframeChannel newChannel = new KeyframeChannel(key, KeyframeFactories.POSE_TRANSFORM);

                for (Object o : property.getKeyframes())
                {
                    Keyframe kf = (Keyframe) o;
                    Object value = kf.getValue();
                    PoseTransform newValue = new PoseTransform();

                    if (value instanceof Transform)
                    {
                        newValue.copy((Transform) value);
                    }

                    Keyframe newKf = new Keyframe(kf.getId(), KeyframeFactories.POSE_TRANSFORM, kf.getTick(), newValue);

                    newKf.getInterpolation().copy(kf.getInterpolation());
                    newKf.curves.copy(kf.curves);
                    newKf.keys.copy(kf.keys);
                    newChannel.add(newKf);
                }

                newChannel.sort();
                property = newChannel;
            }

            if (property.getFactory() != null)
            {
                this.properties.put(key, property);
                this.add(property);
            }
        }
    }

    @Override
    protected boolean canPersist(BaseValue value)
    {
        if (value instanceof KeyframeChannel<?> channel)
        {
            return !channel.isEmpty();
        }

        return super.canPersist(value);
    }
}
