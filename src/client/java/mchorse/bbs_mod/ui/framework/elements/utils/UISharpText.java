package mchorse.bbs_mod.ui.framework.elements.utils;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;

/**
 * Sharp-bilinear text hook for fractional UI scales. On 1.21.11, vanilla {@link DrawContext}
 * renders glyphs through the deferred {@code GuiRenderState} pipeline without {@code RenderLayer.MultiPhase},
 * so text delegates to {@link DrawContext#drawText}.
 */
final class UISharpText
{
    private UISharpText()
    {}

    static boolean draw(DrawContext context, TextRenderer renderer, String label, float x, float y, int color, boolean shadow)
    {
        return false;
    }
}
