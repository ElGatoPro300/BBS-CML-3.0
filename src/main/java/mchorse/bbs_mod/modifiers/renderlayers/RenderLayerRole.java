package mchorse.bbs_mod.modifiers.renderlayers;

/**
 * How a modifier type takes part in the render layers. The inspector shows the section of the render layers only for the
 * types that are not {@link #NONE}. Pure Java.
 */
public enum RenderLayerRole
{
    /** Nothing is drawn or repainted: no section. */
    NONE(false),
    /** It acts on elements already drawn: the included list. */
    EFFECT(true),
    /** It produces an element that effects can reach (its included layers are the ones the element belongs to): the included list. */
    SOURCE(true),
    /** Both at once: the layers it acts on (included) and the layers of what it draws (output). */
    BOTH(true);

    private final boolean showsIncluded;

    RenderLayerRole(boolean showsIncluded)
    {
        this.showsIncluded = showsIncluded;
    }

    public boolean hasSection()
    {
        return this.showsIncluded;
    }

    public boolean showsIncluded()
    {
        return this.showsIncluded;
    }
}
