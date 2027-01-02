package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.graphics.FormLighting;

/** The lights of the previews. The ones of the world are in {@code BBSRenderingWorldPass}. */
public final class WorldLights
{
    private WorldLights()
    {}

    public static void slot()
    {
        FormLighting.get().thumbnail();
    }

    /** The pieces of the interface have their own. */
    public static void flat()
    {
    }

    /** The ones of the picture of a form in the interface, never for the world. */
    public static void entity()
    {
        FormLighting.get().entity();
    }

    /** The ones of the world again, after what a preview set. */
    public static void restored()
    {
        if (!BBSRendering.isRenderingOffscreen())
        {
            BBSRendering.setupMatchingWorldDiffuseLighting();
        }
    }
}
