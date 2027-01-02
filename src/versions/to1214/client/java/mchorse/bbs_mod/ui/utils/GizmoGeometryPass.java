package mchorse.bbs_mod.ui.utils;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.Draw;
import mchorse.bbs_mod.graphics.DrawLook;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.platform.BuiltMesh;
import mchorse.bbs_mod.platform.Meshes;
import mchorse.bbs_mod.platform.Programs;
import mchorse.bbs_mod.ui.framework.elements.input.drag.DragStrategy;
import mchorse.bbs_mod.ui.framework.elements.input.drag.TransformGesture;
import mchorse.bbs_mod.utils.Axis;
import mchorse.bbs_mod.utils.colors.Colors;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;

import org.lwjgl.opengl.GL11;

/**
 * Low-level OpenGL pass executor for gizmo visual handles, stencil handles,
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
        float opacity = BBSSettings.gizmoOpacity.get();

        GlState.enableDepthTest();
        GlState.depthMask(true);

        GL11.glDepthRange(1D, 1D);
        GlState.depthFunc(GL11.GL_ALWAYS);
        GlState.colorMask(false, false, false, false);
        drawAxes(stack, layout, currentGesture, rings);

        GL11.glDepthRange(0D, 1D);
        GlState.colorMask(true, true, true, true);
        DepthConvention.depthCloserOrEqual();

        GlState.enableBlend();
        GlState.defaultBlendFunc();
        DrawLook.setColor(1F, 1F, 1F, opacity);
        drawAxes(stack, layout, currentGesture, rings);

        drawTrackball.run();

        GlState.depthMask(false);
        GlState.depthFunc(GL11.GL_ALWAYS);
        DrawLook.setColor(1F, 1F, 1F, opacity);
        GizmoPie.draw(stack, currentGesture, ringDragGesture);
        GlState.depthMask(true);

        DrawLook.setColor(1F, 1F, 1F, 1F);
        DepthConvention.depthCloserOrEqual();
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
                        dimmed(Colors.getB(color), constrained));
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
            builder = Meshes.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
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
                builder = Meshes.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
                building = true;
            }

            Draw.fillBox(builder, stack, -centreHalf, -centreHalf, -centreHalf, centreHalf, centreHalf, centreHalf, Colors.WHITE);
        }

        if (building && builder != null)
        {
            BuiltMesh built = Meshes.build(builder);

            if (built != null)
            {
                DrawLook.setColor(1F, 1F, 1F, BBSSettings.gizmoOpacity.get());
                Programs.use(Programs::positionColor);
                Meshes.draw(built);
            }
        }

        if (layout.centre != null)
        {
            rings.drawCentre(stack, layout.centreRadius, GizmoHandleLayout.RING_THICKNESS_FACTOR * layout.scale * layout.thickness, BBSSettings.gizmoOpacity.get());
        }
    }

    static void drawStencilHandles(PoseStack stack, GizmoHandleLayout.Layout layout, GizmoRings rings)
    {
        GlState.disableDepthTest();

        if (layout.showRotate)
        {
            GizmoHandleLayout.collectRings(layout, new GizmoHandleLayout.RingSink()
            {
                @Override
                public void ring(Gizmo.Handle handle, Axis axis, float radius, float ringThickness, int color)
                {
                    rings.drawOccluded(stack, axis, radius, ringThickness, handle.index / 255F, 0F, 0F);
                }

                @Override
                public void viewRing(Gizmo.Handle handle, int color)
                {
                    float thickness = GizmoHandleLayout.RING_THICKNESS_FACTOR * layout.scale * layout.thickness;
                    float radius = layout.ringRadius * GizmoRings.VIEW_RING_SCALE;

                    rings.drawBillboard(stack, radius, thickness, handle.index / 255F, 0F, 0F, 1F);
                }
            });
        }

        if (layout.showsBoxes())
        {
            BufferBuilder builder = Meshes.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);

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

            BuiltMesh built = Meshes.build(builder);

            if (built != null)
            {
                Programs.use(Programs::positionColor);
                Meshes.draw(built);
            }
        }

        /* All of the inside of the circle grabs, and over the bars that end there */
        if (layout.centre != null)
        {
            rings.drawSphere(stack.last().pose(), DrawLook.getProjection(), layout.centre.index / 255F, 0F, 0F, 1F, layout.centreRadius / (GizmoRings.SPHERE_RADIUS * layout.scale));
        }

        GlState.enableDepthTest();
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

        BufferBuilder builder = Meshes.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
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

        BuiltMesh built = Meshes.build(builder);

        if (built != null)
        {
            GlState.enableBlend();
            GlState.defaultBlendFunc();
            Programs.use(Programs::positionColor);
            DrawLook.setColor(1F, 1F, 1F, 1F);
            GlState.depthFunc(GL11.GL_ALWAYS);
            Meshes.draw(built);
            DepthConvention.depthCloserOrEqual();
        }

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
