package mchorse.bbs_mod.film.converter.domain.mineimator;

import mchorse.bbs_mod.utils.MathUtils;

/** The time of the sky of a project, which is the angle of its sun, as the time of the game. */
public final class MineimatorDaylight
{
    private static final double DAY = 24000D;
    private static final int PHASES = 8;
    /** How far under the horizon nothing is seen, as the height of the sun. */
    private static final double FADE = 0.15D;

    private MineimatorDaylight()
    {}

    /**
     * The game does not turn its sun evenly, so this looks for the time whose sun is at the same angle.
     *
     * @param degrees 0 at noon and 180 at midnight; each whole turn is another day
     */
    public static double toTicks(double degrees)
    {
        double turns = degrees / 360D;
        double day = Math.floor(turns);
        double low = 0D;
        double high = 1D;

        for (int i = 0; i < 40; i++)
        {
            double middle = (low + high) / 2D;

            if (getSun(middle) < turns - day)
            {
                low = middle;
            }
            else
            {
                high = middle;
            }
        }

        /* The day of the game starts a quarter before noon */
        return (day + low + 0.25D) * DAY;
    }

    /** Where the sun of the game is (0 to 1, from noon to noon) at a part of the day since noon. */
    private static double getSun(double time)
    {
        return (time * 2D + 0.5D - Math.cos(time * Math.PI) / 2D) / 3D;
    }

    /** How much of the sun is seen (0 to 1): under the horizon it fades. The moon is on the other side. */
    public static double getOpacity(double degrees)
    {
        return MathUtils.clamp(1D + Math.cos(Math.toRadians(degrees)) / FADE, 0D, 1D);
    }

    /** How many ticks later a time has a phase of the moon (0 is full). */
    public static double getMoonDelay(double ticks, int phase)
    {
        return Math.floorMod(phase - (int) Math.floor(ticks / DAY), PHASES) * DAY;
    }
}
