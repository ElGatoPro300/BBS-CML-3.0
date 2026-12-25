package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.models.scene.MaterialDrawSettings;
import mchorse.bbs_mod.resources.Link;

import java.util.List;
import java.util.Map;

/**
 * The images of the form that is being drawn: the textures of its bones (a BOBJ model can give a bone a texture of its own), the ones of its
 * meshes (an imported scene has a material for each), and the texture of the form they replace, so the hull of the outline (see
 * {@link OutlineBobjHull}) clips and textures each of its parts by the image the body is drawn with there. Set by the form around its draw,
 * read on the render thread by the hull and by the silhouette of the body; nothing else needs to know.
 */
public final class OutlineBoneTextures
{
    private static final Images NONE = new Images(Map.of(), List.of(), null, MaterialDrawSettings.defaults());

    private static Images current = NONE;

    /**
     * @param bones     the texture of each bone by its name, empty when no bone has one
     * @param meshes    the image each mesh of a scene is drawn with ({@code null} for the one of the form), empty for any other model
     * @param form      the texture of the form
     * @param materials what the form does to the materials of the model
     */
    public record Images(Map<String, Link> bones, List<Link> meshes, Link form, MaterialDrawSettings materials)
    {}

    private OutlineBoneTextures()
    {}

    /** Runs a draw of a form with these images. */
    public static void with(Images images, Runnable draw)
    {
        Images previous = current;

        current = images;

        try
        {
            draw.run();
        }
        finally
        {
            current = previous;
        }
    }

    /** @return the images there are now, for a draw that is made later */
    public static Images images()
    {
        return current;
    }

    /** @return the texture of each bone by its name, empty when no bone has one */
    static Map<String, Link> bones()
    {
        return current.bones();
    }

    /** @return the image of each mesh of a scene, empty for any other model */
    static List<Link> meshes()
    {
        return current.meshes();
    }

    /** @return the texture the bones without one are drawn with, or {@code null} */
    static Link base()
    {
        return current.form();
    }

    /** @return what the form does to the materials of its model, for a silhouette of the body: it is cut by the images the body has */
    public static MaterialDrawSettings materials()
    {
        return current.materials();
    }
}
