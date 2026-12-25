package mchorse.bbs_mod.ui.film.views;

import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.joml.Matrices;

import org.joml.Vector3f;

/**
 * An orthographic view, made by looking from very far with a very narrow lens. The game can't draw a truly parallel
 * one, as it backs the frustum away until it holds the surroundings of the camera, which such a view never does. This
 * way picking and the gizmo also keep working as in any other view.
 */
final class FlatView
{
    static final float NEAR = 0.05F;
    /** At this field of view the lines that go away from the camera look parallel. */
    private static final float FOV = 4F;

    private FlatView()
    {}

    /**
     * Moves the view back while what is at the distance keeps its size.
     *
     * @param farthest how much the view can be moved back
     * @return how close things are drawn, so the ones that were behind the view stay out of it
     */
    static float apply(Position pose, float distance, float farthest)
    {
        double half = distance * Math.tan(Math.toRadians(pose.angle.fov) / 2D);
        double back = Math.min(half / Math.tan(Math.toRadians(FOV) / 2D) - distance, farthest);

        if (back <= NEAR)
        {
            return NEAR;
        }

        Vector3f look = Matrices.rotation(MathUtils.toRad(pose.angle.pitch), MathUtils.toRad(-pose.angle.yaw - 180));

        pose.point.x -= look.x * back;
        pose.point.y -= look.y * back;
        pose.point.z -= look.z * back;
        pose.angle.fov = (float) Math.toDegrees(2D * Math.atan(half / (distance + back)));

        return (float) back;
    }
}
