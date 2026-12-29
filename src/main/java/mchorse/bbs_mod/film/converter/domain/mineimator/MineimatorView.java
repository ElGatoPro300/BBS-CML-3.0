package mchorse.bbs_mod.film.converter.domain.mineimator;

import mchorse.bbs_mod.camera.CameraLens;

import org.joml.Matrix4d;
import org.joml.Vector3d;

/** What a camera of a project sees, as the numbers of a camera of this mod. */
public final class MineimatorView
{
    private static final double PLACE = 0.0025D;
    private static final double ANGLE = 0.1D;
    private static final double FOV = 0.05D;
    /** A place in blocks, then yaw, pitch, roll and FOV in degrees. */
    private static final MineimatorFitter.Shape SHAPE = new MineimatorFitter.Shape(new double[] {PLACE, PLACE, PLACE, ANGLE, ANGLE, ANGLE, FOV}, -1, 7);

    private final MineimatorNode node;
    private final MineimatorRecording recording;
    private final MineimatorEffects effects;

    public MineimatorView(MineimatorNode node, MineimatorProject project)
    {
        this.node = node;
        this.recording = new MineimatorRecording(node, SHAPE);
        this.effects = new MineimatorEffects(node, project);
    }

    public MineimatorNode getNode()
    {
        return this.node;
    }

    public MineimatorRecording getRecording()
    {
        return this.recording;
    }

    public MineimatorEffects getEffects()
    {
        return this.effects;
    }

    /**
     * Saves the view at the frame the scene is at.
     *
     * @param seconds the time of the frame
     */
    public void record(double seconds)
    {
        Matrix4d matrix = MineimatorPlacement.toFile(this.shake(seconds));
        Vector3d back = matrix.getColumn(2, new Vector3d()).normalize().negate();
        Vector3d up = matrix.getColumn(1, new Vector3d());
        Vector3d right = up.cross(back, new Vector3d()).normalize();
        double[] value = this.recording.create();
        double[] last = this.recording.getLast();

        back.cross(right, up);

        double yaw = -Math.atan2(back.x, back.z);
        double pitch = Math.asin(Math.max(-1D, Math.min(1D, back.y)));
        double roll = -Math.atan2(right.y, up.y);

        if (Math.abs(back.y) > 0.999999D)
        {
            /* Straight up or down, the yaw and the roll are the same turn */
            roll = last == null ? 0D : Math.toRadians(last[5]);
            yaw = -Math.atan2(-right.z, right.x) - Math.signum(back.y) * roll;
        }

        double[] angles = {Math.toDegrees(yaw), Math.toDegrees(pitch), Math.toDegrees(roll)};
        double[] others = {angles[0] + 180D, 180D - angles[1], angles[2] + 180D};

        if (last != null)
        {
            angles = getDistance(angles, last) <= getDistance(others, last) ? angles : others;
        }

        for (int i = 0; i < 3; i++)
        {
            value[i] = matrix.get(3, i) / MineimatorPlacement.BLOCK;
            value[i + 3] = last == null ? angles[i] : last[i + 3] + turn(angles[i] - last[i + 3]);
        }

        value[6] = CameraLens.widen((float) Math.max(1D, this.node.get(MineimatorValue.CAM_FOV)), (float) this.effects.getZoom());
        this.recording.add(value);
        this.effects.record();
    }

    /** A camera shakes apart from the objects: what hangs from it stays. */
    private Matrix4d shake(double seconds)
    {
        Matrix4d matrix = this.node.getMatrix();

        if (!this.node.is(MineimatorValue.CAM_SHAKE))
        {
            return matrix;
        }

        Vector3d speed = this.node.vector(MineimatorValue.CAM_SHAKE_SPEED_X).mul(seconds);
        Vector3d shake = new Vector3d(MineimatorNoise.at(speed.x), MineimatorNoise.at(speed.y, 1000D), MineimatorNoise.at(speed.z, 2000D));

        shake.mul(this.node.vector(MineimatorValue.CAM_SHAKE_STRENGTH_X));

        return this.node.is(MineimatorValue.CAM_SHAKE_MODE) ? matrix.translate(shake) : MineimatorMath.rotate(matrix, shake);
    }

    private static double getDistance(double[] angles, double[] last)
    {
        double distance = 0D;

        for (int i = 0; i < 3; i++)
        {
            distance += Math.abs(turn(angles[i] - last[i + 3]));
        }

        return distance;
    }

    /** The short way around. */
    private static double turn(double degrees)
    {
        return degrees - 360D * Math.rint(degrees / 360D);
    }
}
