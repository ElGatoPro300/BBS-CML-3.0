package mchorse.bbs_mod.modifiers.array;

import org.joml.Matrix4d;
import org.joml.Quaterniond;
import org.joml.Vector3d;

/**
 * The offset object of an Array: where another replay stands relative to the replay that carries the Array, as the
 * step of every copy. A replay places a form with a position and a body yaw (the form is drawn in a frame that
 * turns by minus the body yaw), and its groups go on top of that. Zero-UI.
 */
public final class ArrayObjectOffset
{
    private static final double SINGULAR = 1.0E-12D;

    private ArrayObjectOffset()
    {
    }

    /** Position (blocks) and body yaw (degrees) of a replay at a time. */
    public record Place(double x, double y, double z, double bodyYaw)
    {
    }

    /**
     * @return the transform of the target in the local frame of the carrier; a replay that is the carrier gives no step, nor does one that has no size
     */
    public static ArrayTransform relative(Matrix4d carrier, Matrix4d target)
    {
        return Math.abs(carrier.determinant()) < SINGULAR ? ArrayTransform.IDENTITY : fromMatrix(new Matrix4d(carrier).invert().mul(target));
    }

    /**
     * The transform a matrix makes: its translation, its rotation (degrees, X then Y then Z) and the length of its
     * columns as the scale. A shear cannot be told apart and reads as the closest rotation and scale.
     */
    public static ArrayTransform fromMatrix(Matrix4d matrix)
    {
        Vector3d move = matrix.getTranslation(new Vector3d());
        Vector3d scale = matrix.getScale(new Vector3d());
        Vector3d turn = new Vector3d();

        matrix.getUnnormalizedRotation(new Quaterniond()).normalize().getEulerAnglesXYZ(turn);

        return new ArrayTransform(
            move.x, move.y, move.z, Math.toDegrees(turn.x), Math.toDegrees(turn.y), Math.toDegrees(turn.z), scale.x, scale.y, scale.z
        );
    }

    /**
     * The transform between two others: translation and scale mix straight, the rotation takes the short way round.
     * A missing object is the identity, so a change to or from none moves the step towards or away from nothing.
     *
     * @param mix 0 for {@code a}, 1 for {@code b}
     */
    public static ArrayTransform blend(ArrayTransform a, ArrayTransform b, double mix)
    {
        Quaterniond from = new Quaterniond().rotationXYZ(Math.toRadians(a.rx()), Math.toRadians(a.ry()), Math.toRadians(a.rz()));
        Quaterniond to = new Quaterniond().rotationXYZ(Math.toRadians(b.rx()), Math.toRadians(b.ry()), Math.toRadians(b.rz()));
        Vector3d turn = new Vector3d();

        from.slerp(to, mix).getEulerAnglesXYZ(turn);

        return new ArrayTransform(
            a.tx() + (b.tx() - a.tx()) * mix, a.ty() + (b.ty() - a.ty()) * mix, a.tz() + (b.tz() - a.tz()) * mix,
            Math.toDegrees(turn.x), Math.toDegrees(turn.y), Math.toDegrees(turn.z),
            a.sx() + (b.sx() - a.sx()) * mix, a.sy() + (b.sy() - a.sy()) * mix, a.sz() + (b.sz() - a.sz()) * mix
        );
    }

    /** From the space of the replay to the world: the same frame the film draws the form in. */
    public static Matrix4d frame(Place place)
    {
        return new Matrix4d().translation(place.x(), place.y(), place.z()).rotateY(Math.toRadians(-place.bodyYaw()));
    }
}
