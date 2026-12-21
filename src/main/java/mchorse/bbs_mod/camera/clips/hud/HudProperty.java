package mchorse.bbs_mod.camera.clips.hud;

import mchorse.bbs_mod.modifiers.runtime.ModifierClipOverlay;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.ClipContext;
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
        return this.sample(tick, animated, null, null);
    }

    public T sample(float tick, boolean animated, Clip clip, ClipContext<?, ?> context)
    {
        float at = clip == null || context == null ? tick : ModifierClipOverlay.trackTick(context, clip, this.track.getId(), tick);

        return this.applyClipOverlay(sampleTrack(this.track, this.value.get(), at, animated, this.discrete), clip, context);
    }

    /**
     * The one rule for "one value for the whole clip" against "values along the clip": the base value, unless the clip is animated and the
     * track has keyframes, and then the track at that tick (the base where the track has nothing to say).
     */
    public static <T> T sampleTrack(KeyframeChannel<T> track, T base, float tick, boolean animated, boolean discrete)
    {
        if (!animated || track.isEmpty())
        {
            return base;
        }

        return discrete ? track.findSegment(tick).a.getValue() : track.interpolate(tick, base);
    }

    public void seed()
    {
        if (this.track.isEmpty())
        {
            this.track.insert(0F, this.track.getFactory().copy(this.value.get()));
        }
    }

    @SuppressWarnings("unchecked")
    private T applyClipOverlay(T base, Clip clip, ClipContext<?, ?> context)
    {
        if (clip == null || base == null)
        {
            return base;
        }

        String trackId = this.track.getId();

        if (base instanceof Double value)
        {
            return (T) Double.valueOf(
                ModifierClipOverlay.overlayDouble(context, clip, trackId, value)
            );
        }

        if (base instanceof Float value)
        {
            return (T) Float.valueOf(
                ModifierClipOverlay.overlayFloat(context, clip, trackId, value)
            );
        }

        if (base instanceof Integer value)
        {
            return (T) Integer.valueOf(
                ModifierClipOverlay.overlayInt(context, clip, trackId, value)
            );
        }

        if (base instanceof Long value)
        {
            return (T) Long.valueOf(Math.round(
                ModifierClipOverlay.overlayDouble(context, clip, trackId, value)
            ));
        }

        if (base instanceof Boolean value)
        {
            return (T) Boolean.valueOf(
                ModifierClipOverlay.overlayBoolean(context, clip, trackId, value)
            );
        }

        return base;
    }
}
