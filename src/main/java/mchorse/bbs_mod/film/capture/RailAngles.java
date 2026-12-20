package mchorse.bbs_mod.film.capture;

/**
 * The turn of a minecart on its rail, as the renderer of the game works it out each frame and not as the entity holds it: the entity
 * only follows what the server says, a few ticks late, while the cart that is drawn faces along the rail at its own place, so on a curve
 * it turns at once. Pure Java.
 */
public final class RailAngles
{
    /** The renderer's factor between the slope of the rail and the pitch of the cart. */
    private static final double PITCH_PER_SLOPE = 73D;

    private RailAngles()
    {}

    /**
     * @param snapped the place of the cart put on the rail, or {@code null} when it is not on one
     * @param ahead   the rail a little way along it; {@code null} gives the place of the cart
     * @param behind  the rail a little way back; {@code null} gives the place of the cart
     * @return the yaw and the pitch in degrees, or {@code null} when the cart is not on a rail or the two points are the same
     */
    public static float[] of(double[] snapped, double[] ahead, double[] behind)
    {
        if (snapped == null)
        {
            return null;
        }

        double[] from = ahead == null ? snapped : ahead;
        double[] to = behind == null ? snapped : behind;
        double x = to[0] - from[0];
        double y = to[1] - from[1];
        double z = to[2] - from[2];
        double length = Math.sqrt(x * x + y * y + z * z);

        if (length == 0D)
        {
            return null;
        }

        return new float[] {(float) (Math.atan2(z / length, x / length) * 180D / Math.PI), (float) (Math.atan(y / length) * PITCH_PER_SLOPE)};
    }

    /** @return the angle equal to {@code angle} that is nearest to {@code reference}, so a turn never goes the long way round */
    public static float unwrap(float angle, float reference)
    {
        float difference = (angle - reference) % 360F;

        if (difference >= 180F)
        {
            difference -= 360F;
        }
        else if (difference < -180F)
        {
            difference += 360F;
        }

        return reference + difference;
    }
}
