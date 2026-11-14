package mchorse.bbs_mod.modifiers.renderlayers;

/**
 * What an effect reaches by render layer: the layers it is included in and the ones it excludes. An element (the base form,
 * a shell, ...) is reached when it shares a layer with {@code included} and has no layer in {@code excluded}; the exclusion
 * wins per element, not per layer. Pure Java.
 *
 * @param included the layers the modifier belongs to and acts on
 * @param excluded the layers whose elements it never reaches
 */
public record RenderLayerReach(RenderLayerSet included, RenderLayerSet excluded)
{
    /** What every modifier has when nobody touched it: the layer 0 (the base form), no exclusions. */
    public static final RenderLayerReach DEFAULT = new RenderLayerReach(RenderLayerSet.BASE, RenderLayerSet.EMPTY);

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
        return element.intersects(this.included) && !element.intersects(this.excluded);
    }
}
