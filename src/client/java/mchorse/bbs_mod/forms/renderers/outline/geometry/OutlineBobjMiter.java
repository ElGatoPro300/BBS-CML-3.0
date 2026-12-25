package mchorse.bbs_mod.forms.renderers.outline.geometry;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The directions the vertices of a BOBJ mesh are pushed along to grow the mesh by an exact distance: every vertex goes where it stands at
 * that distance from each of the faces it touches (a corner of a box goes along the diagonal, by the width on each axis), so the hull keeps
 * the corners sharp and the faces parallel to the mesh, as the shell of a cube does. A normal averaged over the faces (the first hull)
 * shortened the push at every corner and, with the skinning, wrinkled where two bones meet.
 *
 * <p>The faces that meet at one position are grouped (a group holds the faces that do not face away from each other: a sheet with two sides
 * at one position makes two groups, so each side goes its own way), and the direction of a group is the one that is at a unit distance from
 * all of its planes (least squares, so a smooth surface goes along its normal), as long as {@link #MITER_LIMIT}. An edge that no other face
 * continues (the border of a sheet, or of a sheet with two sides) adds the direction that leaves the surface in its own plane, so the hull
 * of a flat part has a rim all around it. The sheets that have such a border get a second copy with the opposite winding and the push
 * across their plane reversed, so the rim is seen from both sides of a sheet whose faces point to one side only.</p>
 *
 * <p>The topology is read once, from the mesh at rest; the directions are made again for each pose. No graphics context is needed.</p>
 */
public final class OutlineBobjMiter
{
    /** The longest push, in widths: a very sharp corner would otherwise spike. */
    public static final float MITER_LIMIT = 2.5F;
    /** Normals whose dot product is below this are faces that look away from each other: they do not share a push. */
    private static final float GROUP_DOT = -0.5F;
    /** An edge is continued by the faces on both sides of it when their normals are not nearly opposite. */
    private static final float EDGE_DOT = -0.9F;
    /** Added to the diagonal, so the faces that are all in one plane have a solution. */
    private static final float REGULARIZE = 1.0E-3F;
    private static final float EPSILON = 1.0E-12F;

    private final int vertices;
    private final int triangles;
    /** For every vertex, the group of faces it belongs to, or -1 for a vertex of a face with no area. */
    private final int[] groupOf;
    /** For every group, its constraints: {@code triangle * 4 + kind}, kind 0 is the plane of the face and 1 to 3 the open edge that leaves from that corner. */
    private final int[][] constraints;
    private final boolean[] open;
    /** The sign that points the normal of each face the way the normals of its vertices do. */
    private final float[] signs;
    private final int[] backs;
    private final float[] faceNormals;
    private final boolean[] valid;
    /** The open edges, one for each place that no face continues (a sheet and the other side of it share it): {@code triangle * 3 + edge}. */
    private final int[] wallEdges;
    private final float[] groupDirections;
    private final float[] vector = new float[3];

    /**
     * @param positions the vertices of the triangles at rest, three floats each
     * @param normals the normals of the vertices at rest, which say which side of each face is outside
     */
    public OutlineBobjMiter(float[] positions, float[] normals)
    {
        this(positions, normals, null, null);
    }

    /**
     * @param bones the four bones that weigh on each vertex, or {@code null}
     * @param weights their four weights
     *
     * <p>Two parts of a mesh that touch at rest (an arm against a body) have vertices at the same position: they are not one corner, since the parts
     * leave each other when posed. A vertex belongs to the part of the bone that weighs most on it, and only the vertices of one part share a corner.</p>
     */
    public OutlineBobjMiter(float[] positions, float[] normals, int[] bones, float[] weights)
    {
        this.vertices = positions.length / 3 / 3 * 3;
        this.triangles = this.vertices / 3;
        this.signs = new float[this.triangles];
        Arrays.fill(this.signs, 1F);
        this.faceNormals = new float[this.triangles * 3];
        this.valid = new boolean[this.triangles];

        float[] rest = new float[this.triangles * 3];
        int[] position = this.positionGroups(positions, owners(bones, weights, this.vertices));

        for (int t = 0; t < this.triangles; t++)
        {
            float[] normal = faceNormal(positions, t, rest, t * 3);

            if (normal != null)
            {
                float stored = 0F;

                for (int i = 0; i < 3; i++)
                {
                    stored += rest[t * 3] * normals[(t * 3 + i) * 3] + rest[t * 3 + 1] * normals[(t * 3 + i) * 3 + 1] + rest[t * 3 + 2] * normals[(t * 3 + i) * 3 + 2];
                }

                this.signs[t] = stored < 0F ? -1F : 1F;
                rest[t * 3] *= this.signs[t];
                rest[t * 3 + 1] *= this.signs[t];
                rest[t * 3 + 2] *= this.signs[t];
                this.valid[t] = true;
            }
        }

        this.open = this.openEdges(position, rest);
        this.groupOf = new int[this.vertices];

        this.constraints = this.groups(position, rest);
        this.groupDirections = new float[this.constraints.length * 3];
        this.backs = this.backTriangles();
        this.wallEdges = this.wallEdgesOf(position);
    }

    /** The bone that weighs most on each vertex (-1 for all of them when there is no skinning). */
    private static int[] owners(int[] bones, float[] weights, int vertices)
    {
        int[] owners = new int[vertices];

        Arrays.fill(owners, -1);

        if (bones == null || weights == null || bones.length < vertices * 4 || weights.length < vertices * 4)
        {
            return owners;
        }

        for (int v = 0; v < vertices; v++)
        {
            float best = 0F;

            for (int slot = 0; slot < 4; slot++)
            {
                float total = 0F;

                for (int other = 0; other < 4; other++)
                {
                    if (bones[v * 4 + other] == bones[v * 4 + slot])
                    {
                        total += weights[v * 4 + other];
                    }
                }

                if (total > best)
                {
                    best = total;
                    owners[v] = bones[v * 4 + slot];
                }
            }
        }

        return owners;
    }

    /** The positions rounded to a ten thousandth, each one numbered: the vertices at one corner share a number (see {@link OutlineWeld}). */
    private int[] positionGroups(float[] positions, int[] owners)
    {
        return OutlineWeld.number(positions, owners, this.vertices);
    }

    /** The unit normal of a triangle (not signed) written at {@code at}, or {@code null} when it has no area. */
    private static float[] faceNormal(float[] positions, int triangle, float[] out, int at)
    {
        int a = triangle * 9;
        float ux = positions[a + 3] - positions[a];
        float uy = positions[a + 4] - positions[a + 1];
        float uz = positions[a + 5] - positions[a + 2];
        float vx = positions[a + 6] - positions[a];
        float vy = positions[a + 7] - positions[a + 1];
        float vz = positions[a + 8] - positions[a + 2];
        float x = uy * vz - uz * vy;
        float y = uz * vx - ux * vz;
        float z = ux * vy - uy * vx;
        float length = (float) Math.sqrt(x * x + y * y + z * z);

        if (length < 1.0E-9F)
        {
            return null;
        }

        out[at] = x / length;
        out[at + 1] = y / length;
        out[at + 2] = z / length;

        return out;
    }

    /** The edges that no other face continues, by {@code triangle * 3 + edge} (the edge goes from corner {@code edge} to the next one). */
    private boolean[] openEdges(int[] position, float[] rest)
    {
        /* The last edge there is between two places, and the one before each */
        Long2IntOpenHashMap edges = new Long2IntOpenHashMap(this.triangles * 3 / 2);
        int[] before = new int[this.triangles * 3];
        boolean[] open = new boolean[this.triangles * 3];

        edges.defaultReturnValue(-1);

        for (int t = 0; t < this.triangles; t++)
        {
            if (!this.valid[t])
            {
                continue;
            }

            for (int e = 0; e < 3; e++)
            {
                long a = position[t * 3 + e];
                long b = position[t * 3 + (e + 1) % 3];

                before[t * 3 + e] = edges.put(Math.min(a, b) << 32 | Math.max(a, b), t * 3 + e);
            }
        }

        for (int last : edges.values())
        {
            boolean continued = false;

            for (int i = last; i >= 0 && !continued; i = before[i])
            {
                for (int j = before[i]; j >= 0 && !continued; j = before[j])
                {
                    continued = dot(rest, i / 3, j / 3) > EDGE_DOT;
                }
            }

            for (int i = last; i >= 0 && !continued; i = before[i])
            {
                open[i] = true;
            }
        }

        return open;
    }

    private static float dot(float[] normals, int a, int b)
    {
        return normals[a * 3] * normals[b * 3] + normals[a * 3 + 1] * normals[b * 3 + 1] + normals[a * 3 + 2] * normals[b * 3 + 2];
    }

    /** Groups the faces that meet at each position, and gives every group its constraints. */
    private int[][] groups(int[] position, float[] rest)
    {
        /* The groups of a position, one after another, and the vertices of a group the same way: a mesh has hundreds of thousands of them */
        int[] firstGroups = new int[Arrays.stream(position).max().orElse(-1) + 1];
        int[] nextGroups = new int[this.vertices];
        int[] firsts = new int[this.vertices];
        int[] lasts = new int[this.vertices];
        int[] nexts = new int[this.vertices];
        int count = 0;

        Arrays.fill(firstGroups, -1);

        for (int v = 0; v < this.vertices; v++)
        {
            this.groupOf[v] = -1;
            nexts[v] = -1;

            if (!this.valid[v / 3])
            {
                continue;
            }

            int group = firstGroups[position[v]];
            int previous = -1;

            while (group >= 0 && !this.fits(v, firsts[group], nexts, rest))
            {
                previous = group;
                group = nextGroups[group];
            }

            if (group >= 0)
            {
                nexts[lasts[group]] = v;
            }
            else
            {
                group = count;
                count += 1;
                firsts[group] = v;
                nextGroups[group] = -1;

                if (previous < 0)
                {
                    firstGroups[position[v]] = group;
                }
                else
                {
                    nextGroups[previous] = group;
                }
            }

            lasts[group] = v;
            this.groupOf[v] = group;
        }

        /* A vertex of a face with no area follows the first group at its position, or stays where it is */
        for (int v = 0; v < this.vertices; v++)
        {
            if (this.groupOf[v] < 0)
            {
                this.groupOf[v] = firstGroups[position[v]];
            }
        }

        int[][] constraints = new int[count][];

        for (int group = 0; group < count; group++)
        {
            constraints[group] = this.constraintsOf(firsts[group], nexts);
        }

        return constraints;
    }

    /** @return whether the face of a vertex looks away from none of the ones of a group, whose vertices follow one another from the first */
    private boolean fits(int vertex, int first, int[] nexts, float[] rest)
    {
        for (int member = first; member >= 0; member = nexts[member])
        {
            if (member / 3 != vertex / 3 && dot(rest, member / 3, vertex / 3) <= GROUP_DOT)
            {
                return false;
            }
        }

        return true;
    }

    private int[] constraintsOf(int first, int[] nexts)
    {
        int size = 0;

        for (int v = first; v >= 0; v = nexts[v])
        {
            size += 3;
        }

        int[] codes = new int[size];
        int count = 0;

        for (int v = first; v >= 0; v = nexts[v])
        {
            int t = v / 3;
            int slot = v % 3;
            int other = (slot + 2) % 3;

            codes[count++] = t * 4;

            if (this.open[t * 3 + slot])
            {
                codes[count++] = t * 4 + 1 + slot;
            }

            if (this.open[t * 3 + other])
            {
                codes[count++] = t * 4 + 1 + other;
            }
        }

        return Arrays.copyOf(codes, count);
    }

    /** The faces that get a second copy: the ones that have a corner in a group with an open edge. */
    private int[] backTriangles()
    {
        boolean[] hasOpen = new boolean[this.constraints.length];

        for (int g = 0; g < this.constraints.length; g++)
        {
            for (int code : this.constraints[g])
            {
                hasOpen[g] |= (code & 3) != 0;
            }
        }

        List<Integer> list = new ArrayList<>();

        for (int t = 0; t < this.triangles; t++)
        {
            if (!this.valid[t])
            {
                continue;
            }

            for (int i = 0; i < 3; i++)
            {
                int group = this.groupOf[t * 3 + i];

                if (group >= 0 && hasOpen[group])
                {
                    list.add(t);

                    break;
                }
            }
        }

        return list.stream().mapToInt(Integer::intValue).toArray();
    }

    /** The open edges of the mesh, each once: the edge of a sheet and the one of its other side, at the same two positions, are one. */
    private int[] wallEdgesOf(int[] position)
    {
        Set<Long> seen = new HashSet<>();
        List<Integer> edges = new ArrayList<>();

        for (int t = 0; t < this.triangles; t++)
        {
            for (int e = 0; e < 3 && this.valid[t]; e++)
            {
                if (!this.open[t * 3 + e])
                {
                    continue;
                }

                long a = position[t * 3 + e];
                long b = position[t * 3 + (e + 1) % 3];

                if (seen.add(Math.min(a, b) << 32 | Math.max(a, b)))
                {
                    edges.add(t * 3 + e);
                }
            }
        }

        return edges.stream().mapToInt(Integer::intValue).toArray();
    }

    /** @return the open edges, each as {@code triangle * 3 + edge}: the walls of the hull stand on them */
    public int[] wallEdges()
    {
        return this.wallEdges;
    }

    /** @return whether the winding of the face of a wall is the opposite one of the outside of the mesh, so the wall is wound the other way */
    public boolean wallFlipped(int wall)
    {
        return this.signs[this.wallEdges[wall] / 3] < 0F;
    }

    /**
     * Makes the walls for a pose (call it after {@link #directions}): a wall closes the gap between the two copies of the hull of a sheet along an open edge. Its four corners are the ones of the
     * edge at the top (the push of the face) and at the bottom (the same push with the part across the plane of the face reversed), in the order top of the first corner of the edge, top of the
     * second, bottom of the second, bottom of the first.
     *
     * @param posed the vertices of the mesh in the pose
     * @param dirs the push of every vertex, from {@link #directions}
     * @param corners three floats for each of the four corners of each wall
     * @param inward the unit direction into the mesh across each wall (for the light), three floats each
     */
    public void walls(float[] posed, float[] dirs, float[] corners, float[] inward)
    {
        float[] vector = this.vector;

        for (int w = 0; w < this.wallEdges.length; w++)
        {
            int t = this.wallEdges[w] / 3;
            int e = this.wallEdges[w] % 3;

            if (!this.valid[t])
            {
                Arrays.fill(corners, w * 12, w * 12 + 12, 0F);
                Arrays.fill(inward, w * 3, w * 3 + 3, 0F);

                continue;
            }

            float nx = this.faceNormals[t * 3];
            float ny = this.faceNormals[t * 3 + 1];
            float nz = this.faceNormals[t * 3 + 2];

            for (int k = 0; k < 4; k++)
            {
                int source = t * 3 + (k == 0 || k == 3 ? e : (e + 1) % 3);
                float x = dirs[source * 3];
                float y = dirs[source * 3 + 1];
                float z = dirs[source * 3 + 2];

                if (k >= 2)
                {
                    float along = x * nx + y * ny + z * nz;

                    x -= 2F * along * nx;
                    y -= 2F * along * ny;
                    z -= 2F * along * nz;
                }

                corners[(w * 4 + k) * 3] = x;
                corners[(w * 4 + k) * 3 + 1] = y;
                corners[(w * 4 + k) * 3 + 2] = z;
            }

            boolean made = this.vectorOf(posed, t * 4 + 1 + e, vector);

            inward[w * 3] = made ? -vector[0] : 0F;
            inward[w * 3 + 1] = made ? -vector[1] : 0F;
            inward[w * 3 + 2] = made ? -vector[2] : 0F;
        }
    }

    /** @return the number of vertices (a multiple of three) the mesh has */
    public int vertexCount()
    {
        return this.vertices;
    }

    /** @return the faces that have a second copy with the opposite winding, in the order of the copies (a copy is the corners 0, 2 and 1 of its face) */
    public int[] backs()
    {
        return this.backs;
    }

    /**
     * Makes the directions for a pose.
     *
     * @param posed the vertices of the mesh in the pose, three floats each
     * @param out the push of every vertex for a width of one (three floats each), in the units of the positions
     * @param back the push of the copies, three floats for each of the three corners of each ({@link #backs()})
     */
    public void directions(float[] posed, float[] out, float[] back)
    {
        for (int t = 0; t < this.triangles; t++)
        {
            this.valid[t] = faceNormal(posed, t, this.faceNormals, t * 3) != null;

            if (this.valid[t])
            {
                this.faceNormals[t * 3] *= this.signs[t];
                this.faceNormals[t * 3 + 1] *= this.signs[t];
                this.faceNormals[t * 3 + 2] *= this.signs[t];
            }
        }

        float[] groupDirections = this.groupDirections;
        float[] vector = this.vector;

        /* A group with no solution keeps no direction: the arrays are reused, so they are cleared */
        Arrays.fill(groupDirections, 0F);

        for (int g = 0; g < this.constraints.length; g++)
        {
            this.solve(posed, this.constraints[g], vector, groupDirections, g * 3);
        }

        for (int v = 0; v < this.vertices; v++)
        {
            int group = this.groupOf[v];

            out[v * 3] = group < 0 ? 0F : groupDirections[group * 3];
            out[v * 3 + 1] = group < 0 ? 0F : groupDirections[group * 3 + 1];
            out[v * 3 + 2] = group < 0 ? 0F : groupDirections[group * 3 + 2];
        }

        /* The copy pushes away from the side it is seen from: the part of the push across its plane is reversed */
        int[] order = {0, 2, 1};

        for (int i = 0; i < this.backs.length; i++)
        {
            int t = this.backs[i];

            for (int c = 0; c < 3; c++)
            {
                int v = t * 3 + order[c];
                float x = out[v * 3];
                float y = out[v * 3 + 1];
                float z = out[v * 3 + 2];
                float along = x * this.faceNormals[t * 3] + y * this.faceNormals[t * 3 + 1] + z * this.faceNormals[t * 3 + 2];
                int at = (i * 3 + c) * 3;

                back[at] = x - 2F * along * this.faceNormals[t * 3];
                back[at + 1] = y - 2F * along * this.faceNormals[t * 3 + 1];
                back[at + 2] = z - 2F * along * this.faceNormals[t * 3 + 2];
            }
        }
    }

    /** The direction of one group: the least squares answer to "a unit away from each of its planes", no longer than the limit. */
    private void solve(float[] posed, int[] codes, float[] vector, float[] out, int at)
    {
        float xx = REGULARIZE;
        float yy = REGULARIZE;
        float zz = REGULARIZE;
        float xy = 0F;
        float xz = 0F;
        float yz = 0F;
        float bx = 0F;
        float by = 0F;
        float bz = 0F;

        for (int code : codes)
        {
            if (!this.vectorOf(posed, code, vector))
            {
                continue;
            }

            float x = vector[0];
            float y = vector[1];
            float z = vector[2];

            xx += x * x;
            yy += y * y;
            zz += z * z;
            xy += x * y;
            xz += x * z;
            yz += y * z;
            bx += x;
            by += y;
            bz += z;
        }

        float c00 = yy * zz - yz * yz;
        float c01 = xz * yz - xy * zz;
        float c02 = xy * yz - xz * yy;
        float determinant = xx * c00 + xy * c01 + xz * c02;

        if (Math.abs(determinant) < EPSILON)
        {
            return;
        }

        float c11 = xx * zz - xz * xz;
        float c12 = xy * xz - xx * yz;
        float c22 = xx * yy - xy * xy;
        float x = (c00 * bx + c01 * by + c02 * bz) / determinant;
        float y = (c01 * bx + c11 * by + c12 * bz) / determinant;
        float z = (c02 * bx + c12 * by + c22 * bz) / determinant;
        float length = (float) Math.sqrt(x * x + y * y + z * z);
        float scale = length > MITER_LIMIT ? MITER_LIMIT / length : 1F;

        out[at] = x * scale;
        out[at + 1] = y * scale;
        out[at + 2] = z * scale;
    }

    /** One constraint as a unit vector: the normal of a face, or the direction an open edge leaves its face in. */
    private boolean vectorOf(float[] posed, int code, float[] vector)
    {
        int t = code >> 2;
        int kind = code & 3;

        if (!this.valid[t])
        {
            return false;
        }

        if (kind == 0)
        {
            vector[0] = this.faceNormals[t * 3];
            vector[1] = this.faceNormals[t * 3 + 1];
            vector[2] = this.faceNormals[t * 3 + 2];

            return true;
        }

        int e = kind - 1;
        int a = (t * 3 + e) * 3;
        int b = (t * 3 + (e + 1) % 3) * 3;
        int c = (t * 3 + (e + 2) % 3) * 3;
        float ex = posed[b] - posed[a];
        float ey = posed[b + 1] - posed[a + 1];
        float ez = posed[b + 2] - posed[a + 2];
        float nx = this.faceNormals[t * 3];
        float ny = this.faceNormals[t * 3 + 1];
        float nz = this.faceNormals[t * 3 + 2];
        float x = ey * nz - ez * ny;
        float y = ez * nx - ex * nz;
        float z = ex * ny - ey * nx;
        float length = (float) Math.sqrt(x * x + y * y + z * z);

        if (length < 1.0E-9F)
        {
            return false;
        }

        /* Away from the corner across from the edge */
        float away = (posed[c] - posed[a]) * x + (posed[c + 1] - posed[a + 1]) * y + (posed[c + 2] - posed[a + 2]) * z;
        float sign = away > 0F ? -1F : 1F;

        vector[0] = sign * x / length;
        vector[1] = sign * y / length;
        vector[2] = sign * z / length;

        return true;
    }
}
