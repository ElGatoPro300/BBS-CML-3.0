package mchorse.bbs_mod.camera.clips.hud;

import mchorse.bbs_mod.camera.clips.CameraClip;
import mchorse.bbs_mod.camera.clips.misc.IImageOverlayClip;
import mchorse.bbs_mod.camera.clips.misc.ImageOverlay;
import mchorse.bbs_mod.camera.clips.misc.ImageUniform;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.ClipContext;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.ArrayList;
import java.util.List;

/** HUD timeline model. Runtime adapters resolve replay snapshots and draw the evaluated state. */
public final class HotbarClip extends CameraClip implements IImageOverlayClip
{
    public final ValueString id = new ValueString("id", "");
    public final ValueInt source = new ValueInt("source", 0, 0, 1);
    public final ValueString replayId = new ValueString("replay", "");
    public final ValueBoolean overrideItems = new ValueBoolean("override_items", false);
    public final ValueBoolean overrideStats = new ValueBoolean("override_stats", false);
    public final ValueBoolean animateContent = new ValueBoolean("animate_content", false);
    public final ValueBoolean vanillaAnimations = new ValueBoolean("vanilla_animations", true);
    public final HotbarLayout layout = new HotbarLayout("layout");
    public final HotbarContent content = new HotbarContent("content");

    public record Frame(HotbarClip clip, float localTick, float filmTick, int order)
    {}

    public static List<Frame> frames(ClipContext context)
    {
        return context.clipData.get("hotbars", ArrayList::new);
    }

    public HotbarClip()
    {
        this.add(this.id);
        this.add(this.source);
        this.add(this.replayId);
        this.add(this.overrideItems);
        this.add(this.overrideStats);
        this.add(this.animateContent);
        this.add(this.vanillaAnimations);
        this.add(this.layout);
        this.add(this.content);
    }

    @Override
    protected void applyClip(ClipContext context, Position position)
    {
        float local = context.relativeTick + context.transition;
        this.layout.evaluate(local, this.envelope.factorEnabled(this.duration.get(), local));
        this.layout.overlay.renderOrder = context.count;
        if (this.layout.overlay.opacity > 0F)
        {
            frames(context).add(new Frame(this, local, context.ticks + context.transition, context.count));
        }
    }

    @Override
    protected Clip create()
    {
        return new HotbarClip();
    }

    @Override
    public ValueString getOverlayId()
    {
        return this.id;
    }

    @Override
    public ImageOverlay getOverlay()
    {
        return this.layout.overlay;
    }

    @Override
    public ValueBoolean getUniformSize()
    {
        return this.layout.uniformSize;
    }

    @Override
    public ValueBoolean getUseKeyframes()
    {
        return this.layout.useKeyframes;
    }

    @Override
    public ValueBoolean getUniformSeeded()
    {
        return this.layout.uniformSeeded;
    }

    @Override
    public ImageUniform getUniform()
    {
        return this.layout.uniform;
    }

    @Override
    public KeyframeChannel<Double> getChannelX()
    {
        return this.layout.x;
    }

    @Override
    public KeyframeChannel<Double> getChannelY()
    {
        return this.layout.y;
    }

    @Override
    public KeyframeChannel<Double> getChannelWidth()
    {
        return this.layout.width;
    }

    @Override
    public KeyframeChannel<Double> getChannelHeight()
    {
        return this.layout.height;
    }

    @Override
    public KeyframeChannel<Double> getChannelAnchorX()
    {
        return this.layout.anchorX;
    }

    @Override
    public KeyframeChannel<Double> getChannelAnchorY()
    {
        return this.layout.anchorY;
    }

    @Override
    public KeyframeChannel<Double> getChannelWindowX()
    {
        return this.layout.windowX;
    }

    @Override
    public KeyframeChannel<Double> getChannelWindowY()
    {
        return this.layout.windowY;
    }

    @Override
    public KeyframeChannel<Double> getChannelRotation()
    {
        return this.layout.rotation;
    }

    @Override
    public KeyframeChannel<Double> getChannelRotationX()
    {
        return this.layout.rotationX;
    }

    @Override
    public KeyframeChannel<Double> getChannelRotationY()
    {
        return this.layout.rotationY;
    }

    @Override
    public void ensureChannelsSeeded(float tick)
    {
        this.layout.seed();
    }

    @Override
    public void ensureUniformSeeded(float tick)
    {}
}
