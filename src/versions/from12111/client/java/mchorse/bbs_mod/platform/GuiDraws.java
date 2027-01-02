package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;

import com.mojang.blaze3d.opengl.GlStateManager;

/** The interface and what is drawn among it. Since 1.21.6 the game keeps its pieces and draws them together, in their order. */
public final class GuiDraws
{
    private static int tint = -1;

    private GuiDraws()
    {}

    /** Nothing to do: the pieces keep their order by themselves. */
    public static void flush(GuiGraphicsExtractor context)
    {}

    /** Draws what there is and forgets its depth, so what comes next goes over it. */
    public static void separate(Batcher2D batcher)
    {
        batcher.flush();
        DepthConvention.clearDepth();
    }

    /** The depth of what is drawn in three dimensions among the interface. */
    public static void depth()
    {
        GlStateManager._enableDepthTest();
        GlStateManager._depthMask(true);
        DepthConvention.depthCloserOrEqual();
    }

    public static void restoreState()
    {
        BBSRendering.restoreGuiRenderState();
    }

    /** A cut of the interface does not follow its matrices: it is asked where it is in the screen. */
    public static int clipX(UIContext context, int x)
    {
        return context.globalX(x);
    }

    public static int clipY(UIContext context, int y)
    {
        return context.globalY(y);
    }

    /** The color of the pictures that are drawn until it is set back to white. */
    public static void color(GuiGraphicsExtractor context, float r, float g, float b, float a)
    {
        tint = ARGB.colorFromFloat(a, r, g, b);
    }

    static int tint()
    {
        return tint;
    }

    public static void picture(GuiGraphicsExtractor context, Identifier texture, int x, int y, float u, float v, int width, int height, int textureWidth, int textureHeight)
    {
        context.blit(RenderPipelines.GUI_TEXTURED, texture, x, y, u, v, width, height, textureWidth, textureHeight, tint);
    }

    public static void sprite(GuiGraphicsExtractor context, TextureAtlasSprite sprite, int x, int y, int width, int height)
    {
        context.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, x, y, width, height, tint);
    }
}
