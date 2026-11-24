package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;

import org.joml.Matrix4f;

/**
 * Where the gradient of a body part is laid: along the height of the owner form, so it runs on from the base to the part instead of starting again at its own feet. The anchor is the box of
 * the owner, the box of the part, and the matrix that takes a position of the model of the part to the model of the owner; the paint of a gradient that comes from an ancestor reads it
 * (see {@link OutlineGradientPaint#row}). It is made when the part draws and it travels with the draws that run later, as the group of its shells does. Render thread only.
 *
 * @param owner       the box of the model of the owner form
 * @param self        the box of the model of the part
 * @param partToOwner the matrix from the space of the model of the part to the one of the owner
 */
public record OutlineGradientAnchor(ColorBounds owner, ColorBounds self, Matrix4f partToOwner)
{
    private static OutlineGradientAnchor current;

    /** @return the anchor of the draw that is running, or {@code null} */
    public static OutlineGradientAnchor current()
    {
        return current;
    }

    /** Runs a draw with an anchor (or none), putting the previous one back. */
    public static void with(OutlineGradientAnchor anchor, Runnable draw)
    {
        OutlineGradientAnchor previous = current;

        current = anchor;

        try
        {
            draw.run();
        }
        finally
        {
            current = previous;
        }
    }
}
