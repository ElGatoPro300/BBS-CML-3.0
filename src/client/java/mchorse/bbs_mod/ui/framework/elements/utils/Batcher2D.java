package mchorse.bbs_mod.ui.framework.elements.utils;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.text.RtlAwtTextRenderer;
import mchorse.bbs_mod.text.RtlFontManager;
import mchorse.bbs_mod.text.RtlTextEngine;
import mchorse.bbs_mod.text.render.StyledTextArt;
import mchorse.bbs_mod.text.style.TextLayer;
import mchorse.bbs_mod.text.style.TextStyleFields;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.UIScreenScale;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.gl.ShaderProgramKey;
import net.minecraft.client.gl.ShaderProgramKeys;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;

import java.util.List;
import java.util.function.Supplier;

public class Batcher2D
{
    private static FontRenderer fontRenderer = new FontRenderer();

    private DrawContext context;
    private FontRenderer font;
    private float opacity = 1F;

    public static FontRenderer getDefaultTextRenderer()
    {
        /* The font chosen in the settings draws the whole UI; the game's own one when there is none or it is missing */
        String font = BBSSettings.uiFont == null ? "" : BBSSettings.uiFont.get();
        TextRenderer renderer = null;

        if (!font.isBlank() && BBSModClient.getFonts() != null)
        {
            renderer = BBSModClient.getFonts().getTextRenderer(font, BBSSettings.uiFontSize.get());
        }

        fontRenderer.setRenderer(renderer != null ? renderer : MinecraftClient.getInstance().textRenderer);

        return fontRenderer;
    }

    public Batcher2D(DrawContext context)
    {
        this.context = context;
        this.font = getDefaultTextRenderer();
    }

    public DrawContext getContext()
    {
        return this.context;
    }

    public FontRenderer getFont()
    {
        return this.font;
    }

    public float getOpacity()
    {
        return this.opacity;
    }

    public void setOpacity(float opacity)
    {
        this.opacity = Math.max(0F, Math.min(1F, opacity));
    }

    private int applyOpacity(int color)
    {
        return (color & Colors.RGB) | (Math.round((color >>> 24) * this.opacity) << 24);
    }

    /* Screen space clipping */

    public void clip(Area area, UIContext context)
    {
        this.clip(area.x, area.y, area.w, area.h, context);
    }

    public void clip(int x, int y, int w, int h, UIContext context)
    {
        this.clip(x, y, w, h, context.menu.width, context.menu.height);
    }

    /**
     * Scissor (clip) the screen
     */
    public void clip(int x, int y, int w, int h, int sw, int sh)
    {
        this.context.enableScissor(x, y, x + w, y + h);
    }

    public void unclip(UIContext context)
    {
        this.unclip(context.menu.width, context.menu.height);
    }

    public void unclip(int sw, int sh)
    {
        this.context.disableScissor();
    }

    /* Solid rectangles */

    public void normalizedBox(float x1, float y1, float x2, float y2, int color)
    {
        float temp = x1;

        x1 = Math.min(x1, x2);
        x2 = Math.max(temp, x2);

        temp = y1;

        y1 = Math.min(y1, y2);
        y2 = Math.max(temp, y2);

        this.box(x1, y1, x2, y2, color);
    }

    public void box(float x1, float y1, float x2, float y2, int color)
    {
        this.box(x1, y1, x2 - x1, y2 - y1, color, color, color, color);
    }

    public void box(float x, float y, float w, float h, int color1, int color2, int color3, int color4)
    {
        Matrix4f matrix4f = this.context.getMatrices().peek().getPositionMatrix();
        BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);

        this.fillRect(builder, matrix4f, x, y, w, h, color1, color2, color3, color4);

        RenderSystem.enableBlend();
        RenderSystem.setShader(ShaderProgramKeys.POSITION_COLOR);
        BufferRenderer.drawWithGlobalProgram(builder.end());

        this.context.draw();
    }

    public void fillRect(BufferBuilder builder, Matrix4f matrix4f, float x, float y, float w, float h, int color1, int color2, int color3, int color4)
    {
        color1 = this.applyOpacity(color1);
        color2 = this.applyOpacity(color2);
        color3 = this.applyOpacity(color3);
        color4 = this.applyOpacity(color4);
        /* c1 ---- c2
         * |        |
         * c3 ---- c4 */
        builder.vertex(matrix4f, x, y, 0).color(color1);
        builder.vertex(matrix4f, x, y + h, 0).color(color3);
        builder.vertex(matrix4f, x + w, y + h, 0).color(color4);
        builder.vertex(matrix4f, x + w, y, 0).color(color2);
    }

    public void dropShadow(int left, int top, int right, int bottom, int offset, int opaque, int shadow)
    {
        opaque = this.applyOpacity(opaque);
        shadow = this.applyOpacity(shadow);
        left -= offset;
        top -= offset;
        right += offset;
        bottom += offset;

        Matrix4f matrix4f = this.context.getMatrices().peek().getPositionMatrix();
        BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);

        /* Draw opaque part */
        builder.vertex(matrix4f, left + offset, top + offset, 0).color(opaque);
        builder.vertex(matrix4f,left + offset, bottom - offset, 0).color(opaque);
        builder.vertex(matrix4f, right - offset, bottom - offset, 0).color(opaque);
        builder.vertex(matrix4f, right - offset, top + offset, 0).color(opaque);

        /* Draw top shadow */
        builder.vertex(matrix4f, left, top, 0).color(shadow);
        builder.vertex(matrix4f,left + offset, top + offset, 0).color(opaque);
        builder.vertex(matrix4f, right - offset, top + offset, 0).color(opaque);
        builder.vertex(matrix4f, right, top, 0).color(shadow);

        /* Draw bottom shadow */
        builder.vertex(matrix4f, left + offset, bottom - offset, 0).color(opaque);
        builder.vertex(matrix4f,left, bottom, 0).color(shadow);
        builder.vertex(matrix4f, right, bottom, 0).color(shadow);
        builder.vertex(matrix4f, right - offset, bottom - offset, 0).color(opaque);

        /* Draw left shadow */
        builder.vertex(matrix4f, left, top, 0).color(shadow);
        builder.vertex(matrix4f, left, bottom, 0).color(shadow);
        builder.vertex(matrix4f, left + offset, bottom - offset, 0).color(opaque);
        builder.vertex(matrix4f,left + offset, top + offset, 0).color(opaque);

        /* Draw right shadow */
        builder.vertex(matrix4f, right - offset, top + offset, 0).color(opaque);
        builder.vertex(matrix4f, right - offset, bottom - offset, 0).color(opaque);
        builder.vertex(matrix4f, right, bottom, 0).color(shadow);
        builder.vertex(matrix4f,right, top, 0).color(shadow);

        RenderSystem.enableBlend();
        RenderSystem.setShader(ShaderProgramKeys.POSITION_COLOR);
        BufferRenderer.drawWithGlobalProgram(builder.end());
    }

    /* Gradients */

    public void gradientHBox(float x1, float y1, float x2, float y2, int leftColor, int rightColor)
    {
        this.box(x1, y1, x2 - x1, y2 - y1, leftColor, rightColor, leftColor, rightColor);
    }

    public void gradientVBox(float x1, float y1, float x2, float y2, int topColor, int bottomColor)
    {
        this.box(x1, y1, x2 - x1, y2 - y1, topColor, topColor, bottomColor, bottomColor);
    }

    public void dropCircleShadow(int x, int y, int radius, int segments, int opaque, int shadow)
    {
        opaque = this.applyOpacity(opaque);
        shadow = this.applyOpacity(shadow);
        Matrix4f matrix4f = this.context.getMatrices().peek().getPositionMatrix();

        RenderSystem.enableBlend();
        RenderSystem.setShader(ShaderProgramKeys.POSITION_COLOR);

        BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLE_FAN, VertexFormats.POSITION_COLOR);
        builder.vertex(matrix4f, x, y, 0F).color(opaque);

        for (int i = 0; i <= segments; i ++)
        {
            double a = i / (double) segments * Math.PI * 2 - Math.PI / 2;

            builder.vertex(matrix4f, (float) (x - Math.cos(a) * radius), (float) (y + Math.sin(a) * radius), 0F).color(shadow);
        }

        BufferRenderer.drawWithGlobalProgram(builder.end());
    }

    public void dropCircleShadow(int x, int y, int radius, int offset, int segments, int opaque, int shadow)
    {
        if (offset >= radius)
        {
            this.dropCircleShadow(x, y, radius, segments, opaque, shadow);

            return;
        }

        opaque = this.applyOpacity(opaque);
        shadow = this.applyOpacity(shadow);
        Matrix4f matrix4f = this.context.getMatrices().peek().getPositionMatrix();

        RenderSystem.enableBlend();
        RenderSystem.setShader(ShaderProgramKeys.POSITION_COLOR);

        /* Draw opaque base */
        BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLE_FAN, VertexFormats.POSITION_COLOR);
        builder.vertex(matrix4f, x, y, 0F).color(opaque);

        for (int i = 0; i <= segments; i ++)
        {
            double a = i / (double) segments * Math.PI * 2 - Math.PI / 2;

            builder.vertex(matrix4f, (int) (x - Math.cos(a) * offset), (int) (y + Math.sin(a) * offset), 0F).color(opaque);
        }

        BufferRenderer.drawWithGlobalProgram(builder.end());

        /* Draw outer shadow */
        builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR);

        for (int i = 0; i < segments; i ++)
        {
            double alpha1 = i / (double) segments * Math.PI * 2 - Math.PI / 2;
            double alpha2 = (i + 1) / (double) segments * Math.PI * 2 - Math.PI / 2;

            builder.vertex(matrix4f, (float) (x - Math.cos(alpha2) * offset), (float) (y + Math.sin(alpha2) * offset), 0F).color(opaque);
            builder.vertex(matrix4f, (float) (x - Math.cos(alpha1) * offset), (float) (y + Math.sin(alpha1) * offset), 0F).color(opaque);
            builder.vertex(matrix4f, (float) (x - Math.cos(alpha1) * radius), (float) (y + Math.sin(alpha1) * radius), 0F).color(shadow);
            builder.vertex(matrix4f, (float) (x - Math.cos(alpha2) * offset), (float) (y + Math.sin(alpha2) * offset), 0F).color(opaque);
            builder.vertex(matrix4f, (float) (x - Math.cos(alpha1) * radius), (float) (y + Math.sin(alpha1) * radius), 0F).color(shadow);
            builder.vertex(matrix4f, (float) (x - Math.cos(alpha2) * radius), (float) (y + Math.sin(alpha2) * radius), 0F).color(shadow);
        }

        BufferRenderer.drawWithGlobalProgram(builder.end());
    }

    /* Outline methods */

    public void outlineCenter(float x, float y, float offset, int color)
    {
        this.outlineCenter(x, y, offset, color, 1);
    }

    public void outlineCenter(float x, float y, float offset, int color, int border)
    {
        this.outline(x - offset, y - offset, x + offset, y + offset, color, border);
    }

    public void outline(float x1, float y1, float x2, float y2, int color)
    {
        this.outline(x1, y1, x2, y2, color, 1);
    }

    /**
     * Draw rectangle outline with given border.
     */
    public void outline(float x1, float y1, float x2, float y2, int color, int border)
    {
        this.box(x1, y1, x1 + border, y2, color);
        this.box(x2 - border, y1, x2, y2, color);
        this.box(x1 + border, y1, x2 - border, y1 + border, color);
        this.box(x1 + border, y2 - border, x2 - border, y2, color);
    }

    /* Icon */

    public void icon(Icon icon, float x, float y)
    {
        this.icon(icon, Colors.WHITE, x, y);
    }

    public void icon(Icon icon, int color, float x, float y)
    {
        this.icon(icon, color, x, y, 0F, 0F);
    }

    public void icon(Icon icon, float x, float y, float ax, float ay)
    {
        this.icon(icon, Colors.WHITE, x, y, ax, ay);
    }

    public void icon(Icon icon, int color, float x, float y, float ax, float ay)
    {
        this.icon(icon, color, x, y, icon.w, icon.h, ax, ay);
    }

    public void icon(Icon icon, float x, float y, int w, int h)
    {
        this.icon(icon, Colors.WHITE, x, y, w, h, 0F, 0F);
    }

    public void icon(Icon icon, int color, float x, float y, int w, int h)
    {
        this.icon(icon, color, x, y, w, h, 0F, 0F);
    }

    public void icon(Icon icon, int color, float x, float y, int w, int h, float ax, float ay)
    {
        if (icon.texture == null)
        {
            return;
        }

        x -= w * ax;
        y -= h * ay;

        Texture texture = BBSModClient.getTextures().getTexture(icon.texture);

        if (UIScreenScale.isFractional() && BBSShaders.getUiSharpBilinear() != null)
        {
            this.sharpTexturedBox(texture, color, x, y, w, h, icon.x, icon.y, icon.x + icon.w, icon.y + icon.h, icon.textureW, icon.textureH);
        }
        else
        {
            this.texturedBox(texture, color, x, y, w, h, icon.x, icon.y, icon.x + icon.w, icon.y + icon.h, icon.textureW, icon.textureH);
        }
    }

    private void sharpTexturedBox(Texture texture, int color, float x, float y, float w, float h, float u1, float v1, float u2, float v2, int textureW, int textureH)
    {
        RenderSystem.setShaderTexture(0, texture.id);
        RenderSystem.bindTexture(texture.id);

        int prevMin = GL11.glGetTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER);
        int prevMag = GL11.glGetTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER);

        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);

        try
        {
            this.texturedBox(BBSShaders::getUiSharpBilinear, texture.id, color, x, y, w, h, u1, v1, u2, v2, textureW, textureH);
        }
        finally
        {
            RenderSystem.bindTexture(texture.id);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, prevMin);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, prevMag);
        }
    }

    public void iconArea(Icon icon, float x, float y, float w, float h)
    {
        this.iconArea(icon, Colors.WHITE, x, y, w, h);
    }

    public void iconArea(Icon icon, int color, float x, float y, float w, float h)
    {
        this.texturedArea(BBSModClient.getTextures().getTexture(icon.texture), color, x, y, w, h, icon.x, icon.y, icon.w, icon.h, icon.textureW, icon.textureH);
    }

    public void outlinedIcon(Icon icon, float x, float y, float ax, float ay)
    {
        this.outlinedIcon(icon, x, y, Colors.WHITE, ax, ay);
    }

    /**
     * Draw an icon with a black outline.
     */
    public void outlinedIcon(Icon icon, float x, float y, int color, float ax, float ay)
    {
        this.icon(icon, Colors.A100, x - 1, y, ax, ay);
        this.icon(icon, Colors.A100, x + 1, y, ax, ay);
        this.icon(icon, Colors.A100, x, y - 1, ax, ay);
        this.icon(icon, Colors.A100, x, y + 1, ax, ay);
        this.icon(icon, color, x, y, ax, ay);
    }

    /* Textured box */

    public void fullTexturedBox(Texture texture, float x, float y, float w, float h)
    {
        this.fullTexturedBox(texture, Colors.WHITE, x, y, w, h);
    }

    public void fullTexturedBox(Texture texture, int color, float x, float y, float w, float h)
    {
        this.texturedBox(texture, color, x, y, w, h, 0, 0, w, h, (int) w, (int) h);
    }

    public void texturedBox(Texture texture, int color, float x, float y, float w, float h, float u1, float v1, float u2, float v2)
    {
        this.texturedBox(texture, color, x, y, w, h, u1, v1, u2, v2, texture.width, texture.height);
    }

    public void texturedBox(Texture texture, int color, float x, float y, float w, float h, float u, float v)
    {
        this.texturedBox(texture, color, x, y, w, h, u, v, u + w, v + h, texture.width, texture.height);
    }

    public void texturedBox(Texture texture, int color, float x, float y, float w, float h, float u1, float v1, float u2, float v2, int textureW, int textureH)
    {
        RenderSystem.setShaderTexture(0, texture.id);

        Matrix4f matrix = this.context.getMatrices().peek().getPositionMatrix();

        RenderSystem.setShader(ShaderProgramKeys.POSITION_TEX_COLOR);

        BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_TEXTURE_COLOR);
        this.fillTexturedBox(builder, matrix, color, x, y, w, h, u1, v1, u2, v2, textureW, textureH);

        BufferRenderer.drawWithGlobalProgram(builder.end());
    }

    public void texturedBox(int texture, int color, float x, float y, float w, float h, float u1, float v1, float u2, float v2, int textureW, int textureH)
    {
        this.texturedBox(ShaderProgramKeys.POSITION_TEX_COLOR, texture, color, x, y, w, h, u1, v1, u2, v2, textureW, textureH);
    }

    public void texturedBox(ShaderProgramKey shader, int texture, int color, float x, float y, float w, float h, float u1, float v1, float u2, float v2, int textureW, int textureH)
    {
        RenderSystem.setShaderTexture(0, texture);

        Matrix4f matrix = this.context.getMatrices().peek().getPositionMatrix();

        RenderSystem.setShader(shader);

        BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_TEXTURE_COLOR);
        this.fillTexturedBox(builder, matrix, color, x, y, w, h, u1, v1, u2, v2, textureW, textureH);

        BufferRenderer.drawWithGlobalProgram(builder.end());
    }

    public void texturedBox(ShaderProgram shader, int texture, int color, float x, float y, float w, float h, float u1, float v1, float u2, float v2, int textureW, int textureH)
    {
        RenderSystem.setShaderTexture(0, texture);

        Matrix4f matrix = this.context.getMatrices().peek().getPositionMatrix();

        RenderSystem.setShader(shader);

        BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_TEXTURE_COLOR);
        this.fillTexturedBox(builder, matrix, color, x, y, w, h, u1, v1, u2, v2, textureW, textureH);

        BufferRenderer.drawWithGlobalProgram(builder.end());
    }

    public void texturedBox(Supplier<ShaderProgram> shader, int texture, int color, float x, float y, float w, float h, float u1, float v1, float u2, float v2, int textureW, int textureH)
    {
        if (shader != null && shader.get() != null)
        {
            this.texturedBox(shader.get(), texture, color, x, y, w, h, u1, v1, u2, v2, textureW, textureH);
        }
    }

    private void fillTexturedBox(BufferBuilder builder, Matrix4f matrix, int color, float x, float y, float w, float h, float u1, float v1, float u2, float v2, int textureW, int textureH)
    {
        color = this.applyOpacity(color);
        builder.vertex(matrix, x, y + h, 0F).texture(u1 / (float) textureW, v2 / (float) textureH).color(color);
        builder.vertex(matrix, x + w, y + h, 0F).texture(u2 / (float) textureW, v2 / (float) textureH).color(color);
        builder.vertex(matrix, x + w, y, 0F).texture(u2 / (float) textureW, v1 / (float) textureH).color(color);
        builder.vertex(matrix, x, y + h, 0F).texture(u1 / (float) textureW, v2 / (float) textureH).color(color);
        builder.vertex(matrix, x + w, y, 0F).texture(u2 / (float) textureW, v1 / (float) textureH).color(color);
        builder.vertex(matrix, x, y, 0F).texture(u1 / (float) textureW, v1 / (float) textureH).color(color);
    }

    /* Repeatable textured box */

    public void texturedArea(Texture texture, int color, float x, float y, float w, float h, float u, float v, float tileW, float tileH, int tw, int th)
    {
        if (!(w > 0F) || !(h > 0F) || !(tileW > 0F) || !(tileH > 0F))
        {
            return;
        }

        int countX = (int) (((w - 1) / tileW) + 1);
        int countY = (int) (((h - 1) / tileH) + 1);
        if (countX <= 0 || countY <= 0)
        {
            return;
        }
        float fillerX = w - (countX - 1) * tileW;
        float fillerY = h - (countY - 1) * tileH;

        Matrix4f matrix = this.context.getMatrices().peek().getPositionMatrix();

        RenderSystem.setShader(ShaderProgramKeys.POSITION_TEX_COLOR);
        RenderSystem.setShaderTexture(0, texture.id);

        BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_TEXTURE_COLOR);

        for (int i = 0, c = countX * countY; i < c; i ++)
        {
            float ix = i % countX;
            float iy = i / countX;
            float xx = x + ix * tileW;
            float yy = y + iy * tileH;
            float xw = ix == countX - 1 ? fillerX : tileW;
            float yh = iy == countY - 1 ? fillerY : tileH;

            this.fillTexturedBox(builder, matrix, color, xx, yy, xw, yh, u, v, u + xw, v + yh, tw, th);
        }

        BufferRenderer.drawWithGlobalProgram(builder.end());
    }

    /* Text with default font */

    public void text(String label, float x, float y, int color)
    {
        this.text(label, x, y, color, false);
    }

    public void text(String label, float x, float y)
    {
        this.text(label, x, y, Colors.WHITE, false);
    }

    public void textShadow(String label, float x, float y)
    {
        this.text(label, x, y, Colors.WHITE, true);
    }

    public void textShadow(String label, float x, float y, int color)
    {
        this.text(label, x, y, color, true);
    }

    public void textShadow(FontRenderer font, String label, float x, float y, int color)
    {
        this.text(font, label, x, y, color, true);
    }

    public void text(String label, float x, float y, int color, boolean shadow)
    {
        this.text(this.font, label, x, y, color, shadow);
    }

    public void text(FontRenderer font, String label, float x, float y, int color, boolean shadow)
    {
        /* Minecraft treats near-zero text alpha as opaque, so skip those glyphs. */
        color = this.applyOpacity(color);
        if ((color >>> 24) < 4)
        {
            return;
        }

        FontRenderer target = font == null ? this.font : font;

        if (RtlTextEngine.isActive())
        {
            RtlFontManager.ensureLoaded();

            if (RtlAwtTextRenderer.draw(this, label, x, y, color, shadow))
            {
                return;
            }
        }

        if (UISharpText.draw(this.context, target.getRenderer(), label, (int) x, (int) y, color, shadow))
        {
            return;
        }

        this.context.drawText(target.getRenderer(), label, (int) x, (int) y, color, shadow);
        this.context.draw();

        RenderSystem.depthFunc(GL11.GL_ALWAYS);
    }

    /** Draws letters that were placed one by one. */
    public void text(StyledTextArt art, float x, float y, int color, float brightness)
    {
        Matrix4f matrix = this.context.getMatrices().peek().getPositionMatrix();

        this.context.draw((consumers) -> art.draw(x, y, this.applyOpacity(color), brightness, matrix, consumers, LightmapTextureManager.MAX_LIGHT_COORDINATE));

        RenderSystem.depthFunc(GL11.GL_ALWAYS);
    }

    /** Draws the letters with the gradient of their style, if they have one. */
    public void textFill(StyledTextArt art, float x, float y, int color)
    {
        int gradient = this.applyOpacity(art.getStyle().get(TextStyleFields.GRADIENT_COLOR).getARGBColor());

        this.context.draw((consumers) -> art.drawFill(x, y, this.applyOpacity(color), gradient, this.context.getMatrices().peek().getPositionMatrix(), consumers, LightmapTextureManager.MAX_LIGHT_COORDINATE));

        RenderSystem.depthFunc(GL11.GL_ALWAYS);
    }

    /** Draws a stroke or a shadow of the letters. */
    public void textLayer(StyledTextArt art, float x, float y, TextLayer layer)
    {
        int color = this.applyOpacity(layer.color().getARGBColor());

        this.context.draw((consumers) -> art.drawLayer(x, y, layer, color, this.context.getMatrices().peek().getPositionMatrix(), consumers, LightmapTextureManager.MAX_LIGHT_COORDINATE));

        RenderSystem.depthFunc(GL11.GL_ALWAYS);
    }

    /** @param quads the x and y of the corners of each one: top right, top left, bottom left, bottom right */
    public void quads(List<float[]> quads, int color)
    {
        if (quads.isEmpty())
        {
            return;
        }

        Matrix4f matrix = this.context.getMatrices().peek().getPositionMatrix();
        BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);
        int argb = this.applyOpacity(color);

        for (float[] quad : quads)
        {
            for (int i = 0; i < quad.length; i += 2)
            {
                builder.vertex(matrix, quad[i], quad[i + 1], 0F).color(argb);
            }
        }

        RenderSystem.enableBlend();
        RenderSystem.setShader(ShaderProgramKeys.POSITION_COLOR);
        BufferRenderer.drawWithGlobalProgram(builder.end());
    }

    /* Text helpers */

    public int wallText(String text, int x, int y, int color, int width)
    {
        return this.wallText(text, x, y, color, width, 12);
    }

    public int wallText(String text, int x, int y, int color, int width, int lineHeight)
    {
        return this.wallText(text, x, y, color, width, lineHeight, 0F, 0F);
    }

    public int wallText(String text, int x, int y, int color, int width, int lineHeight, float ax, float ay)
    {
        List<String> list = this.font.wrap(text, width);
        int h = (lineHeight * (list.size() - 1)) + this.font.getHeight();

        y -= h * ay;

        for (String string : list)
        {
            this.text(string.toString(), (int) (x + (width - this.font.getWidth(string)) * ax), y, color, true);

            y += lineHeight;
        }

        return h;
    }

    public void textCard(String text, float x, float y)
    {
        this.textCard(text, x, y, Colors.WHITE, Colors.A50);
    }

    /**
     * In this context, text card is a text with some background behind it
     */
    public void textCard(String text, float x, float y, int color, int background)
    {
        this.textCard(text, x, y, color, background, 3);
    }

    public void textCard(String text, float x, float y, int color, int background, float offset)
    {
        this.textCard(text, x, y, color, background, offset, true);
    }

    public void textCard(String text, float x, float y, int color, int background, float offset, boolean shadow)
    {
        int a = background >> 24 & 0xff;

        if (a != 0)
        {
            this.box(x - offset, y - offset, x + this.font.getWidth(text) + offset - 1, y + this.font.getHeight() + offset, background);
        }

        this.text(text, x, y, color, shadow);
    }

    public void flush()
    {
        this.context.draw();
    }
    public void highlight(Area area, Direction edge)
    {
        this.highlight(area, edge, BBSSettings.primaryColor.get());
    }

    public void highlight(Area area, Direction edge, int color)
    {
        int bar = Colors.setA(color, 1F);
        int near = Colors.setA(color, 0.35F);
        int far = Colors.setA(color, 0F);
        int t = 2;

        switch (edge)
        {
            case TOP:
                this.box(area.x, area.y, area.ex(), area.y + t, bar);
                this.gradientVBox(area.x, area.y + t, area.ex(), area.ey(), near, far);
                break;
            case BOTTOM:
                this.box(area.x, area.ey() - t, area.ex(), area.ey(), bar);
                this.gradientVBox(area.x, area.y, area.ex(), area.ey() - t, far, near);
                break;
            case LEFT:
                this.box(area.x, area.y, area.x + t, area.ey(), bar);
                this.gradientHBox(area.x + t, area.y, area.ex(), area.ey(), near, far);
                break;
            case RIGHT:
                this.box(area.ex() - t, area.y, area.ex(), area.ey(), bar);
                this.gradientHBox(area.x, area.y, area.ex() - t, area.ey(), far, near);
                break;
        }
    }


}
