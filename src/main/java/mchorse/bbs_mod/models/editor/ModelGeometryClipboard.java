package mchorse.bbs_mod.models.editor;

import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** What a copied cube or bone is, and how it goes into a model, on the native model data alone so it also fits another model. */
public final class ModelGeometryClipboard
{
    private ModelGeometryClipboard()
    {}

    /** A cube, kept as it is. */
    public static MapType copyCube(MapType model, String bone, int cube)
    {
        MapType clip = new MapType();

        clip.put("cube", model.getMap("model").getMap("groups").getMap(bone).getList("cubes").getMap(cube).copy());

        return clip;
    }

    /** A bone with every bone below it; the bone that was copied loses its parent, since it goes where it is pasted. */
    public static MapType copyBranch(MapType model, String bone)
    {
        MapType groups = model.getMap("model").getMap("groups");
        MapType branch = new MapType();
        MapType clip = new MapType();

        if (!groups.has(bone))
        {
            return clip;
        }

        collect(groups, bone, branch);
        branch.getMap(bone).remove("parent");
        clip.putString("root", bone);
        clip.put("groups", branch);

        return clip;
    }

    /**
     * Puts a copy into the model: a cube goes after the cube that is selected, or at the end of the bone; a bone goes under the selected bone,
     * or at the top when nothing is selected. Returns where the copy is, or {@code null} when it has nowhere to go.
     */
    public static ModelGeometryHierarchy.Selection paste(MapType model, MapType clip, String bone, int cube)
    {
        MapType groups = model.getMap("model").getMap("groups");

        if (clip.has("cube"))
        {
            if (!groups.has(bone))
            {
                return null;
            }

            ListType cubes = groups.getMap(bone).getList("cubes");
            int index = cube >= 0 ? Math.min(cube + 1, cubes.size()) : cubes.size();

            cubes.add(index, clip.getMap("cube").copy());
            groups.getMap(bone).put("cubes", cubes);

            return new ModelGeometryHierarchy.Selection(bone, index);
        }

        if (!clip.has("root"))
        {
            return null;
        }

        MapType branch = clip.getMap("groups");
        Set<String> used = new HashSet<>(groups.keys());
        String root = clip.getString("root");
        String copy = place(groups, branch, root, bone, used);

        return new ModelGeometryHierarchy.Selection(copy, -1);
    }

    private static String place(MapType groups, MapType branch, String from, String parent, Set<String> used)
    {
        String name = from;
        int suffix = 1;
        MapType group = branch.getMap(from).copy().asMap();
        List<String> children = new ArrayList<>();

        while (used.contains(name))
        {
            name = from + "_" + suffix++;
        }

        for (String key : branch.keys())
        {
            if (from.equals(branch.getMap(key).getString("parent")))
            {
                children.add(key);
            }
        }

        if (parent.isEmpty())
        {
            group.remove("parent");
        }
        else
        {
            group.putString("parent", parent);
        }

        used.add(name);
        groups.put(name, group);

        for (String child : children)
        {
            place(groups, branch, child, name, used);
        }

        return name;
    }

    private static void collect(MapType groups, String bone, MapType into)
    {
        into.put(bone, groups.getMap(bone).copy());

        for (String key : groups.keys())
        {
            if (bone.equals(groups.getMap(key).getString("parent")))
            {
                collect(groups, key, into);
            }
        }
    }
}
