package mchorse.bbs_mod.camera.clips.hud;

import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.ClipContext;

import java.util.ArrayList;
import java.util.List;

/** Authored boss bar overlay; rendering and vanilla assets belong to the client adapter. */
public final class BossBarClip extends HudOverlayClip
{
    public static final int WIDTH = 182;
    public static final int HEIGHT = 48;
    public final HudLayout layout = new HudLayout("layout", WIDTH, HEIGHT);
    public final BossBarContent content = new BossBarContent("content");
    public final ValueBoolean animateContent = new ValueBoolean("animate_content", false);

    public record Frame(BossBarClip clip, float tick, int order)
    {
        public BossBarContent.State state()
        {
            return this.clip.content.sample(
                this.tick,
                this.clip.animateContent.get(),
                this.clip,
                this.clip.getOverlayContext()
            );
        }
    }

    public BossBarClip()
    {
        this.layout.uniform.anchorY.set(0D);
        this.layout.uniform.windowY.set(0D);
        this.layout.uniform.y.set(12D);
        this.add(this.id);
        this.add(this.layout);
        this.add(this.content);
        this.add(this.animateContent);
    }

    public static List<Frame> frames(ClipContext context)
    {
        return context.clipData.get("boss_bars", ArrayList::new);
    }

    @Override
    protected void applyClip(ClipContext context, Position position)
    {
        this.overlayContext = context;
        float tick = context.relativeTick + context.transition;
        this.layout.evaluate(
            tick, this.envelope.factorEnabled(this.duration.get(), tick), this, context
        );
        this.layout.overlay.renderOrder = context.count;
        if (this.layout.overlay.opacity > 0F)
        {
            frames(context).add(new Frame(this, tick, context.count));
        }
    }

    @Override
    protected Clip create()
    {
        return new BossBarClip();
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
