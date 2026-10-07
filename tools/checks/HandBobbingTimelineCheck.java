import mchorse.bbs_mod.film.replays.runtime.HandBobbingTimeline;
import mchorse.bbs_mod.film.replays.runtime.HandBobbingTimeline.Frame;
import mchorse.bbs_mod.film.replays.runtime.HandBobbingTimeline.Motion;

import java.util.function.IntFunction;

/** Seeking, loops and pauses must sample the same motion as uninterrupted playback. */
public final class HandBobbingTimelineCheck
{
    public static void main(String[] args)
    {
        HandBobbingTimeline timeline = new HandBobbingTimeline();
        IntFunction<Motion> walking = tick -> new Motion(tick * 0.2D, 0D, 0.2D, true, false);
        Frame end = timeline.sample(60, walking);
        HandBobbingTimeline sequential = new HandBobbingTimeline();

        for (int tick = 0; tick <= 60; tick++)
        {
            sequential.sample(tick, walking);
        }

        check(end.equals(sequential.sample(60, walking)), "direct seek agrees with sequential playback");
        check(end.equals(timeline.sample(60, tick -> { throw new AssertionError("paused source resampled"); })), "pause reuses its deterministic frame");
        check(timeline.sample(10, walking).equals(sequential.sample(10, walking)), "backward seek retains phase");
        check(timeline.sample(-1, walking).equals(Frame.ZERO), "loop start clamps preceding frame");
        check(end.stride() <= 0.1F && end.stride() > 0.099F, "running uses vanilla amplitude cap");
        Frame airborne = new HandBobbingTimeline().sample(60, tick -> new Motion(tick, 0D, 1D, false, false));
        check(airborne.stride() == 0F, "airborne movement has no walking amplitude");
        Frame stopped = timeline.sample(80, tick -> tick <= 60 ? walking.apply(tick) : new Motion(12D, 0D, 0D, true, false));
        check(stopped.stride() < end.stride() * 0.001F, "stopping settles the hands");
        check(stopped.distance() == end.distance(), "standing does not advance walk phase");
        Frame teleport = new HandBobbingTimeline().sample(1, tick -> new Motion(tick * 100D, 0D, 100D, true, true));
        check(teleport.equals(Frame.ZERO), "teleport does not generate a walking impulse");
        Frame invalid = new HandBobbingTimeline().sample(1, tick -> new Motion(Double.NaN, 0D, Double.NaN, true, false));
        check(invalid.equals(Frame.ZERO), "invalid motion remains finite");
        timeline.clear();
        check(timeline.sample(60, tick -> new Motion(0D, 0D, 0D, true, false)).equals(Frame.ZERO), "editing invalidates cached motion");
        check(HandBobbingTimeline.transform(Frame.ZERO, Frame.ZERO, Float.NaN).y() == 0F, "idle rendering is stable");

        System.out.println("PASS: 12 hand-bobbing timeline checks");
    }

    private static void check(boolean condition, String description)
    {
        if (!condition)
        {
            throw new AssertionError(description);
        }
    }
}
