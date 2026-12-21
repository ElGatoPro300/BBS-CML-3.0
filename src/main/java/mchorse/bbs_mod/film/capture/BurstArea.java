package mchorse.bbs_mod.film.capture;

/**
 * Where the particles of the bursts of an entity were seen, as the area a Particle effects modifier gives them off from. The places
 * of a few particles show less than the area they were drawn from (the range of {@code n} places taken at random from a box is
 * {@code (n - 1) / (n + 1)} of it), so the half extents are made larger by that. Pure Java.
 *
 * @param centerX where the area is centred, from the foot of the entity
 * @param halfX   how far the area goes from its centre
 */
public record BurstArea(float centerX, float centerY, float centerZ, float halfX, float halfY, float halfZ)
{
    /** The fewest particles that say something about the size: with less the area is the range seen. */
    private static final int ENOUGH = 3;

    public static BurstArea estimate(int particles, double minX, double minY, double minZ, double maxX, double maxY, double maxZ)
    {
        float grow = particles >= ENOUGH ? (particles + 1F) / (particles - 1F) : 1F;

        return new BurstArea(
            (float) ((minX + maxX) / 2D), (float) ((minY + maxY) / 2D), (float) ((minZ + maxZ) / 2D),
            (float) (maxX - minX) / 2F * grow, (float) (maxY - minY) / 2F * grow, (float) (maxZ - minZ) / 2F * grow);
    }
}
