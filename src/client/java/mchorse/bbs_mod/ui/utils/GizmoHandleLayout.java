package mchorse.bbs_mod.ui.utils;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.utils.Axis;
import mchorse.bbs_mod.utils.colors.Colors;

/**
 * Handle and rotation-ring geometry for the 3D transform gizmo (visual + stencil passes).
 *
 * <p>Combined-mode relative sizing and tip styles follow BBS CML 2.2
 * ({@code gizmo_style} 0/1/2).</p>
 */
public final class GizmoHandleLayout
{
    private static final float RING_RADIUS = 0.22F;
    private static final float SOLO_ROTATE_RING = 0.30F;

    /**
     * Shared tube thickness for XYZ rotation rings and the gray view ring
     * ({@link GizmoRings} billboard VBO). Was 0.010 for colored rings vs 0.02 for view.
     */
    public static final float RING_THICKNESS_FACTOR = 0.02F;

    private static final float COMBINED_MOVE_SCALE = 0.85F;
    private static final float COMBINED_ROTATE_SCALE = 1.55F;
    /** Solo Translate / Scale shaft length (slightly above 2.2 Style&nbsp;1 0.50). */
    private static final float SOLO_AXIS_LENGTH_FACTOR = 0.56F;
    /*
     * Combined shaft length as a fraction of the rotate-cage radius.
     */
    private static final float STYLE1_AXIS_LENGTH_FACTOR = 0.94F;
    private static final float STYLE2_AXIS_LENGTH_FACTOR = 0.98F;
    private static final float STYLE3_AXIS_LENGTH_FACTOR = 1.04F;

    private static final float AXIS_OFFSET_BASE = 0.0075F;
    private static final float SCALE_CUBE_HALF_BASE = 0.016F;
    private static final float SCREEN_CUBE_HALF = 0.03F;

    private static final float MOVE_TIP_LENGTH = 0.35F;
    private static final float MOVE_TIP_LENGTH_WITH_SCALE = 0.18F;
    private static final float MOVE_TIP_RADIUS_FACTOR = 2.4F;
    private static final float TIP_CUBE_GAP_FACTOR = 1.35F;
    private static final int MOVE_TIP_SEGMENTS = 10;

    /** TOP / trackball-only mode radius factor (2.2 {@code modeFactor * 0.5}). */
    public static final float TRACKBALL_RADIUS_FACTOR = 1.85F * 0.5F;
    /** Smaller frosted ball in rotate/combined so rings and tips stay readable. */
    public static final float NESTED_TRACKBALL_RADIUS_FACTOR = 1.85F * 0.34F;

    private GizmoHandleLayout()
    {}

    public static Layout layout(Gizmo.Handle active, Gizmo.HandleMask mask, float innerScale, float sx, float sy, float sz, boolean stencil)
    {
        return new Layout(active, mask, innerScale, sx, sy, sz, stencil);
    }

    public static Layout layout(Gizmo.Handle active, Gizmo.HandleMask mask, float innerScale)
    {
        return layout(active, mask, innerScale, 1F, 1F, 1F, false);
    }

    public static float idleCentreHalf(Layout layout)
    {
        return layout.showsBoxes() || layout.showRotate
            ? layout.axisOffset
            : SCREEN_CUBE_HALF * layout.scale * layout.thickness;
    }

    public static float trackballRadius(Layout layout)
    {
        boolean top = Gizmo.INSTANCE.getMode() == GizmoDrawMode.TOP;
        float base = top ? RING_RADIUS * layout.scale : layout.ringRadius;
        float factor = top ? TRACKBALL_RADIUS_FACTOR : NESTED_TRACKBALL_RADIUS_FACTOR;
        int trackballScale = BBSSettings.gizmoTrackballScale == null ? 1 : BBSSettings.gizmoTrackballScale.get();

        return base * factor * trackballScale;
    }

    public static void collectRings(Layout layout, RingSink sink)
    {
        Gizmo.Handle active = layout.active;

        if (layout.showRings)
        {
            float radius = layout.ringRadius;
            float ringThickness = RING_THICKNESS_FACTOR * layout.scale * layout.thickness;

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
        float sx = layout.sx;
        float sy = layout.sy;
        float sz = layout.sz;
        int style = layout.style;
        boolean style3 = combined && style == 2;

        Gizmo.Handle barX = showMove ? Gizmo.Handle.MOVE_X : Gizmo.Handle.SCALE_X;
        Gizmo.Handle barY = showMove ? Gizmo.Handle.MOVE_Y : Gizmo.Handle.SCALE_Y;
        Gizmo.Handle barZ = showMove ? Gizmo.Handle.MOVE_Z : Gizmo.Handle.SCALE_Z;
        Gizmo.Handle planeXZ = showMove ? Gizmo.Handle.MOVE_XZ : Gizmo.Handle.SCALE_XZ;
        Gizmo.Handle planeXY = showMove ? Gizmo.Handle.MOVE_XY : Gizmo.Handle.SCALE_XY;
        Gizmo.Handle planeZY = showMove ? Gizmo.Handle.MOVE_ZY : Gizmo.Handle.SCALE_ZY;

        float tipLength = Math.abs(axisSize) * (combined ? MOVE_TIP_LENGTH_WITH_SCALE : MOVE_TIP_LENGTH);
        float tipRadius = axisOffset * MOVE_TIP_RADIUS_FACTOR;
        float tipCubeGap = cubeHalf * TIP_CUBE_GAP_FACTOR;

        float endX = axisSize * sx;
        float endY = axisSize * sy;
        float endZ = axisSize * sz;

        if (active == null || active == barX)
        {
            sink.box(barX, Math.min(0, endX), -axisOffset, -axisOffset, Math.max(0, endX), axisOffset, axisOffset, Colors.RED);

            if (showMove && !style3)
            {
                float apex = endX + tipLength * sx;

                sink.cone(barX, apex, 0F, 0F, endX, 0F, 0F, tipRadius, MOVE_TIP_SEGMENTS, Colors.RED);
            }
        }

        if (active == null || active == barY)
        {
            sink.box(barY, -axisOffset, Math.min(0, endY), -axisOffset, axisOffset, Math.max(0, endY), axisOffset, Colors.GREEN);

            if (showMove && !style3)
            {
                float apex = endY + tipLength * sy;

                sink.cone(barY, 0F, apex, 0F, 0F, endY, 0F, tipRadius, MOVE_TIP_SEGMENTS, Colors.GREEN);
            }
        }

        if (active == null || active == barZ)
        {
            sink.box(barZ, -axisOffset, -axisOffset, Math.min(0, endZ), axisOffset, axisOffset, Math.max(0, endZ), Colors.BLUE);

            if (showMove && !style3)
            {
                float apex = endZ + tipLength * sz;

                sink.cone(barZ, 0F, 0F, apex, 0F, 0F, endZ, tipRadius, MOVE_TIP_SEGMENTS, Colors.BLUE);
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

        float planeStart = Math.abs(axisSize) * 0.2F;
        float planeEnd = planeStart + Math.abs(axisSize) * 0.2F * planeSize;
        float planeThickness = axisOffset * 0.5F;
        float psx = planeStart * sx;
        float psy = planeStart * sy;
        float psz = planeStart * sz;
        float pex = planeEnd * sx;
        float pey = planeEnd * sy;
        float pez = planeEnd * sz;

        if (active == null || active == planeXZ)
        {
            sink.box(planeXZ, Math.min(psx, pex), -planeThickness, Math.min(psz, pez), Math.max(psx, pex), planeThickness, Math.max(psz, pez), Colors.PLANE_XZ);
        }

        if (active == null || active == planeXY)
        {
            sink.box(planeXY, Math.min(psx, pex), Math.min(psy, pey), -planeThickness, Math.max(psx, pex), Math.max(psy, pey), planeThickness, Colors.PLANE_XY);
        }

        if (active == null || active == planeZY)
        {
            sink.box(planeZY, -planeThickness, Math.min(psy, pey), Math.min(psz, pez), planeThickness, Math.max(psy, pey), Math.max(psz, pez), Colors.PLANE_ZY);
        }

        if (showScale)
        {
            float cubeX = cubeCenter(combined, style, Math.abs(endX), tipLength, tipCubeGap, cubeHalf, layout.ringRadius) * sx;
            float cubeY = cubeCenter(combined, style, Math.abs(endY), tipLength, tipCubeGap, cubeHalf, layout.ringRadius) * sy;
            float cubeZ = cubeCenter(combined, style, Math.abs(endZ), tipLength, tipCubeGap, cubeHalf, layout.ringRadius) * sz;

            if (active == null || active == Gizmo.Handle.SCALE_X)
            {
                sink.box(Gizmo.Handle.SCALE_X, cubeX - cubeHalf, -cubeHalf, -cubeHalf, cubeX + cubeHalf, cubeHalf, cubeHalf, Colors.RED);
            }

            if (active == null || active == Gizmo.Handle.SCALE_Y)
            {
                sink.box(Gizmo.Handle.SCALE_Y, -cubeHalf, cubeY - cubeHalf, -cubeHalf, cubeHalf, cubeY + cubeHalf, cubeHalf, Colors.GREEN);
            }

            if (active == null || active == Gizmo.Handle.SCALE_Z)
            {
                sink.box(Gizmo.Handle.SCALE_Z, -cubeHalf, -cubeHalf, cubeZ - cubeHalf, cubeHalf, cubeHalf, cubeZ + cubeHalf, Colors.BLUE);
            }
        }
    }

    private static float cubeCenter(boolean combined, int style, float absEnd, float tipLength, float tipCubeGap, float cubeHalf, float ringRadius)
    {
        if (!combined)
        {
            return absEnd;
        }

        if (style == 2)
        {
            /* Style 3: cube on the shaft tip (no cone). */
            return absEnd + cubeHalf;
        }

        float coneApex = absEnd + tipLength;

        if (style == 1 && ringRadius > 0F)
        {
            /* Style 2: cube just outside the view ring (same radius as XYZ rings). */
            return ringRadius * GizmoRings.VIEW_RING_SCALE + tipCubeGap + cubeHalf;
        }

        /* Style 1 (2.2): shaft → short cone → gap → scale cube (cube outermost). */
        return coneApex + tipCubeGap + cubeHalf;
    }

    public interface HandleSink
    {
        void box(Gizmo.Handle handle, float x1, float y1, float z1, float x2, float y2, float z2, int color);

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
        public final float sx;
        public final float sy;
        public final float sz;
        public final int style;

        private Layout(Gizmo.Handle active, Gizmo.HandleMask mask, float innerScale, float sx, float sy, float sz, boolean stencil)
        {
            this.active = active;
            this.mask = mask;
            this.sx = sx;
            this.sy = sy;
            this.sz = sz;

            this.showRings = Gizmo.Element.ROTATE.isVisible() && mask.allows(Gizmo.Op.ROTATE) && (active == null || active.op == Gizmo.Op.ROTATE);
            this.showViewRing = Gizmo.Element.VIEW_ROTATE.isVisible() && mask.allows(Gizmo.Op.VIEW) && (active == null || active.op == Gizmo.Op.VIEW);

            this.showMove = Gizmo.Element.TRANSLATE.isVisible() && mask.allows(Gizmo.Op.MOVE) && (active == null || active.op == Gizmo.Op.MOVE || active.op == Gizmo.Op.SCREEN);
            this.showScale = Gizmo.Element.SCALE.isVisible() && mask.allows(Gizmo.Op.SCALE) && (active == null || active.op == Gizmo.Op.SCALE || active.op == Gizmo.Op.SCALE_ALL);
            this.showRotate = this.showRings || this.showViewRing;
            /* Shafts sized to the rotate cage whenever rings share the gizmo — not only
             * move+scale. Replay/player masks omit SCALE; without this they fell back to
             * SOLO_AXIS_LENGTH_FACTOR (~0.56) and looked tiny next to pose limbs. */
            this.combined = this.showMove && (this.showScale || this.showRotate);

            this.scale = BBSSettings.axesScale.get();
            float visualThickness = BBSSettings.axesThickness.get();
            float hitbox = stencil && BBSSettings.gizmoHitbox != null ? BBSSettings.gizmoHitbox.get() : 1F;

            this.thickness = visualThickness * hitbox;
            this.planeSize = BBSSettings.gizmoPlaneSize.get();
            this.style = BBSSettings.gizmoStyle == null ? 0 : BBSSettings.gizmoStyle.get();

            boolean rotateOnly = this.showRotate && !this.showMove && !this.showScale;
            float cage = RING_RADIUS * this.scale * COMBINED_ROTATE_SCALE;
            float lengthFactor = SOLO_AXIS_LENGTH_FACTOR;

            if (this.combined)
            {
                lengthFactor = STYLE1_AXIS_LENGTH_FACTOR;

                if (this.style == 1)
                {
                    lengthFactor = STYLE2_AXIS_LENGTH_FACTOR;
                }
                else if (this.style == 2)
                {
                    lengthFactor = STYLE3_AXIS_LENGTH_FACTOR;
                }
            }

            this.ringRadius = rotateOnly ? SOLO_ROTATE_RING * this.scale : cage;

            if (this.combined && this.style == 2)
            {
                float tip = cage * STYLE3_AXIS_LENGTH_FACTOR;
                float half = SCALE_CUBE_HALF_BASE * this.scale;

                this.axisSize = Math.max(tip - 2F * half, tip * 0.5F) * innerScale;
            }
            else
            {
                this.axisSize = cage * lengthFactor * innerScale;
            }

            this.axisOffset = AXIS_OFFSET_BASE * this.scale * COMBINED_MOVE_SCALE * this.thickness;
            this.cubeHalf = SCALE_CUBE_HALF_BASE * this.scale;
        }

        public boolean showsBoxes()
        {
            return this.showMove || this.showScale;
        }
    }
}
