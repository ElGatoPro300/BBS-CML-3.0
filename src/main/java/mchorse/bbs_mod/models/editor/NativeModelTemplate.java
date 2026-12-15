package mchorse.bbs_mod.models.editor;

import mchorse.bbs_mod.cubic.data.model.ModelCube;
import mchorse.bbs_mod.data.DataStorageUtils;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;

import org.joml.Vector2f;
import org.joml.Vector3f;

/** The file of a new native model: a single root bone holding a single cube, the least that the editor and the loader accept. */
public final class NativeModelTemplate
{
    public static final String FILE_NAME = "model.bbs.json";
    private static final String VERSION = "0.7.2";
    private static final int TEXTURE_SIZE = 64;

    private NativeModelTemplate()
    {}

    public static MapType blank()
    {
        ModelCube cube = new ModelCube();
        MapType root = new MapType();
        MapType model = new MapType();
        MapType groups = new MapType();
        MapType bone = new MapType();
        ListType cubes = new ListType();
        ListType texture = new ListType();

        cube.size.set(4F, 4F, 4F);
        cube.origin.set(-2F, 0F, -2F);
        cube.pivot.set(0F, 0F, 0F);
        cube.setupBoxUV(new Vector2f(), false);
        cubes.add(cube.toData());
        bone.put("origin", DataStorageUtils.vector3fToData(new Vector3f()));
        bone.put("cubes", cubes);
        groups.put("root", bone);
        texture.addInt(TEXTURE_SIZE);
        texture.addInt(TEXTURE_SIZE);
        model.put("texture", texture);
        model.put("groups", groups);
        root.putString("version", VERSION);
        root.put("animations", new MapType());
        root.put("model", model);

        ModelGeometryCommands.validate(root);

        return root;
    }
}
