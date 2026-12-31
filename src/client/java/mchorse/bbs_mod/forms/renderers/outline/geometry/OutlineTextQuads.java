package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.client.render.MultiBufferSource;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineTextGrid.Quad;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.graphics.texture.GpuTextureRegistry;
import mchorse.bbs_mod.graphics.texture.Texture;

import net.minecraft.client.renderer.rendertype.RenderType;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.textures.GpuTexture;

import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * The glyph quads of a text, as the game lays them out: the text is drawn once into a provider that only records (position, UV and the layer of each vertex), so the advances, the bold
 * (a glyph twice, shifted), the italic (a sheared quad), the formats and the lines are the ones of the renderer and none of it is done again here. The silhouette
 * ({@link OutlineTextGrid}) is then made from the quads and the alpha of the atlas texture each one is cut from.
 */
public final class OutlineTextQuads
{
    /** A texel with this alpha or more is part of a glyph (the same threshold as the outline of a mob). */
    private static final int ALPHA_THRESHOLD = 26;

    private OutlineTextQuads()
    {}

    /**
     * @param draw draws the text once into the provider it is given, with an identity matrix (so the positions are pixels of the font)
     * @return the glyph quads of what was drawn (their UV are in the atlas texture of {@link Quad#texture()}), empty when nothing was
     */
    public static List<Quad> quadsOf(Consumer<MultiBufferSource> draw)
    {
        Recorder recorder = new Recorder();

        draw.accept(recorder);

        return recorder.quads();
    }

    /**
     * @param draw draws the text once into the provider it is given, with an identity matrix (so the positions are pixels of the font)
     * @return the grid of the silhouette of what was drawn, or {@code null} when nothing was or it is too large
     */
    public static OutlineTextGrid gridOf(Consumer<MultiBufferSource> draw)
    {
        Recorder recorder = new Recorder();

        draw.accept(recorder);

        List<Quad> quads = recorder.quads();

        if (quads.isEmpty())
        {
            return null;
        }

        try (Atlases atlases = new Atlases())
        {
            return OutlineTextGrid.build(quads, atlases);
        }
    }

    /** @return the GL id of the texture the layer binds when it starts to draw, or 0 */
    public static int textureOf(RenderType layer)
    {
        return ShaderDrawScope.getLayerTextureId(layer);
    }

    /** Records the vertices drawn into each layer; every four make a quad. */
    private static final class Recorder implements MultiBufferSource
    {
        private final Map<RenderType, Collector> collectors = new LinkedHashMap<>();

        @Override
        public VertexConsumer getBuffer(RenderType layer)
        {
            return this.collectors.computeIfAbsent(layer, (key) -> new Collector());
        }

        List<Quad> quads()
        {
            List<Quad> quads = new ArrayList<>();

            for (Map.Entry<RenderType, Collector> entry : this.collectors.entrySet())
            {
                entry.getValue().finish();

                int texture = textureOf(entry.getKey());
                List<float[]> vertices = entry.getValue().vertices;

                for (int i = 0; i + 3 < vertices.size(); i += 4)
                {
                    float[] x = new float[4];
                    float[] y = new float[4];
                    float[] u = new float[4];
                    float[] v = new float[4];

                    for (int k = 0; k < 4; k++)
                    {
                        float[] vertex = vertices.get(i + k);

                        x[k] = vertex[0];
                        y[k] = vertex[1];
                        u[k] = vertex[2];
                        v[k] = vertex[3];
                    }

                    quads.add(new Quad(x, y, u, v, texture));
                }
            }

            return quads;
        }
    }

    /** The vertices of one layer: x, y, u, v of each. */
    private static final class Collector implements VertexConsumer
    {
        private final List<float[]> vertices = new ArrayList<>();
        private float[] current;

        void finish()
        {
            if (this.current != null)
            {
                this.vertices.add(this.current);
                this.current = null;
            }
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z)
        {
            this.finish();
            this.current = new float[] {x, y, 0F, 0F};

            return this;
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha)
        {
            return this;
        }

        @Override
        public VertexConsumer setColor(int argb)
        {
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v)
        {
            if (this.current != null)
            {
                this.current[2] = u;
                this.current[3] = v;
            }

            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v)
        {
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v)
        {
            return this;
        }

        @Override
        public VertexConsumer setUv3(float u, float v)
        {
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z)
        {
            return this;
        }

        @Override
        public VertexConsumer setLineWidth(float width)
        {
            return this;
        }
    }

    /** The alpha of the atlas textures of the game, read from the GPU once each for one grid (the atlas takes new glyphs as they are used, so nothing is kept). */
    public static final class Atlases implements OutlineTextGrid.Texels, AutoCloseable
    {
        private record Alpha(int width, int height, byte[] values)
        {}

        private final Map<Integer, Alpha> alphas = new HashMap<>();

        private Alpha of(int texture)
        {
            return this.alphas.computeIfAbsent(texture, (id) ->
            {
                OutlineFlatImage image = OutlineFlatImage.of(id);

                if (image == null)
                {
                    return new Alpha(0, 0, new byte[0]);
                }

                GpuTexture atlas = GpuTextureRegistry.resolveTexture(id);
                ByteBuffer data = Texture.bytesFromGpuTexture(atlas);

                if (data == null)
                {
                    return new Alpha(0, 0, new byte[0]);
                }

                try
                {
                    /* The coverage is the last component: the alpha, or the only one of a gray atlas */
                    int size = atlas.getFormat().blockSize();
                    int width = atlas.getWidth(0);
                    int height = atlas.getHeight(0);
                    byte[] values = new byte[width * height];

                    for (int i = 0; i < values.length; i++)
                    {
                        values[i] = data.get(i * size + size - 1);
                    }

                    return new Alpha(width, height, values);
                }
                finally
                {
                    MemoryUtil.memFree(data);
                }
            });
        }

        @Override
        public int width(int texture)
        {
            return this.of(texture).width();
        }

        @Override
        public int height(int texture)
        {
            return this.of(texture).height();
        }

        @Override
        public boolean opaque(int texture, int x, int y)
        {
            return this.alpha(texture, x, y) >= ALPHA_THRESHOLD;
        }

        /** @return from 0 to 255, and 0 outside of the texture */
        public int alpha(int texture, int x, int y)
        {
            Alpha alpha = this.of(texture);

            return x >= 0 && y >= 0 && x < alpha.width() && y < alpha.height() ? alpha.values()[y * alpha.width() + x] & 255 : 0;
        }

        @Override
        public void close()
        {
            this.alphas.clear();
        }
    }
}
