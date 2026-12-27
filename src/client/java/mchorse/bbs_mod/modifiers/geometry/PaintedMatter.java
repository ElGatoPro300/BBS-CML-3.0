package mchorse.bbs_mod.modifiers.geometry;

import org.joml.Vector3f;

import java.util.function.IntSupplier;

/** Something with one color all over it, which is only worked out when somebody asks. */
public final class PaintedMatter implements PieceMatter
{
    private final IntSupplier source;
    private Integer color;

    /** @param source packed RGB, or -1 when it cannot be told */
    public PaintedMatter(IntSupplier source)
    {
        this.source = source;
    }

    @Override
    public int color(Vector3f point)
    {
        if (this.color == null)
        {
            this.color = this.source.getAsInt();
        }

        return this.color;
    }
}
