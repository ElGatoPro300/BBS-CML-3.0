package mchorse.bbs_mod.modifiers.constraint;

import mchorse.bbs_mod.utils.MathUtils;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Where something is, how it is turned and its size: what a constraint starts from, and what it asks for. */
public record ConstraintPose(Vector3f place, Quaternionf turn, Vector3f size)
{
    private static final float EPSILON = 1E-6F;

    /** What is mirrored has a negative size along X, and a turn that is one: its top and its front are where the turn has them. */
    public static ConstraintPose of(Matrix4f matrix)
    {
        Vector3f size = matrix.getScale(new Vector3f());
        boolean mirrored = matrix.determinant3x3() < 0F;

        if (mirrored)
        {
            size.x = -size.x;
        }

        return new ConstraintPose(
            matrix.getTranslation(new Vector3f()), (mirrored ? new Matrix4f(matrix).scale(-1F, 1F, 1F) : matrix).getUnnormalizedRotation(new Quaternionf()), size
        );
    }

    /** To which side each axis of something with a size goes: -1 for the ones that are mirrored. */
    public static Vector3f getSides(Vector3f size)
    {
        return new Vector3f(size.x < 0F ? -1F : 1F, size.y < 0F ? -1F : 1F, size.z < 0F ? -1F : 1F);
    }

    /** A turn inside of something with a size, as it is seen from outside: the other way around where that is mirrored. The same takes it back. */
    public static Quaternionf mirror(Quaternionf turn, Vector3f size)
    {
        Vector3f sides = getSides(size);

        return new Quaternionf(turn.x * sides.y * sides.z, turn.y * sides.x * sides.z, turn.z * sides.x * sides.y, turn.w);
    }

    public boolean isFinite()
    {
        return this.place.isFinite() && this.turn.isFinite() && this.size.isFinite();
    }

    /** Takes a matrix that is at this pose towards another one. Only the difference is applied, so whatever else the matrix has stays. */
    public Matrix4f move(Matrix4f matrix, ConstraintPose goal, float influence)
    {
        ConstraintPose reached = this.towards(goal, influence);
        Matrix4f moved = new Matrix4f(matrix);
        Quaternionf change = new Quaternionf(reached.turn).mul(new Quaternionf(this.turn).conjugate());

        moved.set3x3(new Matrix3f().rotation(change).mul(matrix.get3x3(new Matrix3f())));
        moved.scale(this.getGrowth(reached));

        return moved.setTranslation(reached.place);
    }

    /** The pose some of the way to another one. */
    public ConstraintPose towards(ConstraintPose goal, float influence)
    {
        float amount = MathUtils.clamp(influence, 0F, 1F);

        return new ConstraintPose(
            this.place.lerp(goal.place, amount, new Vector3f()), this.turn.slerp(goal.turn, amount, new Quaternionf()), this.size.lerp(goal.size, amount, new Vector3f())
        );
    }

    /** How many times bigger another pose is, on each axis. */
    public Vector3f getGrowth(ConstraintPose other)
    {
        return new Vector3f(ratio(other.size.x, this.size.x), ratio(other.size.y, this.size.y), ratio(other.size.z, this.size.z));
    }

    private static float ratio(float size, float own)
    {
        return Math.abs(own) < EPSILON ? 1F : size / own;
    }
}
