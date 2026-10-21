package mchorse.bbs_mod.modifiers.outline;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What the Outline modifiers of a form say for one frame: which limbs are outlined and with which style. The
 * contributions are merged in stack order with two rules: the masks add (a limb is outlined if any modifier reaches
 * it) and, for each limb, the style is the one of the last modifier that touches it. A modifier with Form scope
 * touches every limb, so it replaces what the ones before it said; a later modifier with Limb scope replaces the style
 * of its limbs. A style that draws nothing (transparent, zero thickness) contributes nothing. Reusable: {@link #clear}
 * empties it without allocating. Zero-UI.
 */
public final class OutlineTable
{
    /** The key of the whole form (every limb and what is attached to it). */
    public static final String FORM = "form";

    private final Map<String, OutlineStyle> styles = new LinkedHashMap<>();

    /**
     * Adds the contribution of one modifier.
     *
     * @param limbs the limb targets it reaches (canonical limb target ids); ignored when {@code form}
     * @param form  whether it has Form scope
     */
    public void contribute(OutlineStyle style, Collection<String> limbs, boolean form)
    {
        if (style == null || !style.isVisible())
        {
            return;
        }

        if (form)
        {
            this.styles.clear();
            this.styles.put(FORM, style);

            return;
        }

        for (String limb : limbs)
        {
            this.styles.put(limb, style);
        }
    }

    public boolean isEmpty()
    {
        return this.styles.isEmpty();
    }

    public void clear()
    {
        this.styles.clear();
    }

    /** @return whether the whole form is outlined (a Form scope modifier is the last word) */
    public boolean coversForm()
    {
        return this.styles.containsKey(FORM);
    }

    /** @return the style of the whole form, or {@code null} */
    public OutlineStyle formStyle()
    {
        return this.styles.get(FORM);
    }

    /** @return the style a limb is outlined with: its own, else the one of the whole form, else {@code null} */
    public OutlineStyle styleOf(String limb)
    {
        OutlineStyle own = this.styles.get(limb);

        return own != null ? own : this.styles.get(FORM);
    }

    /** @return the limbs that have a style of their own, in the order they were first added */
    public Set<String> limbs()
    {
        Set<String> limbs = new LinkedHashSet<>(this.styles.keySet());

        limbs.remove(FORM);

        return limbs;
    }

    /** @return the different styles, in the order they first appear: what the renderer opens one group for */
    public List<OutlineStyle> distinctStyles()
    {
        List<OutlineStyle> distinct = new ArrayList<>();

        for (OutlineStyle style : this.styles.values())
        {
            if (!distinct.contains(style))
            {
                distinct.add(style);
            }
        }

        return distinct;
    }

    /**
     * The parts the renderer draws, one per distinct style that still shows after {@code opacity}. The style that covers the
     * form draws everything except the limbs that have a different style of their own; the others draw only their limbs.
     */
    public List<OutlinePart> parts(float opacity)
    {
        List<OutlinePart> parts = new ArrayList<>();

        for (OutlineStyle style : this.distinctStyles())
        {
            OutlineStyle faded = style.withOpacity(opacity);

            if (!faded.isVisible())
            {
                continue;
            }

            Set<String> only = new LinkedHashSet<>();
            boolean form = false;

            for (String target : this.targetsOf(style))
            {
                if (target.equals(FORM))
                {
                    form = true;
                }
                else
                {
                    only.add(target);
                }
            }

            if (!form)
            {
                parts.add(new OutlinePart(faded, only, null, false));

                continue;
            }

            Set<String> except = new LinkedHashSet<>();

            for (String limb : this.limbs())
            {
                if (!style.equals(this.styleOf(limb)))
                {
                    except.add(limb);
                }
            }

            parts.add(new OutlinePart(faded, null, except.isEmpty() ? null : except, true));
        }

        return parts;
    }

    /** @return the limbs (and the form, as {@link #FORM}) outlined with exactly {@code style} */
    public List<String> targetsOf(OutlineStyle style)
    {
        List<String> targets = new ArrayList<>();

        for (Map.Entry<String, OutlineStyle> entry : this.styles.entrySet())
        {
            if (entry.getValue().equals(style))
            {
                targets.add(entry.getKey());
            }
        }

        return targets;
    }
}
