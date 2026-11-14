package mchorse.bbs_mod.modifiers.outlinegeometry;

import mchorse.bbs_mod.modifiers.renderlayers.RenderLayerSet;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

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

        this.contributions.add(new Contribution(style, reached, form, membership));
    }

    /** @return whether some layer is luminous */
    public boolean hasLuminous()
    {
        for (Contribution contribution : this.contributions)
        {
            if (contribution.style.luminous())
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
        OutlineGeometryTable table = new OutlineGeometryTable();

        for (Contribution contribution : this.contributions)
        {
            table.contributions.add(new Contribution(contribution.style.withExtraGlow(intensity, radius, tint), contribution.limbs, contribution.form, contribution.membership));
        }

        return table;
    }

    public boolean isEmpty()
    {
        return this.contributions.isEmpty();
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
            if (contribution.form)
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
            limbs.addAll(contribution.limbs);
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
                layers.add(new OutlineGeometryLayer(contribution.style, inflate, contribution.membership));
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
                layers.add(new OutlineGeometryLayer(contribution.style, inflate, contribution.membership));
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
    private record Contribution(OutlineGeometryStyle style, Set<String> limbs, boolean form, RenderLayerSet membership)
    {}
}
