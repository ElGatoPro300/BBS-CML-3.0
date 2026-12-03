package mchorse.bbs_mod.utils.keyframes.texture;

import mchorse.bbs_mod.resources.Link;

/**
 * An image laid over a texture.
 *
 * @param image      what is laid; {@code null} while it is a transition that has not been made
 * @param opacity    how much of it shows, in steps from 0 to {@link #FULL}; whole steps, so an animated opacity makes a bounded
 *                   number of textures
 * @param useBelow   whether the transparent parts of the image show what is below, or the image takes its place, transparency
 *                   included
 * @param transition the tween that makes the image, or {@code null} for a plain image
 */
public record TextureLayer(Link image, int opacity, boolean useBelow, TextureTransition transition)
{
    public static final int FULL = 255;
    /** From this opacity up a layer that cannot be mixed is shown whole. */
    public static final int HALF = 128;

    public TextureLayer(Link image, int opacity, boolean useBelow)
    {
        this(image, opacity, useBelow, null);
    }

    /** This layer with a plain image: the one it has, or the nearer one of its transition. */
    public TextureLayer nearest()
    {
        return this.transition == null ? this : new TextureLayer(this.transition.nearest(), this.opacity, this.useBelow);
    }

    /** The step of an opacity that goes from 0 to 1. */
    public static int opacityOf(float opacity)
    {
        return Math.round(Math.max(0F, Math.min(1F, opacity)) * FULL);
    }
}
