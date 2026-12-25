package mchorse.bbs_mod.camera;

import mchorse.bbs_mod.camera.data.Angle;

/** Conversions of the angles of the camera that keep them continuous with the ones they come from. */
public final class CameraOrientation
{
    private CameraOrientation()
    {}

    /** Sets the angles without going around: each one takes the turn that is closest to the one it had. */
    public static void follow(Angle angle, float yaw, float pitch, float roll)
    {
        angle.set(closest(angle.yaw, yaw), closest(angle.pitch, pitch), closest(angle.roll, roll), angle.fov);
    }

    /** The same direction as {@code next}, on the turn that is closest to {@code previous}. */
    public static float closest(float previous, float next)
    {
        return next - 360F * Math.round((next - previous) / 360F);
    }
}
