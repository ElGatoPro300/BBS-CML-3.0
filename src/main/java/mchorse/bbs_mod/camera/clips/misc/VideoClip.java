package mchorse.bbs_mod.camera.clips.misc;

import mchorse.bbs_mod.modifiers.runtime.ModifierClipOverlay;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.core.ValueColor;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.misc.ValueVector4f;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueDouble;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.ClipContext;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import org.joml.Vector4f;

import java.util.function.Predicate;

public class VideoClip extends AudioClip implements IImageOverlayClip
{
    public static final Predicate<Clip> NO_VIDEO = (clip) -> !(clip instanceof VideoClip);

    public final ValueString id = new ValueString("id", "");
    public final ValueVector4f crop = new ValueVector4f("crop", new Vector4f(0F, 0F, 0F, 0F));
    public final ValueInt blendMode = new ValueInt("blend_mode", 0);
    public final ValueBoolean uniformSize = new ValueBoolean("uniform_size", true);
    public final ValueBoolean loop = new ValueBoolean("loop", false);
    public final ValueBoolean global = new ValueBoolean("global", false);
    public final ValueVector4f referenceBounds = new ValueVector4f("reference_bounds", new Vector4f(24F, 24F, 360F, 224F));
    public final ValueBoolean referenceCollapsed = new ValueBoolean("reference_collapsed", false);
    public final ValueBoolean referenceHidden = new ValueBoolean("reference_hidden", false);
    public final ValueBoolean referenceDocked = new ValueBoolean("reference_docked", false);

    public final KeyframeChannel<Link> videoTrack = new KeyframeChannel<>("video_track", KeyframeFactories.LINK);
    public final KeyframeChannel<Boolean> linear = new KeyframeChannel<>("linear", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Boolean> mipmap = new KeyframeChannel<>("mipmap", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Boolean> resizeCrop = new KeyframeChannel<>("resizeCrop", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Double> offsetX = new KeyframeChannel<>("offsetX", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> offsetY = new KeyframeChannel<>("offsetY", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> rotationX = new KeyframeChannel<>("rotationX", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> rotationY = new KeyframeChannel<>("rotationY", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> rotation = new KeyframeChannel<>("rotation", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> x = new KeyframeChannel<>("x", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> y = new KeyframeChannel<>("y", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> width = new KeyframeChannel<>("width", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> height = new KeyframeChannel<>("height", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> anchorX = new KeyframeChannel<>("anchorX", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> anchorY = new KeyframeChannel<>("anchorY", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> windowX = new KeyframeChannel<>("windowX", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> windowY = new KeyframeChannel<>("windowY", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> opacity = new KeyframeChannel<>("opacity", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Color> color = new KeyframeChannel<>("color", KeyframeFactories.COLOR);

    public final ValueBoolean useKeyframes = new ValueBoolean("use_keyframes", false);
    public final ValueBoolean uniformSeeded = new ValueBoolean("uniform_seeded", false);
    public final ImageUniform uniform = new ImageUniform("uniform");

    public final KeyframeChannel[] channels;

    protected final VideoOverlay overlay = new VideoOverlay();

    public static boolean isEditorReference(Clip clip)
    {
        return clip instanceof VideoClip video && video.global.get();
    }

    @Override
    public ValueString getOverlayId()
    {
        return this.id;
    }

    public VideoOverlay getOverlay()
    {
        return this.overlay;
    }

    @Override
    public ValueBoolean getUniformSize()
    {
        return this.uniformSize;
    }

    @Override
    public ValueBoolean getUseKeyframes()
    {
        return this.useKeyframes;
    }

    @Override
    public ValueBoolean getUniformSeeded()
    {
        return this.uniformSeeded;
    }

    @Override
    public ImageUniform getUniform()
    {
        return this.uniform;
    }

    @Override
    public KeyframeChannel<Double> getChannelX()
    {
        return this.x;
    }

    @Override
    public KeyframeChannel<Double> getChannelY()
    {
        return this.y;
    }

    @Override
    public KeyframeChannel<Double> getChannelWidth()
    {
        return this.width;
    }

    @Override
    public KeyframeChannel<Double> getChannelHeight()
    {
        return this.height;
    }

    @Override
    public KeyframeChannel<Double> getChannelAnchorX()
    {
        return this.anchorX;
    }

    @Override
    public KeyframeChannel<Double> getChannelAnchorY()
    {
        return this.anchorY;
    }

    @Override
    public KeyframeChannel<Double> getChannelWindowX()
    {
        return this.windowX;
    }

    @Override
    public KeyframeChannel<Double> getChannelWindowY()
    {
        return this.windowY;
    }

    @Override
    public KeyframeChannel<Double> getChannelRotation()
    {
        return this.rotation;
    }

    @Override
    public KeyframeChannel<Double> getChannelRotationX()
    {
        return this.rotationX;
    }

    @Override
    public KeyframeChannel<Double> getChannelRotationY()
    {
        return this.rotationY;
    }

    public VideoClip()
    {
        super();

        this.channels = new KeyframeChannel[]
        {
            this.videoTrack,
            this.linear,
            this.mipmap,
            this.resizeCrop,
            this.x,
            this.y,
            this.width,
            this.anchorX,
            this.anchorY,
            this.color,
            this.opacity,
            this.windowX,
            this.windowY,
            this.height,
            this.offsetX,
            this.offsetY,
            this.rotationX,
            this.rotationY,
            this.rotation
        };

        this.add(this.id);
        this.add(this.crop);
        this.add(this.blendMode);
        this.add(this.uniformSize);
        this.add(this.loop);
        this.add(this.global);
        this.add(this.referenceBounds);
        this.add(this.referenceCollapsed);
        this.add(this.referenceHidden);
        this.add(this.referenceDocked);
        this.add(this.videoTrack);
        this.add(this.linear);
        this.add(this.mipmap);
        this.add(this.resizeCrop);
        this.add(this.offsetX);
        this.add(this.offsetY);
        this.add(this.rotationX);
        this.add(this.rotationY);
        this.add(this.rotation);
        this.add(this.x);
        this.add(this.y);
        this.add(this.width);
        this.add(this.height);
        this.add(this.anchorX);
        this.add(this.anchorY);
        this.add(this.windowX);
        this.add(this.windowY);
        this.add(this.opacity);
        this.add(this.color);
        this.add(this.useKeyframes);
        this.add(this.uniformSeeded);
        this.add(this.uniform);

        this.useKeyframes.invisible();
        this.uniformSeeded.invisible();
        this.uniform.invisible();
    }

    public void ensureUniformSeeded(float tick)
    {
        if (this.uniformSeeded.get())
        {
            return;
        }

        this.uniform.linear.set(this.interpBoolean(this.linear, tick, false));
        this.uniform.mipmap.set(this.interpBoolean(this.mipmap, tick, false));
        this.uniform.resizeCrop.set(this.interpBoolean(this.resizeCrop, tick, false));
        this.uniform.offsetX.set(this.interp(this.offsetX, tick, 0D));
        this.uniform.offsetY.set(this.interp(this.offsetY, tick, 0D));
        this.uniform.rotationX.set(this.interp(this.rotationX, tick, 0D));
        this.uniform.rotationY.set(this.interp(this.rotationY, tick, 0D));
        this.uniform.rotation.set(this.interp(this.rotation, tick, 0D));
        this.uniform.x.set(this.interp(this.x, tick, 0D));
        this.uniform.y.set(this.interp(this.y, tick, 0D));
        this.uniform.width.set(this.interp(this.width, tick, 75D));
        this.uniform.height.set(this.interp(this.height, tick, 75D));
        this.uniform.anchorX.set(this.interp(this.anchorX, tick, 0.5D));
        this.uniform.anchorY.set(this.interp(this.anchorY, tick, 0.5D));
        this.uniform.windowX.set(this.interp(this.windowX, tick, 0.5D));
        this.uniform.windowY.set(this.interp(this.windowY, tick, 0.5D));
        this.uniform.opacity.set(MathUtils.clamp(this.interp(this.opacity, tick, 1D), ImageClip.OPACITY_MIN, ImageClip.OPACITY_MAX));
        this.uniform.color.set(this.interpColor(this.color, tick, Color.white()).copy());
        this.uniformSeeded.set(true);
    }

    public void ensureChannelsSeeded(float tick)
    {
        this.ensureUniformSeeded(tick);

        this.seedBoolean(this.linear, this.uniform.linear.get());
        this.seedBoolean(this.mipmap, this.uniform.mipmap.get());
        this.seedBoolean(this.resizeCrop, this.uniform.resizeCrop.get());
        this.seedDouble(this.offsetX, this.uniform.offsetX.get());
        this.seedDouble(this.offsetY, this.uniform.offsetY.get());
        this.seedDouble(this.rotationX, this.uniform.rotationX.get());
        this.seedDouble(this.rotationY, this.uniform.rotationY.get());
        this.seedDouble(this.rotation, this.uniform.rotation.get());
        this.seedDouble(this.x, this.uniform.x.get());
        this.seedDouble(this.y, this.uniform.y.get());
        this.seedDouble(this.width, this.uniform.width.get());
        this.seedDouble(this.height, this.uniform.height.get());
        this.seedDouble(this.anchorX, this.uniform.anchorX.get());
        this.seedDouble(this.anchorY, this.uniform.anchorY.get());
        this.seedDouble(this.windowX, this.uniform.windowX.get());
        this.seedDouble(this.windowY, this.uniform.windowY.get());
        this.seedDouble(this.opacity, MathUtils.clamp(this.uniform.opacity.get(), ImageClip.OPACITY_MIN, ImageClip.OPACITY_MAX));
        this.seedColor(this.color, this.uniform.color.get());
    }

    private void seedDouble(KeyframeChannel<Double> channel, double value)
    {
        if (channel.isEmpty())
        {
            channel.insert(0, value);
        }
    }

    private void seedBoolean(KeyframeChannel<Boolean> channel, boolean value)
    {
        if (channel.isEmpty())
        {
            channel.insert(0, value);
        }
    }

    private void seedColor(KeyframeChannel<Color> channel, Color value)
    {
        if (channel.isEmpty())
        {
            channel.insert(0, value.copy());
        }
    }

    public Link getVideoAt(float t)
    {
        if (this.useKeyframes.get() && !this.videoTrack.isEmpty())
        {
            return this.videoTrack.interpolate(t);
        }

        return this.audio.get();
    }

    public double valueDouble(KeyframeChannel<Double> channel, ValueDouble uniform, float t, double fallback)
    {
        double base;

        if (!this.useKeyframes.get())
        {
            base = uniform.get();
        }
        else if (channel.isEmpty())
        {
            base = this.uniformSeeded.get() ? uniform.get() : fallback;
        }
        else
        {
            base = channel.interpolate(ModifierClipOverlay.trackTick(this.overlayContext, this, channel.getId(), t));
        }

        /* Overlay on uniform or keyed base; out-of-range → 0 via ModifierClipOverlay. */
        return ModifierClipOverlay.overlayDouble(
            this.overlayContext, this, channel.getId(), base
        );
    }

    public boolean valueBoolean(KeyframeChannel<Boolean> channel, ValueBoolean uniform, float t, boolean fallback)
    {
        boolean base;

        if (!this.useKeyframes.get())
        {
            base = uniform.get();
        }
        else if (channel.isEmpty())
        {
            base = this.uniformSeeded.get() ? uniform.get() : fallback;
        }
        else
        {
            base = channel.interpolate(ModifierClipOverlay.trackTick(this.overlayContext, this, channel.getId(), t), fallback);
        }

        return ModifierClipOverlay.overlayBoolean(
            this.overlayContext, this, channel.getId(), base
        );
    }

    public Color valueColor(KeyframeChannel<Color> channel, ValueColor uniform, float t, Color fallback)
    {
        if (!this.useKeyframes.get())
        {
            return uniform.get();
        }

        if (channel.isEmpty())
        {
            return this.uniformSeeded.get() ? uniform.get() : fallback;
        }

        return this.interpColor(channel, t, fallback);
    }

    /** Active only while a client apply path sets it for Clip-modifier overlays. */
    protected transient ClipContext<?, ?> overlayContext;

    /** Pure interpolate for uniform seeding — never bakes CLIP overlays into uniforms. */
    public double interp(KeyframeChannel<Double> channel, float t, double fallback)
    {
        if (channel.isEmpty())
        {
            return fallback;
        }

        return channel.interpolate(t);
    }

    public boolean interpBoolean(KeyframeChannel<Boolean> channel, float t, boolean fallback)
    {
        if (channel.isEmpty())
        {
            return fallback;
        }

        return channel.interpolate(t, fallback);
    }

    public Color interpColor(KeyframeChannel<Color> channel, float t, Color fallback)
    {
        if (channel.isEmpty())
        {
            return fallback;
        }

        return channel.interpolate(t, fallback);
    }

    @Override
    protected Clip create()
    {
        return new VideoClip();
    }
}
