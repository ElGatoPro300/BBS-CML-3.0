package mchorse.bbs_mod.models.scene;

import java.util.ArrayList;
import java.util.List;

/** Ear clipping of a planar polygon, returning corner IDs while preserving its winding. */
public final class PolygonTriangles
{
    private PolygonTriangles()
    {}

    public static List<Integer> triangulate(double[] positions, int[] points, int start, int end)
    {
        List<Integer> corners = new ArrayList<>();
        List<Integer> triangles = new ArrayList<>();
        double[] normal = new double[3];

        for (int corner = start; corner <= end; corner++)
        {
            corners.add(corner);
            int a = points[corner] * 3;
            int b = points[corner == end ? start : corner + 1] * 3;
            normal[0] += (positions[a + 1] - positions[b + 1]) * (positions[a + 2] + positions[b + 2]);
            normal[1] += (positions[a + 2] - positions[b + 2]) * (positions[a] + positions[b]);
            normal[2] += (positions[a] - positions[b]) * (positions[a + 1] + positions[b + 1]);
        }

        int dropped = Math.abs(normal[0]) > Math.abs(normal[1]) ? 0 : 1;
        if (Math.abs(normal[2]) > Math.abs(normal[dropped])) dropped = 2;
        int x = (dropped + 1) % 3;
        int y = (dropped + 2) % 3;
        double orientation = Math.signum(normal[dropped]);

        while (corners.size() > 3)
        {
            boolean found = false;

            for (int index = 0; index < corners.size(); index++)
            {
                int a = corners.get((index + corners.size() - 1) % corners.size());
                int b = corners.get(index);
                int c = corners.get((index + 1) % corners.size());
                if (cross(positions, points, a, b, c, x, y) * orientation <= 0D) continue;
                boolean occupied = false;

                for (int other : corners)
                {
                    if (other == a || other == b || other == c) continue;
                    if (cross(positions, points, a, b, other, x, y) * orientation >= 0D
                        && cross(positions, points, b, c, other, x, y) * orientation >= 0D
                        && cross(positions, points, c, a, other, x, y) * orientation >= 0D)
                    {
                        occupied = true;
                        break;
                    }
                }

                if (occupied) continue;
                triangles.add(a);
                triangles.add(b);
                triangles.add(c);
                corners.remove(index);
                found = true;
                break;
            }

            if (!found)
            {
                /* Remove collinear corners; degenerate faces contribute no surface. */
                boolean removed = false;
                for (int index = 0; index < corners.size(); index++)
                {
                    int a = corners.get((index + corners.size() - 1) % corners.size());
                    int b = corners.get(index);
                    int c = corners.get((index + 1) % corners.size());
                    if (cross(positions, points, a, b, c, x, y) == 0D)
                    {
                        corners.remove(index);
                        removed = true;
                        break;
                    }
                }
                if (!removed) throw new IllegalArgumentException("Non-simple model polygon");
            }
        }

        if (corners.size() == 3) triangles.addAll(corners);

        return triangles;
    }

    private static double cross(double[] positions, int[] points, int a, int b, int c, int x, int y)
    {
        int first = points[a] * 3;
        int second = points[b] * 3;
        int third = points[c] * 3;

        return (positions[second + x] - positions[first + x]) * (positions[third + y] - positions[first + y])
            - (positions[second + y] - positions[first + y]) * (positions[third + x] - positions[first + x]);
    }
}
