package mchorse.bbs_mod.camera.clips.hud;

import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.IKeyframeFactory;

/** A static HUD value with independently retained animation. */
public class HudProperty<T> extends ValueGroup
{
    public final BaseValueBasic<T> value;
    public final KeyframeChannel<T> track;
    private final boolean discrete;

    public HudProperty(String id, BaseValueBasic<T> value, IKeyframeFactory<T> factory, boolean discrete)
    {
        super(id);
        this.value = value;
        this.track = new KeyframeChannel<>(id, factory);
        this.discrete = discrete;
        this.add(value);
        this.add(this.track);
    }

    public T sample(float tick, boolean animated)
    {
        if (animated && !this.track.isEmpty())
        {
            return this.discrete ? this.track.findSegment(tick).a.getValue() : this.track.interpolate(tick, this.value.get());
        }
        return this.value.get();
    }

    public void seed()
    {
        if (this.track.isEmpty())
        {
            this.track.insert(0F, this.track.getFactory().copy(this.value.get()));
        }
    }
}
