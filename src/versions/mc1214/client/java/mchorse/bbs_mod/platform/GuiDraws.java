package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.Identifier;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;

import java.util.function.Consumer;

/** What the interface does with the drawing of the game. */
public final class GuiDraws
{
    private GuiDraws()
    {}

    /** Draws into the buffers of the context, and sends what was written. */
    public static void special(GuiGraphicsExtractor context, Consumer<MultiBufferSource> draw)
    {
        context.drawSpecial(draw::accept);
    }

    /** Draws what the interface still holds, so what comes next goes over it. */
    public static void flush(GuiGraphicsExtractor context)
    {
        context.flush();
    }

    /** Makes what is drawn next go over everything that was drawn before, however far forward it was. */
    public static void separate(Batcher2D batcher)
    {
        batcher.flush();
        DepthConvention.clearDepth();
    }

    /** What a model in the interface is drawn with: its near parts hide the far ones. */
    public static void depth()
    {
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
    }

    /** The state the interface is drawn with, after something that has its own. */
    public static void restoreState()
    {
        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
        RenderSystem.colorMask(true, true, true, true);
        RenderSystem.depthMask(true);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.depthFunc(GL11.GL_ALWAYS);
        GL11.glPolygonOffset(0F, 0F);
        GL11.glDisable(GL11.GL_POLYGON_OFFSET_FILL);
    }

    /** @return where the game cuts what is at this place, which already counts the place of its parent */
    public static int clipX(UIContext context, int x)
    {
        return x;
    }

    public static int clipY(UIContext context, int y)
    {
        return y;
    }

    /** What is drawn next is multiplied by this color. */
    public static void color(GuiGraphicsExtractor context, float r, float g, float b, float a)
    {
        context.flush();
        RenderSystem.setShaderColor(r, g, b, a);
    }

    /** Draws a part of a texture. */
    public static void picture(GuiGraphicsExtractor context, Identifier texture, int x, int y, float u, float v, int width, int height, int textureWidth, int textureHeight)
    {
        context.blit(RenderType::guiTextured, texture, x, y, u, v, width, height, textureWidth, textureHeight);
    }

    public static void sprite(GuiGraphicsExtractor context, TextureAtlasSprite sprite, int x, int y, int width, int height)
    {
        context.blitSprite(RenderType::guiTextured, sprite, x, y, width, height);
    }
}
