package mchorse.bbs_mod.platform;

import net.minecraft.client.gui.font.glyphs.BakedGlyph;
import net.minecraft.network.chat.Style;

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
        glyph.renderChar(new BakedGlyph.GlyphInstance(0F, 0F, color, 0, glyph, Style.EMPTY.withItalic(italic).withBold(bold), shape.getBoldOffset(), 0F), matrix, consumer, light);
    }

    /** A line under or through the letters. */
    public static void bar(BakedGlyph glyph, float x1, float y1, float x2, float y2, float z, int color, Matrix4f matrix, VertexConsumer consumer, int light)
    {
        glyph.renderEffect(new BakedGlyph.Effect(x1, y1, x2, y2, z, color), matrix, consumer, light);
    }
}
