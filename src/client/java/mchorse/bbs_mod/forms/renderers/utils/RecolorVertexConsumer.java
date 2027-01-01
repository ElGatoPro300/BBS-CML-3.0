package mchorse.bbs_mod.forms.renderers.utils;

import mchorse.bbs_mod.utils.colors.Color;

import com.mojang.blaze3d.vertex.VertexConsumer;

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
    public VertexConsumer vertex(double x, double y, double z)
    {
        return this.consumer.vertex(x, y, z);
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
    public VertexConsumer uv(float u, float v)
    {
        return this.consumer.uv(u, v);
    }

    @Override
    public VertexConsumer overlayCoords(int u, int v)
    {
        return this.consumer.overlayCoords(u, v);
    }

    @Override
    public VertexConsumer uv2(int u, int v)
    {
        return this.consumer.uv2(u, v);
    }

    @Override
    public VertexConsumer normal(float x, float y, float z)
    {
        return this.consumer.normal(x, y, z);
    }

    @Override
    public void endVertex()
    {
        this.consumer.endVertex();
    }

    @Override
    public void defaultColor(int red, int green, int blue, int alpha)
    {
        this.consumer.defaultColor(red, green, blue, alpha);
    }

    @Override
    public void unsetDefaultColor()
    {
        this.consumer.unsetDefaultColor();
    }
}
