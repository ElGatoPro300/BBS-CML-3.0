package mchorse.bbs_mod.modifiers.constraint;

import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.joml.Vector3f;

/**
 * Some axes that things are measured in, and also the numbers of something in them: a place, a turn and a size. The place is exact, as the one of
 * the world can be very far from what is drawn.
 */
public record ConstraintFrame(Vector3d place, Quaternionf turn, Vector3f size)
{
    private static final double EPSILON = 1E-9D;

    /** The axes the poses are already in. */
    public static ConstraintFrame none()
    {
        return at(new Vector3d());
    }

    public static ConstraintFrame at(Vector3d place)
    {
        return new ConstraintFrame(place, new Quaternionf(), new Vector3f(1F));
    }

    public static ConstraintFrame of(ConstraintPose pose)
    {
        return new ConstraintFrame(new Vector3d(pose.place()), pose.turn(), pose.size());
    }

    /** What something is in these axes. */
    public ConstraintFrame toLocal(ConstraintFrame value)
    {
        Vector3d local = new Quaternionf(this.turn).conjugate().transform(new Vector3d(value.place).sub(this.place));

        return new ConstraintFrame(
            local.set(divide(local.x, this.size.x), divide(local.y, this.size.y), divide(local.z, this.size.z)),
            ConstraintPose.mirror(new Quaternionf(this.turn).conjugate().mul(value.turn), this.size),
            new Vector3f((float) divide(value.size.x, this.size.x), (float) divide(value.size.y, this.size.y), (float) divide(value.size.z, this.size.z))
        );
    }

    public ConstraintFrame toLocal(ConstraintPose pose)
    {
        return this.toLocal(of(pose));
    }

    /** The other way around: the pose of something that is known in these axes. */
    public ConstraintPose toPose(ConstraintFrame local)
    {
        Vector3d place = new Vector3d(local.place).mul(this.size.x, this.size.y, this.size.z);

        return new ConstraintPose(
            this.turn.transform(place).add(this.place).get(new Vector3f()),
            new Quaternionf(this.turn).mul(ConstraintPose.mirror(local.turn, this.size)),
            new Vector3f(local.size).mul(this.size)
        );
    }

    private static double divide(double value, double size)
    {
        return Math.abs(size) < EPSILON ? 0D : value / size;
    }
}
