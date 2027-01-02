package mchorse.bbs_mod.effects.color.render;

/** How the redraw of a surface goes over what the form already drew. */
public enum SurfaceBlend
{
    /** The light of a glow is added. */
    ADD,
    /** A negative glow takes light away. */
    DARKEN,
    /** A luminous paint covers by its opacity. */
    COVER,
    /** The light of a halo with no surface, added to the others whatever is in front. */
    HALO,
    /** Where the nearest halo is, with no color. */
    HALO_DEPTH
}
