package mchorse.bbs_mod.modifiers.outlinegeometry;

/**
 * The colors of the six sides of a cube, packed ARGB each. Used by the Faces mode of an Outline (Geometry). Zero-UI.
 */
public record OutlineFaceColors(int front, int right, int back, int left, int top, int bottom)
{
    /** The six sides white, as a new modifier has them. */
    public static final OutlineFaceColors DEFAULT = uniform(0xFFFFFFFF);

    /** All six sides with the same color. */
    public static OutlineFaceColors uniform(int argb)
    {
        return new OutlineFaceColors(argb, argb, argb, argb, argb, argb);
    }

    public int get(OutlineFace face)
    {
        return switch (face)
        {
            case FRONT -> this.front;
            case RIGHT -> this.right;
            case BACK -> this.back;
            case LEFT -> this.left;
            case TOP -> this.top;
            case BOTTOM -> this.bottom;
        };
    }

    /** The same colors with the alpha of each multiplied by an opacity (0 to 1). */
    public OutlineFaceColors withOpacity(float opacity)
    {
        return new OutlineFaceColors(
            fade(this.front, opacity),
            fade(this.right, opacity),
            fade(this.back, opacity),
            fade(this.left, opacity),
            fade(this.top, opacity),
            fade(this.bottom, opacity)
        );
    }

    /** Whether any side is not fully transparent. */
    public boolean isVisible()
    {
        for (OutlineFace face : OutlineFace.values())
        {
            if ((this.get(face) >>> 24) > 0)
            {
                return true;
            }
        }

        return false;
    }

    /** The color with its alpha multiplied by an opacity; a non-finite opacity leaves it unchanged. */
    static int fade(int argb, float opacity)
    {
        float factor = Float.isFinite(opacity) ? Math.max(0F, Math.min(1F, opacity)) : 1F;
        int alpha = Math.round((argb >>> 24) * factor);

        return alpha << 24 | argb & 0xFFFFFF;
    }
}
