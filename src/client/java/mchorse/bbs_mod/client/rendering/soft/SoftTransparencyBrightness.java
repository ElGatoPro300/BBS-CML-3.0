package mchorse.bbs_mod.client.rendering.soft;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.rendering.soft.SoftOpacityPolicy;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * With a shader pack a translucent form comes out darker than its colours. The setting of the brightness of the transparency lights it
 * back: an additive pass of the form in its own colours (a glow with no halo) is added to the effects of the form, as strong as the
 * setting says times how transparent the form is (the pass also weighs as much as the form is opaque, as it is added with its alpha).
 * It is only for a soft form drawn into the world with a shader pack: an opaque form (or a setting of 0) gets nothing, and neither do
 * the previews of the editor, which have no pack to compensate.
 *
 * <p>A form drawn in pieces (below the nearly opaque alpha) would add the pass on every surface that overlaps, which the form in one
 * entry does not, so its pieces leave it out ({@link #without}) and one entry draws it after the depth of the form is stamped
 * ({@link #only}), where it only reaches the nearest surface.</p>
 */
public final class SoftTransparencyBrightness
{
    /** How fast the amount grows with the transparency near an opaque form (the peak of the setting is what it reaches at the end). */
    private static final float GAIN = 1.5F;

    /** The opacity under which the boost of the low opacities starts, and what it adds at the end. */
    private static final float KNEE = 0.3F;
    private static final float LOW_BOOST = 1.5F;

    private static int suppressed;
    private static int glowSuppressed;
    private static boolean only;
    /* A body that draws forms for another form (a model held in the hand) runs with this on, also when it runs later from the queue */
    private static boolean carriedNested;
    private static boolean onlyGlow;

    private SoftTransparencyBrightness()
    {}

    /**
     * @return whether a form of this opacity gets the brightness: there is a setting, a pack, and the form is soft. Only the form that is on its
     *         own gets it: one drawn inside another (a body part, a model it holds) is already lit through the form it belongs to, so it would
     *         get it twice
     */
    public static boolean applies(float alpha)
    {
        return strength() > 0F && SoftOpacityPolicy.isSoft(alpha) && VanillaFormColorPass.usesPack() && !BBSRendering.isIrisShadowPass() && !isNested();
    }

    /** @return whether the form that is drawn is inside another form */
    public static boolean isNested()
    {
        return carriedNested || FormUtilsClient.renderDepth() > 1;
    }

    /** Wraps a draw that runs later (from the soft queue) so it is nested, or not, as the draw that asked for it. */
    public static Runnable keeping(Runnable draw)
    {
        return carrying(isNested(), draw);
    }

    /**
     * Wraps what draws the forms of a holder (a held model): the forms it draws are nested, also when it runs later from the queue, outside the
     * draw of the holder.
     */
    public static <T> Consumer<T> nesting(Consumer<T> body)
    {
        boolean inside = FormUtilsClient.renderDepth() > 0;

        return (value) -> carrying(inside || isNested(), () -> body.accept(value)).run();
    }

    private static Runnable carrying(boolean nested, Runnable draw)
    {
        return () ->
        {
            boolean before = carriedNested;

            carriedNested = nested;

            try
            {
                draw.run();
            }
            finally
            {
                carriedNested = before;
            }
        };
    }

    /**
     * @param alpha the opacity the form is drawn with
     * @return the plan with the brightness added, or the plan itself when there is nothing to add
     */
    public static ColorPassPlan plan(ColorPassPlan plan, float alpha)
    {
        if (suppressed > 0 && !only)
        {
            return glowSuppressed > 0 ? plan.withoutGlow() : plan;
        }

        if (!applies(alpha))
        {
            return plan;
        }

        /*
         * Zero when the form is opaque and growing as it gets more transparent, so there is no step where it turns soft: a slope of GAIN
         * near an opaque form that speeds up (a square term) until it reaches the peak of the setting for a form with no opacity left.
         */
        float transparency = 1F - alpha;
        float peak = Math.max(GAIN, peak());
        float amount = GAIN * transparency + (peak - GAIN) * transparency * transparency;

        /*
         * The pass adds as much as the form is opaque, so under a low opacity it adds less and less while the form keeps getting darker than
         * its colours: from the knee down a boost is added on top that grows to LOW_BOOST for a form with no opacity left.
         */
        if (alpha < KNEE)
        {
            float t = (KNEE - alpha) / KNEE;

            amount += LOW_BOOST * t * t;
        }

        amount *= strength();
        List<ColorPassPlan.Step> steps = new ArrayList<>(plan.steps());

        /*
         * A glow with no halo (radius 0): the form drawn again in its own colours, added over what is there. Up to 1 the amount goes in the
         * colour and the intensity stays at 1: a shader pack drops the fragments under a low alpha (its alpha test), so an amount in the
         * alpha made the brightness appear all of a sudden once it passed that alpha. Above 1 a colour cannot go, so it is the intensity.
         */
        float colour = Math.min(1F, amount);
        float intensity = Math.max(1F, amount);

        steps.add(new ColorPassPlan.Step(ColorPassPlan.Kind.GLOW, colour, colour, colour, intensity, 0F, ColorPassPlan.TintMode.MULTIPLY, List.of()));

        return new ColorPassPlan(steps);
    }

    /** Runs a draw of the pieces of a form, which leaves the brightness out: one entry after them adds it. */
    public static void without(Runnable draw)
    {
        without(false, draw);
    }

    /**
     * @param glows whether the glows of the color modifiers also wait for that entry: the pieces leave depth alone, so a glow drawn by each
     *              piece would add on its back faces too, and the entry after the depth stamp reaches the nearest surface only
     */
    public static void without(boolean glows, Runnable draw)
    {
        suppressed += 1;
        glowSuppressed += glows ? 1 : 0;

        try
        {
            draw.run();
        }
        finally
        {
            suppressed -= 1;
            glowSuppressed -= glows ? 1 : 0;
        }
    }

    /** Runs the draw that adds only the brightness: it draws no surface of its own. */
    public static void only(Runnable draw)
    {
        only(false, draw);
    }

    /** @param glows whether it also draws the glows the pieces left out */
    public static void only(boolean glows, Runnable draw)
    {
        boolean previous = only;
        boolean previousGlow = onlyGlow;

        only = true;
        onlyGlow = glows;

        try
        {
            draw.run();
        }
        finally
        {
            only = previous;
            onlyGlow = previousGlow;
        }
    }

    /** @return whether the draw that adds only the brightness also draws the glows of the color modifiers */
    public static boolean isOnlyGlow()
    {
        return only && onlyGlow;
    }

    /** @return whether the draw in course is the one that adds only the brightness */
    public static boolean isOnly()
    {
        return only;
    }

    private static float peak()
    {
        return BBSSettings.softTransparencyBrightnessPeak == null ? 2.5F : BBSSettings.softTransparencyBrightnessPeak.get() / 100F;
    }

    private static float strength()
    {
        return BBSSettings.softTransparencyBrightness == null ? 0F : BBSSettings.softTransparencyBrightness.get() / 100F;
    }
}
