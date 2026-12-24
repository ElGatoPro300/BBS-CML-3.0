package mchorse.bbs_mod.modifiers.outline;

import mchorse.bbs_mod.modifiers.outlinepercube.OutlinePerCube;

/**
 * How one outline looks: the color (with alpha), the thickness in pixels and the animated rainbow. The values are
 * clamped to what the renderer accepts, so an out of range or non-finite number from a keyframe or a rule cannot
 * reach it. Zero-UI.
 *
 * @param color        packed ARGB
 * @param rainbowSpeed speed of the rainbow, only used when {@code rainbow} is on
 * @param rainbowScale how stretched the rainbow is over the form
 * @param tick         the clock of the modifier, in ticks, that moves the rainbow when it runs on the frame clock; 0 otherwise
 * @param deterministic whether the rainbow runs on the clock of the frame (the tick of the modifier: it stops when the timeline does and
 *                     an export is the same every time) instead of the wall clock; true when there is no rainbow
 * @param gradient     the custom gradient when the outline is in the gradient mode ({@link OutlineScreenGradient#NONE} otherwise, so a plain style
 *                     does not depend on it); it takes the place of the plain color and of the rainbow
 * @param perCube      how much the lines between the cubes of the form are seen: from only around the form to around every cube (see {@link OutlinePerCube})
 */
public record OutlineStyle(int color, float thickness, boolean rainbow, float rainbowSpeed, float rainbowScale, float tick, boolean deterministic, OutlineScreenGradient gradient, float perCube)
{
    public static final int DEFAULT_COLOR = 0xFFFFFFFF;
    public static final float DEFAULT_THICKNESS = 2F;
    public static final float MAX_THICKNESS = 16F;
    public static final float DEFAULT_SPEED = 1F;
    public static final float MAX_SPEED = 10F;
    public static final float DEFAULT_SCALE = 1F;
    public static final float MIN_SCALE = 0.1F;
    public static final float MAX_SCALE = 10F;

    /** The style the old form properties defaulted to. */
    public static final OutlineStyle DEFAULT = new OutlineStyle(DEFAULT_COLOR, DEFAULT_THICKNESS, false, DEFAULT_SPEED, DEFAULT_SCALE, 0F, true, OutlineScreenGradient.NONE, OutlinePerCube.AROUND_FORM);

    /** The same at tick 0, for a style without a rainbow. */
    public static OutlineStyle of(int color, float thickness, boolean rainbow, float rainbowSpeed, float rainbowScale)
    {
        return of(color, thickness, rainbow, rainbowSpeed, rainbowScale, 0F);
    }

    /**
     * A style with every number brought into its range (a non-finite one falls back to its default). The tick only counts when the
     * style has a rainbow: without one it is 0, so two styles that look the same are equal whatever the time.
     */
    public static OutlineStyle of(int color, float thickness, boolean rainbow, float rainbowSpeed, float rainbowScale, float tick)
    {
        return of(color, thickness, rainbow, rainbowSpeed, rainbowScale, tick, true);
    }

    /** The same with the clock chosen: the frame (the tick) or the wall clock. */
    public static OutlineStyle of(int color, float thickness, boolean rainbow, float rainbowSpeed, float rainbowScale, float tick, boolean deterministic)
    {
        return of(color, thickness, rainbow, rainbowSpeed, rainbowScale, tick, deterministic, OutlineScreenGradient.NONE);
    }

    /**
     * The same with a custom gradient. An active gradient takes the place of the rainbow: the style then has none (and no clock), so two
     * styles with the same gradient are equal whatever the rainbow of the modifier says.
     */
    public static OutlineStyle of(int color, float thickness, boolean rainbow, float rainbowSpeed, float rainbowScale, float tick, boolean deterministic, OutlineScreenGradient gradient)
    {
        OutlineScreenGradient shown = gradient == null || !gradient.active() ? OutlineScreenGradient.NONE : gradient;

        if (shown.active())
        {
            return new OutlineStyle(color, finite(thickness, DEFAULT_THICKNESS, 0F, MAX_THICKNESS), false, DEFAULT_SPEED, DEFAULT_SCALE, 0F, true, shown, OutlinePerCube.AROUND_FORM);
        }

        return new OutlineStyle(
            color,
            finite(thickness, DEFAULT_THICKNESS, 0F, MAX_THICKNESS),
            rainbow,
            finite(rainbowSpeed, DEFAULT_SPEED, 0F, MAX_SPEED),
            finite(rainbowScale, DEFAULT_SCALE, MIN_SCALE, MAX_SCALE),
            rainbow && deterministic && Float.isFinite(tick) ? tick : 0F,
            !rainbow || deterministic,
            OutlineScreenGradient.NONE,
            OutlinePerCube.AROUND_FORM
        );
    }

    private static float finite(float value, float fallback, float min, float max)
    {
        return Float.isFinite(value) ? Math.max(min, Math.min(max, value)) : fallback;
    }

    /** The same style with its alpha multiplied by an opacity (0 to 1): the outline of a copy that is fading. */
    public OutlineStyle withOpacity(float opacity)
    {
        float factor = Float.isFinite(opacity) ? Math.max(0F, Math.min(1F, opacity)) : 1F;
        int alpha = Math.round((this.color >>> 24) * factor);

        return new OutlineStyle(alpha << 24 | this.color & 0xFFFFFF, this.thickness, this.rainbow, this.rainbowSpeed, this.rainbowScale, this.tick, this.deterministic, this.gradient.withOpacity(opacity), this.perCube);
    }

    /** The same style with the lines between the cubes of the form seen this much (see {@link #perCube}). */
    public OutlineStyle withPerCube(float perCube)
    {
        float value = OutlinePerCube.snap(perCube);

        return value == this.perCube ? this : new OutlineStyle(this.color, this.thickness, this.rainbow, this.rainbowSpeed, this.rainbowScale, this.tick, this.deterministic, this.gradient, value);
    }

    /** Whether it draws anything: not fully transparent and not zero pixels thick. */
    public boolean isVisible()
    {
        return (this.gradient.active() ? this.gradient.colors().isVisible() : (this.color >>> 24) > 0) && this.thickness > 0F;
    }
}
