package mchorse.bbs_mod.modifiers.outline;

import mchorse.bbs_mod.modifiers.outlinegradient.OutlineGradient;

import java.util.List;

/**
 * The custom gradient of an Outline (Visual). The outline is a post-process on the silhouette, so the gradient lies on the <b>screen</b>:
 * the colors (as the Geometry outline has them) run along an axis at an angle, shifted by an offset, repeating as many times as the cycles
 * say. Zero-UI; the numbers are brought into range so a keyframe or a rule cannot send a non-finite one to the renderer.
 *
 * @param colors the colors and how many times they repeat (the transform of the space of the form is not used here)
 * @param angle  the direction of the axis on the screen, in degrees: 0 runs from left to right and 90 from bottom to top
 * @param offset how far the colors are shifted along the axis, in cycles
 * @param active whether the outline is in the gradient mode (the empty gradient of a plain style is not, whatever its colors)
 */
public record OutlineScreenGradient(OutlineGradient colors, float angle, float offset, boolean active)
{
    /** What a style without a gradient carries, so two styles that look the same are equal. */
    public static final OutlineScreenGradient NONE = new OutlineScreenGradient(OutlineGradient.DEFAULT, 0F, 0F, false);

    public static OutlineScreenGradient of(List<OutlineGradient.Stop> stops, float cycles, float angle, float offset)
    {
        return new OutlineScreenGradient(
            OutlineGradient.of(stops, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, cycles),
            Float.isFinite(angle) ? angle : 0F,
            Float.isFinite(offset) ? offset : 0F,
            true
        );
    }

    /** The same gradient with the alpha of every color multiplied by an opacity (0 to 1). */
    public OutlineScreenGradient withOpacity(float opacity)
    {
        if (!this.active)
        {
            return this;
        }

        return new OutlineScreenGradient(this.colors.withOpacity(opacity), this.angle, this.offset, this.active);
    }
}
