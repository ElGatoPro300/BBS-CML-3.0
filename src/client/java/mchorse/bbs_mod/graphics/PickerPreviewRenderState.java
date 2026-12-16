package mchorse.bbs_mod.graphics;

import mchorse.bbs_mod.client.BBSShaders;

import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;

import org.joml.Matrix3x2fStack;
import org.joml.Matrix4f;

import net.minecraft.client.gui.GuiPipeline;

import com.mojang.blaze3d.vertex.VertexConsumer;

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
    @Nullable ScreenRectangle scissorArea,
    @Nullable ScreenRectangle bounds
) implements GuiElementRenderState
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
        @Nullable ScreenRectangle scissorArea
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
        @Nullable ScreenRectangle scissorArea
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

    private static @Nullable ScreenRectangle computeBounds(Matrix3x2fStack matrices, int x, int y, int w, int h, @Nullable ScreenRectangle scissor)
    {
        if (w <= 0 || h <= 0)
        {
            return null;
        }

        ScreenRectangle rect = new ScreenRectangle(x, y, w, h).transformMaxBounds(matrices);

        return scissor != null ? scissor.intersection(rect) : rect;
    }

    @Override
    public GuiPipeline pipeline()
    {
        return GuiPipeline.of(() -> BBSShaders.pickerPreviewPipeline);
    }

    @Override
    public void buildVertices(VertexConsumer vertices)
    {
        float x1 = this.x;
        float y1 = this.y;
        float x2 = this.x + this.width;
        float y2 = this.y + this.height;

        vertices.addVertex(this.matrix, x1, y2, 0F).setUv(0F, 0F).setColor(this.highlightColor).setUv1(this.index & 65535, this.index >>> 16);
        vertices.addVertex(this.matrix, x2, y2, 0F).setUv(this.uMax, 0F).setColor(this.highlightColor).setUv1(this.index & 65535, this.index >>> 16);
        vertices.addVertex(this.matrix, x2, y1, 0F).setUv(this.uMax, this.vMax).setColor(this.highlightColor).setUv1(this.index & 65535, this.index >>> 16);
        vertices.addVertex(this.matrix, x1, y1, 0F).setUv(0F, this.vMax).setColor(this.highlightColor).setUv1(this.index & 65535, this.index >>> 16);
    }
}
