package mchorse.bbs_mod.models.blockbench;

import mchorse.bbs_mod.cubic.data.animation.Animations;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelCube;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.data.model.ModelMesh;
import mchorse.bbs_mod.cubic.data.model.ModelQuad;
import mchorse.bbs_mod.cubic.data.model.ModelVertex;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.models.editor.ModelGeometryCommands;
import mchorse.bbs_mod.models.editor.NativeModelTemplate;

import org.joml.Vector2f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Makes the native file of a model that was read from a Blockbench project. */
public final class BlockbenchConverter
{
    private static final float PIXELS = 16F;
    /** The corners of the two triangles of a quad. */
    private static final int[] TRIANGLES = {0, 1, 2, 0, 2, 3};

    /**
     * Changes the model that was read, so it cannot be used for anything else after this.
     *
     * @param materials the material of each part that has another texture, by the name of the part
     */
    public static MapType convert(BlockbenchModelReader.Result source, Animations animations, Map<String, String> materials)
    {
        Model model = source.model();
        MapType root = new MapType();

        for (Map.Entry<String, String> entry : source.textureOwners().entrySet())
        {
            mergePart(model.getGroup(entry.getValue()), model.getGroup(entry.getKey()), materials.get(entry.getKey()), model);
        }

        for (ModelGroup group : model.getAllGroups())
        {
            replaceInvertedCubes(group, model);
        }

        model.initialize();
        root.putString("version", NativeModelTemplate.VERSION);
        root.put("animations", animations.toData());
        root.put("model", model.toData());
        ModelGeometryCommands.validate(root);

        return root;
    }

    /** The native file does not take a cube of negative size, which Blockbench does: it is drawn inside out. */
    private static void replaceInvertedCubes(ModelGroup group, Model model)
    {
        for (ModelCube cube : new ArrayList<>(group.cubes))
        {
            if (cube.size.x < 0F || cube.size.y < 0F || cube.size.z < 0F)
            {
                group.cubes.remove(cube);
                group.meshes.add(createMesh(cube, model));
            }
        }
    }

    /** In the native file only a mesh can have its own material, so the cubes with another texture become meshes. */
    private static void mergePart(ModelGroup owner, ModelGroup part, String material, Model model)
    {
        for (ModelCube cube : part.cubes)
        {
            part.meshes.add(createMesh(cube, model));
        }

        for (ModelMesh mesh : part.meshes)
        {
            mesh.material = material;
            owner.meshes.add(mesh);
        }

        owner.children.remove(part);
    }

    private static ModelMesh createMesh(ModelCube cube, Model model)
    {
        ModelMesh mesh = new ModelMesh();

        mesh.origin.set(cube.pivot);
        mesh.rotate.set(cube.rotate);

        for (ModelQuad quad : cube.quads)
        {
            List<ModelVertex> corners = new ArrayList<>(quad.vertices);

            for (int index : TRIANGLES)
            {
                ModelVertex corner = corners.get(index);

                mesh.baseData.vertices.add(new Vector3f(corner.vertex).mul(PIXELS));
                mesh.baseData.normals.add(new Vector3f(quad.normal));
                mesh.baseData.uvs.add(new Vector2f(corner.uv.x * model.textureWidth, corner.uv.y * model.textureHeight));
            }
        }

        return mesh;
    }

    private BlockbenchConverter()
    {}
}
