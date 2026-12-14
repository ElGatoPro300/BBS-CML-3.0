package mchorse.bbs_mod.models.editor;

import mchorse.bbs_mod.cubic.data.model.ModelCube;
import mchorse.bbs_mod.data.DataStorageUtils;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.utils.undo.IUndo;
import mchorse.bbs_mod.utils.undo.UndoManager;

import org.joml.Vector2f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;

/** Geometry transactions, hierarchy validation and history without UI or engine dependencies. */
public final class ModelGeometryCommands
{
    private final ModelGeometryDocument document;
    private final UndoManager<ModelGeometryDocument> history = new UndoManager<>(100);
    private MapType before;

    public static void validate(MapType root)
    {
        if (!root.has("model") || !root.getMap("model").has("groups"))
        {
            throw new IllegalArgumentException("A native cubic model is required");
        }
        MapType model = root.getMap("model");
        ListType texture = model.getList("texture");
        if (texture.getInt(0) <= 0 || texture.getInt(1) <= 0)
        {
            throw new IllegalArgumentException("Texture resolution must be positive");
        }
        MapType groups = model.getMap("groups");
        for (String id : groups.keys())
        {
            MapType group = groups.getMap(id);
            finiteVector(group, "origin", false);
            finiteVector(group, "pivot", false);
            finiteVector(group, "rotate", false);
            for (BaseType entry : group.getList("cubes"))
            {
                if (!entry.isMap())
                {
                    throw new IllegalArgumentException("Invalid cube");
                }
                MapType cube = entry.asMap();
                for (String key : new String[]{"from", "origin", "rotate", "size"})
                {
                    finiteVector(cube, key, "size".equals(key));
                }
                if (!Float.isFinite(cube.getFloat("offset")))
                {
                    throw new IllegalArgumentException("Invalid inflation");
                }
                for (String face : cube.getMap("uvs").keys())
                {
                    ListType values = cube.getMap("uvs").getList(face);
                    for (int i = 0; i < values.size(); i++)
                    {
                        if (!Float.isFinite(values.getFloat(i)))
                        {
                            throw new IllegalArgumentException("Invalid UV coordinate");
                        }
                    }
                }
            }
            Set<String> ancestors = new HashSet<>();
            String current = id;
            while (!current.isEmpty())
            {
                if (!groups.has(current) || !ancestors.add(current))
                {
                    throw new IllegalArgumentException("Invalid bone hierarchy: " + id);
                }
                current = groups.getMap(current).getString("parent");
            }
        }
    }

    private static void finiteVector(MapType element, String key, boolean positive)
    {
        ListType values = element.getList(key);
        for (int i = 0; i < values.size(); i++)
        {
            float value = values.getFloat(i);
            if (!Float.isFinite(value) || positive && value < 0F)
            {
                throw new IllegalArgumentException("Invalid geometry vector: " + key);
            }
        }
    }

    public ModelGeometryCommands(ModelGeometryDocument document)
    {
        this.document = document;
    }

    public void begin()
    {
        this.before = this.document.toData().asMap();
    }

    public void end()
    {
        MapType after = this.document.toData().asMap();
        if (this.before != null && !this.before.equals(after))
        {
            this.history.pushUndo(new Snapshot(this.before, after));
        }
        this.before = null;
    }

    public void change(Consumer<MapType> operation)
    {
        this.begin();
        this.update(operation);
        this.end();
    }

    public void update(Consumer<MapType> operation)
    {
        MapType before = this.document.source();
        MapType root = before.copy().asMap();
        operation.accept(root);
        if (!before.equals(root))
        {
            this.document.replace(root);
        }
    }

    public boolean history(boolean redo)
    {
        return redo ? this.history.redo(this.document) : this.history.undo(this.document);
    }

    public MapType element(String bone, int cube)
    {
        MapType group = this.document.groups().getMap(bone);
        return cube < 0 ? group : group.getList("cubes").getMap(cube);
    }

    public void edit(String bone, int cube, Consumer<MapType> edit)
    {
        this.change(root ->
        {
            MapType group = root.getMap("model").getMap("groups").getMap(bone);
            edit.accept(cube < 0 ? group : group.getList("cubes").getMap(cube));
        });
    }

    public String addBone(String parent)
    {
        String name = this.unique("bone");
        this.change(root ->
        {
            MapType group = new MapType();
            group.put("origin", DataStorageUtils.vector3fToData(new Vector3f()));
            if (!parent.isEmpty())
            {
                group.putString("parent", parent);
            }
            root.getMap("model").getMap("groups").put(name, group);
        });
        return name;
    }

    public int addCube(String bone)
    {
        int index = this.document.groups().getMap(bone).getList("cubes").size();
        this.edit(bone, -1, group ->
        {
            ModelCube cube = new ModelCube();
            cube.size.set(4F, 4F, 4F);
            cube.pivot.set(DataStorageUtils.vector3fFromData(group.getList("origin")));
            cube.origin.set(cube.pivot).add(-2F, 0F, -2F);
            cube.setupBoxUV(new Vector2f(), false);
            ListType cubes = group.getList("cubes");
            cubes.add(cube.toData());
            group.put("cubes", cubes);
        });
        return index;
    }

    public String rename(String bone, String name)
    {
        if (name.isBlank() || name.equals(bone) || this.document.groups().has(name))
        {
            return bone;
        }
        this.begin();
        this.update(root ->
        {
            ModelGeometryHierarchy.renamed(root, bone, name);
            MapType groups = root.getMap("model").getMap("groups");
            MapType reordered = new MapType();
            for (String key : groups.keys())
            {
                MapType group = groups.getMap(key);
                if (bone.equals(group.getString("parent")))
                {
                    group.putString("parent", name);
                }
                reordered.put(key.equals(bone) ? name : key, group);
            }
            root.getMap("model").put("groups", reordered);
            /* Native animation channels address bones by name. */
            for (String key : root.getMap("animations").keys())
            {
                MapType animation = root.getMap("animations").getMap(key);
                for (String channel : new String[]{"groups", "bones"})
                {
                    MapType tracks = animation.getMap(channel);
                    if (tracks.has(bone))
                    {
                        tracks.put(name, tracks.get(bone));
                        tracks.remove(bone);
                    }
                }
            }
        });
        this.document.renamed(bone, name);
        this.end();
        return name;
    }

    public void parent(String bone, String parent)
    {
        this.edit(bone, -1, group ->
        {
            if (parent.isEmpty())
            {
                group.remove("parent");
            }
            else
            {
                group.putString("parent", parent);
            }
        });
    }

    public ModelGeometryHierarchy.Selection move(String bone, int cube, String target, int targetCube, int edge)
    {
        ModelGeometryHierarchy.Selection[] selection = new ModelGeometryHierarchy.Selection[1];
        this.change(root -> selection[0] = ModelGeometryHierarchy.move(root, bone, cube, target, targetCube, edge));
        return selection[0];
    }

    public void remove(String bone, int cube)
    {
        if (cube >= 0)
        {
            this.edit(bone, -1, group -> group.getList("cubes").remove(cube));
            return;
        }
        this.change(root ->
        {
            MapType groups = root.getMap("model").getMap("groups");
            Set<String> removed = new HashSet<>();
            removed.add(bone);
            boolean expanded;
            do
            {
                expanded = false;
                for (String key : groups.keys())
                {
                    if (removed.contains(groups.getMap(key).getString("parent")))
                    {
                        expanded |= removed.add(key);
                    }
                }
            }
            while (expanded);
            for (String key : removed)
            {
                groups.remove(key);
            }
        });
    }

    public String duplicate(String bone, int cube)
    {
        if (cube >= 0)
        {
            this.edit(bone, -1, group -> group.getList("cubes").add(group.getList("cubes").get(cube).copy()));
            return bone;
        }
        String name = this.unique(bone);
        this.change(root ->
        {
            MapType groups = root.getMap("model").getMap("groups");
            this.cloneBranch(groups, bone, name, groups.getMap(bone).getString("parent"));
        });
        return name;
    }

    /** Mirrors a cube, or a bone with everything below it, across X. */
    public void flip(String bone, int cube)
    {
        this.change(root ->
        {
            MapType groups = root.getMap("model").getMap("groups");

            if (cube >= 0)
            {
                ModelGeometryMirror.flipCube(groups.getMap(bone).getList("cubes").getMap(cube));
            }
            else
            {
                ModelGeometryMirror.flipBranch(groups, bone);
            }
        });
    }

    /** Adds a mirrored copy of a cube next to it, or of a bone with everything below it, and says where the copy is. */
    public ModelGeometryHierarchy.Selection duplicateMirrored(String bone, int cube)
    {
        ModelGeometryHierarchy.Selection[] copy = new ModelGeometryHierarchy.Selection[1];

        this.change(root ->
        {
            MapType groups = root.getMap("model").getMap("groups");

            if (cube >= 0)
            {
                ListType cubes = groups.getMap(bone).getList("cubes");
                MapType mirrored = cubes.getMap(cube).copy().asMap();

                ModelGeometryMirror.flipCube(mirrored);
                cubes.add(cube + 1, mirrored);
                copy[0] = new ModelGeometryHierarchy.Selection(bone, cube + 1);
            }
            else
            {
                copy[0] = new ModelGeometryHierarchy.Selection(ModelGeometryMirror.duplicateBranch(groups, bone), -1);
            }
        });

        return copy[0];
    }

    /** Puts a copy of the clipboard into the model and says where it is, or {@code null} when it has nowhere to go. */
    public ModelGeometryHierarchy.Selection paste(MapType clip, String bone, int cube)
    {
        ModelGeometryHierarchy.Selection[] pasted = new ModelGeometryHierarchy.Selection[1];

        this.change(root -> pasted[0] = ModelGeometryClipboard.paste(root, clip, bone, cube));

        return pasted[0];
    }

    /** Moves the pivot of a cube or of a bone. A bone has no bottom of its own, so that one leaves it as it is. */
    public void pivot(String bone, int cube, Pivot pivot)
    {
        this.edit(bone, cube, element ->
        {
            String key = cube < 0 ? "pivot" : "origin";

            if (pivot == Pivot.RESET)
            {
                element.put(key, DataStorageUtils.vector3fToData(new Vector3f()));
            }
            else if (cube >= 0)
            {
                if (pivot == Pivot.CENTER)
                {
                    ModelGeometryMirror.centerCubePivot(element);
                }
                else
                {
                    ModelGeometryMirror.bottomCubePivot(element);
                }
            }
            else if (pivot == Pivot.CENTER)
            {
                ModelGeometryMirror.centerBonePivot(element);
            }
        });
    }

    /** Where a pivot goes. */
    public enum Pivot
    {
        CENTER, BOTTOM, RESET
    }

    private void cloneBranch(MapType groups, String from, String to, String parent)
    {
        MapType copy = groups.getMap(from).copy().asMap();
        if (parent.isEmpty())
        {
            copy.remove("parent");
        }
        else
        {
            copy.putString("parent", parent);
        }
        ArrayList<String> children = new ArrayList<>();
        for (String key : groups.keys())
        {
            if (from.equals(groups.getMap(key).getString("parent")))
            {
                children.add(key);
            }
        }
        groups.put(to, copy);
        for (String child : children)
        {
            String candidate = child + "_copy";
            while (groups.has(candidate))
            {
                candidate += "_copy";
            }
            this.cloneBranch(groups, child, candidate, to);
        }
    }

    private String unique(String base)
    {
        String name = base;
        int suffix = 1;
        while (this.document.groups().has(name))
        {
            name = base + "_" + suffix++;
        }
        return name;
    }

    private record Snapshot(MapType before, MapType after) implements IUndo<ModelGeometryDocument>
    {
        @Override
        public IUndo<ModelGeometryDocument> noMerging()
        {
            return this;
        }
        @Override
        public boolean isMergeable(IUndo<ModelGeometryDocument> other)
        {
            return false;
        }
        @Override
        public void merge(IUndo<ModelGeometryDocument> other)
        {
        }
        @Override
        public void undo(ModelGeometryDocument document)
        {
            document.restore(this.before);
        }
        @Override
        public void redo(ModelGeometryDocument document)
        {
            document.restore(this.after);
        }
    }
}
