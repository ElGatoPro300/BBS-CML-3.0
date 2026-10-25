package mchorse.bbs_mod.rendering.shadow;

/**
 * One rewrite of one shader pack's shadow program. A patch recognizes its pack
 * by anchors in the source and returns the source unchanged when it does not
 * recognize it (or when an anchor it needs is missing), so an updated pack
 * degrades to "no dither" instead of breaking.
 */
public interface PackShadowPatch
{
    /** The pack this patch is for, for logs and tests. */
    String pack();

    /** @return the patched source, or {@code source} itself when this patch does not apply */
    String patch(String source);
}
