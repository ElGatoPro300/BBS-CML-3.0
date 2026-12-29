package mchorse.bbs_mod.camera.clips.misc;

import mchorse.bbs_mod.camera.clips.CameraClip;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.camera.values.ValueChannels;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.modifiers.runtime.ModifierClipOverlay;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.ClipContext;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.IKeyframeFactory;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.HashMap;
import java.util.Map;

public class CurveClip extends CameraClip
{
    public static final String SHADER_CURVES_PREFIX = "curve.";
    public static final String SUN_PATH_ROTATION = "sun_path_rotation";

    public static final String CHROMA_SKY = "chroma_sky";
    public static final String CHROMA_SKY_ENABLED = "chroma_sky_enabled";
    public static final String CHROMA_SKY_TERRAIN = "chroma_sky_terrain";
    public static final String CHROMA_SKY_CLOUDS = "chroma_sky_clouds";
    public static final String CHROMA_SKY_BILLBOARD = "chroma_sky_billboard";
    public static final String CHROMA_SKY_COLOR = "chroma_sky_color";

    public static boolean isColorChannelId(String id)
    {
        return CHROMA_SKY_COLOR.equals(id);
    }

    /** The kind of keyframes of a curve. */
    public static IKeyframeFactory<?> getFactory(String id)
    {
        IKeyframeFactory<?> factory = SkyCurves.getFactory(id);

        return factory != null ? factory : isColorChannelId(id) ? KeyframeFactories.COLOR : KeyframeFactories.DOUBLE;
    }

    public final ValueChannels channels = new ValueChannels("channels");

    public static Map<String, Double> getValues(ClipContext context)
    {
        return context.clipData.get("curve_data", HashMap::new);
    }

    public static Map<String, Integer> getColorValues(ClipContext context)
    {
        return context.clipData.get("curve_color_data", HashMap::new);
    }

    public static Map<String, Link> getLinkValues(ClipContext context)
    {
        return context.clipData.get("curve_link_data", HashMap::new);
    }

    public CurveClip()
    {
        this.add(this.channels);
        this.channels.addChannel("sun_rotation");
        this.channels.addChannel(SUN_PATH_ROTATION);
        this.channels.addChannel("brightness");
    }

    @Override
    protected void applyClip(ClipContext context, Position position)
    {
        Map<String, Double> values = getValues(context);

        for (KeyframeChannel<Double> channel : this.channels.getChannels())
        {
            if (!channel.isEmpty())
            {
                values.put(
                    channel.getId(),
                    ModifierClipOverlay.sampleDouble(
                        context, this, channel, context.relativeTick + context.transition
                    )
                );
            }
        }

        for (KeyframeChannel<Boolean> channel : this.channels.getBooleanChannels())
        {
            if (!channel.isEmpty())
            {
                boolean flag = ModifierClipOverlay.sampleBoolean(
                    context,
                    this,
                    channel,
                    context.relativeTick + context.transition,
                    false
                );

                values.put(channel.getId(), flag ? 1D : 0D);
            }
        }

        Map<String, Integer> colorValues = getColorValues(context);

        for (KeyframeChannel<Color> channel : this.channels.getColorChannels())
        {
            if (!channel.isEmpty())
            {
                Color color = channel.interpolate(context.relativeTick + context.transition, null);

                if (color != null)
                {
                    colorValues.put(channel.getId(), color.getARGBColor());
                }
            }
        }

        Map<String, Link> linkValues = getLinkValues(context);

        for (KeyframeChannel<Link> channel : this.channels.getLinkChannels())
        {
            Link link = channel.isEmpty() ? null : channel.interpolate(context.relativeTick + context.transition, null);

            if (link != null)
            {
                linkValues.put(channel.getId(), link);
            }
        }
    }

    @Override
    protected Clip create()
    {
        return new CurveClip();
    }

    @Override
    public void fromData(BaseType data)
    {
        if (data.isMap())
        {
            MapType map = data.asMap();

            if (map.has("key") && map.has("channel"))
            {
                ValueString key = new ValueString("key", "sun_rotation");

                key.fromData(map.get("key"));

                KeyframeChannel<Double> channel = this.channels.addChannel(key.get());

                channel.fromData(map.get("channel"));
            }
        }

        super.fromData(data);
    }
}
