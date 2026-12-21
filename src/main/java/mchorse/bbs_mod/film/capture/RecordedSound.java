package mchorse.bbs_mod.film.capture;

/**
 * A sound that a captured entity made, ready to become a clip: who made it, when, what it was
 * and the seed that makes it play with the same variant every time.
 *
 * @param follow whether the sound goes where the entity goes while it sounds (the rolling of a minecart), and not only where it was at the start
 */
public record RecordedSound(int entityId, int tick, String soundId, String category, double x, double y, double z, float volume, float pitch, long seed, boolean follow)
{
    public RecordedSound(int entityId, int tick, String soundId, String category, double x, double y, double z, float volume, float pitch, long seed)
    {
        this(entityId, tick, soundId, category, x, y, z, volume, pitch, seed, false);
    }
}
