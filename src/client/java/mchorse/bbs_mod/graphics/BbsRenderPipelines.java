package mchorse.bbs_mod.graphics;

import mchorse.bbs_mod.mixin.client.RenderPipelinesInvoker;

import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.pipeline.RenderPipelines.DebugPrimitiveParameters;
import net.minecraft.client.renderer.pipeline.RenderPipelines.EntityParameters;
import net.minecraft.client.renderer.pipeline.RenderPipelines.GuiParameters;
import net.minecraft.client.renderer.pipeline.RenderPipelines.LinesParameters;
import net.minecraft.client.renderer.pipeline.variant.DebugPrimitiveRenderPipelineVariant;
import net.minecraft.client.renderer.pipeline.variant.EntityRenderPipelineVariant;
import net.minecraft.client.renderer.pipeline.variant.GuiRenderPipelineVariant;
import net.minecraft.client.renderer.pipeline.variant.LineRenderPipelineVariant;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;

/**
 * Mod-owned render pipelines and GUI pipeline aliases for Minecraft 26.4.
 * Vanilla no longer exposes {@code RenderPipelines.register}; use {@link #register} instead.
 */
public final class BbsRenderPipelines
{
    public static final RenderPipeline.Snippet DEBUG_FILLED_SNIPPET = RenderPipelines.GLOBALS_SNIPPET;

    public static final RenderPipeline DEBUG_FILLED_BOX = RenderPipelines.debugPrimitive(
        new DebugPrimitiveParameters(DebugPrimitiveRenderPipelineVariant.QUADS, OitStage.DEPTH_BOUNDS)
    );

    public static final RenderPipeline LINES = RenderPipelines.lines(
        new LinesParameters(LineRenderPipelineVariant.TRANSLUCENT, OitStage.DEPTH_BOUNDS)
    );

    public static final RenderPipeline GUI_COLOR = RenderPipelines.gui(
        new GuiParameters(GuiRenderPipelineVariant.DEFAULT)
    );

    public static final RenderPipeline ENTITY_TRANSLUCENT = RenderPipelines.entity(
        new EntityParameters(EntityRenderPipelineVariant.TRANSLUCENT, OitStage.DEPTH_BOUNDS)
    );

    public static final RenderPipeline ENTITY_TRANSLUCENT_CULL = RenderPipelines.entity(
        new EntityParameters(EntityRenderPipelineVariant.TRANSLUCENT_CULL, OitStage.DEPTH_BOUNDS)
    );

    public static final RenderPipeline ENTITY_TRANSLUCENT_EMISSIVE = RenderPipelines.entity(
        new EntityParameters(EntityRenderPipelineVariant.TRANSLUCENT_EMISSIVE, OitStage.DEPTH_BOUNDS)
    );

    public static final RenderPipeline.Snippet ENTITY_SNIPPET = RenderPipelines.GLOBALS_SNIPPET;

    public static final RenderPipeline GLINT = RenderPipelines.GLINT;

    public static final GuiPipeline GUI = GuiPipeline.DEFAULT;
    public static final GuiPipeline GUI_TEXTURED = GuiPipeline.TEXTURED;

    /** Snippet base for custom textured GUI-style pipelines (particles, etc.). */
    public static final RenderPipeline.Snippet GUI_TEXTURED_SNIPPET = RenderPipelines.GLOBALS_SNIPPET;

    private BbsRenderPipelines()
    {}

    public static RenderPassLayout.Subpass colorDepthSubpass()
    {
        return RenderPassLayouts.COLOR_DEPTH.subpass(0);
    }

    public static CompiledRenderPipeline compiled(RenderPipeline pipeline)
    {
        return pipeline == null ? null : RenderSystem.getCompiledPipelineNullable(pipeline, colorDepthSubpass());
    }

    public static RenderPipeline register(RenderPipeline pipeline)
    {
        return RenderPipelinesInvoker.bbs$precompiled(
            pipeline,
            colorDepthSubpass()
        );
    }

    public static GuiPipeline guiPipeline(RenderPipeline pipeline)
    {
        return GuiPipeline.of(() -> pipeline);
    }
}
