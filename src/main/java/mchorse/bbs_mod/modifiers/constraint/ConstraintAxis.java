package mchorse.bbs_mod.modifiers.constraint;

import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** A side of a form. */
public enum ConstraintAxis
{
    X(1F, 0F, 0F), Y(0F, 1F, 0F), Z(0F, 0F, 1F), NEGATIVE_X(-1F, 0F, 0F), NEGATIVE_Y(0F, -1F, 0F), NEGATIVE_Z(0F, 0F, -1F);

    private final float x;
    private final float y;
    private final float z;

    private ConstraintAxis(float x, float y, float z)
    {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public static ConstraintAxis at(float value)
    {
        return values()[Math.max(0, Math.min(values().length - 1, Math.round(value)))];
    }

    public Vector3f get()
    {
        return new Vector3f(this.x, this.y, this.z);
    }

    /** Whether both are on the same line, so one cannot be the front while the other one is the top. */
    public boolean isAlong(ConstraintAxis axis)
    {
        return this.ordinal() % 3 == axis.ordinal() % 3;
    }

    /** The side that is the top: another one when it is on the line of the front. */
    public static Vector3f getTop(ConstraintAxis forward, ConstraintAxis up)
    {
        return (up.isAlong(forward) ? values()[(forward.ordinal() + 1) % 3] : up).get();
    }

    /**
     * The turn that puts a side of the form where the front is (Z) and another one where the top is (Y).
     *
     * @param up when it is on the line of the front, the next axis is the top
     */
    public static Quaternionf getTurn(ConstraintAxis forward, ConstraintAxis up)
    {
        Vector3f front = forward.get();
        Vector3f top = getTop(forward, up);

        return new Matrix3f(top.cross(front, new Vector3f()), top, front).transpose().getNormalizedRotation(new Quaternionf());
    }
}
