package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.resources.Link;

/**
 * The filters that decide which faces of the shell of a model are made, part of the key of a set of shells (two styles with
 * different filters make different geometry).
 *
 * @param minBlock  a cube with its largest side below this size, in model pixels, that is enclosed by a larger cube gets no
 *                  shell; 0 is off
 * @param omitInner leave out the shell faces that lie inside another cube of the same group
 * @param texture   the texture whose transparency leaves out the shell faces that nothing opaque is in front of; {@code null}
 *                  is off (a style without the option, or a form without a texture)
 * @param plainUv   whether the UV of the shell are the plain ones, as a vanilla program (a shader pack) reads them; off, the side
 *                  of the cube is carried in the UV too (twice the side added to the u), which only the own program decodes
 * @param ownUv     whether every face of the shell has the UV of its own face of the cube (the texture shows as the cube shows it on that side)
 *                  instead of the ones of the opposite face (what the body shows behind it, which only the transparency needs)
 * @param walls     whether the flat bones get walls along the contour of their silhouette, inside it too (the option of the style)
 * @param anchored  whether the ring of a flat bone has the UV of an opaque texel (for a program that cuts by the texture it has bound, a shader pack), instead of the UV that goes on past the
 *                  edge of the texels (for the glint, which reads the UV as the coordinate of its pattern)
 */
public record OutlineShellFilters(float minBlock, boolean omitInner, Link texture, boolean plainUv, boolean ownUv, boolean walls, boolean anchored)
{
    /** No filter: every face of every cube. */
    public static final OutlineShellFilters NONE = new OutlineShellFilters(0F, false, null, false, false, false, false);

    /** The filters for the own program, which decodes the side from the UV. */
    public OutlineShellFilters(float minBlock, boolean omitInner, Link texture)
    {
        this(minBlock, omitInner, texture, false, false, false, false);
    }

    public OutlineShellFilters(float minBlock, boolean omitInner, Link texture, boolean plainUv)
    {
        this(minBlock, omitInner, texture, plainUv, false, false, false);
    }
}
