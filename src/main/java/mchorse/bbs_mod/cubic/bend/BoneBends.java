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
    /** The bend of each bone that has one. */
    public static final String KEY = "bends";
    /** Whether a bone goes with the bent half of its parent; the ones that are not there do. */
    public static final String FOLLOW_KEY = "bend_follow";

    private final Map<String, BoneBend> bends = new HashMap<>();
    private final Map<String, Boolean> follow = new HashMap<>();

    /** The bend of a bone: the one of the file of the model with what the config writes over it, or {@code null}. */
    public static BoneBend read(ModelGroup group, MapType bends)
    {
        if (!bends.has(group.id))
        {
            return group.importedJoint == null ? null : group.importedJoint.copy();
        }

        BoneBend bend = createDefault(group);

        bend.fromData(bends.getMap(group.id));

        return bend;
    }

    /** The bend of the file of the model, or a fold around X at the middle of the geometry of the bone, whose lower half moves: an elbow or a knee. */
    public static BoneBend createDefault(ModelGroup group)
    {
        if (group.importedJoint != null)
        {
            return group.importedJoint.copy();
        }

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

    public BoneBends()
    {}

    /** Reads the bends of a config; the keys a bone does not write come from {@link #createDefault}. */
    public BoneBends(Model model, MapType config)
    {
        MapType bends = config.getMap(KEY);
        MapType follow = config.getMap(FOLLOW_KEY);

        for (ModelGroup group : model.getAllGroups())
        {
            BoneBend bend = read(group, bends);

            if (bend != null && bend.bends())
            {
                this.bends.put(group.id, bend);
            }
        }

        for (String bone : follow.keys())
        {
            this.follow.put(bone, follow.getBool(bone, true));
        }
    }

    /** Gives every bone of the model its bend, and none to the ones that have none. */
    public void apply(Model model)
    {
        for (ModelGroup group : model.getAllGroups())
        {
            group.joint = this.bends.get(group.id);
            group.followsBend = this.follow.getOrDefault(group.id, group.importedFollow);
        }
    }
}
