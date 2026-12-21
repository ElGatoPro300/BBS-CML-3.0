package mchorse.bbs_mod.forms.renderers.outline;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.render.Tesselator;
import mchorse.bbs_mod.client.renderer.LightTexture;
import mchorse.bbs_mod.cubic.render.vao.ModelVAORenderer;
import mchorse.bbs_mod.graphics.ImmediateDraw;
import mchorse.bbs_mod.graphics.ShaderDrawScope;

import net.minecraft.client.renderer.texture.OverlayTexture;

import org.joml.Matrix4f;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;

import java.nio.ByteBuffer;

/** Draws a layer's existing vertices into the mask without consuming its MeshData. */
final class OutlineLayerCapture implements AutoCloseable
{

    void draw(MeshData buffer, VertexFormat format, RenderPipeline shader)
    {
        MeshData.DrawState parameters = buffer.drawState();

        VertexFormatElement pos = format.getElement("Position");
        VertexFormatElement uv0 = format.getElement("UV0");

        if (pos == null || uv0 == null)
        {
            return;
        }

        this.drawRenderPearl(buffer, format, parameters, pos, uv0, format.getElement("Color"), shader);
    }

    private void drawRenderPearl(MeshData buffer, VertexFormat format, MeshData.DrawState parameters,
        VertexFormatElement pos, VertexFormatElement uv0, VertexFormatElement color, RenderPipeline shader)
    {
        int vertexCount = parameters.vertexCount();

        if (vertexCount <= 0)
        {
            return;
        }

        ByteBuffer raw = buffer.vertexBuffer();

        if (raw == null)
        {
            return;
        }

        int stride = format.getVertexSize();
        int base = raw.position();
        int posOff = pos.offset();
        int uvOff = uv0.offset();
        int colorOff = color != null ? color.offset() : -1;
        PrimitiveTopology topology = parameters.primitiveTopology();
        BufferBuilder builder = Tesselator.getInstance().begin(topology, DefaultVertexFormat.ENTITY);

        for (int i = 0; i < vertexCount; i++)
        {
            int offset = base + i * stride;
            float x = raw.getFloat(offset + posOff);
            float y = raw.getFloat(offset + posOff + 4);
            float z = raw.getFloat(offset + posOff + 8);
            float u = raw.getFloat(offset + uvOff);
            float v = raw.getFloat(offset + uvOff + 4);
            int r = colorOff >= 0 ? raw.get(offset + colorOff) & 255 : 255;
            int g = colorOff >= 0 ? raw.get(offset + colorOff + 1) & 255 : 255;
            int b = colorOff >= 0 ? raw.get(offset + colorOff + 2) & 255 : 255;
            int a = colorOff >= 0 ? raw.get(offset + colorOff + 3) & 255 : 255;

            builder.addVertex(x, y, z)
                .setColor(r, g, b, a)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT)
                .setNormal(0F, 1F, 0F);
        }

        MeshData built = builder.build();

        if (built == null)
        {
            return;
        }

        try (ShaderDrawScope scope = new ShaderDrawScope(shader, new Matrix4f(BBSRendering.getModelViewMatrix()), false))
        {
            ModelVAORenderer.setupUniforms(new PoseStack());
            ImmediateDraw.draw(built, BBSShaders.outlineMaskPipeline, true);
        }
    }

    @Override
    public void close()
    {
    }
}
