package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.Identifier;

import java.util.function.Consumer;

/** What the interface does with the drawing of the game. */
public final class GuiDraws
{
    private GuiDraws()
    {}

    /** Draws into the buffers of the context, and sends what was written. */
    public static void special(GuiGraphicsExtractor context, Consumer<MultiBufferSource> draw)
    {
        draw.accept(context.bufferSource());
        context.flush();
    }

    /** Draws what the interface still holds, so what comes next goes over it. */
    public static void flush(GuiGraphicsExtractor context)
    {
        context.flush();
    }

    /** What is drawn next goes over everything that was drawn before, also without this. */
    public static void separate(Batcher2D batcher)
    {}

    /** What a model in the interface is drawn with: its near parts hide the far ones. */
    public static void depth()
    {}

    /** The state the interface is drawn with, after something that has its own. */
    public static void restoreState()
    {}

    /** @return where the game cuts what is at this place, which does not count the place of its parent */
    public static int clipX(UIContext context, int x)
    {
        return context.globalX(x);
    }

    public static int clipY(UIContext context, int y)
    {
        return context.globalY(y);
    }

    /** What is drawn next is multiplied by this color. */
    public static void color(GuiGraphicsExtractor context, float r, float g, float b, float a)
    {
        context.setColor(r, g, b, a);
    }

    /** Draws a part of a texture. */
    public static void picture(GuiGraphicsExtractor context, Identifier texture, int x, int y, float u, float v, int width, int height, int textureWidth, int textureHeight)
    {
        context.blit(texture, x, y, u, v, width, height, textureWidth, textureHeight);
    }

    public static void sprite(GuiGraphicsExtractor context, TextureAtlasSprite sprite, int x, int y, int width, int height)
    {
        context.blit(x, y, 0, width, height, sprite);
    }
}
