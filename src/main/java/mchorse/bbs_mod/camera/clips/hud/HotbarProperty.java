package mchorse.bbs_mod.camera.clips.hud;

import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.IKeyframeFactory;

/** A uniform value and its independently retained animation. */
public final class HotbarProperty<T> extends ValueGroup
{
    public final BaseValueBasic<T> value;
    public final KeyframeChannel<T> track;
    public final String category;
    public final double maximum;
    public final boolean integer;

    public HotbarProperty(String id, String category, BaseValueBasic<T> value, IKeyframeFactory<T> factory, double maximum, boolean integer)
    {
        super(id);
        this.category = category;
        this.maximum = maximum;
        this.integer = integer;
        this.value = value;
        this.track = new KeyframeChannel<>(id, factory);
        this.add(value);
        this.add(this.track);
    }

    public T sample(float tick, boolean animated)
    {
        if (animated && !this.track.isEmpty() && (this.getId().equals("selected_slot") || this.getId().equals("heart_type")))
        {
            return this.track.findSegment(tick).a.getValue();
        }
        return animated && !this.track.isEmpty() ? this.track.interpolate(tick, this.value.get()) : this.value.get();
    }

    public void seed()
    {
        if (this.track.isEmpty())
        {
            this.track.insert(0F, this.track.getFactory().copy(this.value.get()));
        }
    }
}
