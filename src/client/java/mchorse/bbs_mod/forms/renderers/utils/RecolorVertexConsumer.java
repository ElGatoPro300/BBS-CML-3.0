package mchorse.bbs_mod.forms.renderers.utils;

import mchorse.bbs_mod.utils.colors.Color;

import org.joml.Matrix4fc;

import com.mojang.blaze3d.vertex.VertexConsumer;

/**
 * Multiplies incoming vertex colors by a form tint.
 *
 * <p>Iris/Sodium mixins that write packed ARGB outside {@link #setColor(int, int, int, int)}
 * read the active tint via {@link #getActiveColor()} (thread-local), not a public static.</p>
 */
public class RecolorVertexConsumer implements VertexConsumer
{
    private static final ThreadLocal<Color> ACTIVE_COLOR = new ThreadLocal<>();

    protected VertexConsumer consumer;
    protected Color color;

    public static void setActiveColor(Color color)
    {
        ACTIVE_COLOR.set(color);
    }

    public static Color getActiveColor()
    {
        return ACTIVE_COLOR.get();
    }

    public static void clearActiveColor()
    {
        ACTIVE_COLOR.remove();
    }

    public RecolorVertexConsumer(VertexConsumer consumer, Color color)
    {
        this.consumer = consumer;
        this.color = color;
        setActiveColor(color);
    }

    @Override
    public VertexConsumer addVertex(float x, float y, float z)
    {
        return this.consumer.addVertex(x, y, z);
    }

    @Override
    public VertexConsumer addVertex(Matrix4fc matrix, float x, float y, float z)
    {
        return this.consumer.addVertex(matrix, x, y, z);
    }

    @Override
    public VertexConsumer setColor(int red, int green, int blue, int alpha)
    {
        red = (int) (this.color.r * red);
        green = (int) (this.color.g * green);
        blue = (int) (this.color.b * blue);
        alpha = (int) (this.color.a * alpha);

        return this.consumer.setColor(red, green, blue, alpha);
    }

    @Override
    public VertexConsumer setColor(int argb)
    {
        int a = (argb >> 24) & 0xFF;
        int r = (argb >> 16) & 0xFF;
        int g = (argb >> 8) & 0xFF;
        int b = argb & 0xFF;

        return this.setColor(r, g, b, a);
    }

    @Override
    public VertexConsumer setUv(float u, float v)
    {
        return this.consumer.setUv(u, v);
    }

    @Override
    public VertexConsumer setUv1(int u, int v)
    {
        return this.consumer.setUv1(u, v);
    }

    @Override
    public VertexConsumer setUv2(int u, int v)
    {
        return this.consumer.setUv2(u, v);
    }

    @Override
    public VertexConsumer setUv3(float u, float v)
    {
        return this.consumer.setUv3(u, v);
    }

    @Override
    public VertexConsumer setNormal(float x, float y, float z)
    {
        return this.consumer.setNormal(x, y, z);
    }

    @Override
    public VertexConsumer setLineWidth(float width)
    {
        return this.consumer.setLineWidth(width);
    }
}
