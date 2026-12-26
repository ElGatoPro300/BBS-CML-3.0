package mchorse.bbs_mod.camera;

import mchorse.bbs_mod.utils.MathUtils;

/**
 * Converts between the vertical field of view, which is what clips store, and the lens a real camera would need for it.
 * The width of the sensor is the longer side of the picture, so turning a video on its side keeps the lens.
 */
public final class CameraLens
{
    public static final float DEFAULT_SENSOR = 36F;
    public static final float MIN_FOV = 0.1F;
    public static final float MAX_FOV = 179F;

    private CameraLens()
    {}

    /** The height of the picture on the sensor, in the unit of its width. */
    public static float getSensorHeight(float sensor, float aspect)
    {
        return aspect > 1F ? sensor / aspect : sensor;
    }

    /** @param fov vertical field of view in degrees */
    public static float toFocalLength(float fov, float sensor, float aspect)
    {
        double half = Math.toRadians(MathUtils.clamp(fov, MIN_FOV, MAX_FOV)) / 2D;

        return (float) (getSensorHeight(sensor, aspect) / 2D / Math.tan(half));
    }

    public static float toFov(float focalLength, float sensor, float aspect)
    {
        double fov = 2D * Math.toDegrees(Math.atan(getSensorHeight(sensor, aspect) / 2D / Math.max(focalLength, 0.001F)));

        return MathUtils.clamp((float) fov, MIN_FOV, MAX_FOV);
    }

    /**
     * How open the lens is, in the unit of the focal length. Multiplied by {@code |d - s| / d / (s - focalLength)} it is the
     * radius of the blur of a point at the distance {@code d} with the focus at {@code s}, as a part of the height of the picture.
     */
    public static float getAperture(float focalLength, float sensorHeight, float fstop)
    {
        return focalLength * focalLength / (2F * Math.max(fstop, 0.001F) * sensorHeight);
    }

    /** The field of view that shows the picture with that many times its size around it. */
    public static float widen(float fov, float factor)
    {
        return MathUtils.clamp((float) (2D * Math.toDegrees(Math.atan(Math.tan(Math.toRadians(fov) / 2D) * factor))), MIN_FOV, MAX_FOV);
    }
}
