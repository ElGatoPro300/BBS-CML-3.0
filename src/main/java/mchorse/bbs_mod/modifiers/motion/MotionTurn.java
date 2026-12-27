package mchorse.bbs_mod.modifiers.motion;

import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * How something moves right now: a limb turns around its joint, so what is far from it goes fast and what is near hardly does. Zero-UI.
 *
 * @param before  from where it is to where it was an instant ago
 * @param fastest how far its fastest corner went since then, in the units of the root of the form
 * @param rate    how much faster each unit away from the pivot is, as a part of the fastest; 0 when it does not turn
 * @param turns   how much of the motion is a turn of its own, 0 when all of it goes the same way and 1 when a part of it stays where it is
 * @param pivot   the nearest point that stays where it is; its centre when it does not turn
 */
public record MotionTurn(Matrix4f before, float fastest, float rate, float turns, Vector3f pivot)
{
    /** The part of the way that is an instant. */
    private static final float NOW = 1F / 256F;
    /** A turn (radians) that is none. */
    private static final float NONE = 1.0E-6F;

    public static MotionTurn of(MotionCurve curve, GeometryPiece piece)
    {
        Matrix4f before = curve.at(NOW);
        Vector3f centre = piece.centre(new Vector3f());
        Vector3f corner = new Vector3f();
        Vector3f spare = new Vector3f();
        float fastest = 0F;
        float size = 0F;

        for (GeometryPiece.Part part : piece.parts())
        {
            for (int i = 0; i < 8; i++)
            {
                fastest = Math.max(fastest, goes(before, part.corner(i, corner), spare).length());
                size = Math.max(size, corner.distance(centre));
            }
        }

        Quaternionf back = before.getNormalizedRotation(new Quaternionf());
        Vector3f axis = new Vector3f(back.x, back.y, back.z).mul(back.w < 0F ? 2F : -2F);
        float angle = axis.length();

        if (!(angle > NONE) || !(fastest > 0F))
        {
            return new MotionTurn(before, fastest, 0F, 0F, centre);
        }

        Vector3f move = goes(before, centre, new Vector3f());
        float slowest = Math.max(0F, move.length() - angle * size);
        Vector3f pivot = axis.cross(move, spare).div(angle * angle).add(centre, new Vector3f());

        return new MotionTurn(before, fastest, angle / fastest, 1F - Math.min(1F, slowest / fastest), pivot);
    }

    private static Vector3f goes(Matrix4f before, Vector3f point, Vector3f dest)
    {
        return point.sub(before.transformPosition(point, dest), dest);
    }

    /** Where a point goes now, not of length 1: the further it goes, the longer. */
    public Vector3f goes(Vector3f point, Vector3f dest)
    {
        return goes(this.before, point, dest);
    }
}
