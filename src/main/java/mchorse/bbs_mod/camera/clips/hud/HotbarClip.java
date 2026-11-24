package mchorse.bbs_mod.camera.clips.hud;

import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.ClipContext;

import java.util.ArrayList;
import java.util.List;

/** HUD timeline model. Runtime adapters resolve replay snapshots and draw the evaluated state. */
public final class HotbarClip extends HudOverlayClip
{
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
        this.overlayContext = context;
        float local = context.relativeTick + context.transition;
        this.layout.evaluate(
            local, this.envelope.factorEnabled(this.duration.get(), local), this, context
        );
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
    public HudLayout getHudLayout()
    {
        return this.layout;
    }
    @Override
    public HudContent getHudContent()
    {
        return this.content;
    }

    @Override
    public ValueBoolean getAnimateContent()
    {
        return this.animateContent;
    }
}
