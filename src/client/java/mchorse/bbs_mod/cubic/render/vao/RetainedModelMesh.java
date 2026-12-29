package mchorse.bbs_mod.cubic.render.vao;

import mchorse.bbs_mod.graphics.RenderPearlDraw;

import org.joml.Matrix4f;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.device.GpuDevice;

import java.nio.ByteBuffer;
import java.util.List;

/**
 * The packed vertices of a model kept on the GPU between draws: a draw
 * whose inputs did not change since the last one reuses them instead of packing and uploading every vertex again.
 * The whole mesh is packed at once, so the runs of it (the texture ranges of a BOBJ model) share one upload.
 *
 * <p>A few variants are kept (a model drawn in one frame with two formats or two lights, as the pass of the world
 * and the one of an outline or of picking), the oldest one is packed over when none matches.</p>
 */
public final class RetainedModelMesh implements AutoCloseable
{
    private static final int VARIANTS = 2;

    private final Variant[] variants = new Variant[VARIANTS];
    private long uses;

    /** Draws a run of the mesh, packing it again first when no variant was packed from the same inputs. */
    void draw(RenderPearlModelMesh.MeshArrays arrays, int version, VertexFormat format, RenderPipeline pipeline, Matrix4f modelView,
        float r, float g, float b, float a, int light, int overlay, int first, int count, int[] order)
    {
        int color = RenderPearlModelMesh.toColorByte(a) << 24 | RenderPearlModelMesh.toColorByte(r) << 16
            | RenderPearlModelMesh.toColorByte(g) << 8 | RenderPearlModelMesh.toColorByte(b);
        int vertexCount = arrays.vertices().length / 3;
        Variant variant = this.find(arrays, version, format, color, light, overlay);

        if (variant == null)
        {
            variant = this.pack(arrays, version, format, r, g, b, a, color, light, overlay, vertexCount);
        }

        if (variant == null || variant.buffer == null)
        {
            return;
        }

        variant.lastUse = ++this.uses;

        if (order != null)
        {
            RenderPearlDraw.drawIndexed(variant.buffer.slice(0L, variant.bytes), order, pipeline, List.of(), modelView, null, true);

            return;
        }

        RenderPearlDraw.drawVertices(variant.buffer.slice(0L, variant.bytes), first, count, pipeline, modelView, null, true);
    }

    private Variant find(RenderPearlModelMesh.MeshArrays arrays, int version, VertexFormat format, int color, int light, int overlay)
    {
        for (Variant variant : this.variants)
        {
            if (variant != null && variant.matches(arrays, version, format, color, light, overlay))
            {
                return variant;
            }
        }

        return null;
    }

    private Variant pack(RenderPearlModelMesh.MeshArrays arrays, int version, VertexFormat format,
        float r, float g, float b, float a, int color, int light, int overlay, int vertexCount)
    {
        GpuDevice device = RenderSystem.tryGetDevice();

        if (device == null || vertexCount <= 0)
        {
            return null;
        }

        Variant variant = this.oldest();

        if (ModelVertexPacker.supports(format))
        {
            variant.upload(device, ModelVertexPacker.pack(arrays, format, r, g, b, a, light, overlay, 0, vertexCount));
        }
        else
        {
            this.packWithBuilder(variant, device, arrays, format, r, g, b, a, light, overlay, vertexCount);
        }

        variant.arrays = arrays;
        variant.version = version;
        variant.format = format;
        variant.color = color;
        variant.light = light;
        variant.overlay = overlay;

        return variant;
    }

    /** The extended formats of Iris, which it fills through {@code BufferBuilder}. */
    private void packWithBuilder(Variant variant, GpuDevice device, RenderPearlModelMesh.MeshArrays arrays, VertexFormat format,
        float r, float g, float b, float a, int light, int overlay, int vertexCount)
    {
        try (ByteBufferBuilder byteBuffer = ByteBufferBuilder.exactlySized(vertexCount * format.getVertexSize()))
        {
            MeshData mesh = RenderPearlModelMesh.pack(byteBuffer, arrays, format, r, g, b, a, light, overlay, 0, vertexCount);

            if (mesh == null)
            {
                return;
            }

            try (mesh)
            {
                variant.upload(device, mesh.vertexBuffer());
            }
        }
    }

    /** The slot to pack into: an empty one, else the one drawn longest ago. */
    private Variant oldest()
    {
        Variant oldest = null;

        for (int i = 0; i < this.variants.length; i++)
        {
            if (this.variants[i] == null)
            {
                this.variants[i] = new Variant();

                return this.variants[i];
            }

            if (oldest == null || this.variants[i].lastUse < oldest.lastUse)
            {
                oldest = this.variants[i];
            }
        }

        return oldest;
    }

    @Override
    public void close()
    {
        for (int i = 0; i < this.variants.length; i++)
        {
            if (this.variants[i] != null)
            {
                this.variants[i].close();
                this.variants[i] = null;
            }
        }
    }

    private static final class Variant
    {
        private GpuBuffer buffer;
        private long bytes;
        private long lastUse;
        private RenderPearlModelMesh.MeshArrays arrays;
        private int version;
        private VertexFormat format;
        private int color;
        private int light;
        private int overlay;

        private boolean matches(RenderPearlModelMesh.MeshArrays arrays, int version, VertexFormat format, int color, int light, int overlay)
        {
            RenderPearlModelMesh.MeshArrays own = this.arrays;

            /* The arrays by identity: their owners replace them or bump the version when they write into them */
            return own != null && this.buffer != null
                && own.vertices() == arrays.vertices() && own.normals() == arrays.normals() && own.texCoords() == arrays.texCoords()
                && own.rgba() == arrays.rgba() && own.alpha() == arrays.alpha() && own.light() == arrays.light()
                && own.midTexCoords() == arrays.midTexCoords()
                && own.spots() == arrays.spots() && own.spotsInLight() == arrays.spotsInLight()
                && this.version == version && this.format == format && this.color == color
                && this.light == light && this.overlay == overlay;
        }

        /**
         * Writes the packed vertices into the buffer of the variant, which is created again only when they no longer fit:
         * the write is recorded in order with the draws, so the draws before it keep reading what was there.
         */
        private void upload(GpuDevice device, ByteBuffer vertices)
        {
            long size = vertices.remaining();

            if (this.buffer == null || this.buffer.isClosed() || this.buffer.size() < size)
            {
                this.close();
                this.buffer = device.createBuffer(() -> "bbs:retained_model", GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_COPY_DST, size);
            }

            device.createCommandEncoder().writeToBuffer(this.buffer.slice(0L, size), vertices);
            this.bytes = size;
        }

        private void close()
        {
            if (this.buffer != null)
            {
                this.buffer.close();
                this.buffer = null;
            }

            this.arrays = null;
        }
    }
}
