package mchorse.bbs_mod.modifiers.outlinegeometry;

import mchorse.bbs_mod.modifiers.renderlayers.RenderLayerSet;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/**
 * What the Outline (Geometry) modifiers of a form say for one frame: which limbs get a shell and with which styles. The
 * contributions are kept in stack order and, unlike the table of the Visual outline, none of them replaces another: the
 * layers of a limb are all the contributions that reach it, in the order of the stack, and they nest. The first one sits
 * next to the form and each following one wraps the previous (see {@link OutlineGeometryLayer#inflate()}), so changing the
 * order of the modifiers changes the nesting. A modifier with Form scope reaches every limb. A style that draws nothing
 * contributes nothing, and neither does its width to the nesting. Reusable: {@link #clear} empties it without allocating
 * a new one. Zero-UI.
 */
public final class OutlineGeometryTable
{
    private final List<Contribution> contributions = new ArrayList<>();

    /**
     * Adds the contribution of one modifier.
     *
     * @param limbs the limb targets it reaches (canonical limb target ids); ignored when {@code form}
     * @param form  whether it has Form scope
     */
    public void contribute(OutlineGeometryStyle style, Collection<String> limbs, boolean form)
    {
        this.contribute(style, limbs, form, RenderLayerSet.BASE);
    }

    /** @param membership the render layers the shell of this modifier belongs to (its included layers) */
    public void contribute(OutlineGeometryStyle style, Collection<String> limbs, boolean form, RenderLayerSet membership)
    {
        if (style == null || !style.isVisible())
        {
            return;
        }

        Set<String> reached = form || limbs == null ? Collections.emptySet() : new LinkedHashSet<>(limbs);

        if (!form && reached.isEmpty())
        {
            return;
        }

        this.contributions.add(new Contribution(style, reached, form, membership, false));
    }

    /** @return the distinct sets of render layers the shells belong to, in the order of the stack */
    public List<RenderLayerSet> memberships()
    {
        List<RenderLayerSet> sets = new ArrayList<>();

        for (Contribution contribution : this.contributions)
        {
            if (!contribution.hidden && !sets.contains(contribution.membership))
            {
                sets.add(contribution.membership);
            }
        }

        return sets;
    }

    /**
     * @return a filter that accepts the style of the shells that belong to exactly this set of render layers. It compares the style by
     *         identity (two shells can have equal styles), so it only works with the layers of this table; it does not move the shells
     *         (the distance of each one counts the shells that are not drawn too)
     */
    public Predicate<OutlineGeometryStyle> stylesOf(RenderLayerSet membership)
    {
        Set<OutlineGeometryStyle> styles = Collections.newSetFromMap(new IdentityHashMap<>());

        for (Contribution contribution : this.contributions)
        {
            if (contribution.membership.equals(membership))
            {
                styles.add(contribution.style);
            }
        }

        return styles::contains;
    }

    /** @return whether some layer is luminous */
    public boolean hasLuminous()
    {
        return this.hasStyle(OutlineGeometryStyle::luminous);
    }

    /** @return whether the style of some shell that is drawn passes the filter */
    public boolean hasStyle(Predicate<OutlineGeometryStyle> filter)
    {
        for (Contribution contribution : this.contributions)
        {
            if (!contribution.hidden && filter.test(contribution.style))
            {
                return true;
            }
        }

        return false;
    }

    /**
     * @return a table with the same layers, each with a glow added to its own (see {@link OutlineGeometryStyle#withExtraGlow}): the glow of a
     *         color modifier on the form, which the outline then makes with its own glow
     */
    public OutlineGeometryTable withExtraGlow(float intensity, float radius, int tint)
    {
        return this.withExtraGlow(intensity, radius, tint, null);
    }

    /** @param only the render layers whose shells get the glow, or {@code null} for all; the others are kept as they are */
    public OutlineGeometryTable withExtraGlow(float intensity, float radius, int tint, RenderLayerSet only)
    {
        OutlineGeometryTable table = new OutlineGeometryTable();

        for (Contribution contribution : this.contributions)
        {
            boolean glows = only == null || only.equals(contribution.membership);

            table.contributions.add(new Contribution(glows ? contribution.style.withExtraGlow(intensity, radius, tint) : contribution.style, contribution.limbs, contribution.form, contribution.membership, contribution.hidden));
        }

        return table;
    }

    /** @return whether no shell is drawn (a shell hidden by {@link #onlyMembership} is not) */
    public boolean isEmpty()
    {
        for (Contribution contribution : this.contributions)
        {
            if (!contribution.hidden)
            {
                return false;
            }
        }

        return true;
    }

    /**
     * @return a table where only the shells that belong to exactly this set of render layers are drawn: the others are hidden but still
     *         count in the distance of the shells that wrap them, so the shells that stay are where they are in the whole table
     */
    public OutlineGeometryTable onlyMembership(RenderLayerSet membership)
    {
        return this.only((contribution) -> contribution.membership.equals(membership));
    }

    /** @return the same for the shells whose style the filter accepts, or {@code null} when it leaves none to draw */
    public OutlineGeometryTable onlyStyles(Predicate<OutlineGeometryStyle> filter)
    {
        OutlineGeometryTable table = this.only((contribution) -> filter.test(contribution.style));

        return table.isEmpty() ? null : table;
    }

    /** @return a table whose outlines all go around the form only (this one when they already do), for a draw that cannot show the ones of the cubes */
    public OutlineGeometryTable aroundForm()
    {
        if (!this.hasStyle((style) -> style.perCube() > OutlineGeometryStyle.AROUND_FORM))
        {
            return this;
        }

        OutlineGeometryTable table = new OutlineGeometryTable();

        for (Contribution contribution : this.contributions)
        {
            table.contributions.add(new Contribution(contribution.style.withPerCube(OutlineGeometryStyle.AROUND_FORM), contribution.limbs, contribution.form, contribution.membership, contribution.hidden));
        }

        return table;
    }

    private OutlineGeometryTable only(Predicate<Contribution> shown)
    {
        OutlineGeometryTable table = new OutlineGeometryTable();

        for (Contribution contribution : this.contributions)
        {
            table.contributions.add(new Contribution(contribution.style, contribution.limbs, contribution.form, contribution.membership,
                contribution.hidden || !shown.test(contribution)));
        }

        return table;
    }

    public void clear()
    {
        this.contributions.clear();
    }

    /** @return whether some modifier has Form scope */
    public boolean hasForm()
    {
        for (Contribution contribution : this.contributions)
        {
            if (!contribution.hidden && contribution.form)
            {
                return true;
            }
        }

        return false;
    }

    /** @return the limbs that some modifier with Limb scope names, in the order they were first added */
    public Set<String> limbs()
    {
        Set<String> limbs = new LinkedHashSet<>();

        for (Contribution contribution : this.contributions)
        {
            if (!contribution.hidden)
            {
                limbs.addAll(contribution.limbs);
            }
        }

        return limbs;
    }

    /**
     * @param limb a limb target id
     * @return the layers of a limb in stack order, innermost first, each with its accumulated inflate: the contributions
     *         with Form scope and the ones that name the limb. Empty when none reaches it.
     */
    public List<OutlineGeometryLayer> layersOf(String limb)
    {
        List<OutlineGeometryLayer> layers = new ArrayList<>();
        float inflate = 0F;

        for (Contribution contribution : this.contributions)
        {
            if (contribution.form || contribution.limbs.contains(limb))
            {
                inflate += contribution.style.width();

                if (!contribution.hidden)
                {
                    layers.add(new OutlineGeometryLayer(contribution.style, inflate, contribution.membership));
                }
            }
        }

        return layers;
    }

    /** @return the layers of the parts of the form that no modifier names, that is, only the ones with Form scope */
    public List<OutlineGeometryLayer> formLayers()
    {
        List<OutlineGeometryLayer> layers = new ArrayList<>();
        float inflate = 0F;

        for (Contribution contribution : this.contributions)
        {
            if (contribution.form)
            {
                inflate += contribution.style.width();

                if (!contribution.hidden)
                {
                    layers.add(new OutlineGeometryLayer(contribution.style, inflate, contribution.membership));
                }
            }
        }

        return layers;
    }

    /**
     * @return the layers of a limb in the order the shells are drawn: the outermost first, so each inner one is painted on
     *         top of the one that wraps it
     */
    public List<OutlineGeometryLayer> drawOrder(String limb)
    {
        List<OutlineGeometryLayer> layers = this.layersOf(limb);

        Collections.reverse(layers);

        return layers;
    }

    /** One modifier's style with what it reaches, in the order the stack gave it. */
    private record Contribution(OutlineGeometryStyle style, Set<String> limbs, boolean form, RenderLayerSet membership, boolean hidden)
    {}
}
