package mchorse.bbs_mod.ui.utils;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.render.Tesselator;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.Draw;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.ui.framework.elements.input.drag.DragStrategy;
import mchorse.bbs_mod.ui.framework.elements.input.drag.TransformGesture;
import mchorse.bbs_mod.utils.Axis;
import mchorse.bbs_mod.utils.colors.Colors;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;

/**
 * Low-level pass executor for gizmo visual handles, stencil handles,
 * depth-occluded layering, and infinite axis guide lines.
 */
final class GizmoGeometryPass
{
    private GizmoGeometryPass()
    {}

    static void drawOccludedGizmo(
        PoseStack stack,
        GizmoHandleLayout.Layout layout,
        TransformGesture currentGesture,
        DragStrategy ringDragGesture,
        GizmoRings rings,
        Runnable drawTrackball
    )
    {
        GlState._enableDepthTest();

        clearUnderAxes(stack, layout, currentGesture, rings);

        GlState._enableBlend();
        drawAxes(stack, layout, currentGesture, rings);

        drawTrackball.run();

        GlState._depthFunc(CompareOp.ALWAYS_PASS);

        try (GlState.WriteScope writes = GlState.overrideWrites(false, null))
        {
            GizmoPie.draw(stack, currentGesture, ringDragGesture);
        }

        GlState._depthFunc(DepthConvention.CLOSER_OR_EQUAL);
    }

    /**
     * The depth range trick without a depth range: the handles are drawn with no color and with a
     * projection that puts every pixel at the far plane, so the depth of the scene is cleared under them only and the
     * handles then occlude each other but not the models.
     */
    private static void clearUnderAxes(PoseStack stack, GizmoHandleLayout.Layout layout, TransformGesture currentGesture, GizmoRings rings)
    {
        ProjectionType projectionType = RenderSystem.getProjectionType();
        Matrix4f projection = new Matrix4f(BBSRendering.getProjectionMatrix());
        /* A clip z of 0 is the far plane with the reversed depth and the 0..1 range */
        Matrix4f far = new Matrix4f(projection).m02(0F).m12(0F).m22(0F).m32(0F);

        BBSRendering.setProjectionMatrix(far, projectionType);
        GlState._depthFunc(CompareOp.ALWAYS_PASS);

        try (GlState.WriteScope writes = GlState.overrideWrites(true, false))
        {
            drawAxes(stack, layout, currentGesture, rings);
        }
        finally
        {
            BBSRendering.setProjectionMatrix(projection, projectionType);
            GlState._depthFunc(DepthConvention.CLOSER_OR_EQUAL);
        }
    }

    static void drawAxes(
        PoseStack stack,
        GizmoHandleLayout.Layout layout,
        TransformGesture currentGesture,
        GizmoRings rings
    )
    {
        Gizmo.Handle active = layout.active;
        BufferBuilder builder = null;
        boolean building = false;

        if (layout.showRotate)
        {
            boolean constrained = currentGesture != null && currentGesture.rotationConstrained();

            GizmoHandleLayout.collectRings(layout, new GizmoHandleLayout.RingSink()
            {
                @Override
                public void ring(Gizmo.Handle handle, Axis axis, float radius, float ringThickness, int color)
                {
                    rings.drawOccluded(stack, axis, radius, ringThickness,
                        dimmed(Colors.getR(color), constrained),
                        dimmed(Colors.getG(color), constrained),
                        dimmed(Colors.getB(color), constrained),
                        BBSSettings.gizmoOpacity.get() * (constrained ? 0.35F : 1F));
                }

                @Override
                public void viewRing(Gizmo.Handle handle, int color)
                {
                    float alpha = Colors.getA(color) * BBSSettings.gizmoOpacity.get() * (constrained ? 0.35F : 1F);
                    float thickness = GizmoHandleLayout.RING_THICKNESS_FACTOR * layout.scale * layout.thickness;
                    float radius = layout.ringRadius * GizmoRings.VIEW_RING_SCALE;

                    rings.drawBillboard(stack, radius, thickness,
                        Colors.getR(color), Colors.getG(color), Colors.getB(color), alpha);
                }
            });
        }

        if (layout.showsBoxes())
        {
            builder = Tesselator.getInstance().begin(PrimitiveTopology.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
            building = true;

            final BufferBuilder b = builder;

            GizmoHandleLayout.collectHandles(layout, new GizmoHandleLayout.HandleSink()
            {
                @Override
                public void box(Gizmo.Handle handle, float x1, float y1, float z1, float x2, float y2, float z2, int color)
                {
                    Draw.fillBox(b, stack, x1, y1, z1, x2, y2, z2, color);
                }

                @Override
                public void cone(Gizmo.Handle handle, float apexX, float apexY, float apexZ, float baseX, float baseY, float baseZ, float radius, int segments, int color)
                {
                    Draw.cone(b, stack, apexX, apexY, apexZ, baseX, baseY, baseZ, radius, segments, color);
                }
            });
        }

        if (active == null && layout.centre == null)
        {
            float centreHalf = layout.axisOffset;

            if (!building)
            {
                builder = Tesselator.getInstance().begin(PrimitiveTopology.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
                building = true;
            }

            Draw.fillBox(builder, stack, -centreHalf, -centreHalf, -centreHalf, centreHalf, centreHalf, centreHalf, Colors.WHITE);
        }

        if (building && builder != null)
        {
            Draw.flush(builder, Draw.getPositionColorLayer());
        }

        if (layout.centre != null)
        {
            rings.drawCentre(stack, layout.centreRadius, GizmoHandleLayout.RING_THICKNESS_FACTOR * layout.scale * layout.thickness, BBSSettings.gizmoOpacity.get());
        }
    }

    static void drawStencilHandles(PoseStack stack, GizmoHandleLayout.Layout layout, GizmoRings rings)
    {
        GlState._disableDepthTest();

        if (layout.showRotate)
        {
            GizmoHandleLayout.collectRings(layout, new GizmoHandleLayout.RingSink()
            {
                @Override
                public void ring(Gizmo.Handle handle, Axis axis, float radius, float ringThickness, int color)
                {
                    rings.drawOccluded(stack, axis, radius, ringThickness, handle.index / 255F, 0F, 0F, 1F, false);
                }

                @Override
                public void viewRing(Gizmo.Handle handle, int color)
                {
                    float thickness = GizmoHandleLayout.RING_THICKNESS_FACTOR * layout.scale * layout.thickness;
                    float radius = layout.ringRadius * GizmoRings.VIEW_RING_SCALE;

                    rings.drawBillboard(stack, radius, thickness, handle.index / 255F, 0F, 0F, 1F, false);
                }
            });
        }

        if (layout.showsBoxes())
        {
            BufferBuilder builder = Tesselator.getInstance().begin(PrimitiveTopology.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);

            GizmoHandleLayout.collectHandles(layout, new GizmoHandleLayout.HandleSink()
            {
                @Override
                public void box(Gizmo.Handle handle, float x1, float y1, float z1, float x2, float y2, float z2, int color)
                {
                    Draw.fillBox(builder, stack, x1, y1, z1, x2, y2, z2, handle.index / 255F, 0F, 0F, 1F);
                }

                @Override
                public void centreMask(float half)
                {
                    Draw.fillBox(builder, stack, -half, -half, -half, half, half, half, 0F, 0F, 0F, 1F);
                }
            });

            Draw.flush(builder, Draw.getPositionColorNoDepthLayer());
        }

        /* All of the inside of the circle grabs, and over the bars that end there */
        if (layout.centre != null)
        {
            rings.drawSphere(new Matrix4f(BBSRendering.getModelViewMatrix()).mul(stack.last().pose()), BBSRendering.getProjectionMatrix(), layout.centre.index / 255F, 0F, 0F, 1F, layout.centreRadius / (GizmoRings.SPHERE_RADIUS * layout.scale));
        }

        GlState._enableDepthTest();
    }

    static void drawInfiniteLine(
        PoseStack stack,
        int debugIndex,
        TransformGesture currentGesture,
        boolean hasLastCameraView,
        Matrix4f lastCameraView
    )
    {
        if (debugIndex < Gizmo.STENCIL_X || debugIndex > Gizmo.STENCIL_ZY)
        {
            return;
        }

        float lengthMul = BBSSettings.gizmoGuideLength == null ? 2F : BBSSettings.gizmoGuideLength.get();
        float thicknessMul = BBSSettings.gizmoGuideThickness == null ? 2F : BBSSettings.gizmoGuideThickness.get();
        float alpha = BBSSettings.gizmoGuideOpacity == null ? 0.35F : BBSSettings.gizmoGuideOpacity.get();

        stack.pushPose();
        orientGuide(stack, currentGesture, hasLastCameraView, lastCameraView);

        BufferBuilder builder = Tesselator.getInstance().begin(PrimitiveTopology.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        float size = 50F * lengthMul;
        float t = 0.0025F * thicknessMul;

        if (debugIndex == Gizmo.STENCIL_X || debugIndex == Gizmo.STENCIL_XZ || debugIndex == Gizmo.STENCIL_XY)
        {
            Draw.fillBox(builder, stack, -size, -t, -t, size, t, t, Colors.setA(Colors.RED, alpha));
        }

        if (debugIndex == Gizmo.STENCIL_Y || debugIndex == Gizmo.STENCIL_XY || debugIndex == Gizmo.STENCIL_ZY)
        {
            Draw.fillBox(builder, stack, -t, -size, -t, t, size, t, Colors.setA(Colors.GREEN, alpha));
        }

        if (debugIndex == Gizmo.STENCIL_Z || debugIndex == Gizmo.STENCIL_XZ || debugIndex == Gizmo.STENCIL_ZY)
        {
            Draw.fillBox(builder, stack, -t, -t, -size, t, t, size, Colors.setA(Colors.BLUE, alpha));
        }

        GlState._depthFunc(CompareOp.ALWAYS_PASS);
        Draw.flush(builder, Draw.getPositionColorNoDepthLayer());
        GlState._depthFunc(DepthConvention.CLOSER_OR_EQUAL);

        stack.popPose();
    }

    private static void orientGuide(PoseStack stack, TransformGesture gesture, boolean hasLastCameraView, Matrix4f lastCameraView)
    {
        GizmoDrag drag = gesture == null ? null : gesture.drag();

        if (drag == null || !hasLastCameraView)
        {
            return;
        }

        Matrix4f matrix = stack.last().pose();
        Vector3f translation = matrix.getTranslation(new Vector3f());
        Matrix3f basis = lastCameraView.get3x3(new Matrix3f()).mul(drag.frameBasis(gesture.space()));

        matrix.set(new Matrix4f(basis).setTranslation(translation));
    }

    private static float dimmed(float channel, boolean constrained)
    {
        return constrained ? channel * 0.25F + 0.3F : channel;
    }
}
