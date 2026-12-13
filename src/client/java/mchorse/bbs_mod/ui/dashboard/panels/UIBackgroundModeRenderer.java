package mchorse.bbs_mod.ui.dashboard.panels;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.utils.background.BackgroundImageFit;
import mchorse.bbs_mod.utils.background.BackgroundLayoutMath;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;

/**
 * Renders Gradient, Image, Solid, and World-translucent background modes for {@link UIHomeBackground}.
 */
final class UIBackgroundModeRenderer
{
    private static final float IMAGE_PARALLAX_STRENGTH = 0.04F;

    private UIBackgroundModeRenderer()
    {}

    static int resolveBaseColor(int rawColor, boolean allowTransparency)
    {
        int alpha = (rawColor >>> 24) & 0xFF;
        int rgb = rawColor & Colors.RGB;

        if (!allowTransparency || alpha == 0)
        {
            return Colors.A100 | rgb;
        }

        return rawColor;
    }

    static int resolveVeilRgb(int rawColor)
    {
        int rgb = rawColor & Colors.RGB;

        /* Avoid a blinding solid-white veil if an old settings.json stored default WHITE */
        if (rgb == Colors.RGB)
        {
            return UIHomeBackground.BACKDROP & Colors.RGB;
        }

        return rgb;
    }

    static void renderSolid(UIContext context, Area area)
    {
        int color = resolveBaseColor(BBSSettings.backgroundColor.get(), true);

        context.batcher.box(area.x, area.y, area.ex(), area.ey(), color);
    }

    static void renderWorld(UIContext context, Area area)
    {
        float dim = Math.max(0F, Math.min(0.95F, BBSSettings.getBackgroundDim()));
        int veilRgb = resolveVeilRgb(BBSSettings.backgroundColor.get());
        int veilAlpha = Math.round(dim * 255F);

        Matrix4f mat = context.batcher.getContext().getMatrices().peek().getPositionMatrix();
        BufferBuilder builder = Tessellator.getInstance().getBuffer();
        builder.begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);

        if (veilAlpha > 0)
        {
            int veil = (veilAlpha << 24) | veilRgb;

            pushQuad(builder, mat, area.x, area.y, area.ex(), area.ey(), veil, veil, veil, veil);
        }

        int vignetteH = Math.min(110, area.h / 3);
        int topVignette = (Math.round(Math.min(1F, dim + 0.18F) * 140F) << 24);
        int botVignette = (Math.round(Math.min(1F, dim + 0.22F) * 165F) << 24);

        pushQuad(builder, mat, area.x, area.y, area.ex(), area.y + vignetteH, topVignette, topVignette, 0, 0);
        pushQuad(builder, mat, area.x, area.ey() - vignetteH, area.ex(), area.ey(), 0, 0, botVignette, botVignette);

        RenderSystem.enableBlend();
        RenderSystem.setShader(GameRenderer::getPositionColorProgram);
        BufferRenderer.drawWithGlobalProgram(builder.end());
        context.batcher.getContext().draw();
    }

    static void renderGradient(UIContext context, Area area, float intensity)
    {
        int rawTop = BBSSettings.backgroundColor.get();
        int topRgb = resolveVeilRgb(rawTop);
        int bottomRgb = BBSSettings.backgroundSecondaryColor != null
            ? (BBSSettings.backgroundSecondaryColor.get() & Colors.RGB)
            : 0x1b2338;
        int primaryRgb = BBSSettings.primaryColor.get() & Colors.RGB;

        int tl = Colors.A100 | topRgb;
        int tr = Colors.A100 | BackgroundLayoutMath.blendRgb(topRgb, primaryRgb, 0.12F * Math.min(1.5F, intensity));
        int bl = Colors.A100 | BackgroundLayoutMath.blendRgb(bottomRgb, topRgb, 0.15F);
        int br = Colors.A100 | bottomRgb;

        Matrix4f mat = context.batcher.getContext().getMatrices().peek().getPositionMatrix();
        BufferBuilder builder = Tessellator.getInstance().getBuffer();
        builder.begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);

        pushQuad(builder, mat, area.x, area.y, area.ex(), area.ey(), tl, tr, bl, br);

        int vignetteH = Math.min(140, area.h / 3);

        pushQuad(builder, mat, area.x, area.y, area.ex(), area.y + vignetteH, 0x38000000, 0x38000000, 0, 0);
        pushQuad(builder, mat, area.x, area.ey() - vignetteH, area.ex(), area.ey(), 0, 0, 0x4c000000, 0x4c000000);

        RenderSystem.enableBlend();
        RenderSystem.setShader(GameRenderer::getPositionColorProgram);
        BufferRenderer.drawWithGlobalProgram(builder.end());
        context.batcher.getContext().draw();
    }

    static void renderImage(UIContext context, Area area, float parallaxX, float parallaxY)
    {
        Link imageLink = BBSSettings.backgroundImage.get();
        Texture texture = imageLink != null ? context.render.getTextures().getTexture(imageLink) : null;

        if (texture == null || texture.width <= 0 || texture.height <= 0)
        {
            renderSolid(context, area);

            return;
        }

        BackgroundImageFit fit = BBSSettings.getBackgroundImageFit();
        float parallaxStrength = BBSSettings.isBackgroundParallax() ? IMAGE_PARALLAX_STRENGTH : 0F;

        if (fit == BackgroundImageFit.CONTAIN)
        {
            int letterbox = Colors.A100 | resolveVeilRgb(BBSSettings.backgroundColor.get());

            context.batcher.box(area.x, area.y, area.ex(), area.ey(), letterbox);
        }

        context.batcher.clip(area, context);

        try
        {
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();

            if (fit == BackgroundImageFit.TILE)
            {
                renderTiledImage(context, area, texture, parallaxX, parallaxY, parallaxStrength);
            }
            else
            {
                BackgroundLayoutMath.ImageDrawRect rect = BackgroundLayoutMath.computeImageRect(
                    fit,
                    area.x,
                    area.y,
                    area.w,
                    area.h,
                    texture.width,
                    texture.height,
                    parallaxX,
                    parallaxY,
                    parallaxStrength
                );

                context.batcher.texturedBox(
                    texture,
                    Colors.WHITE,
                    rect.x(),
                    rect.y(),
                    rect.w(),
                    rect.h(),
                    rect.u1(),
                    rect.v1(),
                    rect.u2(),
                    rect.v2(),
                    texture.width,
                    texture.height
                );
            }

            renderImageScrim(context, area);
        }
        finally
        {
            context.batcher.unclip(context);
        }
    }

    private static void renderTiledImage(UIContext context, Area area, Texture texture, float parallaxX, float parallaxY, float parallaxStrength)
    {
        int tileW = Math.max(1, texture.width);
        int tileH = Math.max(1, texture.height);

        float offsetX = ((parallaxX * tileW * parallaxStrength) % tileW + tileW) % tileW;
        float offsetY = ((parallaxY * tileH * parallaxStrength) % tileH + tileH) % tileH;

        float startX = area.x - offsetX;
        float startY = area.y - offsetY;

        RenderSystem.setShaderTexture(0, texture.id);
        RenderSystem.setShader(GameRenderer::getPositionTexColorProgram);

        Matrix4f mat = context.batcher.getContext().getMatrices().peek().getPositionMatrix();
        BufferBuilder builder = Tessellator.getInstance().getBuffer();
        builder.begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE_COLOR);

        for (float y = startY; y < area.ey(); y += tileH)
        {
            for (float x = startX; x < area.ex(); x += tileW)
            {
                builder.vertex(mat, x, y, 0F).texture(0F, 0F).color(Colors.WHITE).next();
                builder.vertex(mat, x, y + tileH, 0F).texture(0F, 1F).color(Colors.WHITE).next();
                builder.vertex(mat, x + tileW, y + tileH, 0F).texture(1F, 1F).color(Colors.WHITE).next();
                builder.vertex(mat, x + tileW, y, 0F).texture(1F, 0F).color(Colors.WHITE).next();
            }
        }

        BufferRenderer.drawWithGlobalProgram(builder.end());
        context.batcher.getContext().draw();
    }

    private static void renderImageScrim(UIContext context, Area area)
    {
        float dim = Math.max(0F, Math.min(0.95F, BBSSettings.getBackgroundDim()));
        int scrimAlpha = Math.round(dim * 255F);
        int scrimRgb = resolveVeilRgb(BBSSettings.backgroundColor.get());

        Matrix4f mat = context.batcher.getContext().getMatrices().peek().getPositionMatrix();
        BufferBuilder builder = Tessellator.getInstance().getBuffer();
        builder.begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);

        if (scrimAlpha > 0)
        {
            int scrim = (scrimAlpha << 24) | scrimRgb;

            pushQuad(builder, mat, area.x, area.y, area.ex(), area.ey(), scrim, scrim, scrim, scrim);
        }

        int vignetteH = Math.min(120, area.h / 3);

        pushQuad(builder, mat, area.x, area.y, area.ex(), area.y + vignetteH, 0x36000000, 0x36000000, 0, 0);
        pushQuad(builder, mat, area.x, area.ey() - vignetteH, area.ex(), area.ey(), 0, 0, 0x48000000, 0x48000000);

        RenderSystem.enableBlend();
        RenderSystem.setShader(GameRenderer::getPositionColorProgram);
        BufferRenderer.drawWithGlobalProgram(builder.end());
        context.batcher.getContext().draw();
    }

    private static void pushQuad(BufferBuilder builder, Matrix4f mat, float x1, float y1, float x2, float y2, int cTL, int cTR, int cBL, int cBR)
    {
        builder.vertex(mat, x1, y1, 0F).color(cTL).next();
        builder.vertex(mat, x1, y2, 0F).color(cBL).next();
        builder.vertex(mat, x2, y2, 0F).color(cBR).next();
        builder.vertex(mat, x2, y1, 0F).color(cTR).next();
    }
}
