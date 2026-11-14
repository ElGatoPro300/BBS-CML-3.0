package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryTable;
import mchorse.bbs_mod.modifiers.renderlayers.RenderLayerSet;

import java.util.List;

/**
 * What the colour modifiers do on each element of a model form, by render layer: the body (layer 0) and the shells of the outline
 * (Geometry). A draw that knows the element it draws asks for the plan of that element instead of the plan of the whole form.
 *
 * When every effect reaches the body and the shells alike (the default, since both are in layer 0), {@link #isWhole()} is true, the
 * plans are the plan of the form and the shells have the opacity of the body: the draws keep the single pass they always had.
 *
 * Shells that belong to different render layers can be reached by different effects; the shells are drawn with <b>one</b> plan, so when
 * their plans differ the plan of the first group of shells is the one every shell takes (a limit of the model draw, written in the
 * blueprint).
 */
public final class ColorElementPlans
{
    private final ColorPassPlan body;
    private final ColorPassPlan shell;
    private final float shellOpacity;
    private final boolean whole;

    private ColorElementPlans(ColorPassPlan body, ColorPassPlan shell, float shellOpacity, boolean whole)
    {
        this.body = body;
        this.shell = shell;
        this.shellOpacity = shellOpacity;
        this.whole = whole;
    }

    /**
     * @param formPlan    the plan of the colour modifiers that reach the form, before any render layer
     * @param bounds      the box the masks are measured against ({@code null} when the plan is empty)
     * @param shells      the shells of the outline (Geometry) that are drawn, or {@code null} when none is
     * @param formOpacity the opacity the form has before any Color Alpha modifier
     * @param bodyOpacity the opacity the body is drawn with (after the alphas that reach it)
     */
    public static ColorElementPlans of(ColorPassPlan formPlan, ColorBounds bounds, OutlineGeometryTable shells, float formOpacity, float bodyOpacity)
    {
        ColorPassPlan body = formPlan.forElement(RenderLayerSet.BASE);
        ColorPassPlan shell = body;
        boolean whole = body == formPlan;

        if (shells != null)
        {
            List<RenderLayerSet> groups = shells.memberships();

            for (RenderLayerSet group : groups)
            {
                whole &= formPlan.forElement(group) == formPlan;
            }

            if (!whole && !groups.isEmpty())
            {
                shell = formPlan.forElement(groups.get(0));
            }
        }

        if (whole)
        {
            return new ColorElementPlans(formPlan.visibleIn(bounds), formPlan.visibleIn(bounds), bodyOpacity, true);
        }

        /* Effects whose masks cannot reach the form cost nothing: decided per element, after the masks that do not reach it were dropped */
        ColorPassPlan visibleBody = body.visibleIn(bounds);
        ColorPassPlan visibleShell = shell.visibleIn(bounds);
        float opacity = shells == null ? bodyOpacity : shell.alphaOfForm(formOpacity);
        boolean same = visibleBody.equals(visibleShell) && opacity == bodyOpacity;

        return new ColorElementPlans(visibleBody, visibleShell, opacity, same);
    }

    /** @return the plan of the colour effects that reach the body, with the effects that cannot show left out */
    public ColorPassPlan body()
    {
        return this.body;
    }

    /** @return the plan the shells of the outline are drawn with */
    public ColorPassPlan shell()
    {
        return this.shell;
    }

    /** @return the opacity the shells are drawn with: the one of the form after the alphas that reach them */
    public float shellOpacity()
    {
        return this.shellOpacity;
    }

    /** @return whether the body and the shells have the same effects and opacity, so one pass draws both as it always did */
    public boolean isWhole()
    {
        return this.whole;
    }

    /** @return the plan of the body alone, for the code that has no shells to look at (the opacity of the body is applied to the draw colour) */
    public static ColorPassPlan bodyOf(ColorPassPlan formPlan)
    {
        return formPlan.forElement(RenderLayerSet.BASE);
    }
}
