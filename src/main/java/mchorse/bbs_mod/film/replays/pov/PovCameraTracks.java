package mchorse.bbs_mod.film.replays.pov;

import mchorse.bbs_mod.settings.values.ui.ValueStringKeys;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.KeyframeSegment;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

/** Recorded inputs remain discrete; timers advance from their own key rather than wall time. */
public final class PovCameraTracks extends PovTrackGroup
{
    public final ValueStringKeys disabledTracks = new ValueStringKeys("disabled_tracks");
    public final KeyframeChannel<Integer> hurtTime = this.channel("hurt_time", KeyframeFactories.INTEGER);
    public final KeyframeChannel<Integer> maxHurtTime = this.channel("max_hurt_time", KeyframeFactories.INTEGER);
    public final KeyframeChannel<Float> damageYaw = this.channel("damage_yaw", KeyframeFactories.FLOAT);
    public final KeyframeChannel<Integer> deathTime = this.channel("death_time", KeyframeFactories.INTEGER);

    private static <T> Keyframe<T> preceding(KeyframeChannel<T> channel, float tick)
    {
        KeyframeSegment<T> segment = channel.findSegment(tick);
        if (segment == null)
        {
            return null;
        }

        Keyframe<T> key = segment.b.getTick() <= tick ? segment.b : segment.a;
        return key.getTick() > tick ? null : key;
    }

    private static <T> T held(KeyframeChannel<T> channel, float tick, T fallback)
    {
        Keyframe<T> key = preceding(channel, tick);
        return key == null ? fallback : key.getValue();
    }

    private static float timer(KeyframeChannel<Integer> channel, float tick, boolean descending)
    {
        Keyframe<Integer> key = preceding(channel, tick);

        if (key == null || key.getValue() <= 0)
        {
            return 0F;
        }

        return Math.max(0F, key.getValue() + (descending ? -1F : 1F) * (tick - key.getTick()));
    }

    public PovCameraTracks(String id)
    {
        super(id);
        this.add(this.disabledTracks);
    }

    public PovHurtSample sample(float tick)
    {
        return new PovHurtSample(timer(this.hurtTime, tick, true), held(this.maxHurtTime, tick, 10),
            held(this.damageYaw, tick, 0F), timer(this.deathTime, tick, false));
    }
}
