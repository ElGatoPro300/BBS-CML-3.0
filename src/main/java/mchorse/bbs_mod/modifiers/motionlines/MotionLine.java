package mchorse.bbs_mod.modifiers.motionlines;

import org.joml.Vector3f;

import java.util.function.IntSupplier;

/**
 * One line, from the form to its far end, in the space of the root of the form. Zero-UI.
 *
 * @param points  three numbers for each point, two points at least
 * @param along   how far along the line each point is, from 0 to 1
 * @param bone    the one it leaves from, or {@link mchorse.bbs_mod.modifiers.runtime.PieceReach#FORM} for what is outside of the bones
 * @param opacity how much of it is seen, above 0 and up to 1
 * @param color   gives the one of what it leaves from, packed RGB, or -1 when it cannot be told; {@code null} when it is painted as the form is
 */
public record MotionLine(float[] points, float[] along, String bone, float opacity, IntSupplier color)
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
