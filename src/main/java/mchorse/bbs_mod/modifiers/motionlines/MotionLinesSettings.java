package mchorse.bbs_mod.modifiers.motionlines;

import mchorse.bbs_mod.modifiers.motion.MotionSettings;

import org.joml.Vector3f;

/**
 * A Motion Lines with its parameters already read. Zero-UI.
 *
 * @param count        the lines of each piece
 * @param length       times the way of the point a line starts at
 * @param maxLength    the longest one gets, in blocks; 0 is no limit. For a body part it is measured on what it hangs from ({@code GeometryCarrier})
 * @param lengthRandom how much shorter the shortest ones are, 0 to 1
 * @param width        blocks
 * @param taper        how much thinner the far end is, 0 to 1: at 1 it is a point
 * @param spread       times the box of the piece on each axis: where they start
 * @param gap          blocks between the side of the form a line comes out of and its start
 * @param startColor   ARGB, next to the form
 * @param endColor     ARGB, at the far end
 * @param textured     whether both are multiplied by the average color of what each line leaves from
 * @param strength     how strong the modifier is, 0 to 1: their opacity
 */
public record MotionLinesSettings(
    MotionSettings motion, int count, float length, float maxLength, float lengthRandom, float width, float taper, Vector3f spread, float gap,
    int startColor, int endColor, boolean textured, int seed, boolean luminous, float strength
)
{
    /** Whether there is anything to see of the lines. */
    public boolean isSeen()
    {
        return this.count > 0 && this.length > 0F && this.width > 0F && (this.startColor | this.endColor) >>> 24 != 0;
    }
}
