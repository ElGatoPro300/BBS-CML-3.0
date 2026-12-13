package mchorse.bbs_mod.film.capture;

/**
 * A sound that a captured entity made, ready to become a clip: who made it, when, what it was
 * and the seed that makes it play with the same variant every time.
 */
public record RecordedSound(int entityId, int tick, String soundId, String category, double x, double y, double z, float volume, float pitch, long seed)
{}
