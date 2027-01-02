package mchorse.bbs_mod.client.renderer;

import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import org.joml.Matrix4f;

/** The texts of the game, drawn in the buffers of the mod. */
public final class TextHelper
{
    private TextHelper()
    {}

    public static void drawInBatch(Font font, FormattedCharSequence text, float x, float y, int color,
        boolean shadow, Matrix4f pose, MultiBufferSource consumers, Font.DisplayMode mode, int background, int light)
    {
        font.drawInBatch(text, x, y, color, shadow, pose, consumers, mode, background, light);
    }

    public static void drawInBatch(Font font, String text, float x, float y, int color,
        boolean shadow, Matrix4f pose, MultiBufferSource consumers, Font.DisplayMode mode, int background, int light)
    {
        font.drawInBatch(text, x, y, color, shadow, pose, consumers, mode, background, light);
    }

    public static void drawInBatch(Font font, Component text, float x, float y, int color,
        boolean shadow, Matrix4f pose, MultiBufferSource consumers, Font.DisplayMode mode, int background, int light)
    {
        font.drawInBatch(text, x, y, color, shadow, pose, consumers, mode, background, light);
    }
}
