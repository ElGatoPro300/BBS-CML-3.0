package mchorse.bbs_mod.modifiers.rope;

import java.util.function.Function;

/**
 * The particles of a fishing line at a tick.
 *
 * @param ticksLeft   while a fish approaches, the ticks until the state changes, which is when it arrives;
 *                    {@code -1} when it does not change ahead
 * @param end         the tick of that change, the same all along one approach
 * @param approaching the particle of the wake of a fish that comes
 * @param bite        the particle of the bite
 */
public record FishingParticles(FishState state, int ticksLeft, int end, Particle approaching, Particle bite)
{
    /** A particle of the game as it is stored: its id and what it takes, both as text. */
    public record Particle(String id, String arguments)
    {}

    /** As far ahead as a change is looked for: the longest approach of the game. */
    public static final int LOOK_AHEAD = 80;

    /** @return the ticks from {@code tick} to the first one with another state, or {@code -1} within {@link #LOOK_AHEAD} */
    public static int ticksUntilChange(Function<Float, FishState> stateAt, float tick)
    {
        int now = (int) Math.floor(tick);
        FishState state = stateAt.apply((float) now);

        for (int i = 1; i <= LOOK_AHEAD; i++)
        {
            if (stateAt.apply((float) (now + i)) != state)
            {
                return i;
            }
        }

        return -1;
    }
}
