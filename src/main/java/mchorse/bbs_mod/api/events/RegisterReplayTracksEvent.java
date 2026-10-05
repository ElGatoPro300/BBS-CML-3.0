package mchorse.bbs_mod.api.events;

import mchorse.bbs_mod.api.adapter.replays.ReplayTrackContext;
import mchorse.bbs_mod.api.adapter.replays.ReplayTrackRegistry;
import mchorse.bbs_mod.api.replays.ReplayTrack;

import java.util.function.BiConsumer;
import java.util.function.Function;

/** Common-side startup event. Null callbacks allow tracks edited only in the timeline. */
public record RegisterReplayTracksEvent(ReplayTrackRegistry registry)
{
    public <T> void register(ReplayTrack<T> track, Function<ReplayTrackContext, T> capture,
        BiConsumer<ReplayTrackContext, T> apply)
    {
        this.registry.register(track, capture, apply);
    }
}
