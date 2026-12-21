package mchorse.bbs_mod.cubic.bend;

import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelCube;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.data.model.ModelMesh;
import mchorse.bbs_mod.data.types.MapType;

import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;

/** The bends of the bones of a model, as its config has them. */
public final class BoneBends
{
    public static final String KEY = "bends";

    private BoneBends()
    {}

    /** Reads the bends of a config; the keys a bone does not write come from {@link #createDefault}. */
    public static Map<String, BoneBend> read(Model model, MapType config)
    {
        Map<String, BoneBend> bends = new HashMap<>();
        MapType data = config.getMap(KEY);

        for (String bone : data.keys())
        {
            ModelGroup group = model.getGroup(bone);

            if (group != null)
            {
                BoneBend bend = createDefault(group);

                bend.fromData(data.getMap(bone));
                bends.put(bone, bend);
            }
        }

        return bends;
    }

    /** Gives every bone of the model its bend, and none to the ones that are not in the map. */
    public static void apply(Model model, Map<String, BoneBend> bends)
    {
        for (ModelGroup group : model.getAllGroups())
        {
            group.joint = bends.get(group.id);
        }
    }

    /** A fold around X at the middle of the geometry of the bone, whose lower half moves: an elbow or a knee. */
    public static BoneBend createDefault(ModelGroup group)
    {
        BoneBend bend = new BoneBend();

        bend.setEnabled(0, true);
        bend.offset = getCenter(group, bend.axis);

        return bend;
    }

    /** The middle of the geometry of a bone along an axis, in pixels from its pivot. */
    public static float getCenter(ModelGroup group, int axis)
    {
        float[] range = {Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY};

        measure(group, axis, range);

        return range[0] > range[1] ? 0F : (range[0] + range[1]) / 2F - group.initial.pivot.get(axis);
    }

    private static void measure(ModelGroup group, int axis, float[] range)
    {
        for (ModelCube cube : group.cubes)
        {
            range[0] = Math.min(range[0], cube.origin.get(axis));
            range[1] = Math.max(range[1], cube.origin.get(axis) + cube.size.get(axis));
        }

        for (ModelMesh mesh : group.meshes)
        {
            for (Vector3f vertex : mesh.baseData.vertices)
            {
                range[0] = Math.min(range[0], vertex.get(axis));
                range[1] = Math.max(range[1], vertex.get(axis));
            }
        }

        for (ModelGroup child : group.children)
        {
            if (child.limbPart)
            {
                measure(child, axis, range);
            }
        }
    }
}
