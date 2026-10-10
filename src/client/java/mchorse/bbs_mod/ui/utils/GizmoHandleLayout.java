package mchorse.bbs_mod.ui.utils;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.utils.Axis;
import mchorse.bbs_mod.utils.colors.Colors;

/**
 * Handle and rotation-ring geometry for the 3D transform gizmo (visual + stencil passes).
 *
 * <p>Combined-mode relative sizing (move &lt; scale cubes &lt; rotate cage) follows BBS CML 2.2
 * Style&nbsp;1 so translate tips and scale cubes do not stack on the same tip.</p>
 */
public final class GizmoHandleLayout
{
    private static final float RING_RADIUS = 0.22F;
    private static final float SOLO_ROTATE_RING = 0.30F;

    /** 2.2 {@code COMBINED_MOVE_SCALE} — shrinks shafts/planes vs the rotate cage. */
    private static final float COMBINED_MOVE_SCALE = 0.85F;
    /** 2.2 {@code COMBINED_ROTATE_SCALE} — enlarges colored orbits in combined. */
    private static final float COMBINED_ROTATE_SCALE = 1.55F;
    /** 2.2 Style&nbsp;1 shaft length as a fraction of the rotate-cage radius. */
    private static final float COMBINED_AXIS_LENGTH_FACTOR = 0.50F;

    private static final float AXIS_OFFSET_BASE = 0.0075F;
    private static final float SCALE_CUBE_HALF_BASE = 0.016F;
    private static final float SCREEN_CUBE_HALF = 0.03F;

    private static final float MOVE_TIP_LENGTH = 0.35F;
    private static final float MOVE_TIP_LENGTH_WITH_SCALE = 0.18F;
    private static final float MOVE_TIP_RADIUS_FACTOR = 2.4F;
    private static final float TIP_CUBE_GAP_FACTOR = 1.35F;
    private static final int MOVE_TIP_SEGMENTS = 10;

    /** 2.2 trackball radius factor vs cage/ring ({@code modeFactor * 0.5} with scale setting 1). */
    public static final float TRACKBALL_RADIUS_FACTOR = 1.85F * 0.5F;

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

    public static float trackballRadius(Layout layout)
    {
        float base = Gizmo.INSTANCE.getMode() == GizmoDrawMode.TOP
            ? RING_RADIUS * layout.scale
            : layout.ringRadius;

        return base * TRACKBALL_RADIUS_FACTOR;
    }

    public static void collectRings(Layout layout, RingSink sink)
    {
        Gizmo.Handle active = layout.active;

        if (layout.showRings)
        {
            float radius = layout.ringRadius;
            float ringThickness = 0.010F * layout.scale * layout.thickness;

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
        boolean combined = layout.combined;
        float axisSize = layout.axisSize;
        float axisOffset = layout.axisOffset;
        float scale = layout.scale;
        float thickness = layout.thickness;
        float planeSize = layout.planeSize;
        float cubeHalf = layout.cubeHalf;

        Gizmo.Handle barX = showMove ? Gizmo.Handle.MOVE_X : Gizmo.Handle.SCALE_X;
        Gizmo.Handle barY = showMove ? Gizmo.Handle.MOVE_Y : Gizmo.Handle.SCALE_Y;
        Gizmo.Handle barZ = showMove ? Gizmo.Handle.MOVE_Z : Gizmo.Handle.SCALE_Z;
        Gizmo.Handle planeXZ = showMove ? Gizmo.Handle.MOVE_XZ : Gizmo.Handle.SCALE_XZ;
        Gizmo.Handle planeXY = showMove ? Gizmo.Handle.MOVE_XY : Gizmo.Handle.SCALE_XY;
        Gizmo.Handle planeZY = showMove ? Gizmo.Handle.MOVE_ZY : Gizmo.Handle.SCALE_ZY;

        float tipLength = Math.abs(axisSize) * (combined ? MOVE_TIP_LENGTH_WITH_SCALE : MOVE_TIP_LENGTH);
        float tipRadius = axisOffset * MOVE_TIP_RADIUS_FACTOR;
        float tipCubeGap = cubeHalf * TIP_CUBE_GAP_FACTOR;
        float cubeCenter = combined
            ? Math.abs(axisSize) + tipLength + tipCubeGap + cubeHalf
            : Math.abs(axisSize);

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
            if (active == null || active == Gizmo.Handle.SCALE_X)
            {
                sink.box(Gizmo.Handle.SCALE_X, cubeCenter - cubeHalf, -cubeHalf, -cubeHalf, cubeCenter + cubeHalf, cubeHalf, cubeHalf, Colors.RED);
            }

            if (active == null || active == Gizmo.Handle.SCALE_Y)
            {
                sink.box(Gizmo.Handle.SCALE_Y, -cubeHalf, cubeCenter - cubeHalf, -cubeHalf, cubeHalf, cubeCenter + cubeHalf, cubeHalf, Colors.GREEN);
            }

            if (active == null || active == Gizmo.Handle.SCALE_Z)
            {
                sink.box(Gizmo.Handle.SCALE_Z, -cubeHalf, -cubeHalf, cubeCenter - cubeHalf, cubeHalf, cubeHalf, cubeCenter + cubeHalf, Colors.BLUE);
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
        public final boolean combined;

        public final float scale;
        public final float thickness;
        public final float planeSize;

        public final float ringRadius;
        public final float axisSize;
        public final float axisOffset;
        public final float cubeHalf;

        private Layout(Gizmo.Handle active, Gizmo.HandleMask mask, float innerScale)
        {
            this.active = active;
            this.mask = mask;

            this.showRings = Gizmo.Element.ROTATE.isVisible() && mask.allows(Gizmo.Op.ROTATE) && (active == null || active.op == Gizmo.Op.ROTATE);
            this.showViewRing = Gizmo.Element.VIEW_ROTATE.isVisible() && mask.allows(Gizmo.Op.VIEW) && (active == null || active.op == Gizmo.Op.VIEW);

            this.showMove = Gizmo.Element.TRANSLATE.isVisible() && mask.allows(Gizmo.Op.MOVE) && (active == null || active.op == Gizmo.Op.MOVE || active.op == Gizmo.Op.SCREEN);
            this.showScale = Gizmo.Element.SCALE.isVisible() && mask.allows(Gizmo.Op.SCALE) && (active == null || active.op == Gizmo.Op.SCALE || active.op == Gizmo.Op.SCALE_ALL);
            this.showRotate = this.showRings || this.showViewRing;
            this.combined = this.showMove && this.showScale;

            this.scale = BBSSettings.axesScale.get();
            this.thickness = BBSSettings.axesThickness.get();
            this.planeSize = BBSSettings.gizmoPlaneSize.get();

            boolean rotateOnly = this.showRotate && !this.showMove && !this.showScale;
            float cage = RING_RADIUS * this.scale * COMBINED_ROTATE_SCALE;

            this.ringRadius = rotateOnly ? SOLO_ROTATE_RING * this.scale : cage;
            this.axisSize = cage * COMBINED_AXIS_LENGTH_FACTOR * innerScale;
            this.axisOffset = AXIS_OFFSET_BASE * this.scale * COMBINED_MOVE_SCALE * this.thickness;
            this.cubeHalf = SCALE_CUBE_HALF_BASE * this.scale;
        }

        public boolean showsBoxes()
        {
            return this.showMove || this.showScale;
        }
    }
}
