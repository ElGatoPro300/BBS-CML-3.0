package mchorse.bbs_mod.modifiers.rope;

/**
 * The particles and sounds of a fishing line at a tick.
 *
 * @param seed        what the random of the particles starts from
 * @param wake        how the wake of the fish that comes goes
 * @param splashes    the loose splashes while nothing bites
 * @param waiting     the particles of those splashes
 * @param approaching the particles of the wake
 * @param bite        the particles of the bite
 * @param entry       the particles of the bobber going into the water
 * @param habitat     where the bubbles live and the wake and the splashes appear
 * @param pop         the particle left where a bubble dies by that rule, an empty id for none
 * @param sounds      the sounds of the line
 */
public record FishingParticles(FishPhase phase, int seed, Wake wake, Splashes splashes, Effect waiting, Effect approaching, Effect bite,
    Effect entry, Sounds sounds, FishingHabitat habitat, Particle pop)
{
    /** A particle of the game as it is stored: its id and what it takes, both as text. */
    public record Particle(String id, String arguments)
    {}

    /** The particles of one state: the one that makes it and the one that goes with it, an empty id for none. */
    public record Effect(Particle main, Particle secondary)
    {}

    /** The ids of the sounds of the line, an empty one is silent: casting it, going into the water, the bite and reeling it in. */
    public record Sounds(String cast, String entry, String bite, String reel)
    {}

    /**
     * @param randomDirection whether each approach comes from its own side, or all from {@code direction} (degrees)
     * @param distance        the blocks it starts away, 0 as the game does
     * @param wiggle          how much it turns in a tick, in degrees
     */
    public record Wake(boolean randomDirection, float direction, float distance, float wiggle)
    {}

    /**
     * @param chance the chance of one in a tick
     * @param near   the closest to the bobber they appear, in blocks, and {@code far} the farthest
     */
    public record Splashes(float chance, float near, float far)
    {}
}
