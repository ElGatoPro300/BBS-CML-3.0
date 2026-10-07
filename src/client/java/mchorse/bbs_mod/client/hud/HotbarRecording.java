package mchorse.bbs_mod.client.hud;

import mchorse.bbs_mod.api.adapter.hud.HotbarReplayCapture;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.replays.ReplayKeyframes;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

/** Adds client-only mount input to the shared player snapshot without reading the inventory twice. */
public final class HotbarRecording
{
    private HotbarRecording()
    {}

    @SuppressWarnings("unchecked")
    public static void recordJump(ReplayKeyframes keyframes, int tick, float charge)
    {
        if (keyframes.get(HotbarReplayCapture.TRACK) instanceof KeyframeChannel<?> channel && !channel.isEmpty())
        {
            MapType state = DataToString.mapFromString((String) channel.interpolate(tick));
            state.putDouble("horse_jump", charge);
            ((KeyframeChannel<String>) channel).insert(tick, DataToString.toString(state, false));
        }
    }
}
