package mchorse.bbs_mod.ui.utils;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.ui.framework.elements.input.drag.TransformGesture;
import mchorse.bbs_mod.ui.framework.elements.input.drag.TransformOp;
import mchorse.bbs_mod.utils.Axis;

import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;

/**
 * Placement matrix math, world-axis extraction, flip-sign hysteresis, and active-handle lookup
 * for {@link Gizmo}.
 */
final class GizmoGeometryMath
{
    private GizmoGeometryMath()
    {}

    static boolean computeWorldOrigin(boolean hasLastRenderMatrix, Matrix4f lastRenderMatrix, Camera camera, Vector3d out)
    {
        if (!hasLastRenderMatrix)
        {
            return false;
        }

        Matrix4f undoView = new Matrix4f(camera.view).invert().mul(lastRenderMatrix);
        Vector3f cameraRelative = undoView.getTranslation(new Vector3f());

        out.set(
            camera.position.x + cameraRelative.x,
            camera.position.y + cameraRelative.y,
            camera.position.z + cameraRelative.z
        );

        return true;
    }

    static boolean computeWorldAxes(boolean hasLastRenderMatrix, Matrix4f lastRenderMatrix, Camera camera, Matrix3f out)
    {
        if (!hasLastRenderMatrix)
        {
            return false;
        }

        Matrix4f undoView = new Matrix4f(camera.view).invert().mul(lastRenderMatrix);

        out.set(undoView.get3x3(new Matrix3f()));

        Vector3f col = new Vector3f();

        for (int i = 0; i < 3; i++)
        {
            out.getColumn(i, col);

            float lenSq = col.lengthSquared();

            if (lenSq < 1.0E-12F)
            {
                return false;
            }

            col.div((float) Math.sqrt(lenSq));
            out.setColumn(i, col);
        }

        return true;
    }

    static void removePlacementScale(MatrixStack stack)
    {
        Matrix4f matrix = stack.peek().getPositionMatrix();
        Vector3f translation = matrix.getTranslation(new Vector3f());
        Matrix3f basis = GizmoDrag.basisOf(matrix);

        matrix.set(new Matrix4f(basis).setTranslation(translation));
        stack.peek().getNormalMatrix().set(basis);
    }

    static Matrix4f composeVisualMatrix(Matrix4f captured, Matrix4f cameraMatrix, Matrix4f dest)
    {
        Matrix4f baked = new Matrix4f(captured);
        Matrix4f composed = new Matrix4f(cameraMatrix).mul(captured);
        float bakedDist = viewOriginLengthSq(baked);
        float composedDist = viewOriginLengthSq(composed);

        if (bakedDist > 1.0E-6F && composedDist < bakedDist * 0.49F)
        {
            dest.set(baked);
        }
        else
        {
            dest.set(composed);
        }

        return dest;
    }

    static float flipSignWithHysteresis(float camComponent, float previous, float band)
    {
        if (camComponent > band)
        {
            return 1F;
        }

        if (camComponent < -band)
        {
            return -1F;
        }

        return previous;
    }

    static Gizmo.Handle activeDragHandle(TransformGesture gesture)
    {
        if (!BBSSettings.hideInactiveHandles.get() || gesture == null || !gesture.isEditing())
        {
            return null;
        }

        TransformOp op = gesture.getOp();
        Axis axis = gesture.getAxis();

        if (op == TransformOp.ROTATE)
        {
            if (gesture.isSphereRotate()) return Gizmo.Handle.TRACKBALL;
            if (gesture.isViewRotate()) return Gizmo.Handle.VIEW;
            if (axis == Axis.X) return Gizmo.Handle.ROTATE_X;
            if (axis == Axis.Y) return Gizmo.Handle.ROTATE_Y;
            if (axis == Axis.Z) return Gizmo.Handle.ROTATE_Z;

            return null;
        }

        if (op == TransformOp.TRANSLATE && gesture.isScreenTranslate())
        {
            return Gizmo.Handle.SCREEN;
        }

        if (op == TransformOp.SCALE && gesture.isScaleAll())
        {
            return Gizmo.Handle.SCALE_ALL;
        }

        Gizmo.Op handleOp = op == TransformOp.SCALE ? Gizmo.Op.SCALE : Gizmo.Op.MOVE;
        Axis axis2 = gesture.getAxis2();

        for (Gizmo.Handle handle : Gizmo.Handle.values())
        {
            if (handle.op != handleOp)
            {
                continue;
            }

            boolean matches = axis2 == null
                ? handle.axis == axis && handle.axis2 == null
                : (handle.axis == axis && handle.axis2 == axis2) || (handle.axis == axis2 && handle.axis2 == axis);

            if (matches)
            {
                return handle;
            }
        }

        return null;
    }

    private static float viewOriginLengthSq(Matrix4f view)
    {
        float x = view.m30();
        float y = view.m31();
        float z = view.m32();

        return x * x + y * y + z * z;
    }
}
