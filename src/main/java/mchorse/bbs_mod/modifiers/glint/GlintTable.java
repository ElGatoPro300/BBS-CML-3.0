package mchorse.bbs_mod.modifiers.glint;

import mchorse.bbs_mod.modifiers.renderlayers.RenderLayerReach;
import mchorse.bbs_mod.modifiers.renderlayers.RenderLayerSet;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * What the Glint modifiers of a form say for one frame. Unlike the outline, the glints <b>stack</b>: every visible
 * contribution is a layer of its own, kept in stack order, and a limb gets the glints of every layer that reaches it
 * (there is no limit; each one is a pass of the renderer, which the user accepts). A style that draws nothing
 * contributes nothing. Reusable: {@link #clear} empties it without allocating. Zero-UI.
 */
public final class GlintTable
{
    private final List<GlintLayer> layers = new ArrayList<>();

    /**
     * Adds the contribution of one modifier.
     *
     * @param limbs        the limb targets it reaches (canonical limb target ids); ignored when {@code whole}
     * @param whole        whether it has the Form scope
     * @param geometryOnly the option of the Form scope that leaves out the limbs without geometry
     */
    public void contribute(GlintStyle style, Collection<String> limbs, boolean whole, boolean geometryOnly)
    {
        this.contribute(style, limbs, whole, geometryOnly, RenderLayerReach.DEFAULT);
    }

    /** @param reach the render layers the modifier is included in and excludes */
    public void contribute(GlintStyle style, Collection<String> limbs, boolean whole, boolean geometryOnly, RenderLayerReach reach)
    {
        if (style == null || !style.isVisible())
        {
            return;
        }

        if (!whole && limbs.isEmpty())
        {
            return;
        }

        this.layers.add(new GlintLayer(style, whole, new LinkedHashSet<>(limbs), whole && geometryOnly, reach));
    }

    public int size()
    {
        return this.layers.size();
    }

    /** Puts the clock of the layers from an index on back by some seconds (a Trail copy). */
    public void delayFrom(int from, float seconds)
    {
        for (int i = Math.max(0, from); i < this.layers.size(); i++)
        {
            GlintLayer layer = this.layers.get(i);

            this.layers.set(i, new GlintLayer(layer.style().delayed(seconds), layer.whole(), layer.limbs(), layer.geometryOnly(), layer.reach()));
        }
    }

    public boolean isEmpty()
    {
        return this.layers.isEmpty();
    }

    public void clear()
    {
        this.layers.clear();
    }

    /**
     * @param thread whether the rope is a thread: too thin for the blend of the game to show, it takes the glints that kept
     *               that default one as light added to it
     * @return the glints a rope or a bobber takes: those of the whole form, as it has no limbs
     */
    public GlintTable onRope(boolean thread)
    {
        GlintTable table = new GlintTable();

        for (GlintLayer layer : this.layers)
        {
            if (!layer.whole())
            {
                continue;
            }

            GlintStyle style = layer.style();

            if (thread && style.blend() == GlintBlend.VANILLA)
            {
                style = style.withBlend(GlintBlend.SCREEN);
            }

            table.layers.add(new GlintLayer(style, true, layer.limbs(), layer.geometryOnly(), layer.reach()));
        }

        return table;
    }

    /** @return the layers in stack order */
    public List<GlintLayer> layers()
    {
        return Collections.unmodifiableList(this.layers);
    }

    /** @return whether some layer reaches the whole form */
    public boolean coversForm()
    {
        for (GlintLayer layer : this.layers)
        {
            if (layer.whole())
            {
                return true;
            }
        }

        return false;
    }

    /** @return the limbs that some layer names, in the order they first appear */
    public Set<String> limbs()
    {
        Set<String> limbs = new LinkedHashSet<>();

        for (GlintLayer layer : this.layers)
        {
            if (!layer.whole())
            {
                limbs.addAll(layer.limbs());
            }
        }

        return limbs;
    }

    /**
     * @param hasGeometry whether the limb has cubes or meshes of its own
     * @return the styles drawn on a limb, in stack order
     */
    public List<GlintStyle> stylesOf(String limb, boolean hasGeometry)
    {
        List<GlintStyle> styles = new ArrayList<>();

        for (GlintLayer layer : this.layers)
        {
            if (layer.reaches(limb, hasGeometry))
            {
                styles.add(layer.style());
            }
        }

        return styles;
    }

    /**
     * @return the styles of the whole-form layers that also cover what the limbs without geometry carry (armor, held
     *         items, the head item), in stack order: the ones with geometry only off
     */
    public List<GlintStyle> equipmentStyles()
    {
        List<GlintStyle> styles = new ArrayList<>();

        for (GlintLayer layer : this.layers)
        {
            if (layer.whole() && !layer.geometryOnly())
            {
                styles.add(layer.style());
            }
        }

        return styles;
    }

    /**
     * @param limb a limb target id
     * @return a table for a piece that belongs to one limb: the layers of the whole form, and the ones that name the limb as if they
     *         reached the whole piece; {@code null} for a piece that belongs to no limb
     */
    public GlintTable forLimb(String limb)
    {
        GlintTable table = new GlintTable();

        for (GlintLayer layer : this.layers)
        {
            if (layer.whole() || (limb != null && layer.limbs().contains(limb)))
            {
                table.layers.add(new GlintLayer(layer.style(), true, Set.of(), layer.geometryOnly(), layer.reach()));
            }
        }

        return table;
    }

    /**
     * @param element the render layers an element belongs to (the base form, a shell, ...)
     * @return this table when every layer reaches the element, otherwise a table with only the layers that do (see
     *         {@link RenderLayerReach#reaches}); the layers it keeps are not changed
     */
    public GlintTable forElement(RenderLayerSet element)
    {
        boolean all = true;

        for (GlintLayer layer : this.layers)
        {
            all &= layer.reach().reaches(element);
        }

        if (all)
        {
            return this;
        }

        GlintTable table = new GlintTable();

        for (GlintLayer layer : this.layers)
        {
            if (layer.reach().reaches(element))
            {
                table.layers.add(layer);
            }
        }

        return table;
    }

    /** @return the styles of the layers that reach the whole form, in stack order */
    public List<GlintStyle> formStyles()
    {
        List<GlintStyle> styles = new ArrayList<>();

        for (GlintLayer layer : this.layers)
        {
            if (layer.whole())
            {
                styles.add(layer.style());
            }
        }

        return styles;
    }
}
