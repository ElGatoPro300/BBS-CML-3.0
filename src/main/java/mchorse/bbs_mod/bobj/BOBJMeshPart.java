package mchorse.bbs_mod.bobj;

import org.joml.Matrix4f;

/**
 * One of the meshes a skinned model is drawn with. A BOBJ model has one, and an imported scene has one for each material.
 *
 * @param data      the mesh. The shape keys of a scene are written over its positions and normals
 * @param armature  the one with the matrices the mesh is drawn with
 * @param positions the ones of the file, whatever the shape keys do
 * @param normals   the same
 * @param rest      the matrices of the armature with no pose, or {@code null} when they leave the mesh as it is in the file
 */
public record BOBJMeshPart(BOBJLoader.CompiledData data, BOBJArmature armature, float[] positions, float[] normals, Matrix4f[] rest)
{
    /** The mesh as it is drawn with no pose, in blocks: only there can two meshes of one model be compared. */
    public record Rest(float[] positions, float[] normals)
    {}

    public Rest atRest()
    {
        if (this.rest == null)
        {
            return new Rest(this.positions, this.normals);
        }

        BOBJSkinning skinning = new BOBJSkinning(this.positions, this.normals, this.data.boneIndexData, this.data.weightData);
        Rest rest = new Rest(new float[this.positions.length], new float[this.normals.length]);

        skinning.updatePose(this.rest);
        skinning.deform(rest.positions, rest.normals);

        return rest;
    }
}
