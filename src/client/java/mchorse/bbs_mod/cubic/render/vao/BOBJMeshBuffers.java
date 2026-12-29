package mchorse.bbs_mod.cubic.render.vao;

import java.util.function.Supplier;

/**
 * What a skinned mesh is drawn from: the arrays with the pose it has now, and the packed vertices kept on the GPU, which are
 * made again when the arrays change.
 */
final class BOBJMeshBuffers
{
    /** Where the vertices are on the picture of the holes, or {@code null} for none. */
    private int[] spots;
    private int count;
    private float[] positions;
    private float[] normals;
    private float[] uvs;
    /** The bone index of every vertex, that bone picking reads in place of the light. */
    private int[] picking;
    private float[] alphas;
    /** The version of the alphas that are kept, or -1 when there are none. */
    private int lastAlphas = -1;
    private RetainedModelMesh retained;
    /** It goes up when an array is written in place. */
    private int version;

    /** Puts in the vertices what does not go with the pose. */
    void fill(float[] uvs, int[] picking)
    {
        this.count = uvs.length / 2;
        this.uvs = uvs;
        this.picking = picking;
        this.lastAlphas = -1;
        this.spots = null;
        this.version += 1;
    }

    /** The arrays are kept, not copied: whoever writes in them again has to give them again. */
    void setPose(float[] positions, float[] normals)
    {
        this.positions = positions;
        this.normals = normals;
        this.version += 1;
    }

    /**
     * Keeps the alphas of the vertices of a mesh whose faces are cut, which are made of the ones of the file.
     *
     * @param version it changes when the alphas do
     */
    float[] alphas(int version, Supplier<float[]> source)
    {
        if (this.lastAlphas != version)
        {
            this.alphas = source.get();
            this.lastAlphas = version;
        }

        return this.alphas;
    }

    /** Draws with other texture coordinates, and puts back the ones there were. */
    void withTexCoords(float[] uvs, Runnable draw)
    {
        float[] previous = this.uvs;

        this.uvs = uvs;

        try
        {
            draw.run();
        }
        finally
        {
            this.uvs = previous;
        }
    }

    RenderPearlModelMesh.MeshArrays arrays(float[] alphas, int[] light)
    {
        return new RenderPearlModelMesh.MeshArrays(this.positions, this.normals, this.uvs, null, alphas, light);
    }

    /** The same ones are not packed again. */
    void setSpots(int[] spots)
    {
        this.spots = spots;
    }

    int[] spots()
    {
        return this.spots;
    }

    RetainedModelMesh retained()
    {
        if (this.retained == null)
        {
            this.retained = new RetainedModelMesh();
        }

        return this.retained;
    }

    /** The texture coordinates the mesh has. They are read and never changed. */
    float[] uvs()
    {
        return this.uvs;
    }

    int[] picking()
    {
        return this.picking;
    }

    int version()
    {
        return this.version;
    }

    int count()
    {
        return this.count;
    }

    void delete()
    {
        if (this.retained != null)
        {
            this.retained.close();
            this.retained = null;
        }
    }
}
