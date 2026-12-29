package mchorse.bbs_mod.cubic.bend;

import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelCube;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.data.model.ModelMesh;
import mchorse.bbs_mod.cubic.data.model.ModelQuad;
import mchorse.bbs_mod.cubic.data.model.ModelVertex;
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
    /** The bones whose geometry is bent by the joint of a bone above them, by the name of that bone: a pivot and its mesh can be apart. */
    public static final String GEOMETRY_KEY = "bend_geometry";

    private final Map<String, BoneBend> bends = new HashMap<>();
    private final Map<String, Boolean> follow = new HashMap<>();
    private final Map<String, String> geometry = new HashMap<>();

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
        bend.offset = getCenter(group, bend);

        return bend;
    }

    /** The middle of the geometry of a bone along the axis of the bend, in pixels from its pivot. */
    public static float getCenter(ModelGroup group, BoneBend bend)
    {
        float[] range = getRange(group, bend);

        return range[0] > range[1] ? 0F : (range[0] + range[1]) / 2F;
    }

    /** The end of the half that moves along the axis of the bend, in pixels from the pivot of the bone. */
    public static float getEnd(ModelGroup group, BoneBend bend)
    {
        if (bend.length > 0F)
        {
            return bend.offset + (bend.positive ? bend.length : -bend.length);
        }

        float[] range = getRange(group, bend);

        return range[0] > range[1] ? bend.offset : range[bend.positive ? 1 : 0];
    }

    private static float[] getRange(ModelGroup group, BoneBend bend)
    {
        float[] range = {Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY};

        measure(group, new Vector3f(group.initial.pivot), bend, range);

        for (ModelGroup other : group.owner.getAllGroups())
        {
            if (other.bendLimb == group)
            {
                measure(other, new Vector3f(group.initial.pivot), bend, range);
            }
        }

        return range;
    }

    private static void measure(ModelGroup group, Vector3f pivot, BoneBend bend, float[] range)
    {
        for (ModelCube cube : group.cubes)
        {
            for (ModelQuad quad : cube.quads)
            {
                for (ModelVertex vertex : quad.vertices)
                {
                    measure(new Vector3f(vertex.vertex).mul(16F), pivot, bend, range);
                }
            }
        }

        for (ModelMesh mesh : group.meshes)
        {
            for (Vector3f vertex : mesh.baseData.vertices)
            {
                measure(new Vector3f(vertex), pivot, bend, range);
            }
        }

        for (ModelGroup child : group.children)
        {
            if (child.limbPart)
            {
                measure(child, pivot, bend, range);
            }
        }
    }

    private static void measure(Vector3f point, Vector3f pivot, BoneBend bend, float[] range)
    {
        float position = bend.frame.transformInverse(point.sub(pivot)).get(bend.axis);

        range[0] = Math.min(range[0], position);
        range[1] = Math.max(range[1], position);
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

            if (bend != null && bends.has(group.id))
            {
                this.bends.put(group.id, bend);
            }
        }

        MapType geometry = config.getMap(GEOMETRY_KEY);

        for (String bone : follow.keys())
        {
            this.follow.put(bone, follow.getBool(bone, true));
        }

        for (String bone : geometry.keys())
        {
            this.geometry.put(bone, geometry.getString(bone));
        }
    }

    /** Gives every bone of the model its bend, which is the one of its file when the config does not say. */
    public void apply(Model model)
    {
        for (ModelGroup group : model.getAllGroups())
        {
            BoneBend bend = this.bends.getOrDefault(group.id, group.importedJoint);

            group.joint = bend != null && bend.bends() ? bend : null;
            group.followsBend = this.follow.getOrDefault(group.id, group.importedFollow);
            group.bendLimb = findAbove(group, this.geometry.get(group.id));
        }
    }

    private static ModelGroup findAbove(ModelGroup group, String id)
    {
        ModelGroup above = id == null ? null : group.parent;

        while (above != null && !above.id.equals(id))
        {
            above = above.parent;
        }

        return above;
    }
}
