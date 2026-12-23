package mchorse.bbs_mod.ui.framework.elements.utils;

import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.mixin.client.RenderLayerMultiPhaseAccessor;
import mchorse.bbs_mod.mixin.client.RenderLayerParametersAccessor;
import mchorse.bbs_mod.mixin.client.RenderPhaseTextureInvoker;
import mchorse.bbs_mod.ui.framework.UIScreenScale;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderPhase;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;
import net.minecraft.util.TriState;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Renders Minecraft's default bitmap font with a sharp-bilinear shader when the BBS
 * UI scale is fractional, preventing uneven stroke widths without blurring glyphs.
 */
final class UISharpText
{
    private static final Map<Identifier, RenderLayer> LAYERS = new HashMap<>();

    private UISharpText()
    {}

    static boolean draw(DrawContext context, TextRenderer renderer, String label, float x, float y, int color, boolean shadow)
    {
        if (renderer == null || BBSShaders.getUiTextSharp() == null || !UIScreenScale.isFractional())
        {
            return false;
        }

        boolean prevDepthTest = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        int prevDepthFunc = GL11.glGetInteger(GL11.GL_DEPTH_FUNC);
        boolean prevDepthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);

        try
        {
            context.draw((consumers) ->
            {
                VertexConsumerProvider wrapped = (layer) -> consumers.getBuffer(sharpLayerOf(layer));

                renderer.draw(
                    label,
                    x,
                    y,
                    color,
                    shadow,
                    context.getMatrices().peek().getPositionMatrix(),
                    wrapped,
                    TextRenderer.TextLayerType.NORMAL,
                    0,
                    LightmapTextureManager.MAX_LIGHT_COORDINATE
                );
            });
        }
        finally
        {
            if (prevDepthTest)
            {
                RenderSystem.enableDepthTest();
            }
            else
            {
                RenderSystem.disableDepthTest();
            }

            RenderSystem.depthFunc(prevDepthFunc);
            RenderSystem.depthMask(prevDepthMask);
        }

        return true;
    }

    private static RenderLayer sharpLayerOf(RenderLayer layer)
    {
        if (layer == null || layer.getVertexFormat() != VertexFormats.POSITION_COLOR_TEXTURE_LIGHT)
        {
            return layer;
        }

        Optional<Identifier> id = textureIdOf(layer);

        if (id.isEmpty())
        {
            return layer;
        }

        return LAYERS.computeIfAbsent(id.get(), UISharpText::buildLayer);
    }

    private static Optional<Identifier> textureIdOf(RenderLayer layer)
    {
        if (!((Object) layer instanceof RenderLayerMultiPhaseAccessor multiPhase))
        {
            return Optional.empty();
        }

        RenderLayer.MultiPhaseParameters phases = multiPhase.bbs$phases();

        if (phases == null)
        {
            return Optional.empty();
        }

        Object texture = ((RenderLayerParametersAccessor) (Object) phases).bbs$texture();

        return texture instanceof RenderPhaseTextureInvoker invoker ? invoker.bbs$id() : Optional.empty();
    }

    private static RenderLayer buildLayer(Identifier texture)
    {
        RenderLayer.MultiPhaseParameters parameters = RenderLayer.MultiPhaseParameters.builder()
            .program(new RenderPhase.ShaderProgram(BBSShaders.UI_TEXT_SHARP_KEY))
            .texture(new RenderPhase.Texture(texture, TriState.TRUE, false))
            .transparency(RenderPhase.TRANSLUCENT_TRANSPARENCY)
            .depthTest(RenderPhase.ALWAYS_DEPTH_TEST)
            .writeMaskState(RenderPhase.COLOR_MASK)
            .lightmap(RenderPhase.ENABLE_LIGHTMAP)
            .build(false);

        return RenderLayer.of(
            "bbs_ui_text_sharp",
            VertexFormats.POSITION_COLOR_TEXTURE_LIGHT,
            VertexFormat.DrawMode.QUADS,
            786432,
            false,
            false,
            parameters
        );
    }
}
