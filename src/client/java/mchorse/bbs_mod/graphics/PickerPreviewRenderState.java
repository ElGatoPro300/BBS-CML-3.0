package mchorse.bbs_mod.graphics;

import mchorse.bbs_mod.client.BBSShaders;

import net.minecraft.client.gui.ScreenRect;
import net.minecraft.client.gui.render.state.SimpleGuiElementRenderState;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.texture.TextureSetup;

import org.joml.Matrix3x2fStack;
import org.joml.Matrix4f;

import com.mojang.blaze3d.pipeline.RenderPipeline;

import org.jspecify.annotations.Nullable;

public record PickerPreviewRenderState(
    TextureSetup textureSetup,
    Matrix4f matrix,
    int x,
    int y,
    int width,
    int height,
    float uMax,
    float vMax,
    int index,
    int highlightColor,
    @Nullable ScreenRect scissorArea,
    @Nullable ScreenRect bounds
) implements SimpleGuiElementRenderState
{
    public PickerPreviewRenderState(
        TextureSetup textureSetup,
        Matrix3x2fStack matrices,
        int x,
        int y,
        int width,
        int height,
        int index,
        int highlightColor,
        @Nullable ScreenRect scissorArea
    )
    {
        this(textureSetup, matrices, x, y, width, height, 1F, 1F, index, highlightColor, scissorArea);
    }

    public PickerPreviewRenderState(
        TextureSetup textureSetup,
        Matrix3x2fStack matrices,
        int x,
        int y,
        int width,
        int height,
        float uMax,
        float vMax,
        int index,
        int highlightColor,
        @Nullable ScreenRect scissorArea
    )
    {
        this(
            textureSetup,
            new Matrix4f(
                matrices.m00(), matrices.m01(), 0F, 0F,
                matrices.m10(), matrices.m11(), 0F, 0F,
                0F,             0F,             1F, 0F,
                matrices.m20(), matrices.m21(), 0F, 1F
            ),
            x,
            y,
            width,
            height,
            uMax,
            vMax,
            index,
            highlightColor,
            scissorArea,
            computeBounds(matrices, x, y, width, height, scissorArea)
        );
    }

    private static @Nullable ScreenRect computeBounds(Matrix3x2fStack matrices, int x, int y, int w, int h, @Nullable ScreenRect scissor)
    {
        if (w <= 0 || h <= 0)
        {
            return null;
        }

        ScreenRect rect = new ScreenRect(x, y, w, h).transformEachVertex(matrices);

        return scissor != null ? scissor.intersection(rect) : rect;
    }

    @Override
    public RenderPipeline pipeline()
    {
        return BBSShaders.pickerPreviewPipeline;
    }

    @Override
    public void setupVertices(VertexConsumer vertices)
    {
        float x1 = this.x;
        float y1 = this.y;
        float x2 = this.x + this.width;
        float y2 = this.y + this.height;

        vertices.vertex(this.matrix, x1, y2, 0F).texture(0F, 0F).color(this.highlightColor).overlay(this.index & 65535, this.index >>> 16);
        vertices.vertex(this.matrix, x2, y2, 0F).texture(this.uMax, 0F).color(this.highlightColor).overlay(this.index & 65535, this.index >>> 16);
        vertices.vertex(this.matrix, x2, y1, 0F).texture(this.uMax, this.vMax).color(this.highlightColor).overlay(this.index & 65535, this.index >>> 16);
        vertices.vertex(this.matrix, x1, y1, 0F).texture(0F, this.vMax).color(this.highlightColor).overlay(this.index & 65535, this.index >>> 16);
    }
}
