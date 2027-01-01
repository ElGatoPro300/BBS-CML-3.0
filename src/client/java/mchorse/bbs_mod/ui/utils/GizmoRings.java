package mchorse.bbs_mod.ui.utils;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.camera.CameraUtils;
import mchorse.bbs_mod.graphics.Draw;
import mchorse.bbs_mod.utils.Axis;
import mchorse.bbs_mod.utils.MathUtils;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.CompiledShaderProgram;
import net.minecraft.client.renderer.CoreShaders;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector2f;
import org.joml.Vector3f;

import com.mojang.blaze3d.buffers.BufferUsage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;

/**
 * The round parts of the gizmo: rotation rings, camera-facing view ring, and inner sphere.
 */
public class GizmoRings
{
    /** Gray view ring outside the colored XYZ rings (2.2 used 1.12; slightly roomier). */
    public final static float VIEW_RING_SCALE = 1.18F;

    /** Of the sphere that is kept in memory, before the scale. */
    static final float SPHERE_RADIUS = 0.22F;

    private final static float RING_FACE_ON_BIAS = 0.18F;
    private final static float RING_TAPER_DEGREES = 22F;

    private static final PoseStack IDENTITY = new PoseStack();

    private VertexBuffer sphereVbo;
    private final Circle viewRing = new Circle();
    private final Circle centre = new Circle();

    private float lastScale = -1F;
    private float lastSphereThickness = -1F;

    private final ArcSlot[] arcSlots = {new ArcSlot(), new ArcSlot(), new ArcSlot()};
    private final Vector2f arcScratch = new Vector2f();

    private static class ArcSlot
    {
        VertexBuffer vbo;
        float radius = -1F;
        float thickness;
        float start;
        float sweep;
    }

    /** A whole ring, made again only when its size changes. */
    private static class Circle
    {
        VertexBuffer vbo;
        float radius = -1F;
        float thickness;
    }

    private void updateSphere()
    {
        float scale = BBSSettings.axesScale.get();
        float thickness = BBSSettings.axesThickness.get();

        if (this.sphereVbo == null || scale != this.lastScale || thickness != this.lastSphereThickness)
        {
            if (this.sphereVbo != null)
            {
                this.sphereVbo.close();
            }

            this.sphereVbo = new VertexBuffer(BufferUsage.STATIC_WRITE);

            float radius = SPHERE_RADIUS * scale;
            BufferBuilder builder = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);

            Draw.sphere(builder, new PoseStack(), radius, 24, 24, 1F, 1F, 1F, 1F);
            this.sphereVbo.bind();
            this.sphereVbo.upload(builder.buildOrThrow());
            VertexBuffer.unbind();

            this.lastScale = scale;
            this.lastSphereThickness = thickness;
        }
    }

    private void ensureCircle(Circle circle, float radius, float thickness)
    {
        if (circle.vbo != null
            && Float.compare(radius, circle.radius) == 0
            && Float.compare(thickness, circle.thickness) == 0)
        {
            return;
        }

        if (circle.vbo != null)
        {
            circle.vbo.close();
        }

        circle.vbo = new VertexBuffer(BufferUsage.DYNAMIC_WRITE);

        BufferBuilder builder = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);

        Draw.arc3D(builder, IDENTITY, Axis.Y, radius, thickness, 1F, 1F, 1F, 0F, 360F);
        circle.vbo.bind();
        circle.vbo.upload(builder.buildOrThrow());
        VertexBuffer.unbind();

        circle.radius = radius;
        circle.thickness = thickness;
    }

    public void drawSphere(Matrix4f modelView, Matrix4f projection)
    {
        this.drawSphere(modelView, projection, 1F, 1F, 1F, 1F, 1F);
    }

    /**
     * Draws the trackball sphere. {@code radiusScale} is relative to the cached ring radius
     * ({@code 0.22 * axesScale}) so rotate/combined/top can use 2.2-sized frosted balls.
     */
    public void drawSphere(Matrix4f modelView, Matrix4f projection, float r, float g, float b, float a, float radiusScale)
    {
        this.updateSphere();

        float[] shaderColor = RenderSystem.getShaderColor();
        float pr = shaderColor[0];
        float pg = shaderColor[1];
        float pb = shaderColor[2];
        float pa = shaderColor[3];

        Matrix4f matrix = new Matrix4f(modelView);

        if (radiusScale != 1F)
        {
            matrix.scale(radiusScale, radiusScale, radiusScale);
        }

        RenderSystem.setShaderColor(r, g, b, a);
        this.sphereVbo.bind();
        CompiledShaderProgram program = Minecraft.getInstance().getShaderManager().getProgram(CoreShaders.POSITION_COLOR);
        this.sphereVbo.drawWithShader(matrix, projection, program);
        VertexBuffer.unbind();
        RenderSystem.setShaderColor(pr, pg, pb, pa);
    }

    public void drawOccluded(PoseStack stack, Axis axis, float radius, float thickness, float r, float g, float b)
    {
        Vector2f arc = this.arcScratch;

        this.visibleArc(stack, axis, arc);

        ArcSlot slot = this.arcSlots[axis.ordinal()];

        if (slot.vbo == null
            || Float.compare(slot.radius, radius) != 0
            || Float.compare(slot.thickness, thickness) != 0
            || Float.compare(slot.start, arc.x) != 0
            || Float.compare(slot.sweep, arc.y) != 0)
        {
            if (slot.vbo == null)
            {
                slot.vbo = new VertexBuffer(BufferUsage.DYNAMIC_WRITE);
            }

            BufferBuilder builder = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
            Draw.arc3D(builder, IDENTITY, Axis.Y, radius, thickness, 1F, 1F, 1F, arc.x, arc.y,
                64, 12, arc.y < 360F ? RING_TAPER_DEGREES : 0F);
            slot.vbo.bind();
            slot.vbo.upload(builder.buildOrThrow());
            VertexBuffer.unbind();

            slot.radius = radius;
            slot.thickness = thickness;
            slot.start = arc.x;
            slot.sweep = arc.y;
        }

        Matrix4f matrix = new Matrix4f(stack.last().pose());

        if (axis == Axis.X)
        {
            matrix.rotateZ(MathUtils.PI / 2F);
        }
        else if (axis == Axis.Z)
        {
            matrix.rotateX(MathUtils.PI / 2F);
        }

        float[] shaderColor = RenderSystem.getShaderColor();
        float pr = shaderColor[0];
        float pg = shaderColor[1];
        float pb = shaderColor[2];
        float pa = shaderColor[3];

        RenderSystem.setShaderColor(r, g, b, pa);
        slot.vbo.bind();
        CompiledShaderProgram program = Minecraft.getInstance().getShaderManager().getProgram(CoreShaders.POSITION_COLOR);
        slot.vbo.drawWithShader(matrix, RenderSystem.getProjectionMatrix(), program);
        VertexBuffer.unbind();
        RenderSystem.setShaderColor(pr, pg, pb, pa);
    }

    /**
     * Camera-facing view ring at {@code radius} with the same tube {@code thickness} as XYZ rings
     * (no matrix scale — that would fatten the tube when the ring sits outside the cage).
     */
    public void drawBillboard(PoseStack stack, float radius, float thickness, float r, float g, float b, float a)
    {
        this.drawCircle(this.viewRing, stack, radius, thickness, r, g, b, a);
    }

    /** The white circle of the centre, also facing the camera. */
    public void drawCentre(PoseStack stack, float radius, float thickness, float a)
    {
        this.drawCircle(this.centre, stack, radius, thickness, 1F, 1F, 1F, a);
    }

    private void drawCircle(Circle circle, PoseStack stack, float radius, float thickness, float r, float g, float b, float a)
    {
        this.ensureCircle(circle, radius, thickness);

        stack.pushPose();

        Matrix4f matrix = stack.last().pose();
        Vector3f toCamera = CameraUtils.isParallel(RenderSystem.getProjectionMatrix()) ? new Vector3f(0F, 0F, 1F) : matrix.getTranslation(new Vector3f()).negate();
        Matrix3f inverse = GizmoJacobian.inverse(matrix.get3x3(new Matrix3f()));

        if (inverse.isFinite() && inverse.determinant() != 0F)
        {
            inverse.transform(toCamera);
        }

        if (toCamera.lengthSquared() > 1.0E-8F)
        {
            toCamera.normalize();
            stack.mulPose(new Quaternionf().rotationTo(0F, 1F, 0F, toCamera.x, toCamera.y, toCamera.z));
        }

        RenderSystem.setShaderColor(r, g, b, a);
        circle.vbo.bind();
        CompiledShaderProgram program = Minecraft.getInstance().getShaderManager().getProgram(CoreShaders.POSITION_COLOR);
        circle.vbo.drawWithShader(stack.last().pose(), RenderSystem.getProjectionMatrix(), program);
        VertexBuffer.unbind();
        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);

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
