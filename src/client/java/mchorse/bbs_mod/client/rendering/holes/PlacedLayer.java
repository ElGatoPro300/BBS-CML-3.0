package mchorse.bbs_mod.client.rendering.holes;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.graphics.PipelineVariants;
import mchorse.bbs_mod.mixin.client.RenderLayerAccessor;
import mchorse.bbs_mod.mixin.client.RenderSetupAccessor;
import mchorse.bbs_mod.utils.iris.IrisFormPipelines;

import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;

import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;

import java.util.IdentityHashMap;
import java.util.Map;

/** The layers whose vertices have no room for the place of the holes, with that room ({@link PlacedFormats}): they draw the very same way. Render thread only. */
public final class PlacedLayer
{
    private static final Map<RenderType, RenderType> LAYERS = new IdentityHashMap<>();
    private static final Map<RenderPipeline, RenderPipeline> PIPELINES = new IdentityHashMap<>();

    private PlacedLayer()
    {}

    /** @return what to draw with to have the holes of a dissolve, which is the same layer when it can have them already, when it does not need them, or when its program does not take them */
    public static RenderType of(RenderType layer)
    {
        if (!PlacedFormats.isRoomless(layer.format()) || isOver(layer))
        {
            return layer;
        }

        /* The solid blocks do not leave pixels out */
        RenderType placed = LAYERS.computeIfAbsent(layer, (key) -> copy(key == RenderTypes.solidMovingBlock() ? RenderTypes.cutoutMovingBlock() : key));

        return HoleBatch.laneOf(placed) == HoleBatch.Lane.HOLED ? placed : layer;
    }

    /** Whether it is only seen where the depth is the same as what was drawn before (a glint): the holes of that left none. */
    private static boolean isOver(RenderType layer)
    {
        DepthStencilState depth = layer.pipeline().getDepthStencilState();

        return depth != null && depth.depthTest() == CompareOp.EQUAL;
    }

    private static RenderType copy(RenderType layer)
    {
        RenderSetupAccessor setup = (RenderSetupAccessor) (Object) ((RenderLayerAccessor) layer).bbs$getRenderSetup();

        return RenderType.create("bbs_placed_" + layer, RenderSetupAccessor.bbs$create(
            PIPELINES.computeIfAbsent(layer.pipeline(), PlacedLayer::copy), null, setup.bbs$getTextures(), setup.bbs$usesLightmap(), setup.bbs$usesOverlay(), setup.bbs$getLayeringTransform(),
            setup.bbs$getTextureTransform(), setup.bbs$getOutlineMode(), setup.bbs$getOutlineTexture(), layer.affectsCrumbling(), layer.sortOnUpload(), layer.forceSolidModelPhase()
        ));
    }

    private static RenderPipeline copy(RenderPipeline source)
    {
        RenderPipeline pipeline = RenderPipelines.register(PipelineVariants.copy(source, Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/placed_" + PIPELINES.size()))
            .withVertexBinding(0, PlacedFormats.of(source.getVertexFormatBinding(0))).withPrimitiveTopology(source.getPrimitiveTopology()).build());

        if (BBSRendering.isIrisLoaded())
        {
            IrisFormPipelines.register(pipeline, source, source.getDepthStencilState() != null && source.getDepthStencilState().writeDepth());
        }

        return pipeline;
    }
}
