package mchorse.bbs_mod.camera.clips.hud;

import mchorse.bbs_mod.camera.clips.misc.ImageOverlay;
import mchorse.bbs_mod.camera.clips.misc.ImageUniform;
import mchorse.bbs_mod.camera.clips.misc.ScreenCanvas;
import mchorse.bbs_mod.modifiers.runtime.ModifierClipOverlay;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueDouble;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.ClipContext;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.List;

/** Shares the screen placement contract with images while keeping HUD evaluation separate. */
public class HudLayout extends ValueGroup
{
    public final int nativeWidth;
    public final int nativeHeight;
    public final ImageUniform uniform = new ImageUniform("uniform");
    public final ValueBoolean useKeyframes = new ValueBoolean("use_keyframes", false);
    public final ValueBoolean uniformSeeded = new ValueBoolean("uniform_seeded", true);
    public final ValueBoolean uniformSize = new ValueBoolean("uniform_size", true);
    public final ImageOverlay overlay = new ImageOverlay();
    public final KeyframeChannel<Double> x = new KeyframeChannel<>("x", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> y = new KeyframeChannel<>("y", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> width = new KeyframeChannel<>("width", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> height = new KeyframeChannel<>("height", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> anchorX = new KeyframeChannel<>("anchorX", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> anchorY = new KeyframeChannel<>("anchorY", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> windowX = new KeyframeChannel<>("windowX", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> windowY = new KeyframeChannel<>("windowY", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> rotation = new KeyframeChannel<>("rotation", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> rotationX = new KeyframeChannel<>("rotationX", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> rotationY = new KeyframeChannel<>("rotationY", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> opacity = new KeyframeChannel<>("opacity", KeyframeFactories.DOUBLE);

    public HudLayout(String id, int width, int height)
    {
        super(id);
        this.nativeWidth = width;
        this.nativeHeight = height;
        this.overlay.color.set(1F, 1F, 1F, 1F);
        this.overlay.flipTextureY = true;
        this.uniform.width.set(ScreenCanvas.widthPercent(width));
        this.uniform.height.set(ScreenCanvas.heightPercent(height));
        this.uniform.anchorY.set(1D);
        this.uniform.windowY.set(1D);
        this.uniform.y.set(-2D);
        this.add(this.uniform);
        this.add(this.useKeyframes);
        this.add(this.uniformSeeded);
        this.add(this.uniformSize);
        for (KeyframeChannel<Double> channel : this.channels())
        {
            this.add(channel);
        }
    }

    public List<KeyframeChannel<Double>> channels()
    {
        return List.of(this.x, this.y, this.width, this.height, this.anchorX, this.anchorY, this.windowX, this.windowY, this.rotation, this.rotationX, this.rotationY, this.opacity);
    }

    public double value(KeyframeChannel<Double> channel, float tick)
    {
        return this.value(channel, tick, null, null);
    }

    public double value(
        KeyframeChannel<Double> channel,
        float tick,
        Clip clip,
        ClipContext<?, ?> context
    )
    {
        ValueDouble value = (ValueDouble) this.uniform.get(channel.getId());
        double base = this.useKeyframes.get() && !channel.isEmpty()
            ? channel.interpolate(clip == null || context == null ? tick : ModifierClipOverlay.trackTick(context, clip, channel.getId(), tick), value.get())
            : value.get();

        return ModifierClipOverlay.overlayDouble(context, clip, channel.getId(), base);
    }

    public void seed()
    {
        for (KeyframeChannel<Double> channel : this.channels())
        {
            if (channel.isEmpty())
            {
                channel.insert(0F, ((ValueDouble) this.uniform.get(channel.getId())).get());
            }
        }
    }

    public void evaluate(float tick, float envelope)
    {
        this.evaluate(tick, envelope, null, null);
    }

    public void evaluate(float tick, float envelope, Clip clip, ClipContext<?, ?> context)
    {
        this.overlay.updateLayout(
            (float) this.value(this.x, tick, clip, context),
            (float) this.value(this.y, tick, clip, context),
            (float) this.value(this.width, tick, clip, context),
            (float) this.value(this.height, tick, clip, context),
            (float) this.value(this.anchorX, tick, clip, context),
            (float) this.value(this.anchorY, tick, clip, context),
            (float) this.value(this.windowX, tick, clip, context),
            (float) this.value(this.windowY, tick, clip, context),
            (float) Math.max(0D, Math.min(1D, this.value(this.opacity, tick, clip, context))) * envelope
        );
        this.overlay.rotation = (float) this.value(this.rotation, tick, clip, context);
        this.overlay.rotationX = (float) this.value(this.rotationX, tick, clip, context);
        this.overlay.rotationY = (float) this.value(this.rotationY, tick, clip, context);
    }
}
