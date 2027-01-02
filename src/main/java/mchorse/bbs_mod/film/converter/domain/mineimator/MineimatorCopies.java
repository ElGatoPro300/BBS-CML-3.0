package mchorse.bbs_mod.film.converter.domain.mineimator;

import org.joml.Matrix4d;
import org.joml.Vector3d;

import java.util.List;

/** What an object takes from another one that is not its parent: its turn, its place, its scale, or where it looks at. */
final class MineimatorCopies
{
    private static final List<MineimatorValue> TARGETS = List.of(
        MineimatorValue.ROT_TARGET, MineimatorValue.LOOK_AT_TARGET, MineimatorValue.POS_TARGET, MineimatorValue.SCALE_TARGET, MineimatorValue.BEND_IK_TARGET
    );

    private MineimatorCopies()
    {}

    static boolean has(MineimatorNode node)
    {
        for (MineimatorValue target : TARGETS)
        {
            if (node.getTarget(target) != null)
            {
                return true;
            }
        }

        return false;
    }

    static Matrix4d apply(MineimatorNode node, Matrix4d matrix)
    {
        return apply(node, matrix, null);
    }

    /**
     * @param whole the target that is taken whole, whatever its amount is, with nothing after it; or {@code null}
     */
    static Matrix4d apply(MineimatorNode node, Matrix4d matrix, MineimatorValue whole)
    {
        MineimatorNode rotation = node.getTarget(MineimatorValue.ROT_TARGET);
        MineimatorNode position = node.getTarget(MineimatorValue.POS_TARGET);
        MineimatorNode look = node.getTarget(MineimatorValue.LOOK_AT_TARGET);
        MineimatorNode scale = node.getTarget(MineimatorValue.SCALE_TARGET);

        if (rotation != null)
        {
            matrix = copyRotation(node, rotation, matrix, whole == MineimatorValue.ROT_TARGET ? 1D : node.get(MineimatorValue.COPY_ROT_BLEND));
        }

        if (whole == MineimatorValue.ROT_TARGET)
        {
            return matrix;
        }

        if (position != null)
        {
            copyPosition(node, position, matrix, whole == MineimatorValue.POS_TARGET ? 1D : node.get(MineimatorValue.COPY_POS_BLEND));
        }

        if (whole == MineimatorValue.POS_TARGET)
        {
            return matrix;
        }

        if (look != null)
        {
            matrix = lookAt(node, look, matrix, whole == MineimatorValue.LOOK_AT_TARGET ? 1D : node.get(MineimatorValue.LOOK_AT_BLEND));
        }

        if (whole == MineimatorValue.LOOK_AT_TARGET)
        {
            return matrix;
        }

        if (scale != null)
        {
            matrix.scale(getScale(node, scale, whole == MineimatorValue.SCALE_TARGET ? 1D : node.get(MineimatorValue.COPY_SCALE_BLEND)));
        }

        return matrix;
    }

    private static Matrix4d copyRotation(MineimatorNode node, MineimatorNode target, Matrix4d matrix, double blend)
    {
        Matrix4d other = MineimatorMath.removeScale(target.matrix);

        if (target.bends() && node.is(MineimatorValue.COPY_ROT_BEND))
        {
            other.mul(target.createBend(target.bend));
        }

        Vector3d angles = MineimatorMath.getRotation(MineimatorMath.rotate(other, node.vector(MineimatorValue.COPY_ROT_OFFSET_X)));

        for (int i = 0; i < 3; i++)
        {
            if (!node.is(MineimatorValue.COPY_ROT_X.axis(i)))
            {
                angles.setComponent(i, 0D);
            }
        }

        return turn(matrix, angles, blend);
    }

    private static Matrix4d lookAt(MineimatorNode node, MineimatorNode target, Matrix4d matrix, double blend)
    {
        Vector3d direction = target.getPosition().sub(matrix.getTranslation(new Vector3d()));
        Vector3d angles = new Vector3d();

        if (direction.lengthSquared() > 0D)
        {
            angles.x = -Math.toDegrees(Math.asin(direction.z / direction.length()));
            angles.z = 90D - Math.toDegrees(Math.atan2(direction.y, direction.x));
        }

        Matrix4d looking = MineimatorMath.rotate(MineimatorMath.rotate(new Matrix4d(), angles), node.vector(MineimatorValue.LOOK_AT_OFFSET_X));

        return turn(matrix, MineimatorMath.getRotation(looking), blend);
    }

    /** The matrix with its turn between the one it has and another one, each angle by itself. */
    private static Matrix4d turn(Matrix4d matrix, Vector3d angles, double blend)
    {
        Vector3d own = MineimatorMath.getRotation(MineimatorMath.removeScale(matrix));

        return MineimatorMath.rotate(MineimatorMath.removeRotation(matrix), own.lerp(angles, blend));
    }

    private static void copyPosition(MineimatorNode node, MineimatorNode target, Matrix4d matrix, double blend)
    {
        Vector3d copied = getPosition(node, target);
        Vector3d position = matrix.getTranslation(new Vector3d());

        blendPosition(node, position, copied, blend);
        matrix.setTranslation(position);
    }

    /** Where the place of an object is when it is measured from another one. */
    static Vector3d getPosition(MineimatorNode node, MineimatorNode target)
    {
        Vector3d place = node.vector(MineimatorValue.POS_X).add(node.vector(MineimatorValue.COPY_POS_OFFSET_X));

        if (!node.is(MineimatorValue.COPY_POS_CHILD))
        {
            return place.add(target.getPosition());
        }

        Matrix4d holder = new Matrix4d(target.matrix);

        if (target.bends() && node.is(MineimatorValue.COPY_POS_BEND))
        {
            holder.mul(target.createBend(target.bend));
        }

        return holder.transformPosition(place);
    }

    static void blendPosition(MineimatorNode node, Vector3d position, Vector3d copied, double blend)
    {
        for (int i = 0; i < 3; i++)
        {
            if (node.is(MineimatorValue.COPY_POS_X.axis(i)))
            {
                position.setComponent(i, position.get(i) + (copied.get(i) - position.get(i)) * blend);
            }
        }
    }

    private static Vector3d getScale(MineimatorNode node, MineimatorNode target, double blend)
    {
        Vector3d scale = node.vector(MineimatorValue.SCA_X);
        Vector3d other = target.vector(MineimatorValue.SCA_X);

        for (int i = 0; i < 3; i++)
        {
            if (node.is(MineimatorValue.COPY_SCALE_X.axis(i)))
            {
                scale.setComponent(i, scale.get(i) + (other.get(i) - scale.get(i)) * blend);
            }
        }

        return scale;
    }
}
