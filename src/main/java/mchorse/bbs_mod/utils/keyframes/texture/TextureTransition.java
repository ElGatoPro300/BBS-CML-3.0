package mchorse.bbs_mod.utils.keyframes.texture;

import mchorse.bbs_mod.resources.Link;

/**
 * A tween that is under way, as the image of a layer.
 *
 * @param from  the image it leaves, or {@code null} for nothing (transparent)
 * @param to    the image it goes to, or {@code null} for nothing
 * @param step  how far it is, in steps from 0 to {@link #STEPS}; whole steps, so a tween makes a bounded number of textures
 * @param style how it goes; with no tween ({@link TextureTweenMode#DIRECT_REPLACEMENT}) it shows {@code from} as it is
 * @param into  the same change made another way, which this one is fading into, or {@code null}
 * @param mix   how far into it, from 0 to {@link TextureLayer#FULL}
 * @param model the id of the model whose surface a dissipation crosses, or {@code null} for the plane of the image
 */
public record TextureTransition(Link from, Link to, int step, TextureTweenStyle style, TextureTransition into, int mix, String model)
{
    public static final int STEPS = 240;

    public TextureTransition(Link from, Link to, int step, TextureTweenStyle style)
    {
        this(from, to, step, style, null, 0, null);
    }

    /** This transition fading into another one. */
    public TextureTransition into(TextureTransition other, int how)
    {
        return new TextureTransition(this.from, this.to, this.step, this.style, other, how, this.model);
    }

    /** This transition over the surface of a model. */
    public TextureTransition over(String id)
    {
        return new TextureTransition(this.from, this.to, this.step, this.style, this.into, this.mix, id);
    }

    /** The step of a progress that goes from 0 to 1. */
    public static int stepOf(float progress)
    {
        return Math.round(Math.max(0F, Math.min(1F, progress)) * STEPS);
    }

    public float progress()
    {
        return this.step / (float) STEPS;
    }

    /** The image to show when the tween cannot be made. */
    public Link nearest()
    {
        if (this.into != null && this.mix >= TextureLayer.HALF)
        {
            return this.into.nearest();
        }

        return this.style.mode() != TextureTweenMode.DIRECT_REPLACEMENT && this.step * 2 >= STEPS ? this.to : this.from;
    }
}
