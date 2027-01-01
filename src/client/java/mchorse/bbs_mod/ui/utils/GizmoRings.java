package mchorse.bbs_mod.ui.utils;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.camera.CameraUtils;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.render.Tesselator;
import mchorse.bbs_mod.graphics.Draw;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.utils.Axis;
import mchorse.bbs_mod.utils.MathUtils;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector2f;
import org.joml.Vector3f;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;

/**
 * The round parts of the gizmo: rotation rings, camera-facing view ring, and inner sphere.
 */
public class GizmoRings
{
    public final static float VIEW_RING_SCALE = 1.18F;

    /** Of the sphere that is kept in memory, before the scale. */
    static final float SPHERE_RADIUS = 0.22F;

    private final static float RING_FACE_ON_BIAS = 0.18F;
    private final static float RING_TAPER_DEGREES = 22F;

    private final Vector2f arcScratch = new Vector2f();

    public void drawSphere(Matrix4f modelView, Matrix4f projection)
    {
        this.drawSphere(modelView, projection, 1F, 1F, 1F, 1F, 1F);
    }

    public void drawSphere(Matrix4f modelView, Matrix4f projection, float r, float g, float b, float a, float radiusScale)
    {
        float radius = SPHERE_RADIUS * BBSSettings.axesScale.get() * radiusScale;

        PoseStack stack = new PoseStack();

        stack.last().pose().set(modelView);

        BufferBuilder builder = Tesselator.getInstance().begin(PrimitiveTopology.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);

        Draw.sphere(builder, stack, radius, 24, 24, r, g, b, a);
        try (RenderPassState state = new RenderPassState())
        {
            BBSRendering.setProjectionMatrix(projection, ProjectionType.PERSPECTIVE);
            RenderSystem.getModelViewStack().pushMatrix().identity();
            try
            {
                Draw.flush(builder, Draw.getPositionColorNoDepthLayer());
            }
            finally
            {
                RenderSystem.getModelViewStack().popMatrix();
            }
        }
    }

    public void drawOccluded(PoseStack stack, Axis axis, float radius, float thickness, float r, float g, float b)
    {
        this.drawOccluded(stack, axis, radius, thickness, r, g, b, 1F, true);
    }

    public void drawOccluded(PoseStack stack, Axis axis, float radius, float thickness, float r, float g, float b, float alpha)
    {
        this.drawOccluded(stack, axis, radius, thickness, r, g, b, alpha, true);
    }

    public void drawOccluded(PoseStack stack, Axis axis, float radius, float thickness, float r, float g, float b, float alpha, boolean depthTest)
    {
        Vector2f arc = this.arcScratch;

        this.visibleArc(stack, axis, arc);

        PoseStack newStack = new PoseStack();

        newStack.last().pose().set(stack.last().pose());

        if (axis == Axis.X)
        {
            newStack.last().pose().rotateZ(MathUtils.PI / 2F);
        }
        else if (axis == Axis.Z)
        {
            newStack.last().pose().rotateX(MathUtils.PI / 2F);
        }

        BufferBuilder builder = Tesselator.getInstance().begin(PrimitiveTopology.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);

        Draw.arc3D(builder, newStack, Axis.Y, radius, thickness, r, g, b, arc.x, arc.y,
            64, 12, arc.y < 360F ? RING_TAPER_DEGREES : 0F, alpha);
        Draw.flush(builder, depthTest ? Draw.getPositionColorLayer() : Draw.getPositionColorNoDepthLayer());
    }

    /** The white circle of the centre, also facing the camera. */
    public void drawCentre(PoseStack stack, float radius, float thickness, float a)
    {
        this.drawBillboard(stack, radius, thickness, 1F, 1F, 1F, a);
    }

    public void drawBillboard(PoseStack stack, float radius, float thickness, float r, float g, float b, float a)
    {
        this.drawBillboard(stack, radius, thickness, r, g, b, a, true);
    }

    public void drawBillboard(PoseStack stack, float radius, float thickness, float r, float g, float b, float a, boolean depthTest)
    {
        stack.pushPose();

        Matrix4f matrix = stack.last().pose();
        Vector3f toCamera = CameraUtils.isParallel(BBSRendering.getProjectionMatrix()) ? new Vector3f(0F, 0F, 1F) : matrix.getTranslation(new Vector3f()).negate();
        Matrix3f inverse = GizmoJacobian.inverse(matrix.get3x3(new Matrix3f()));

        if (inverse.isFinite() && inverse.determinant() != 0F)
        {
            inverse.transform(toCamera);
        }

        if (toCamera.lengthSquared() > 1.0E-8F)
        {
            toCamera.normalize();
            stack.rotate(new Quaternionf().rotationTo(0F, 1F, 0F, toCamera.x, toCamera.y, toCamera.z));
        }

        BufferBuilder builder = Tesselator.getInstance().begin(PrimitiveTopology.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);

        Draw.arc3D(builder, stack, Axis.Y, radius, thickness, r, g, b, 0F, 360F, 64, 12, 0F, a);
        Draw.flush(builder, depthTest ? Draw.getPositionColorLayer() : Draw.getPositionColorNoDepthLayer());

        stack.popPose();
    }

    private void visibleArc(PoseStack stack, Axis axis, Vector2f out)
    {
        if (BBSSettings.gizmoFullRotationRings != null && BBSSettings.gizmoFullRotationRings.get())
        {
            out.set(0F, 360F);

            return;
        }

        /* When flip-axes is off, keep half-rings fixed on +side (2.2). */
        if (BBSSettings.gizmoFlipAxes != null && !BBSSettings.gizmoFlipAxes.get())
        {
            out.set(0F, 180F);

            return;
        }


        Matrix4f matrix = stack.last().pose();

        Vector3f camera = matrix.getTranslation(new Vector3f()).negate();
        Matrix3f inverse = GizmoJacobian.inverse(matrix.get3x3(new Matrix3f()));

        if (inverse.isFinite() && inverse.determinant() != 0F)
        {
            inverse.transform(camera);
        }

        Quaternionf rot = new Quaternionf();

        if (axis == Axis.X)
        {
            rot.rotationZ(MathUtils.PI / 2F);
        }
        else if (axis == Axis.Z)
        {
            rot.rotationX(MathUtils.PI / 2F);
        }

        rot.conjugate().transform(camera);

        float length = camera.length();
        float bias = length > 1.0E-6F ? RING_FACE_ON_BIAS * (camera.y * camera.y) / length : 0F;
        float inPlane = (float) Math.hypot(camera.x, camera.z);

        if (inPlane <= bias || length <= 1.0E-6F)
        {
            out.set(0F, 360F);

            return;
        }

        double center = Math.atan2(camera.z, camera.x);
        double halfSweep = Math.acos(-bias / inPlane);
        float start = (float) Math.toDegrees(center - halfSweep);

        out.set((start % 360F + 360F) % 360F, (float) Math.toDegrees(2D * halfSweep));
    }
}
