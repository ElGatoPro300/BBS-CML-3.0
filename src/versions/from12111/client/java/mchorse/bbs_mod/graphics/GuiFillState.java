package mchorse.bbs_mod.graphics;

import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;

import org.joml.Matrix3x2fc;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;

import java.util.Arrays;

import org.jspecify.annotations.Nullable;

/**
 * A flat shape as the interface of the game keeps it. Its pipelines only take four corners by piece, and they leave out the ones that turn
 * backwards: each triangle goes with its last corner twice, and what turns backwards is written the other way around.
 */
public record GuiFillState(RenderPipeline pipeline, TextureSetup textureSetup, Matrix3x2fc pose, Corners corners, VertexFormat.Mode mode, @Nullable ScreenRectangle scissorArea, @Nullable ScreenRectangle bounds) implements GuiElementRenderState
{
    /** @return {@code null} when there is nothing to see */
    @Nullable
    public static GuiFillState of(RenderPipeline pipeline, TextureSetup texture, Matrix3x2fc pose, Corners corners, VertexFormat.Mode mode, @Nullable ScreenRectangle scissor)
    {
        ScreenRectangle bounds = GuiColoredMeshBounds.compute(pose, corners.xs, corners.ys, corners.count, scissor);

        return bounds == null ? null : new GuiFillState(pipeline, texture, pose, corners, mode, scissor, bounds);
    }

    @Override
    public void buildVertices(VertexConsumer vertices)
    {
        int count = this.corners.count;

        if (this.mode == VertexFormat.Mode.QUADS)
        {
            for (int i = 0; i + 3 < count; i += 4)
            {
                this.piece(vertices, i, i + 1, i + 2, i + 3);
            }
        }
        else if (this.mode == VertexFormat.Mode.TRIANGLES)
        {
            for (int i = 0; i + 2 < count; i += 3)
            {
                this.piece(vertices, i, i + 1, i + 2, i + 2);
            }
        }
        else if (this.mode == VertexFormat.Mode.TRIANGLE_STRIP)
        {
            for (int i = 0; i + 2 < count; i++)
            {
                this.piece(vertices, i, i + 1, i + 2, i + 2);
            }
        }
        else if (this.mode == VertexFormat.Mode.TRIANGLE_FAN)
        {
            for (int i = 1; i + 1 < count; i++)
            {
                this.piece(vertices, 0, i, i + 1, i + 1);
            }
        }
        else
        {
            throw new IllegalStateException("The interface has no shapes of " + this.mode);
        }
    }

    private void piece(VertexConsumer vertices, int a, int b, int c, int d)
    {
        float turn = this.turn(a, b, c) + this.turn(a, c, d);
        float determinant = this.pose.m00() * this.pose.m11() - this.pose.m01() * this.pose.m10();

        if (turn * determinant > 0F)
        {
            this.vertex(vertices, d);
            this.vertex(vertices, c);
            this.vertex(vertices, b);
            this.vertex(vertices, a);
        }
        else
        {
            this.vertex(vertices, a);
            this.vertex(vertices, b);
            this.vertex(vertices, c);
            this.vertex(vertices, d);
        }
    }

    private float turn(int a, int b, int c)
    {
        float[] xs = this.corners.xs;
        float[] ys = this.corners.ys;

        return (xs[b] - xs[a]) * (ys[c] - ys[a]) - (ys[b] - ys[a]) * (xs[c] - xs[a]);
    }

    private void vertex(VertexConsumer vertices, int index)
    {
        VertexConsumer vertex = vertices.addVertexWith2DPose(this.pose, this.corners.xs[index], this.corners.ys[index]);

        if (this.pipeline.getVertexFormat() == DefaultVertexFormat.POSITION_TEX_COLOR)
        {
            vertex.setUv(this.corners.us[index], this.corners.vs[index]);
        }

        vertex.setColor(this.corners.colors[index]);
    }

    /** The corners of a shape, in the order they were given. */
    public static final class Corners
    {
        private float[] xs = new float[16];
        private float[] ys = new float[16];
        private float[] us = new float[16];
        private float[] vs = new float[16];
        private int[] colors = new int[16];
        private int count;

        public void add(float x, float y, float u, float v, int color)
        {
            if (this.count == this.xs.length)
            {
                int length = this.count * 2;

                this.xs = Arrays.copyOf(this.xs, length);
                this.ys = Arrays.copyOf(this.ys, length);
                this.us = Arrays.copyOf(this.us, length);
                this.vs = Arrays.copyOf(this.vs, length);
                this.colors = Arrays.copyOf(this.colors, length);
            }

            this.xs[this.count] = x;
            this.ys[this.count] = y;
            this.us[this.count] = u;
            this.vs[this.count] = v;
            this.colors[this.count] = color;
            this.count += 1;
        }
    }
}
