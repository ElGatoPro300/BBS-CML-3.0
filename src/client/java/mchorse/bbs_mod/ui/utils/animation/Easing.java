package mchorse.bbs_mod.ui.utils.animation;

/**
 * Standard easing functions for UI animations and transitions.
 */
@FunctionalInterface
public interface Easing
{
    public static final Easing LINEAR = (t) -> t;

    /**
     * Smooth Hermite S-curve (3t^2 - 2t^3).
     * Ideal for drawers, accordions, and sliding panels.
     */
    public static final Easing HERMITE = (t) -> t * t * (3F - 2F * t);

    /**
     * Ease-in cubic (t^3).
     */
    public static final Easing EASE_IN_CUBIC = (t) -> t * t * t;

    /**
     * Ease-out cubic (1 - (1-t)^3).
     * Ideal for buttons, toggles, and popups.
     */
    public static final Easing EASE_OUT_CUBIC = (t) -> 1F - (1F - t) * (1F - t) * (1F - t);

    /**
     * Ease-in-out cubic.
     */
    public static final Easing EASE_IN_OUT_CUBIC = (t) -> t < 0.5F
        ? 4F * t * t * t
        : 1F - (float) Math.pow(-2F * t + 2F, 3) / 2F;

    /**
     * Ease-in quad (t^2).
     */
    public static final Easing EASE_IN_QUAD = (t) -> t * t;

    /**
     * Ease-out quad (1 - (1-t)^2).
     */
    public static final Easing EASE_OUT_QUAD = (t) -> 1F - (1F - t) * (1F - t);

    /**
     * Ease-in-out quad.
     */
    public static final Easing EASE_IN_OUT_QUAD = (t) -> t < 0.5F
        ? 2F * t * t
        : 1F - (float) Math.pow(-2F * t + 2F, 2) / 2F;

    /**
     * Calculate eased progress for a linear value between 0.0 and 1.0.
     *
     * @param t Linear progress (0.0 to 1.0).
     * @return Eased progress.
     */
    public float ease(float t);
}
