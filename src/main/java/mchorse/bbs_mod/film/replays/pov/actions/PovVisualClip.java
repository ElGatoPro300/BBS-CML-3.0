package mchorse.bbs_mod.film.replays.pov.actions;

import mchorse.bbs_mod.camera.clips.hud.HudLayout;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.IKeyframeFactory;

/** Native visual clips use source-local channels, so moving, trimming and splitting preserve their content. */
public abstract class PovVisualClip extends Clip
{
    public final ValueBoolean recorded = new ValueBoolean("recorded", false);
    public final ValueInt sourceOffset = new ValueInt("source_offset", 0);
    public final HudLayout layout;

    protected PovVisualClip(int width, int height)
    {
        this.layout = new HudLayout("layout", width, height);
        this.layout.useKeyframes.set(true);
        this.add(this.recorded);
        this.add(this.sourceOffset);
        this.add(this.layout);
    }

    protected final <T> KeyframeChannel<T> channel(String id, IKeyframeFactory<T> factory)
    {
        KeyframeChannel<T> channel = new KeyframeChannel<>(id, factory);
        this.add(channel);
        return channel;
    }

    public float sourceTick(float replayTick)
    {
        return replayTick - this.tick.get() + this.sourceOffset.get();
    }

    public float opacity(float replayTick)
    {
        float local = replayTick - this.tick.get();
        return this.enabled.get() && local >= 0F && local < this.duration.get()
            ? this.envelope.factorEnabled(this.duration.get(), local) : 0F;
    }

    @Override
    public void shiftLeft(int tick, boolean direct)
    {
        int offset = this.sourceOffset.get() + tick - this.tick.get();
        if (direct)
        {
            this.sourceOffset.setDirect(offset);
        }
        else
        {
            this.sourceOffset.set(offset);
        }
    }

    @Override
    protected void breakDownClip(Clip original, int offset)
    {
        super.breakDownClip(original, offset);
        this.sourceOffset.set(((PovVisualClip) original).sourceOffset.get() + offset);
    }
}
