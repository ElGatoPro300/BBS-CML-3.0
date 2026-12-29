package mchorse.bbs_mod.client.rendering.holes;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.graphics.PipelineVariants;
import mchorse.bbs_mod.mixin.client.RenderLayerAccessor;
import mchorse.bbs_mod.mixin.client.RenderSetupAccessor;
import mchorse.bbs_mod.utils.iris.IrisFormPipelines;

import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.util.Identifier;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;

import java.util.IdentityHashMap;
import java.util.Map;

/** The layers whose vertices have no room for the place of the holes, with that room ({@link PlacedFormats}): they draw the very same way. Render thread only. */
public final class PlacedLayer
{
    private static final Map<RenderLayer, RenderLayer> LAYERS = new IdentityHashMap<>();
    private static final Map<RenderPipeline, RenderPipeline> PIPELINES = new IdentityHashMap<>();

    private PlacedLayer()
    {}

    /** @return what to draw with to have the holes of a dissolve, which is the same layer when it can have them already, when it does not need them, or when its program does not take them */
    public static RenderLayer of(RenderLayer layer)
    {
        if (!PlacedFormats.isRoomless(layer.getVertexFormat()) || isOver(layer))
        {
            return layer;
        }

        /* The solid blocks do not leave pixels out */
        RenderLayer placed = LAYERS.computeIfAbsent(layer, (key) -> copy(key == RenderLayers.solid() ? RenderLayers.cutout() : key));

        return HoleBatch.laneOf(placed) == HoleBatch.Lane.HOLED ? placed : layer;
    }

    /** Whether it is only seen where the depth is the same as what was drawn before (a glint): the holes of that left none. */
    private static boolean isOver(RenderLayer layer)
    {
        return layer.getRenderPipeline().getDepthTestFunction() == DepthTestFunction.EQUAL_DEPTH_TEST;
    }

    private static RenderLayer copy(RenderLayer layer)
    {
        RenderSetupAccessor setup = (RenderSetupAccessor) (Object) ((RenderLayerAccessor) layer).bbs$getRenderSetup();

        return RenderLayer.of("bbs_placed_" + layer, RenderSetupAccessor.bbs$create(
            PIPELINES.computeIfAbsent(layer.getRenderPipeline(), PlacedLayer::copy), setup.bbs$getTextures(), setup.bbs$usesLightmap(), setup.bbs$usesOverlay(), setup.bbs$getLayering(),
            setup.bbs$getTarget(), setup.bbs$getTextureTransform(), setup.bbs$getOutlineMode(), layer.hasCrumbling(), layer.isTranslucent(), layer.getExpectedBufferSize()
        ));
    }

    private static RenderPipeline copy(RenderPipeline source)
    {
        RenderPipeline pipeline = RenderPipelines.register(PipelineVariants.copy(source, Identifier.of(BBSMod.MOD_ID, "pipeline/placed_" + PIPELINES.size()))
            .withVertexFormat(PlacedFormats.of(source.getVertexFormat()), source.getVertexFormatMode()).build());

        if (BBSRendering.isIrisLoaded())
        {
            IrisFormPipelines.register(pipeline, source, source.isWriteDepth());
        }

        return pipeline;
    }
}
