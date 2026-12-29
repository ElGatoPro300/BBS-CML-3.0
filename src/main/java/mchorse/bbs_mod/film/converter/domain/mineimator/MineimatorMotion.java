package mchorse.bbs_mod.film.converter.domain.mineimator;

import org.joml.Matrix4d;
import org.joml.Vector3d;

/**
 * How an item moves by itself, as the ones on the ground of the game do.
 *
 * @param middle the middle of its picture, in the axes of the project and in units
 */
public record MineimatorMotion(boolean bounces, boolean spins, Vector3d middle)
{
    public static final MineimatorMotion NONE = new MineimatorMotion(false, false, new Vector3d());

    /** Degrees, or steps of the way up and down, in a second. */
    private static final double SPEED = 60D;
    private static final double WAY = 180D;

    /** Where the geometry of an object is, in the axes of a model file and in units. */
    public Matrix4d getPlace(MineimatorNode node)
    {
        Matrix4d place = node.getDrawn();
        double time = node.seconds * SPEED;

        if (this.spins)
        {
            Vector3d turn = new Vector3d(0D, 0D, time % 360D);

            place.mul(MineimatorMath.build(this.middle, turn, new Vector3d(1D))).translate(-this.middle.x, -this.middle.y, -this.middle.z);
        }

        if (this.bounces)
        {
            place.translateLocal(0D, 0D, getHeight(time));
        }

        return MineimatorPlacement.toFile(place);
    }

    /** From one unit under its place to one over it, and back. */
    private static double getHeight(double time)
    {
        double step = time % WAY * 2D / WAY;

        return step < 1D ? ease(step) * 2D - 1D : 1D - ease(step - 1D) * 2D;
    }

    private static double ease(double step)
    {
        return step < 0.5D ? 2D * step * step : 1D - 2D * (1D - step) * (1D - step);
    }
}
