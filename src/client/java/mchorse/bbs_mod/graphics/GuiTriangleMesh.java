package mchorse.bbs_mod.graphics;

import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;

import org.joml.Matrix3x2fc;
import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;

import org.jspecify.annotations.Nullable;

/**
 * Records POSITION_COLOR triangle lists for deferred GUI replay.
 */
public class GuiTriangleMesh implements VertexConsumer
{
    private float[] xs = new float[64];
    private float[] ys = new float[64];
    private int[] colors = new int[64];
    private int count;

    public boolean isStrip()
    {
        return false;
    }

    public boolean isEmpty()
    {
        return this.count == 0;
    }

    public int count()
    {
        return this.count;
    }

    public float[] xs()
    {
        return this.xs;
    }

    public float[] ys()
    {
        return this.ys;
    }

    public int[] colors()
    {
        return this.colors;
    }

    @Nullable
    public ScreenRectangle computeBounds(Matrix3x2fc matrix, @Nullable ScreenRectangle scissorArea)
    {
        return GuiColoredMeshBounds.compute(matrix, this.xs, this.ys, this.count, scissorArea);
    }

    private void ensureCapacity()
    {
        if (this.count < this.xs.length)
        {
            return;
        }

        int next = this.xs.length * 2;
        float[] nx = new float[next];
        float[] ny = new float[next];
        int[] nc = new int[next];

        System.arraycopy(this.xs, 0, nx, 0, this.count);
        System.arraycopy(this.ys, 0, ny, 0, this.count);
        System.arraycopy(this.colors, 0, nc, 0, this.count);

        this.xs = nx;
        this.ys = ny;
        this.colors = nc;
    }

    @Override
    public VertexConsumer addVertex(float x, float y, float z)
    {
        this.ensureCapacity();

        this.xs[this.count] = x;
        this.ys[this.count] = y;
        this.colors[this.count] = -1;
        this.count++;

        return this;
    }

    @Override
    public VertexConsumer setColor(int argb)
    {
        if (this.count > 0)
        {
            this.colors[this.count - 1] = argb;
        }

        return this;
    }

    @Override
    public VertexConsumer setColor(int red, int green, int blue, int alpha)
    {
        return this.setColor((alpha << 24) | (red << 16) | (green << 8) | blue);
    }

    @Override
    public VertexConsumer setColor(float red, float green, float blue, float alpha)
    {
        int r = Math.max(0, Math.min(255, (int) (red * 255.0F)));
        int g = Math.max(0, Math.min(255, (int) (green * 255.0F)));
        int b = Math.max(0, Math.min(255, (int) (blue * 255.0F)));
        int a = Math.max(0, Math.min(255, (int) (alpha * 255.0F)));

        return this.setColor((a << 24) | (r << 16) | (g << 8) | b);
    }

    @Override
    public VertexConsumer setUv(float u, float v)
    {
        return this;
    }

    @Override
    public VertexConsumer setUv3(float u, float v)
    {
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
    public VertexConsumer setNormal(float x, float y, float z)
    {
        return this;
    }

    @Override
    public VertexConsumer setLineWidth(float width)
    {
        return this;
    }

    public record State(
        RenderPipeline pipeline,
        TextureSetup textureSetup,
        Matrix4f matrix,
        float[] xs,
        float[] ys,
        int[] colors,
        int count,
        boolean strip,
        @Nullable ScreenRectangle scissorArea,
        @Nullable ScreenRectangle bounds
    ) implements GuiElementRenderState
    {
        @Override
        public void buildVertices(VertexConsumer vertices)
        {
            /* GuiRenderer shares a quad index buffer across all deferred GUI draws. */
            int step = this.strip ? 1 : 3;
            for (int i = 0; i + 2 < this.count; i += step)
            {
                int first = this.strip && (i & 1) != 0 ? i + 1 : i;
                int second = this.strip && (i & 1) != 0 ? i : i + 1;
                /* The shared GUI pipeline culls back faces, including reflected UI transforms. */
                float cross = (this.xs[second] - this.xs[first]) * (this.ys[i + 2] - this.ys[first])
                    - (this.ys[second] - this.ys[first]) * (this.xs[i + 2] - this.xs[first]);
                float determinant = this.matrix.m00() * this.matrix.m11() - this.matrix.m01() * this.matrix.m10();
                if (cross * determinant > 0F)
                {
                    int swap = first;
                    first = second;
                    second = swap;
                }
                this.addVertex(vertices, first);
                this.addVertex(vertices, second);
                this.addVertex(vertices, i + 2);
                this.addVertex(vertices, i + 2);
            }
        }

        private void addVertex(VertexConsumer vertices, int index)
        {
            vertices.addVertex(this.matrix, this.xs[index], this.ys[index], 0F).setColor(this.colors[index]);
        }
    }
}
