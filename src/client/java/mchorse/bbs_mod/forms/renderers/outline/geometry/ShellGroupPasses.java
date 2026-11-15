package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.effects.color.render.ColorElementPlans;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.glint.GlintTable;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryTable;
import mchorse.bbs_mod.modifiers.renderlayers.RenderLayerSet;

import java.util.function.Consumer;

/**
 * Runs the draw of a family of shells of a form (the flat shells of an image, the recorded hulls, the cuboids of a mob, the outline of a
 * text) once for each group of shells that the render layers separate, with the effects and the opacity that reach that group. When every
 * effect reaches the body and every shell alike (the default) it runs once, with the plan and the glints it always had.
 */
public final class ShellGroupPasses
{
    /**
     * What a draw of a group of shells takes.
     *
     * @param plan    the colour effects that reach the group
     * @param opacity the opacity of the form after the alphas that reach the group
     * @param glint   the glints that reach the group, or {@code null}
     * @param membership the render layers the shells of the group belong to, or {@code null} when the draw is not told apart by group
     */
    public record Pass(ColorPassPlan plan, float opacity, GlintTable glint, RenderLayerSet membership)
    {}

    private ShellGroupPasses()
    {}

    /**
     * @return the opacity a form had before the Color Alpha modifiers, from the one its body is drawn with, for a draw that only has the second
     *         (a queued mob): exact when the alphas that reach the body multiply, and the opacity of the body when one of them sets it
     */
    public static float formOpacityOf(ColorPassPlan wholePlan, float bodyOpacity)
    {
        ColorPassPlan body = ColorElementPlans.bodyOf(wholePlan);
        float unit = body.alphaOfForm(1F);

        if (unit <= 0F || unit == 1F || Math.abs(body.alphaOfForm(0.5F) * 2F - unit) > 1.0E-4F)
        {
            return bodyOpacity;
        }

        return bodyOpacity / unit;
    }

    /** @return whether the body and every group of shells have the same colour effects, opacity and glints, so one draw does for all */
    public static boolean isWhole(ColorElementPlans elements, OutlineGeometryTable shells, GlintTable glint)
    {
        if (!elements.isWhole())
        {
            return false;
        }

        if (glint == null || shells == null)
        {
            return true;
        }

        boolean whole = glint.forElement(RenderLayerSet.BASE) == glint;

        for (RenderLayerSet membership : shells.memberships())
        {
            whole &= glint.forElement(membership) == glint;
        }

        return whole;
    }

    /**
     * The same, but always once for each group of shells (by the render layers they belong to), even when the effects are alike: a family whose shells go through the layers of the game
     * needs to say which group each draw is, so the contour of a Visual outline takes each one by the layers it reaches.
     */
    public static void eachByMembership(Form form, ColorPassPlan wholePlan, float formOpacity, float bodyOpacity, GlintTable glint, Consumer<Pass> draw)
    {
        OutlineGeometryTable shells = OutlineGeometryModifiers.wholeTableOf(form);

        if (shells == null || shells.isEmpty())
        {
            each(form, wholePlan, formOpacity, bodyOpacity, glint, draw);

            return;
        }

        for (ColorElementPlans.Group group : ColorElementPlans.of(wholePlan, null, shells, formOpacity, bodyOpacity, null).groups())
        {
            OutlineGeometryModifiers.onlyMembership(group.membership(), () ->
                draw.accept(new Pass(group.plan(), group.opacity(), glint == null ? null : glint.forElement(group.membership()), group.membership())));
        }
    }

    /**
     * @param wholePlan   the colour plan of the form, whatever render layers each effect reaches
     * @param formOpacity the opacity of the form before any Color Alpha modifier
     * @param bodyOpacity the opacity of the body (after the alphas that reach it)
     * @param glint       the glints of the form, whatever render layers each reaches, or {@code null}
     * @param draw        draws the family of shells with the pass it is given
     */
    public static void each(Form form, ColorPassPlan wholePlan, float formOpacity, float bodyOpacity, GlintTable glint, Consumer<Pass> draw)
    {
        OutlineGeometryTable shells = OutlineGeometryModifiers.wholeTableOf(form);
        ColorElementPlans elements = ColorElementPlans.of(wholePlan, null, shells, formOpacity, bodyOpacity, null);

        if (shells == null || shells.isEmpty() || isWhole(elements, shells, glint))
        {
            /* Nothing tells the groups apart: one draw, as it always was (the plan is the body's, which is the whole one then) */
            draw.accept(new Pass(elements.body(), bodyOpacity, glint, null));

            return;
        }

        for (ColorElementPlans.Group group : elements.groups())
        {
            OutlineGeometryModifiers.onlyMembership(group.membership(), () ->
                draw.accept(new Pass(group.plan(), group.opacity(), glint == null ? null : glint.forElement(group.membership()), group.membership())));
        }
    }
}
