package mchorse.bbs_mod.film.converter.domain.mineimator;

import org.joml.Matrix4d;
import org.joml.Vector3d;
import org.joml.Vector4d;

/**
 * Places in the axes of a model file and of the world of the game (the height is Y), which are the same ones, and the numbers a
 * track saves for them.
 */
public final class MineimatorPlacement
{
    /** The units of a block. */
    public static final double BLOCK = 16D;

    /** How many times a skewed matrix is fitted, which is enough for it not to change anymore. */
    private static final int FITS = 24;
    /** The volume of what has no turn of its own. */
    private static final double FLAT = 1E-9D;
    private static final double SHEARED = 0.02D;
    private static final Matrix4d SWAP = new Matrix4d(1D, 0D, 0D, 0D, 0D, 0D, 1D, 0D, 0D, 1D, 0D, 0D, 0D, 0D, 0D, 1D);

    private MineimatorPlacement()
    {}

    /** From the axes of a project to the ones of a model file. */
    public static Matrix4d toFile(Matrix4d matrix)
    {
        return new Matrix4d(SWAP).mul(matrix).mul(SWAP);
    }

    /** From units to blocks. */
    public static Matrix4d toBlocks(Matrix4d matrix)
    {
        Vector3d position = matrix.getTranslation(new Vector3d()).div(BLOCK);

        return new Matrix4d(matrix).setTranslation(position);
    }

    /** From blocks to units. */
    static Matrix4d toUnits(Matrix4d blocks)
    {
        return new Matrix4d(blocks).setTranslation(blocks.getTranslation(new Vector3d()).mul(BLOCK));
    }

    /** The place, three angles in radians and a scale that a track saves, as a matrix. */
    static Matrix4d read(double[] value)
    {
        return new Matrix4d().translation(value[0], value[1], value[2]).rotateZYX(value[5], value[4], value[3]).scale(value[6], value[7], value[8]);
    }

    /**
     * Writes a place, three angles in radians and a scale.
     *
     * @param previous what it wrote a frame before, or {@code null}
     * @return whether the numbers say it all: a matrix can be skewed, which they cannot
     */
    static boolean write(Matrix4d matrix, double[] to, double[] previous)
    {
        return write(matrix, new Matrix4d(), to, previous);
    }

    /**
     * Finds the turn and the scale that are the closest to a skewed matrix, going from one to the other.
     *
     * @param turn where it starts from
     */
    private static void fit(Matrix4d skewed, Matrix4d turn, Vector3d scale)
    {
        Matrix4d best = new Matrix4d(turn);

        for (int i = 0; i < FITS; i++)
        {
            for (int j = 0; j < 3; j++)
            {
                scale.setComponent(j, Math.max(0D, best.getColumn(j, new Vector3d()).dot(skewed.getColumn(j, new Vector3d()))));
            }

            Matrix4d closest = new Matrix4d(skewed).scale(scale);

            if (Math.abs(closest.determinant()) < FLAT)
            {
                break;
            }

            /* The turn of a matrix is where the mean of it and its inverse transposed ends */
            for (int j = 0; j < FITS; j++)
            {
                closest.add(closest.invert(new Matrix4d()).transpose()).scale(0.5D);
                closest.m33(1D);
            }

            best.set(closest);
        }

        turn.set(best);
    }

    /** @param axes the turn to the axes it is scaled along */
    static boolean write(Matrix4d matrix, Matrix4d axes, double[] to, double[] previous)
    {
        Matrix4d turn = MineimatorMath.removePosition(matrix).mul(axes);
        Vector3d scale = turn.getScale(new Vector3d());
        boolean straight = true;

        for (int i = 0; i < 3; i++)
        {
            double size = scale.get(i);
            Vector3d column = turn.getColumn(i, new Vector3d());

            for (int j = 0; j < i; j++)
            {
                Vector3d before = turn.getColumn(j, new Vector3d());
                double along = column.dot(before);

                straight &= Math.abs(along) <= SHEARED * size;
                column.sub(before.mul(along));
            }

            /* Nothing is left of an object without size, so its turn does not matter */
            if (column.length() > 0.0001D * size && size > 0D)
            {
                column.normalize();
            }
            else
            {
                column.set(i == 0 ? 1D : 0D, i == 1 ? 1D : 0D, i == 2 ? 1D : 0D);
            }

            turn.setColumn(i, new Vector4d(column, 0D));
        }

        if (!straight)
        {
            fit(MineimatorMath.removePosition(matrix).mul(axes), turn, scale);
        }

        turn.mul(axes.transpose(new Matrix4d()));

        Vector3d near = previous == null ? null : new Vector3d(previous[3], previous[4], previous[5]);
        Vector3d angles = MineimatorRotation.of(turn, near);

        for (int i = 0; i < 3; i++)
        {
            to[i] = matrix.get(3, i);
            to[i + 3] = angles.get(i);
            to[i + 6] = scale.get(i);
        }

        return straight;
    }
}
