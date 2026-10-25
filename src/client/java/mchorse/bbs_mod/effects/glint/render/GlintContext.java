package mchorse.bbs_mod.effects.glint.render;

import mchorse.bbs_mod.modifiers.glint.GlintFamily;
import mchorse.bbs_mod.modifiers.glint.GlintStyle;

import com.mojang.blaze3d.systems.RenderSystem;

/**
 * The style of the glint that the layers of {@link GlintLayers} draw. The layers are shared and cached, and the render
 * system draws them later (when the vertex consumers are flushed), so the style travels in this holder: it is set for the
 * length of a draw by {@link #run} and read when the layer begins to draw. Render thread only.
 */
public final class GlintContext
{
    private static GlintStyle current;
    private static float previousAlpha;
    private static float[] previousColor;

    private GlintContext()
    {}

    /** @return whether a glint draw is in progress */
    public static boolean isActive()
    {
        return current != null;
    }

    /** Runs a draw whose glint layers show {@code style}. */
    public static void run(GlintStyle style, Runnable draw)
    {
        GlintStyle previous = current;

        current = style;

        try
        {
            draw.run();
        }
        finally
        {
            current = previous;
        }
    }

    /** Called when a glint layer begins to draw: the texture matrix, the strength and the tint of the style. */
    static void begin(GlintFamily family)
    {
        GlintStyle style = current;

        if (style == null)
        {
            return;
        }

        int tint = style.color();

        previousAlpha = RenderSystem.getShaderGlintAlpha();
        previousColor = RenderSystem.getShaderColor().clone();

        RenderSystem.setTextureMatrix(GlintUniforms.matrix(style, family));
        RenderSystem.setShaderGlintAlpha(GlintUniforms.strength(style));
        RenderSystem.setShaderColor((tint >> 16 & 255) / 255F, (tint >> 8 & 255) / 255F, (tint & 255) / 255F, (tint >>> 24) / 255F);
    }

    /** Called when a glint layer is done: puts back what {@link #begin} changed. */
    static void end()
    {
        RenderSystem.resetTextureMatrix();

        if (previousColor != null)
        {
            RenderSystem.setShaderGlintAlpha(previousAlpha);
            RenderSystem.setShaderColor(previousColor[0], previousColor[1], previousColor[2], previousColor[3]);
            previousColor = null;
        }
    }
}
