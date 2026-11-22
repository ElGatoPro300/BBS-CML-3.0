package mchorse.bbs_mod.film.replays;

import mchorse.bbs_mod.api.FormPropertyAliases;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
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
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenBridge;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenContext;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenMode;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import mchorse.bbs_mod.utils.pose.Transform;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class FormProperties extends ValueGroup
{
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

    public void applyProperties(Form form, float tick, float blend)
    {
        this.applyProperties(form, tick, blend, true);
    }

    public void applyProperties(Form form, float tick, float blend, boolean resetUntargetedPoseLayers)
    {
        this.applyProperties(form, tick, blend, resetUntargetedPoseLayers, null);
    }

    public void applyProperties(Form form, float tick, float blend, boolean resetUntargetedPoseLayers, KeyframeChannel<?> omitted)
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
                this.applyProperty(tick, form, value, clampedBlend);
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
            this.applyProperty(tick, form, value, clampedBlend);
        }
    }

    public void applyPreviewProperty(Form form, KeyframeChannel channel, float tick)
    {
        this.applyProperty(tick, form, channel, 1F);
    }

    private void applyProperty(float tick, Form form, KeyframeChannel value, float blend)
    {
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

        KeyframeSegment segment = value.find(tick);

        boolean colorTrack = isColorTrack(value.getId());

        if (segment != null)
        {
            /* Always sync true and false from the colour keyframe, so toggling it off does not leave the runtime on. */
            if (colorTrack)
            {
                applyColorMetadata(form, segment);
            }

            Object interpolated;

            if (TextureTweenMode.isTextureChannel(value.getId()))
            {
                Form targetForm = FormUtils.getForm(property);
                ModelForm modelForm = targetForm instanceof ModelForm mf ? mf : null;

                try (TextureTweenContext ignored = TextureTweenBridge.context(modelForm))
                {
                    interpolated = this.interpolateValue(value, property.get(), segment, blend);
                }
            }
            else
            {
                interpolated = this.interpolateValue(value, property.get(), segment, blend);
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

    /** The colour track of a form or of one of its body parts (the carrier of the no shading flag). */
    private static boolean isColorTrack(String id)
    {
        return "color".equals(id) || id.endsWith("/color");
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

        for (KeyframeChannel value : this.properties.values())
        {
            BaseValueBasic property = FormUtils.getProperty(form, value.getId());

            if (property == null)
            {
                return;
            }

            property.setRuntimeValue(null);
        }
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
