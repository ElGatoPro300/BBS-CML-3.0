package mchorse.bbs_mod.utils.keyframes.texture;

import mchorse.bbs_mod.resources.Link;

/**
 * An image laid over a texture.
 *
 * @param image    what is laid
 * @param opacity  how much of it shows, in steps from 0 to {@link #FULL}; whole steps, so an animated opacity makes a bounded
 *                 number of textures
 * @param useBelow whether the transparent parts of the image show what is below, or the image takes its place, transparency
 *                 included
 */
public record TextureLayer(Link image, int opacity, boolean useBelow)
{
    public static final int FULL = 255;
    /** From this opacity up a layer that cannot be mixed is shown whole. */
    public static final int HALF = 128;

    /** The step of an opacity that goes from 0 to 1. */
    public static int opacityOf(float opacity)
    {
        return Math.round(Math.max(0F, Math.min(1F, opacity)) * FULL);
    }
}
