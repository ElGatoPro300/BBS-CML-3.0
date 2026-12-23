package mchorse.bbs_mod.modifiers.outlinegeometry;

import mchorse.bbs_mod.modifiers.renderlayers.RenderLayerSet;

/**
 * One shell of the nesting of a limb: the style of a modifier and how far its shell stands from the cubes.
 *
 * @param style   the style of the modifier
 * @param inflate distance of the outside of this shell from the cube, in model pixels: the sum of the widths of the
 *                layers up to this one, so the first layer sits next to the form and each following one wraps the
 *                previous
 * @param membership the render layers this shell belongs to: the included layers of its modifier, which the effects are
 *                   checked against ({@code RenderLayerReach#reaches})
 */
public record OutlineGeometryLayer(OutlineGeometryStyle style, float inflate, RenderLayerSet membership)
{
    /** The distance of the inside of this shell: where the layer before it ends (0 for the first one). */
    public float inner()
    {
        return this.inflate - this.style.width();
    }

    /** @return the same shell around the form only, for a draw that cannot show the ones of the cubes */
    public OutlineGeometryLayer aroundForm()
    {
        OutlineGeometryStyle around = this.style.withPerCube(OutlineGeometryStyle.AROUND_FORM);

        return around == this.style ? this : new OutlineGeometryLayer(around, this.inflate, this.membership);
    }
}
