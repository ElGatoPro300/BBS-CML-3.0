package mchorse.bbs_mod.graphics;

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;

import com.mojang.blaze3d.systems.RenderSystem;

/** Clip-space quad shared by offscreen effects. The caller owns GL state and samplers. */
public final class FullscreenPass
{
    public static void draw(ShaderProgram shader)
    {
        RenderSystem.setShader(() -> shader);
        BufferBuilder builder = Tessellator.getInstance().getBuffer();
        builder.begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_TEXTURE);

        builder.vertex(-1F, -1F, 0F).texture(0F, 0F).next();
        builder.vertex(1F, -1F, 0F).texture(1F, 0F).next();
        builder.vertex(1F, 1F, 0F).texture(1F, 1F).next();
        builder.vertex(-1F, -1F, 0F).texture(0F, 0F).next();
        builder.vertex(1F, 1F, 0F).texture(1F, 1F).next();
        builder.vertex(-1F, 1F, 0F).texture(0F, 1F).next();
        BufferRenderer.drawWithGlobalProgram(builder.end());
    }

    private FullscreenPass()
    {}
}
