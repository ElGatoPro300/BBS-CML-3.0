package mchorse.bbs_mod.text.render;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.render.VertexConsumerProvider;

import org.joml.Matrix4f;

import java.util.List;

/** Lines that the game draws as it does with any text. */
public record PlainTextArt(TextRenderer renderer, List<Line> lines) implements ITextArt
{
    public record Line(String text, int x, int y)
    {}

    @Override
    public void draw(float dx, float dy, int argb, Matrix4f matrix, VertexConsumerProvider provider, int light)
    {
        /* The game draws a text with less alpha than this as an opaque one */
        if ((argb >>> 24) < 4)
        {
            return;
        }

        for (Line line : this.lines)
        {
            this.renderer.draw(line.text(), line.x() + dx, line.y() + dy, argb, false, matrix, provider, TextRenderer.TextLayerType.NORMAL, 0, light);
        }
    }

    @Override
    public Object key()
    {
        return this;
    }
}
