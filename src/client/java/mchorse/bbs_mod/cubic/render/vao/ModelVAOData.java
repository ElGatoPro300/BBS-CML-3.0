package mchorse.bbs_mod.cubic.render.vao;

public record ModelVAOData(float[] vertices, float[] normals, float[] tangents, float[] texCoords)
{
    /** One block is two units of the pattern of the glint, as in the own program of the glint. */
    private static final float UNITS_PER_BLOCK = 2F;

    /**
     * The same geometry with the position of every vertex as its UV, projected on the plane of the dominant axis of its normal: the
     * Form mapping of the glint for a shader pack, whose program reads the UV as it comes. The positions are the ones of the mesh.
     */
    public ModelVAOData withFormUv()
    {
        return new ModelVAOData(this.vertices, this.normals, this.tangents, formUv(this.vertices, this.normals));
    }

    /** @return the UV (two floats per vertex) that give the Form mapping for these positions and normals */
    public static float[] formUv(float[] vertices, float[] normals)
    {
        return formUv(vertices, normals, false);
    }

    /**
     * @param turned whether the stack turns the mesh half a turn around Y before it is drawn (a BOBJ mesh): the space of the form, where
     *               the own program of the glint measures the pattern, is the one before that turn, so x and z change their sign
     * @return the UV (two floats per vertex) that give the Form mapping for these positions and normals
     */
    public static float[] formUv(float[] vertices, float[] normals, boolean turned)
    {
        float[] uvs = new float[vertices.length / 3 * 2];
        float sign = turned ? -1F : 1F;

        for (int i = 0; i < vertices.length / 3; i++)
        {
            float x = vertices[i * 3] * sign;
            float y = vertices[i * 3 + 1];
            float z = vertices[i * 3 + 2] * sign;
            float ax = Math.abs(normals[i * 3]);
            float ay = Math.abs(normals[i * 3 + 1]);
            float az = Math.abs(normals[i * 3 + 2]);

            if (ax >= ay && ax >= az)
            {
                uvs[i * 2] = y * UNITS_PER_BLOCK;
                uvs[i * 2 + 1] = z * UNITS_PER_BLOCK;
            }
            else if (ay >= az)
            {
                uvs[i * 2] = x * UNITS_PER_BLOCK;
                uvs[i * 2 + 1] = z * UNITS_PER_BLOCK;
            }
            else
            {
                uvs[i * 2] = x * UNITS_PER_BLOCK;
                uvs[i * 2 + 1] = y * UNITS_PER_BLOCK;
            }
        }

        return uvs;
    }
}
