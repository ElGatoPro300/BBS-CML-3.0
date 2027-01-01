package mchorse.bbs_mod.ui.utils;

import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.camera.CameraUtils;
import mchorse.bbs_mod.ui.framework.elements.input.drag.TransformSpace;
import mchorse.bbs_mod.utils.Axis;
import mchorse.bbs_mod.utils.joml.Matrices;
import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector2f;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.function.Supplier;

/**
 * Snapshot of camera, viewport and gizmo placement captured at the start of a drag.
 */
public class GizmoDrag
{
    private static final float PARALLEL_EPSILON = 1.0E-4F;

    public final Matrix4f projection = new Matrix4f();
    public final Matrix4f view = new Matrix4f();
    public final Vector3d cameraOrigin = new Vector3d();

    public int viewportX;
    public int viewportY;
    public int viewportW;
    public int viewportH;

    public final Vector3d gizmoOrigin = new Vector3d();

    public final Matrix3f translateJacobian = new Matrix3f();
    public final Matrix3f gizmoWorldAxes = new Matrix3f();
    public final Matrix3f rotateAxes = new Matrix3f();
    public final Matrix3f globalWorldAxes = new Matrix3f();
    public final Matrix3f localWorldAxes = new Matrix3f();
    public final Matrix3f parentWorldAxes = new Matrix3f();

    private boolean hasFrameAxes;
    public boolean hasRotateAxes;

    public final Vector3f additiveRotationBase = new Vector3f();

    public GizmoDrag setup(Camera camera, Area viewport, Vector3f gizmoOrigin)
    {
        return this.setup(camera, viewport, gizmoOrigin.x, gizmoOrigin.y, gizmoOrigin.z);
    }

    public GizmoDrag setup(Camera camera, Area viewport, Vector3d gizmoOrigin)
    {
        return this.setup(camera, viewport, gizmoOrigin.x, gizmoOrigin.y, gizmoOrigin.z);
    }

    public static GizmoDrag fromRenderedGizmo(Camera camera, Area viewport)
    {
        Vector3d origin = new Vector3d();

        if (!Gizmo.INSTANCE.computeWorldOrigin(camera, origin))
        {
            return null;
        }

        GizmoDrag drag = new GizmoDrag().setup(camera, viewport, origin);

        Gizmo.INSTANCE.computeWorldAxes(camera, drag.gizmoWorldAxes);
        drag.rotateAxes.set(drag.gizmoWorldAxes);

        return drag;
    }

    public GizmoDrag setup(Camera camera, Area viewport, double gx, double gy, double gz)
    {
        this.projection.set(camera.projection);
        this.view.set(camera.view);
        this.cameraOrigin.set(camera.position);

        this.viewportX = viewport.x;
        this.viewportY = viewport.y;
        this.viewportW = viewport.w;
        this.viewportH = viewport.h;

        this.gizmoOrigin.set(gx, gy, gz);

        return this;
    }

    public Vector3f rayDirection(int mouseX, int mouseY, Vector3f out)
    {
        Vector3f dir = CameraUtils.getMouseDirection(this.projection, this.view, mouseX, mouseY, this.viewportX, this.viewportY, this.viewportW, this.viewportH);

        return out.set(dir).normalize();
    }

    public boolean projectToScreen(Vector3d world, Vector2f out)
    {
        return this.projectToScreen(world.x, world.y, world.z, out);
    }

    public boolean projectToScreen(double wx, double wy, double wz, Vector2f out)
    {
        Vector4f clip = new Vector4f(
            (float) (wx - this.cameraOrigin.x),
            (float) (wy - this.cameraOrigin.y),
            (float) (wz - this.cameraOrigin.z),
            1F
        );

        new Matrix4f(this.projection).mul(this.view).transform(clip);

        if (clip.w <= PARALLEL_EPSILON)
        {
            return false;
        }

        float ndcX = clip.x / clip.w;
        float ndcY = clip.y / clip.w;

        out.x = this.viewportX + (ndcX + 1F) * (this.viewportW / 2F);
        out.y = this.viewportY + (1F - ndcY) * (this.viewportH / 2F);

        return true;
    }

    public boolean intersectPlane(int mouseX, int mouseY, Vector3f planeNormal, Vector3d out)
    {
        Vector3f originOffset = new Vector3f();
        Vector3f dir = CameraUtils.getMouseRay(this.projection, this.view, mouseX, mouseY, this.viewportX, this.viewportY, this.viewportW, this.viewportH, originOffset);
        double denom = dir.x * planeNormal.x + dir.y * planeNormal.y + dir.z * planeNormal.z;

        if (Math.abs(denom) < PARALLEL_EPSILON)
        {
            return false;
        }

        double originX = this.cameraOrigin.x + originOffset.x;
        double originY = this.cameraOrigin.y + originOffset.y;
        double originZ = this.cameraOrigin.z + originOffset.z;

        double t = ((this.gizmoOrigin.x - originX) * planeNormal.x
            + (this.gizmoOrigin.y - originY) * planeNormal.y
            + (this.gizmoOrigin.z - originZ) * planeNormal.z) / denom;

        /* What is behind the eye of a parallel view can also be on the screen */
        if (t <= 0D && !CameraUtils.isParallel(this.projection))
        {
            return false;
        }

        out.set(originX + dir.x * t, originY + dir.y * t, originZ + dir.z * t);

        return true;
    }

    public Vector3f planeNormalForAxis(int mouseX, int mouseY, Matrix3f basis, Axis axis, Vector3f out)
    {
        Vector3f axisDir = basis.getColumn(axis.ordinal(), new Vector3f());
        Vector3f viewDir = this.rayDirection(mouseX, mouseY, new Vector3f());
        Vector3f temp = new Vector3f();

        axisDir.cross(viewDir, temp);
        temp.cross(axisDir, out);

        if (out.lengthSquared() < PARALLEL_EPSILON)
        {
            Vector3f fallback = Math.abs(axisDir.y) < 0.9F ? new Vector3f(0F, 1F, 0F) : new Vector3f(1F, 0F, 0F);

            axisDir.cross(fallback, temp);
            temp.cross(axisDir, out);
        }

        return out.normalize();
    }

    public Vector3f planeNormalForPlane(Matrix3f basis, Axis axisA, Axis axisB, Vector3f out)
    {
        Vector3f a = basis.getColumn(axisA.ordinal(), new Vector3f());
        Vector3f b = basis.getColumn(axisB.ordinal(), new Vector3f());

        return a.cross(b, out).normalize();
    }

    public Matrix3f frameBasis(TransformSpace space)
    {
        switch (space)
        {
            case GLOBAL:
                return new Matrix3f(this.globalWorldAxes);
            case WORLD:
                return new Matrix3f();
            case VIEW:
                Matrix3f camera = this.cameraBasis();

                return camera == null ? new Matrix3f() : camera;
            case LOCAL:
                return new Matrix3f(this.hasFrameAxes ? this.localWorldAxes : this.gizmoWorldAxes);
            default:
                return new Matrix3f(this.hasFrameAxes ? this.parentWorldAxes : this.gizmoWorldAxes);
        }
    }

    public Matrix3f cameraBasis()
    {
        Matrix3f viewAxes = this.view.get3x3(new Matrix3f());

        if (Math.abs(viewAxes.determinant()) < PARALLEL_EPSILON)
        {
            return null;
        }

        return viewAxes.invert();
    }

    public static Matrix3f stackBasisForSpace(TransformSpace space, Matrix4f view, Matrix3f globalAxes)
    {
        if (space == TransformSpace.WORLD)
        {
            return view.get3x3(new Matrix3f());
        }

        if (space != TransformSpace.GLOBAL)
        {
            return new Matrix3f();
        }

        Matrix3f basis = view.get3x3(new Matrix3f());

        return globalAxes == null ? basis : basis.mul(globalAxes);
    }

    public GizmoDrag setGlobalAxes(Matrix3f axes)
    {
        if (axes == null)
        {
            this.globalWorldAxes.identity();
        }
        else
        {
            this.globalWorldAxes.set(axes);
        }

        return this;
    }

    public GizmoDrag setJacobian(Matrix3f jacobian)
    {
        this.translateJacobian.set(jacobian);

        return this;
    }

    /**
     * Turns what was measured on the pose alone to where the bone is drawn, when the IK turned what the bone hangs from.
     *
     * @param drawn the frame before the own rotation of what is edited, as it is drawn
     * @param posed the same one as the pose leaves it
     */
    public void turnToDrawn(Matrix4f drawn, Matrix4f posed)
    {
        if (drawn == null || posed == null)
        {
            return;
        }

        Quaternionf turn = drawn.getUnnormalizedRotation(new Quaternionf()).mul(posed.getUnnormalizedRotation(new Quaternionf()).conjugate());

        if (turn.isFinite())
        {
            Matrix3f matrix = turn.normalize().get(new Matrix3f());

            matrix.mul(this.translateJacobian, this.translateJacobian);
            matrix.mul(this.rotateAxes, this.rotateAxes);
        }
    }

    public GizmoDrag setRotateAxes(Matrix3f axes)
    {
        this.rotateAxes.set(axes);
        this.hasRotateAxes = true;

        return this;
    }

    public GizmoDrag setFrameAxes(Matrix4f local, Matrix4f parent)
    {
        if (local == null || parent == null)
        {
            return this;
        }

        this.localWorldAxes.set(basisOf(local));
        this.parentWorldAxes.set(basisOf(parent));
        this.hasFrameAxes = true;

        return this;
    }

    public boolean hasFrameAxes()
    {
        return this.hasFrameAxes;
    }

    public static Matrix3f basisOf(Matrix4f matrix)
    {
        Matrix3f basis = matrix.get3x3(new Matrix3f());
        Vector3f x = basis.getColumn(0, new Vector3f());
        Vector3f y = basis.getColumn(1, new Vector3f());
        Vector3f z = basis.getColumn(2, new Vector3f());

        if (x.lengthSquared() < 1.0E-12F)
        {
            y.cross(z, x);

            if (x.lengthSquared() < 1.0E-12F)
            {
                Vector3f remaining = y.lengthSquared() >= 1.0E-12F ? y : z;

                if (remaining.lengthSquared() < 1.0E-12F)
                {
                    return basis.identity();
                }

                x.set(Math.abs(remaining.x) < Math.abs(remaining.y) ? 1F : 0F,
                    Math.abs(remaining.x) < Math.abs(remaining.y) ? 0F : 1F, 0F);
                x.fma(-x.dot(remaining) / remaining.lengthSquared(), remaining);
            }
        }

        x.normalize();
        y.fma(-x.dot(y), x);

        if (y.lengthSquared() < 1.0E-12F)
        {
            z.cross(x, y);

            if (y.lengthSquared() < 1.0E-12F)
            {
                y.set(Math.abs(x.y) < 0.9F ? 0F : 1F, Math.abs(x.y) < 0.9F ? 1F : 0F, 0F);
                y.fma(-x.dot(y), x);
            }
        }

        y.normalize();

        Vector3f perpendicular = x.cross(y, new Vector3f()).normalize();

        if (perpendicular.dot(z) < 0F)
        {
            perpendicular.negate();
        }

        return basis.setColumn(0, x).setColumn(1, y).setColumn(2, perpendicular);
    }

    public GizmoDrag setAdditiveRotationBase(Vector3f base)
    {
        if (base == null)
        {
            this.additiveRotationBase.set(0F, 0F, 0F);
        }
        else
        {
            this.additiveRotationBase.set(base);
        }

        return this;
    }

    public static <T> Supplier<T> freshSampler(Supplier<T> sampler)
    {
        return () ->
        {
            return sampler.get();
        };
    }

    public static Matrix3f computeTranslateJacobian(Transform transform, Supplier<Vector3f> sampler)
    {
        Supplier<Vector3f> worldPositionSampler = freshSampler(sampler);
        Vector3f saved = new Vector3f(transform.translate);

        try
        {
            transform.translate.set(0F, 0F, 0F);
            Vector3f origin = new Vector3f(worldPositionSampler.get());

            transform.translate.set(1F, 0F, 0F);
            Vector3f cx = new Vector3f(worldPositionSampler.get()).sub(origin);

            transform.translate.set(0F, 1F, 0F);
            Vector3f cy = new Vector3f(worldPositionSampler.get()).sub(origin);

            transform.translate.set(0F, 0F, 1F);
            Vector3f cz = new Vector3f(worldPositionSampler.get()).sub(origin);

            return new Matrix3f(
                cx.x, cx.y, cx.z,
                cy.x, cy.y, cy.z,
                cz.x, cz.y, cz.z
            );
        }
        finally
        {
            transform.translate.set(saved);
        }
    }

    public static Matrix3f computeRotateAxes(Transform transform, Supplier<Matrix4f> sampler)
    {
        Supplier<Matrix4f> matrixSampler = freshSampler(sampler);
        boolean quat = transform.rotationMode == Transform.RotationMode.QUATERNION;
        Vector3f savedRotate = new Vector3f(transform.rotate);
        Quaternionf savedQuat = new Quaternionf(transform.quat);

        Vector3f source = quat ? Matrices.toEulerZYXRadians(transform.quat, new Vector3f()) : savedRotate;
        float delta = 0.05F;

        try
        {
            Matrix3f base = new Matrix3f();

            matrixSampler.get().get3x3(base);

            Matrix3f baseInverse = new Matrix3f(base);

            if (Math.abs(baseInverse.determinant()) < 1.0E-8F)
            {
                return new Matrix3f();
            }

            baseInverse.invert();

            Matrix3f axes = new Matrix3f();
            Vector3f col = new Vector3f();
            Matrix3f perturbed = new Matrix3f();
            Matrix3f relative = new Matrix3f();

            for (int i = 0; i < 3; i++)
            {
                Vector3f bumped = new Vector3f(source);

                if (i == 0) bumped.x += delta;
                else if (i == 1) bumped.y += delta;
                else bumped.z += delta;

                if (quat)
                {
                    transform.quat.set(new Quaternionf().rotationZYX(bumped.z, bumped.y, bumped.x));
                }
                else
                {
                    transform.rotate.set(bumped);
                }

                matrixSampler.get().get3x3(perturbed);
                relative.set(perturbed).mul(baseInverse);

                col.set(
                    relative.m12 - relative.m21,
                    relative.m20 - relative.m02,
                    relative.m01 - relative.m10
                );

                float lenSq = col.lengthSquared();

                if (lenSq < 1.0E-12F)
                {
                    col.set(i == 0 ? 1F : 0F, i == 1 ? 1F : 0F, i == 2 ? 1F : 0F);
                }
                else
                {
                    col.div((float) Math.sqrt(lenSq));
                }

                axes.setColumn(i, col);
            }

            return axes;
        }
        finally
        {
            transform.rotate.set(savedRotate);
            transform.quat.set(savedQuat);
        }
    }
}
