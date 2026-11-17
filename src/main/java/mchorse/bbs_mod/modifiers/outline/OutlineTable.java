package mchorse.bbs_mod.modifiers.outline;

import mchorse.bbs_mod.modifiers.renderlayers.RenderLayerReach;
import mchorse.bbs_mod.modifiers.renderlayers.RenderLayerSet;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What the Outline modifiers of a form say for one frame: which limbs are outlined and with which style. Every contribution
 * draws: when two modifiers reach the same limb, both outlines start at the edge of the silhouette and extend outwards, and where
 * they overlap the one that is lower in the stack is drawn on top. To get that, a contribution goes into a <b>layer</b>: the layer
 * after the last one that holds a contribution that reaches any of the same limbs (a modifier with Form scope reaches every
 * limb), and layer 0 when none does. The contributions of one layer reach different limbs, so a layer is drawn in one pass; the
 * layers are drawn in order, each over the previous. A style that draws nothing (transparent, zero thickness) contributes nothing.
 * Reusable: {@link #clear} empties it without allocating. Zero-UI.
 */
public final class OutlineTable
{
    /** The key of the whole form (every limb and what is attached to it). */
    public static final String FORM = "form";

    private final List<Contribution> contributions = new ArrayList<>();

    /**
     * Adds the contribution of one modifier.
     *
     * @param limbs the limb targets it reaches (canonical limb target ids); ignored when {@code form}
     * @param form  whether it has Form scope
     */
    public void contribute(OutlineStyle style, Collection<String> limbs, boolean form)
    {
        this.contribute(style, limbs, form, RenderLayerReach.DEFAULT);
    }

    /** @param reach the render layers the modifier is included in and excludes */
    public void contribute(OutlineStyle style, Collection<String> limbs, boolean form, RenderLayerReach reach)
    {
        this.contribute(style, limbs, form, reach, RenderLayerSet.BASE);
    }

    /**
     * @param reach  the render layers the modifier outlines
     * @param output the render layers its contour belongs to
     */
    public void contribute(OutlineStyle style, Collection<String> limbs, boolean form, RenderLayerReach reach, RenderLayerSet output)
    {
        this.contribute(style, limbs, form, reach, output, null);
    }

    /** @param source the id of the modifier that makes the contribution: a Form-scope part keeps it, so the body parts the same modifier reaches share its contour */
    public void contribute(OutlineStyle style, Collection<String> limbs, boolean form, RenderLayerReach reach, RenderLayerSet output, String source)
    {
        if (style == null || !style.isVisible())
        {
            return;
        }

        Set<String> reached = form || limbs == null ? Set.of() : new LinkedHashSet<>(limbs);

        if (!form && reached.isEmpty())
        {
            return;
        }

        int layer = 0;

        for (Contribution other : this.contributions)
        {
            if (other.conflictsWith(form, reached))
            {
                layer = Math.max(layer, other.layer + 1);
            }
        }

        this.contributions.add(new Contribution(style, reached, form, layer, reach, output, source));
    }

    public boolean isEmpty()
    {
        return this.contributions.isEmpty();
    }

    public void clear()
    {
        this.contributions.clear();
    }

    /** @return how many layers the contributions make: how many passes the outline takes */
    public int layerCount()
    {
        int count = 0;

        for (Contribution contribution : this.contributions)
        {
            count = Math.max(count, contribution.layer + 1);
        }

        return count;
    }

    /** @return whether some modifier has Form scope */
    public boolean coversForm()
    {
        return this.formStyle() != null;
    }

    /** @return the style of the last modifier with Form scope, or {@code null} */
    public OutlineStyle formStyle()
    {
        for (int i = this.contributions.size() - 1; i >= 0; i--)
        {
            if (this.contributions.get(i).form)
            {
                return this.contributions.get(i).style;
            }
        }

        return null;
    }

    /** @return the style of the last modifier that reaches a limb (its own or one with Form scope), or {@code null}: the one drawn on top */
    public OutlineStyle styleOf(String limb)
    {
        for (int i = this.contributions.size() - 1; i >= 0; i--)
        {
            Contribution contribution = this.contributions.get(i);

            if (contribution.form || contribution.limbs.contains(limb))
            {
                return contribution.style;
            }
        }

        return null;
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

    /** @return the different styles, in the order they first appear */
    public List<OutlineStyle> distinctStyles()
    {
        List<OutlineStyle> distinct = new ArrayList<>();

        for (Contribution contribution : this.contributions)
        {
            if (!distinct.contains(contribution.style))
            {
                distinct.add(contribution.style);
            }
        }

        return distinct;
    }

    /** @return the limbs (and the form, as {@link #FORM}) outlined with exactly {@code style}, by any layer */
    public List<String> targetsOf(OutlineStyle style)
    {
        List<String> targets = new ArrayList<>();

        for (Contribution contribution : this.contributions)
        {
            if (!contribution.style.equals(style))
            {
                continue;
            }

            if (contribution.form)
            {
                targets.add(FORM);
            }
            else
            {
                targets.addAll(contribution.limbs);
            }
        }

        return targets;
    }

    /**
     * The parts the renderer draws, layer by layer: for each layer, one part per distinct style that still shows after
     * {@code opacity}. A layer with Form scope has one part that covers the form, and the vanilla layers drawn inside it (armor,
     * held items, mobs), which have no limbs and can only be outlined with the form; the other layers draw only their limbs.
     * A layer that shows nothing is left out.
     */
    public List<List<OutlinePart>> layers(float opacity)
    {
        int count = this.layerCount();
        List<List<OutlinePart>> layers = new ArrayList<>();

        for (int layer = 0; layer < count; layer++)
        {
            Map<List<Object>, Set<String>> limbs = new LinkedHashMap<>();
            List<OutlinePart> parts = new ArrayList<>();

            for (Contribution contribution : this.contributions)
            {
                if (contribution.layer != layer)
                {
                    continue;
                }

                OutlineStyle faded = contribution.style.withOpacity(opacity);

                if (!faded.isVisible())
                {
                    continue;
                }

                if (contribution.form)
                {
                    parts.add(new OutlinePart(faded, null, null, true, contribution.reach, contribution.output, contribution.source));
                }
                else
                {
                    limbs.computeIfAbsent(List.of(faded, contribution.reach, contribution.output), (key) -> new LinkedHashSet<>()).addAll(contribution.limbs);
                }
            }

            for (Map.Entry<List<Object>, Set<String>> entry : limbs.entrySet())
            {
                parts.add(new OutlinePart((OutlineStyle) entry.getKey().get(0), entry.getValue(), null, false, (RenderLayerReach) entry.getKey().get(1), (RenderLayerSet) entry.getKey().get(2)));
            }

            if (!parts.isEmpty())
            {
                layers.add(parts);
            }
        }

        return layers;
    }

    /** One modifier's style with what it reaches and the layer it went into. */
    private record Contribution(OutlineStyle style, Set<String> limbs, boolean form, int layer, RenderLayerReach reach, RenderLayerSet output, String source)
    {
        /** Whether this contribution reaches a limb that a new one reaches: any pair with a Form scope does. */
        private boolean conflictsWith(boolean otherForm, Set<String> otherLimbs)
        {
            if (this.form || otherForm)
            {
                return true;
            }

            for (String limb : otherLimbs)
            {
                if (this.limbs.contains(limb))
                {
                    return true;
                }
            }

            return false;
        }
    }
}
