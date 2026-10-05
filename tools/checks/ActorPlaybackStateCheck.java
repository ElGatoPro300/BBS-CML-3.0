import mchorse.bbs_mod.film.replays.runtime.ActorPlaybackState;

/** Run with only ActorPlaybackState on the classpath; no game classes are required. */
public final class ActorPlaybackStateCheck
{
    public static void main(String[] args)
    {
        ActorPlaybackState state = new ActorPlaybackState();

        check(!state.sample(10, 10), "first sample resets history");
        check(state.sample(11, 11), "adjacent samples interpolate");
        check(!state.sample(11, 11), "repeated/paused sample resets history");
        check(state.sample(12, 12), "resume continues without delayed smoothing");
        check(!state.sample(30, 30), "forward seek snaps");
        check(!state.sample(5, 5), "backward seek snaps");
        check(!state.sample(6, 0), "loop boundary snaps");
        check(state.sample(7, 1), "loop resumes continuous sampling");
        check(!state.applyEvents(-1), "countdown never executes world events");
        check(state.applyEvents(7), "first playback executes events");
        check(!state.applyEvents(7), "repeated frame does not duplicate events");
        state.sample(2, 2);
        check(!state.applyEvents(7), "seeking does not erase executed boundaries");
        check(state.applyEvents(20), "unplayed target remains eligible after a seek");
        check(state.applyEvents(27), "next loop has a new global event boundary");
        check(new ActorPlaybackState().applyEvents(7), "restart creates a fresh session");

        System.out.println("PASS: 15 actor playback clock and event checks");
    }

    private static void check(boolean condition, String description)
    {
        if (!condition)
        {
            throw new AssertionError(description);
        }
    }
}
