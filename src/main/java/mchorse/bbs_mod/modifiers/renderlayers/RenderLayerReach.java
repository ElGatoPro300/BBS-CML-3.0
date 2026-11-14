package mchorse.bbs_mod.modifiers.renderlayers;

/**
 * What an effect reaches by render layer: the layers it is included in and the ones it excludes. The excluded layers are taken away from the
 * included ones, and an element (the base form, a shell, ...) is reached when it shares a layer with what is left: an element that is also in
 * another included layer is still reached through that one. Pure Java.
 *
 * @param included the layers the modifier belongs to and acts on
 * @param excluded the layers taken away from the included ones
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
        return element.intersects(this.included.minus(this.excluded));
    }
}
