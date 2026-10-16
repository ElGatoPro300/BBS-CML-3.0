package mchorse.bbs_mod.camera.clips.hud;

import mchorse.bbs_mod.camera.clips.CameraClip;
import mchorse.bbs_mod.camera.clips.misc.IImageOverlayClip;
import mchorse.bbs_mod.camera.clips.misc.ImageOverlay;
import mchorse.bbs_mod.camera.clips.misc.ImageUniform;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.utils.clips.ClipContext;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

/** Common screen placement adapter contract for authored HUD clips. */
public abstract class HudOverlayClip extends CameraClip implements IImageOverlayClip
{
    public final ValueString id = new ValueString("id", "");

    /**
     * Last {@link #applyClip} context for deferred content sample (same film frame).
     */
    protected transient ClipContext<?, ?> overlayContext;

    public ClipContext<?, ?> getOverlayContext()
    {
        return this.overlayContext;
    }

    public abstract HudLayout getHudLayout();

    public abstract HudContent getHudContent();

    public abstract ValueBoolean getAnimateContent();

    public double layoutValue(KeyframeChannel<Double> channel, float tick)
    {
        return this.getHudLayout().value(channel, tick);
    }

    public double nativeWidth()
    {
        return this.getHudLayout().nativeWidth;
    }

    public double nativeHeight()
    {
        return this.getHudLayout().nativeHeight;
    }

    @Override
    public ValueString getOverlayId()
    {
        return this.id;
    }

    @Override
    public ImageOverlay getOverlay()
    {
        return this.getHudLayout().overlay;
    }

    @Override
    public ValueBoolean getUniformSize()
    {
        return this.getHudLayout().uniformSize;
    }

    @Override
    public ValueBoolean getUseKeyframes()
    {
        return this.getHudLayout().useKeyframes;
    }

    @Override
    public ValueBoolean getUniformSeeded()
    {
        return this.getHudLayout().uniformSeeded;
    }

    @Override
    public ImageUniform getUniform()
    {
        return this.getHudLayout().uniform;
    }

    @Override
    public KeyframeChannel<Double> getChannelX()
    {
        return this.getHudLayout().x;
    }

    @Override
    public KeyframeChannel<Double> getChannelY()
    {
        return this.getHudLayout().y;
    }

    @Override
    public KeyframeChannel<Double> getChannelWidth()
    {
        return this.getHudLayout().width;
    }

    @Override
    public KeyframeChannel<Double> getChannelHeight()
    {
        return this.getHudLayout().height;
    }

    @Override
    public KeyframeChannel<Double> getChannelAnchorX()
    {
        return this.getHudLayout().anchorX;
    }

    @Override
    public KeyframeChannel<Double> getChannelAnchorY()
    {
        return this.getHudLayout().anchorY;
    }

    @Override
    public KeyframeChannel<Double> getChannelWindowX()
    {
        return this.getHudLayout().windowX;
    }

    @Override
    public KeyframeChannel<Double> getChannelWindowY()
    {
        return this.getHudLayout().windowY;
    }

    @Override
    public KeyframeChannel<Double> getChannelRotation()
    {
        return this.getHudLayout().rotation;
    }

    @Override
    public KeyframeChannel<Double> getChannelRotationX()
    {
        return this.getHudLayout().rotationX;
    }

    @Override
    public KeyframeChannel<Double> getChannelRotationY()
    {
        return this.getHudLayout().rotationY;
    }

    @Override
    public void ensureChannelsSeeded(float tick)
    {
        this.getHudLayout().seed();
    }

    @Override
    public void ensureUniformSeeded(float tick)
    {}
}
