package mchorse.bbs_mod.modifiers.motionlines;

import org.joml.Vector3f;

/**
 * One line, from the form to its far end, in the space of the root of the form. Zero-UI.
 *
 * @param points  three numbers for each point, two points at least
 * @param along   how far along the line each point is, from 0 to 1
 * @param bone    the one it leaves from, or {@link mchorse.bbs_mod.modifiers.runtime.PieceReach#FORM} for what is outside of the bones
 * @param opacity how much of it is seen, above 0 and up to 1
 */
public record MotionLine(float[] points, float[] along, String bone, float opacity)
{
    public int size()
    {
        return this.along.length;
    }

    public Vector3f point(int index, Vector3f dest)
    {
        return dest.set(this.points[index * 3], this.points[index * 3 + 1], this.points[index * 3 + 2]);
    }
}
