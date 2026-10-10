package mchorse.bbs_mod.ui.utils;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.utils.Axis;
import mchorse.bbs_mod.utils.colors.Colors;

/**
 * Handle and rotation-ring geometry for the 3D transform gizmo (visual + stencil passes).
 */
public final class GizmoHandleLayout
{
    private static final float AXIS_SIZE = 0.25F;
    private static final float AXIS_OFFSET = 0.008F;
    private static final float SCALE_CUBE_HALF = 0.032F;
    private static final float SCREEN_CUBE_HALF = 0.03F;
    /** Tip length as fraction of |axisSize| — shorter when scale cubes share the tip (2.2). */
    private static final float MOVE_TIP_LENGTH = 0.35F;
    private static final float MOVE_TIP_LENGTH_WITH_SCALE = 0.18F;
    private static final float MOVE_TIP_RADIUS_FACTOR = 2.4F;
    private static final int MOVE_TIP_SEGMENTS = 10;

    private GizmoHandleLayout()
    {}

    public static Layout layout(Gizmo.Handle active, Gizmo.HandleMask mask, float innerScale)
    {
        return new Layout(active, mask, innerScale);
    }

    public static float idleCentreHalf(Layout layout)
    {
        return layout.showsBoxes() || layout.showRotate
            ? layout.axisOffset
            : SCREEN_CUBE_HALF * layout.scale * layout.thickness;
    }

    public static void collectRings(Layout layout, RingSink sink)
    {
        Gizmo.Handle active = layout.active;

        if (layout.showRings)
        {
            float scale = BBSSettings.axesScale.get();
            float radius = 0.22F * scale;
            float ringThickness = 0.02F * scale * BBSSettings.axesThickness.get();

            if (layout.mask.allowsRotateAxis(Axis.Z) && (active == null || active == Gizmo.Handle.ROTATE_Z))
            {
                sink.ring(Gizmo.Handle.ROTATE_Z, Axis.Z, radius, ringThickness, Colors.BLUE);
            }

            if (layout.mask.allowsRotateAxis(Axis.X) && (active == null || active == Gizmo.Handle.ROTATE_X))
            {
                sink.ring(Gizmo.Handle.ROTATE_X, Axis.X, radius, ringThickness, Colors.RED);
            }

            if (layout.mask.allowsRotateAxis(Axis.Y) && (active == null || active == Gizmo.Handle.ROTATE_Y))
            {
                sink.ring(Gizmo.Handle.ROTATE_Y, Axis.Y, radius, ringThickness, Colors.GREEN);
            }
        }

        if (layout.showViewRing)
        {
            sink.viewRing(Gizmo.Handle.VIEW, Colors.LIGHTEST_GRAY);
        }
    }

    public static void collectHandles(Layout layout, HandleSink sink)
    {
        Gizmo.Handle active = layout.active;
        boolean showMove = layout.showMove;
        boolean showScale = layout.showScale;
        float axisSize = layout.axisSize;
        float axisOffset = layout.axisOffset;
        float scale = layout.scale;
        float thickness = layout.thickness;
        float planeSize = layout.planeSize;

        Gizmo.Handle barX = showMove ? Gizmo.Handle.MOVE_X : Gizmo.Handle.SCALE_X;
        Gizmo.Handle barY = showMove ? Gizmo.Handle.MOVE_Y : Gizmo.Handle.SCALE_Y;
        Gizmo.Handle barZ = showMove ? Gizmo.Handle.MOVE_Z : Gizmo.Handle.SCALE_Z;
        Gizmo.Handle planeXZ = showMove ? Gizmo.Handle.MOVE_XZ : Gizmo.Handle.SCALE_XZ;
        Gizmo.Handle planeXY = showMove ? Gizmo.Handle.MOVE_XY : Gizmo.Handle.SCALE_XY;
        Gizmo.Handle planeZY = showMove ? Gizmo.Handle.MOVE_ZY : Gizmo.Handle.SCALE_ZY;

        float tipLength = Math.abs(axisSize) * (showMove && showScale ? MOVE_TIP_LENGTH_WITH_SCALE : MOVE_TIP_LENGTH);
        float tipRadius = axisOffset * MOVE_TIP_RADIUS_FACTOR;

        if (active == null || active == barX)
        {
            sink.box(barX, 0, -axisOffset, -axisOffset, axisSize, axisOffset, axisOffset, Colors.RED);

            if (showMove)
            {
                /* Apex outward; base meets shaft end — visual only (stencil HandleSink no-ops cone). */
                sink.cone(barX, axisSize + tipLength, 0F, 0F, axisSize, 0F, 0F, tipRadius, MOVE_TIP_SEGMENTS, Colors.RED);
            }
        }

        if (active == null || active == barY)
        {
            sink.box(barY, -axisOffset, 0, -axisOffset, axisOffset, axisSize, axisOffset, Colors.GREEN);

            if (showMove)
            {
                sink.cone(barY, 0F, axisSize + tipLength, 0F, 0F, axisSize, 0F, tipRadius, MOVE_TIP_SEGMENTS, Colors.GREEN);
            }
        }

        if (active == null || active == barZ)
        {
            sink.box(barZ, -axisOffset, -axisOffset, 0, axisOffset, axisOffset, axisSize, Colors.BLUE);

            if (showMove)
            {
                sink.cone(barZ, 0F, 0F, axisSize + tipLength, 0F, 0F, axisSize, tipRadius, MOVE_TIP_SEGMENTS, Colors.BLUE);
            }
        }

        sink.centreMask(axisOffset);

        if (showMove && layout.mask.allows(Gizmo.Op.SCREEN) && (active == null || active == Gizmo.Handle.SCREEN))
        {
            float screenHalf = SCREEN_CUBE_HALF * scale * thickness;

            sink.box(Gizmo.Handle.SCREEN, -screenHalf, -screenHalf, -screenHalf, screenHalf, screenHalf, screenHalf, Colors.WHITE);
        }

        if (showScale && !showMove && layout.mask.allows(Gizmo.Op.SCALE_ALL) && (active == null || active == Gizmo.Handle.SCALE_ALL))
        {
            float scaleAllHalf = SCREEN_CUBE_HALF * scale * thickness;

            sink.box(Gizmo.Handle.SCALE_ALL, -scaleAllHalf, -scaleAllHalf, -scaleAllHalf, scaleAllHalf, scaleAllHalf, scaleAllHalf, Colors.WHITE);
        }

        float planeStart = axisSize * 0.2F;
        float planeEnd = planeStart + axisSize * 0.2F * planeSize;
        float planeThickness = axisOffset * 0.5F;

        if (active == null || active == planeXZ)
        {
            sink.box(planeXZ, planeStart, -planeThickness, planeStart, planeEnd, planeThickness, planeEnd, Colors.PLANE_XZ);
        }

        if (active == null || active == planeXY)
        {
            sink.box(planeXY, planeStart, planeStart, -planeThickness, planeEnd, planeEnd, planeThickness, Colors.PLANE_XY);
        }

        if (active == null || active == planeZY)
        {
            sink.box(planeZY, -planeThickness, planeStart, planeStart, planeThickness, planeEnd, planeEnd, Colors.PLANE_ZY);
        }

        if (showScale)
        {
            float cubeHalf = SCALE_CUBE_HALF * scale * thickness;

            if (active == null || active == Gizmo.Handle.SCALE_X)
            {
                sink.box(Gizmo.Handle.SCALE_X, axisSize - cubeHalf, -cubeHalf, -cubeHalf, axisSize + cubeHalf, cubeHalf, cubeHalf, Colors.RED);
            }

            if (active == null || active == Gizmo.Handle.SCALE_Y)
            {
                sink.box(Gizmo.Handle.SCALE_Y, -cubeHalf, axisSize - cubeHalf, -cubeHalf, cubeHalf, axisSize + cubeHalf, cubeHalf, Colors.GREEN);
            }

            if (active == null || active == Gizmo.Handle.SCALE_Z)
            {
                sink.box(Gizmo.Handle.SCALE_Z, -cubeHalf, -cubeHalf, axisSize - cubeHalf, cubeHalf, cubeHalf, axisSize + cubeHalf, Colors.BLUE);
            }
        }
    }

    public interface HandleSink
    {
        void box(Gizmo.Handle handle, float x1, float y1, float z1, float x2, float y2, float z2, int color);

        /**
         * Translate arrow tip (visual). Default no-op so stencil/hit sinks keep box picking only.
         */
        default void cone(Gizmo.Handle handle, float apexX, float apexY, float apexZ, float baseX, float baseY, float baseZ, float radius, int segments, int color)
        {}

        default void centreMask(float half)
        {}
    }

    public interface RingSink
    {
        void ring(Gizmo.Handle handle, Axis axis, float radius, float thickness, int color);

        void viewRing(Gizmo.Handle handle, int color);
    }

    public static final class Layout
    {
        public final Gizmo.Handle active;
        public final Gizmo.HandleMask mask;

        public final boolean showRings;
        public final boolean showViewRing;

        public final boolean showMove;
        public final boolean showScale;
        public final boolean showRotate;

        public final float scale;
        public final float thickness;
        public final float planeSize;

        public final float axisSize;
        public final float axisOffset;

        private Layout(Gizmo.Handle active, Gizmo.HandleMask mask, float innerScale)
        {
            this.active = active;
            this.mask = mask;

            this.showRings = Gizmo.Element.ROTATE.isVisible() && mask.allows(Gizmo.Op.ROTATE) && (active == null || active.op == Gizmo.Op.ROTATE);
            this.showViewRing = Gizmo.Element.VIEW_ROTATE.isVisible() && mask.allows(Gizmo.Op.VIEW) && (active == null || active.op == Gizmo.Op.VIEW);

            this.showMove = Gizmo.Element.TRANSLATE.isVisible() && mask.allows(Gizmo.Op.MOVE) && (active == null || active.op == Gizmo.Op.MOVE || active.op == Gizmo.Op.SCREEN);
            this.showScale = Gizmo.Element.SCALE.isVisible() && mask.allows(Gizmo.Op.SCALE) && (active == null || active.op == Gizmo.Op.SCALE || active.op == Gizmo.Op.SCALE_ALL);
            this.showRotate = this.showRings || this.showViewRing;

            this.scale = BBSSettings.axesScale.get();
            this.thickness = BBSSettings.axesThickness.get();
            this.planeSize = BBSSettings.gizmoPlaneSize.get();

            this.axisSize = AXIS_SIZE * this.scale * innerScale;
            this.axisOffset = AXIS_OFFSET * this.scale * this.thickness;
        }

        public boolean showsBoxes()
        {
            return this.showMove || this.showScale;
        }
    }
}
