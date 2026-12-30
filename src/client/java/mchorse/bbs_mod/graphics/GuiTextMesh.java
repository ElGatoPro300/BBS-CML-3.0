package mchorse.bbs_mod.graphics;

import mchorse.bbs_mod.client.BBSShaders;

import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.ScreenRect;
import net.minecraft.client.gui.render.state.SimpleGuiElementRenderState;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderSetup;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.texture.TextureSetup;

import com.mojang.blaze3d.pipeline.RenderPipeline;

import java.util.Arrays;

import org.jspecify.annotations.Nullable;

/** Records the letters that go in one layer, for the interface to draw them when it draws everything else. */
public final class GuiTextMesh implements VertexConsumer
{
    /** The place and the texture of each corner. */
    private static final int NUMBERS = 4;

    private float[] numbers = new float[NUMBERS * 64];
    private int[] colors = new int[64];
    private int count;

    /** @return what the interface draws, or {@code null} when nothing of it is seen */
    @Nullable
    public State toState(RenderLayer layer, @Nullable ScreenRect scissor)
    {
        RenderSetup.Texture texture = this.count == 0 ? null : ShaderDrawScope.getLayerTexture(layer);
        ScreenRect bounds = texture == null ? null : this.getBounds(scissor);

        return bounds == null ? null : new State(getPipeline(layer.getRenderPipeline()), TextureSetup.withLightmap(texture.textureView(), texture.sampler()), this.numbers, this.colors, this.count, scissor, bounds);
    }

    private static RenderPipeline getPipeline(RenderPipeline world)
    {
        if (world == BBSShaders.textSoftPipeline || world == BBSShaders.textSoftBlurPipeline)
        {
            return BBSShaders.textSoftGuiPipeline;
        }

        return world == RenderPipelines.RENDERTYPE_TEXT_INTENSITY ? RenderPipelines.GUI_TEXT_INTENSITY : RenderPipelines.GUI_TEXT;
    }

    @Nullable
    private ScreenRect getBounds(@Nullable ScreenRect scissor)
    {
        float x1 = Float.POSITIVE_INFINITY;
        float y1 = Float.POSITIVE_INFINITY;
        float x2 = Float.NEGATIVE_INFINITY;
        float y2 = Float.NEGATIVE_INFINITY;

        for (int i = 0; i < this.count; i++)
        {
            x1 = Math.min(x1, this.numbers[i * NUMBERS]);
            y1 = Math.min(y1, this.numbers[i * NUMBERS + 1]);
            x2 = Math.max(x2, this.numbers[i * NUMBERS]);
            y2 = Math.max(y2, this.numbers[i * NUMBERS + 1]);
        }

        int x = (int) Math.floor(x1);
        int y = (int) Math.floor(y1);
        ScreenRect bounds = new ScreenRect(x, y, (int) Math.ceil(x2) - x, (int) Math.ceil(y2) - y);

        return scissor == null ? bounds : scissor.intersection(bounds);
    }

    @Override
    public VertexConsumer vertex(float x, float y, float z)
    {
        if (this.count == this.colors.length)
        {
            this.numbers = Arrays.copyOf(this.numbers, this.numbers.length * 2);
            this.colors = Arrays.copyOf(this.colors, this.colors.length * 2);
        }

        this.numbers[this.count * NUMBERS] = x;
        this.numbers[this.count * NUMBERS + 1] = y;
        this.count += 1;

        return this;
    }

    @Override
    public VertexConsumer color(int argb)
    {
        this.colors[this.count - 1] = argb;

        return this;
    }

    @Override
    public VertexConsumer color(int red, int green, int blue, int alpha)
    {
        return this.color(alpha << 24 | red << 16 | green << 8 | blue);
    }

    @Override
    public VertexConsumer texture(float u, float v)
    {
        this.numbers[(this.count - 1) * NUMBERS + 2] = u;
        this.numbers[(this.count - 1) * NUMBERS + 3] = v;

        return this;
    }

    @Override
    public VertexConsumer overlay(int u, int v)
    {
        return this;
    }

    @Override
    public VertexConsumer light(int u, int v)
    {
        return this;
    }

    @Override
    public VertexConsumer normal(float x, float y, float z)
    {
        return this;
    }

    @Override
    public VertexConsumer lineWidth(float width)
    {
        return this;
    }

    public record State(
        RenderPipeline pipeline,
        TextureSetup textureSetup,
        float[] numbers,
        int[] colors,
        int count,
        @Nullable ScreenRect scissorArea,
        @Nullable ScreenRect bounds
    ) implements SimpleGuiElementRenderState
    {
        @Override
        public void setupVertices(VertexConsumer vertices)
        {
            for (int i = 0; i < this.count; i++)
            {
                vertices.vertex(this.numbers[i * NUMBERS], this.numbers[i * NUMBERS + 1], 0F)
                    .color(this.colors[i])
                    .texture(this.numbers[i * NUMBERS + 2], this.numbers[i * NUMBERS + 3])
                    .light(LightmapTextureManager.MAX_LIGHT_COORDINATE);
            }
        }
    }
}
