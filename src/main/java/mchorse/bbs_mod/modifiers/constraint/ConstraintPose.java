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

    public static ConstraintPose of(Matrix4f matrix)
    {
        return new ConstraintPose(matrix.getTranslation(new Vector3f()), matrix.getNormalizedRotation(new Quaternionf()), matrix.getScale(new Vector3f()));
    }

    public boolean isFinite()
    {
        return this.place.isFinite() && this.turn.isFinite() && this.size.isFinite();
    }

    /** Takes a matrix that is at this pose towards another one. Only the difference is applied, so whatever else the matrix has stays. */
    public Matrix4f move(Matrix4f matrix, ConstraintPose goal, float influence)
    {
        float amount = MathUtils.clamp(influence, 0F, 1F);
        Matrix4f moved = new Matrix4f(matrix);
        Quaternionf change = this.turn.slerp(goal.turn, amount, new Quaternionf()).mul(new Quaternionf(this.turn).conjugate());
        Vector3f size = this.size.lerp(goal.size, amount, new Vector3f());

        moved.set3x3(new Matrix3f().rotation(change).mul(matrix.get3x3(new Matrix3f())));
        moved.scale(ratio(size.x, this.size.x), ratio(size.y, this.size.y), ratio(size.z, this.size.z));

        return moved.setTranslation(this.place.lerp(goal.place, amount, new Vector3f()));
    }

    private static float ratio(float size, float own)
    {
        return Math.abs(own) < EPSILON ? 1F : size / own;
    }
}
