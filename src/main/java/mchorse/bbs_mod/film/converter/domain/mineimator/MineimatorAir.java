package mchorse.bbs_mod.film.converter.domain.mineimator;

import mchorse.bbs_mod.utils.MathUtils;

/** The colors of the sky, the clouds and the fog of a project at the frame its scene is at, as it mixes them with the night. */
public final class MineimatorAir
{
    private static final int BLACK = 0x000000;
    private static final int WHITE = 0xFFFFFF;
    /** What little blue the fog has at night. */
    private static final int NIGHT = 0x0000B2;
    /** The fog towards the sun, from when it starts to set to when it is halfway. */
    private static final int TWILIGHT = 0xB2353B;
    private static final int LOW_TWILIGHT = 0xC04E37;

    private final MineimatorScene scene;
    private final double night;

    public MineimatorAir(MineimatorScene scene)
    {
        double height = Math.max(0D, Math.cos(Math.toRadians(scene.getSky(MineimatorValue.BG_SKY_TIME))));
        double dark = MathUtils.clamp((1D - height - 0.85D) / 0.15D, 0D, 1D);

        this.scene = scene;
        this.night = smooth(dark);
    }

    private static double smooth(double value)
    {
        return value * value * (3D - 2D * value);
    }

    public int getSky()
    {
        return this.mix(MineimatorValue.BG_SKY_COLOR, MineimatorValue.BG_NIGHT_SKY_COLOR);
    }

    public int getClouds()
    {
        return this.mix(MineimatorValue.BG_SKY_CLOUDS_COLOR, MineimatorValue.BG_NIGHT_SKY_CLOUDS_COLOR);
    }

    public int getStars()
    {
        return this.get(MineimatorValue.BG_NIGHT_SKY_STARS_COLOR);
    }

    /**
     * Without fog on the sky, its horizon is as the rest of it.
     *
     * @param yaw where the camera looks at in the game, in degrees, as the fog is red towards a low sun; {@code null} without one
     */
    public int getFog(Double yaw)
    {
        if (this.scene.getSky(MineimatorValue.BG_FOG_SHOW) <= 0D || this.scene.getSky(MineimatorValue.BG_FOG_SKY) <= 0D)
        {
            return this.getSky();
        }

        if (this.scene.getSky(MineimatorValue.BG_FOG_CUSTOM_COLOR) > 0D)
        {
            return this.get(MineimatorValue.BG_FOG_COLOR);
        }

        int color = this.getSky();

        if (this.scene.getSky(MineimatorValue.BG_IMAGE_SHOW) > 0D)
        {
            return color;
        }

        color = MineimatorMath.mix(color, MineimatorMath.mix(color, BLACK, 0.95D), this.night);
        color = MineimatorMath.mix(color, WHITE, (1D - this.night) * 0.58D);

        color = MineimatorMath.mix(color, NIGHT, this.night * 0.05D);

        return yaw == null || this.scene.getSky(MineimatorValue.BG_TWILIGHT) <= 0D ? color : this.mixTwilight(color, yaw);
    }

    private int mixTwilight(int color, double yaw)
    {
        double time = Math.toRadians(this.scene.getSky(MineimatorValue.BG_SKY_TIME));
        double height = MathUtils.clamp((Math.cos(time) + 0.175D) / 0.5D, 0D, 1D);
        double low = smooth(1D - Math.abs(height * 2D - 1D));
        /* The sun rises in the south, sets in the north, where a camera has no turn, and goes with the sky */
        double sun = Math.sin(time) < 0D ? 180D : 0D;
        double away = Math.abs(MineimatorMath.wrap(yaw - sun - this.scene.getSky(MineimatorValue.BG_SKY_ROTATION)));

        return MineimatorMath.mix(color, MineimatorMath.mix(TWILIGHT, LOW_TWILIGHT, low), low * (1D - away / 180D));
    }

    private int mix(MineimatorValue day, MineimatorValue night)
    {
        return MineimatorMath.mix(this.get(day), this.get(night), this.night);
    }

    private int get(MineimatorValue value)
    {
        return (int) this.scene.getSky(value);
    }
}
