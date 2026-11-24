package mchorse.bbs_mod.modifiers.renderlayers;

/**
 * What an effect reaches by render layer: the layers it is included in. An element (the base form, a shell, ...) is reached when it shares a
 * layer with them. Pure Java.
 *
 * @param included the layers the modifier belongs to and acts on
 */
public record RenderLayerReach(RenderLayerSet included)
{
    /** What every modifier has when nobody touched it: the layer 0 (the base form). */
    public static final RenderLayerReach DEFAULT = new RenderLayerReach(RenderLayerSet.BASE);

    public boolean isDefault()
    {
        return this.equals(DEFAULT);
    }

    /**
     * @param element the render layers an element belongs to
     * @return whether the effect with this reach acts on that element
     */
    public boolean reaches(RenderLayerSet element)
    {
        return element.intersects(this.included);
    }
}
