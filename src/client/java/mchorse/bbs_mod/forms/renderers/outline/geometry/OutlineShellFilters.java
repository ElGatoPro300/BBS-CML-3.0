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
 */
public record OutlineShellFilters(float minBlock, boolean omitInner, Link texture)
{
    /** No filter: every face of every cube. */
    public static final OutlineShellFilters NONE = new OutlineShellFilters(0F, false, null);
}
