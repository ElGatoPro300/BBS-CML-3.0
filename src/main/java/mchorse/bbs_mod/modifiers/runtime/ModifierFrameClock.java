package mchorse.bbs_mod.modifiers.runtime;

/**
 * Counts the frames the client renders, so what the modifiers collect for a form can be reused by every draw of that form in
 * the same frame and is collected again in the next one (an edit made between two frames is never missed). The client advances
 * it once at the start of each frame; a host that never advances it (the server, the plain-Java checks) only reuses within one
 * arming of the playback frame of a form.
 *
 * <p>A frame clock shared by the client, like {@code LiveModifierClock}: the only state it holds is the count.</p>
 */
public final class ModifierFrameClock
{
    private static final ModifierFrameClock CLOCK = new ModifierFrameClock();

    private long frame;

    /** @return the frame being rendered */
    public static long frame()
    {
        return CLOCK.frame;
    }

    /** Starts a new frame: what was collected in the previous one is collected again. */
    public static void advance()
    {
        CLOCK.frame += 1L;
    }

    private ModifierFrameClock()
    {}
}
