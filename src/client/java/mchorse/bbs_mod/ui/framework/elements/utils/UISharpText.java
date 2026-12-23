package mchorse.bbs_mod.ui.framework.elements.utils;

import mchorse.bbs_mod.client.BBSShaders;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.ScreenRect;
import net.minecraft.client.gui.render.state.GlyphGuiElementRenderState;
import net.minecraft.client.gui.render.state.SimpleGuiElementRenderState;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.texture.TextureSetup;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;

/**
 * Sharp-bilinear text hook for fractional UI scales on 1.21.11.
 * {@link #draw} delegates to vanilla {@link DrawContext#drawText}, and {@code GuiRendererMixin}
 * wraps the resulting {@link GlyphGuiElementRenderState} via {@link #wrap} so bitmap glyphs
 * use linear sampling with {@link BBSShaders#uiTextSharpPipeline}.
 */
public final class UISharpText
{
    private UISharpText()
    {}

    static boolean draw(DrawContext context, TextRenderer renderer, String label, float x, float y, int color, boolean shadow)
    {
        return false;
    }

    public static SimpleGuiElementRenderState wrap(GlyphGuiElementRenderState glyph)
    {
        RenderPipeline pipeline = BBSShaders.uiTextSharpPipeline;

        if (glyph == null || pipeline == null || glyph.pipeline().getVertexFormat() != VertexFormats.POSITION_COLOR_TEXTURE_LIGHT)
        {
            return glyph;
        }

        TextureSetup setup = TextureSetup.withLightmap(
            glyph.renderable().textureView(),
            RenderSystem.getSamplerCache().get(FilterMode.LINEAR)
        );

        return new SharpGlyphState(glyph, pipeline, setup);
    }

    private record SharpGlyphState(GlyphGuiElementRenderState delegate, RenderPipeline pipeline, TextureSetup textureSetup) implements SimpleGuiElementRenderState
    {
        @Override
        public void setupVertices(VertexConsumer vertices)
        {
            this.delegate.setupVertices(vertices);
        }

        @Override
        public ScreenRect scissorArea()
        {
            return this.delegate.scissorArea();
        }

        @Override
        public ScreenRect bounds()
        {
            return this.delegate.bounds();
        }
    }
}
