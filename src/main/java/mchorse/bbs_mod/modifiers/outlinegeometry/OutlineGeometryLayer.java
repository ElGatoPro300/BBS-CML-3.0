package mchorse.bbs_mod.modifiers.outlinegeometry;

/**
 * One shell of the nesting of a limb: the style of a modifier and how far its shell stands from the cubes.
 *
 * @param style   the style of the modifier
 * @param inflate distance of the outside of this shell from the cube, in model pixels: the sum of the widths of the
 *                layers up to this one, so the first layer sits next to the form and each following one wraps the
 *                previous
 */
public record OutlineGeometryLayer(OutlineGeometryStyle style, float inflate)
{
    /** The distance of the inside of this shell: where the layer before it ends (0 for the first one). */
    public float inner()
    {
        return this.inflate - this.style.width();
    }
}
