package mchorse.bbs_mod.ui.framework.elements.utils;

import mchorse.bbs_mod.client.BBSPrograms;
import mchorse.bbs_mod.client.renderer.LightTexture;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.mixin.client.RenderLayerMultiPhaseAccessor;
import mchorse.bbs_mod.mixin.client.RenderLayerParametersAccessor;
import mchorse.bbs_mod.mixin.client.RenderPhaseTextureInvoker;
import mchorse.bbs_mod.platform.GuiDraws;
import mchorse.bbs_mod.platform.GuiMatrices;
import mchorse.bbs_mod.platform.LayerStates;
import mchorse.bbs_mod.ui.framework.UIScreenScale;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;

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
    private static final Map<Identifier, RenderType> LAYERS = new HashMap<>();

    private UISharpText()
    {}

    static boolean draw(GuiGraphicsExtractor context, Font renderer, String label, float x, float y, int color, boolean shadow)
    {
        if (renderer == null || BBSPrograms.getUiTextSharp() == null || !UIScreenScale.isFractional())
        {
            return false;
        }

        boolean prevDepthTest = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        int prevDepthFunc = GL11.glGetInteger(GL11.GL_DEPTH_FUNC);
        boolean prevDepthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);

        try
        {
            GuiDraws.special(context, (consumers) ->
            {
                MultiBufferSource wrapped = (layer) -> consumers.getBuffer(sharpLayerOf(layer));

                renderer.drawInBatch(
                    label,
                    x,
                    y,
                    color,
                    shadow,
                    GuiMatrices.matrix(context),
                    wrapped,
                    Font.DisplayMode.NORMAL,
                    0,
                    LightTexture.FULL_BRIGHT
                );
            });
        }
        finally
        {
            if (prevDepthTest)
            {
                GlState.enableDepthTest();
            }
            else
            {
                GlState.disableDepthTest();
            }

            GlState.depthFunc(prevDepthFunc);
            GlState.depthMask(prevDepthMask);
        }

        return true;
    }

    private static RenderType sharpLayerOf(RenderType layer)
    {
        if (layer == null || layer.format() != DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP)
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

    private static Optional<Identifier> textureIdOf(RenderType layer)
    {
        if (!((Object) layer instanceof RenderLayerMultiPhaseAccessor multiPhase))
        {
            return Optional.empty();
        }

        RenderType.CompositeState phases = multiPhase.bbs$phases();

        if (phases == null)
        {
            return Optional.empty();
        }

        Object texture = ((RenderLayerParametersAccessor) (Object) phases).bbs$texture();

        return texture instanceof RenderPhaseTextureInvoker invoker ? invoker.bbs$id() : Optional.empty();
    }

    private static RenderType buildLayer(Identifier texture)
    {
        RenderType.CompositeState parameters = RenderType.CompositeState.builder()
            .setShaderState(LayerStates.program(BBSPrograms::getUiTextSharp))
            .setTextureState(LayerStates.texture(texture, true))
            .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
            .setDepthTestState(RenderStateShard.NO_DEPTH_TEST)
            .setWriteMaskState(RenderStateShard.COLOR_WRITE)
            .setLightmapState(RenderStateShard.LIGHTMAP)
            .createCompositeState(false);

        return RenderType.create(
            "bbs_ui_text_sharp",
            DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP,
            VertexFormat.Mode.QUADS,
            786432,
            false,
            false,
            parameters
        );
    }
}
