package mchorse.bbs_mod.client.renderer;

import mchorse.bbs_mod.client.render.MultiBufferSource;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.VertexConsumer;

/**
 * 26.2 text rendering bridge to draw batch text to BBS vertex consumers.
 * Replaces Font.drawInBatch which Mojang removed in 26.2.
 */
public final class TextHelper
{
    public static void drawInBatch(Font font, FormattedCharSequence text, float x, float y, int color,
        boolean dropShadow, Matrix4f pose, MultiBufferSource consumers, Font.DisplayMode displayMode,
        int backgroundColor, int light)
    {
        Font.PreparedText preparedText = font.prepareText(text, x, y, color, dropShadow, false, backgroundColor);

        preparedText.visit(createVisitor(displayMode, consumers, pose, light));
    }

    public static void drawInBatch(Font font, String text, float x, float y, int color,
        boolean dropShadow, Matrix4f pose, MultiBufferSource consumers, Font.DisplayMode displayMode,
        int backgroundColor, int light)
    {
        Font.PreparedText preparedText = font.prepareText(text, x, y, color, dropShadow, backgroundColor);

        preparedText.visit(createVisitor(displayMode, consumers, pose, light));
    }

    private static Font.GlyphVisitor createVisitor(Font.DisplayMode displayMode, MultiBufferSource consumers, Matrix4f pose, int light)
    {
        return new Font.GlyphVisitor()
        {
            @Override
            public void acceptRenderable(TextRenderable renderable)
            {
                RenderType layer = renderable.renderType(displayMode);
                VertexConsumer consumer = consumers.getBuffer(layer);

                renderable.render(pose, consumer, light, false);
            }
        };
    }

    public static void drawInBatch(Font font, Component text, float x, float y, int color,
        boolean dropShadow, Matrix4f pose, MultiBufferSource consumers, Font.DisplayMode displayMode,
        int backgroundColor, int light)
    {
        drawInBatch(font, text.getVisualOrderText(), x, y, color, dropShadow, pose, consumers, displayMode, backgroundColor, light);
    }

    private TextHelper()
    {}
}
