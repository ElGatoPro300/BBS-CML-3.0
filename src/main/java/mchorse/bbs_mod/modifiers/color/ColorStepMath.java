package mchorse.bbs_mod.modifiers.color;

/**
 * The arithmetic of the colour effects that the shader runs before lighting (tint, paint, grade), for one colour on the CPU: what a
 * form made of points of colour (a particle effect) needs, since it has no texture of its own to push through the shader. It is a
 * port of {@code bbsApplyEffects} and {@code bbsAdjustColor} ({@code bbs_color_mask.glsl}, {@code bbs_color_adjustments.glsl}); the two
 * must stay in step. Pure Java.
 */
public final class ColorStepMath
{
    private static final float LUMA_R = 0.2126F;
    private static final float LUMA_G = 0.7152F;
    private static final float LUMA_B = 0.0722F;

    private ColorStepMath()
    {}

    /**
     * Applies one effect to {@code rgb} (red, green, blue in 0 to 1).
     *
     * @param weight how much of the result replaces the colour: 1 for an effect no mask restricts, otherwise the weight of the masks
     * @return whether the effect is one of the kinds this class runs (a glow, a luminous paint and an alpha are not)
     */
    public static boolean apply(ColorPassPlan.Step step, float weight, float[] rgb)
    {
        float r = rgb[0];
        float g = rgb[1];
        float b = rgb[2];

        switch (step.kind())
        {
            case TINT:
                switch (step.mode())
                {
                    case ADD:
                        r += step.a() * step.d();
                        g += step.b() * step.d();
                        b += step.c() * step.d();

                        break;
                    case REPLACE:
                        r = mix(r, step.a(), step.d());
                        g = mix(g, step.b(), step.d());
                        b = mix(b, step.c(), step.d());

                        break;
                    default:
                        r *= mix(1F, step.a(), step.d());
                        g *= mix(1F, step.b(), step.d());
                        b *= mix(1F, step.c(), step.d());

                        break;
                }

                break;
            case PAINT:
                float strength = clamp(step.d(), -1F, 1F);

                if (strength >= 0F)
                {
                    r = mix(r, step.a(), strength);
                    g = mix(g, step.b(), strength);
                    b = mix(b, step.c(), strength);
                }
                else
                {
                    /* A negative strength darkens by the amount, toward the color (a white paint only darkens) */
                    r *= (1F + strength) * mix(1F, step.a(), -strength);
                    g *= (1F + strength) * mix(1F, step.b(), -strength);
                    b *= (1F + strength) * mix(1F, step.c(), -strength);
                }

                break;
            case GRADE:
                float[] graded = adjust(r, g, b, step.a(), step.b(), step.c() / 360F, step.d());

                r = graded[0];
                g = graded[1];
                b = graded[2];

                break;
            default:
                return false;
        }

        rgb[0] = mix(rgb[0], r, weight);
        rgb[1] = mix(rgb[1], g, weight);
        rgb[2] = mix(rgb[2], b, weight);

        return true;
    }

    /** {@code bbsAdjustColor}: hue shift in turns, saturation around the gray, contrast around 0.5, brightness, clamped. */
    public static float[] adjust(float r, float g, float b, float brightness, float contrast, float hueTurns, float saturation)
    {
        float[] shifted = shiftHue(r, g, b, hueTurns);
        float gray = shifted[0] * LUMA_R + shifted[1] * LUMA_G + shifted[2] * LUMA_B;

        for (int i = 0; i < 3; i++)
        {
            float value = mix(gray, shifted[i], saturation);

            shifted[i] = clamp((value - 0.5F) * contrast + 0.5F + brightness, 0F, 1F);
        }

        return shifted;
    }

    /** {@code bbsShiftHue}: rotates the hue by {@code turns} full turns, keeping the lowest channel and the chroma. */
    public static float[] shiftHue(float r, float g, float b, float turns)
    {
        float high = Math.max(r, Math.max(g, b));
        float low = Math.min(r, Math.min(g, b));
        float chroma = high - low;

        if (chroma <= 0.000001F || fract(turns) == 0F)
        {
            return new float[] {r, g, b};
        }

        float hue;

        if (high == r)
        {
            hue = (g - b) / chroma;
        }
        else if (high == g)
        {
            hue = (b - r) / chroma + 2F;
        }
        else
        {
            hue = (r - g) / chroma + 4F;
        }

        float base = hue / 6F + turns;

        return new float[]
        {
            low + chroma * channel(base),
            low + chroma * channel(base + 2F / 3F),
            low + chroma * channel(base + 1F / 3F)
        };
    }

    private static float channel(float x)
    {
        return clamp(Math.abs(fract(x) * 6F - 3F) - 1F, 0F, 1F);
    }

    private static float fract(float x)
    {
        return x - (float) Math.floor(x);
    }

    private static float mix(float a, float b, float t)
    {
        return a + (b - a) * t;
    }

    private static float clamp(float value, float min, float max)
    {
        return Math.max(min, Math.min(max, value));
    }
}
