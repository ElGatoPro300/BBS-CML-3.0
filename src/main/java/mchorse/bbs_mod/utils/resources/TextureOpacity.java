package mchorse.bbs_mod.utils.resources;

import java.util.BitSet;
import java.util.List;
import java.util.function.IntBinaryOperator;

/**
 * Which texels of an image can be seen. A face with none of them is not worth working out: every program multiplies the opacity of the texel, so it is never
 * drawn. It is read and never changed, and compared by itself.
 */
public final class TextureOpacity
{
    private static final int ALPHA = 0xFF;
    /** Parts of a texel a face can go past the edge of one without reaching the next: only the rounding. */
    private static final float EDGE = 0.01F;

    private final int width;
    private final int height;
    private final BitSet seen;

    /**
     * @param width       the texels of what is shown: of one frame in an animated image, whose file has all of them, one next to the other
     * @param imageWidth  the ones of the file
     * @param rgba        the texel at a column and a row of the file, the top row first, as {@code 0xRRGGBBAA}
     */
    public static TextureOpacity of(int width, int height, int imageWidth, int imageHeight, IntBinaryOperator rgba)
    {
        BitSet seen = new BitSet(width * height);

        for (int y = 0; y < imageHeight; y++)
        {
            for (int x = 0; x < imageWidth; x++)
            {
                /* Of an animated one, what is seen in any of its frames */
                if ((rgba.applyAsInt(x, y) & ALPHA) != 0)
                {
                    seen.set(y % height * width + x % width);
                }
            }
        }

        return new TextureOpacity(width, height, seen);
    }

    private TextureOpacity(int width, int height, BitSet seen)
    {
        this.width = width;
        this.height = height;
        this.seen = seen;
    }

    /** @return whether nothing of a part of the image can be seen, given from 0 to 1; one that goes out of it can */
    public boolean isClear(float minU, float minV, float maxU, float maxV)
    {
        int left = (int) Math.floor(minU * this.width + EDGE);
        int top = (int) Math.floor(minV * this.height + EDGE);
        int right = Math.max(left + 1, (int) Math.ceil(maxU * this.width - EDGE));
        int bottom = Math.max(top + 1, (int) Math.ceil(maxV * this.height - EDGE));

        /* Written so a value that is not a number says no */
        if (!(minU <= maxU && minV <= maxV) || left < 0 || top < 0 || right > this.width || bottom > this.height)
        {
            return false;
        }

        for (int y = top; y < bottom; y++)
        {
            int next = this.seen.nextSetBit(y * this.width + left);

            if (next >= 0 && next < y * this.width + right)
            {
                return false;
            }
        }

        return true;
    }

    /** @return whether everything that can be seen here can be seen in one of the others at the same place, whatever their sizes are */
    public boolean isWithin(List<TextureOpacity> others)
    {
        BitSet left = (BitSet) this.seen.clone();

        /* The ones of the same size at once: a transition makes an image for each of its steps */
        for (TextureOpacity other : others)
        {
            if (other.width == this.width && other.height == this.height)
            {
                left.andNot(other.seen);
            }
        }

        for (int texel = left.nextSetBit(0); texel >= 0; texel = left.nextSetBit(texel + 1))
        {
            float u = (float) (texel % this.width) / this.width;
            float v = (float) (texel / this.width) / this.height;

            if (others.stream().allMatch((other) -> other.isClear(u, v, u + 1F / this.width, v + 1F / this.height)))
            {
                return false;
            }
        }

        return true;
    }
}
