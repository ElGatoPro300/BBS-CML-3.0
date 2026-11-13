package mchorse.bbs_mod.film.replays.pov;

import mchorse.bbs_mod.settings.values.ui.ValueStringKeys;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

/** Recorded inputs remain discrete; timers advance from their own key rather than wall time. */
public final class PovCameraTracks extends PovTrackGroup
{
    public final ValueStringKeys disabledTracks = new ValueStringKeys("disabled_tracks");
    public final KeyframeChannel<Integer> hurtTime = this.channel("hurt_time", KeyframeFactories.INTEGER);
    public final KeyframeChannel<Integer> maxHurtTime = this.channel("max_hurt_time", KeyframeFactories.INTEGER);
    public final KeyframeChannel<Float> damageYaw = this.channel("damage_yaw", KeyframeFactories.FLOAT);
    public final KeyframeChannel<Integer> deathTime = this.channel("death_time", KeyframeFactories.INTEGER);

    public PovCameraTracks(String id)
    {
        super(id);
        this.add(this.disabledTracks);
    }

    public PovHurtSample sample(float tick)
    {
        return new PovHurtSample(PovTrackSampling.timer(this.hurtTime, tick, true), PovTrackSampling.held(this.maxHurtTime, tick, 10),
            PovTrackSampling.held(this.damageYaw, tick, 0F), PovTrackSampling.timer(this.deathTime, tick, false));
    }
}
