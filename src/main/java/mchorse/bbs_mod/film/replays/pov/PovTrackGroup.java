package mchorse.bbs_mod.film.replays.pov;

import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.IKeyframeFactory;

/** Registers a POV channel at creation so persistence and timeline traversal share ownership. */
public abstract class PovTrackGroup extends ValueGroup
{
    protected PovTrackGroup(String id)
    {
        super(id);
    }

    protected final <T> KeyframeChannel<T> channel(String id, IKeyframeFactory<T> factory)
    {
        KeyframeChannel<T> channel = new KeyframeChannel<>(id, factory);

        this.add(channel);

        return channel;
    }
}
