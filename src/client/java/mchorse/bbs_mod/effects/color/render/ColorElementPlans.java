package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.forms.renderers.outline.geometry.ShellOpacity;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryTable;
import mchorse.bbs_mod.modifiers.renderlayers.RenderLayerSet;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * What the colour modifiers do on each element of a model form, by render layer: the body (layer 0) and each group of shells of the
 * outline (Geometry), a group being the shells that belong to the same render layers. A draw that knows the element it draws asks
 * for the plan and the opacity of that element instead of the ones of the whole form.
 *
 * When every effect reaches the body and every group alike (the default, since all are in layer 0), {@link #isWhole()} is true, the
 * plans are the plan of the form and the shells have the opacity of the body: the draws keep the single pass they always had.
 */
public final class ColorElementPlans
{
    /** The effects that reach one group of shells, and the opacity the alphas that reach it give the form. */
    public record Group(RenderLayerSet membership, ColorPassPlan plan, float opacity)
    {}

    private final ColorPassPlan formPlan;
    private final ColorPassPlan body;
    private final float formOpacity;
    private final List<Group> groups;
    private final Map<String, Float> poseAlphas;
    private final boolean whole;

    private ColorElementPlans(ColorPassPlan formPlan, ColorPassPlan body, float formOpacity, List<Group> groups, Map<String, Float> poseAlphas, boolean whole)
    {
        this.formPlan = formPlan;
        this.body = body;
        this.formOpacity = formOpacity;
        this.groups = groups;
        this.poseAlphas = poseAlphas;
        this.whole = whole;
    }

    /**
     * @param formPlan    the plan of the colour modifiers that reach the form, before any render layer
     * @param bounds      the box the masks are measured against ({@code null} when the plan is empty)
     * @param shells      the shells of the outline (Geometry) that are drawn, or {@code null} when none is
     * @param formOpacity the opacity the form has before any Color Alpha modifier
     * @param bodyOpacity the opacity the body is drawn with (after the alphas that reach it)
     * @param poseAlphas  the opacity the pose gave each limb ({@code limb/<bone>}) before the limb alphas that reach the body were
     *                    written into it, or {@code null} when none was
     */
    public static ColorElementPlans of(ColorPassPlan formPlan, ColorBounds bounds, OutlineGeometryTable shells, float formOpacity, float bodyOpacity, Map<String, Float> poseAlphas)
    {
        ColorPassPlan body = formPlan.forElement(RenderLayerSet.BASE).visibleIn(bounds);
        boolean whole = formPlan.forElement(RenderLayerSet.BASE) == formPlan;
        List<Group> groups = new ArrayList<>();

        if (shells != null)
        {
            for (RenderLayerSet membership : shells.memberships())
            {
                ColorPassPlan view = formPlan.forElement(membership);

                whole &= view == formPlan;
                groups.add(new Group(membership, view.visibleIn(bounds), view.alphaOfForm(formOpacity)));
            }
        }

        if (!whole)
        {
            /* Equal plans and opacities need no pass of their own, even if they are not the plan of the form */
            boolean same = true;

            for (Group group : groups)
            {
                same &= group.plan().equals(body) && group.opacity() == bodyOpacity;
            }

            whole = same;
        }

        if (whole)
        {
            List<Group> equal = new ArrayList<>();

            for (Group group : groups)
            {
                equal.add(new Group(group.membership(), body, bodyOpacity));
            }

            return new ColorElementPlans(formPlan, body, formOpacity, equal, poseAlphas, true);
        }

        return new ColorElementPlans(formPlan, body, formOpacity, groups, poseAlphas, false);
    }

    /** @return the plan of the colour effects that reach the body, with the effects that cannot show left out */
    public ColorPassPlan body()
    {
        return this.body;
    }

    /** @return the groups of shells, in the order of the stack, each with its plan and opacity (empty without shells) */
    public List<Group> groups()
    {
        return this.groups;
    }

    /** @return whether the body and every group of shells have the same effects and opacity, so one pass draws all as it always did */
    public boolean isWhole()
    {
        return this.whole;
    }

    /** @return the opacity of the shells of a group, or the one of the body when there is no such group */
    public float opacityOf(RenderLayerSet membership, float bodyOpacity)
    {
        for (Group group : this.groups)
        {
            if (group.membership().equals(membership))
            {
                return group.opacity();
            }
        }

        return bodyOpacity;
    }

    /** @return the lowest opacity a shell has, which decides whether the shells are translucent */
    public float lowestShellOpacity(float bodyOpacity)
    {
        float lowest = this.groups.isEmpty() ? bodyOpacity : Float.MAX_VALUE;

        for (Group group : this.groups)
        {
            lowest = Math.min(lowest, group.opacity());
        }

        return lowest;
    }

    /**
     * @return the opacity every shell is drawn with, by the render layers it belongs to: the alphas that reach those layers give it its
     *         own form opacity and its own limb opacities, which are not the ones of the body
     */
    public ShellOpacity.Source shellOpacities()
    {
        return (membership, limb, poseAlpha) ->
        {
            ColorPassPlan view = this.formPlan.forElement(membership);
            float pose = this.poseAlphas != null && this.poseAlphas.containsKey(limb) ? this.poseAlphas.get(limb) : poseAlpha;

            return view.alphaOfForm(this.formOpacity) * (limb.isEmpty() ? 1F : view.alphaOfLimb(limb, pose));
        };
    }

    /** @return the plan of the body alone, for the code that has no shells to look at (the opacity of the body is applied to the draw colour) */
    public static ColorPassPlan bodyOf(ColorPassPlan formPlan)
    {
        return formPlan.forElement(RenderLayerSet.BASE);
    }
}
