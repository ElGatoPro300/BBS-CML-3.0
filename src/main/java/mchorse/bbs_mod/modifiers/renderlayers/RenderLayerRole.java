package mchorse.bbs_mod.modifiers.renderlayers;

/**
 * How a modifier type takes part in the render layers. The inspector shows the section of the render layers only for the
 * types that are not {@link #NONE}. Pure Java.
 */
public enum RenderLayerRole
{
    /** Nothing is drawn or repainted: no section. */
    NONE(false, false),
    /** It acts on elements already drawn: both lists. */
    EFFECT(true, true),
    /** It produces an element that effects can reach (its included layers are the ones the element belongs to): only the included list. */
    SOURCE(true, false),
    /** Both at once: both lists. */
    BOTH(true, true);

    private final boolean showsIncluded;
    private final boolean showsExcluded;

    RenderLayerRole(boolean showsIncluded, boolean showsExcluded)
    {
        this.showsIncluded = showsIncluded;
        this.showsExcluded = showsExcluded;
    }

    public boolean hasSection()
    {
        return this.showsIncluded;
    }

    public boolean showsIncluded()
    {
        return this.showsIncluded;
    }

    public boolean showsExcluded()
    {
        return this.showsExcluded;
    }
}
