package mchorse.bbs_mod.forms.renderers.outline.geometry;

/**
 * The flat sprite that a recorded mesh is, when it is one: a generated item is a thin slab (its sprite on the front and the back, and one strip of side for each run of pixels on its
 * edge), and what its outline follows is the silhouette of the sprite, which the flat pass cuts from the texels, not the staircase of the pixels that the hull of its triangles would follow.
 * This finds the rectangle of the front of the slab, as the flat forms give it ({@code quadXY}: top left, top right, bottom left, bottom right, in the units of the mesh, and {@code uvXY}: the
 * UV of the same corners), and the plane it stands on, in the middle of the thickness, as a column-major matrix that takes the rectangle (x along the right edge, y along the up edge, z along the
 * normal) to the space of the mesh. The top of the sprite is the lowest v, as in the atlas. No graphics context is needed.
 */
public record OutlineFlatQuad(float[] quadXY, float[] uvXY, float[] plane)
{
    /** The thickest a slab can be, as a fraction of its smaller side. */
    static final float THIN = 0.25F;
    /** How alike the area and the normal of the front and the back have to be. */
    private static final float ALIKE = 0.9F;
    private static final float EPSILON = 1.0E-5F;

    /**
     * @param mesh the triangles of an item, written as quads (six vertices each: the corners 0, 1, 2 and 0, 2, 3)
     * @return the sprite, or {@code null} when the mesh is not a thin slab with a rectangle on each side
     */
    public static OutlineFlatQuad of(OutlineRecordedMesh mesh)
    {
        int vertices = mesh.vertexCount();

        if (vertices == 0 || vertices % 6 != 0)
        {
            return null;
        }

        float[] p = mesh.positions();
        float[] uv = mesh.texCoords();
        int quads = vertices / 6;
        int best = -1;
        float area = 0F;

        for (int q = 0; q < quads; q++)
        {
            float a = areaOf(p, q);

            if (a > area)
            {
                area = a;
                best = q;
            }
        }

        if (best < 0 || area < EPSILON)
        {
            return null;
        }

        /* The four corners of the quad: the first triangle (0, 1, 2) and the last vertex of the second (0, 2, 3) */
        float[][] c = corners(p, best);
        float[] ex = sub(c[1], c[0]);
        float[] ey = sub(c[3], c[0]);
        float[] normal = cross(ex, ey);
        float length = length(normal);

        if (length < EPSILON)
        {
            return null;
        }

        normal = scale(normal, 1F / length);

        /* A rectangle: the fourth corner is where a parallelogram puts it, and the edges are at a right angle */
        float[] fourth = sub(add(c[1], ey), c[2]);

        if (length(fourth) > 1.0E-3F || Math.abs(dot(ex, ey)) > 1.0E-3F * length(ex) * length(ey))
        {
            return null;
        }

        /* The back: another quad as big, looking the other way */
        boolean back = false;
        float low = Float.MAX_VALUE;
        float high = -Float.MAX_VALUE;

        for (int v = 0; v < vertices; v++)
        {
            float along = p[v * 3] * normal[0] + p[v * 3 + 1] * normal[1] + p[v * 3 + 2] * normal[2];

            low = Math.min(low, along);
            high = Math.max(high, along);
        }

        for (int q = 0; q < quads && !back; q++)
        {
            if (q != best && areaOf(p, q) >= area * ALIKE)
            {
                float[][] other = corners(p, q);
                float[] n = cross(sub(other[1], other[0]), sub(other[3], other[0]));

                back = dot(n, normal) < -ALIKE * length(n);
            }
        }

        float side = Math.min(length(ex), length(ey));

        if (!back || high - low > side * THIN)
        {
            return null;
        }

        /* The corners by their UV: the top left has the lowest u and v, as the sprite is read */
        float midU = 0F;
        float midV = 0F;

        for (int i = 0; i < 4; i++)
        {
            midU += uvOf(uv, best, i, 0) / 4F;
            midV += uvOf(uv, best, i, 1) / 4F;
        }

        float[][] by = new float[4][];
        int[] at = new int[4];

        for (int i = 0; i < 4; i++)
        {
            int slot = (uvOf(uv, best, i, 0) > midU ? 1 : 0) + (uvOf(uv, best, i, 1) > midV ? 2 : 0);

            if (by[slot] != null)
            {
                return null;
            }

            by[slot] = c[i];
            at[slot] = i;
        }

        float[] right = sub(by[1], by[0]);
        float[] up = sub(by[0], by[2]);
        float width = length(right);
        float height = length(up);

        if (width < EPSILON || height < EPSILON)
        {
            return null;
        }

        right = scale(right, 1F / width);
        up = scale(up, 1F / height);

        float[] z = cross(right, up);
        float[] origin = by[2];
        float[] plane = new float[16];

        /* The plane in the middle of the thickness */
        float middle = (low + high) / 2F - dot(origin, z);

        origin = add(origin, scale(z, middle));
        System.arraycopy(right, 0, plane, 0, 3);
        System.arraycopy(up, 0, plane, 4, 3);
        System.arraycopy(z, 0, plane, 8, 3);
        System.arraycopy(origin, 0, plane, 12, 3);
        plane[15] = 1F;

        float[] quadXY = {0F, height, width, height, 0F, 0F, width, 0F};
        float[] uvXY = new float[8];

        for (int slot = 0; slot < 4; slot++)
        {
            uvXY[slot * 2] = uvOf(uv, best, at[slot], 0);
            uvXY[slot * 2 + 1] = uvOf(uv, best, at[slot], 1);
        }

        return new OutlineFlatQuad(quadXY, uvXY, plane);
    }

    /** The vertex index of a corner of a quad: 0, 1, 2 from the first triangle and 3 from the last vertex of the second. */
    private static int vertexOf(int quad, int corner)
    {
        return quad * 6 + (corner == 3 ? 5 : corner);
    }

    private static float[][] corners(float[] p, int quad)
    {
        float[][] c = new float[4][];

        for (int i = 0; i < 4; i++)
        {
            int v = vertexOf(quad, i);

            c[i] = new float[] {p[v * 3], p[v * 3 + 1], p[v * 3 + 2]};
        }

        return c;
    }

    private static float uvOf(float[] uv, int quad, int corner, int axis)
    {
        return uv[vertexOf(quad, corner) * 2 + axis];
    }

    private static float areaOf(float[] p, int quad)
    {
        float[][] c = corners(p, quad);

        return length(cross(sub(c[1], c[0]), sub(c[2], c[0]))) / 2F + length(cross(sub(c[2], c[0]), sub(c[3], c[0]))) / 2F;
    }

    private static float[] sub(float[] a, float[] b)
    {
        return new float[] {a[0] - b[0], a[1] - b[1], a[2] - b[2]};
    }

    private static float[] add(float[] a, float[] b)
    {
        return new float[] {a[0] + b[0], a[1] + b[1], a[2] + b[2]};
    }

    private static float[] scale(float[] a, float s)
    {
        return new float[] {a[0] * s, a[1] * s, a[2] * s};
    }

    private static float[] cross(float[] a, float[] b)
    {
        return new float[] {a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
    }

    private static float dot(float[] a, float[] b)
    {
        return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
    }

    private static float length(float[] a)
    {
        return (float) Math.sqrt(dot(a, a));
    }
}
