package mchorse.bbs_mod.forms.renderers.outline;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.renderer.LightTexture;
import mchorse.bbs_mod.client.rendering.holes.HoleSources;
import mchorse.bbs_mod.client.rendering.holes.Holes;
import mchorse.bbs_mod.cubic.render.vao.ModelVAORenderer;
import mchorse.bbs_mod.graphics.ImmediateDraw;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.platform.BuiltMesh;

import net.minecraft.client.renderer.texture.OverlayTexture;

import org.joml.Matrix4f;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;

import java.nio.ByteBuffer;

/** Draws a layer's existing vertices into the mask without consuming its MeshData. */
final class OutlineLayerCapture implements AutoCloseable
{

    void draw(BuiltMesh buffer, RenderPipeline shader)
    {
        this.draw(buffer, shader, null, null);
    }

    void draw(BuiltMesh buffer, RenderPipeline shader, int[] quads, Holes holes)
    {
        this.draw(buffer.data(), buffer.format(), shader, quads, holes);
    }

    void draw(MeshData buffer, VertexFormat format, RenderPipeline shader)
    {
        this.draw(buffer, format, shader, null, null);
    }

    /**
     * @param quads the mark of the cube of every quad of the buffer, or {@code null} when it has none
     * @param holes what is left out of it, which its vertices say in their overlay (in their light, for a text), or {@code null}
     */
    void draw(MeshData buffer, VertexFormat format, RenderPipeline shader, int[] quads, Holes holes)
    {
        MeshData.DrawState parameters = buffer.drawState();

        VertexFormatElement pos = format.getElement("Position");
        VertexFormatElement uv0 = format.getElement("UV0");

        if (pos == null || uv0 == null)
        {
            return;
        }

        String slot = holes == null || !Holes.areSupportedBy(shader) ? null : HoleSources.slotOf(format);

        this.drawRenderPearl(buffer, format, parameters, pos, uv0, format.getElement("Color"), shader, quads, slot == null ? null : format.getElement(slot), holes);
    }

    /** @param place where the vertices say they are on the picture of the holes, or {@code null} when they do not */
    private void drawRenderPearl(MeshData buffer, VertexFormat format, MeshData.DrawState parameters,
        VertexFormatElement pos, VertexFormatElement uv0, VertexFormatElement color, RenderPipeline shader, int[] quads, VertexFormatElement place, Holes holes)
    {
        int vertexCount = parameters.vertexCount();

        if (vertexCount <= 0)
        {
            return;
        }

        ByteBuffer raw = buffer.vertexBuffer();

        /* A buffer that does not have the vertices its format says cannot be read */
        if (raw == null || raw.remaining() < vertexCount * format.getVertexSize())
        {
            return;
        }

        int stride = format.getVertexSize();
        int base = raw.position();
        int posOff = pos.offset();
        int uvOff = uv0.offset();
        int colorOff = color != null ? color.offset() : -1;
        VertexFormat.Mode topology = parameters.primitiveTopology();
        BufferBuilder builder = Tesselator.getInstance().begin(topology, DefaultVertexFormat.ENTITY);

        for (int i = 0; i < vertexCount; i++)
        {
            int offset = base + i * stride;
            /* The marks go in the slot of the overlay, which the program of the mask has no use for */
            int mark = quads == null || i / 4 >= quads.length ? 0 : quads[i / 4];
            float x = raw.getFloat(offset + posOff);
            float y = raw.getFloat(offset + posOff + 4);
            float z = raw.getFloat(offset + posOff + 8);
            float u = raw.getFloat(offset + uvOff);
            float v = raw.getFloat(offset + uvOff + 4);
            int r = colorOff >= 0 ? raw.get(offset + colorOff) & 255 : 255;
            int g = colorOff >= 0 ? raw.get(offset + colorOff + 1) & 255 : 255;
            int b = colorOff >= 0 ? raw.get(offset + colorOff + 2) & 255 : 255;
            int a = colorOff >= 0 ? raw.get(offset + colorOff + 3) & 255 : 255;

            /* The program of the mask has no use for the light either: the place goes there */
            int spot = place == null ? LightTexture.FULL_BRIGHT : raw.getInt(offset + place.offset());

            builder.addVertex(x, y, z)
                .setColor(r, g, b, a)
                .setUv(u, v)
                .setUv1(mark & 0x7FFF, mark >>> 15 & 0x7FFF)
                .setLight(spot)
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

            if (place != null)
            {
                holes.begin(BBSShaders.outlineMaskPipeline, OverlayTexture.NO_OVERLAY);
            }

            ImmediateDraw.draw(built, BBSShaders.outlineMaskPipeline, true);
        }
        finally
        {
            if (place != null)
            {
                holes.finish();
            }
        }
    }

    @Override
    public void close()
    {
    }
}
