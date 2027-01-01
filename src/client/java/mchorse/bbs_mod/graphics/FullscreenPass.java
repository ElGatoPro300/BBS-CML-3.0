package mchorse.bbs_mod.graphics;

import net.minecraft.client.renderer.ShaderInstance;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;

/** Clip-space quad shared by offscreen effects. The caller owns GL state and samplers. */
public final class FullscreenPass
{
    public static void draw(ShaderInstance shader)
    {
        RenderSystem.setShader(() -> shader);
        BufferBuilder builder = Tesselator.getInstance().getBuilder();
        builder.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX);

        builder.vertex(-1F, -1F, 0F).uv(0F, 0F).endVertex();
        builder.vertex(1F, -1F, 0F).uv(1F, 0F).endVertex();
        builder.vertex(1F, 1F, 0F).uv(1F, 1F).endVertex();
        builder.vertex(-1F, -1F, 0F).uv(0F, 0F).endVertex();
        builder.vertex(1F, 1F, 0F).uv(1F, 1F).endVertex();
        builder.vertex(-1F, 1F, 0F).uv(0F, 1F).endVertex();
        BufferUploader.drawWithShader(builder.end());
    }

    private FullscreenPass()
    {}
}
