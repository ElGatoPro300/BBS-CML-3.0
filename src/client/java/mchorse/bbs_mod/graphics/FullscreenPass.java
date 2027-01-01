package mchorse.bbs_mod.graphics;

import net.minecraft.client.renderer.CompiledShaderProgram;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;

/** Clip-space quad shared by offscreen effects. The caller owns GL state and samplers. */
public final class FullscreenPass
{
    public static void draw(CompiledShaderProgram shader)
    {
        RenderSystem.setShader(shader);
        BufferBuilder builder = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX);

        builder.addVertex(-1F, -1F, 0F).setUv(0F, 0F);
        builder.addVertex(1F, -1F, 0F).setUv(1F, 0F);
        builder.addVertex(1F, 1F, 0F).setUv(1F, 1F);
        builder.addVertex(-1F, -1F, 0F).setUv(0F, 0F);
        builder.addVertex(1F, 1F, 0F).setUv(1F, 1F);
        builder.addVertex(-1F, 1F, 0F).setUv(0F, 1F);
        BufferUploader.drawWithShader(builder.buildOrThrow());
    }

    private FullscreenPass()
    {}
}
