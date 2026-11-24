package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.resources.Link;

import java.util.Map;

/**
 * The textures of the bones of the form that is being drawn (a BOBJ model can give a bone a texture of its own), and the texture of the form
 * they replace, so the hull of the outline (see {@link OutlineBobjHull}) clips and textures each of its parts by the image its bone is drawn
 * with. Set by the form around its draw, read on the render thread by the hull; nothing else needs to know.
 */
public final class OutlineBoneTextures
{
    private static Map<String, Link> textures = Map.of();
    private static Link base;

    private OutlineBoneTextures()
    {}

    /** Runs a draw of a form with these textures of bones, over the texture {@code base} of the form. */
    public static void with(Map<String, Link> bones, Link form, Runnable draw)
    {
        Map<String, Link> previous = textures;
        Link previousBase = base;

        textures = bones == null ? Map.of() : bones;
        base = form;

        try
        {
            draw.run();
        }
        finally
        {
            textures = previous;
            base = previousBase;
        }
    }

    /** @return the texture of each bone by its name, empty when no bone has one */
    static Map<String, Link> bones()
    {
        return textures;
    }

    /** @return the texture the bones without one are drawn with, or {@code null} */
    static Link base()
    {
        return base;
    }
}
