package mchorse.bbs_mod.forms.renderers.utils;

import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.render.VertexConsumer;

import org.joml.Matrix4fc;

/**
 * Multiplies incoming vertex colors by a form tint.
 *
 * <p>Iris/Sodium mixins that write packed ARGB outside {@link #color(int, int, int, int)}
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
    public VertexConsumer vertex(float x, float y, float z)
    {
        return this.consumer.vertex(x, y, z);
    }

    @Override
    public VertexConsumer vertex(Matrix4fc matrix, float x, float y, float z)
    {
        return this.consumer.vertex(matrix, x, y, z);
    }

    @Override
    public VertexConsumer color(int red, int green, int blue, int alpha)
    {
        red = (int) (this.color.r * red);
        green = (int) (this.color.g * green);
        blue = (int) (this.color.b * blue);
        alpha = (int) (this.color.a * alpha);

        return this.consumer.color(red, green, blue, alpha);
    }

    @Override
    public VertexConsumer color(int argb)
    {
        int a = (argb >> 24) & 0xFF;
        int r = (argb >> 16) & 0xFF;
        int g = (argb >> 8) & 0xFF;
        int b = argb & 0xFF;

        return this.color(r, g, b, a);
    }

    @Override
    public VertexConsumer texture(float u, float v)
    {
        return this.consumer.texture(u, v);
    }

    @Override
    public VertexConsumer overlay(int u, int v)
    {
        return this.consumer.overlay(u, v);
    }

    @Override
    public VertexConsumer light(int u, int v)
    {
        return this.consumer.light(u, v);
    }

    @Override
    public VertexConsumer normal(float x, float y, float z)
    {
        return this.consumer.normal(x, y, z);
    }

    @Override
    public VertexConsumer lineWidth(float width)
    {
        return this.consumer.lineWidth(width);
    }
}
