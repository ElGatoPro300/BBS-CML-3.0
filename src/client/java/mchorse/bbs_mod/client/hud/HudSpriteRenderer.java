package mchorse.bbs_mod.client.hud;

import mchorse.bbs_mod.graphics.BbsRenderPipelines;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.resources.Identifier;

/** Cropped, tinted vanilla GUI sprites use the deferred GUI render pipeline. */
public final class HudSpriteRenderer
{
    private HudSpriteRenderer()
    {}

    public static void cropped(GuiGraphicsExtractor context, Identifier id, int x, int y, int width, int height, int fullWidth, int color)
    {
        if (width > 0 && height > 0 && fullWidth > 0)
        {
            context.blitSprite(BbsRenderPipelines.GUI_TEXTURED, id, fullWidth, height, 0, 0, x, y, Math.min(width, fullWidth), height, color);
        }
    }
}
