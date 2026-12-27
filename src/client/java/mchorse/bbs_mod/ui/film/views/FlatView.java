package mchorse.bbs_mod.ui.film.views;

import org.joml.Matrix4f;

/** The projection of an orthographic view, where things have the same size at any distance. */
final class FlatView
{
    /** How much in front of what the view moves around is always drawn, so getting closer to it doesn't cut it. */
    private static final float CLEARANCE = 8F;

    private FlatView()
    {}

    /**
     * @param fov in degrees
     * @param distance at which things have the size they would have through that field of view
     * @param near of a view with perspective, from which this one also starts when it is far enough
     */
    static Matrix4f getProjection(float fov, float aspect, float distance, float near, float far)
    {
        float y = distance * (float) Math.tan(Math.toRadians(fov) / 2D);
        float x = y * aspect;

        return new Matrix4f().ortho(-x, x, -y, y, Math.min(near, distance - CLEARANCE), far);
    }
}
