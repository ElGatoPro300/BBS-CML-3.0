package mchorse.bbs_mod.client.rendering.soft;

import mchorse.bbs_mod.rendering.soft.SoftOpacityPolicy;

/**
 * The opacity of what is being drawn now. The programs of the game and of a shader pack leave out what has less than a tenth of alpha, the
 * opacity included, so a form that fades vanished at once there: while a scope is open they leave out less, in proportion to the opacity.
 * Render thread only.
 */
public class SoftFade
{
    private float alpha = 1F;

    /** The fainter one stays: the shells of an outline inside of a form that fades have the opacity of both. */
    public void during(float alpha, Runnable draw)
    {
        float previous = this.alpha;

        this.alpha = Math.min(previous, alpha);

        try
        {
            draw.run();
        }
        finally
        {
            this.alpha = previous;
        }
    }

    /**
     * The same for an effect that is drawn again over a form (a glow, a luminous paint): it is as see-through as its strength times the opacity
     * of the form.
     *
     * @return what there was, to give back to {@link #close}
     */
    public float open(float strength)
    {
        float previous = this.alpha;

        this.alpha = previous * Math.min(1F, Math.abs(strength));

        return previous;
    }

    public void close(float previous)
    {
        this.alpha = previous;
    }

    public boolean isFading()
    {
        return this.alpha < SoftOpacityPolicy.LIVE_DEPTH_WRITE;
    }

    /** @return the limit a program has to use now, which is never more than its own */
    public float cut(float own)
    {
        return this.isFading() ? Math.min(own, SoftOpacityPolicy.cutOf(this.alpha)) : own;
    }
}
