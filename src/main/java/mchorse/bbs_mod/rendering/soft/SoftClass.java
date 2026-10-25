package mchorse.bbs_mod.rendering.soft;

/** How an alpha value is treated by the soft transparency path. */
public enum SoftClass
{
    /** Not visible: nothing is drawn. */
    HIDDEN,
    /** Translucent: drawn later, sorted, with its own depth policy. */
    SOFT,
    /** Opaque enough to stay on the live path. */
    OPAQUE
}
