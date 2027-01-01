package mchorse.bbs_mod.film.converter.domain.mineimator;

import org.joml.Matrix4d;
import org.joml.Vector3d;

import java.util.List;
import java.util.function.IntFunction;

/**
 * Where something is at every frame. What is stretched after a turn is skewed, which one transform cannot say, but a turn inside of
 * another transform always can.
 */
public final class MineimatorPlaces
{
    private static final int SWEEPS = 16;
    /** How far from a right angle two axes can be, as the cosine of what is between them. */
    private static final double SQUARE = 0.00001D;

    /** All of it in one transform, which is only the closest one when it is skewed. */
    private final MineimatorRecording whole;
    /** The transform around the turn, and the turn. */
    private final MineimatorRecording around;
    private final MineimatorRecording inside;
    /** The axes it is stretched along. They go on from the ones of the frame before, so the turns never jump. */
    private final Matrix4d axes = new Matrix4d();
    private boolean straight = true;

    public static MineimatorPlaces of(MineimatorNode node)
    {
        return new MineimatorPlaces(MineimatorRecording.ofPlace(node), MineimatorRecording.ofPlace(node), MineimatorRecording.ofPlace(node));
    }

    /** From what it follows here: see {@link MineimatorRecording#ofFollowed}. */
    public static MineimatorPlaces ofFollowed(MineimatorNode node)
    {
        return new MineimatorPlaces(MineimatorRecording.ofFollowed(node), MineimatorRecording.ofFollowed(node), MineimatorRecording.ofFollowed(node));
    }

    private MineimatorPlaces(MineimatorRecording whole, MineimatorRecording around, MineimatorRecording inside)
    {
        this.whole = whole;
        this.around = around;
        this.inside = inside;
    }

    /**
     * Turns the axes until they are square to each other after the matrix.
     *
     * @param axes where it starts from
     */
    static void square(Matrix4d matrix, Matrix4d axes)
    {
        Matrix4d stretched = MineimatorMath.removePosition(matrix).mul(axes);
        boolean moved = true;

        for (int i = 0; moved && i < SWEEPS; i++)
        {
            moved = square(stretched, axes, 0, 1);
            moved |= square(stretched, axes, 0, 2);
            moved |= square(stretched, axes, 1, 2);
        }
    }

    private static boolean square(Matrix4d stretched, Matrix4d axes, int i, int j)
    {
        Vector3d a = stretched.getColumn(i, new Vector3d());
        Vector3d b = stretched.getColumn(j, new Vector3d());
        double dot = a.dot(b);

        if (Math.abs(dot) <= SQUARE * a.length() * b.length())
        {
            return false;
        }

        /* The smaller of the two turns that do it */
        double ratio = (b.lengthSquared() - a.lengthSquared()) / (2D * dot);
        double tangent = (ratio < 0D ? -1D : 1D) / (Math.abs(ratio) + Math.sqrt(1D + ratio * ratio));
        double cos = 1D / Math.sqrt(1D + tangent * tangent);
        double sin = tangent * cos;

        turn(stretched, i, j, cos, sin);
        turn(axes, i, j, cos, sin);

        return true;
    }

    private static void turn(Matrix4d matrix, int i, int j, double cos, double sin)
    {
        for (int row = 0; row < 3; row++)
        {
            double a = matrix.get(i, row);
            double b = matrix.get(j, row);

            matrix.set(i, row, a * cos - b * sin);
            matrix.set(j, row, a * sin + b * cos);
        }

        /* To set a number does not make it forget that it was the identity */
        matrix.assume(0);
    }

    public void add(Matrix4d blocks)
    {
        square(blocks, this.axes);

        this.straight &= this.whole.addPlace(blocks);
        this.around.addPlace(new Matrix4d(blocks).mul(this.axes));
        this.inside.addPlace(this.axes.transpose(new Matrix4d()));
    }

    /** Whether one transform says it all. */
    public boolean isStraight()
    {
        return this.straight;
    }

    public boolean isEmpty()
    {
        return this.whole.getLast() == null;
    }

    public MineimatorRecording getWhole()
    {
        return this.whole;
    }

    public MineimatorRecording getAround()
    {
        return this.around;
    }

    public MineimatorRecording getInside()
    {
        return this.inside;
    }

    /** Where it will be at each frame with its keyframes. */
    public IntFunction<Matrix4d> play()
    {
        List<MineimatorRecording.Key> outer = (this.straight ? this.whole : this.around).getKeys();
        List<MineimatorRecording.Key> inner = this.straight ? List.of() : this.inside.getKeys();

        return (frame) ->
        {
            Matrix4d place = MineimatorPlacement.read(this.whole.at(outer, frame));

            return inner.isEmpty() ? place : place.mul(MineimatorPlacement.read(this.inside.at(inner, frame)));
        };
    }

    /** The keyframes of the track that has the most. */
    public int getCount()
    {
        return this.straight ? this.whole.getKeys().size() : Math.max(this.around.getKeys().size(), this.inside.getKeys().size());
    }
}
