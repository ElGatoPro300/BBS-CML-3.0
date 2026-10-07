package mchorse.bbs_mod.api.adapter.replays;

import mchorse.bbs_mod.film.replays.ReplayKeyframes;
import mchorse.bbs_mod.forms.entities.IEntity;

/** Adapter context used for both recording and playback, including actor IEntity implementations. */
public record ReplayTrackContext(IEntity entity, int tick, ReplayKeyframes keyframes)
{}
