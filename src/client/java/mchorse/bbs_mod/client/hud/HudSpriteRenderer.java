package mchorse.bbs_mod.client.hud;

import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;

/** Cropped, tinted vanilla GUI sprites use the deferred GUI render pipeline. */
public final class HudSpriteRenderer
{
    private HudSpriteRenderer()
    {}

    public static void cropped(DrawContext context, Identifier id, int x, int y, int width, int height, int fullWidth, int color)
    {
        if (width > 0 && height > 0 && fullWidth > 0)
        {
            context.drawGuiTexture(RenderPipelines.GUI_TEXTURED, id, fullWidth, height, 0, 0, x, y, Math.min(width, fullWidth), height, color);
        }
    }
}
