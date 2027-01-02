package mchorse.bbs_mod.graphics;

import mchorse.bbs_mod.client.render.Tesselator;

import net.minecraft.client.renderer.rendertype.RenderType;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;

/** Clip-space quad shared by offscreen effects. The caller owns the state and the textures. */
public final class FullscreenPass
{
    public static void draw(RenderType layer)
    {
        draw(RenderPipelineUtils.pipeline(layer));
    }

    public static void draw(RenderPipeline pipeline)
    {
        draw(pipeline, 0F, 0F, 1F, 1F);
    }

    /** Only the part of the texture between the two corners. */
    public static void draw(RenderPipeline pipeline, float u1, float v1, float u2, float v2)
    {
        BufferBuilder builder = Tesselator.getInstance().begin(PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_TEX);

        builder.addVertex(-1F, -1F, 0F).setUv(u1, v1);
        builder.addVertex(1F, -1F, 0F).setUv(u2, v1);
        builder.addVertex(1F, 1F, 0F).setUv(u2, v2);
        builder.addVertex(-1F, 1F, 0F).setUv(u1, v2);

        ImmediateDraw.draw(builder.buildOrThrow(), pipeline, true);
    }

    private FullscreenPass()
    {}
}
