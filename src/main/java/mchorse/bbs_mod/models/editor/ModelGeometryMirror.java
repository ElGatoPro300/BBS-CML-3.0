package mchorse.bbs_mod.models.editor;

import mchorse.bbs_mod.cubic.data.model.ModelCube;
import mchorse.bbs_mod.data.DataStorageUtils;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;

import org.joml.Vector2f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Flips geometry across the X axis and moves pivots, on the native model data and without the UI or the engine. */
public final class ModelGeometryMirror
{
    private ModelGeometryMirror()
    {}

    /** Mirrors a cube across X: its box, its pivot and its rotation, and its faces, which swap sides and read the other way round. */
    public static void flipCube(MapType cube)
    {
        Vector3f from = DataStorageUtils.vector3fFromData(cube.getList("from"));
        Vector3f size = DataStorageUtils.vector3fFromData(cube.getList("size"));
        Vector3f pivot = DataStorageUtils.vector3fFromData(cube.getList("origin"));

        from.x = -from.x - size.x;
        pivot.x = -pivot.x;
        cube.put("from", DataStorageUtils.vector3fToData(from));
        cube.put("origin", DataStorageUtils.vector3fToData(pivot));

        if (cube.has("rotate"))
        {
            Vector3f rotate = DataStorageUtils.vector3fFromData(cube.getList("rotate"));

            rotate.y = -rotate.y;
            rotate.z = -rotate.z;
            cube.put("rotate", DataStorageUtils.vector3fToData(rotate));
        }

        if (cube.has("uvs"))
        {
            MapType uvs = cube.getMap("uvs");
            MapType flipped = new MapType();

            for (String face : uvs.keys())
            {
                String side = face.equals("left") ? "right" : face.equals("right") ? "left" : face;

                flipped.put(side, flipUv(uvs.getList(face)));
            }

            cube.put("uvs", flipped);
        }
    }

    /** Mirrors a bone alone: its position, its pivot and its rotation, and the cubes it holds. */
    public static void flipGroup(MapType group)
    {
        negateX(group, "origin");

        if (group.has("pivot"))
        {
            negateX(group, "pivot");
        }

        if (group.has("rotate"))
        {
            Vector3f rotate = DataStorageUtils.vector3fFromData(group.getList("rotate"));

            rotate.y = -rotate.y;
            rotate.z = -rotate.z;
            group.put("rotate", DataStorageUtils.vector3fToData(rotate));
        }

        for (BaseType cube : group.getList("cubes"))
        {
            if (cube.isMap())
            {
                flipCube(cube.asMap());
            }
        }
    }

    /** Mirrors a bone and every bone below it. */
    public static void flipBranch(MapType groups, String bone)
    {
        /* No bone is the top of the hierarchy, whose children are every top bone: it is not a bone to flip */
        if (!groups.has(bone))
        {
            return;
        }

        flipGroup(groups.getMap(bone));

        for (String child : childrenOf(groups, bone))
        {
            flipBranch(groups, child);
        }
    }

    /** Adds a mirrored copy of a bone and of the bones below it, named for the other side. Returns the name of the copy of {@code bone}. */
    public static String duplicateBranch(MapType groups, String bone)
    {
        if (!groups.has(bone))
        {
            return bone;
        }

        Set<String> used = new HashSet<>(groups.keys());

        return cloneMirrored(groups, bone, groups.getMap(bone).getString("parent"), used);
    }

    private static String cloneMirrored(MapType groups, String from, String parent, Set<String> used)
    {
        String name = unique(mirroredName(from), used);
        MapType copy = groups.getMap(from).copy().asMap();
        List<String> children = childrenOf(groups, from);

        if (parent.isEmpty())
        {
            copy.remove("parent");
        }
        else
        {
            copy.putString("parent", parent);
        }

        flipGroup(copy);
        used.add(name);
        groups.put(name, copy);

        for (String child : children)
        {
            cloneMirrored(groups, child, name, used);
        }

        return name;
    }

    /** The name of the same part on the other side: left becomes right and the other way round, or a suffix when the name says no side. */
    public static String mirroredName(String name)
    {
        if (name == null || name.isEmpty())
        {
            return "mirrored";
        }

        String[][] pairs = {{"_right", "_left"}, {"_r", "_l"}, {"right", "left"}, {"Right", "Left"}, {"_der", "_izq"}};

        for (String[] pair : pairs)
        {
            if (name.contains(pair[0]))
            {
                return name.replace(pair[0], pair[1]);
            }

            if (name.contains(pair[1]))
            {
                return name.replace(pair[1], pair[0]);
            }
        }

        return name + "_mirror";
    }

    /** The pivot of a cube at the centre of its box. */
    public static void centerCubePivot(MapType cube)
    {
        Vector3f from = DataStorageUtils.vector3fFromData(cube.getList("from"));
        Vector3f size = DataStorageUtils.vector3fFromData(cube.getList("size"));

        cube.put("origin", DataStorageUtils.vector3fToData(from.add(size.x / 2F, size.y / 2F, size.z / 2F)));
    }

    /** The pivot of a cube at the centre of the bottom face of its box. */
    public static void bottomCubePivot(MapType cube)
    {
        Vector3f from = DataStorageUtils.vector3fFromData(cube.getList("from"));
        Vector3f size = DataStorageUtils.vector3fFromData(cube.getList("size"));

        cube.put("origin", DataStorageUtils.vector3fToData(from.add(size.x / 2F, 0F, size.z / 2F)));
    }

    /** The pivot of a bone at the centre of the box that holds all of its cubes; a bone without cubes keeps it. */
    public static void centerBonePivot(MapType group)
    {
        Vector3f min = new Vector3f(Float.POSITIVE_INFINITY);
        Vector3f max = new Vector3f(Float.NEGATIVE_INFINITY);

        for (BaseType entry : group.getList("cubes"))
        {
            MapType cube = entry.asMap();
            Vector3f from = DataStorageUtils.vector3fFromData(cube.getList("from"));
            Vector3f size = DataStorageUtils.vector3fFromData(cube.getList("size"));

            min.min(from);
            max.max(from.add(size));
        }

        if (min.x <= max.x)
        {
            group.put("pivot", DataStorageUtils.vector3fToData(min.add(max).mul(0.5F)));
        }
    }

    /** Whether the faces of a cube read the box of the texture the other way round (its front face runs from right to left). */
    public static boolean isBoxMirrored(MapType cube)
    {
        ListType front = cube.getMap("uvs").getList("front");

        return front.size() >= 4 && front.getFloat(0) > front.getFloat(2);
    }

    /** Lays the faces of a cube out as a box on the texture again, mirrored or not, keeping the place of the box that its front face implies. */
    public static void setBoxMirror(MapType cube, boolean mirror)
    {
        ListType front = cube.getMap("uvs").getList("front");
        Vector3f size = DataStorageUtils.vector3fFromData(cube.getList("size"));
        float depth = (float) Math.floor(Math.abs(size.z));
        float width = (float) Math.floor(Math.abs(size.x));
        Vector2f box = new Vector2f();
        ModelCube model = new ModelCube();

        if (front.size() >= 4)
        {
            box.set(front.getFloat(0) - depth - (isBoxMirrored(cube) ? width : 0F), front.getFloat(1) - depth);
        }

        model.fromData(cube);
        model.setupBoxUV(box, mirror);
        cube.put("uvs", model.toData().getMap("uvs"));
    }

    private static ListType flipUv(ListType uv)
    {
        ListType flipped = new ListType();
        float rotation = uv.size() > 4 ? uv.getFloat(4) : 0F;
        boolean turned = Math.abs(rotation % 180F) > 0.001F;

        /* A face turned by a quarter reads its horizontal side along the texture's vertical one */
        flipped.addFloat(uv.getFloat(turned ? 0 : 2));
        flipped.addFloat(uv.getFloat(turned ? 3 : 1));
        flipped.addFloat(uv.getFloat(turned ? 2 : 0));
        flipped.addFloat(uv.getFloat(turned ? 1 : 3));

        if (uv.size() > 4)
        {
            flipped.addFloat(rotation);
        }

        return flipped;
    }

    private static void negateX(MapType element, String key)
    {
        Vector3f value = DataStorageUtils.vector3fFromData(element.getList(key));

        value.x = -value.x;
        element.put(key, DataStorageUtils.vector3fToData(value));
    }

    private static List<String> childrenOf(MapType groups, String bone)
    {
        List<String> children = new ArrayList<>();

        for (String key : groups.keys())
        {
            if (bone.equals(groups.getMap(key).getString("parent")))
            {
                children.add(key);
            }
        }

        return children;
    }

    private static String unique(String base, Set<String> used)
    {
        String name = base;
        int suffix = 1;

        while (used.contains(name))
        {
            name = base + "_" + suffix++;
        }

        return name;
    }
}
