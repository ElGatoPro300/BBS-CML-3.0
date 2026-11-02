package mchorse.bbs_mod.modifiers.array;

import org.joml.Matrix4d;
import org.joml.Quaterniond;
import org.joml.Vector3d;

/**
 * The offset object of an Array: where another replay stands relative to the replay that carries the Array, as the
 * step of every copy. Both places are a position and a body yaw, which is all a replay places a form with (the
 * form is drawn in a frame that turns by minus the body yaw). Zero-UI.
 */
public final class ArrayObjectOffset
{
    private ArrayObjectOffset()
    {
    }

    /** Position (blocks) and body yaw (degrees) of a replay at a time. */
    public record Place(double x, double y, double z, double bodyYaw)
    {
    }

    /**
     * @return the transform of the target in the local frame of the carrier: its position, and its turn about
     *         Y; a replay that is the carrier gives no step
     */
    public static ArrayTransform relative(Place carrier, Place target)
    {
        Matrix4d inverse = frame(carrier).invert();
        Matrix4d relative = inverse.mul(frame(target));
        Vector3d move = relative.getTranslation(new Vector3d());
        Vector3d turn = new Vector3d();

        relative.getUnnormalizedRotation(new Quaterniond()).normalize().getEulerAnglesXYZ(turn);

        return new ArrayTransform(
            move.x, move.y, move.z, Math.toDegrees(turn.x), Math.toDegrees(turn.y), Math.toDegrees(turn.z), 1D, 1D, 1D
        );
    }

    /** From the space of the replay to the world: the same frame the film draws the form in. */
    private static Matrix4d frame(Place place)
    {
        return new Matrix4d().translation(place.x(), place.y(), place.z()).rotateY(Math.toRadians(-place.bodyYaw()));
    }
}
