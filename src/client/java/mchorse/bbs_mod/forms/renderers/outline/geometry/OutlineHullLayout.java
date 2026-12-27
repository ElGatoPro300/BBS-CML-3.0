package mchorse.bbs_mod.forms.renderers.outline.geometry;

/**
 * The vertices of a hull of a triangle mesh and how they are made, for every hull (a BOBJ model, a recorded block, item or structure): the vertices of the mesh, then the corners of the
 * copies of the sheets with an open edge, then the six vertices of each wall on an open edge (see {@link OutlineBobjMiter}). It holds the rest pose of all of them, which bone weighs on
 * each copy and wall vertex (for a skinned mesh), and makes the pushed positions and the normals for the light of a pose. No graphics context is needed.
 */
public final class OutlineHullLayout
{
    /** The corners of a copy of a face, in the order that turns its winding around. */
    private static final int[] BACK_ORDER = {0, 2, 1};

    private final OutlineBobjMiter miter;
    /** The vertices of the mesh, the corners of the copies and the first vertex of the walls. */
    private final int count;
    private final int base;
    private final int total;
    private final int[] backs;
    private final int[] walls;
    /** The vertex of the mesh each corner of the walls stands at, and the corner of the wall it is. */
    private final int[] wallSource;
    private final int[] wallCorner;
    private final float[] restPositions;
    private final float[] restNormals;
    private final float[] restTexCoords;
    private final int[] backBones;
    private final float[] backWeights;
    private final int[] wallBones;
    private final float[] wallWeights;
    /** The pose: the push of every vertex, of the copies, the four corners of each wall and the way into the mesh across each wall. */
    private final float[] directions;
    private final float[] backDirections;
    private final float[] wallCorners;
    private final float[] wallInward;
    private final float[] inward;

    /**
     * @param positions the vertices of the triangles at rest, three floats each
     * @param normals the normals of the vertices at rest, which say which side of each face is outside
     * @param texCoords the UV of the vertices (it can be shorter: the vertices that have none get zero)
     * @param bones the four bones that weigh on each vertex, or {@code null} for a mesh that is not skinned
     * @param weights their four weights
     */
    public OutlineHullLayout(float[] positions, float[] normals, float[] texCoords, int[] bones, float[] weights)
    {
        this.miter = new OutlineBobjMiter(positions, normals, bones, weights);
        this.count = positions.length / 3;
        this.backs = this.miter.backs();
        this.walls = this.miter.wallEdges();
        this.base = this.count + this.backs.length * 3;
        this.total = this.base + this.walls.length * 6;
        this.wallSource = new int[this.walls.length * 6];
        this.wallCorner = new int[this.walls.length * 6];
        this.restPositions = new float[this.total * 3];
        this.restNormals = new float[this.total * 3];
        this.restTexCoords = new float[this.total * 2];
        this.directions = new float[positions.length];
        this.backDirections = new float[this.backs.length * 9];
        this.wallCorners = new float[this.walls.length * 12];
        this.wallInward = new float[this.walls.length * 3];
        this.inward = new float[this.total * 3];

        boolean skinned = bones != null && weights != null;

        this.backBones = skinned ? new int[this.backs.length * 12] : null;
        this.backWeights = skinned ? new float[this.backs.length * 12] : null;
        this.wallBones = skinned ? new int[this.walls.length * 24] : null;
        this.wallWeights = skinned ? new float[this.walls.length * 24] : null;

        System.arraycopy(positions, 0, this.restPositions, 0, this.count * 3);
        System.arraycopy(normals, 0, this.restNormals, 0, this.count * 3);
        System.arraycopy(texCoords, 0, this.restTexCoords, 0, Math.min(this.count * 2, texCoords.length));
        this.makeBacks(positions, normals, texCoords, bones, weights);
        this.makeWalls(positions, texCoords, bones, weights);
    }

    /** The copies of the sheets: the position, the normal turned around and the UV of the corner they stand at. */
    private void makeBacks(float[] positions, float[] normals, float[] texCoords, int[] bones, float[] weights)
    {
        for (int i = 0; i < this.backs.length; i++)
        {
            for (int c = 0; c < 3; c++)
            {
                int source = this.backs[i] * 3 + BACK_ORDER[c];
                int to = this.count + i * 3 + c;

                this.restPositions[to * 3] = positions[source * 3];
                this.restPositions[to * 3 + 1] = positions[source * 3 + 1];
                this.restPositions[to * 3 + 2] = positions[source * 3 + 2];
                this.restNormals[to * 3] = -normals[source * 3];
                this.restNormals[to * 3 + 1] = -normals[source * 3 + 1];
                this.restNormals[to * 3 + 2] = -normals[source * 3 + 2];

                if (source * 2 + 1 < texCoords.length)
                {
                    this.restTexCoords[to * 2] = texCoords[source * 2];
                    this.restTexCoords[to * 2 + 1] = texCoords[source * 2 + 1];
                }

                if (bones != null && weights != null)
                {
                    System.arraycopy(bones, source * 4, this.backBones, (i * 3 + c) * 4, 4);
                    System.arraycopy(weights, source * 4, this.backWeights, (i * 3 + c) * 4, 4);
                }
            }
        }
    }

    /** The walls: six vertices an edge (two triangles of the four corners), the position and the UV of the vertex of the edge they stand at. */
    private void makeWalls(float[] positions, float[] texCoords, int[] bones, float[] weights)
    {
        float[] restInward = new float[this.walls.length * 3];

        this.miter.directions(positions, new float[this.count * 3], new float[this.backs.length * 9]);
        this.miter.walls(positions, new float[this.count * 3], new float[this.walls.length * 12], restInward);

        for (int w = 0; w < this.walls.length; w++)
        {
            int t = this.walls[w] / 3;
            int e = this.walls[w] % 3;
            int[] order = this.miter.wallFlipped(w) ? new int[] {0, 1, 2, 0, 2, 3} : new int[] {0, 2, 1, 0, 3, 2};

            for (int v = 0; v < 6; v++)
            {
                int corner = order[v];
                int source = t * 3 + (corner == 0 || corner == 3 ? e : (e + 1) % 3);
                int to = this.base + w * 6 + v;

                this.wallSource[w * 6 + v] = source;
                this.wallCorner[w * 6 + v] = w * 4 + corner;
                this.restPositions[to * 3] = positions[source * 3];
                this.restPositions[to * 3 + 1] = positions[source * 3 + 1];
                this.restPositions[to * 3 + 2] = positions[source * 3 + 2];
                this.restNormals[to * 3] = -restInward[w * 3];
                this.restNormals[to * 3 + 1] = -restInward[w * 3 + 1];
                this.restNormals[to * 3 + 2] = -restInward[w * 3 + 2];

                if (source * 2 + 1 < texCoords.length)
                {
                    this.restTexCoords[to * 2] = texCoords[source * 2];
                    this.restTexCoords[to * 2 + 1] = texCoords[source * 2 + 1];
                }

                if (bones != null && weights != null)
                {
                    System.arraycopy(bones, source * 4, this.wallBones, (w * 6 + v) * 4, 4);
                    System.arraycopy(weights, source * 4, this.wallWeights, (w * 6 + v) * 4, 4);
                }
            }
        }
    }

    /** Makes the push of every vertex, copy and wall for a pose of the mesh. */
    public void pose(float[] posed)
    {
        this.miter.directions(posed, this.directions, this.backDirections);
        this.miter.walls(posed, this.directions, this.wallCorners, this.wallInward);
    }

    /** Makes the normals that point into the mesh, for the light: the same for every width, made once for each pose. */
    public void light(float[] normals)
    {
        for (int i = 0; i < this.count; i++)
        {
            float x = normals[i * 3];
            float y = normals[i * 3 + 1];
            float z = normals[i * 3 + 2];
            float length = (float) Math.sqrt(x * x + y * y + z * z);
            float scale = length > 1.0E-6F ? 1F / length : 0F;

            this.inward[i * 3] = -x * scale;
            this.inward[i * 3 + 1] = -y * scale;
            this.inward[i * 3 + 2] = -z * scale;
        }

        for (int i = 0; i < this.backs.length; i++)
        {
            for (int c = 0; c < 3; c++)
            {
                int source = this.backs[i] * 3 + BACK_ORDER[c];
                int to = this.count + i * 3 + c;

                this.inward[to * 3] = -this.inward[source * 3];
                this.inward[to * 3 + 1] = -this.inward[source * 3 + 1];
                this.inward[to * 3 + 2] = -this.inward[source * 3 + 2];
            }
        }

        /* The walls: the normal across the wall, into the mesh */
        for (int i = 0; i < this.wallSource.length; i++)
        {
            this.inward[(this.base + i) * 3] = this.wallInward[i / 6 * 3];
            this.inward[(this.base + i) * 3 + 1] = this.wallInward[i / 6 * 3 + 1];
            this.inward[(this.base + i) * 3 + 2] = this.wallInward[i / 6 * 3 + 2];
        }
    }

    /**
     * Pushes every vertex out by a distance in blocks, along the direction that keeps it at that distance from the faces it touches (see {@link OutlineBobjMiter}); the copies of the
     * sheets with an open edge go the other way across their plane, and each corner of a wall is the vertex of its edge pushed by the push of the corner.
     *
     * @param posed the vertices of the mesh in the pose given to {@link #pose}
     * @param out the positions of the hull, {@link #total()} vertices
     */
    public void extrude(float[] posed, float distance, float[] out)
    {
        for (int i = 0; i < this.count * 3; i++)
        {
            out[i] = posed[i] + this.directions[i] * distance;
        }

        for (int i = 0; i < this.backs.length; i++)
        {
            for (int c = 0; c < 3; c++)
            {
                int source = this.backs[i] * 3 + BACK_ORDER[c];
                int to = this.count + i * 3 + c;

                for (int axis = 0; axis < 3; axis++)
                {
                    out[to * 3 + axis] = posed[source * 3 + axis] + this.backDirections[(i * 3 + c) * 3 + axis] * distance;
                }
            }
        }

        for (int i = 0; i < this.wallSource.length; i++)
        {
            for (int axis = 0; axis < 3; axis++)
            {
                out[(this.base + i) * 3 + axis] = posed[this.wallSource[i] * 3 + axis] + this.wallCorners[this.wallCorner[i] * 3 + axis] * distance;
            }
        }
    }

    /** @return the vertex of the mesh one of the hull was made from */
    public int vertexOf(int vertex)
    {
        int back = vertex - this.count;

        return back < 0 ? vertex : vertex < this.base ? this.backs[back / 3] * 3 + BACK_ORDER[back % 3] : this.wallSource[vertex - this.base];
    }

    /** @return the triangle of the mesh a triangle of the hull goes around: itself, the one it is a copy of, or the one its wall stands on */
    public int triangleOf(int triangle)
    {
        int walls = triangle - this.base / 3;

        return triangle < this.count / 3 ? triangle : walls < 0 ? this.backs[triangle - this.count / 3] : this.walls[walls / 2] / 3;
    }

    /**
     * Leaves without area what goes around some triangles: they are not drawn, and neither are their copies and their walls.
     *
     * @param kept whether each triangle of the mesh is drawn
     * @param out  the positions {@link #extrude} gave
     */
    public void leaveOut(boolean[] kept, float[] out)
    {
        for (int i = 0; i < this.total / 3; i++)
        {
            if (!kept[this.triangleOf(i)])
            {
                System.arraycopy(out, i * 9, out, i * 9 + 3, 3);
                System.arraycopy(out, i * 9, out, i * 9 + 6, 3);
            }
        }
    }

    /** @return the vertices of the mesh, then the corners of the copies; the first wall vertex is {@link #base()} */
    public int count()
    {
        return this.count;
    }

    public int base()
    {
        return this.base;
    }

    /** @return the vertices of the hull: the mesh, the copies and the walls */
    public int total()
    {
        return this.total;
    }

    public OutlineBobjMiter miter()
    {
        return this.miter;
    }

    public float[] restPositions()
    {
        return this.restPositions;
    }

    public float[] restNormals()
    {
        return this.restNormals;
    }

    public float[] restTexCoords()
    {
        return this.restTexCoords;
    }

    /** @return the bones of the corners of the copies (four a corner), or {@code null} for a mesh that is not skinned */
    public int[] backBones()
    {
        return this.backBones;
    }

    public float[] backWeights()
    {
        return this.backWeights;
    }

    /** @return the bones of the vertices of the walls (four a vertex), or {@code null} for a mesh that is not skinned */
    public int[] wallBones()
    {
        return this.wallBones;
    }

    public float[] wallWeights()
    {
        return this.wallWeights;
    }

    /** @return the normals that point into the mesh, from {@link #light}, for every vertex of the hull */
    public float[] inward()
    {
        return this.inward;
    }
}
