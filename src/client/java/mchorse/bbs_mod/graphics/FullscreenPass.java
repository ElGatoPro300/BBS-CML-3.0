package mchorse.bbs_mod.graphics;

import mchorse.bbs_mod.client.BBSRendering;

import net.minecraft.client.renderer.rendertype.RenderType;

import com.mojang.blaze3d.opengl.GlProgram;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;

/** Clip-space quad shared by offscreen effects. The caller owns GL state and samplers. */
public final class FullscreenPass
{
    public static void draw(RenderType layer)
    {
        draw(layer.pipeline(), BBSRendering.getImmediateProgram(layer.pipeline()));
    }

    public static void draw(RenderPipeline pipeline, GlProgram shader)
    {
        BufferBuilder builder = Tesselator.getInstance().begin(VertexFormat.DrawMode.TRIANGLES, DefaultVertexFormat.POSITION_TEX);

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
