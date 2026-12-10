package mchorse.bbs_mod.modifiers.rope;

/**
 * The particles and sounds of a fishing line at a tick.
 *
 * @param wake        how the wake of the fish that comes goes
 * @param splashes    the loose splashes while nothing bites
 * @param waiting     the particle of those splashes
 * @param approaching the particle of the wake
 * @param bite        the particle of the bite
 * @param biteSound   the id of the sound of the bite, empty for none
 */
public record FishingParticles(FishPhase phase, Wake wake, Splashes splashes, Particle waiting, Particle approaching, Particle bite,
    String biteSound)
{
    /** A particle of the game as it is stored: its id and what it takes, both as text. */
    public record Particle(String id, String arguments)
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
