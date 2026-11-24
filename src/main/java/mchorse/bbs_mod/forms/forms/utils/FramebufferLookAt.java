package mchorse.bbs_mod.forms.forms.utils;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * The maths of the two "look at the camera" options of a framebuffer form (pure, no graphics): turning the quad that shows the buffer toward
 * the camera (billboard) and drawing the content of the buffer as a camera looking at the form (camera content).
 */
public final class FramebufferLookAt
{
    private static final float MIN_SCALE = 1.0E-6F;
    private static final float MIN_DISTANCE_SQ = 1.0E-8F;
    private static final float ZENITH_HORIZONTAL_SQ = 1.0E-6F;

    private FramebufferLookAt()
    {}

    /**
     * Turns a model matrix so its quad faces the camera (yaw and pitch): the translation and the scale stay, the rotation becomes the view of
     * the camera. The normals do not take the view, or the light of a pack would pulse while the camera orbits.
     *
     * @param model            the matrix to change
     * @param normal           the normal matrix that goes with it, rebuilt from the scale alone
     * @param view             the view matrix of the camera
     * @param viewSpaceAlready whether the draw already applies the view (the orbit of the form editor): then an identity rotation already faces
     *                         the viewer, and baking the view again would turn it twice
     */
    public static void faceCamera(Matrix4f model, Matrix3f normal, Matrix4f view, boolean viewSpaceAlready)
    {
        Vector3f scale = new Vector3f();

        model.getScale(scale);
        model.m00(1F).m01(0F).m02(0F);
        model.m10(0F).m11(1F).m12(0F);
        model.m20(0F).m21(0F).m22(1F);

        if (!viewSpaceAlready)
        {
            model.mul(view);
        }

        model.scale(scale);

        normal.identity();
        normal.scale(reciprocal(scale.x), reciprocal(scale.y), reciprocal(scale.z));
    }

    /**
     * The matrix that makes the content of the buffer a camera looking at the form with the world as up, so the pitch of the camera changes the
     * angle (the top of a head shows when looking down) without tipping the subject. Looking straight up or down the yaw of the camera gives the
     * up of the screen.
     *
     * @param eye         where the camera is
     * @param target      where the form is
     * @param cameraYaw   the yaw of the camera, in radians
     * @param worldMatrix the orientation of the form in the world with its scale taken out, or {@code null}
     * @return the matrix, without translation, or {@code null} when the camera is at the form
     */
    public static Matrix4f contentOrientation(Vector3f eye, Vector3f target, float cameraYaw, Matrix4f worldMatrix)
    {
        float dx = target.x - eye.x;
        float dy = target.y - eye.y;
        float dz = target.z - eye.z;

        if (dx * dx + dy * dy + dz * dz < MIN_DISTANCE_SQ)
        {
            return null;
        }

        Vector3f up = new Vector3f(0F, 1F, 0F);

        if (dx * dx + dz * dz < ZENITH_HORIZONTAL_SQ)
        {
            up.set((float) Math.sin(cameraYaw), 0F, (float) -Math.cos(cameraYaw));

            if (up.lengthSquared() < MIN_DISTANCE_SQ)
            {
                up.set(0F, 0F, -1F);
            }
        }

        Matrix4f content = new Matrix4f().lookAt(eye.x, eye.y, eye.z, target.x, target.y, target.z, up.x, up.y, up.z);

        if (worldMatrix != null)
        {
            content.mul(worldMatrix);
        }

        content.m30(0F).m31(0F).m32(0F);

        return content;
    }

    private static float reciprocal(float scale)
    {
        return Math.abs(scale) < MIN_SCALE ? 1F : 1F / scale;
    }
}
