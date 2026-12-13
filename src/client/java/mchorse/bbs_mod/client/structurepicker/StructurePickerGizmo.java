package mchorse.bbs_mod.client.structurepicker;

import mchorse.bbs_mod.items.StructurePickerRegion;

import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

/**
 * The handles of the box that is selected on its own: a small cube on each of its 8 corners, where a click makes that corner the pivot,
 * and three knobs on the opposite corner, one per axis, that scale the box away from the pivot when they are dragged.
 */
public class StructurePickerGizmo
{
    public static final double AXIS_LENGTH = 2.15D;
    public static final double KNOB_HALF = 0.2D;
    public static final double CORNER_HALF = 0.14D;

    private int pivot;
    private int lastIndex = -1;
    private int dragAxis = -1;
    private double dragStartEdge;
    private Vec3d dragStartKnob;

    public int getPivot()
    {
        return this.pivot;
    }

    public boolean isDragging()
    {
        return this.dragAxis >= 0;
    }

    public int getDragAxis()
    {
        return this.dragAxis;
    }

    /** The pivot goes back to the first corner when another region is the one that has the handles. */
    public void follow(int index)
    {
        if (index != this.lastIndex)
        {
            this.lastIndex = index;
            this.pivot = 0;
            this.dragAxis = -1;
        }
    }

    private static double edge(StructurePickerRegion region, int axis, boolean max)
    {
        BlockPos pos = max ? region.getMax() : region.getMin();
        int value = axis == 0 ? pos.getX() : axis == 1 ? pos.getY() : pos.getZ();

        return max ? value + 1D : value;
    }

    /** One of the 8 corners of the box, by bits: x is bit 0, y bit 1 and z bit 2, set for the far side. */
    public static Vec3d corner(StructurePickerRegion region, int bits)
    {
        return new Vec3d(edge(region, 0, (bits & 1) != 0), edge(region, 1, (bits & 2) != 0), edge(region, 2, (bits & 4) != 0));
    }

    public Vec3d getFreeCorner(StructurePickerRegion region)
    {
        return corner(region, this.pivot ^ 7);
    }

    /** 1 when the free corner is on the far side of the pivot along the axis, -1 when it is on the near side. */
    public int direction(int axis)
    {
        return (this.pivot >> axis & 1) == 0 ? 1 : -1;
    }

    public Vec3d getKnobCenter(StructurePickerRegion region, int axis)
    {
        Vec3d free = this.getFreeCorner(region);

        return free.add(axisVector(axis).multiply(this.direction(axis) * AXIS_LENGTH));
    }

    public static Vec3d axisVector(int axis)
    {
        return new Vec3d(axis == 0 ? 1D : 0D, axis == 1 ? 1D : 0D, axis == 2 ? 1D : 0D);
    }

    private static boolean hits(Vec3d origin, Vec3d direction, Vec3d center, double half)
    {
        return StructurePickerRay.intersectBox(origin, direction, center.x - half, center.y - half, center.z - half, center.x + half, center.y + half, center.z + half) >= 0D;
    }

    /** Whether the crosshair is on a corner cube or a knob, so a click there is for the gizmo and not for selecting. */
    public boolean isOver(Vec3d origin, Vec3d direction, StructurePickerRegion region)
    {
        return this.pickCorner(origin, direction, region) >= 0 || this.pickKnob(origin, direction, region) >= 0;
    }

    private int pickCorner(Vec3d origin, Vec3d direction, StructurePickerRegion region)
    {
        int best = -1;
        double bestDistance = Double.MAX_VALUE;

        for (int bits = 0; bits < 8; bits++)
        {
            Vec3d center = corner(region, bits);
            double t = StructurePickerRay.intersectBox(origin, direction, center.x - CORNER_HALF, center.y - CORNER_HALF, center.z - CORNER_HALF,
                center.x + CORNER_HALF, center.y + CORNER_HALF, center.z + CORNER_HALF);

            if (t >= 0D && t < bestDistance)
            {
                best = bits;
                bestDistance = t;
            }
        }

        return best;
    }

    private int pickKnob(Vec3d origin, Vec3d direction, StructurePickerRegion region)
    {
        for (int axis = 0; axis < 3; axis++)
        {
            if (hits(origin, direction, this.getKnobCenter(region, axis), KNOB_HALF))
            {
                return axis;
            }
        }

        return -1;
    }

    /** A press on a corner makes it the pivot, and a press on a knob starts dragging it; returns whether the gizmo took the press. */
    public boolean press(Vec3d origin, Vec3d direction, StructurePickerRegion region)
    {
        int knob = this.pickKnob(origin, direction, region);

        if (knob >= 0)
        {
            this.dragAxis = knob;
            this.dragStartKnob = this.getKnobCenter(region, knob);
            this.dragStartEdge = knob == 0 ? this.getFreeCorner(region).x : knob == 1 ? this.getFreeCorner(region).y : this.getFreeCorner(region).z;

            return true;
        }

        int corner = this.pickCorner(origin, direction, region);

        if (corner >= 0)
        {
            this.pivot = corner;

            return true;
        }

        return false;
    }

    /** Moves the free side of the box along the axis to where the crosshair is, in whole blocks, never past the pivot. */
    public StructurePickerRegion drag(Vec3d origin, Vec3d direction, StructurePickerRegion region)
    {
        if (this.dragAxis < 0)
        {
            return region;
        }

        double s = StructurePickerRay.closestOnAxis(origin, direction, this.dragStartKnob, axisVector(this.dragAxis));

        if (Double.isNaN(s))
        {
            return region;
        }

        int newEdge = (int) Math.round(this.dragStartEdge + s);
        int axis = this.dragAxis;
        boolean pivotAtMin = this.direction(axis) > 0;
        int[] min = {region.getMin().getX(), region.getMin().getY(), region.getMin().getZ()};
        int[] max = {region.getMax().getX(), region.getMax().getY(), region.getMax().getZ()};

        if (pivotAtMin)
        {
            max[axis] = Math.max(min[axis], newEdge - 1);
        }
        else
        {
            min[axis] = Math.min(max[axis], newEdge);
        }

        return region.withCorners(new BlockPos(min[0], min[1], min[2]), new BlockPos(max[0], max[1], max[2]));
    }

    public void release()
    {
        this.dragAxis = -1;
    }
}
