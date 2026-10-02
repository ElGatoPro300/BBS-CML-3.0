package mchorse.bbs_mod.graphics;

import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormats;

import com.mojang.blaze3d.vertex.VertexFormat;

/** Clip-space quad shared by offscreen effects. The caller owns GL state and samplers. */
public final class FullscreenPass
{
    public static void draw(RenderLayer layer)
    {
        BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_TEXTURE);

        builder.vertex(-1F, -1F, 0F).texture(0F, 0F);
        builder.vertex(1F, -1F, 0F).texture(1F, 0F);
        builder.vertex(1F, 1F, 0F).texture(1F, 1F);
        builder.vertex(-1F, -1F, 0F).texture(0F, 0F);
        builder.vertex(1F, 1F, 0F).texture(1F, 1F);
        builder.vertex(-1F, 1F, 0F).texture(0F, 1F);

        Draw.flush(builder, layer);
    }

    private FullscreenPass()
    {}
}
