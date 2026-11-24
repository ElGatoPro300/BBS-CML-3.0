package mchorse.bbs_mod.forms.renderers.model;

/**
 * The glint over the outline of a form drawn in pieces (below the nearly opaque alpha). The pieces leave depth alone and are sorted back to front, so the outline goes after the depth stamp
 * of the form (with the front surfaces in the depth buffer only its rim shows) and so does the glint over it: one entry after the outline draws it ({@link #only}).
 */
final class SoftGlintDefer
{
    private static boolean only;

    private SoftGlintDefer()
    {}

    /** @return whether the draw that runs is the one that adds only the glint over the outline (it draws no surface of its own) */
    static boolean isOnly()
    {
        return only;
    }

    /** Runs the draw that adds only the glint over the outline of the pieces. */
    static void only(Runnable draw)
    {
        boolean previous = only;

        only = true;

        try
        {
            draw.run();
        }
        finally
        {
            only = previous;
        }
    }
}
