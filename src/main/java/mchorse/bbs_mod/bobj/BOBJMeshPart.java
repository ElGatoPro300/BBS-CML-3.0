package mchorse.bbs_mod.bobj;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * One of the meshes a skinned model is drawn with. A BOBJ model has one, and an imported scene has one for each material.
 *
 * @param data      the mesh. The shape keys of a scene are written over its positions and normals
 * @param armature  the one with the matrices the mesh is drawn with
 * @param positions the ones of the file, whatever the shape keys do
 * @param normals   the same
 * @param rest      the matrices of the armature with no pose, or {@code null} when they leave the mesh as it is in the file
 * @param open      the same, with a size for the bones that are hidden by having none; the very same ones when all of them have it
 */
public record BOBJMeshPart(BOBJLoader.CompiledData data, BOBJArmature armature, float[] positions, float[] normals, Matrix4f[] rest, Matrix4f[] open)
{
    /** What is smaller than this with no pose, in blocks, cannot be seen. */
    private static final float SEEN = 1F / 16F;

    /** The mesh as it is drawn with no pose, in blocks: only there can two meshes of one model be compared. */
    public record Rest(float[] positions, float[] normals)
    {}

    public Rest atRest()
    {
        return this.place(this.rest);
    }

    /** The same with nothing hidden, for who needs the shape of each face: a part that an animation shows may have no size until then. */
    public Rest opened()
    {
        return this.place(this.open);
    }

    /** The same for who measures it: a file in millimetres has its nodes as small as one that hides them, and only the second ones are opened. */
    public Rest sized()
    {
        return this.place(this.sizes());
    }

    /** @return how big a unit of the mesh is in blocks with no pose, by the index of the bone, or {@code null} when it is a block: some files are in centimetres */
    public float[] units()
    {
        Matrix4f[] sizes = this.sizes();

        if (sizes == null)
        {
            return null;
        }

        float[] units = new float[sizes.length];

        for (int bone = 0; bone < units.length; bone++)
        {
            float unit = unitOf(sizes[bone]);

            units[bone] = unit > 0F ? unit : 1F;
        }

        return units;
    }

    /** The matrices with no pose, with the ones of {@link #open} only for the bones that show nothing of what they pull. */
    private Matrix4f[] sizes()
    {
        if (this.open == null || this.open == this.rest)
        {
            return this.open;
        }

        Vector3f[] min = new Vector3f[this.rest.length];
        Vector3f[] max = new Vector3f[this.rest.length];
        Matrix4f[] sizes = this.open.clone();

        for (int slot = 0; slot < this.data.boneIndexData.length; slot++)
        {
            int bone = this.data.boneIndexData[slot];

            if (bone >= 0 && bone < sizes.length && this.data.weightData[slot] > 0F)
            {
                int at = slot / 4 * 3;
                Vector3f vertex = new Vector3f(this.positions[at], this.positions[at + 1], this.positions[at + 2]);

                min[bone] = min[bone] == null ? new Vector3f(vertex) : min[bone].min(vertex);
                max[bone] = max[bone] == null ? new Vector3f(vertex) : max[bone].max(vertex);
            }
        }

        for (int bone = 0; bone < sizes.length; bone++)
        {
            if (min[bone] != null && min[bone].distance(max[bone]) * unitOf(this.rest[bone]) >= SEEN)
            {
                sizes[bone] = this.rest[bone];
            }
        }

        return sizes;
    }

    private static float unitOf(Matrix4f matrix)
    {
        float unit = (float) Math.cbrt(Math.abs(matrix.determinant3x3()));

        return Float.isFinite(unit) ? unit : 0F;
    }

    private Rest place(Matrix4f[] matrices)
    {
        if (matrices == null)
        {
            return new Rest(this.positions, this.normals);
        }

        BOBJSkinning skinning = new BOBJSkinning(this.positions, this.normals, this.data.boneIndexData, this.data.weightData);
        Rest rest = new Rest(new float[this.positions.length], new float[this.normals.length]);

        skinning.updatePose(matrices);
        skinning.deform(rest.positions, rest.normals);

        return rest;
    }
}
