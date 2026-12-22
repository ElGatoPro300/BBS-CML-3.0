package mchorse.bbs_mod.film.world;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Finds the blocks a set of cameras can see. A block is kept when one of its faces looks at the camera, nothing but
 * air or a see-through block lies next to that face, the face is inside the field of view and distance, and a line
 * from the camera to the face is not stopped by an opaque block. Blocks with no exposed face (the inside of a
 * wall) or hidden behind another block never make it. The line is tested at the face center and, if that is
 * hidden, at four points near its corners, so a face that is partly visible counts.
 */
public final class VisibilityScanner
{
    /* Margin, in blocks, around the field of view: a block whose center is just outside can still show a corner. */
    private static final double MARGIN = 1.0;
    private static final double CORNER = 0.35;
    private static final int[][] DIRECTIONS = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};

    private final BlockSnapshot snapshot;
    private final double maxDistance;
    private final double aspect;
    private final Map<Long, int[]> surfaces = new HashMap<>();

    private long consideredColumns;
    private long missingColumns;

    public VisibilityScanner(BlockSnapshot snapshot, double maxDistance, double aspect)
    {
        this.snapshot = snapshot;
        this.maxDistance = maxDistance;
        this.aspect = aspect > 0 ? aspect : 16D / 9D;
    }

    /** Columns of sections in front of a camera that were never captured (unloaded chunks), and how many were looked at. */
    public long getMissingColumns()
    {
        return this.missingColumns;
    }

    public long getConsideredColumns()
    {
        return this.consideredColumns;
    }

    public void scan(List<CameraSample> samples, PackedBlockSet result)
    {
        for (CameraSample sample : samples)
        {
            this.scan(sample, result);
        }
    }

    public void scan(CameraSample sample, PackedBlockSet result)
    {
        double tanV = Math.tan(Math.toRadians(sample.fov()) / 2D);
        double tanH = tanV * this.aspect;

        /* A rolled camera sees a rotated rectangle: use the circle around it, which does not depend on the sign */
        if (Math.abs(sample.roll()) > 0.5F)
        {
            tanH = tanV = Math.sqrt(tanH * tanH + tanV * tanV);
        }

        double yaw = Math.toRadians(sample.yaw());
        double pitch = Math.toRadians(sample.pitch());

        /* The rotation of Camera#getLookDirection: forward = (cos p sin y, -sin p, -cos p cos y) */
        double[] forward = {Math.cos(pitch) * Math.sin(yaw), -Math.sin(pitch), -Math.cos(pitch) * Math.cos(yaw)};
        double[] right = {Math.cos(yaw), 0, Math.sin(yaw)};
        double[] up = cross(right, forward);
        double[] camera = {sample.x(), sample.y(), sample.z()};
        int range = (int) Math.ceil(this.maxDistance / 16D) + 1;
        int cx = (int) Math.floor(sample.x()) >> 4;
        int cy = (int) Math.floor(sample.y()) >> 4;
        int cz = (int) Math.floor(sample.z()) >> 4;

        for (int sz = cz - range; sz <= cz + range; sz++)
        {
            for (int sx = cx - range; sx <= cx + range; sx++)
            {
                if (!this.columnInView(sx, sz, camera, forward, tanH))
                {
                    continue;
                }

                boolean present = false;

                for (int sy = cy - range; sy <= cy + range; sy++)
                {
                    if (this.snapshot.hasSection(sx, sy, sz))
                    {
                        present = true;
                        this.scanSection(sx, sy, sz, camera, forward, right, up, tanH, tanV, result);
                    }
                }

                this.consideredColumns += 1;
                this.missingColumns += present ? 0 : 1;
            }
        }
    }

    /** Rough horizontal test of a column of sections: inside the range and not clearly behind the camera. */
    private boolean columnInView(int sx, int sz, double[] camera, double[] forward, double tanH)
    {
        double dx = sx * 16 + 8 - camera[0];
        double dz = sz * 16 + 8 - camera[2];
        double distance = Math.sqrt(dx * dx + dz * dz);

        if (distance > this.maxDistance + 12)
        {
            return false;
        }

        double flat = Math.sqrt(forward[0] * forward[0] + forward[2] * forward[2]);

        /* Looking almost straight up or down the horizontal direction means nothing: keep every column */
        if (flat < 0.35 || distance < 24)
        {
            return true;
        }

        double cos = (dx * forward[0] + dz * forward[2]) / (distance * flat);
        double limit = Math.cos(Math.min(Math.PI, Math.atan(tanH) + Math.asin(Math.min(1D, 17D / distance)) + 0.35));

        return cos >= limit;
    }

    private void scanSection(int sx, int sy, int sz, double[] camera, double[] forward, double[] right, double[] up,
        double tanH, double tanV, PackedBlockSet result)
    {
        double dx = sx * 16 + 8 - camera[0];
        double dy = sy * 16 + 8 - camera[1];
        double dz = sz * 16 + 8 - camera[2];

        if (Math.sqrt(dx * dx + dy * dy + dz * dz) > this.maxDistance + 14)
        {
            return;
        }

        int[] surface = this.surfaceOf(sx, sy, sz);

        for (int packed : surface)
        {
            int x = sx * 16 + (packed & 15);
            int z = sz * 16 + ((packed >> 4) & 15);
            int y = sy * 16 + (packed >> 8);
            double vx = x + 0.5 - camera[0];
            double vy = y + 0.5 - camera[1];
            double vz = z + 0.5 - camera[2];
            double depth = vx * forward[0] + vy * forward[1] + vz * forward[2];
            double distance = Math.sqrt(vx * vx + vy * vy + vz * vz);

            if (distance > this.maxDistance || depth < -MARGIN
                || Math.abs(vx * right[0] + vy * right[1] + vz * right[2]) > Math.max(depth, 0) * tanH + MARGIN
                || Math.abs(vx * up[0] + vy * up[1] + vz * up[2]) > Math.max(depth, 0) * tanV + MARGIN)
            {
                continue;
            }

            if (this.isVisible(x, y, z, camera))
            {
                result.add(PackedBlockSet.pack(x, y, z), (float) distance);
            }
        }
    }

    /** Whether some exposed face of the block that looks at the camera can be reached by a line from it. */
    private boolean isVisible(int x, int y, int z, double[] camera)
    {
        for (int[] d : DIRECTIONS)
        {
            boolean facing = d[0] > 0 ? camera[0] > x + 1 : d[0] < 0 ? camera[0] < x
                : d[1] > 0 ? camera[1] > y + 1 : d[1] < 0 ? camera[1] < y
                : d[2] > 0 ? camera[2] > z + 1 : camera[2] < z;

            if (!facing || !this.seeThrough(x + d[0], y + d[1], z + d[2]))
            {
                continue;
            }

            /* The point just inside the block, behind the face center; the other two axes are the tangents */
            double px = x + 0.5 + d[0] * 0.49;
            double py = y + 0.5 + d[1] * 0.49;
            double pz = z + 0.5 + d[2] * 0.49;

            if (this.reaches(camera, px, py, pz, x, y, z))
            {
                return true;
            }

            for (int i = 0; i < 4; i++)
            {
                double a = (i & 1) == 0 ? CORNER : -CORNER;
                double b = (i & 2) == 0 ? CORNER : -CORNER;
                double tx = px + (d[0] == 0 ? a : 0);
                double ty = py + (d[1] == 0 ? (d[0] == 0 ? b : a) : 0);
                double tz = pz + (d[2] == 0 ? b : 0);

                if (this.reaches(camera, tx, ty, tz, x, y, z))
                {
                    return true;
                }
            }
        }

        return false;
    }

    /** Amanatides-Woo walk from the camera to a point inside the target cell; false when an opaque block is in between. */
    private boolean reaches(double[] origin, double tx, double ty, double tz, int targetX, int targetY, int targetZ)
    {
        double dx = tx - origin[0];
        double dy = ty - origin[1];
        double dz = tz - origin[2];
        double length = Math.sqrt(dx * dx + dy * dy + dz * dz);

        if (length < 1e-9)
        {
            return true;
        }

        dx /= length;
        dy /= length;
        dz /= length;

        int x = (int) Math.floor(origin[0]);
        int y = (int) Math.floor(origin[1]);
        int z = (int) Math.floor(origin[2]);
        int stepX = dx > 0 ? 1 : -1;
        int stepY = dy > 0 ? 1 : -1;
        int stepZ = dz > 0 ? 1 : -1;
        double nextX = dx == 0 ? Double.MAX_VALUE : ((dx > 0 ? x + 1 - origin[0] : origin[0] - x) / Math.abs(dx));
        double nextY = dy == 0 ? Double.MAX_VALUE : ((dy > 0 ? y + 1 - origin[1] : origin[1] - y) / Math.abs(dy));
        double nextZ = dz == 0 ? Double.MAX_VALUE : ((dz > 0 ? z + 1 - origin[2] : origin[2] - z) / Math.abs(dz));
        double deltaX = dx == 0 ? Double.MAX_VALUE : 1 / Math.abs(dx);
        double deltaY = dy == 0 ? Double.MAX_VALUE : 1 / Math.abs(dy);
        double deltaZ = dz == 0 ? Double.MAX_VALUE : 1 / Math.abs(dz);

        for (int guard = 0; guard < 4096; guard++)
        {
            if (x == targetX && y == targetY && z == targetZ)
            {
                return true;
            }

            if (this.snapshot.isOpaque(this.snapshot.stateAt(x, y, z)))
            {
                return false;
            }

            double travelled;

            if (nextX <= nextY && nextX <= nextZ)
            {
                travelled = nextX;
                nextX += deltaX;
                x += stepX;
            }
            else if (nextY <= nextZ)
            {
                travelled = nextY;
                nextY += deltaY;
                y += stepY;
            }
            else
            {
                travelled = nextZ;
                nextZ += deltaZ;
                z += stepZ;
            }

            if (travelled > length + 1)
            {
                return false;
            }
        }

        return false;
    }

    /** Blocks of a section with at least one face on a see-through neighbour, as x | z << 4 | y << 8; cached. */
    private int[] surfaceOf(int sx, int sy, int sz)
    {
        long key = PackedBlockSet.pack(sx, sy, sz);
        int[] found = this.surfaces.get(key);

        if (found != null)
        {
            return found;
        }

        int[] buffer = new int[4096];
        int count = 0;

        for (int i = 0; i < 4096; i++)
        {
            int x = sx * 16 + (i & 15);
            int z = sz * 16 + ((i >> 4) & 15);
            int y = sy * 16 + (i >> 8);

            if (this.snapshot.stateAt(x, y, z) > BlockSnapshot.AIR && this.isExposed(x, y, z))
            {
                buffer[count++] = i;
            }
        }

        int[] surface = Arrays.copyOf(buffer, count);

        this.surfaces.put(key, surface);

        return surface;
    }

    /**
     * Adds the exposed blocks in a box around a point: the floor and the walls next to an actor, kept even if no
     * camera ever looks at them.
     */
    public void addAround(double px, double py, double pz, int radius, PackedBlockSet result)
    {
        int cx = (int) Math.floor(px);
        int cy = (int) Math.floor(py);
        int cz = (int) Math.floor(pz);

        for (int y = cy - radius; y <= cy + radius + 1; y++)
        {
            for (int z = cz - radius; z <= cz + radius; z++)
            {
                for (int x = cx - radius; x <= cx + radius; x++)
                {
                    if (this.snapshot.stateAt(x, y, z) > BlockSnapshot.AIR && this.isExposed(x, y, z))
                    {
                        result.add(PackedBlockSet.pack(x, y, z), 0F);
                    }
                }
            }
        }
    }

    private boolean isExposed(int x, int y, int z)
    {
        for (int[] d : DIRECTIONS)
        {
            if (this.seeThrough(x + d[0], y + d[1], z + d[2]))
            {
                return true;
            }
        }

        return false;
    }

    private boolean seeThrough(int x, int y, int z)
    {
        int state = this.snapshot.stateAt(x, y, z);

        return state != BlockSnapshot.UNLOADED && !this.snapshot.isOpaque(state);
    }

    private static double[] cross(double[] a, double[] b)
    {
        return new double[] {a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
    }
}
