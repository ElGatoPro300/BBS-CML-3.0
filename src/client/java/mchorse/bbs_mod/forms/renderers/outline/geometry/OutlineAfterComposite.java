package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.forms.renderers.emission.FramebufferEmission;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.GameRenderer;

/**
 * Whether the outline is being drawn after the shader pack composed the frame (a form with No shading). Then the programs of the pack are gone: the layers are drawn with the program of
 * BBS, as without a pack, and not with the vanilla program that takes the colors of the vertices only. Render thread only.
 */
public final class OutlineAfterComposite
{
    private static boolean active;

    private OutlineAfterComposite()
    {}

    /** Runs a draw that is made after the frame was composed. */
    public static void run(Runnable draw)
    {
        boolean previous = active;
        GameRenderer renderer = MinecraftClient.getInstance().gameRenderer;

        active = true;

        /* The flush of the queue leaves the lightmap and the overlay off (the forms that draw in it turn them on themselves): the program of BBS reads both, and with the overlay off every
         * texel of the shell is mixed with black */
        renderer.getLightmapTextureManager().enable();
        renderer.getOverlayTexture().setupOverlayColor();

        try
        {
            draw.run();
        }
        finally
        {
            active = previous;
        }
    }

    /** @return whether the layers of the outline use the vanilla program of the pack (a world draw with a pack that the pack still draws; not inside a framebuffer form, which the pack does not draw: its layers use the own program, which has the rainbow and the gradient over the model) */
    public static boolean usesPackProgram()
    {
        return BBSRendering.useIrisWorldEntityShader(true) && !FramebufferEmission.inFill() && !active && OutlineGroupShells.packReadsMask();
    }
}
