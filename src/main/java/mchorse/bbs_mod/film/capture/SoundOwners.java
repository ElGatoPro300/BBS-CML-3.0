package mchorse.bbs_mod.film.capture;

/** Finds which captured entity made a sound that came with no entity: the closest one that is near enough. */
public final class SoundOwners
{
    /** How far, in blocks, a sound can be from an entity and still be its own (the client lags a little behind the server). */
    public static final double MAX_DISTANCE = 3D;

    /** An entity that could have made the sound, with where it is. */
    public record Candidate(int id, double x, double y, double z)
    {
        double distanceSq(double px, double py, double pz)
        {
            double dx = this.x - px;
            double dy = this.y - py;
            double dz = this.z - pz;

            return dx * dx + dy * dy + dz * dz;
        }
    }

    private SoundOwners()
    {}

    /**
     * The id of the closest candidate within {@link #MAX_DISTANCE}, or -1 when there is none. A
     * rival (the player who records, who is not captured but makes sounds too) that is closer
     * than every candidate takes the sound away.
     */
    public static int nearest(double x, double y, double z, Iterable<Candidate> candidates, Candidate rival)
    {
        double best = MAX_DISTANCE * MAX_DISTANCE;
        int found = -1;

        for (Candidate candidate : candidates)
        {
            double distance = candidate.distanceSq(x, y, z);

            if (distance <= best)
            {
                best = distance;
                found = candidate.id();
            }
        }

        if (found >= 0 && rival != null && rival.distanceSq(x, y, z) < best)
        {
            return -1;
        }

        return found;
    }
}
