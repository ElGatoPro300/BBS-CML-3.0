package mchorse.bbs_mod.modifiers.glint;

import mchorse.bbs_mod.rendering.armor.SoftArmorPolicy;
import mchorse.bbs_mod.resources.Link;

/**
 * How one glint layer looks, resolved for a frame. The defaults are the enchantment glint of vanilla, so a style made
 * of them draws exactly what an enchanted item draws. The values are clamped to what the renderer accepts, so an out of
 * range or non-finite number from a keyframe or a rule cannot reach it. Zero-UI.
 *
 * @param intensity     multiplier of the glint strength
 * @param speed         multiplier of the scroll speed
 * @param scale         multiplier of the family scale of the pattern
 * @param angle         rotation of the pattern, in degrees
 * @param phase         offset of the glint clock, in seconds
 * @param color         tint, packed ARGB
 * @param deterministic whether the clock is the tick of the modifier instead of the wall clock
 * @param tick          the tick the modifier was evaluated at (only read when {@code deterministic})
 * @param darkness      how much the glint ignores the light of the form, 1 is not dimmed like vanilla
 * @param blend         the blend (only the own program honours anything but the vanilla one)
 * @param mapping       the space the glint texture is read in (only the own program honours the form one)
 * @param texture       the glint image, {@code null} for the one of vanilla
 */
public record GlintStyle(float intensity, float speed, float scale, float angle, float phase, int color, boolean deterministic, float tick, float darkness, GlintBlend blend, GlintMapping mapping, Link texture)
{
    public static final float DEFAULT_INTENSITY = 1F;
    public static final float MAX_INTENSITY = 10F;
    public static final float DEFAULT_SPEED = 1F;
    public static final float MAX_SPEED = 10F;
    public static final float DEFAULT_SCALE = 1F;
    public static final float MIN_SCALE = 0.01F;
    public static final float MAX_SCALE = 100F;
    public static final float DEFAULT_ANGLE = 10F;
    public static final float MAX_ANGLE = 360F;
    public static final float MAX_PHASE = 100000F;
    public static final float DEFAULT_DARKNESS = 1F;
    public static final int DEFAULT_COLOR = 0xFFFFFFFF;

    /** The look of a default glint; reads the form space unless the modifier says otherwise. */
    public static final GlintStyle DEFAULT = new GlintStyle(DEFAULT_INTENSITY, DEFAULT_SPEED, DEFAULT_SCALE, DEFAULT_ANGLE, 0F, DEFAULT_COLOR, false, 0F, DEFAULT_DARKNESS, GlintBlend.VANILLA, GlintMapping.FORM, null);

    /** A style with every number brought into its range (a non-finite one falls back to its default). */
    public static GlintStyle of(float intensity, float speed, float scale, float angle, float phase, int color, boolean deterministic, float tick, float darkness, GlintBlend blend, GlintMapping mapping, Link texture)
    {
        return new GlintStyle(
            finite(intensity, DEFAULT_INTENSITY, 0F, MAX_INTENSITY),
            finite(speed, DEFAULT_SPEED, -MAX_SPEED, MAX_SPEED),
            finite(scale, DEFAULT_SCALE, MIN_SCALE, MAX_SCALE),
            finite(angle, DEFAULT_ANGLE, -MAX_ANGLE, MAX_ANGLE),
            finite(phase, 0F, -MAX_PHASE, MAX_PHASE),
            color,
            deterministic,
            finite(tick, 0F, -MAX_PHASE * 20F, MAX_PHASE * 20F),
            finite(darkness, DEFAULT_DARKNESS, 0F, 1F),
            blend == null ? GlintBlend.VANILLA : blend,
            mapping == null ? GlintMapping.FORM : mapping,
            texture
        );
    }

    private static float finite(float value, float fallback, float min, float max)
    {
        return Float.isFinite(value) ? Math.max(min, Math.min(max, value)) : fallback;
    }

    /**
     * The same style for a form that is fading with an opacity (0 to 1): the glint is added light, so the fade scales the
     * intensity with the factor soft armor uses, and it is gone below the cut-off of that rule.
     */
    public GlintStyle faded(float opacity)
    {
        float factor = Float.isFinite(opacity) ? SoftArmorPolicy.glintFactor(Math.max(0F, Math.min(1F, opacity))) : 1F;

        if (factor == 1F)
        {
            return this;
        }

        return new GlintStyle(this.intensity * factor, this.speed, this.scale, this.angle, this.phase, this.color, this.deterministic, this.tick, this.darkness, this.blend, this.mapping, this.texture);
    }

    /** Whether it draws anything: some strength and a color that is not fully transparent. */
    public boolean isVisible()
    {
        return this.intensity > 0F && (this.color >>> 24) > 0;
    }
}
