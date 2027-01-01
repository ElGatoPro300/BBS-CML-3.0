package mchorse.bbs_mod.ui.framework.elements.utils;

import mchorse.bbs_mod.client.BBSShaders;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.state.gui.GlyphRenderState;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;

/**
 * Sharp-bilinear text hook for fractional UI scales on 1.21.11.
 * {@link #draw} delegates to vanilla {@link GuiGraphicsExtractor#drawString}, and {@code GuiRendererMixin}
 * wraps the resulting {@link GlyphRenderState} via {@link #wrap} so bitmap glyphs
 * use linear sampling with {@link BBSShaders#uiTextSharpPipeline}.
 */
public final class UISharpText
{
    private UISharpText()
    {}

    static boolean draw(GuiGraphicsExtractor context, Font renderer, String label, float x, float y, int color, boolean shadow)
    {
        return false;
    }

    public static GuiElementRenderState wrap(GlyphRenderState glyph)
    {
        RenderPipeline pipeline = BBSShaders.uiTextSharpPipeline;

        if (glyph == null || pipeline == null || glyph.pipeline().getVertexFormat() != DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP)
        {
            return glyph;
        }

        TextureSetup setup = TextureSetup.singleTextureWithLightmap(
            glyph.renderable().textureView(),
            RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR)
        );

        return new SharpGlyphState(glyph, pipeline, setup);
    }

    private record SharpGlyphState(GlyphRenderState delegate, RenderPipeline pipeline, TextureSetup textureSetup) implements GuiElementRenderState
    {
        @Override
        public void buildVertices(VertexConsumer vertices)
        {
            this.delegate.buildVertices(vertices);
        }

        @Override
        public ScreenRectangle scissorArea()
        {
            return this.delegate.scissorArea();
        }

        @Override
        public ScreenRectangle bounds()
        {
            return this.delegate.bounds();
        }
    }
}
