package mchorse.bbs_mod.camera.clips.misc;

import mchorse.bbs_mod.camera.clips.CameraClip;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.modifiers.runtime.ModifierClipOverlay;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.core.ValueColor;
import mchorse.bbs_mod.settings.values.core.ValueLink;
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

import java.util.ArrayList;
import java.util.List;

public class ImageClip extends CameraClip implements IImageOverlayClip
{
    public static final double OPACITY_MIN = 0D;
    public static final double OPACITY_MAX = 1D;

    private static final Color DEFAULT_COLOR = Color.white();

    public final ValueString id = new ValueString("id", "");
    public final ValueLink texture = new ValueLink("texture", null);
    public final ValueVector4f crop = new ValueVector4f("crop", new Vector4f(0F, 0F, 0F, 0F));
    public final ValueInt blendMode = new ValueInt("blend_mode", 0);
    public final ValueBoolean uniformSize = new ValueBoolean("uniform_size", true);

    public final KeyframeChannel<Link> textureTrack = new KeyframeChannel<>("texture_track", KeyframeFactories.LINK);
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

    private final ImageOverlay overlay = new ImageOverlay();

    public static List<ImageOverlay> getImages(ClipContext context)
    {
        return context.clipData.get("images", ArrayList::new);
    }

    public ImageClip()
    {
        this.channels = new KeyframeChannel[]
        {
            this.textureTrack,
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
        this.add(this.texture);
        this.add(this.crop);
        this.add(this.blendMode);
        this.add(this.uniformSize);
        this.add(this.textureTrack);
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

    /** Active only during {@link #applyClip} for Clip-modifier overlays. */
    private transient ClipContext<?, ?> overlayContext;

    @Override
    protected void applyClip(ClipContext context, Position position)
    {
        this.overlayContext = context;

        try
        {
            this.applyClipOverlays(context, position);
        }
        finally
        {
            this.overlayContext = null;
        }
    }

    private void applyClipOverlays(ClipContext context, Position position)
    {
        List<ImageOverlay> images = getImages(context);
        float t = context.relativeTick + context.transition;
        float factor = this.envelope.factorEnabled(this.duration.get(), t);
        float alpha = (float) MathUtils.clamp(this.valueDouble(this.opacity, this.uniform.opacity, t, 1D), OPACITY_MIN, OPACITY_MAX) * factor;

        if (alpha <= 0F)
        {
            return;
        }

        Color calculatedColor = this.valueColor(this.color, this.uniform.color, t, DEFAULT_COLOR);
        Link resolvedTexture = this.getTextureAt(t);

        if (resolvedTexture == null)
        {
            return;
        }

        this.overlay.updateTexture(
            resolvedTexture,
            this.valueBoolean(this.linear, this.uniform.linear, t, false),
            this.valueBoolean(this.mipmap, this.uniform.mipmap, t, false),
            this.valueBoolean(this.resizeCrop, this.uniform.resizeCrop, t, false),
            this.crop.get(),
            calculatedColor,
            (float) this.valueDouble(this.offsetX, this.uniform.offsetX, t, 0D),
            (float) this.valueDouble(this.offsetY, this.uniform.offsetY, t, 0D),
            (float) this.valueDouble(this.rotationX, this.uniform.rotationX, t, 0D),
            (float) this.valueDouble(this.rotationY, this.uniform.rotationY, t, 0D),
            (float) this.valueDouble(this.rotation, this.uniform.rotation, t, 0D),
            this.blendMode.get()
        );

        this.overlay.updateLayout(
            (float) this.valueDouble(this.x, this.uniform.x, t, 0D),
            (float) this.valueDouble(this.y, this.uniform.y, t, 0D),
            (float) this.valueDouble(this.width, this.uniform.width, t, 75D),
            (float) this.valueDouble(this.height, this.uniform.height, t, 75D),
            (float) this.valueDouble(this.anchorX, this.uniform.anchorX, t, 0.5D),
            (float) this.valueDouble(this.anchorY, this.uniform.anchorY, t, 0.5D),
            (float) this.valueDouble(this.windowX, this.uniform.windowX, t, 0.5D),
            (float) this.valueDouble(this.windowY, this.uniform.windowY, t, 0.5D),
            alpha
        );

        this.overlay.renderOrder = context.count;
        images.add(this.overlay);
    }

    @Override
    public ValueString getOverlayId()
    {
        return this.id;
    }

    public ImageOverlay getOverlay()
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
        this.uniform.opacity.set(MathUtils.clamp(this.interp(this.opacity, tick, 1D), OPACITY_MIN, OPACITY_MAX));
        this.uniform.color.set(this.interpColor(this.color, tick, DEFAULT_COLOR).copy());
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
        this.seedDouble(this.opacity, MathUtils.clamp(this.uniform.opacity.get(), OPACITY_MIN, OPACITY_MAX));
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

    private Link getTextureAt(float t)
    {
        if (this.useKeyframes.get() && !this.textureTrack.isEmpty())
        {
            return this.textureTrack.interpolate(t);
        }

        return this.texture.get();
    }

    private double valueDouble(KeyframeChannel<Double> channel, ValueDouble uniform, float t, double fallback)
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

    private boolean valueBoolean(KeyframeChannel<Boolean> channel, ValueBoolean uniform, float t, boolean fallback)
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

    private Color valueColor(KeyframeChannel<Color> channel, ValueColor uniform, float t, Color fallback)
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

    /** Pure interpolate for uniform seeding — never bakes CLIP overlays into uniforms. */
    private double interp(KeyframeChannel<Double> channel, float t, double fallback)
    {
        if (channel.isEmpty())
        {
            return fallback;
        }

        return channel.interpolate(t);
    }

    private boolean interpBoolean(KeyframeChannel<Boolean> channel, float t, boolean fallback)
    {
        if (channel.isEmpty())
        {
            return fallback;
        }

        return channel.interpolate(t, fallback);
    }

    private Color interpColor(KeyframeChannel<Color> channel, float t, Color fallback)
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
        return new ImageClip();
    }
}
