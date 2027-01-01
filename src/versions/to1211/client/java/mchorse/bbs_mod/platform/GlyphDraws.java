package mchorse.bbs_mod.platform;

import net.minecraft.client.gui.font.glyphs.BakedGlyph;

import org.joml.Matrix4f;

import com.mojang.blaze3d.font.GlyphInfo;
import com.mojang.blaze3d.vertex.VertexConsumer;

/** Draws the letters of the fonts of the game. */
public final class GlyphDraws
{
    private GlyphDraws()
    {}

    public static void letter(BakedGlyph glyph, GlyphInfo shape, boolean bold, boolean italic, int color, Matrix4f matrix, VertexConsumer consumer, int light)
    {
        for (int i = 0; i < (bold ? 2 : 1); i++)
        {
            glyph.render(italic, i * shape.getBoldOffset(), 0F, matrix, consumer, red(color), green(color), blue(color), alpha(color), light);
        }
    }

    /** A line under or through the letters. */
    public static void bar(BakedGlyph glyph, float x1, float y1, float x2, float y2, float z, int color, Matrix4f matrix, VertexConsumer consumer, int light)
    {
        glyph.renderEffect(new BakedGlyph.Effect(x1, y1, x2, y2, z, red(color), green(color), blue(color), alpha(color)), matrix, consumer, light);
    }

    private static float alpha(int color)
    {
        return (color >>> 24) / 255F;
    }

    private static float red(int color)
    {
        return (color >> 16 & 0xFF) / 255F;
    }

    private static float green(int color)
    {
        return (color >> 8 & 0xFF) / 255F;
    }

    private static float blue(int color)
    {
        return (color & 0xFF) / 255F;
    }
}
