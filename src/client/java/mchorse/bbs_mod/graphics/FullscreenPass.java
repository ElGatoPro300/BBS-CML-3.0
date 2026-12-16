package mchorse.bbs_mod.graphics;

import mchorse.bbs_mod.graphics.RenderPipelineUtils;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.render.Tesselator;

import net.minecraft.client.renderer.rendertype.RenderType;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.renderpearl.backend.opengl.GlProgram;

/** Clip-space quad shared by offscreen effects. The caller owns GL state and samplers. */
public final class FullscreenPass
{
    public static void draw(RenderType layer)
    {
        draw(RenderPipelineUtils.pipeline(layer), BBSRendering.getImmediateProgram(RenderPipelineUtils.pipeline(layer)));
    }

    public static void draw(RenderPipeline pipeline, GlProgram shader)
    {
        BufferBuilder builder = Tesselator.getInstance().begin(PrimitiveTopology.TRIANGLES, DefaultVertexFormat.POSITION_TEX);

        builder.addVertex(-1F, -1F, 0F).setUv(0F, 0F);
        builder.addVertex(1F, -1F, 0F).setUv(1F, 0F);
        builder.addVertex(1F, 1F, 0F).setUv(1F, 1F);
        builder.addVertex(-1F, -1F, 0F).setUv(0F, 0F);
        builder.addVertex(1F, 1F, 0F).setUv(1F, 1F);
        builder.addVertex(-1F, 1F, 0F).setUv(0F, 1F);

        ImmediateDraw.draw(builder.buildOrThrow(), pipeline, shader, true);
    }

    private FullscreenPass()
    {}
}
