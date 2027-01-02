package mchorse.bbs_mod.graphics;

import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.RenderPipelines.DebugPrimitiveParameters;
import net.minecraft.client.renderer.RenderPipelines.EntityParameters;
import net.minecraft.client.renderer.RenderPipelines.GuiParameters;
import net.minecraft.client.renderer.RenderPipelines.ItemParameters;
import net.minecraft.client.renderer.RenderPipelines.LinesParameters;
import net.minecraft.client.renderer.RenderPipelines.TextParameters;
import net.minecraft.client.renderer.pipeline.variant.DebugPrimitiveRenderPipelineVariant;
import net.minecraft.client.renderer.pipeline.variant.EntityRenderPipelineVariant;
import net.minecraft.client.renderer.pipeline.variant.GuiRenderPipelineVariant;
import net.minecraft.client.renderer.pipeline.variant.ItemRenderPipelineVariant;
import net.minecraft.client.renderer.pipeline.variant.LineRenderPipelineVariant;
import net.minecraft.client.renderer.pipeline.variant.TextRenderPipelineVariant;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;

/**
 * Mod-owned render pipelines and GUI pipeline aliases for Minecraft 26.4.
 * Vanilla no longer exposes {@code RenderPipelines.register}; use {@link #register} instead.
 */
public final class BbsRenderPipelines
{
    public static final RenderPipeline.Snippet DEBUG_FILLED_SNIPPET = RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
        .withBindGroupLayout(BindGroupLayouts.PROJECTION)
        .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
        .withVertexShader("core/position_color")
        .withFragmentShader("core/position_color")
        .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR)
        .withPrimitiveTopology(VertexFormat.Mode.QUADS)
        .buildSnippet();

    public static final RenderPipeline DEBUG_FILLED_BOX = RenderPipelines.debugPrimitive(
        new DebugPrimitiveParameters(DebugPrimitiveRenderPipelineVariant.QUADS, null)
    );

    public static final RenderPipeline LINES = RenderPipelines.lines(
        new LinesParameters(LineRenderPipelineVariant.TRANSLUCENT, null)
    );

    public static final RenderPipeline GUI_COLOR = RenderPipelines.gui(
        new GuiParameters(GuiRenderPipelineVariant.DEFAULT)
    );

    /** The one of a closed surface: {@code CUTOUT} draws both sides, whatever the state says. */
    public static final RenderPipeline ENTITY_CUTOUT_CULL = RenderPipelines.entity(
        new EntityParameters(EntityRenderPipelineVariant.CUTOUT_CULL, null)
    );

    public static final RenderPipeline ENTITY_TRANSLUCENT = RenderPipelines.entity(
        new EntityParameters(EntityRenderPipelineVariant.TRANSLUCENT, null)
    );

    public static final RenderPipeline ENTITY_TRANSLUCENT_CULL = RenderPipelines.entity(
        new EntityParameters(EntityRenderPipelineVariant.TRANSLUCENT_CULL, null)
    );

    public static final RenderPipeline ENTITY_TRANSLUCENT_EMISSIVE = RenderPipelines.entity(
        new EntityParameters(EntityRenderPipelineVariant.TRANSLUCENT_EMISSIVE, null)
    );

    public static final RenderPipeline ITEM_TRANSLUCENT = RenderPipelines.item(
        new ItemParameters(ItemRenderPipelineVariant.TRANSLUCENT, null)
    );

    public static final RenderPipeline TEXT = RenderPipelines.text(
        new TextParameters(TextRenderPipelineVariant.WORLD, null)
    );

    public static final RenderPipeline TEXT_POLYGON_OFFSET = RenderPipelines.text(
        new TextParameters(TextRenderPipelineVariant.WORLD_POLYGON_OFFSET, null)
    );

    public static final RenderPipeline.Snippet ENTITY_SNIPPET = RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
        .withBindGroupLayout(BindGroupLayouts.PROJECTION)
        .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
        .withBindGroupLayout(BindGroupLayouts.FOG)
        .withBindGroupLayout(BindGroupLayouts.LIGHTING)
        .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
        .withBindGroupLayout(BindGroupLayouts.SAMPLER2)
        .withVertexShader("core/entity")
        .withFragmentShader("core/entity")
        .withVertexBinding(0, DefaultVertexFormat.ENTITY)
        .withPrimitiveTopology(VertexFormat.Mode.QUADS)
        .buildSnippet();

    public static final RenderPipeline GLINT = RenderPipelines.GLINT;

    public static final GuiPipeline GUI = GuiPipeline.DEFAULT;
    public static final GuiPipeline GUI_TEXTURED = GuiPipeline.TEXTURED;

    /** Snippet base for custom textured GUI-style pipelines (particles, etc.). */
    public static final RenderPipeline.Snippet GUI_TEXTURED_SNIPPET = RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
        .withBindGroupLayout(BindGroupLayouts.PROJECTION)
        .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
        .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
        .withVertexShader("core/position_tex_color")
        .withFragmentShader("core/position_tex_color")
        .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
        .withPrimitiveTopology(VertexFormat.Mode.QUADS)
        .buildSnippet();

    private BbsRenderPipelines()
    {}

    public static RenderPipeline register(RenderPipeline pipeline)
    {
        return pipeline;
    }

    public static GuiPipeline guiPipeline(RenderPipeline pipeline)
    {
        return GuiPipeline.of(() -> pipeline);
    }
}
