package mchorse.bbs_mod.film.capture;

/**
 * What one particle packet of the server said, with no game classes: the effect as the stored id and arguments, where, how far the
 * particles spread, how fast they go and how many. The packet carries no sender. Pure Java.
 *
 * @param particle the stored id of the particle, with its namespace
 * @param count    0 for one particle that goes at {@code speed} times the offsets; above 0, that many with a gaussian spread
 */
public record PacketParticleEvent(String particle, String arguments, double x, double y, double z,
    float offsetX, float offsetY, float offsetZ, float speed, int count)
{
    /** A spread that is even over a box of this many sigmas of half side has the variance of a gaussian of that sigma. */
    public static final float BOX_PER_SIGMA = (float) Math.sqrt(3D);

    /** The particles one packet makes: the one of a packet with no count, or its count. */
    public int particles()
    {
        return this.count <= 0 ? 1 : this.count;
    }
}
