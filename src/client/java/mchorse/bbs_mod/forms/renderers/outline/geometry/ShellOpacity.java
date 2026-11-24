package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.modifiers.renderlayers.RenderLayerSet;

/**
 * The opacity each shell of the outline (Geometry) is drawn with while a draw that knows the render layers runs: the Color Alpha
 * modifiers that reach a shell (by the render layers it belongs to) give it its own form opacity and its own limb opacities, which
 * are not the ones of the body. Without a source (every other draw) a shell is drawn with the opacity it is given times the opacity
 * of the limb in the pose, as it always was.
 */
public final class ShellOpacity
{
    /** The opacity of the shell of a limb that belongs to some render layers. */
    @FunctionalInterface
    public interface Source
    {
        /**
         * @param membership the render layers the shell belongs to
         * @param limb       the limb target id ({@code limb/<bone>})
         * @param poseAlpha  the opacity the pose gives the limb now (after the alphas that reach the body)
         * @return the final opacity of that shell on that limb
         */
        float of(RenderLayerSet membership, String limb, float poseAlpha);
    }

    private static Source current;

    private ShellOpacity()
    {}

    /** Runs a draw of shells with the opacity each shell has by its render layers. */
    public static void with(Source source, Runnable draw)
    {
        Source previous = current;

        current = source;

        try
        {
            draw.run();
        }
        finally
        {
            current = previous;
        }
    }

    /**
     * @param opacity   the opacity the draw was given (the one of the form)
     * @param poseAlpha the opacity the pose gives the limb
     * @return the opacity of a shell of a limb
     */
    static float of(RenderLayerSet membership, String limb, float opacity, float poseAlpha)
    {
        return current == null ? opacity * poseAlpha : current.of(membership, limb, poseAlpha);
    }

    /** @return the opacity of a shell with no limb (the hull of a BOBJ mesh): the one it is given, unless a source has another for its layers */
    static float of(RenderLayerSet membership, float opacity)
    {
        return current == null ? opacity : current.of(membership, "", 1F);
    }
}
