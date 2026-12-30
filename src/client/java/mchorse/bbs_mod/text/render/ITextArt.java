package mchorse.bbs_mod.text.render;

import net.minecraft.client.render.VertexConsumerProvider;

import org.joml.Matrix4f;

/** A text that was laid out. The passes that draw the letters again (outlines, glow, glints, picking) only know this. */
public interface ITextArt
{
    /** Draws the letters. Their formatting colors go over the given one. */
    void draw(float dx, float dy, int argb, Matrix4f matrix, VertexConsumerProvider provider, int light);

    /** Draws the letters with the fill of their style: the given color, or from it to the other one. */
    default void drawFill(int argb, int gradient, Matrix4f matrix, VertexConsumerProvider provider, int light)
    {
        this.draw(0F, 0F, argb, matrix, provider, light);
    }

    /** What is equal while the letters stay the same and in the same place. */
    Object key();
}
