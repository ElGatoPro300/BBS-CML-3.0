package mchorse.bbs_mod.ui.utils;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.ui.framework.elements.input.drag.DragStrategy;
import mchorse.bbs_mod.ui.framework.elements.input.drag.TransformGesture;
import mchorse.bbs_mod.ui.framework.elements.input.drag.TransformOp;
import mchorse.bbs_mod.utils.Axis;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.renderer.GameRenderer;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;

import org.lwjgl.opengl.GL11;

/**
 * Sweep pie visualization for rotation drags.
 */
public class GizmoPie
{
    public static void draw(PoseStack stack, TransformGesture transform, DragStrategy ringGesture)
    {
        if (transform == null || !transform.isEditing() || transform.getOp() != TransformOp.ROTATE)
        {
            return;
        }

        if (transform.isSphereRotate() || transform.isViewRotate())
        {
            return;
        }

        Axis axis = transform.getAxis();

        if (axis != null)
        {
            drawAxis(stack, transform, ringGesture, axis);
        }
    }

    private static void drawAxis(PoseStack stack, TransformGesture transform, DragStrategy ringGesture, Axis axis)
    {
        if (transform.drag() == null)
        {
            return;
        }

        float scale = BBSSettings.axesScale.get();
        float radius = 0.22F * scale;

        Vector3f initialVec = transform.getInitialDragRingVec();

        Vector3f axisX = transform.drag().gizmoWorldAxes.getColumn(0, new Vector3f());
        Vector3f axisY = transform.drag().gizmoWorldAxes.getColumn(1, new Vector3f());
        Vector3f axisZ = transform.drag().gizmoWorldAxes.getColumn(2, new Vector3f());

        Vector3f dragAxisDir = ringGesture != null ? ringGesture.ringAxisDir() : null;

        if (dragAxisDir == null)
        {
            dragAxisDir = transform.drag().frameBasis(transform.space()).getColumn(axis.ordinal(), new Vector3f());
        }

        float gx = initialVec.dot(axisX);
        float gy = initialVec.dot(axisY);
        float gz = initialVec.dot(axisZ);

        float px = 0;
        float pz = 0;
        float sweepDir = 1;

        if (axis == Axis.Y)
        {
            px = gx;
            pz = gz;
            sweepDir = Math.signum(dragAxisDir.dot(new Vector3f(axisY).mul(-1)));
        }
        else if (axis == Axis.X)
        {
            px = gy;
            pz = gz;
            sweepDir = Math.signum(dragAxisDir.dot(axisX));
        }
        else if (axis == Axis.Z)
        {
            px = gx;
            pz = -gy;
            sweepDir = Math.signum(dragAxisDir.dot(new Vector3f(axisZ).mul(-1)));
        }

        if (sweepDir == 0)
        {
            sweepDir = 1;
        }

        float startDeg = MathUtils.toDeg((float) Math.atan2(pz, px));
        float sweepDeg = transform.getAccumulatedRotateDeg() * sweepDir;

        stack.pushPose();

        if (axis == Axis.X)
        {
            stack.mulPose(com.mojang.math.Axis.ZP.rotation(MathUtils.PI / 2F));
        }
        else if (axis == Axis.Z)
        {
            stack.mulPose(com.mojang.math.Axis.XP.rotation(MathUtils.PI / 2F));
        }

        int color = axis == Axis.X ? Colors.RED : (axis == Axis.Y ? Colors.GREEN : Colors.BLUE);
        float r = Colors.getR(color);
        float g = Colors.getG(color);
        float b = Colors.getB(color);
        float a = 0.25F;

        Matrix4f mat = stack.last().pose();

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.depthFunc(GL11.GL_ALWAYS);
        RenderSystem.disableCull();

        BufferBuilder builder = Tesselator.getInstance().getBuilder();
        builder.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);

        int segments = Math.max(12, (int) (Math.abs(sweepDeg) / 360F * 64F));
        float step = sweepDeg / segments;

        for (int i = 0; i < segments; i++)
        {
            float a1 = MathUtils.toRad(startDeg + step * i);
            float a2 = MathUtils.toRad(startDeg + step * (i + 1));

            float x1 = (float) Math.cos(a1) * radius;
            float z1 = (float) Math.sin(a1) * radius;
            float x2 = (float) Math.cos(a2) * radius;
            float z2 = (float) Math.sin(a2) * radius;

            builder.vertex(mat, 0, 0, 0).color(r, g, b, a).endVertex();

            if (sweepDeg > 0)
            {
                builder.vertex(mat, x1, 0, z1).color(r, g, b, a).endVertex();
                builder.vertex(mat, x2, 0, z2).color(r, g, b, a).endVertex();
            }
            else
            {
                builder.vertex(mat, x2, 0, z2).color(r, g, b, a).endVertex();
                builder.vertex(mat, x1, 0, z1).color(r, g, b, a).endVertex();
            }
        }

        BufferUploader.drawWithShader(builder.end());

        float lineThickness = 0.005F * scale;
        builder = Tesselator.getInstance().getBuilder();
        builder.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);

        float endDeg = startDeg + sweepDeg;

        float sx = (float) Math.cos(MathUtils.toRad(startDeg)) * radius;
        float sz = (float) Math.sin(MathUtils.toRad(startDeg)) * radius;
        float ex = (float) Math.cos(MathUtils.toRad(endDeg)) * radius;
        float ez = (float) Math.sin(MathUtils.toRad(endDeg)) * radius;

        Vector3f p1 = new Vector3f(-sz, 0, sx).normalize().mul(lineThickness);

        builder.vertex(mat, p1.x, 0, p1.z).color(r, g, b, 1F).endVertex();
        builder.vertex(mat, -p1.x, 0, -p1.z).color(r, g, b, 1F).endVertex();
        builder.vertex(mat, sx - p1.x, 0, sz - p1.z).color(r, g, b, 1F).endVertex();

        builder.vertex(mat, p1.x, 0, p1.z).color(r, g, b, 1F).endVertex();
        builder.vertex(mat, sx - p1.x, 0, sz - p1.z).color(r, g, b, 1F).endVertex();
        builder.vertex(mat, sx + p1.x, 0, sz + p1.z).color(r, g, b, 1F).endVertex();

        Vector3f p2 = new Vector3f(-ez, 0, ex).normalize().mul(lineThickness);
        builder.vertex(mat, p2.x, 0, p2.z).color(r, g, b, 1F).endVertex();
        builder.vertex(mat, -p2.x, 0, -p2.z).color(r, g, b, 1F).endVertex();
        builder.vertex(mat, ex - p2.x, 0, ez - p2.z).color(r, g, b, 1F).endVertex();

        builder.vertex(mat, p2.x, 0, p2.z).color(r, g, b, 1F).endVertex();
        builder.vertex(mat, ex - p2.x, 0, ez - p2.z).color(r, g, b, 1F).endVertex();
        builder.vertex(mat, ex + p2.x, 0, ez + p2.z).color(r, g, b, 1F).endVertex();

        BufferUploader.drawWithShader(builder.end());

        RenderSystem.enableCull();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.disableBlend();

        stack.popPose();
    }
}
