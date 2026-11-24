package mchorse.bbs_mod.modifiers.glint;

/**
 * The time of the glint: the same arithmetic vanilla runs when it sets the texture matrix of the glint
 * ({@code RenderPhase#setupGlintTexturing}), with the clock and the speed and strength options as inputs, so a default
 * style scrolls exactly like an enchanted item. Pure functions. Zero-UI.
 */
public final class GlintClock
{
    /** The accessibility options of vanilla at their defaults. */
    public static final float DEFAULT_SPEED_OPTION = 0.5F;
    public static final float DEFAULT_STRENGTH_OPTION = 0.75F;

    /** Milliseconds in one game tick. */
    public static final long TICK_MS = 50L;

    /** The period of the scroll in each axis, in cycle units. */
    public static final long PERIOD_U = 110000L;
    public static final long PERIOD_V = 30000L;

    private GlintClock()
    {}

    /**
     * @param wallMs the wall clock ({@code Util.getMeasuringTimeMs()})
     * @return the time the glint shows, in milliseconds: the wall clock, or the tick of the modifier when the style is
     *         deterministic, plus the phase
     */
    public static long timeMs(GlintStyle style, long wallMs)
    {
        long base = style.deterministic() ? Math.round(style.tick() * TICK_MS) : wallMs;

        return base + Math.round(style.phase() * 1000F);
    }

    /**
     * @param follow whether the speed of the player's option is the base ({@code glint_follow_player_options})
     * @return the speed factor vanilla multiplies the clock by: the option times the parameter, or the vanilla default
     *         option times the parameter when not following the player
     */
    public static double speedFactor(boolean follow, double playerOption, float parameter)
    {
        return (follow ? playerOption : DEFAULT_SPEED_OPTION) * parameter;
    }

    /** @return the glint alpha for the draw: the strength option times the parameter (the vanilla default option when not following) */
    public static float strength(boolean follow, double playerOption, float parameter)
    {
        return (float) ((follow ? playerOption : DEFAULT_STRENGTH_OPTION) * parameter);
    }

    /** @return the cycle count vanilla derives from the clock and the speed factor ({@code (long)(ms * speed * 8)}) */
    public static long cycle(long timeMs, double speedFactor)
    {
        return (long) (timeMs * speedFactor * 8.0D);
    }

    /** @return the horizontal offset of the pattern (0 to 1; the texture matrix translates by minus this) */
    public static float offsetU(long cycle)
    {
        return (float) (cycle % PERIOD_U) / (float) PERIOD_U;
    }

    /** @return the vertical offset of the pattern (0 to 1) */
    public static float offsetV(long cycle)
    {
        return (float) (cycle % PERIOD_V) / (float) PERIOD_V;
    }

    /** @return the rotation of the pattern in radians (10 degrees is the vanilla 0.17453292) */
    public static float rotation(float angleDegrees)
    {
        return (float) Math.toRadians(angleDegrees);
    }
}
