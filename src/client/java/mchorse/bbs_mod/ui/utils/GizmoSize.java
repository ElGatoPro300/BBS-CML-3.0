package mchorse.bbs_mod.ui.utils;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.camera.CameraUtils;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector4f;

import com.mojang.blaze3d.systems.RenderSystem;

/**
 * Uniform gizmo distance scale (2.2 {@code Gizmo#computeScale}) plus FOV compensation.
 *
 * <p>2.2 used {@code dist * 0.12} only. That keeps angular size constant, so a wider film
 * FOV draws a smaller gizmo on screen than the form preview ({@code Camera} default 70°).
 * Multiplying by {@code tan(fov/2) / tan(ref/2)} from the active projection matches
 * on-screen size across FOVs. {@link BBSSettings#axesScale} stays in {@link GizmoHandleLayout}.</p>
 */
public final class GizmoSize
{
    /** 2.2 base multiplier in front of the distance factor / fixed size. */
    private static final float BASE = 1.4F;
    /** 2.2 fixed-size factor when keep-screen-size is off ({@code 0.5} of {@link #BASE}). */
    private static final float FIXED_DISTANCE_FACTOR = 0.5F;
    /** 2.2 {@code dist * 0.12} keep-screen-size factor. */
    private static final float DISTANCE_FACTOR = 0.12F;
    /** Smallest depth over distance: a gizmo at the very edge of a wide view keeps a size instead of vanishing. */
    private static final float MIN_DEPTH_RATIO = 0.25F;
    /** {@link mchorse.bbs_mod.camera.Camera} default FOV — form preview baseline. */
    private static final float REF_HALF_FOV_TAN = (float) Math.tan(Math.toRadians(70.0) * 0.5);

    private GizmoSize()
    {}

    /**
     * @param modelView       gizmo model-view (after placement normalize)
     * @param projection      used for FOV compensation when keep-screen-size is on
     * @param viewportHeight  unused; kept for call-site compatibility
     */
    public static float getScale(Matrix4fc modelView, Matrix4fc projection, float viewportHeight)
    {
        if (BBSSettings.gizmoKeepScreenSize != null && !BBSSettings.gizmoKeepScreenSize.get())
        {
            return BASE * FIXED_DISTANCE_FACTOR;
        }

        if (projection != null && CameraUtils.isParallel(projection))
        {
            /* The height of the view stands for the distance, as nothing gets smaller with it */
            return BASE * DISTANCE_FACTOR / Math.max(1.0E-6F, Math.abs(projection.m11())) / REF_HALF_FOV_TAN;
        }

        float dist = depthToCamera(modelView);
        float minFloor = BBSSettings.gizmoKeepScreenSizeMin == null ? 0.5F : BBSSettings.gizmoKeepScreenSizeMin.get();
        float distanceFactor = dist * DISTANCE_FACTOR;
        float scale = minFloor <= 0F
            ? BASE * distanceFactor
            : BASE * Math.max(minFloor, distanceFactor);

        return scale * fovCompensation(projection);
    }

    /**
     * Enlarge world scale when the projection FOV is wider than the form-preview baseline
     * so keep-screen-size lands on similar on-screen pixels.
     */
    private static float fovCompensation(Matrix4fc projection)
    {
        if (projection == null || REF_HALF_FOV_TAN <= 1.0E-6F)
        {
            return 1F;
        }

        /* JOML / MC perspective: m11 = 1 / tan(fovY/2). */
        float m11 = Math.abs(projection.m11());

        if (m11 <= 1.0E-6F)
        {
            return 1F;
        }

        float tanHalf = 1F / m11;
        float factor = tanHalf / REF_HALF_FOV_TAN;

        if (!Float.isFinite(factor) || factor < 0.25F || factor > 4F)
        {
            return 1F;
        }

        return factor;
    }

    /**
     * Distance along the view axis to the gizmo origin, in model space. A perspective projection shrinks things by their depth, not by
     * their distance to the eye: scaling with the distance made the gizmo grow toward the sides of the screen, by 1 / cos of the angle
     * to the view axis. The depth is the distance times that cosine, which also keeps the units of the model space.
     */
    public static float depthToCamera(Matrix4fc modelView)
    {
        float dist = distanceToCamera(modelView);

        if (modelView == null || dist <= 0F)
        {
            return dist;
        }

        /* The placement may or may not hold the view yet (see Gizmo#composeVisualMatrix), the depth is read from the one that does */
        Matrix4f view = Gizmo.composeVisualMatrix(new Matrix4f(modelView), new Matrix4f(RenderSystem.getModelViewMatrix()), new Matrix4f());
        float length = (float) Math.sqrt(view.m30() * view.m30() + view.m31() * view.m31() + view.m32() * view.m32());

        if (length <= 1.0E-6F)
        {
            return dist;
        }

        return dist * Math.min(1F, Math.max(MIN_DEPTH_RATIO, Math.abs(view.m32()) / length));
    }

    /** Camera distance to the gizmo origin in model space (2.2 inverse-MV path). */
    public static float distanceToCamera(Matrix4fc modelView)
    {
        if (modelView == null)
        {
            return 0F;
        }

        Matrix4f inv = new Matrix4f(modelView).invert();
        Vector4f camPos = new Vector4f(0F, 0F, 0F, 1F).mul(inv);
        float distSq = camPos.x * camPos.x + camPos.y * camPos.y + camPos.z * camPos.z;

        return distSq > 0F ? (float) Math.sqrt(distSq) : 0F;
    }
}
