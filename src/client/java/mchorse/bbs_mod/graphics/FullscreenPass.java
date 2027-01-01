package mchorse.bbs_mod.graphics;

import mchorse.bbs_mod.platform.Meshes;
import mchorse.bbs_mod.platform.Vertices;

import net.minecraft.client.renderer.ShaderInstance;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;

/** Clip-space quad shared by offscreen effects. The caller owns GL state and samplers. */
public final class FullscreenPass
{
    public static void draw(ShaderInstance shader)
    {
        RenderSystem.setShader(() -> shader);
        BufferBuilder builder = Meshes.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX);

        Vertices.positionTexture(builder, -1F, -1F, 0F, 0F, 0F);
        Vertices.positionTexture(builder, 1F, -1F, 0F, 1F, 0F);
        Vertices.positionTexture(builder, 1F, 1F, 0F, 1F, 1F);
        Vertices.positionTexture(builder, -1F, -1F, 0F, 0F, 0F);
        Vertices.positionTexture(builder, 1F, 1F, 0F, 1F, 1F);
        Vertices.positionTexture(builder, -1F, 1F, 0F, 0F, 1F);
        Meshes.draw(builder);
    }

    private FullscreenPass()
    {}
}
